package com.lonecho.kidsmath.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lonecho.kidsmath.R
import com.lonecho.kidsmath.data.model.Section
import com.lonecho.kidsmath.data.model.Subject
import com.lonecho.kidsmath.data.registry.Subjects
import com.lonecho.kidsmath.data.store.History
import com.lonecho.kidsmath.data.store.Settings
import com.lonecho.kidsmath.data.store.Sound

/**
 * 首页：学科一排 → 板块 Tab → 题量 → 题型网格；顶部 声音 / 记录 / 角色。
 * 不写死任何学科：全部从 [Subjects] 注册表来。
 */
class MainActivity : AppCompatActivity() {

    private lateinit var settings: Settings
    private lateinit var history: History
    private lateinit var adapter: TopicAdapter

    private var subject: Subject = Subjects.enabled.first()
    private var section: Section = subject.sections.first()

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
        topicsView.layoutManager = GridLayoutManager(this, gridColumns())
        topicsView.adapter = adapter
        // 按实际可用宽度算列数（平板/手机/横竖屏都合适）
        topicsView.post {
            val cols = (topicsView.width / dp(190)).coerceIn(2, 5)
            (topicsView.layoutManager as? GridLayoutManager)?.spanCount = cols
        }

        findViewById<View>(R.id.m_sound).setOnClickListener { toggleSound() }
        findViewById<View>(R.id.m_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<View>(R.id.m_role).setOnClickListener { showRoleDialog() }
        findViewById<View>(R.id.m_count_10).setOnClickListener { setCount(10) }
        findViewById<View>(R.id.m_count_20).setOnClickListener { setCount(20) }

        buildSubjectRow()
        buildSectionRow()
        bindTopics()
        bindCount()
        bindSound()
    }

    override fun onResume() {
        super.onResume()
        findViewById<TextView>(R.id.m_total).text =
            "二年级 · 累计练习 ${history.totalCount()} 次"
        findViewById<TextView>(R.id.m_role).text = roleName()
    }

    private fun gridColumns(): Int {
        val w = resources.configuration.screenWidthDp
        return when {
            w >= 840 -> 4
            w >= 600 -> 3
            w >= 380 -> 2
            else -> 2
        }
    }

    private fun roleName(): String = if (settings.role == "parent") "家长" else "学生"

    // ---------- 学科一排（从注册表来；v1 只有数学） ----------
    private fun buildSubjectRow() {
        val row = findViewById<LinearLayout>(R.id.m_subjects)
        row.removeAllViews()
        for (s in Subjects.enabled) {
            val tv = chip(s.name, s.id == subject.id) {
                subject = s
                section = s.sections.first()
                buildSubjectRow()
                buildSectionRow()
                bindTopics()
            }
            row.addView(tv)
        }
    }

    // ---------- 板块 Tab ----------
    private fun buildSectionRow() {
        val row = findViewById<LinearLayout>(R.id.m_sections)
        row.removeAllViews()
        for (sec in subject.sections) {
            val tv = chip("${sec.icon} ${sec.name}", sec.id == section.id) {
                section = sec
                buildSectionRow()
                bindTopics()
            }
            row.addView(tv)
        }
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tablet = resources.configuration.smallestScreenWidthDp >= 600
        val tv = TextView(this)
        tv.text = text
        tv.textSize = if (tablet) 17f else 19f
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD)
        tv.setTextColor(if (selected) 0xFFFFFFFF.toInt() else 0xFF000000.toInt())
        tv.gravity = Gravity.CENTER
        tv.setBackgroundResource(R.drawable.bg_box)
        tv.isSelected = selected
        tv.setPadding(dp(if (tablet) 12 else 20), 0, dp(if (tablet) 12 else 20), 0)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(if (tablet) 46 else 50))
        lp.marginEnd = dp(if (tablet) 8 else 10)
        tv.layoutParams = lp
        tv.setOnClickListener { onClick() }
        return tv
    }

    private fun bindTopics() {
        adapter.submit(Subjects.topics(subject.id, section.id))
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
