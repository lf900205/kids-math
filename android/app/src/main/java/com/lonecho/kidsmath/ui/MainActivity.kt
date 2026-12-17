package com.lonecho.kidsmath.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.model.Subject
import com.lonecho.kidsmath.data.model.Topic
import com.lonecho.kidsmath.data.registry.Subjects
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.PackStore
import com.lonecho.kidsmath.data.store.Settings
import com.lonecho.kidsmath.data.store.Sound
import com.lonecho.kidsmath.data.store.Updater
import kotlin.concurrent.thread

/**
 * 首页：顶栏 + 学科 + 题量 + 三个入口（口算练习 / 应用题练习 / 试卷）。
 * 口算、应用题都是「混合卷」（口算混合全部口算题型；应用题混合两步题为主），
 * 优先用服务器题库包（等更新时下载），没有则本地生成兜底。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var settings: Settings
    private lateinit var history: History
    private lateinit var adapter: TopicAdapter

    private var subject: Subject = Subjects.enabled.first()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Sound.init(this)
        settings = Settings(this)
        history = History(this)

        adapter = TopicAdapter(emptyList()) { topic ->
            val i = if (topic.sectionId == Subjects.SEC_PAPER) {
                Intent(this, PaperActivity::class.java).putExtra(PaperActivity.EXTRA_TOPIC, topic.key)
            } else {
                Intent(this, QuizActivity::class.java).apply {
                    putExtra(QuizActivity.EXTRA_SUBJECT, topic.subjectId)
                    putExtra(QuizActivity.EXTRA_SECTION, topic.sectionId)
                    putExtra(QuizActivity.EXTRA_TOPIC, topic.key)
                    putExtra(QuizActivity.EXTRA_COUNT, settings.count)
                }
            }
            startActivity(i)
        }

        val topicsView = findViewById<RecyclerView>(R.id.m_topics)
        topicsView.layoutManager = LinearLayoutManager(this)
        topicsView.adapter = adapter

        findViewById<View>(R.id.m_sound).setOnClickListener { toggleSound() }
        findViewById<View>(R.id.m_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<View>(R.id.m_role).setOnClickListener { showRoleDialog() }
        findViewById<View>(R.id.m_count_10).setOnClickListener { setCount(10) }
        findViewById<View>(R.id.m_count_20).setOnClickListener { setCount(20) }

        buildSubjectRow()
        bindTopics()
        bindCount()
        bindSound()
        refreshPacksInBackground()
        Updater.check(this)
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView>(R.id.m_total).text =
            "二年级 · 累计练习 ${history.totalCount()} 次"
        findViewById<TextView>(R.id.m_role).text = roleName()
    }

    /** 后台静默更新服务器题库包（6 小时一次；失败不影响使用，走本地生成兜底）。 */
    private fun refreshPacksInBackground() {
        if (!PackStore.shouldRefresh(this)) return
        thread {
            val n = PackStore.update(applicationContext)
            if (n > 0) runOnUiThread {
                Toast.makeText(this, "题库已更新（$n 套）", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun roleName(): String = if (settings.role == "parent") "家长" else "学生"

    // ---------- 学科一排（v1 只有数学；以后语文等出现在这里） ----------
    private fun buildSubjectRow() {
        val row = findViewById<LinearLayout>(R.id.m_subjects)
        row.removeAllViews()
        for (s in Subjects.enabled) {
            val tv = chip(s.name, s.id == subject.id) {
                subject = s
                buildSubjectRow()
                bindTopics()
            }
            row.addView(tv)
        }
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.isSingleLine = true
        tv.textSize = 13f
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        tv.setTextColor(if (selected) 0xFFFFFFFF.toInt() else 0xFF1F2328.toInt())
        tv.gravity = Gravity.CENTER
        tv.setBackgroundResource(R.drawable.bg_box)
        tv.isSelected = selected
        tv.setPadding(dp(12), 0, dp(12), 0)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(34))
        lp.marginEnd = dp(6)
        tv.layoutParams = lp
        tv.setOnClickListener { onClick() }
        return tv
    }

    /** 三个入口：口算练习（混合）/ 应用题练习（混合）/ 试卷（期末检测卷）。 */
    private fun entries(): List<Topic> = listOf(
        Topic("quick", Subjects.MATH, Subjects.SEC_QUICK, "口算练习", "混合：加减乘除、填空、混合运算", "➕"),
        Topic("word", Subjects.MATH, Subjects.SEC_WORD, "应用题练习", "两步题为主：乘加、乘减、比较、除法…", "📖"),
        Topic("paper", Subjects.MATH, Subjects.SEC_PAPER, "试卷", "二年级上册期末检测卷（60 分钟 · 100 分）", "📄"),
    )

    private fun bindTopics() {
        adapter.submit(entries())
    }

    private fun setCount(n: Int) {
        settings.count = n
        bindCount()
    }

    private fun bindCount() {
        for ((id, n) in listOf(R.id.m_count_10 to 10, R.id.m_count_20 to 20)) {
            val v = findViewById<TextView>(id)
            val sel = settings.count == n
            v.isSelected = sel
            v.setTextColor(if (sel) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
            v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        }
    }

    private fun bindSound() {
        val on = settings.soundOn
        val v = findViewById<TextView>(R.id.m_sound)
        if (v.text.contains("声音")) v.text = if (on) "声音：开" else "声音：关" else v.text = if (on) "♪" else "×"
    }

    private fun toggleSound() {
        settings.soundOn = !settings.soundOn
        Sound.init(this)
        bindSound()
    }

    private fun showRoleDialog() {
        val items = arrayOf("我是学生（做题）", "我是家长（看孩子发来的题）")
        AlertDialog.Builder(this)
            .setTitle("你的身份")
            .setItems(items) { _, which ->
                settings.role = if (which == 1) "parent" else "student"
                findViewById<TextView>(R.id.m_role).text = roleName()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
