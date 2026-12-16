package com.lonecho.kidsmath.data.math

import com.lonecho.kidsmath.data.model.Question
import kotlin.random.Random

/** 二年级口算生成器（10 类）。约束：结果 0..100，减法非负，除法整除。 */
object QuickGenerator {

    private fun q(text: String, answer: Int) = Question(text, answer.toString())

    private fun r(rng: Random, from: Int, until: Int) = rng.nextInt(from, until)

    fun generate(key: String, count: Int, rng: Random = Random.Default): List<Question> {
        val out = ArrayList<Question>(count)
        val seen = HashSet<String>()
        var guard = 0
        val maxGuard = count * 60
        while (out.size < count && guard < maxGuard) {
            guard++
            val x = make(key, rng)
            if (seen.add(x.prompt)) out.add(x)
        }
        while (out.size < count) out.add(make(key, rng))
        return out
    }

    private val mixedKeys = listOf(
        "add100", "sub100", "addsub100", "fill100", "add3", "sub3",
        "mul", "div", "muldiv", "fillmul",
    )

    /** 混合所有口算题型（一套卷子里各类随机混合、同类不连出）。 */
    fun generateMixed(count: Int, rng: Random = Random.Default): List<Question> {
        val out = ArrayList<Question>(count)
        val seen = HashSet<String>()
        var bag: MutableList<String> = mutableListOf()
        var guard = 0
        while (out.size < count && guard < count * 60) {
            guard++
            if (bag.isEmpty()) bag = mixedKeys.shuffled(rng).toMutableList()
            val key = bag.removeAt(0)
            val q = make(key, rng)
            if (seen.add(q.prompt)) out.add(q)
        }
        while (out.size < count) out.add(make(mixedKeys[rng.nextInt(mixedKeys.size)], rng))
        return out
    }

    private fun make(key: String, rng: Random): Question = when (key) {
        "add100" -> add100(rng)
        "sub100" -> sub100(rng)
        "addsub100" -> addsub100(rng)
        "fill100" -> fill100(rng)
        "add3" -> add3(rng)
        "sub3" -> sub3(rng)
        "mul" -> { val a = r(rng, 2, 10); val b = r(rng, 2, 10); q("$a × $b = ?", a * b) }
        "div" -> { val b = r(rng, 2, 10); val ans = r(rng, 2, 10); q("${b * ans} ÷ $b = ?", ans) }
        "muldiv" -> muldiv(rng)
        "fillmul" -> fillMul(rng)
        else -> add100(rng)
    }

    /** 100 以内加法：结果 ≤ 100，含进位。 */
    private fun add100(rng: Random): Question {
        val a = r(rng, 10, 90)
        val b = r(rng, 5, 100 - a)
        return q("$a + $b = ?", a + b)
    }

    /** 100 以内减法：结果 ≥ 0，含退位。 */
    private fun sub100(rng: Random): Question {
        val a = r(rng, 30, 100)
        val b = r(rng, 5, a)
        return q("$a − $b = ?", a - b)
    }

    /** 100 以内加减混合：a + b − c 或 a − b + c，中间结果 0..100。 */
    private fun addsub100(rng: Random): Question {
        if (rng.nextBoolean()) {
            val a = r(rng, 10, 60)
            val b = r(rng, 5, 100 - a)
            val c = r(rng, 5, a + b)
            return q("$a + $b − $c = ?", a + b - c)
        }
        val a = r(rng, 20, 100)
        val b = r(rng, 5, a)
        val c = r(rng, 3, 100 - (a - b))
        return q("$a − $b + $c = ?", a - b + c)
    }

    /** 100 以内填括号：x + (?) = y / (?) + y = z / a − (?) = y / (?) − y = z。 */
    private fun fill100(rng: Random): Question = when (r(rng, 0, 4)) {
        0 -> {
            val x = r(rng, 10, 60); val ans = r(rng, 5, 100 - x)
            q("${x} + (  ) = ${x + ans}", ans)
        }
        1 -> {
            val ans = r(rng, 5, 60); val y = r(rng, 5, 100 - ans)
            q("(  ) + ${y} = ${ans + y}", ans)
        }
        2 -> {
            val a = r(rng, 20, 100); val ans = r(rng, 4, a); val y = a - ans
            q("$a − (  ) = ${y}", ans)
        }
        else -> {
            val y = r(rng, 5, 40); val ans = r(rng, 10, 100 - y)
            q("(  ) − ${y} = ${ans - y}", ans)
        }
    }

    /** 三个数相加：a + b + c ≤ 100。 */
    private fun add3(rng: Random): Question {
        val a = r(rng, 10, 40)
        val b = r(rng, 5, 40)
        val c = r(rng, 5, 100 - a - b)
        return q("$a + $b + $c = ?", a + b + c)
    }

    /** 连减：a − b − c ≥ 0。 */
    private fun sub3(rng: Random): Question {
        val a = r(rng, 40, 100)
        val b = r(rng, 5, a - 5)
        val c = r(rng, 3, a - b + 1)
        return q("$a − $b − $c = ?", a - b - c)
    }

    /** 乘除混合：a × b ÷ c，先乘后除，整除，结果 ≤ 81。 */
    private fun muldiv(rng: Random): Question {
        repeat(100) {
            val a = r(rng, 2, 10); val b = r(rng, 2, 10); val c = r(rng, 2, 10)
            val prod = a * b
            if (prod % c == 0) return q("$a × $b ÷ $c = ?", prod / c)
        }
        return q("2 × 3 ÷ 6 = ?", 1)
    }

    /** 乘法填括号：(?) × b = prod 或 a × (?) = prod。 */
    private fun fillMul(rng: Random): Question {
        val a = r(rng, 2, 10); val b = r(rng, 2, 10)
        return if (rng.nextBoolean()) q("(  ) × $b = ${a * b}", a)
        else q("$a × (  ) = ${a * b}", b)
    }
}
