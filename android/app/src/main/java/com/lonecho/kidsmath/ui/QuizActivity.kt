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
import com.lonecho.kidsmath.data.model.DefaultGrader
import com.lonecho.kidsmath.data.model.Question
import com.lonecho.kidsmath.data.model.Topic
import com.lonecho.kidsmath.data.model.Visual
import com.lonecho.kidsmath.data.registry.Subjects
import com.lonecho.kidsmath.data.store.Attempt
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.Settings
import com.lonecho.kidsmath.data.store.Sound
import java.io.File
import java.io.FileOutputStream

/**
 * 答题页 —— **整张卷子竖排、上下滑动，像考试卷子一样**（手机 / 平板同一份布局）：
 *
 *   一、填空 / 口算（共 10 题）
 *   1.  27 + 19 = （      ）      ← 题号 + 算式，答案写在后面
 *   2.  ...
 *
 * - 每道题右上角点「写」→ 弹出大手写板（直接用笔写）→ 离线神经网络识别成数字 → 自动填进括号里；
 *   不弹数字键盘、不弹系统键盘。
 * - 写完所有题 → 底部「交卷」→ 打分：每题 ✓/✗ + 正确答案 + 思路；错题留在卷子上。
 * - 顶部标题点一下 → 换一套新题；结算后可「再来一组 / 换一套 / 回首页」。
 * - 发送给家长：截整张卷子（含孩子填的答案）成 PNG，走系统分享。
 */
class QuizActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SUBJECT = "subject"
        const val EXTRA_SECTION = "section"
        const val EXTRA_TOPIC = "topic"
        const val EXTRA_COUNT = "count"
    }

    private lateinit var settings: Settings
    private lateinit var history: History
    private lateinit var classifier: MlpDigitClassifier

    private lateinit var subjectId: String
    private lateinit var sectionId: String
    private lateinit var topic: Topic
    private var count = 10

    private var questions: List<Question> = emptyList()
    /** 每题状态：0 未做 1 做对 2 做错（交卷后） */
    private var states: IntArray = IntArray(0)
    /** 孩子每题填的答案（识别结果） */
    private val answers = ArrayList<String>()
    /** 每道题在卷子上的题号视图、括号答案视图、对错标记、提示 */
    private val answerViews = ArrayList<TextView>()
    private val markViews = ArrayList<TextView>()
    private val hintViews = ArrayList<TextView>()

    private var submitted = false
    private var answeredCorrect = 0
    private var startedAt = 0L
    private var elapsedMs = 0L
    private var started = false

    private lateinit var tvTitle: TextView
    private lateinit var tvProgress: TextView
    private lateinit var tvStreak: TextView
    private lateinit var dots: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var sheetBox: LinearLayout
    private lateinit var btnSubmit: TextView
    private lateinit var btnHelper: TextView

    /** 当前正在手写的那道题的题号（-1 = 没有） */
    private var writingIndex = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setup()
        } catch (e: Throwable) {
            android.util.Log.e("KidsMath", "QuizActivity setup failed", e)
            Toast.makeText(this, "打开答题页失败：${e.javaClass.simpleName} ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun setup() {
        setContentView(R.layout.activity_quiz)
        Sound.init(this)
        settings = Settings(this)
        history = History(this)
        classifier = MlpDigitClassifier(this)

        subjectId = intent.getStringExtra(EXTRA_SUBJECT) ?: Subjects.MATH
        sectionId = intent.getStringExtra(EXTRA_SECTION) ?: Subjects.SEC_QUICK
        val topicKey = intent.getStringExtra(EXTRA_TOPIC) ?: "add100"
        count = intent.getIntExtra(EXTRA_COUNT, 10).coerceIn(1, 50)
        topic = Subjects.topic(subjectId, sectionId, topicKey)
            ?: Subjects.topicByKey(topicKey)
            ?: Topic(topicKey, subjectId, sectionId, topicKey, "", "")

        tvTitle = findViewById(R.id.q_title)
        tvProgress = findViewById(R.id.q_progress)
        tvStreak = findViewById(R.id.q_streak)
        dots = findViewById(R.id.q_dots)
        scroll = findViewById(R.id.q_scroll)
        sheetBox = findViewById(R.id.q_list)
        btnSubmit = findViewById(R.id.q_submit)
        btnHelper = findViewById(R.id.q_tab_pad)

        tvTitle.text = topic.title
        tvTitle.setOnClickListener { showRestartDialog() }
        findViewById<View>(R.id.q_share).setOnClickListener { shareScreen() }

        // 草稿本（可收起）
        val scratchPanel = findViewById<View>(R.id.q_scratch_panel)
        val scratchBoard = findViewById<ScratchView>(R.id.q_scratch_view)
        scratchBoard.onStrokeEnd = { _, bmp -> onStroke(writingIndex, bmp) }
        scratchBoard.clear()
        findViewById<View>(R.id.q_scratch_clear).setOnClickListener { scratchBoard.clear() }
        scratchBoard.setBackgroundResource(R.drawable.bg_answer_box)

        // 底部按钮：草稿本 / 交卷
        btnHelper.text = "草稿本"
        btnHelper.setOnClickListener {
            val show = scratchPanel.visibility != View.VISIBLE
            if (show) {
                writingIndex = -1; scratchBoard.clear(); btnSubmit.text = "交卷"
                ((scratchPanel as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.let { head ->
                    (head.getChildAt(0) as? TextView)?.text = "草稿本（写竖式/打草稿）"
                }
            }
            scratchPanel.visibility = if (show) View.VISIBLE else View.GONE
            btnHelper.isSelected = show
        }
        btnSubmit.text = "交卷"
        btnSubmit.setOnClickListener { onSubmitOrRestart() }

        startNewSet()
    }

    // ===================== 出题 + 画卷子 =====================

    private fun startNewSet() {
        val fresh = Subjects.generator.generate(topic, count)
        if (fresh.isEmpty()) {
            Toast.makeText(this, "这个题型暂时没有题目", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        questions = fresh
        states = IntArray(questions.size)
        answers.clear(); repeat(questions.size) { answers.add("") }
        answerViews.clear(); markViews.clear(); hintViews.clear()
        submitted = false
        answeredCorrect = 0
        started = true
        startedAt = System.currentTimeMillis()
        elapsedMs = 0
        writingIndex = -1

        drawSheet()
        updateHeader()
        bindDots()
        btnSubmit.text = "交卷"
        scroll.scrollTo(0, 0)
    }

    /** 画整张卷子（类似试卷版式）。 */
    private fun drawSheet() {
        sheetBox.removeAllViews()
        // 大题标题
        sheetBox.addView(TextView(this).apply {
            text = "一、${topic.title}（共 ${questions.size} 题）"
            textSize = 22f
            setTextColor(Color.BLACK)
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setPadding(0, dp(4), 0, dp(8))
        })
        for ((i, q) in questions.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
                gravity = Gravity.CENTER_VERTICAL
            }
            // 题号
            row.addView(TextView(this).apply {
                text = "${i + 1}."
                textSize = 24f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                gravity = Gravity.TOP
                setPadding(0, dp(4), dp(6), 0)
            }, LinearLayout.LayoutParams(dp(38), ViewGroup.LayoutParams.WRAP_CONTENT))

            // 题目 + 答案 + 标记
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            qRow.addView(TextView(this).apply {
                text = q.prompt
                textSize = if (isWordLike(q)) 24f else 30f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                setLineSpacing(dp(4).toFloat(), 1f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            val mark = TextView(this).apply {
                text = ""
                textSize = 26f
                setTextColor(Color.BLACK)
                setTextSize(26f)
                setPadding(dp(8), 0, 0, 0)
            }
            qRow.addView(mark, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            col.addView(qRow)

            // 表格 / 实物图（应用题）
            q.table?.forEach { t ->
                col.addView(TextView(this).apply {
                    text = t; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_box); setPadding(dp(10), dp(5), dp(10), dp(5))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
            }
            q.visual?.let { v -> col.addView(buildVisualRow(v)) }

            // 答案括号：点它 → 弹手写板
            val ansRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, 0) }
            ansRow.addView(TextView(this).apply { text = "答："; textSize = 20f; setTextColor(Color.BLACK) })
            val ans = TextView(this).apply {
                text = "（　　　　）"
                textSize = 26f
                setTextColor(Color.BLACK)
                setBackgroundResource(R.drawable.bg_answer_box)
                gravity = Gravity.CENTER
                minWidth = dp(140)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                isClickable = true
                setOnClickListener { openWriting(i) }
            }
            ansRow.addView(ans, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            ansRow.addView(TextView(this).apply {
                text = "  ✏️ 点这里手写"
                textSize = 16f
                setTextColor(0xFF444444.toInt())
            })
            col.addView(ansRow)

            val hint = TextView(this).apply {
                text = ""
                textSize = 18f
                setTextColor(Color.BLACK)
                setPadding(0, dp(4), 0, 0)
                visibility = View.GONE
            }
            col.addView(hint)

            row.addView(col)
            sheetBox.addView(row)

            answerViews.add(ans)
            markViews.add(mark)
            hintViews.add(hint)
        }
        // 卷尾
        sheetBox.addView(TextView(this).apply {
            text = "—— 共 ${questions.size} 题 ——"
            textSize = 16f; setTextColor(0xFF444444.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        })
    }

    /** 点了某道题的答案括号 → 弹出独立的手写板（大框）→ 写完一笔识别一次 → 确定填进括号。 */
    private fun openWriting(index: Int) {
        if (submitted) return
        if (index !in questions.indices) return
        writingIndex = index
        val q = questions[index]
        // 打开草稿本面板作为手写板（更大的写区）
        val panel = findViewById<View>(R.id.q_scratch_panel)
        panel.visibility = View.VISIBLE
        btnHelper.isSelected = true
        val board = findViewById<ScratchView>(R.id.q_scratch_view)
        board.clear()
        board.writable = true
        btnSubmit.text = "确定（第 ${index + 1} 题）"
        // 提示写到草稿本标题上
        ((panel as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.let { head ->
            (head.getChildAt(0) as? TextView)?.text = "第 ${index + 1} 题答案：${q.prompt.take(12)}"
        }
    }

    /** 一笔写完 → 离线识别 → 追加到正在写的那道题的答案、显示进括号。 */
    private fun onStroke(index: Int, bmp: Bitmap) {
        if (submitted) return
        if (index !in questions.indices) return
        if (states[index] == 1) return
        val (digit, conf) = classifier.classify(bmp)
        if (digit < 0) return
        val sb = StringBuilder(answers[index])
        if (conf < 0.55f) {
            // 置信度太低：不添加，提示
            Toast.makeText(this, "这一笔没认出来，再写一次", Toast.LENGTH_SHORT).show()
            return
        }
        if (sb.length >= 3) return
        sb.append(digit)
        answers[index] = sb.toString()
        answerViews[index].text = "（ ${sb} ）"
        answerViews[index].isSelected = sb.isNotEmpty()
    }

    // ===================== 顶部信息 =====================

    private fun updateHeader() {
        val done = answers.count { it.isNotEmpty() }
        tvProgress.text = "第 ${done.coerceAtMost(questions.size)} / ${questions.size} 题"
        tvStreak.text = if (submitted) "得分：$answeredCorrect / ${questions.size}" else ""
    }

    private fun bindDots() {
        dots.removeAllViews()
        val total = questions.size
        for (i in 0 until minOf(total, 20)) {
            val tv = TextView(this)
            tv.text = when {
                states[i] == 1 -> "■"
                states[i] == 2 -> "×"
                answers[i].isNotEmpty() -> "◐"
                else -> "□"
            }
            tv.textSize = 15f
            tv.setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(4)
            tv.layoutParams = lp
            dots.addView(tv)
        }
    }

    // ===================== 交卷 / 判题 =====================

    private fun onSubmitOrRestart() {
        if (submitted) { startNewSet(); return }
        // 如果正在写某道题（抽屉开着）：先把当前答案填好、收起
        if (writingIndex >= 0) {
            closeWriting()
            return
        }
        submitPaper()
    }

    private fun closeWriting() {
        writingIndex = -1
        val panel = findViewById<View>(R.id.q_scratch_panel)
        panel.visibility = View.GONE
        btnHelper.isSelected = false
        btnSubmit.text = "交卷"
    }

    private fun submitPaper() {
        if (submitted) return
        val blank = answers.count { it.isEmpty() }
        if (blank > 0) {
            AlertDialog.Builder(this)
                .setTitle("还有 $blank 题没写")
                .setMessage("确定要交卷吗？没写的题算错。")
                .setPositiveButton("交卷") { _, _ -> doSubmit() }
                .setNegativeButton("继续写", null)
                .show()
            return
        }
        doSubmit()
    }

    private fun doSubmit() {
        submitted = true
        if (started) elapsedMs += System.currentTimeMillis() - startedAt
        started = false
        answeredCorrect = 0
        for (i in questions.indices) {
            val q = questions[i]
            val mine = answers[i]
            val ok = mine.isNotEmpty() && DefaultGrader.check(q, mine)
            if (ok) {
                states[i] = 1
                answeredCorrect++
                markViews[i].text = "✓ 对"
            } else {
                states[i] = 2
                markViews[i].text = "✗ 错"
            }
            hintViews[i].visibility = View.VISIBLE
            hintViews[i].text = if (ok) "" else "正确答案：${q.answerText}　${q.hint ?: ""}"
            answerViews[i].text = "（ ${mine.ifEmpty { "没写" }} ）"
        }
        Sound.finish(this)
        updateHeader()
        bindDots()
        // 记录
        val total = questions.size
        val stars = when {
            answeredCorrect * 100 / total >= 90 -> 3
            answeredCorrect * 100 / total >= 70 -> 2
            else -> 1
        }
        history.add(Attempt(System.currentTimeMillis(), subjectId, sectionId, topic.key, answeredCorrect, total, total - answeredCorrect, (elapsedMs / 1000).toInt(), stars))
        history.bumpTotalCount()

        // 顶部给个结果条
        val starStr = "★".repeat(stars) + "☆".repeat(3 - stars)
        val pct = answeredCorrect * 100 / total
        val result = TextView(this).apply {
            text = "这一组完成！  $starStr\n答对 $answeredCorrect / $total 题　正确率 $pct%　用时 ${mmss((elapsedMs / 1000).toInt())}"
            textSize = 24f
            setTextColor(Color.BLACK)
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_box)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        sheetBox.addView(result, 0)
        scroll.scrollTo(0, 0)
        btnSubmit.text = "再来一组"
        closeWriting()
    }

    // ===================== 其它 =====================

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新题？")
            .setMessage("当前这张卷子的进度会清空，自动生成一套新的。")
            .setPositiveButton("换一套新题") { _, _ -> startNewSet() }
            .setNegativeButton("继续做", null)
            .show()
    }

    private fun shareScreen() {
        try {
            val target: View = sheetBox
            val w = maxOf(target.width, dp(300))
            val h = maxOf(target.height, dp(200))
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            target.draw(canvas)
            val dir = File(cacheDir, "share"); dir.mkdirs()
            val file = File(dir, "question.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, "${topic.title}：已答对 $answeredCorrect / ${questions.size} 题")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "截图失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun isWordLike(q: Question): Boolean =
        q.visual != null || q.table != null || topic.sectionId == Subjects.SEC_WORD

    private fun buildVisualRow(v: Visual): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(4), 0, dp(4)) }
        col.addView(emojiLine(v.emoji, v.topCount, v.topLabel))
        if (v.sign != null) col.addView(TextView(this).apply {
            text = v.sign; textSize = 22f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        if (v.bottomCount > 0) col.addView(emojiLine(v.emoji, v.bottomCount, v.bottomLabel ?: ""))
        else if (!v.bottomLabel.isNullOrEmpty()) col.addView(TextView(this).apply {
            text = v.bottomLabel; textSize = 16f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        return col
    }

    private fun emojiLine(emoji: String, n: Int, label: String): View {
        val ll = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val show = n.coerceAtMost(8)
        val sb = StringBuilder()
        repeat(show) { sb.append(emoji) }
        if (n > 8) sb.append(" ×$n")
        ll.addView(TextView(this).apply { text = sb.toString(); textSize = 22f; setTextColor(Color.BLACK) })
        ll.addView(TextView(this).apply { text = "  $label"; textSize = 15f; setTextColor(Color.BLACK); gravity = Gravity.CENTER_VERTICAL })
        return ll
    }

    private fun mmss(sec: Int): String = "%02d:%02d".format(sec / 60, sec % 60)
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
