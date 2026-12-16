package com.lonecho.kidsmath.data.math

import com.lonecho.kidsmath.data.model.Paper
import com.lonecho.kidsmath.data.model.PaperItem
import com.lonecho.kidsmath.data.model.PaperSection
import kotlin.math.abs
import kotlin.random.Random

/**
 * 期末检测卷生成器 —— 版式/题型照「北师大版二年级数学上册期末检测卷」（用户 2026-12-16 发来的图）抄：
 *
 *   一、我会填（每空 1 分，共 30 分）
 *      1. 比 38 多 27 的数是（ ），比 71 少 45 的数是（ ）。
 *      2. 在括号里填上合适的单位：铅笔长 18（ ），门高 2（ ）……
 *      3. 8 个 5 相加，写成乘法算式是（ ），读作（ ），乘数是（ ）和（ ），积是（ ）。
 *      4. 在○里填上“>”“<”或“=”。
 *      5. 把 20 个苹果平均分给 3 个小朋友，每人分（ ）个，还剩（ ）个。
 *      6. 从 32 里面连续减去 8，需要减（ ）次才能减完。
 *      7. 找规律填数。
 *      8. 在括号里填上合适的数。
 *   二、我会算（直接写出得数）（每题 2 分，共 16 分）
 *   三、列竖式计算（每题 4 分，共 24 分）
 *   四、解决问题（每题 6 分，共 30 分）
 */
object PaperGenerator {

    const val KEY_FINAL_UP = "paper_final_up"

    private fun r(rng: Random, from: Int, until: Int) = rng.nextInt(from, until)

