package com.lonecho.kidsmath.ui

import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.math.PaperGenerator
import com.lonecho.kidsmath.data.model.Paper
import com.lonecho.kidsmath.data.model.PaperItem
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.Settings
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * 试卷页：整张期末检测卷（考卷版式，上下滑动）。
 *
 * - 每题下面有一个「手写答题框」（ScratchView）：手机用指头、平板用笔，都能直接写；
 * - 底部「看答案」把正确答案显示出来对照（再点收起），手写内容保留；
 * - 「草稿本」写竖式；「发送给家长」截整张卷子；点标题换一套。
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

    /** 有内联空格（##）的题：InlineBlanksView（括号里直接手写）；切换看答案只切显示，不清手写 */
    private val inlineViews = ArrayList<InlineBlanksView>()
    /** 无内联空格的题：提示答案视图 */
    private val itemAnswerViews = ArrayList<Pair<TextView, PaperItem>>()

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
            findViewById<View>(R.id.p_new).setOnClickListener { generateNew() }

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
        inlineViews.clear()
        itemAnswerViews.clear()
        render()
        scroll.scrollTo(0, 0)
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
        // 只更新显示，不重建视图（手写内容保留）
        for (v in inlineViews) v.setShowAnswers(showAnswers)
        for ((av, item) in itemAnswerViews) {
            if (showAnswers) {
                av.visibility = View.VISIBLE
                av.text = answerLine(item)
            } else {
                av.text = ""
                av.visibility = View.GONE
            }
        }
    }

    private fun itemPrefix(index: Int): String = "${index + 1}. "

    private fun render() {
        val p = paper ?: return
        listBox.removeAllViews()
        var no = 0
        for (sec in p.sections) {
            listBox.addView(TextView(this).apply {
                text = "${sec.heading}${sec.scoreNote}"
                textSize = 14f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                setPadding(0, dp(10), 0, dp(4))
            })
            for (item in sec.items) {
                no++
                val col = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                }
                if (item.template.contains("（##）")) {
                    // 括号里直接手写：题目文字 + 可写空格
                    val v = InlineBlanksView(this)
                    v.setContent("$no. ${item.template}", item.answers, showAnswers)
                    v.onBlankTap = { idx -> if (!showAnswers) showBlankInputDialog(no, idx, v) }
                    col.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                    inlineViews.add(v)
                } else {
                    val tv = TextView(this).apply {
                        text = "$no. " + item.template
                        textSize = 15f
                        setTextColor(Color.BLACK)
                        setLineSpacing(dp(4).toFloat(), 1f)
                    }
                    col.addView(tv)
                    // 手写答题框：手机手指 / 平板电磁笔 都能写（竖式、应用题在框里写）
                    val box = ScratchView(this).apply {
                        setBackgroundResource(R.drawable.bg_answer_box)
                    }
                    col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(6) })

                    val answerView = TextView(this).apply {
                        text = ""
                        textSize = 12f
                        setTextColor(0xFF1E7B3C.toInt())
                        setPadding(dp(4), dp(4), 0, 0)
                        visibility = View.GONE
                    }
                    col.addView(answerView)
                    itemAnswerViews.add(answerView to item)
                }
                listBox.addView(col)
            }
        }
        listBox.addView(TextView(this).apply {
            text = "—— 试卷结束 ——"
            textSize = 12f; setTextColor(0xFF444444.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(8))
        })
    }

    /** 题干：有（##）时按 showAnswers 决定填答案还是留空白；无占位符的题原样显示。 */
    private fun buildItemText(item: PaperItem): String {
        val parts = item.template.split("（##）")
        if (parts.size == 1) return item.template
        val sb = StringBuilder()
        for (i in parts.indices) {
            sb.append(parts[i])
            if (i < parts.size - 1) {
                val ans = item.answers.getOrNull(i) ?: ""
                sb.append(if (showAnswers) "（ $ans ）" else "（　　）")
            }
        }
        return sb.toString()
    }

    /** 看答案时显示的一行答案（我会填的答案已在括号里，这里给提示/答案列表）。 */
    private fun answerLine(item: PaperItem): String {
        val hasBlanks = item.template.contains("（##）")
        val sb = StringBuilder()
        if (!hasBlanks && item.answers.isNotEmpty()) sb.append("答案：").append(item.answers.joinToString("　"))
        if (!item.hint.isNullOrEmpty()) {
            if (sb.isNotEmpty()) sb.append("　")
            sb.append("提示：").append(item.hint)
        }
        return sb.toString()
    }

    /** 手指点括号：弹大书写板（可切数字键盘）→ 结果填进括号。带笔设备不会走到这里（笔直接在括号里写）。 */
    private fun showBlankInputDialog(no: Int, blankIdx: Int, view: InlineBlanksView) {
        val dlg = Dialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        root.addView(TextView(this).apply {
            text = "第 $no 题 · 第 ${blankIdx + 1} 个空"
            textSize = 16f
            setTextColor(Color.BLACK)
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        })

        // 切换：手写 / 键盘
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, dp(8)) }
        val tabWrite = TextView(this).apply { text = "手写"; textSize = 14f; gravity = Gravity.CENTER; setTypeface(android.graphics.Typeface.DEFAULT_BOLD) }
        val tabKey = TextView(this).apply { text = "数字键盘"; textSize = 14f; gravity = Gravity.CENTER; setTypeface(android.graphics.Typeface.DEFAULT_BOLD) }
        tabRow.addView(tabWrite, LinearLayout.LayoutParams(0, dp(38), 1f))
        tabRow.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        tabRow.addView(tabKey, LinearLayout.LayoutParams(0, dp(38), 1f))
        root.addView(tabRow)

        val strokeBoard = ScratchView(this).apply {
            setBackgroundResource(R.drawable.bg_answer_box)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val keypadBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        var typed = ""
        val preview = TextView(this).apply {
            text = "输入："
            textSize = 16f
            setTextColor(Color.BLACK)
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setBackgroundResource(R.drawable.bg_answer_box)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46))
        }
        keypadBox.addView(preview)
        val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "清"))
        for (row in keys) {
            val rl = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in row) {
                val b = TextView(this).apply {
                    text = k
                    textSize = 20f
                    gravity = Gravity.CENTER
                    setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                    setTextColor(if (k == "清") Color.parseColor("#E04B3A") else Color.BLACK)
                    setBackgroundResource(R.drawable.bg_box)
                    setOnClickListener {
                        when (k) {
                            "⌫" -> if (typed.isNotEmpty()) typed = typed.dropLast(1)
                            "清" -> typed = ""
                            else -> if (typed.length < 4) typed += k
                        }
                        preview.text = "输入：$typed"
                    }
                }
                rl.addView(b, LinearLayout.LayoutParams(0, 0, 1f).apply { height = dp(48); setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            keypadBox.addView(rl)
        }

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(strokeBoard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)))
        content.addView(keypadBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(content)

        fun selectMode(keyboard: Boolean) {
            strokeBoard.visibility = if (keyboard) View.GONE else View.VISIBLE
            keypadBox.visibility = if (keyboard) View.VISIBLE else View.GONE
            tabWrite.isSelected = !keyboard
            tabKey.isSelected = keyboard
            tabWrite.setTextColor(if (!keyboard) 0xFFFFFFFF.toInt() else Color.BLACK)
            tabKey.setTextColor(if (keyboard) 0xFFFFFFFF.toInt() else Color.BLACK)
            tabWrite.setBackgroundResource(R.drawable.bg_box)
            tabKey.setBackgroundResource(R.drawable.bg_box)
        }
        val prefs = getSharedPreferences("kids_math_settings", MODE_PRIVATE)
        var keyboardMode = prefs.getString("blank_input_mode", "write") == "keypad"
        tabWrite.setOnClickListener {
            keyboardMode = false; prefs.edit().putString("blank_input_mode", "write").apply(); selectMode(false)
        }
        tabKey.setOnClickListener {
            keyboardMode = true; prefs.edit().putString("blank_input_mode", "keypad").apply(); selectMode(true)
        }
        selectMode(keyboardMode)

        // 底部：取消 / 确定
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        val btnClear = TextView(this).apply {
            text = "清空"; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setOnClickListener {
                if (keyboardMode) { typed = ""; preview.text = "输入：" } else strokeBoard.clear()
            }
        }
        val btnCancel = TextView(this).apply {
            text = "取消"; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setOnClickListener { dlg.dismiss() }
        }
        val btnOk = TextView(this).apply {
            text = "确定"; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE); setBackgroundResource(R.drawable.bg_box_inverse); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setOnClickListener {
                if (keyboardMode) {
                    if (typed.isEmpty()) return@setOnClickListener
                    view.setTyped(blankIdx, typed)
                } else {
                    if (strokeBoard.isEmpty()) return@setOnClickListener
                    view.setImage(blankIdx, strokeBoard.exportBitmap())
                }
                dlg.dismiss()
            }
        }
        btnRow.addView(btnClear, LinearLayout.LayoutParams(0, dp(44), 1f))
        btnRow.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        btnRow.addView(btnCancel, LinearLayout.LayoutParams(0, dp(44), 1f))
        btnRow.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        btnRow.addView(btnOk, LinearLayout.LayoutParams(0, dp(44), 2f))
        root.addView(btnRow)

        dlg.setContentView(root)
        dlg.show()
        val dm = resources.displayMetrics
        val w = minOf(dm.widthPixels - dp(24), dp(560))
        dlg.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新卷子？")
            .setMessage("当前这张卷子会替换成新生成的一套，手写内容和答案会重置。")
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
