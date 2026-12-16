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
import com.lonecho.kidsmath.data.model.Question
import com.lonecho.kidsmath.data.model.Topic
import com.lonecho.kidsmath.data.model.Visual
import com.lonecho.kidsmath.data.math.QuickGenerator
import com.lonecho.kidsmath.data.math.WordBank
import com.lonecho.kidsmath.data.registry.Subjects
import com.lonecho.kidsmath.data.store.Attempt
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.PackStore
import com.lonecho.kidsmath.data.store.Settings
import com.lonecho.kidsmath.data.store.Sound
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * 答题页（手机 / 平板同一份）—— **试卷式竖排、上下滑动，只留空白，不识别、不判题**：
 *
 *   一、100 以内加法（共 10 题）
 *   1.  27 + 19 = （            ）
 *   2.  66 − 30 = （            ）
 *   …
 *
 * - 括号就是空白，孩子自己写（在平板上用笔写、在手机上用手指写/在纸上写）。
 * - App 不识别答案、不判对错、不弹任何输入框或键盘。
 * - 底部：草稿本（可收起，写竖式用）/ 换一套（自动生成新题）。
 * - 结算留「看答案」（可选）：点了才展开每题正确答案，自己对照；不点也行。
 * - 顶部标题点一下 → 换一套新题。
 * - 发送给家长：截整张卷子（含孩子写的空白）成 PNG，系统分享。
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

    private var questions: List<Question> = emptyList()
    private val hintViews = ArrayList<TextView>()
    private var showAnswers = false

    private lateinit var tvTitle: TextView
    private lateinit var tvProgress: TextView
    private lateinit var tvStreak: TextView
    private lateinit var dots: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var sheetBox: LinearLayout
    private lateinit var btnSubmit: TextView
    private lateinit var btnHelper: TextView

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

        subjectId = intent.getStringExtra(EXTRA_SUBJECT) ?: Subjects.MATH
        sectionId = intent.getStringExtra(EXTRA_SECTION) ?: Subjects.SEC_QUICK
        val topicKey = intent.getStringExtra(EXTRA_TOPIC) ?: "add100"
        count = intent.getIntExtra(EXTRA_COUNT, 10).coerceIn(1, 50)
        val defaultTitle = if (sectionId == Subjects.SEC_WORD) "应用题练习" else "口算练习"
        topic = Subjects.topic(subjectId, sectionId, topicKey)
            ?: Subjects.topicByKey(topicKey)
            ?: Topic(topicKey, subjectId, sectionId, defaultTitle, "", "")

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

        btnHelper.text = "草稿本"
        btnHelper.setOnClickListener {
            val show = scratchPanel.visibility != View.VISIBLE
            scratchPanel.visibility = if (show) View.VISIBLE else View.GONE
            btnHelper.isSelected = show
            if (show) {
                ((scratchPanel as? ViewGroup)?.getChildAt(0) as? ViewGroup)?.let { head ->
                    (head.getChildAt(0) as? TextView)?.text = "草稿本（写竖式 / 打草稿）"
                }
            }
        }
        // 底部主按钮：看答案（展开/收起）
        btnSubmit.text = "看答案"
        btnSubmit.setOnClickListener { toggleAnswers() }
        // 换一套：立即重新生成一套新题
        findViewById<View>(R.id.q_new).setOnClickListener { startNewSet() }

        startNewSet()
    }

    // ===================== 出题 + 画卷子 =====================

    /** 出题：优先用服务器下发的题库包；没有（没网/没更新）就用本地混合生成器兜底。 */
    private fun buildQuestionSet(): List<Question> {
        val packs = PackStore.packs(this, sectionId)
        if (packs.isNotEmpty()) {
            val last = PackStore.lastPackId(this, sectionId)
            val cand = packs.filter { it.id != last }.ifEmpty { packs }
            val p = cand[Random.nextInt(cand.size)]
            PackStore.setLastPackId(this, sectionId, p.id)
            if (p.questions.isNotEmpty()) return p.questions
        }
        val n = if (sectionId == Subjects.SEC_WORD) (if (count >= 20) 8 else 6) else count
        return when (sectionId) {
            Subjects.SEC_WORD -> WordBank.generateMixed(n)
            else -> QuickGenerator.generateMixed(n)
        }
    }

    private fun startNewSet() {
        val fresh = buildQuestionSet()
        if (fresh.isEmpty()) {
            Toast.makeText(this, "这个题型暂时没有题目", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        questions = fresh
        hintViews.clear()
        showAnswers = false
        writingReset()

        drawSheet()
        updateHeader()
        bindDots()
        btnSubmit.text = "看答案"
        scroll.scrollTo(0, 0)
        // 记录一次练习（这张卷子）
        history.add(
            Attempt(
                time = System.currentTimeMillis(),
                subjectId = subjectId,
                sectionId = sectionId,
                topicKey = topic.key,
                correct = 0,
                total = questions.size,
                wrong = 0,
                durationSec = 0,
                stars = 0,
            )
        )
        history.bumpTotalCount()
    }

    private fun writingReset() {
        val panel = findViewById<View>(R.id.q_scratch_panel)
        panel.visibility = View.GONE
        btnHelper.isSelected = false
    }

    /** 画整张卷子：题号 + 题目 + 大空白括号（不识别、不填）。 */
    private fun drawSheet() {
        sheetBox.removeAllViews()
        sheetBox.addView(TextView(this).apply {
            text = "一、${topic.title}（共 ${questions.size} 题）"
            textSize = 14f
            setTextColor(Color.BLACK)
            setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
            setPadding(0, dp(4), 0, dp(8))
        })
        for ((i, q) in questions.withIndex()) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(14) }
                setPadding(0, dp(2), 0, dp(2))
            }
            // 题目行：题号 + 题干
            val qRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            qRow.addView(TextView(this).apply {
                text = "${i + 1}."
                textSize = 15f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                setPadding(0, 0, dp(6), 0)
            })
            qRow.addView(TextView(this).apply {
                text = q.prompt
                textSize = if (isWordLike(q)) 16f else 19f
                setTextColor(Color.BLACK)
                setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
                setLineSpacing(dp(4).toFloat(), 1f)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(qRow)

            // 表格 / 实物图（应用题）
            q.table?.forEach { t ->
                col.addView(TextView(this).apply {
                    text = t; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_box); setPadding(dp(10), dp(5), dp(10), dp(5))
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
            }

            // 手写答题区：手机（手指）/ 平板（笔）都能直接在框里写
            val blank = ScratchView(this).apply {
                setBackgroundResource(R.drawable.bg_answer_box)
            }
            col.addView(blank, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)).apply { topMargin = dp(6) })

            val hint = TextView(this).apply {
                text = ""
                textSize = 12f
                setTextColor(Color.BLACK)
                setPadding(dp(4), dp(4), 0, 0)
                visibility = View.GONE
            }
            col.addView(hint)
            hintViews.add(hint)

            sheetBox.addView(col)
        }
        sheetBox.addView(TextView(this).apply {
            text = "—— 共 ${questions.size} 题 ——"
            textSize = 13f; setTextColor(0xFF444444.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        })
    }

    private fun toggleAnswers() {
        showAnswers = !showAnswers
        for (i in questions.indices) {
            if (showAnswers) {
                hintViews[i].visibility = View.VISIBLE
                hintViews[i].text = "正确答案：${questions[i].answerText}"
                if (questions[i].hint != null) hintViews[i].text = "${hintViews[i].text}　${questions[i].hint}"
            } else {
                hintViews[i].text = ""
                hintViews[i].visibility = View.GONE
            }
        }
        btnSubmit.text = if (showAnswers) "收起答案" else "看答案"
        updateHeader()
    }

    // ===================== 顶部信息 =====================

    private fun updateHeader() {
        tvProgress.text = "第 1 / ${questions.size} 题"
        tvStreak.text = if (showAnswers) "已展开答案" else ""
    }

    private fun bindDots() {
        dots.removeAllViews()
        val total = questions.size
        for (i in 0 until minOf(total, 20)) {
            val tv = TextView(this)
            tv.text = if (i == 0) "▶" else "□"
            tv.textSize = 15f
            tv.setTextColor(Color.BLACK)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = dp(4)
            tv.layoutParams = lp
            dots.addView(tv)
        }
    }

    // ===================== 其它 =====================

    private fun showRestartDialog() {
        AlertDialog.Builder(this)
            .setTitle("换一套新题？")
            .setMessage("当前这张卷子会清空，自动生成一套新的。")
            .setPositiveButton("换一套新题") { _, _ -> startNewSet(); writingReset() }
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
                putExtra(android.content.Intent.EXTRA_TEXT, "${topic.title}：共 ${questions.size} 题")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(android.content.Intent.createChooser(send, "发送给家长"))
        } catch (e: Exception) {
            Toast.makeText(this, "截图失败：${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun isWordLike(q: Question): Boolean =
        q.table != null || topic.sectionId == Subjects.SEC_WORD

    private fun buildVisualRow(v: Visual): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(4), 0, dp(4)) }
        col.addView(emojiLine(v.emoji, v.topCount, v.topLabel))
        if (v.sign != null) col.addView(TextView(this).apply {
            text = v.sign; textSize = 22f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        })
        if (v.bottomCount > 0) col.addView(emojiLine(v.emoji, v.bottomCount, v.bottomLabel ?: ""))
        else if (!v.bottomLabel.isNullOrEmpty()) col.addView(TextView(this).apply {
            text = v.bottomLabel; textSize = 14f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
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
