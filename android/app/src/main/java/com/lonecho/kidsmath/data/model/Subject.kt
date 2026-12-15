package com.lonecho.kidsmath.data.model

/**
 * 学科注册表的数据结构：学科 → 板块 → 题型。
 * 新增学科只需要在 registry 里注册 + 在 data/<subject>/ 加生成器，不改首页/答题页/存储骨架。
 */
data class Subject(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val sections: List<Section>,
)

data class Section(
    val id: String,
    val subjectId: String,
    val name: String,
    val icon: String,
)

/** 题型生成器接口：按题型生成 [count] 道题。 */
fun interface QuestionGenerator {
    fun generate(topic: Topic, count: Int): List<Question>
}
