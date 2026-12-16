package com.lonecho.kidsmath.data.math

import com.lonecho.kidsmath.data.model.Paper
import com.lonecho.kidsmath.data.model.PaperItem
import com.lonecho.kidsmath.data.model.PaperSection
import kotlin.random.Random

/**
 * 期末检测卷生成器 —— 版式照「北师大版二年级数学上册期末检测卷」，
 * 2026-12-17 起把难度提高一档（用户：试卷太简单了）：
 *   一、我会填（每空 1 分，共 30 分）—— 多位数加减、最大能填几、单位换算、比较大小、找规律（含翻倍）、括号填数
 *   二、我会算（直接写出得数）（每题 2 分，共 16 分）—— 连加连减、乘加乘减、填括号、乘除混合
 *   三、列竖式计算（每题 4 分，共 24 分）—— 100 以内进位/退位、两步加减
 *   四、解决问题（每题 6 分，共 30 分）—— 两步应用题为主（WordBank.generateMixed）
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
        // 1. 比 a 多 b 的数是（ ），比 c 少 d 的数是（ ）
        run {
            val a = r(rng, 26, 48); val b = r(rng, 18, 35)
            var c = r(rng, 62, 96); val d = r(rng, 22, 42)
            if (c - d < 6) c = d + r(rng, 10, 24)
            sec1.add(
                PaperItem(
                    template = "比 $a 多 $b 的数是（##），比 $c 少 $d 的数是（##）。",
                    answers = listOf((a + b).toString(), (c - d).toString()),
                )
            )
        }
        // 2. 括号里最大能填几（二年级常考难题）
        run {
            val b1 = r(rng, 4, 9); val lim1 = b1 * r(rng, 4, 8) + r(rng, 1, b1)
            val b2 = r(rng, 4, 9); val lim2 = b2 * r(rng, 4, 8) + r(rng, 1, b2)
            val b3 = r(rng, 4, 9); val lim3 = b3 * r(rng, 4, 8) + r(rng, 1, b3)
            sec1.add(
                PaperItem(
                    template = "括号里最大能填几？\n（##）× $b1 < $lim1　　$b2 ×（##）< $lim2　　（##）× $b3 < $lim3",
                    answers = listOf(((lim1 - 1) / b1).toString(), ((lim2 - 1) / b2).toString(), ((lim3 - 1) / b3).toString()),
                )
            )
        }
        // 3. 单位：填合适单位 + 单位换算
        run {
            val pool = listOf(
                Pair("一支铅笔长约 18", "厘米"),
                Pair("教室的门高约 2", "米"),
                Pair("小明的身高约 130", "厘米"),
                Pair("一张课桌高约 70", "厘米"),
                Pair("一棵大树高约 10", "米"),
                Pair("一张床长约 2", "米"),
                Pair("教室的长约 8", "米"),
            ).shuffled(rng).take(3)
            val t1 = "在括号里填上合适的单位。\n" + pool.joinToString("；") { "${it.first}（##）" } + "。"
            val meters = r(rng, 2, 6)
            val cm1 = r(rng, 20, 50); val cm2 = 100 - cm1
            sec1.add(PaperItem(t1, pool.map { it.second }))
            sec1.add(
                PaperItem(
                    template = "$meters 米 =（##）厘米　　$cm1 厘米 + $cm2 厘米 =（##）厘米　　1 米 − 30 厘米 =（##）厘米",
                    answers = listOf((meters * 100).toString(), "100", "70"),
                )
            )
        }
        // 4. 乘法意义
        run {
            val m = r(rng, 3, 10); val n = r(rng, 3, 10)
            sec1.add(
                PaperItem(
                    template = "$n 个 $m 相加，写成乘法算式是（##），读作（##），其中乘数是（##）和（##），积是（##）。",
                    answers = listOf("$m×$n", "${m}乘${n}", "$m", "$n", (m * n).toString()),
                )
            )
        }
        // 5. 比较大小（8 个）
        run {
            val items = ArrayList<Pair<String, String>>()
            fun addCmp(lhs: String, rhs: String) {
                val l = eval(lhs); val rr = eval(rhs)
                val sym = when { l > rr -> ">"; l < rr -> "<"; else -> "=" }
                items.add("$lhs ○ $rhs" to sym)
            }
            val a1 = r(rng, 5, 9); val b1 = r(rng, 5, 9)
            addCmp("$a1×$b1", (a1 * b1 + r(rng, -4, 5)).toString())
            val d1 = r(rng, 3, 9); val q1 = r(rng, 3, 9)
            addCmp("${d1 * q1}÷$d1", (q1 + r(rng, -1, 2)).toString())
            val a2 = r(rng, 4, 9); val b2 = r(rng, 4, 9); val a3 = r(rng, 4, 9); val b3 = r(rng, 4, 9)
            addCmp("$a2×$b2", "$a3×$b3")
            val a4 = r(rng, 3, 9); val b4 = r(rng, 4, 9); val c4 = r(rng, 5, 20)
            addCmp("$a4×$b4+$c4", (a4 * b4 + c4 + r(rng, -5, 6)).toString())
            addCmp("1米", "99厘米")
            addCmp("60厘米", "6米")
            addCmp("5米", "500厘米")
            addCmp("80厘米+20厘米", "1米")
            val tpl = "在○里填上“>”“<”或“=”。\n" + items.chunked(4).joinToString("\n") { it.joinToString("　　") { x -> x.first } }
            sec1.add(PaperItem(tpl, items.map { it.second }))
        }
        // 6. 平均分有剩余
        run {
            val k = r(rng, 4, 8)
            val per = r(rng, 4, 9)
            val total = k * per + r(rng, 1, k)
            sec1.add(
                PaperItem(
                    template = "把 $total 个苹果平均分给 $k 个小朋友，每个小朋友分（##）个，还剩（##）个。",
                    answers = listOf(per.toString(), (total - k * per).toString()),
                )
            )
        }
        // 7. 连续加、连续减
        run {
            val b = r(rng, 4, 9); val n = r(rng, 4, 9)
            sec1.add(
                PaperItem(
                    template = "从 ${b * n} 里面连续减去 $b，需要减（##）次才能减完；$b 个 $n 相加，和是（##）。",
                    answers = listOf(n.toString(), (b * n).toString()),
                )
            )
        }
        // 8. 找规律填数（等差 ±、翻倍）
        run {
            val d = r(rng, 4, 9); val s = r(rng, 2, 7)
            val up = (0..5).map { s + d * it }
            val d2 = r(rng, 5, 10); val n2 = r(rng, 7, 10)
            val down = (0..4).map { n2 * d2 - d2 * it }
            val start = r(rng, 2, 5)
            val dbl = (0..4).map { start * (1 shl it) }
            val tpl = "找规律填数。\n（1）${up.take(3).joinToString("、")}、（##）、（##）、${up[5]}。\n" +
                    "（2）${down.take(3).joinToString("、")}、（##）、（##）。\n" +
                    "（3）${dbl.take(3).joinToString("、")}、（##）、（##）。"
            sec1.add(
                PaperItem(
                    template = tpl,
                    answers = listOf(up[3].toString(), up[4].toString(), down[3].toString(), down[4].toString(), dbl[3].toString(), dbl[4].toString()),
                )
            )
        }
        // 9. 括号里填合适的数（6 小题）
        run {
            val ans = ArrayList<String>()
            val parts = ArrayList<String>()
            val f1 = r(rng, 3, 10); val f2 = r(rng, 3, 10)
            parts.add("（##）×$f2=${f1 * f2}"); ans.add(f1.toString())
            val f3 = r(rng, 3, 10); val f4 = r(rng, 3, 10)
            parts.add("（##）÷$f4=${f3}"); ans.add((f3 * f4).toString())
            val pa = r(rng, 3, 10); val pb = r(rng, 3, 10)
            parts.add("${pa * pb}=（##）×$pa"); ans.add(pb.toString())
            val d1 = r(rng, 3, 10); val q1 = r(rng, 3, 10)
            parts.add("${d1 * q1}÷（##）=$q1"); ans.add(d1.toString())
            val d2 = r(rng, 3, 10); val q2 = r(rng, 3, 10)
            parts.add("${d2 * q2}÷（##）=$q2"); ans.add(d2.toString())
            val f5 = r(rng, 3, 10); val f6 = r(rng, 3, 10)
            parts.add("$f6×（##）=${f5 * f6}"); ans.add(f5.toString())
            sec1.add(PaperItem("在括号里填上合适的数。\n" + parts.chunked(3).joinToString("\n") { it.joinToString("　　") }, ans))
        }

        // ---------- 二、我会算（直接写出得数，8 题 ×2 = 16 分） ----------
        run {
            val makers = listOf(
                { addsub100(rng) }, { add3q(rng) }, { sub3q(rng) }, { mulPlusQuick(rng) },
                { mulSubQuick(rng) }, { muldivQuick(rng) }, { fillQuick(rng) }, { fillMulQuick(rng) },
            )
            var bag = makers.shuffled(rng).toMutableList()
            val used = HashSet<String>()
            var guard = 0
            while (sec2.size < 8 && guard < 200) {
                guard++
                if (bag.isEmpty()) bag = makers.shuffled(rng).toMutableList()
                val (prompt, ans) = bag.removeAt(0)()
                if (used.add(prompt)) sec2.add(PaperItem(if (prompt.contains("（##）")) prompt else "$prompt = （##）", listOf(ans)))
            }
            while (sec2.size < 8) {
                val (prompt, ans) = makers[rng.nextInt(makers.size)]()
                sec2.add(PaperItem(if (prompt.contains("（##）")) prompt else "$prompt = （##）", listOf(ans)))
            }
        }

        // ---------- 三、列竖式计算（6 题 ×4 = 24 分） ----------
        run {
            val vert = ArrayList<Pair<String, String>>()
            vert.add(addPair(rng, 38, 79)); vert.add(subPair(rng, 55, 99))
            var a: Int; var b: Int; var c: Int
            do { a = r(rng, 18, 40); b = r(rng, 14, 36) } while (a + b > 80)
            c = r(rng, 12, 100 - a - b)
            vert.add("$a + $b + $c" to (a + b + c).toString())
            do { a = r(rng, 72, 99); b = r(rng, 14, 34) } while (a - b < 42)
            c = r(rng, 12, a - b - 4)
            vert.add("$a − $b − $c" to (a - b - c).toString())
            do { a = r(rng, 22, 58); b = r(rng, 16, 38) } while (a + b > 96)
            c = r(rng, 10, a + b)
            vert.add("$a + $b − $c" to (a + b - c).toString())
            do { a = r(rng, 58, 99); b = r(rng, 16, 34) } while (a - b > 88 || a - b < 24)
            c = r(rng, 10, minOf(30, 100 - (a - b)))
            vert.add("$a − $b + $c" to (a - b + c).toString())
            for ((i, v) in vert.withIndex()) {
                if (i >= 6) break
                sec3.add(PaperItem("${v.first} = ", listOf(v.second), answerBelow = true))
            }
        }

        // ---------- 四、解决问题（5 题 ×6 = 30 分，两步应用题为主） ----------
        run {
            val qs = WordBank.generateMixed(5, rng)
            for (q in qs) {
                val fullPrompt = if (q.table != null) q.table!!.joinToString("　") + "\n" + q.prompt else q.prompt
                sec4.add(PaperItem(fullPrompt, listOf(q.answerText), answerBelow = true, hint = q.hint))
            }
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

    // ---------- 口算小题 ----------

    private fun addsub100(rng: Random): Pair<String, String> {
        return if (rng.nextBoolean()) {
            val a = r(rng, 18, 45); val b = r(rng, 15, 100 - a); val c = r(rng, 12, a + b)
            "$a + $b − $c" to (a + b - c).toString()
        } else {
            val a = r(rng, 40, 95); val b = r(rng, 12, a - 10); val c = r(rng, 8, 100 - (a - b))
            "$a − $b + $c" to (a - b + c).toString()
        }
    }

    private fun add3q(rng: Random): Pair<String, String> {
        val a = r(rng, 15, 35); val b = r(rng, 12, 35); val c = r(rng, 8, 100 - a - b)
        return "$a + $b + $c" to (a + b + c).toString()
    }

    private fun sub3q(rng: Random): Pair<String, String> {
        val a = r(rng, 60, 99); val b = r(rng, 12, 30); val c = r(rng, 8, a - b)
        return "$a − $b − $c" to (a - b - c).toString()
    }

    private fun mulPlusQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 3, 9); val b = r(rng, 3, 9); val c = r(rng, 5, 22)
        return "$a × $b + $c" to (a * b + c).toString()
    }

    private fun mulSubQuick(rng: Random): Pair<String, String> {
        var a: Int; var b: Int
        do { a = r(rng, 4, 9); b = r(rng, 4, 9) } while (a * b < 15)
        val c = r(rng, 4, a * b - 2)
        return "$a × $b − $c" to (a * b - c).toString()
    }

    private fun muldivQuick(rng: Random): Pair<String, String> {
        repeat(100) {
            val a = r(rng, 3, 9); val b = r(rng, 3, 9); val c = r(rng, 2, 9)
            if ((a * b) % c == 0) return "$a × $b ÷ $c" to (a * b / c).toString()
        }
        return "2 × 3 ÷ 6" to "1"
    }

    private fun fillQuick(rng: Random): Pair<String, String> {
        return when (r(rng, 0, 3)) {
            0 -> { val x = r(rng, 20, 60); val ans = r(rng, 8, 100 - x); "$x + （##） = ${x + ans}" to ans.toString() }
            1 -> { val ans = r(rng, 12, 60); val y = r(rng, 10, 100 - ans); "（##） + $y = ${ans + y}" to ans.toString() }
            else -> { val a = r(rng, 40, 99); val ans = r(rng, 8, a - 5); "$a − （##） = ${a - ans}" to ans.toString() }
        }
    }

    private fun fillMulQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 3, 10); val b = r(rng, 3, 10)
        return if (rng.nextBoolean()) "（##） × $b = ${a * b}" to a.toString()
        else "$a × （##） = ${a * b}" to b.toString()
    }

    // ---------- 竖式 ----------

    private fun addPair(rng: Random, lo: Int, hi: Int): Pair<String, String> {
        val a = r(rng, lo, hi); val b = r(rng, 16, 100 - a)
        return "$a + $b" to (a + b).toString()
    }

    private fun subPair(rng: Random, lo: Int, hi: Int): Pair<String, String> {
        val a = r(rng, lo, hi); val b = r(rng, 16, a - 8)
        return "$a − $b" to (a - b).toString()
    }

    // ---------- 工具 ----------

    private fun eval(expr: String): Int {
        var e = expr.trim()
        e = Regex("(\\d+)\\s*米").replace(e) { m -> (m.groupValues[1].toInt() * 100).toString() }
        e = e.replace("厘米", "")
        return evalPlain(e)
    }

    private fun evalPlain(e: String): Int {
        return try {
            val tokens = Regex("\\d+|[+−×÷]").findAll(e).map { it.value }.toList()
            if (tokens.isEmpty()) return 0
            val nums = ArrayList<Int>(); val ops = ArrayList<Char>()
            nums.add(tokens[0].toInt())
            var i = 1
            while (i + 1 < tokens.size) {
                ops.add(tokens[i][0]); nums.add(tokens[i + 1].toInt()); i += 2
            }
            var k = 0
            while (k < ops.size) {
                if (ops[k] == '×' || ops[k] == '÷') {
                    val v = if (ops[k] == '×') nums[k] * nums[k + 1] else nums[k] / nums[k + 1]
                    nums[k] = v; nums.removeAt(k + 1); ops.removeAt(k)
                } else k++
            }
            var res = nums[0]
            for (j in ops.indices) res = if (ops[j] == '+') res + nums[j + 1] else res - nums[j + 1]
            res
        } catch (ex: Exception) {
            0
        }
    }
}
