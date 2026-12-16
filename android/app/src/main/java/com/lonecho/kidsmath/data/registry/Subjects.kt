package com.lonecho.kidsmath.data.registry

import com.lonecho.kidsmath.data.math.QuickGenerator
import com.lonecho.kidsmath.data.math.WordBank
import com.lonecho.kidsmath.data.model.InputMode
import com.lonecho.kidsmath.data.model.Question
import com.lonecho.kidsmath.data.model.Section
import com.lonecho.kidsmath.data.model.Subject
import com.lonecho.kidsmath.data.model.Topic
import com.lonecho.kidsmath.data.model.QuestionGenerator

/**
 * 学科/板块/题型 注册表 —— 唯一写死学科的地方。
 *
 * 加新学科（如语文）：在 data/<subject>/ 写生成器 + 在这里注册 Subject/Section/Topic 并把 enabled 设 true。
 * 首页、答题页、存储骨架都不用改（见 data/registry/README 或 PROMPT.md 5.4）。
 */
object Subjects {

    const val MATH = "math"
    const val CHINESE = "chinese"

    const val SEC_QUICK = "quick"
    const val SEC_WORD = "word"
    const val SEC_PAPER = "paper"

    private val mathQuickTopics = listOf(
        Topic("add100", MATH, SEC_QUICK, "100 以内加法", "35 + 27 = ?", "➕", InputMode.NUMERIC, 3),
        Topic("sub100", MATH, SEC_QUICK, "100 以内减法", "62 − 28 = ?", "➖", InputMode.NUMERIC, 3),
        Topic("addsub100", MATH, SEC_QUICK, "加减混合", "27 + 15 − 8 = ?", "🔢", InputMode.NUMERIC, 3),
        Topic("fill100", MATH, SEC_QUICK, "填括号", "35 + (  ) = 50", "🟥", InputMode.NUMERIC, 3),
        Topic("add3", MATH, SEC_QUICK, "三个数相加", "24 + 15 + 9 = ?", "➕", InputMode.NUMERIC, 3),
        Topic("sub3", MATH, SEC_QUICK, "连减", "85 − 20 − 9 = ?", "➖", InputMode.NUMERIC, 3),
        Topic("mul", MATH, SEC_QUICK, "表内乘法", "7 × 8 = ?", "✖️", InputMode.NUMERIC, 3),
        Topic("div", MATH, SEC_QUICK, "表内除法", "56 ÷ 7 = ?", "➗", InputMode.NUMERIC, 3),
        Topic("muldiv", MATH, SEC_QUICK, "乘除混合", "6 × 7 ÷ 6 = ?", "🎲", InputMode.NUMERIC, 3),
        Topic("fillmul", MATH, SEC_QUICK, "乘法填括号", "(  ) × 7 = 56", "🟥", InputMode.NUMERIC, 3),
    )

    private val mathWordTopics = listOf(
        Topic("wd_add", MATH, SEC_WORD, "求一共", "一共有多少", "📚"),
        Topic("wd_sub", MATH, SEC_WORD, "求还剩 / 求原来", "还剩多少", "🐦"),
        Topic("wd_compare", MATH, SEC_WORD, "比多少", "谁比谁多 / 少", "🌳"),
        Topic("wd_table", MATH, SEC_WORD, "看表格比多少", "游泳 / 跑步 / 跳远", "📊"),
        Topic("wd_mul", MATH, SEC_WORD, "乘法应用题", "每盘 6 个，4 盘", "🍐"),
        Topic("wd_mulplus", MATH, SEC_WORD, "乘加两步", "坐满 5 张又来 3 人", "🪑"),
        Topic("wd_mulsub", MATH, SEC_WORD, "乘减两步", "浇了一部分还剩", "🌲"),
        Topic("wd_div", MATH, SEC_WORD, "除法应用题", "平均分 / 每盘几个", "🍎"),
        Topic("wd_twostep", MATH, SEC_WORD, "加减两步", "飞走又飞回", "🕊️"),
    )

    private val mathPaperTopics = listOf(
        Topic("paper_final_up", MATH, SEC_PAPER, "期末检测卷（上册）", "北师大版 · 60 分钟 · 100 分", "📄"),
    )

    /** 所有学科（含占位、未启用的）。v1：数学 enabled；语文/英语占位 enabled=false。 */
    val all: List<Subject> = listOf(
        Subject(
            id = MATH, name = "数学", enabled = true,
            sections = listOf(
                Section(SEC_QUICK, MATH, "口算", "＋"),
                Section(SEC_WORD, MATH, "应用题", "字"),
                Section(SEC_PAPER, MATH, "试卷", "卷"),
            ),
        ),
        Subject(id = CHINESE, name = "语文", enabled = false, sections = emptyList()),
    )

    /** 首页显示用：只给 enabled 的学科。 */
    val enabled: List<Subject> get() = all.filter { it.enabled }

    fun subject(id: String): Subject? = all.firstOrNull { it.id == id }

    fun sections(subjectId: String): List<Section> = subject(subjectId)?.sections ?: emptyList()

    fun section(subjectId: String, sectionId: String): Section? =
        sections(subjectId).firstOrNull { it.id == sectionId || (sectionId.isEmpty() && it.id == sections(subjectId).firstOrNull()?.id) }

    /** 某学科某板块下的全部题型。 */
    fun topics(subjectId: String, sectionId: String): List<Topic> {
        if (subjectId != MATH) return emptyList() // 后续学科在这里接
        return when (sectionId) {
            SEC_QUICK -> mathQuickTopics
            SEC_WORD -> mathWordTopics
            SEC_PAPER -> mathPaperTopics
            else -> emptyList()
        }
    }

    fun topic(subjectId: String, sectionId: String, topicKey: String): Topic? =
        topics(subjectId, sectionId).firstOrNull { it.key == topicKey }

    fun topicByKey(topicKey: String): Topic? {
        for (s in subjectsWithContent()) for (sec in s.sections) {
            topics(s.id, sec.id).firstOrNull { it.key == topicKey }?.let { return it }
        }
        return null
    }

    private fun subjectsWithContent() = all.filter { it.id == MATH }

    /** 生成器：按学科/板块/题型生成。 */
    val generator: QuestionGenerator = QuestionGenerator { topic, count ->
        when (topic.subjectId) {
            MATH -> when (topic.sectionId) {
                SEC_QUICK -> QuickGenerator.generate(topic.key, count)
                SEC_WORD -> WordBank.generate(topic.key, count)
                else -> emptyList<Question>()
            }
            // CHINESE: 以后接 data/chinese/ChineseGenerator
            else -> emptyList()
        }
    }
}