    fun generate(key: String, rng: Random = Random.Default): Paper {
        val sec1 = ArrayList<PaperItem>()
        val sec2 = ArrayList<PaperItem>()
        val sec3 = ArrayList<PaperItem>()
        val sec4 = ArrayList<PaperItem>()

        // ---------- 一、我会填 ----------
        // 1. 比 a 多 b 的数是（ ），比 c 少 d 的数是（ ）。
        run {
            val a = r(rng, 20, 45); val b = r(rng, 12, 35)
            var c = r(rng, 55, 95); val d = r(rng, 20, 45)
            if (c - d < 5) c = d + r(rng, 8, 20)
            sec1.add(
                PaperItem(
                    template = "比 $a 多 $b 的数是（##），比 $c 少 $d 的数是（##）。",
                    answers = listOf((a + b).toString(), (c - d).toString()),
                )
            )
        }
        // 2. 填单位
        run {
            val pool = listOf(
                Triple("一支铅笔长约 18", "厘米", "18厘米"),
                Triple("教室的门高约 2", "米", "2米"),
                Triple("小明的身高约 130", "厘米", "130厘米"),
                Triple("一张课桌高约 70", "厘米", "70厘米"),
                Triple("一棵大树高约 10", "米", "10米"),
                Triple("一块橡皮厚约 1", "厘米", "1厘米"),
                Triple("一张床长约 2", "米", "2米"),
                Triple("教室的长约 8", "米", "8米"),
            ).shuffled(rng).take(4)
            val tpl = "在括号里填上合适的单位。\n" + pool.joinToString("；") { "${it.first}（##）" } + "。"
            sec1.add(PaperItem(tpl, pool.map { it.second }))
        }
        // 3. 乘法意义
        run {
            val m = r(rng, 2, 10); val n = r(rng, 2, 10)
            sec1.add(
                PaperItem(
                    template = " $n 个 $m 相加，写成乘法算式是（##），读作（##），其中乘数是（##）和（##），积是（##）。",
                    answers = listOf("$m×$n", "${m}乘${n}", "$m", "$n", (m * n).toString()),
                )
            )
        }
        // 4. 比较大小
        run {
            val cmps = ArrayList<Triple<String, String, String>>() // (式, 符号, 答案)
            val mulA = r(rng, 3, 10); val mulB = r(rng, 3, 10)
            val p = mulA * mulB
            cmps.add(Triple("$mulA×$mulB ○ ${p + r(rng, -3, 4)}", "", "?"))
            val divB = r(rng, 2, 10); val divA = r(rng, 2, 10)
            cmps.add(Triple("${divB * divA}÷$divB ○ ${divA + r(rng, -1, 2)}", "", "?"))
            val ma = r(rng, 4, 10); val mb = r(rng, 4, 10)
            cmps.add(Triple("$ma×$ma ○ ${ma * ma + r(rng, -6, 7)}", "", "?"))
            val x1 = r(rng, 2, 9); val x2 = r(rng, 2, 9)
            cmps.add(Triple("$x1×$x2 ○ ${x1 * x2}", "", "?"))
            // 单位比较
            val unitPool = listOf(
                Triple("1米 ○ 99厘米", ">", ">"),
                Triple("60厘米 ○ 6米", "<", "<"),
                Triple("1米 ○ 100厘米", "=", "="),
                Triple("5米 ○ 500厘米", "=", "="),
                Triple("80厘米 ○ 1米", "<", "<"),
                Triple("2米 ○ 20厘米", ">", ">"),
            ).shuffled(rng).take(2)
            for (u in unitPool) cmps.add(u)
            // 第一项是占位符，重新算符号
            val fixed = ArrayList<Pair<String, String>>()
            for ((i, c) in cmps.withIndex()) {
                val lhs = c.first.substringBefore(" ○ ")
                val rhs = c.first.substringAfter(" ○ ")
                val sym = if (c.third == "?") compareExpr(lhs, rhs, rng) else c.third
                fixed.add(("$lhs ○ $rhs" to sym))
            }
            val tpl = "在○里填上“>”“<”或“=”。\n" + fixed.joinToString("　　") { it.first }
            sec1.add(PaperItem(tpl, fixed.map { it.second }))
        }
        // 5. 平均分有剩余
        run {
            val k = r(rng, 3, 8)
            val per = r(rng, 3, 8)
            val total = k * per + r(rng, 1, k)
            sec1.add(
                PaperItem(
                    template = "把 $total 个苹果平均分给 $k 个小朋友，每个小朋友分（##）个，还剩（##）个。",
                    answers = listOf(per.toString(), (total - k * per).toString()),
                )
            )
        }
        // 6. 连续减
        run {
            val b = r(rng, 4, 10); val n = r(rng, 3, 9)
            sec1.add(
                PaperItem(
                    template = "从 ${b * n} 里面连续减去 $b，需要减（##）次才能减完。",
                    answers = listOf(n.toString()),
                )
            )
        }
        // 7. 找规律填数
        run {
            val d = r(rng, 3, 9); val s = r(rng, 2, 6)
            val up = (0..5).map { s + d * it }
            val d2 = r(rng, 5, 10); val n2 = r(rng, 7, 10)
            val down = (0..4).map { n2 * d2 - d2 * it }
            val tpl = "找规律填数。\n（1）${up.take(3).joinToString("、")}、（##）、（##）、${up[5]}。\n" +
                    "（2）${down.take(3).joinToString("、")}、（##）、（##）。"
            sec1.add(
                PaperItem(
                    template = tpl,
                    answers = listOf(up[3].toString(), up[4].toString(), down[3].toString(), down[4].toString()),
                )
            )
        }
        // 8. 括号里填合适的数
        run {
            val ans = ArrayList<String>()
            val parts = ArrayList<String>()
            // ( ) × 4 = 24
            val f1 = r(rng, 2, 10); val f2 = r(rng, 2, 10)
            parts.add("（##）×$f2=${f1 * f2}"); ans.add(f1.toString())
            val f3 = r(rng, 2, 10); val f4 = r(rng, 2, 10)
            parts.add("（##）÷$f4=${f3 * 1}"); ans.add((f3 * f4).toString())
            val pa = r(rng, 2, 10); val pb = r(rng, 2, 10)
            parts.add("${pa * pb}=（##）×$pa"); ans.add(pb.toString())
            val d1 = r(rng, 2, 10); val q1 = r(rng, 2, 10)
            parts.add("${d1 * q1}÷（##）=$q1"); ans.add(d1.toString())
            val d2 = r(rng, 2, 10); val q2 = r(rng, 2, 10)
            parts.add("${d2 * q2}÷（##）=$q2"); ans.add(d2.toString())
            sec1.add(PaperItem("在括号里填上合适的数。\n" + parts.chunked(3).joinToString("\n") { it.joinToString("　　") }, ans))
        }

        // ---------- 二、我会算（直接写出得数）8 题 ×2 = 16 分 ----------
        val quickMakers = listOf(
            { addQuick(rng) }, { subQuick(rng) }, { mulQuick(rng) }, { divQuick(rng) },
        )
        repeat(8) {
            val q = quickMakers[rng.nextInt(quickMakers.size)]()
            sec2.add(
                PaperItem(
                    template = "${q.first} = （##）",
                    answers = listOf(q.second),
                    answerBelow = false,
                )
            )
        }

        // ---------- 三、列竖式计算（每题 4 分，共 24 分）6 题 ----------
        val vert = ArrayList<Pair<String, String>>()
        vert.add(addPair(rng)); vert.add(subPair(rng)); vert.add(addPair(rng))
        vert.add(subPair(rng))
        run { val a = r(rng, 15, 45); val b = r(rng, 10, 30); val c = r(rng, 5, 100 - a - b).coerceAtLeast(5); vert.add("$a + $b + $c" to (a + b + c).toString()) }
        run { val a = r(rng, 60, 95); val b = r(rng, 10, 30); val c = r(rng, 5, a - b); vert.add("$a − $b − $c" to (a - b - c).toString()) }
        for (v in vert) sec3.add(PaperItem("${v.first} = ", listOf(v.second), answerBelow = true))

        // ---------- 四、解决问题（每题 6 分，共 30 分）5 题 ----------
        val wordKeys = listOf("wd_add", "wd_sub", "wd_compare", "wd_mul", "wd_div")
        for (k in wordKeys) {
            val q = WordBank.generate(k, 1, rng).first()
            sec4.add(PaperItem(q.prompt, listOf(q.answerText), answerBelow = true, hint = q.hint))
        }

        return Paper(
            title = "北师大版二年级数学上册期末检测卷",
            info = "时间：60 分钟　　满分：100 分",
            sections = listOf(
                PaperSection("一、我会填", "（每空 1 分，共 30 分）", sec1),
                PaperSection("二、我会算（直接写出得数）", "（每题 2 分，共 16 分）", sec2),
                PaperSection("三、列竖式计算", "（每题 4 分，共 24 分）", sec3),
                PaperSection("四、解决问题", "（每题 6 分，共 30 分）", sec4),
            ),
        )
    }

