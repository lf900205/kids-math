package com.lonecho.kidsmath.data.model

/**
 * 试卷（像学校期末检测卷那样的大题 + 小题）。
 * 每道小题的 [template] 里用 "（##）" 表示一个空（渲染成「（　　）」或填上答案）。
 */
data class Paper(
    val title: String,
    val info: String,
    val sections: List<PaperSection>,
)

data class PaperSection(
    val heading: String,
    val scoreNote: String,
    val items: List<PaperItem>,
)

data class PaperItem(
    val template: String,
    val answers: List<String>,
    /** 作答区：false = 空填在题干里（一、我会填）；true = 单独列在下方（二、三、四） */
    val answerBelow: Boolean = false,
    val hint: String? = null,
)

/** 试卷生成器接口 */
fun interface PaperGenerator {
    fun generate(topicKey: String): Paper
}
