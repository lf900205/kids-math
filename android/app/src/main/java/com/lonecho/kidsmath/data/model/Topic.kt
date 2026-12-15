package com.lonecho.kidsmath.data.model

/** 答题键盘类型。数学用 NUMERIC；语文以后用 CHOICE / PINYIN 等。 */
enum class InputMode { NUMERIC, CHOICE, PINYIN, HANZI, TEXT }

/**
 * 题型（通用，不假设是数学）。[key] 全局唯一；[subjectId]/[sectionId] 关联学科与板块。
 */
data class Topic(
    val key: String,
    val subjectId: String,
    val sectionId: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val inputMode: InputMode = InputMode.NUMERIC,
    val maxInputLen: Int = 3,
)
