package com.lonecho.kidsmath.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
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
import com.lonecho.kidsmath.ui.keyboard.NumberPad
import java.io.File
import java.io.FileOutputStream

/**
 * 答题页（手机 / 平板同一套逻辑）：
 * - 整张「卷子」：题目竖着排 第 1 题、第 2 题…，跟考试卷子一样；做过/做错的显示状态；点某题的输入框可以回去答那题。
 * - 点输入框 → 弹数字键盘（App 自带，不用系统键盘；系统键盘不弹）。
 * - 答错：显示「正确答案 + 思路」，必须重答对才过；答对：显示下一题/下一题按钮，或点卷子上下一题的输入框。
 * - 平板（sw600dp）：右侧草稿本（ScratchView，笔/手指写），可收起；底部有「数字键盘 / 草稿本 / 确定」。
 * - 换题：顶部标题点一下 → 换一套新题；结算页：再来一组 / 换一套题目 / 回首页。
 * - 发送给家长：把所有已做的题（题干 + 答案 + 对错）截成 PNG 分享。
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
    private var isTablet = false

    private var questions: List<Question> = emptyList()
    private var activeIndex = 0

    /** 每题状态：0 未做 1 答对（一次过） 2 答对（错过） 3 错着（还没答对） */
    private val state = IntArray(0)
    private val childAnswers = ArrayList<String>()   // 每题第一次提交的答案（用于错题回顾/截图）
    private val rows = ArrayList<RowViews>()

    private var answeredCorrect = 0
    private var wrongCount = 0
    private var streak = 0

    private var startedAt = 0L
    private var elapsedMs = 0L
    private var started = false
    private var finished = false

    private var padVisible = false
    private var padForIndex = -1

    private class RowViews(
        val question: Question,
        val prompt: TextView,
        val answer: EditText,
        val mark: TextView,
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
    private lateinit var feedback: LinearLayout
    private lateinit var fbTitle: TextView
    private lateinit var fbHint: TextView
    private lateinit var btnNext: TextView
    private lateinit var helpBox: LinearLayout
    private lateinit var helpText: TextView
    private lateinit var keypadBox: LinearLayout
    private lateinit var contentBox: LinearLayout
    private lateinit var scratchView: ScratchView
    private lateinit var scratchPanel: View
    private var tabPad: TextView? = null
    private var tabScratch: TextView? = null
    private val handler = Handler(Looper.getMainLooper())

    // 手机（竖屏）用单题 + 底部键盘；平板（sw600dp）用卷子列表 + 右侧草稿本
    private var singleMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz)
        Sound.init(this)
        settings = Settings(this)
        history = History(this)

        isTablet = resources.configuration.smallestScreenWidthDp >= 600
        singleMode = !isTablet || findViewById<View?>(R.id.q_list) == null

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
        tvPrompt = findViewById(R.id.q_prompt)
        tableBox = findViewById(R.id.q_table)
        visualBox = findViewById(R.id.q_visual)
        etInput = findViewById(R.id.q_input)
        feedback = findViewById(R.id.q_feedback)
        fbTitle = findViewById(R.id.q_feedback_title)
        fbHint = findViewById(R.id.q_feedback_hint)
        btnNext = findViewById(R.id.q_next)
        helpBox = findViewById(R.id.q_help)
        helpText = findViewById(R.id.q_help_text)
        keypadBox = findViewById(R.id.q_keypad)
        contentBox = findViewById(R.id.q_content)
        scratchView = findViewById(R.id.q_scratch_view)
        scratchPanel = findViewById(R.id.q_scratch_panel)

        tvTitle.text = topic.title
        tvTitle.setOnClickListener { showRestartDialog() }
        findViewById<View>(R.id.q_share).setOnClickListener { shareScreen() }

        // 输入框：只能点、不弹系统键盘；点它 → 弹 App 自己的数字键盘
        etInput.isFocusable = true
        etInput.isCursorVisible = false
        // 借用系统键盘显示逻辑但隐藏系统键盘：用 inputType=null 不让它弹出
        etInput.inputType = InputType.TYPE_NULL
        etInput.setOnClickListener { openPad(activeIndex) }

        btnNext.setOnClickListener { onNextButton() }
        helpBox.findViewById<View>(R.id.q_help_close).setOnClickListener { helpBox.visibility = View.GONE }

        setupTabletControls()
        setupKeypad()

        // 卷子列表（平板）
        val listBox = findViewById<LinearLayout?>(R.id.q_list)
        if (listBox != null) {
            // 平板：隐藏单题区（q_content 里的 prompt/table/visual/input/feedback/help 都在 ScrollView 里）
        }
        // 不管平板还是手机：构造题目数据；平板渲染整张卷子，手机渲染单题
        prepareQuestions()
        if (!singleMode) renderSheet() else showSingleQuestion()
        updateHeader()
        bindDots()

        if (savedInstanceState != null) {
            val savedInputs = savedInstanceState.getStringArrayList("inputs")
            if (savedInputs != null) {
                for (i in 0 until minOf(savedInputs.size, rows.size)) rows[i].answer.setText(savedInputs[i])
            }
            activeIndex = savedInstanceState.getInt("active", 0)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("inputs", ArrayList(rows.map { it.answer.text.toString() }))
        outState.putInt("active", activeIndex)
    }

    override fun onPause() {
        super.onPause()
        if (started && !finished) elapsedMs += System.currentTimeMillis() - startedAt
        hideSystemKeyboard()
    }

    override fun onResume() {
        super.onResume()
        if (started && !finished) startedAt = System.currentTimeMillis()
    }

    private fun prepareQuestions() {
        val fresh = Subjects.generator.generate(topic, count)
        if (fresh.isEmpty()) {
            Toast.makeText(this, "这个题型暂时没有题目", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        questions = fresh
        val n = questions.size
        @Suppress("UNCHECKED_CAST")
        val st = IntArray(n)
        // state is val; hold separately
        stateHolder = st
        childAnswers.clear(); repeat(n) { childAnswers.add("") }
        rows.clear()
        for (q in questions) rows.add(createRow(q))
        started = true
        startedAt = System.currentTimeMillis()
        elapsedMs = 0
    }

    private var stateHolder: IntArray = IntArray(0)
    private val states: IntArray get() = stateHolder

    private fun createRow(q: Question): RowViews {
        val ctx = this
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(10) }
        }
        // 行 1：题号 + 题目 + 状态标记
        val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val num = TextView(ctx).apply { text = "第 ${rows.size + 1} 题"; textSize = 18f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD) }
        val mark = TextView(ctx).apply { text = ""; textSize = 18f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD); gravity = Gravity.END }
        head.addView(num, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        head.addView(mark, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(head)

        val prompt = TextView(ctx).apply {
            text = q.prompt
            textSize = if (isWordLike(q)) 26f else 34f
            setTextColor(Color.BLACK)
            setPadding(0, dp(6), 0, 0)
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        card.addView(prompt)

        val tv = q.table
        if (tv != null) {
            for (r in tv) {
                val row = TextView(ctx).apply {
                    text = r; textSize = 19f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_box)
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                }
                card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
            }
        }
        val v = q.visual
        if (v != null) card.addView(buildVisualRow(v), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })

        // 输入框（点它 → 弹数字键盘）
        val answer = EditText(ctx).apply {
            inputType = InputType.TYPE_NULL
            isFocusable = true
            isCursorVisible = false
            setSingleLine(true)
            textSize = 30f
            setTextColor(Color.BLACK)
            setHint("点这里输入答案")
            hint = "点这里输入答案"
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_answer_box)
            setPadding(0, dp(6), 0, dp(6))
        }
        card.addView(answer, LinearLayout.LayoutParams(dp(200), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        val hint = TextView(ctx).apply {
            text = ""
            textSize = 16f
            setTextColor(Color.BLACK)
            setPadding(0, dp(6), 0, 0)
            visibility = View.GONE
        }
        card.addView(hint)
        return RowViews(q, prompt, answer, mark, hint, card)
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

    // ===================== 平板：整张卷子 =====================

    private fun renderSheet() {
        val list = findViewById<LinearLayout>(R.id.q_list)
        list.removeAllViews()
        // 卷子标题行
        list.addView(TextView(this).apply {
            text = "${topic.title} · 共 ${questions.size} 题（点题目输入框作答）"
            textSize = 16f; setTextColor(0xFF444444.toInt()); setPadding(dp(4), 0, dp(4), dp(8))
        })
        rows.forEachIndexed { i, r ->
            val row = r.card
            row.setOnClickListener { openPad(i) }
            r.answer.setOnClickListener { openPad(i) }
            r.answer.isFocusable = false // 不让它抢焦点（焦点给卷子），只响应点击
            r.answer.isClickable = true
            list.addView(row)
        }
        // 题目在卷子里 → 隐藏单题区的 prompt/input/feedback/help/table/visual（避免重复显示）
        tvPrompt.visibility = View.GONE
        tableBox.visibility = View.GONE
        visualBox.visibility = View.GONE
        etInput.visibility = View.GONE
        feedback.visibility = View.GONE
        helpBox.visibility = View.GONE
        val sp = findViewById<View?>(R.id.q_scroll)
        // 卷子 ScrollView 是 q_list 的父；单题内容也在同一个 ScrollView 里 —— 这里把单题内容包（tvPrompt 等）隐藏即可
    }

    private fun updateRowState(i: Int) {
        if (i !in rows.indices) return
        val r = rows[i]
        val st = states[i]
        r.mark.text = when (st) {
            1 -> "✓ 对"
            2 -> "✓ 对（错过后改对）"
            3 -> "✗ 错"
            else -> ""
        }
        r.hint.visibility = if (st == 3) View.VISIBLE else View.GONE
        if (st == 3) r.hint.text = "正确答案：${r.question.answerText}\n${r.question.hint ?: "再想一想"}"
    }

    // ===================== 手机：单题 =====================

    private fun showSingleQuestion() {
        val i = activeIndex.coerceIn(0, questions.size - 1)
        val q = questions[i]
        etInput.setText(childAnswers.getOrElse(i) { "" })
        etInput.setOnClickListener { openPad(i) }
        tvPrompt.text = q.prompt
        tvPrompt.textSize = if (isWordLike(q)) 26f else 40f
        // 表格
        tableBox.removeAllViews()
        val t = q.table
        if (t != null) {
            tableBox.visibility = View.VISIBLE
            for (row in t) {
                tableBox.addView(TextView(this).apply {
                    text = row; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_box); setPadding(dp(10), dp(5), dp(10), dp(5))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
            }
        } else tableBox.visibility = View.GONE
        // 实物图
        visualBox.removeAllViews()
        if (q.visual != null) {
            visualBox.visibility = View.VISIBLE
            visualBox.addView(buildVisualRow(q.visual))
        } else visualBox.visibility = View.GONE
        // 状态
        val st = states[i]
        if (st == 3) {
            feedback.visibility = View.VISIBLE
            fbTitle.text = "✗ 答错了，正确答案是 ${q.answerText}"
            fbHint.text = q.hint ?: "再想一想，用竖式算一算"
            fbHint.visibility = View.VISIBLE
            btnNext.text = "重新答这一题"
        } else if (st == 1 || st == 2) {
            feedback.visibility = View.VISIBLE
            fbTitle.text = "✓ 答对了！"
            fbHint.text = if (st == 2) "这一题刚才答错过，记住它哦" else ""
            fbHint.visibility = if (fbHint.text.isEmpty()) View.GONE else View.VISIBLE
            btnNext.text = if (i + 1 >= questions.size) "看结果" else "下一题"
        } else {
            feedback.visibility = View.GONE
        }
        updateHeader()
        bindDots()
    }

    private fun showSingleQuestionFromIndex(i: Int) {
        if (singleMode) {
            if (states[activeIndex] == 3) { /* 之前那题错着，留着重新答 */ }
            activeIndex = i
            showSingleQuestion()
        }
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
            tv.textSize = 14f
            tv.setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(4)
            tv.layoutParams = lp
            dots.addView(tv)
        }
    }

    // ===================== 平板：底部控件 =====================

    private fun setupTabletControls() {
        if (singleMode) {
            tabPad = null; tabScratch = null
            return
        }
        tabPad = findViewById(R.id.q_tab_pad)
        tabScratch = findViewById(R.id.q_tab_scratch)
        val submit = findViewById<TextView>(R.id.q_submit)

        tabPad?.setOnClickListener { openPad(activeIndex) }
        tabScratch?.setOnClickListener { toggleScratch() }
        submit.setOnClickListener {
            val i = padForIndex.takeIf { it >= 0 } ?: activeIndex
            submitAnswer(i, rows[i].answer.text.toString())
        }
        findViewById<View>(R.id.q_scratch_clear).setOnClickListener { scratchView.clear() }
        // 顶部「数字键盘」不使用 tab 状态（键盘是浮层）；草稿本按钮高亮
        tabPad?.isSelected = false
        tabScratch?.isSelected = false
    }

    private fun toggleScratch() {
        val show = scratchPanel.visibility != View.VISIBLE
        scratchPanel.visibility = if (show) View.VISIBLE else View.GONE
        tabScratch?.isSelected = show
    }

    // ===================== App 自带数字键盘 =====================

    private fun setupKeypad() {
        if (singleMode) {
            NumberPad(
                keypadBox,
                onDigit = { d -> onDigit(d) },
                onBackspace = { onBackspace() },
                onConfirm = { onConfirm() },
            ).build()
        } else {
            NumberPad(
                keypadBox,
                onDigit = { d -> onDigit(d) },
                onBackspace = { onBackspace() },
                onConfirm = { onConfirm() },
            ).build()
            keypadBox.visibility = View.GONE
        }
    }

    private fun openPad(index: Int) {
        if (finished) return
        val q = questions[index]
        if (states[index] == 1 || states[index] == 2) {
            // 已经答对的题：查看但不用再答
            if (singleMode) { showSingleQuestionFromIndex(index) }
            return
        }
        val target = if (singleMode) activeIndex else index
        padForIndex = target
        hideSystemKeyboard()
        if (!singleMode) {
            // 平板：浮层键盘 + 高亮当前题
            padVisible = true
            keypadBox.visibility = View.VISIBLE
            setActiveRow(target)
        } else {
            // 手机：底部键盘一直有；聚焦到该题的输入状态
            activeIndex = target
            showSingleQuestion()
        }
    }

    private fun setActiveRow(index: Int) {
        activeIndex = index
        val r = rows.getOrNull(index) ?: return
        r.card.setBackgroundResource(R.drawable.bg_box)
        // 高亮当前题：把它的边框加粗（用 bg_answer_box 包一层不太好做；用 selected 也行）
        r.card.isSelected = true
        for (i in rows.indices) if (i != index) rows[i].card.isSelected = false
        r.answer.requestFocus()
        tvProgress.text = "第 ${index + 1} / ${questions.size} 题"
        // 把当前题滚动到可见
        val list = findViewById<ScrollView>(R.id.q_scroll)
        list.post { list.smoothScrollTo(0, r.card.top - dp(8)) }
        // 若这道题有实物图/表格/提示，显示在题目卡片内（没有额外区）
    }

    private fun currentTarget(): Int = if (singleMode) activeIndex else (padForIndex.takeIf { it >= 0 } ?: activeIndex)

    private fun onDigit(d: Char) {
        if (finished) return
        val i = currentTarget()
        if (i !in rows.indices) return
        if (states[i] == 1 || states[i] == 2 || states[i] == 3 && false) return
        val et = rows[i].answer
        if (et.text.length >= topic.maxInputLen) return
        val cur = et.text.toString()
        val nxt = cur + d
        et.setText(nxt)
        // 手机单题模式：etInput 也同步
        if (singleMode) { etInput.setText(nxt); etInput.setSelection(nxt.length) }
    }

    private fun onBackspace() {
        if (finished) return
        val i = currentTarget()
        if (i !in rows.indices) return
        val et = rows[i].answer
        val cur = et.text.toString()
        if (cur.isNotEmpty()) {
            val nxt = cur.dropLast(1)
            et.setText(nxt)
            if (singleMode) { etInput.setText(nxt); etInput.setSelection(nxt.length) }
        }
    }

    private fun onConfirm() {
        if (finished) return
        val i = currentTarget()
        submitAnswer(i, rows[i].answer.text.toString())
    }

    private fun onNextButton() {
        if (finished) { restartSameTopic(); return }
        val i = activeIndex
        if (states[i] == 3) {
            // 重新答这一题：清空输入，等输入
            rows[i].answer.setText("")
            if (singleMode) etInput.setText("")
            if (!singleMode) openPad(i)
            return
        }
        if (states[i] == 1 || states[i] == 2) {
            if (i + 1 >= questions.size) finishSet()
            else {
                activeIndex = i + 1
                if (singleMode) showSingleQuestion() else { setActiveRow(activeIndex); hidePad() }
            }
        }
    }

    private fun submitAnswer(index: Int, typedRaw: String) {
        if (finished) return
        val typed = typedRaw.trim()
        val q = questions[index]
        if (typed.isEmpty()) {
            if (singleMode) {
                helpBox.visibility = View.VISIBLE
                helpText.text = "先输入答案，再点「确定」"
            } else {
                Toast.makeText(this, "先输入答案，再点「确定」", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (states[index] == 1 || states[index] == 2) return // 已答对不再判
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
            // 记录第一次提交的答案（用于错题回顾）
            if (childAnswers[index].isEmpty()) childAnswers[index] = typed
            if (singleMode) {
                val i = index
                feedback.visibility = View.VISIBLE
                fbTitle.text = if (states[i] == 2) "✓ 答对了" else "✓ 答对了！"
                fbHint.text = if (states[i] == 2) "这一题刚才答错过，记住它哦" else ""
                fbHint.visibility = if (fbHint.text.isEmpty()) View.GONE else View.VISIBLE
                btnNext.text = if (i + 1 >= questions.size) "看结果" else "下一题"
                setKeypadEnabled(true)
            } else {
                updateRowState(index)
                hidePad()
                // 做对了自动跳到下一道没做的题（卷子模式）
                val nxt = nextUnanswered(index)
                if (nxt >= 0) setActiveRow(nxt) else finishSet()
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
                feedback.visibility = View.VISIBLE
                fbTitle.text = "✗ 答错了，正确答案是 ${q.answerText}"
                fbHint.text = q.hint ?: "再想一想，用竖式算一算"
                fbHint.visibility = View.VISIBLE
                btnNext.text = "重新答这一题"
                rows[index].answer.setText("")
                etInput.setText("")
                setKeypadEnabled(true)
            } else {
                rows[index].answer.setText("")
                updateRowState(index)
                updateHeader()
                bindDots()
                // 保留键盘浮层，让娃重新输入
            }
        }
        updateRowStateIfTablet(index)
    }

    private fun updateRowStateIfTablet(i: Int) { if (!singleMode) updateRowState(i) }

    private fun nextUnanswered(from: Int): Int {
        for (k in 1..questions.size) {
            val j = (from + k) % questions.size
            if (states[j] == 0 || states[j] == 3) return j
        }
        return -1
    }

    private fun hidePad() {
        padVisible = false
        if (!singleMode) keypadBox.visibility = View.GONE
    }

    private fun setKeypadEnabled(enabled: Boolean) {
        if (!singleMode) { /* 平板浮层由 openPad 控制 */ return }
        setEnabledRecursive(keypadBox, enabled)
    }

    private fun setEnabledRecursive(v: View, enabled: Boolean) {
        if (v is TextView) v.alpha = if (enabled) 1f else 0.45f
        v.isEnabled = enabled
        if (v is ViewGroup) for (i in 0 until v.childCount) setEnabledRecursive(v.getChildAt(i), enabled)
    }

    private fun hideSystemKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(etInput.windowToken, 0)
        } catch (_: Exception) {}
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
        hidePad()
        if (!singleMode) showSheetResult(correct, total, dur, stars) else showResult(correct, total, dur, stars)
    }

    private fun wrongListLines(): String {
        val sb = StringBuilder()
        val ws = ArrayList<Int>()
        for (i in questions.indices) if (states[i] == 3 || (childAnswers[i].isNotEmpty() && states[i] == 2) || (childAnswers[i].isNotEmpty() && !DefaultGrader.check(questions[i], childAnswers[i]))) ws.add(i)
        if (ws.isEmpty()) return "全部一次答对，太棒了！"
        sb.append("\n错题回顾：\n")
        for ((k, i) in ws.withIndex()) {
            val q = questions[i]
            sb.append("${k + 1}. ${q.prompt}\n   你答 ${childAnswers[i].ifEmpty { "（没答）" }}，正确 ${q.answerText}")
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
        btnNext.setOnClickListener { restartSameTopic() }
        addResultButtons()
        setKeypadEnabled(false)
    }

    private fun showSheetResult(correct: Int, total: Int, durSec: Int, stars: Int) {
        val list = findViewById<LinearLayout>(R.id.q_list)
        list.removeAllViews()
        val starStr = "★".repeat(stars) + "☆".repeat(3 - stars)
        val pct = if (total == 0) 0 else correct * 100 / total
        list.addView(TextView(this).apply {
            text = "这一组完成！  $starStr"
            textSize = 30f; setTextColor(Color.BLACK); setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setPadding(0, dp(8), 0, dp(6))
        })
        list.addView(TextView(this).apply {
            text = "答对 $correct / $total 题   正确率 $pct%   用时 ${mmss(durSec)}"
            textSize = 22f; setTextColor(Color.BLACK); setPadding(0, 0, 0, dp(8))
        })
        list.addView(TextView(this).apply {
            text = wrongListLines().trim()
            textSize = 18f; setTextColor(Color.BLACK); setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(0, 0, 0, dp(10))
        })
        list.addView(resultButton("再来一组（同题型新题）", true) { restartSameTopic() })
        list.addView(resultButton("换一套题目（自动生成新的）", false) { restartWithNewSet() })
        list.addView(resultButton("回首页", false) { finish() })
        // 隐藏单题区残留
        tvPrompt.visibility = View.GONE; etcHide()
    }
    private fun etcHide() { tableBox.visibility = View.GONE; visualBox.visibility = View.GONE; etInput.visibility = View.GONE; feedback.visibility = View.GONE; helpBox.visibility = View.GONE }

    private fun resultButton(text: String, accent: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text; textSize = 20f; gravity = Gravity.CENTER; setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setTextColor(if (accent) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
            setBackgroundResource(if (accent) R.drawable.bg_box_inverse else R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
            setOnClickListener { onClick() }
        }
    }

    private fun addResultButtons() {
        val old = findViewById<View?>(R.id.q_result_buttons)
        if (old != null) (old.parent as? ViewGroup)?.removeView(old)
        val box = LinearLayout(this).apply { id = R.id.q_result_buttons; orientation = LinearLayout.VERTICAL }
        // 插在反馈区下面
        val btnNew = TextView(this).apply {
            text = "换一套题目（自动生成新的）"; textSize = 20f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
            setOnClickListener { restartWithNewSet() }
        }
        val btnHome = TextView(this).apply {
            text = "回首页"; textSize = 20f; gravity = Gravity.CENTER
            setTextColor(Color.BLACK); setBackgroundResource(R.drawable.bg_box)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60)).apply { topMargin = dp(8) }
            setOnClickListener { finish() }
        }
        box.addView(btnNew); box.addView(btnHome)
        feedback.addView(box)
    }

    /** 再来一组：同题型重新生成一套新题。 */
    private fun restartSameTopic() {
        cleanResultUI(); activeIndex = 0
        prepareQuestions()
        if (!singleMode) renderSheet() else showSingleQuestion()
        updateHeader(); bindDots()
    }

    private fun restartWithNewSet() {
        cleanResultUI(); activeIndex = 0
        prepareQuestions()
        if (!singleMode) renderSheet() else showSingleQuestion()
        updateHeader(); bindDots()
    }

    private fun cleanResultUI() {
        findViewById<View?>(R.id.q_result_buttons)?.let { (it.parent as? ViewGroup)?.removeView(it) }
        feedback.visibility = View.GONE
        answeredCorrect = 0; wrongCount = 0; streak = 0
        finished = false
        padForIndex = -1; padVisible = false
        if (singleMode) setKeypadEnabled(true)
        if (!singleMode) { keypadBox.visibility = View.GONE; scratchPanel.visibility = View.GONE; tabScratch?.isSelected = false }
        etInput.setText("")
    }

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新题？")
            .setMessage("当前这一组的进度会清空，自动生成一套新的。")
            .setPositiveButton("换一套新题") { _, _ -> restartWithNewSet() }
            .setNegativeButton("继续做", null)
            .show()
    }

    // ===================== 发送给家长（v1：本地生成 PNG + 系统分享） =====================

    private fun shareScreen() {
        try {
            val target: View = if (!singleMode) findViewById(R.id.q_list) else contentBox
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