    // ---------- 工具 ----------

    private fun compareExpr(lhs: String, rhs: String, rng: Random): String {
        val l = eval(lhs)
        val r = eval(rhs)
        return when {
            l > r -> ">"
            l < r -> "<"
            else -> "="
        }
    }

    private fun eval(expr: String): Int {
        val e = expr.trim()
        if (e.endsWith("厘米") || e.endsWith("米")) return evalUnit(e)
        return try {
            val parts = e.split("×", "÷")
            if (e.contains("×")) {
                parts[0].trim().toInt() * parts[1].trim().toInt()
            } else if (e.contains("÷")) {
                parts[0].trim().toInt() / parts[1].trim().toInt()
            } else e.toInt()
        } catch (ex: Exception) {
            e.toIntOrNull() ?: 0
        }
    }

    /** 单位换算成「厘米」。 */
    private fun evalUnit(e: String): Int {
        return if (e.endsWith("厘米")) {
            e.removeSuffix("厘米").trim().toIntOrNull() ?: 0
        } else {
            (e.removeSuffix("米").trim().toIntOrNull() ?: 0) * 100
        }
    }

    private fun addQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 20, 80); val b = r(rng, 8, 100 - a)
        return "$a + $b" to (a + b).toString()
    }

    private fun subQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 40, 100); val b = r(rng, 8, a - 1)
        return "$a − $b" to (a - b).toString()
    }

    private fun mulQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 2, 10); val b = r(rng, 2, 10)
        return "$a × $b" to (a * b).toString()
    }

    private fun divQuick(rng: Random): Pair<String, String> {
        val b = r(rng, 2, 10); val q = r(rng, 2, 10)
        return "${b * q} ÷ $b" to q.toString()
    }

    private fun addPair(rng: Random): Pair<String, String> {
        val a = r(rng, 25, 70); val b = r(rng, 15, 100 - a)
        return "$a + $b" to (a + b).toString()
    }

    private fun subPair(rng: Random): Pair<String, String> {
        val a = r(rng, 55, 100); val b = r(rng, 20, a - 10)
        return "$a − $b" to (a - b).toString()
    }
}
