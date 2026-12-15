package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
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
 * 答题页 —— 手机 / 平板同一套逻辑，**直接用笔写答案**（不弹数字键盘按钮）：
 *
 * - 手机（竖屏）：一题一屏 → 题目在上，下面是大大的手写答题板（ScratchView），写完点底部「确定」。
 * - 平板（宽 ≥ 600dp）：整张卷子竖着排（第 1 题、第 2 题…），每题下面一个手写答题框；
 *   右边是草稿本（可写竖式），底部「确定 / 清空」对应当前题。
 * - 手写怎么变成数字：用一个 1×1 透明的 EditText 接在手写板下面，
 *   写字时点到它 → 系统手写输入法（娃的平板装了手写）把手写字识别成数字填进来；
 *   没有手写输入法就退化用系统键盘，同样不显示数字键盘按钮。
 * - 写完不自动提交，点「确定」判；答对下一题，答错显示正确答案 + 思路，清空重写，必须改对才过。
 * - 换题：点标题 → 换一套新题；结算页：再来一组 / 换一套 / 回首页。
 * - 发送给家长：截整张卷子（或当前题）成 PNG，走系统分享。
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

    private lateinit var subjectId: String
    private lateinit var sectionId: String
    private lateinit var topic: Topic
    private var count = 10
    private var singleMode = true

    private var questions: List<Question> = emptyList()
    private var activeIndex = 0

    /** 每题状态：0 未做 1 一次答对 2 错过后改对 3 错着（还没答对） */
    private var states: IntArray = IntArray(0)
    private val childAnswers = ArrayList<String>()   // 第一次提交的答案（错题回顾/截图用）
    private val rows = ArrayList<RowViews>()

    private var answeredCorrect = 0
    private var wrongCount = 0
    private var streak = 0

    private var startedAt = 0L
    private var elapsedMs = 0L
    private var started = false
    private var finished = false

    /** 每题的手写板（平板卷子每题一个；手机只有 activeIndex 那个） */
    private val boards = ArrayList<ScratchView>()
    /** 每题的隐藏识别结果 EditText */
    private val receivers = ArrayList<EditText>()

    private class RowViews(
        val question: Question,
        val mark: TextView,
        val recognized: TextView,
        val hint: TextView,
        val card: LinearLayout,
    )

    private lateinit var tvTitle: TextView
    private lateinit var tvProgress: TextView
    private lateinit var tvStreak: TextView
    private lateinit var dots: LinearLayout
    private lateinit var tvPrompt: TextView
    private lateinit var tableBox: LinearLayout
    private lateinit var visualBox: LinearLayout
    private lateinit var etInput: EditText
    private lateinit var tvRecognized: TextView
    private lateinit var feedback: LinearLayout
    private lateinit var fbTitle: TextView
    private lateinit var fbHint: TextView
    private lateinit var btnNext: TextView
    private lateinit var helpBox: LinearLayout
    private lateinit var helpText: TextView
    private lateinit var scratchBoard: ScratchView       // 手机的单题手写板（平板是每题一个）
    private lateinit var scratchPanel: View
    private lateinit var scratchView: ScratchView        // 平板的右侧草稿本
    private var tabClear: TextView? = null
    private var tabSubmit: TextView? = null
    private val handler = Handler(Looper.getMainLooper())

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

        val list = findViewById<LinearLayout?>(R.id.q_list)
        singleMode = list == null || resources.configuration.smallestScreenWidthDp < 600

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

        tvTitle.text = topic.title
        tvTitle.setOnClickListener { showRestartDialog() }
        findViewById<View>(R.id.q_share).setOnClickListener { shareScreen() }

        if (singleMode) {
            tvPrompt = findViewById(R.id.q_prompt)
            tableBox = findViewById(R.id.q_table)
            visualBox = findViewById(R.id.q_visual)
            etInput = findViewById(R.id.q_input)
            tvRecognized = findViewById(R.id.q_recognized)
            feedback = findViewById(R.id.q_feedback)
            fbTitle = findViewById(R.id.q_feedback_title)
            fbHint = findViewById(R.id.q_feedback_hint)
            btnNext = findViewById(R.id.q_next)
            helpBox = findViewById(R.id.q_help)
            helpText = findViewById(R.id.q_help_text)
            scratchBoard = findViewById(R.id.q_scratch_view)
            scratchBoard.onChanged = { }
            // 底部按钮：清空 / 确定
            tabClear = findViewById(R.id.q_tab_pad)
            tabSubmit = findViewById(R.id.q_submit)
            tabClear?.text = "清空"
            tabClear?.setOnClickListener { clearAnswer() }
            tabSubmit?.setOnClickListener { onConfirm() }
            btnNext.setOnClickListener { onNextButton() }
            helpBox.findViewById<View>(R.id.q_help_close).setOnClickListener { helpBox.visibility = View.GONE }

            setupReceiver(etInput, 0)
        } else {
            scratchView = findViewById(R.id.q_scratch_view)
            scratchPanel = findViewById(R.id.q_scratch_panel)
            scratchView.clear()
            findViewById<View>(R.id.q_scratch_clear).setOnClickListener { scratchView.clear() }
            tabSubmit = findViewById(R.id.q_submit)
            tabSubmit?.text = "确定"
            tabSubmit?.setOnClickListener { onConfirm() }
        }

        prepareQuestions()
        if (singleMode) showSingleQuestion() else renderSheet()
        updateHeader()
        bindDots()
    }

    // ===================== 手写识别入口 =====================

    /**
     * 把一块手写板和它下面的透明输入框绑起来：
     * 写 → 清空输入框并点它 → 系统手写输入法识别 → 文本回到输入框 → 显示在「写的是：X」上。
     * 不弹系统软键盘（imeOptions flagNoExtractUi + showSoftInputOnFocus=false）。
     */
    private fun setupReceiver(et: EditText, index: Int) {
        et.showSoftInputOnFocus = false
        et.alpha = 0f
        et.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString()?.trim() ?: ""
                onRecognized(index, text)
            }
        })
        et.setOnClickListener { openHandwriting(index) }
    }

    /** 写字时调：清空接收框并让它请求焦点 → 手写输入法接管。 */
    private fun openHandwriting(index: Int) {
        if (finished) return
        if (index !in receivers.indices) return
        val et = receivers[index]
        if (et.text.toString().isNotEmpty()) et.setText("")
        et.requestFocus()
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
        } catch (_: Exception) {
        }
        if (singleMode) {
            activeIndex = index
        } else {
            activeIndex = index; highlightRow(index)
        }
    }

    /** 手写输入法识别出结果（或系统键盘输入）→ 显示到「写的是：X」。 */
    private fun onRecognized(index: Int, text: String) {
        if (index in rows.indices) {
            rows[index].recognized.text = if (text.isEmpty()) "" else "写的是：$text"
        }
        if (singleMode && index == activeIndex) {
            tvRecognized.text = if (text.isEmpty()) "" else "写的是：$text"
        }
    }

    // ===================== 题目准备 =====================

    private fun prepareQuestions() {
        val fresh = Subjects.generator.generate(topic, count)
        if (fresh.isEmpty()) {
            Toast.makeText(this, "这个题型暂时没有题目", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        questions = fresh
        val n = questions.size
        states = IntArray(n)
        childAnswers.clear(); repeat(n) { childAnswers.add("") }
        rows.clear(); boards.clear(); receivers.clear()
        if (singleMode) {
            for (q in questions) rows.add(RowViews(q, TextView(this), TextView(this), TextView(this), LinearLayout(this)))
            boards.add(scratchBoard)
            receivers.add(etInput)
        } else {
            val list = findViewById<LinearLayout>(R.id.q_list)
            list.removeAllViews()
            list.addView(TextView(this).apply {
                text = "${topic.title} · 共 ${questions.size} 题（每题下面直接用手写答案）"
                textSize = 17f; setTextColor(0xFF444444.toInt()); setPadding(dp(4), 0, dp(4), dp(8))
            })
            for ((i, q) in questions.withIndex()) {
                val rv = createSheetRow(i, q)
                rows.add(rv)
                list.addView(rv.card)
            }
        }
        started = true
        startedAt = System.currentTimeMillis()
        elapsedMs = 0L
    }

    /** 平板卷子模式：一题一张卡片 + 手写答题框。 */
    private fun createSheetRow(index: Int, q: Question): RowViews {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(TextView(this).apply {
            text = "第 ${index + 1} 题"; textSize = 20f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val mark = TextView(this).apply {
            text = ""; textSize = 20f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD); gravity = Gravity.END
        }
        head.addView(mark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(head)

        card.addView(TextView(this).apply {
            text = q.prompt
            textSize = if (isWordLike(q)) 26f else 34f
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setTextColor(Color.BLACK)
            setPadding(0, dp(6), 0, 0)
            setLineSpacing(dp(4).toFloat(), 1f)
        })
        q.table?.forEach { row ->
            card.addView(TextView(this).apply {
                text = row; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_box); setPadding(dp(10), dp(5), dp(10), dp(5))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        }
        q.visual?.let { v ->
            card.addView(buildVisualRow(v), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        }

        // 手写答题框（直接用笔写）
        val board = ScratchView(this).apply {
            setBackgroundResource(R.drawable.bg_answer_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(130)).apply { topMargin = dp(8) }
        }
        board.onChanged = { openHandwriting(index) }
        board.setOnClickListener { openHandwriting(index) }
        card.addView(board)
        boards.add(board)

        // 透明识别框（占 1px，不显示）
        val recv = EditText(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 1)
            alpha = 0f
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        card.addView(recv)
        receivers.add(recv)
        setupReceiver(recv, index)

        val recognized = TextView(this).apply {
            text = ""; textSize = 16f; setTextColor(0xFF444444.toInt()); setPadding(0, dp(2), 0, 0)
        }
        card.addView(recognized)

        val hint = TextView(this).apply {
            text = ""; textSize = 17f; setTextColor(Color.BLACK); setPadding(0, dp(4), 0, 0); visibility = View.GONE
        }
        card.addView(hint)
        return RowViews(q, mark, recognized, hint, card)
    }

    private fun isWordLike(q: Question): Boolean =
        q.visual != null || q.table != null || topic.sectionId == Subjects.SEC_WORD

    private fun buildVisualRow(v: Visual): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        col.addView(emojiLine(v.emoji, v.topCount, v.topLabel))
        if (v.sign != null) {
            col.addView(TextView(this).apply {
                text = v.sign; textSize = 22f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, dp(2))
            })
        }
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
        ll.addView(TextView(this).apply { text = sb.toString(); textSize = 24f; setTextColor(Color.BLACK) })
        ll.addView(TextView(this).apply { text = "  $label"; textSize = 16f; setTextColor(Color.BLACK); gravity = Gravity.CENTER_VERTICAL })
        return ll
    }

    // ===================== 平板：卷子 =====================

    private fun renderSheet() {
        // 题目已在 prepareQuestions 里建好
    }

    private fun highlightRow(index: Int) {
        activeIndex = index
        tvProgress.text = "第 ${index + 1} / ${questions.size} 题"
        val row = rows.getOrNull(index) ?: return
        try {
            val sc = findViewById<ScrollView>(R.id.q_scroll)
            sc.post { sc.scrollTo(0, (row.card.top - dp(8)).coerceAtLeast(0)) }
        } catch (_: Exception) {
        }
    }

    private fun updateRowState(i: Int) {
        if (i !in rows.indices) return
        val r = rows[i]
        r.mark.text = when (states[i]) {
            1, 2 -> "✓ 对"
            3 -> "✗ 错"
            else -> ""
        }
        r.hint.visibility = if (states[i] == 3) View.VISIBLE else View.GONE
        if (states[i] == 3) r.hint.text = "正确答案是 ${r.question.answerText}　${r.question.hint ?: "再想想"}"
    }

    // ===================== 手机：单题 =====================

    private fun showSingleQuestion() {
        val i = activeIndex.coerceIn(0, questions.size - 1)
        val q = questions[i]
        tvPrompt.text = q.prompt
        tvPrompt.textSize = if (isWordLike(q)) 26f else 44f
        tableBox.removeAllViews()
        tableBox.visibility = if (q.table != null) View.VISIBLE else View.GONE
        q.table?.forEach { row ->
            tableBox.addView(TextView(this).apply {
                text = row; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_box); setPadding(dp(10), dp(5), dp(10), dp(5))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
        }
        visualBox.removeAllViews()
        if (q.visual != null) {
            visualBox.visibility = View.VISIBLE
            visualBox.addView(buildVisualRow(q.visual))
        } else visualBox.visibility = View.GONE

        tvRecognized.text = if (childAnswers[i].isNotEmpty() && (states[i] == 1 || states[i] == 2)) "写的是：${childAnswers[i]}" else ""
        val st = states[i]
        when (st) {
            3 -> {
                feedback.visibility = View.VISIBLE
                fbTitle.text = "✗ 答错了，正确答案是 ${q.answerText}"
                fbHint.text = q.hint ?: "再想一想，用竖式算一算"
                fbHint.visibility = View.VISIBLE
                btnNext.text = "重新写这一题"
            }
            1, 2 -> {
                feedback.visibility = View.VISIBLE
                fbTitle.text = "✓ 答对了！"
                fbHint.text = if (st == 2) "这一题刚才答错过，记住它哦" else ""
                fbHint.visibility = if (fbHint.text.isEmpty()) View.GONE else View.VISIBLE
                btnNext.text = if (i + 1 >= questions.size) "看结果" else "下一题"
            }
            else -> feedback.visibility = View.GONE
        }
        updateHeader()
        bindDots()
    }

    private fun updateHeader() {
        tvProgress.text = "第 ${activeIndex + 1} / ${questions.size} 题"
        tvStreak.text = if (streak > 0) "连对 $streak 题" else ""
    }

    private fun bindDots() {
        dots.removeAllViews()
        val total = questions.size
        val show = minOf(total, 20)
        for (i in 0 until show) {
            val tv = TextView(this)
            tv.text = when (states[i]) { 1, 2 -> "■"; 3 -> "×"; else -> if (i == activeIndex) "▶" else "□" }
            tv.textSize = 15f
            tv.setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(4)
            tv.layoutParams = lp
            dots.addView(tv)
        }
    }

    // ===================== 提交 / 清空 / 下一题 =====================

    private fun currentAnswerText(): String {
        val i = currentTarget()
        if (i !in receivers.indices) return ""
        return receivers[i].text.toString().trim()
    }

    private fun currentTarget(): Int = activeIndex

    /** 清空当前题的答题板 + 识别结果。 */
    private fun clearAnswer(i: Int = currentTarget()) {
        if (i !in boards.indices) return
        boards[i].clear()
        if (i in receivers.indices) receivers[i].setText("")
        if (i in rows.indices) rows[i].recognized.text = ""
        if (singleMode) tvRecognized.text = ""
    }

    private fun onConfirm() {
        if (finished) return
        val i = currentTarget()
        submitAnswer(i, currentAnswerText())
    }

    private fun submitAnswer(index: Int, typedRaw: String) {
        try {
            submitAnswerInner(index, typedRaw)
        } catch (e: Exception) {
            Toast.makeText(this, "出错了：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun submitAnswerInner(index: Int, typedRaw: String) {
        if (finished) return
        val typed = typedRaw.trim()
        val q = questions[index]
        if (typed.isEmpty()) {
            if (singleMode) {
                helpBox.visibility = View.VISIBLE
                helpText.text = "先在框里写出答案，再点「确定」"
            } else {
                Toast.makeText(this, "先在框里写出答案，再点「确定」", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (states[index] == 1 || states[index] == 2) return
        val ok = DefaultGrader.check(q, typed)
        if (ok) {
            Sound.correct(this)
            if (states[index] != 3) {
                states[index] = 1
                answeredCorrect++
                streak++
            } else {
                states[index] = 2
            }
            if (childAnswers[index].isEmpty()) childAnswers[index] = typed
            if (singleMode) {
                showSingleQuestion()
            } else {
                rows[index].recognized.text = "写的是：$typed"
                updateRowState(index)
                val nxt = nextUnanswered(index)
                if (nxt >= 0) {
                    activeIndex = nxt
                    clearBoardFor(nxt)
                    highlightRow(nxt)
                } else {
                    finishSet()
                }
            }
            updateHeader()
            bindDots()
        } else {
            Sound.wrong(this)
            if (states[index] == 0) {
                states[index] = 3
                wrongCount++
                childAnswers[index] = typed
                streak = 0
            }
            if (singleMode) {
                showSingleQuestion()
                // 清空手写板与识别结果，等重写
                clearAnswer(index)
            } else {
                rows[index].recognized.text = "写的是：$typed（不对）"
                updateRowState(index)
                clearAnswer(index)
                activeIndex = index
                highlightRow(index)
            }
        }
    }

    private fun nextUnanswered(from: Int): Int {
        for (k in 1..questions.size) {
            val j = (from + k) % questions.size
            if (states[j] != 1 && states[j] != 2) return j
        }
        return -1
    }

    private fun clearBoardFor(i: Int) {
        if (i in rows.indices) rows[i].recognized.text = ""
        boards.getOrNull(i)?.clear()
        receivers.getOrNull(i)?.setText("")
    }

    private fun onNextButton() {
        if (finished) { restartWithNewSet(); return }
        val i = activeIndex
        if (states[i] == 3) {
            // 重新写这一题
            clearAnswer(i)
            showSingleQuestion()
            return
        }
        if (states[i] == 1 || states[i] == 2) {
            if (i + 1 >= questions.size) finishSet()
            else {
                activeIndex = i + 1
                clearAnswer(activeIndex)
                showSingleQuestion()
            }
        }
    }

    // ===================== 结算 =====================

    private fun finishSet() {
        if (finished) return
        finished = true
        if (started) elapsedMs += System.currentTimeMillis() - startedAt
        started = false
        val total = questions.size
        val correct = answeredCorrect
        val stars = when {
            correct * 100 / total >= 90 -> 3
            correct * 100 / total >= 70 -> 2
            else -> 1
        }
        val dur = (elapsedMs / 1000).toInt()
        history.add(Attempt(System.currentTimeMillis(), subjectId, sectionId, topic.key, correct, total, total - correct, dur, stars))
        history.bumpTotalCount()
        Sound.finish(this)
        if (singleMode) showResult(correct, total, dur, stars) else showSheetResult(correct, total, dur, stars)
    }

    private fun wrongListLines(): String {
        val ws = ArrayList<Int>()
        for (i in questions.indices) {
            val st = states[i]
            if (st == 3 || (st == 2) || (childAnswers[i].isNotEmpty() && !DefaultGrader.check(questions[i], childAnswers[i]))) ws.add(i)
        }
        if (ws.isEmpty()) return "\n全部一次答对，太棒了！"
        val sb = StringBuilder("\n错题回顾：\n")
        for ((k, i) in ws.withIndex()) {
            val q = questions[i]
            sb.append("${k + 1}. ${q.prompt}\n   你写 ${childAnswers[i].ifEmpty { "（没写）" }}，正确 ${q.answerText}")
            if (q.hint != null) sb.append("（${q.hint}）")
            sb.append("\n")
        }
        return sb.toString()
    }

    private fun showResult(correct: Int, total: Int, durSec: Int, stars: Int) {
        helpBox.visibility = View.GONE
        feedback.visibility = View.VISIBLE
        val starStr = "★".repeat(stars) + "☆".repeat(3 - stars)
        fbTitle.text = "这一组完成！  $starStr"
        val pct = if (total == 0) 0 else correct * 100 / total
        fbHint.text = "答对 $correct / $total 题   正确率 $pct%   用时 ${mmss(durSec)}\n" + wrongListLines()
        fbHint.visibility = View.VISIBLE
        btnNext.text = "再来一组（同题型新题）"
        btnNext.setOnClickListener { restartWithNewSet() }
        addResultButtons()
    }

    private fun showSheetResult(correct: Int, total: Int, durSec: Int, stars: Int) {
        val list = findViewById<LinearLayout>(R.id.q_list)
        list.removeAllViews()
        val starStr = "★".repeat(stars) + "☆".repeat(3 - stars)
        val pct = if (total == 0) 0 else correct * 100 / total
        list.addView(TextView(this).apply {
            text = "这一组完成！  $starStr"
            textSize = 32f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setPadding(0, dp(8), 0, dp(6))
        })
        list.addView(TextView(this).apply {
            text = "答对 $correct / $total 题   正确率 $pct%   用时 ${mmss(durSec)}"
            textSize = 24f; setTextColor(Color.BLACK); setPadding(0, 0, 0, dp(8))
        })
        list.addView(TextView(this).apply {
            text = wrongListLines().trim()
            textSize = 20f; setTextColor(Color.BLACK); setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, 0, 0, dp(10))
        })
        list.addView(resultButton("再来一组（同题型新题）", true) { restartWithNewSet() })
        list.addView(resultButton("换一套题目（自动生成新的）", false) { restartWithNewSet() })
        list.addView(resultButton("回首页", false) { finish() })
    }

    private fun resultButton(text: String, accent: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text; textSize = 22f; gravity = Gravity.CENTER; setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setTextColor(if (accent) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
            setBackgroundResource(if (accent) R.drawable.bg_box_inverse else R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    private fun addResultButtons() {
        val old = findViewById<View?>(R.id.q_result_buttons)
        if (old != null) (old.parent as? ViewGroup)?.removeView(old)
        val box = LinearLayout(this).apply { id = R.id.q_result_buttons; orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply {
            text = "换一套题目（自动生成新的）"; textSize = 22f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
            setOnClickListener { restartWithNewSet() }
        })
        box.addView(TextView(this).apply {
            text = "回首页"; textSize = 22f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
            setOnClickListener { finish() }
        })
        feedback.addView(box)
    }

    /** 换一套 / 再来一组：重新生成一套新题。 */
    private fun restartWithNewSet() {
        findViewById<View?>(R.id.q_result_buttons)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        answeredCorrect = 0; wrongCount = 0; streak = 0
        finished = false
        activeIndex = 0
        if (singleMode) feedback.visibility = View.GONE
        prepareQuestions()
        if (singleMode) showSingleQuestion() else { bindDots() }
        updateHeader()
        bindDots()
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新题？")
            .setMessage("当前这一组的进度会清空，自动生成一套新的。")
            .setPositiveButton("换一套新题") { _, _ -> restartWithNewSet() }
            .setNegativeButton("继续做", null)
            .show()
    }

    // ===================== 发送给家长 =====================

    private fun shareScreen() {
        try {
            val target: View = if (singleMode) findViewById(R.id.q_content) else findViewById(R.id.q_list)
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
                putExtra(android.content.Intent.EXTRA_TEXT, "${topic.title}：第 ${activeIndex + 1}/${questions.size} 题，已答对 $answeredCorrect 题")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "截图失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun mmss(sec: Int): String = "%02d:%02d".format(sec / 60, sec % 60)
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
