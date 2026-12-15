package com.lonecho.kidsmath.data.model

/**
 * 一道题（通用）。答案用 [answerText]（字符串形式）——数学是 "62"，语文以后可以是汉字/拼音/选项。
 *
 * - [prompt]：题干（口算算式或应用题句子）
 * - [hint]：答错后的思路提示
 * - [visual]：应用题的实物小图（画图用）
 * - [table]：看表格题的表格行（如 "游泳 25 人"）
 * - [choices]：选择题的选项（InputMode.CHOICE 时用）
 */
data class Question(
    val prompt: String,
    val answerText: String,
    val hint: String? = null,
    val visual: Visual? = null,
    val table: List<String>? = null,
    val choices: List<String>? = null,
    val inputMode: InputMode = InputMode.NUMERIC,
) {
    val answerInt: Int? get() = answerText.toIntOrNull()
}

/**
 * 应用题的实物图描述：第一行画 [topCount] 个 [emoji]，中间 [sign]，
 * 第二行画 [bottomCount] 个（可为 0）。
 */
data class Visual(
    val emoji: String,
    val topLabel: String,
    val topCount: Int,
    val sign: String? = null,
    val bottomLabel: String? = null,
    val bottomCount: Int = 0,
)

/** 判题器：默认比较 `answerText`（去首尾空格）。语文以后可自定义（忽略大小写/声调）。 */
interface Grader {
    fun check(question: Question, input: String): Boolean
}

object DefaultGrader : Grader {
    override fun check(question: Question, input: String): Boolean =
        input.trim() == question.answerText.trim()
}
