package com.lonecho.kidsmath.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.math.PaperGenerator
import com.lonecho.kidsmath.data.model.Paper
import com.lonecho.kidsmath.data.model.PaperItem
import com.lonecho.kidsmath.data.model.PaperSection
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.Settings
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * 试卷页：整张期末检测卷（考卷版式，上下滑动）。
 * - 空白括号留在题干里（孩子用笔写），点底部「看答案」把答案填进括号里对照；
 * - 底部「草稿本」写竖式；「发送给家长」截整张卷子。
 */
class PaperActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_TOPIC = "topic"
    }

    private lateinit var settings: Settings
    private lateinit var history: History
    private var paper: Paper? = null
    private var topicKey: String = PaperGenerator.KEY_FINAL_UP
    private var showAnswers = false
    private var startedAt = 0L

    private lateinit var tvTitle: TextView
    private lateinit var tvInfo: TextView
    private lateinit var tvTime: TextView
    private lateinit var scroll: ScrollView
    private lateinit var listBox: LinearLayout
    private lateinit var btnAnswer: TextView
    private lateinit var btnScratch: TextView
    private lateinit var scratchPanel: View
    private lateinit var scratchView: ScratchView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_paper)
            settings = Settings(this)
            history = History(this)
            topicKey = intent.getStringExtra(EXTRA_TOPIC) ?: PaperGenerator.KEY_FINAL_UP

            tvTitle = findViewById(R.id.p_title)
            tvInfo = findViewById(R.id.p_info)
            tvTime = findViewById(R.id.p_time)
            scroll = findViewById(R.id.p_scroll)
            listBox = findViewById(R.id.p_list)
            btnAnswer = findViewById(R.id.p_answer_btn)
            btnScratch = findViewById(R.id.p_scratch_toggle)
            scratchPanel = findViewById(R.id.p_scratch_panel)
            scratchView = findViewById(R.id.p_scratch_view)

            findViewById<View>(R.id.p_share).setOnClickListener { shareScreen() }
            findViewById<View>(R.id.p_scratch_clear).setOnClickListener { scratchView.clear() }
            tvTitle.setOnClickListener { showRestartDialog() }

            btnScratch.text = "草稿本"
            btnScratch.setOnClickListener {
                val show = scratchPanel.visibility != View.VISIBLE
                scratchPanel.visibility = if (show) View.VISIBLE else View.GONE
                btnScratch.isSelected = show
            }
            btnAnswer.text = "看答案"
            btnAnswer.setOnClickListener { toggleAnswers() }

            generateNew()
        } catch (e: Throwable) {
            android.util.Log.e("KidsMath", "PaperActivity setup failed", e)
            Toast.makeText(this, "打开试卷失败：${e.javaClass.simpleName} ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun generateNew() {
        showAnswers = false
        startedAt = System.currentTimeMillis()
        paper = PaperGenerator.generate(topicKey, Random.Default)
        val p = paper!!
        tvTitle.text = p.title
        tvInfo.text = p.info
        tvTime.text = ""
        btnAnswer.text = "看答案"
        scratchPanel.visibility = View.GONE
        btnScratch.isSelected = false
        scratchView.clear()
        render()
        scroll.scrollTo(0, 0)
        // 记录一次
        history.bumpTotalCount()
    }

    private fun toggleAnswers() {
        showAnswers = !showAnswers
        btnAnswer.text = if (showAnswers) "收起答案" else "看答案"
        if (showAnswers) {
            val sec = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            tvTime.text = "用时 ${"%02d:%02d".format(sec / 60, sec % 60)}"
        } else {
            tvTime.text = ""
        }
        render()
    }

    private fun render() {
        val p = paper ?: return
        listBox.removeAllViews()
        for (sec in p.sections) {
            listBox.addView(TextView(this).apply {
                text = "${sec.heading}${sec.scoreNote}"
                textSize = 22f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                setPadding(0, dp(10), 0, dp(4))
            })
            for ((idx, item) in sec.items.withIndex()) {
                renderItem(idx + 1, item)
            }
        }
        // 卷尾
        listBox.addView(TextView(this).apply {
            text = "—— 试卷结束 ——"
            textSize = 15f; setTextColor(0xFF444444.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(8))
        })
    }

    private fun renderItem(no: Int, item: PaperItem) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }
        val itemText = buildItemText(item)
        col.addView(TextView(this).apply {
            text = "$no. $itemText"
            textSize = 22f
            setTextColor(Color.BLACK)
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        if (item.answerBelow) {
            // 作答区：单独一行
            val ansText = if (showAnswers) "（ ${item.answers.joinToString("　")} ）" else "（　　　　　　　　）"
            col.addView(TextView(this).apply {
                text = ansText
                textSize = 24f
                setTextColor(Color.BLACK)
                setBackgroundResource(R.drawable.bg_answer_box)
                gravity = Gravity.CENTER
                minHeight = dp(52)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
            })
            if (showAnswers && !item.hint.isNullOrEmpty()) {
                col.addView(TextView(this).apply {
                    text = "提示：${item.hint}"
                    textSize = 16f
                    setTextColor(0xFF444444.toInt())
                    setPadding(dp(4), dp(2), 0, 0)
                })
            }
        } else if (showAnswers && !item.hint.isNullOrEmpty()) {
            col.addView(TextView(this).apply {
                text = "提示：${item.hint}"
                textSize = 16f
                setTextColor(0xFF444444.toInt())
                setPadding(dp(4), dp(2), 0, 0)
            })
        }
        listBox.addView(col)
    }

    /** 把模板里的 "（##）" 依次替换：看答案 → 填答案；否则 → 空白括号。无占位符的题（如比较大小）在看答案时补一行答案。 */
    private fun buildItemText(item: PaperItem): String {
        val parts = item.template.split("（##）")
        val sb = StringBuilder()
        if (parts.size == 1) {
            sb.append(item.template)
            if (showAnswers && item.answers.isNotEmpty()) {
                sb.append("\n答案：").append(item.answers.joinToString("　"))
            }
            return sb.toString()
        }
        for (i in parts.indices) {
            sb.append(parts[i])
            if (i < parts.size - 1) {
                val ans = item.answers.getOrNull(i) ?: ""
                sb.append(if (showAnswers) "（ $ans ）" else "（　　）")
            }
        }
        return sb.toString()
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新卷子？")
            .setMessage("当前这张卷子会替换成新生成的一套，答案会重置。")
            .setPositiveButton("换一套") { _, _ -> generateNew() }
            .setNegativeButton("继续做", null)
            .show()
    }

    private fun shareScreen() {
        try {
            val target: View = listBox
            val w = maxOf(target.width, dp(300))
            val h = maxOf(target.height, dp(200))
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            target.draw(canvas)
            val dir = File(cacheDir, "share"); dir.mkdirs()
            val file = File(dir, "paper.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, paper?.title ?: "数学试卷")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "截图失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
