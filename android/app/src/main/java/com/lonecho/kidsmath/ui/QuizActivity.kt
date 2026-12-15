package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import com.lonecho.kidsmath.ui.keyboard.NumberPad
import java.io.File
import java.io.FileOutputStream

/**
 * 答题页：出题 → 数字键盘输入 → 判题（答对下一题 / 答错重答+思路）→ 结算（星级/错题/再来一组/换一套/发送给家长）。
 *
 * 通用骨架，不写死数学：题目与键盘模式来自 [Topic]（InputMode），生成器来自 [Subjects]。
 * 墨水屏：不弹系统键盘（TextView 输入框 + 自带数字键盘）；每次交互只改必要的 View，无动画。
 */
class QuizActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_SUBJECT = "subject"
        const val EXTRA_SECTION = "section"
        const val EXTRA_TOPIC = "topic"
        const val EXTRA_COUNT = "count"
        const val EXTRA_AGAIN_WRONG = "again_wrong"

        private const val STATE_INPUT = "input"
        private const val STATE_WRONG = "wrong"
        private const val STATE_STREAK = "streak"
        private const val STATE_INDEX = "index"
        private const val STATE_CORRECT = "correct"
        private const val STATE_FIRST_TRY = "first_try"
        private const val STATE_ELAPSED = "elapsed"
    }

    private lateinit var settings: Settings
    private lateinit var history: History

    private lateinit var subjectId: String
    private lateinit var sectionId: String
    private lateinit var topic: Topic
    private var count = 10
    private var againWrong = false

    private var questions: List<Question> = emptyList()
    private var index = 0
    private var correctFirstTry = 0
    private var wrongThisQuestion = false
    private var streak = 0
    private var maxInputLen = 3

    private var input = StringBuilder()
    private var answering = false          // 当前题已答对，等「下一题」
    private var finished = false
    private var startedAt = 0L
    private var elapsedMs = 0L
    private var started = false

    /** 本局错题：题目、孩子第一次答的、正确答案 */
    private data class WrongItem(val question: Question, val childAnswer: String)
    private val wrongs = ArrayList<WrongItem>()

    private lateinit var tvTitle: TextView
    private lateinit var tvProgress: TextView
    private lateinit var tvStreak: TextView
    private lateinit var dots: LinearLayout
    private lateinit var tvPrompt: TextView
    private lateinit var tvInput: TextView
    private lateinit var tableBox: LinearLayout
    private lateinit var visualBox: LinearLayout
    private lateinit var feedback: LinearLayout
    private lateinit var fbTitle: TextView
    private lateinit var fbHint: TextView
    private lateinit var btnNext: TextView
    private lateinit var helpBox: LinearLayout
    private lateinit var helpText: TextView
    private lateinit var keypadBox: LinearLayout

    private val handler = Handler(Looper.getMainLooper())
    private val autoNext = Runnable { if (answering && !finished) goNext() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz)
        Sound.init(this)
        settings = Settings(this)
        history = History(this)

        subjectId = intent.getStringExtra(EXTRA_SUBJECT) ?: Subjects.MATH
        sectionId = intent.getStringExtra(EXTRA_SECTION) ?: Subjects.SEC_QUICK
        val topicKey = intent.getStringExtra(EXTRA_TOPIC) ?: "add100"
        count = intent.getIntExtra(EXTRA_COUNT, 10).coerceIn(1, 50)
        againWrong = intent.getBooleanExtra(EXTRA_AGAIN_WRONG, false)

        topic = Subjects.topic(subjectId, sectionId, topicKey)
            ?: Subjects.topicByKey(topicKey)
            ?: Topic(topicKey, subjectId, sectionId, topicKey, "", "")
        maxInputLen = topic.maxInputLen

        bindViews()
        buildKeypad()

        tvTitle.text = topic.title
        tvTitle.setOnClickListener { showRestartDialog() }

        btnNext.setOnClickListener {
            handler.removeCallbacks(autoNext)
            if (answering) goNext()
        }
        findViewById<View>(R.id.q_share).setOnClickListener { shareScreen() }
        helpBox.findViewById<View>(R.id.q_help_close).setOnClickListener {
            helpBox.visibility = View.GONE
        }

        if (savedInstanceState != null) {
            // 旋转后恢复（题目重新生成同一局不方便，保持状态字段；题目出新的也可以）
            input = StringBuilder(savedInstanceState.getString(STATE_INPUT, ""))
            wrongThisQuestion = savedInstanceState.getBoolean(STATE_WRONG, false)
            streak = savedInstanceState.getInt(STATE_STREAK, 0)
            index = savedInstanceState.getInt(STATE_INDEX, 0)
            correctFirstTry = savedInstanceState.getInt(STATE_CORRECT, 0)
            elapsedMs = savedInstanceState.getLong(STATE_ELAPSED, 0)
            started = true
            startNewSet()
        } else {
            startNewSet()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_INPUT, input.toString())
        outState.putBoolean(STATE_WRONG, wrongThisQuestion)
        outState.putInt(STATE_STREAK, streak)
        outState.putInt(STATE_INDEX, index)
        outState.putInt(STATE_CORRECT, correctFirstTry)
        outState.putLong(STATE_ELAPSED, elapsedMs)
    }

    override fun onPause() {
        super.onPause()
        if (started && !finished) elapsedMs += System.currentTimeMillis() - startedAt
        handler.removeCallbacks(autoNext)
    }

    override fun onResume() {
        super.onResume()
        if (started && !finished) startedAt = System.currentTimeMillis()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(autoNext)
    }

    private fun bindViews() {
        tvTitle = findViewById(R.id.q_title)
        tvProgress = findViewById(R.id.q_progress)
        tvStreak = findViewById(R.id.q_streak)
        dots = findViewById(R.id.q_dots)
        tvPrompt = findViewById(R.id.q_prompt)
        tvInput = findViewById(R.id.q_input)
        tableBox = findViewById(R.id.q_table)
        visualBox = findViewById(R.id.q_visual)
        feedback = findViewById(R.id.q_feedback)
        fbTitle = findViewById(R.id.q_feedback_title)
        fbHint = findViewById(R.id.q_feedback_hint)
        btnNext = findViewById(R.id.q_next)
        helpBox = findViewById(R.id.q_help)
        helpText = findViewById(R.id.q_help_text)
        keypadBox = findViewById(R.id.q_keypad)
    }

    // ===================== 出题 =====================

    /** 开始新的一套（生成新题）。 */
    private fun startNewSet() {
        val fresh = Subjects.generator.generate(topic, count)
        if (fresh.isEmpty()) {
            Toast.makeText(this, "这个题型暂时没有题目", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        questions = fresh
        index = index.coerceIn(0, questions.size - 1)
        correctFirstTry = 0
        wrongs.clear()
        streak = 0
        wrongThisQuestion = false
        answering = false
        finished = false
        input.clear()
        started = true
        startedAt = System.currentTimeMillis()
        elapsedMs = 0L
        showQuestion()
    }

    private fun goNext() {
        handler.removeCallbacks(autoNext)
        if (index + 1 >= questions.size) {
            finishSet()
        } else {
            index++
            input.clear()
            wrongThisQuestion = false
            answering = false
            streak = 0
            showQuestion()
        }
    }

    private fun showQuestion() {
        val q = questions[index]
        answering = false
        wrongThisQuestion = false
        feedback.visibility = View.GONE
        helpBox.visibility = View.GONE
        tvStreak.text = if (streak > 0) "连对 $streak 题" else ""
        tvProgress.text = "第 ${index + 1} / ${questions.size} 题"
        buildDots()
        renderPrompt(q)
        renderTable(q)
        renderVisual(q.visual)
        renderInput()
        // 键盘可用
        keypadEnabled(true)
    }

    private fun renderPrompt(q: Question) {
        tvPrompt.text = q.prompt
        tvPrompt.textSize = if (topic.sectionId == Subjects.SEC_WORD || q.visual != null || q.table != null) 28f else 46f
    }

    private fun renderTable(q: Question) {
        tableBox.removeAllViews()
        val t = q.table ?: run { tableBox.visibility = View.GONE; return }
        tableBox.visibility = View.VISIBLE
        for (row in t) {
            val tv = TextView(this)
            tv.text = row
            tv.textSize = 22f
            tv.setTextColor(Color.BLACK)
            tv.gravity = Gravity.CENTER
            tv.setPadding(dp(10), dp(8), dp(10), dp(8))
            tv.setBackgroundResource(R.drawable.bg_box)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = dp(6)
            tv.layoutParams = lp
            tableBox.addView(tv)
        }
    }

    private fun renderVisual(v: Visual?) {
        visualBox.removeAllViews()
        if (v == null) {
            visualBox.visibility = View.GONE
            return
        }
        visualBox.visibility = View.VISIBLE
        // 第一行
        visualBox.addView(emojiLine(v.emoji, v.topCount, v.topLabel))
        if (v.sign != null) {
            val tv = TextView(this)
            tv.text = v.sign
            tv.textSize = 26f
            tv.setTextColor(Color.BLACK)
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, dp(4), 0, dp(4))
            visualBox.addView(tv)
        }
        if (v.bottomCount > 0) {
            visualBox.addView(emojiLine(v.emoji, v.bottomCount, v.bottomLabel ?: ""))
        } else if (!v.bottomLabel.isNullOrEmpty()) {
            val tv = TextView(this)
            tv.text = v.bottomLabel
            tv.textSize = 18f
            tv.setTextColor(Color.BLACK)
            tv.gravity = Gravity.CENTER
            visualBox.addView(tv)
        }
    }

    private fun emojiLine(emoji: String, n: Int, label: String): View {
        val ll = LinearLayout(this)
        ll.orientation = LinearLayout.HORIZONTAL
        ll.gravity = Gravity.CENTER
        val show = n.coerceAtMost(10)
        val sb = StringBuilder()
        repeat(show) { sb.append(emoji) }
        if (n > 10) sb.append(" ×$n")
        val tv = TextView(this)
        tv.text = sb.toString()
        tv.textSize = 30f
        tv.setTextColor(Color.BLACK)
        ll.addView(tv)
        val lab = TextView(this)
        lab.text = "  $label"
        lab.textSize = 18f
        lab.setTextColor(Color.BLACK)
        lab.gravity = Gravity.CENTER_VERTICAL
        ll.addView(lab)
        return ll
    }

    private fun renderInput() {
        tvInput.text = input.toString()
    }

    private fun buildDots() {
        dots.removeAllViews()
        val total = questions.size
        val show = minOf(total, 20)
        for (i in 0 until show) {
            val tv = TextView(this)
            tv.text = if (i <= index) "■" else "□"
            tv.textSize = 14f
            tv.setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(4)
            tv.layoutParams = lp
            dots.addView(tv)
        }
        if (total > show) {
            val tv = TextView(this)
            tv.text = "…"
            tv.textSize = 14f
            tv.setTextColor(Color.BLACK)
            dots.addView(tv)
        }
    }

    // ===================== 输入 / 判题 =====================

    private fun onDigit(d: Char) {
        if (answering || finished) return
        if (input.length >= maxInputLen) return
        if (input.isEmpty() && d == '0') {
            // 允许输入 0（答案可能是 0），但不允许 "000"
        }
        input.append(d)
        tvInput.text = input.toString()
    }

    private fun onBackspace() {
        if (answering || finished) return
        if (input.isNotEmpty()) {
            input.deleteCharAt(input.length - 1)
            tvInput.text = input.toString()
        }
    }

    private fun onConfirm() {
        if (answering || finished) return
        val typed = input.toString()
        if (typed.isEmpty()) {
            helpBox.visibility = View.VISIBLE
            helpText.text = "先输入答案，再点「确定」"
            return
        }
        val q = questions[index]
        val ok = DefaultGrader.check(q, typed)
        if (ok) {
            Sound.correct(this)
            if (!wrongThisQuestion) {
                correctFirstTry++
            }
            streak++
            answering = true
            keypadEnabled(false)
            feedback.visibility = View.VISIBLE
            fbTitle.text = if (wrongThisQuestion) "✓ 答对了" else "✓ 答对了！"
            fbHint.text = if (wrongThisQuestion) "这一题刚才答错过，记住它哦" else ""
            fbHint.visibility = if (fbHint.text.isEmpty()) View.GONE else View.VISIBLE
            btnNext.text = if (index + 1 >= questions.size) "看结果" else "下一题"
            tvStreak.text = if (streak > 1) "连对 $streak 题" else ""
            // 做对不自动跳（墨水屏防误触 + 有的孩子要回味）；点「下一题」继续
        } else {
            Sound.wrong(this)
            if (!wrongThisQuestion) {
                wrongThisQuestion = true
                wrongs.add(WrongItem(q, typed))
            }
            keypadEnabled(true)
            feedback.visibility = View.VISIBLE
            fbTitle.text = "✗ 答错了，正确答案是 ${q.answerText}"
            fbHint.text = q.hint ?: "再想一想，用竖式算一算"
            fbHint.visibility = View.VISIBLE
            btnNext.text = "重新答这一题"
            // 清空输入，重答
            input.clear()
            tvInput.text = ""
        }
    }

    private fun keypadEnabled(enabled: Boolean) {
        setEnabledRecursive(keypadBox, enabled)
    }

    private fun setEnabledRecursive(v: View, enabled: Boolean) {
        if (v is TextView) {
            v.alpha = if (enabled) 1f else 0.45f
        }
        v.isEnabled = enabled
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) setEnabledRecursive(v.getChildAt(i), enabled)
        }
    }

    private fun buildKeypad() {
        when (topic.inputMode) {
            com.lonecho.kidsmath.data.model.InputMode.NUMERIC -> {
                NumberPad(
                    keypadBox,
                    onDigit = { onDigit(it) },
                    onBackspace = { onBackspace() },
                    onConfirm = { onConfirm() },
                ).build()
            }
            else -> {
                // 以后语文 CHOICE / PINYIN 等键盘在这里装配
                val tv = TextView(this)
                tv.text = "这个题型的键盘还没做好"
                tv.gravity = Gravity.CENTER
                keypadBox.addView(tv)
            }
        }
    }

    // ===================== 结算 =====================

    private fun finishSet() {
        if (finished) return
        finished = true
        answering = false
        keypadEnabled(false)
        if (started) elapsedMs += System.currentTimeMillis() - startedAt
        started = false
        handler.removeCallbacks(autoNext)

        val total = questions.size
        val stars = when {
            correctFirstTry * 100 / total >= 90 -> 3
            correctFirstTry * 100 / total >= 70 -> 2
            else -> 1
        }
        val dur = (elapsedMs / 1000).toInt()

        history.add(
            Attempt(
                time = System.currentTimeMillis(),
                subjectId = subjectId,
                sectionId = sectionId,
                topicKey = topic.key,
                correct = correctFirstTry,
                total = total,
                wrong = total - correctFirstTry,
                durationSec = dur,
                stars = stars,
            )
        )
        history.bumpTotalCount()
        Sound.finish(this)

        showResult(correctFirstTry, total, dur, stars)
    }

    private fun showResult(correct: Int, total: Int, durSec: Int, stars: Int) {
        // 用反馈区展示结算（简单可靠）
        helpBox.visibility = View.GONE
        feedback.visibility = View.VISIBLE
        val starStr = "★".repeat(stars) + "☆".repeat(3 - stars)
        fbTitle.text = "这一组完成！  $starStr"
        val pct = if (total == 0) 0 else correct * 100 / total
        val lines = StringBuilder()
        lines.append("答对 $correct / $total 题   正确率 $pct%   用时 ${mmss(durSec)}\n")
        if (wrongs.isNotEmpty()) {
            lines.append("\n错题回顾：\n")
            for ((i, w) in wrongs.withIndex()) {
                lines.append("${i + 1}. ${w.question.prompt}\n")
                lines.append("   你答 ${w.childAnswer}，正确 ${w.question.answerText}")
                if (w.question.hint != null) lines.append("（${w.question.hint}）")
                lines.append("\n")
            }
        } else {
            lines.append("\n全部答对，太棒了！")
        }
        fbHint.text = lines.toString()
        fbHint.visibility = View.VISIBLE
        btnNext.text = "再来一组"
        btnNext.setOnClickListener {
            // 恢复原监听、开新一组同题型
            btnNext.setOnClickListener { if (answering) goNext() }
            answerListenerRestore()
            restartSameTopic()
        }

        // 结算页额外按钮：换一套（新题）、回首页
        addResultButtons(correct, total)
    }

    private fun answerListenerRestore() {
        btnNext.setOnClickListener {
            handler.removeCallbacks(autoNext)
            if (answering) goNext()
        }
    }

    private fun addResultButtons(correct: Int, total: Int) {
        // 清除旧的结果按钮容器
        val old = findViewById<View?>(R.id.q_result_buttons)
        if (old != null) (old.parent as? ViewGroup)?.removeView(old)
        val box = LinearLayout(this)
        box.id = R.id.q_result_buttons
        box.orientation = LinearLayout.VERTICAL
        val host = feedback
        val btnNew = TextView(this)
        btnNew.text = "换一套题目（自动生成新的）"
        btnNew.textSize = 20f
        btnNew.gravity = Gravity.CENTER
        btnNew.setTextColor(Color.BLACK)
        btnNew.setBackgroundResource(R.drawable.bg_box)
        btnNew.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
        btnNew.setOnClickListener { restartWithNewSet() }
        box.addView(btnNew)

        val btnHome = TextView(this)
        btnHome.text = "回首页"
        btnHome.textSize = 20f
        btnHome.gravity = Gravity.CENTER
        btnHome.setTextColor(Color.BLACK)
        btnHome.setBackgroundResource(R.drawable.bg_box)
        btnHome.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
        btnHome.setOnClickListener { finish() }
        box.addView(btnHome)
        host.addView(box)
    }

    /** 再来一组：同题型，重新生成一套新题。 */
    private fun restartSameTopic() {
        cleanResultUI()
        index = 0
        startNewSet()
    }

    private fun restartWithNewSet() {
        cleanResultUI()
        index = 0
        startNewSet()
    }

    private fun cleanResultUI() {
        findViewById<View?>(R.id.q_result_buttons)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        feedback.visibility = View.GONE
        answering = false
        finished = false
        keypadEnabled(true)
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("重新开始？")
            .setMessage("当前这一组的进度会清空，重新生成一套题。")
            .setPositiveButton("换一套新题") { _, _ ->
                cleanResultUI()
                index = 0
                startNewSet()
            }
            .setNegativeButton("继续做") { _, _ -> }
            .show()
    }

    // ===================== 发送给家长（v1：本地生成 PNG + 系统分享） =====================

    private fun shareScreen() {
        try {
            val lin = feedback
            if (feedback.visibility == View.VISIBLE && finished) {
                // 结算页：截结算区 + 题目区
            }
            val root = findViewById<View>(R.id.q_content)
            val bmp = Bitmap.createBitmap(
                maxOf(root.width, dp(300)), maxOf(root.height, dp(200)), Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            root.draw(canvas)
            val dir = File(cacheDir, "share")
            dir.mkdirs()
            val file = File(dir, "question.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, "第 ${index + 1}/${questions.size} 题，对 $correctFirstTry 题")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "截图失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun mmss(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "%02d:%02d".format(m, s)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
