package com.lonecho.kidsmath.data.math

import com.lonecho.kidsmath.data.model.Paper
import com.lonecho.kidsmath.data.model.PaperItem
import com.lonecho.kidsmath.data.model.PaperSection
import kotlin.random.Random

/**
 * 期末检测卷生成器（v1.17 起：模板池化，换一套时每个大题的题型都会变，不只是换数字）。
 *
 *   一、我会填（每空 1 分，共 30 分）—— 12 种填空题模板里随机抽 10 种
 *   二、我会算（每题 2 分，共 16 分）—— 12 种口算类型里随机抽 8 种
 *   三、列竖式计算（每题 4 分，共 24 分）—— 8 种竖式里随机抽 6 种
 *   四、解决问题（每题 6 分，共 30 分）—— 11 种应用题（两步为主）里随机抽 5 种
 */
object PaperGenerator {

    const val KEY_FINAL_UP = "paper_final_up"

    private fun r(rng: Random, from: Int, until: Int) = rng.nextInt(from, until)

    fun generate(key: String, rng: Random = Random.Default): Paper {
        val sec1 = buildFill(rng)
        val sec2 = buildCalc(rng)
        val sec3 = buildVertical(rng)
        val sec4 = buildWord(rng)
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

    // ===================== 一、我会填（12 种模板抽 10 种） =====================

    private fun buildFill(rng: Random): List<PaperItem> {
        val pool: List<() -> PaperItem> = listOf(
            { fMoreLess(rng) }, { fMaxFill(rng) }, { fUnits(rng) }, { fUnitConvert(rng) },
            { fMulMeaning(rng) }, { fCompare(rng) }, { fAverageRemain(rng) }, { fContinuous(rng) },
            { fPatterns(rng) }, { fBrackets(rng) }, { fFactors(rng) }, { fTableMeaning(rng) },
        )
        return pool.shuffled(rng).take(10).map { it() }
    }

    /** 比 a 多 b / 比 c 少 d */
    private fun fMoreLess(rng: Random): PaperItem {
        val a = r(rng, 26, 48); val b = r(rng, 18, 35)
        var c = r(rng, 62, 96); val d = r(rng, 22, 42)
        if (c - d < 6) c = d + r(rng, 10, 24)
        return PaperItem(
            "比 $a 多 $b 的数是（##），比 $c 少 $d 的数是（##）。",
            listOf((a + b).toString(), (c - d).toString()),
        )
    }

    /** 括号里最大能填几 */
    private fun fMaxFill(rng: Random): PaperItem {
        fun one(): Pair<String, String> {
            val b = r(rng, 4, 9); val lim = b * r(rng, 4, 8) + r(rng, 1, b)
            return "（##）× $b < $lim" to ((lim - 1) / b).toString()
        }
        val x = one(); val y = one(); val z = one()
        val tpl = "括号里最大能填几？\n${x.first}\n${y.first}\n${z.first}"
        return PaperItem(tpl, listOf(x.second, y.second, z.second))
    }

    /** 填单位 */
    private fun fUnits(rng: Random): PaperItem {
        val pool = listOf(
            "一支铅笔长约 18" to "厘米", "教室的门高约 2" to "米", "小明的身高约 130" to "厘米",
            "一张课桌高约 70" to "厘米", "一棵大树高约 10" to "米", "一张床长约 2" to "米",
            "教室的长约 8" to "米",
        ).shuffled(rng).take(3)
        val tpl = "在括号里填上合适的单位。\n" + pool.joinToString("；") { "${it.first}（##）" } + "。"
        return PaperItem(tpl, pool.map { it.second })
    }

    /** 单位换算 */
    private fun fUnitConvert(rng: Random): PaperItem {
        val meters = r(rng, 2, 6)
        val cm1 = r(rng, 20, 50)
        val cm2 = 100 - cm1
        val a = r(rng, 10, 40)
        return PaperItem(
            "$meters 米 =（##）厘米\n$cm1 厘米 + $cm2 厘米 =（##）厘米\n$cm1 厘米 + $a 厘米 =（##）厘米",
            listOf((meters * 100).toString(), "100", (cm1 + a).toString()),
        )
    }

    /** 乘法意义 */
    private fun fMulMeaning(rng: Random): PaperItem {
        val m = r(rng, 3, 10); val n = r(rng, 3, 10)
        return PaperItem(
            "$n 个 $m 相加，写成乘法算式是（##），读作（##），其中乘数是（##）和（##），积是（##）。",
            listOf("$m×$n", "${m}乘${n}", "$m", "$n", (m * n).toString()),
        )
    }

    /** 比较大小（8 个 ○），每次随机抽 5 种比较类型 + 固定 3 个单位比较 */
    private fun fCompare(rng: Random): PaperItem {
        val items = ArrayList<Pair<String, String>>()
        fun addCmp(lhs: String, rhs: String) {
            val l = eval(lhs); val rr = eval(rhs)
            val sym = when { l > rr -> ">"; l < rr -> "<"; else -> "=" }
            items.add("$lhs（##）$rhs" to sym)
        }
        val a1 = r(rng, 5, 9); val b1 = r(rng, 5, 9)
        addCmp("$a1×$b1", (a1 * b1 + r(rng, -4, 5)).toString())
        val d1 = r(rng, 3, 9); val q1 = r(rng, 3, 9)
        addCmp("${d1 * q1}÷$d1", (q1 + r(rng, -1, 2)).toString())
        val a2 = r(rng, 4, 9); val b2 = r(rng, 4, 9); val a3 = r(rng, 4, 9); val b3 = r(rng, 4, 9)
        addCmp("$a2×$b2", "$a3×$b3")
        val a4 = r(rng, 3, 9); val b4 = r(rng, 4, 9); val c4 = r(rng, 5, 20)
        addCmp("$a4×$b4+$c4", (a4 * b4 + c4 + r(rng, -5, 6)).toString())
        val m1 = r(rng, 1, 9); val m2 = r(rng, 1, 9)
        addCmp("$m1 米", "${m2 * 100 + r(rng, -60, 60)} 厘米")
        addCmp("1米", "99厘米")
        addCmp("60厘米", "6米")
        addCmp("80厘米+20厘米", "1米")
        val tpl = "在括号里填上“>”“<”或“=”。\n" + items.chunked(2).joinToString("\n") { chunk -> chunk.joinToString("　　") { x -> x.first } }
        return PaperItem(tpl, items.map { it.second })
    }

    /** 平均分有剩余 */
    private fun fAverageRemain(rng: Random): PaperItem {
        val k = r(rng, 4, 8)
        val per = r(rng, 4, 9)
        val total = k * per + r(rng, 1, k)
        return PaperItem(
            "把 $total 个苹果平均分给 $k 个小朋友，每个小朋友分（##）个，还剩（##）个。",
            listOf(per.toString(), (total - k * per).toString()),
        )
    }

    /** 连续减 + 几个几相加 */
    private fun fContinuous(rng: Random): PaperItem {
        val b = r(rng, 4, 9); val n = r(rng, 4, 9)
        return PaperItem(
            "从 ${b * n} 里面连续减去 $b，需要减（##）次才能减完；$n 个 $b 相加，和是（##）。",
            listOf(n.toString(), (b * n).toString()),
        )
    }

    /** 找规律填数：三种规律随机选两种（等差增 / 等差减 / 翻倍） */
    private fun fPatterns(rng: Random): PaperItem {
        val kinds = listOf("up", "down", "double").shuffled(rng).take(2)
        val sb = StringBuilder("找规律填数。\n")
        val answers = ArrayList<String>()
        for ((idx, kind) in kinds.withIndex()) {
            when (kind) {
                "up" -> {
                    val d = r(rng, 4, 9); val s = r(rng, 2, 7)
                    val seq = (0..5).map { s + d * it }
                    sb.append("（${idx + 1}）${seq.take(3).joinToString("、")}、（##）、（##）、${seq[5]}。\n")
                    answers.add(seq[3].toString()); answers.add(seq[4].toString())
                }
                "down" -> {
                    val d = r(rng, 5, 10); val n = r(rng, 7, 10)
                    val seq = (0..4).map { n * d - d * it }
                    sb.append("（${idx + 1}）${seq.take(3).joinToString("、")}、（##）、（##）。\n")
                    answers.add(seq[3].toString()); answers.add(seq[4].toString())
                }
                else -> {
                    val start = r(rng, 2, 5)
                    val seq = (0..4).map { start * (1 shl it) }
                    sb.append("（${idx + 1}）${seq.take(3).joinToString("、")}、（##）、（##）。\n")
                    answers.add(seq[3].toString()); answers.add(seq[4].toString())
                }
            }
        }
        return PaperItem(sb.toString().trimEnd('\n'), answers)
    }

    /** 括号填数（6 小题） */
    private fun fBrackets(rng: Random): PaperItem {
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
        val f5 = r(rng, 3, 10); val f6 = r(rng, 3, 10)
        parts.add("$f6×（##）=${f5 * f6}"); ans.add(f5.toString())
        val d2 = r(rng, 3, 10); val q2 = r(rng, 3, 10)
        parts.add("${d2 * q2}÷${d2} =（##）"); ans.add(q2.toString())
        return PaperItem("在括号里填上合适的数。\n" + parts.chunked(2).joinToString("\n") { it.joinToString("　　") }, ans)
    }

    /** 因数与积 */
    private fun fFactors(rng: Random): PaperItem {
        val a = r(rng, 3, 9); val b = r(rng, 3, 9)
        return PaperItem(
            "一个乘数是 $a，另一个乘数是 $b，积是（##）；被除数是 ${a * b}，除数是 $b，商是（##）。",
            listOf((a * b).toString(), a.toString()),
        )
    }

    /** 口诀 + 乘法意义 */
    private fun fTableMeaning(rng: Random): PaperItem {
        val a = r(rng, 3, 9); val b = r(rng, 3, 9)
        val x = minOf(a, b); val y = maxOf(a, b)
        return PaperItem(
            "把口诀补充完整：${numCn(x)}${numCn(y)}（##）；$x × $y =（##），表示（##）个 $x 相加。",
            listOf(numCn(x * y), (x * y).toString(), "$y"),
        )
    }

    private val CN = listOf("零", "一", "二", "三", "四", "五", "六", "七", "八", "九")
    private fun numCn(n: Int): String {
        if (n < 10) return CN[n]
        val t = n / 10; val o = n % 10
        if (t == 1) return "十" + (if (o == 0) "" else CN[o])
        return CN[t] + "十" + (if (o == 0) "" else CN[o])
    }

    // ===================== 二、我会算（12 种 × 抽 8） =====================

    private fun buildCalc(rng: Random): List<PaperItem> {
        val makers: List<() -> Pair<String, String>> = listOf(
            { addsub100(rng) }, { add3q(rng) }, { sub3q(rng) }, { mulPlusQuick(rng) },
            { mulSubQuick(rng) }, { muldivQuick(rng) }, { fillQuick(rng) }, { fillMulQuick(rng) },
            { add100q(rng) }, { sub100q(rng) }, { mulQuick(rng) }, { divQuick(rng) },
        )
        val bag = makers.shuffled(rng).take(8).toMutableList()
        val out = ArrayList<PaperItem>()
        val used = HashSet<String>()
        for (m in bag) {
            var p = m()
            var guard = 0
            while (!used.add(p.first) && guard++ < 20) p = m()
            out.add(PaperItem(if (p.first.contains("（##）")) p.first else "${p.first} = （##）", listOf(p.second)))
        }
        return out
    }

    private fun add100q(rng: Random): Pair<String, String> {
        val a = r(rng, 25, 75); val b = r(rng, 18, 100 - a)
        return "$a + $b" to (a + b).toString()
    }

    private fun sub100q(rng: Random): Pair<String, String> {
        val a = r(rng, 50, 99); val b = r(rng, 18, a - 12)
        return "$a − $b" to (a - b).toString()
    }

    private fun mulQuick(rng: Random): Pair<String, String> {
        val a = r(rng, 3, 10); val b = r(rng, 3, 10)
        return "$a × $b" to (a * b).toString()
    }

    private fun divQuick(rng: Random): Pair<String, String> {
        val b = r(rng, 3, 10); val q = r(rng, 3, 10)
        return "${b * q} ÷ $b" to q.toString()
    }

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

    // ===================== 三、列竖式（8 种抽 6） =====================

    private fun buildVertical(rng: Random): List<PaperItem> {
        val pool: List<() -> Pair<String, String>> = listOf(
            { addPair(rng, 38, 79) }, { subPair(rng, 55, 99) },
            { add3v(rng) }, { sub3v(rng) }, { addsubv(rng) }, { subaddv(rng) },
            { addPair(rng, 25, 60) }, { subPair(rng, 60, 95) },
        )
        val out = ArrayList<PaperItem>()
        val used = HashSet<String>()
        for (f in pool.shuffled(rng).take(6)) {
            var p = f()
            var guard = 0
            while (!used.add(p.first) && guard++ < 20) p = f()
            out.add(PaperItem("${p.first} = ", listOf(p.second), answerBelow = true))
        }
        return out
    }

    private fun add3v(rng: Random): Pair<String, String> {
        var a: Int; var b: Int
        do { a = r(rng, 18, 40); b = r(rng, 14, 36) } while (a + b > 80)
        val c = r(rng, 12, 100 - a - b)
        return "$a + $b + $c" to (a + b + c).toString()
    }

    private fun sub3v(rng: Random): Pair<String, String> {
        var a: Int; var b: Int
        do { a = r(rng, 72, 99); b = r(rng, 14, 34) } while (a - b < 42)
        val c = r(rng, 12, a - b - 4)
        return "$a − $b − $c" to (a - b - c).toString()
    }

    private fun addsubv(rng: Random): Pair<String, String> {
        var a: Int; var b: Int
        do { a = r(rng, 22, 58); b = r(rng, 16, 38) } while (a + b > 96)
        val c = r(rng, 10, a + b)
        return "$a + $b − $c" to (a + b - c).toString()
    }

    private fun subaddv(rng: Random): Pair<String, String> {
        var a: Int; var b: Int
        do { a = r(rng, 58, 99); b = r(rng, 16, 34) } while (a - b > 88 || a - b < 24)
        val c = r(rng, 10, minOf(30, 100 - (a - b)))
        return "$a − $b + $c" to (a - b + c).toString()
    }

    private fun addPair(rng: Random, lo: Int, hi: Int): Pair<String, String> {
        val a = r(rng, lo, hi); val b = r(rng, 16, 100 - a)
        return "$a + $b" to (a + b).toString()
    }

    private fun subPair(rng: Random, lo: Int, hi: Int): Pair<String, String> {
        val a = r(rng, lo, hi); val b = r(rng, 16, a - 8)
        return "$a − $b" to (a - b).toString()
    }

    // ===================== 四、解决问题（11 种抽 5，两步为主） =====================

    private fun buildWord(rng: Random): List<PaperItem> {
        val qs = WordBank.generateMixed(5, rng)
        return qs.map { q ->
            val fullPrompt = if (q.table != null) q.table!!.joinToString("　") + "\n" + q.prompt else q.prompt
            PaperItem(fullPrompt, listOf(q.answerText), answerBelow = true, hint = q.hint)
        }
    }

    // ===================== 工具 =====================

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
