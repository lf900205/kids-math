package com.lonecho.kidsmath.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.InputType
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.store.PrinterStatus
import com.lonecho.kidsmath.data.store.Updater

/**
 * 学习一下 v2 — 网页版的壳。
 *
 * - 全屏 WebView 打开 https://xuexi.lonecho.com/（选题、看答案、远程打印都由网页负责）
 * - 网页「打印」→ 自动调起安卓系统打印（A4 纵向）→ 系统面板里可选打印机或存 PDF
 * - 顶部状态条：打印机在线状态（填打印机 IP，探测 TCP 9100）
 * - 启动检查软件更新（xuexi.lonecho.com/app/version.json）
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val HOME_URL = "https://xuexi.lonecho.com/"
        private const val PRINT_JOB_NAME = "学习一下"
        /** 点「打印」→ 等页面切到打印样式（@media print）→ 再调系统打印。 */
        private const val PRINT_DELAY_MS = 400L
    }

    private lateinit var web: WebView
    private lateinit var statusDot: View
    private lateinit var statusText: TextView
    private lateinit var statusProgress: TextView
    private lateinit var errorOverlay: View
    private lateinit var errorText: TextView
    private lateinit var errorRetry: Button

    private val main = Handler(Looper.getMainLooper())
    private var hasPage = false
    private var printAdapter: Any? = null // 系统打印异步用，持有引用防被回收

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusDot = findViewById(R.id.status_dot)
        statusText = findViewById(R.id.status_text)
        statusProgress = findViewById(R.id.status_progress)
        errorOverlay = findViewById(R.id.error_overlay)
        errorText = findViewById(R.id.error_text)
        errorRetry = findViewById(R.id.error_retry)
        web = findViewById(R.id.web)

        findViewById<View>(R.id.status_bar).setOnClickListener { editPrinterIp() }
        errorRetry.setOnClickListener {
            errorOverlay.visibility = View.GONE
            web.reload()
        }

        setupWebView()

        statusText.text = "打印机：检测中…"
        PrinterStatus.probe(this) { online, ip -> runOnUiThread { showPrinterStatus(online, ip) } }
        Updater.check(this)
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        // 回到前台再探一次打印机（可能刚连上家里 Wi-Fi）
        if (::web.isInitialized) {
            PrinterStatus.probe(this) { online, ip -> runOnUiThread { showPrinterStatus(online, ip) } }
        }
    }

    @Deprecated("Deprecated in Java")
    @SuppressLint("SetJavaScriptEnabled")
    override fun onPause() {
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    /** 返回键：网页有上一页就后退，否则交给系统（退出）。 */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val s: WebSettings = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.mediaPlaybackRequiresUserGesture = false
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = false
        s.textZoom = 100
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }

        CookieManager.getInstance().setAcceptCookie(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        }

        web.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun requestPrint() {
                main.post { onWebPrintRequested() }
            }
        }, "__kidsPrintBridge")

        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                // 只在首次加载时显示进度条
                if (!hasPage && newProgress in 1..99) {
                    statusProgress.text = "$newProgress%"
                }
            }

            // WebView 默认不显示 JS 的 alert()——网页里「请先出卷」这类提示会静默消失，
            // 表现成「点了没反应」。这里补上：用系统 Toast 显示（不阻塞页面）。
            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: android.webkit.JsResult?,
            ): Boolean {
                if (!message.isNullOrBlank()) {
                    Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                }
                result?.confirm()
                return true
            }
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("https://xuexi.lonecho.com") || url.startsWith("http://xuexi.lonecho.com")) {
                    return false // 站内，WebView 自己加载
                }
                // 站外链接：交给系统浏览器
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: Exception) {
                }
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!hasPage) {
                    errorOverlay.visibility = View.VISIBLE
                    errorText.text = "加载中…"
                    errorRetry.visibility = View.GONE
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                hasPage = true
                statusProgress.text = ""
                errorOverlay.visibility = View.GONE
                // 每次页面加载完重新注入打印桥（app.js 里查 window.__kidsPrintBridge）
                injectPrintBridge()
            }

            @SuppressLint("NewApi")
            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    errorOverlay.visibility = View.VISIBLE
                    errorText.text = "加载失败，请检查网络后重试。"
                    errorRetry.visibility = View.VISIBLE
                    statusProgress.text = ""
                }
            }
        }

        injectPrintBridge()
        web.loadUrl(HOME_URL)
    }

    /**
     * 每次页面加载完注入一个小脚本：网页 app.js 里只查 window.__kidsPrintBridge，
     * 这个桥由 addJavascriptInterface 提供。注入的脚本负责给页面补一个提示用的空对象
     * （网页也直接可用 __kidsPrintBridge）。
     */
    private fun injectPrintBridge() {
        val js = """
            (function () {
              window.__kidsPrint = window.__kidsPrint || {
                request: function () {
                  if (window.__kidsPrintBridge) window.__kidsPrintBridge.requestPrint();
                }
              };
            })();
        """.trimIndent()
        web.evaluateJavascript(js, null)
    }

    // ---------- 打印机状态 ----------

    private fun showPrinterStatus(online: Boolean, ip: String) {
        if (ip.isBlank()) {
            statusDot.backgroundTintList = ColorStateList.valueOf(color(R.color.ink_soft))
            statusText.text = "打印机：未设置（点这里填 IP）"
            return
        }
        if (online) {
            statusDot.backgroundTintList = ColorStateList.valueOf(color(R.color.online))
            statusText.text = "打印机：在线（$ip）"
        } else {
            statusDot.backgroundTintList = ColorStateList.valueOf(color(R.color.offline))
            statusText.text = "打印机：未连接（$ip）"
        }
    }

    private fun editPrinterIp() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            hint = "例如 192.168.31.6"
            setText(PrinterStatus.getIp(this@MainActivity))
            setSelection(text.length)
        }
        val wrap = FrameLayout(this).apply {
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
            lp.setMargins(48, 16, 48, 0)
            addView(input, lp)
        }
        AlertDialog.Builder(this)
            .setTitle("打印机 IP")
            .setMessage("填家里打印机的局域网 IP（手机连同一个 Wi-Fi 才能检测到在线）。")
            .setView(wrap)
            .setPositiveButton("保存") { _, _ ->
                val ip = input.text.toString().trim()
                PrinterStatus.setIp(this, ip)
                statusText.text = "打印机：检测中…"
                PrinterStatus.probe(this) { online, got -> runOnUiThread { showPrinterStatus(online, got) } }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun color(id: Int): Int = ContextCompat.getColor(this, id)

    // ---------- 系统打印（A4 纵向） ----------

    /**
     * 网页点了「打印」：页面 app.js 已给 body 加 class=printing（@media print 起效），
     * 等一帧渲染完成后调系统打印面板（A4 纵向）。
     */
    private fun onWebPrintRequested() {
        main.postDelayed({ doAndroidPrint() }, PRINT_DELAY_MS)
    }

    private fun doAndroidPrint() {
        try {
            val printManager = getSystemService(PRINT_SERVICE) as PrintManager
            val adapter = web.createPrintDocumentAdapter(PRINT_JOB_NAME)
            printAdapter = adapter
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setResolution(PrintAttributes.Resolution("pdf", "PDF", 600, 600))
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(PRINT_JOB_NAME, adapter, attrs)
        } catch (e: Exception) {
            Toast.makeText(this, "无法调起系统打印：${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

