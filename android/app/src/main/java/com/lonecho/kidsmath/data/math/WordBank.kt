package com.lonecho.kidsmath.data.math

import com.lonecho.kidsmath.data.model.Question
import com.lonecho.kidsmath.data.model.Visual
import kotlin.random.Random

/**
 * 二年级应用题生成器（9 类，定稿参考 = tools/word_gen.py）。
 * 约束：数字 ≤ 100；减法非负；中间结果不越界；除法整除；乘法 1–9 口诀。
 */
object WordBank {

    private data class Item(val emoji: String, val name: String, val unit: String)

    private val addItems = listOf(
        Item("🍎", "苹果", "个"), Item("🍊", "橘子", "个"), Item("🍬", "糖果", "颗"),
        Item("✏️", "铅笔", "支"), Item("📗", "本子", "本"), Item("⚽", "皮球", "个"),
        Item("🌸", "花", "朵"), Item("📕", "书", "本"),
    )

    private val leaveItems = listOf(
        Item("🐦", "小鸟", "只"), Item("🐟", "小鱼", "条"), Item("🦋", "蝴蝶", "只"),
        Item("🍎", "苹果", "个"), Item("🍬", "糖果", "颗"), Item("🍪", "饼干", "块"),
        Item("✏️", "铅笔", "支"), Item("🌸", "花", "朵"),
    )

    private val verbByEmoji = mapOf(
        "🐟" to "游走了", "🐦" to "飞走了", "🦋" to "飞走了", "🍎" to "吃掉了",
        "🍬" to "吃掉了", "🍪" to "吃掉了", "✏️" to "用掉了", "🌸" to "摘走了",
    )

    private val names = listOf("小明", "小红", "乐乐", "丫丫", "东东", "朵朵", "天天")

    /** 2 读「两」：两个、两朵、两本（口语更自然）。 */
    private fun cnt(n: Int, unit: String): String = (if (n == 2) "两" else n.toString()) + unit

    private fun pickName(r: Random, exclude: String? = null): String {
        repeat(50) {
            val n = names[r.nextInt(names.size)]
            if (n != exclude) return n
        }
        return names[0]
    }

    private fun r(rng: Random, from: Int, until: Int) = rng.nextInt(from, until)

    /** 按题型 key 生成 [count] 道应用题。 */
    fun generate(key: String, count: Int, rng: Random = Random.Default): List<Question> {
        val out = ArrayList<Question>(count)
        val seen = HashSet<String>()
        val seenSkel = HashSet<String>()
        var guard = 0
        while (out.size < count && guard < count * 80) {
            guard++
            val q = make(key, rng)
            val skel = q.prompt.replace(Regex("\\d+"), "#")
            if (seen.add(q.prompt) && seenSkel.add(skel)) out.add(q)
        }
        while (out.size < count) out.add(make(key, rng))
        return out
    }

    private fun make(key: String, rng: Random): Question = when (key) {
        "wd_add" -> add(rng)
        "wd_sub" -> if (rng.nextInt(3) == 0) original(rng) else sub(rng)
        "wd_compare" -> compare(rng)
        "wd_table" -> table(rng)
        "wd_mul" -> mul(rng)
        "wd_mulplus" -> mulPlus(rng)
        "wd_mulsub" -> mulSub(rng)
        "wd_div" -> div(rng)
        "wd_twostep" -> twoStep(rng)
        else -> add(rng)
    }

    // ---------- 求一共 ----------
    private fun add(rng: Random): Question {
        val item = addItems[rng.nextInt(addItems.size)]
        val a = r(rng, 14, 46); val b = r(rng, 4, 20)
        val who = pickName(rng)
        val who2 = if (rng.nextBoolean()) "妈妈" else "爸爸"
        return Question(
            prompt = "${who}有${cnt(a, item.unit)}${item.name}，${who2}又买来${cnt(b, item.unit)}，一共有多少${item.unit}？",
            answerText = (a + b).toString(),
            hint = "把 $a 和 $b 合起来，用加法：$a + $b",
            visual = Visual(item.emoji, "${a} ${item.unit}", a.coerceAtMost(10), "+", "${b} ${item.unit}", b.coerceAtMost(10)),
        )
    }

    // ---------- 求还剩 ----------
    private data class Scene(val emoji: String, val name: String, val unit: String, val place: String, val verb: String)

    private val scenes = listOf(
        Scene("🐦", "小鸟", "只", "树上", "飞走了"),
        Scene("🐦", "小鸟", "只", "草地上", "飞走了"),
        Scene("🐟", "小鱼", "条", "河里", "游走了"),
        Scene("🦋", "蝴蝶", "只", "花园里", "飞走了"),
        Scene("🍎", "苹果", "个", "盘子里", "吃掉了"),
        Scene("🍬", "糖果", "颗", "盘子里", "吃掉了"),
        Scene("🍪", "饼干", "块", "盘子里", "吃掉了"),
        Scene("✏️", "铅笔", "支", "文具盒里", "用掉了"),
        Scene("🌸", "花", "朵", "花园里", "摘走了"),
    )

    private fun sub(rng: Random): Question {
        val sc = scenes[rng.nextInt(scenes.size)]
        val a = r(rng, 18, 60)
        val b = r(rng, 4, minOf(a - 1, 27) + 1)
        return Question(
            prompt = "${sc.place}有${cnt(a, sc.unit)}${sc.name}，${sc.verb}${cnt(b, sc.unit)}，还剩多少${sc.unit}？",
            answerText = (a - b).toString(),
            hint = "从 $a 里去掉 $b，用减法：$a − $b",
            visual = Visual(sc.emoji, "原来 $a ${sc.unit}", a.coerceAtMost(10), "−", "${sc.verb} $b ${sc.unit}", b.coerceAtMost(10)),
        )
    }

    // ---------- 求原来 ----------
    private fun original(rng: Random): Question {
        val item = addItems[rng.nextInt(addItems.size)]
        val left = r(rng, 6, 19); val took = r(rng, 10, 36)
        val place = if (item.emoji == "📕") "书架上" else "盘子里"
        return Question(
            prompt = "从${place} 拿走${cnt(took, item.unit)}${item.name}，还剩${cnt(left, item.unit)}，${place}原来有多少${item.unit}？",
            answerText = (left + took).toString(),
            hint = "拿走的 $took 加上剩下的 $left，就是原来：$took + $left",
            visual = Visual(item.emoji, "原来 ? ${item.unit}", 5, "+", "拿走 $took、剩 $left", left.coerceAtMost(10)),
        )
    }

    // ---------- 比多少 ----------
    private fun compare(rng: Random): Question {
        if (rng.nextBoolean()) {
            val x = r(rng, 14, 30); val y = r(rng, 5, x - 2 + 1)
            val firstBig = rng.nextBoolean()
            val a = if (firstBig) x else y
            val b = if (firstBig) y else x
            val word = if (firstBig) "多" else "少"
            return Question(
                prompt = "第一小组种了 $a 棵树，第二小组种了 $b 棵。第一小组比第二小组${word}种了几棵？",
                answerText = kotlin.math.abs(a - b).toString(),
                hint = "求相差多少，用大数减小数：${maxOf(a, b)} − ${minOf(a, b)}",
                visual = Visual("🌳", "第一组 $a 棵", a.coerceAtMost(10), "?", "第二组 $b 棵", b.coerceAtMost(10)),
            )
        }
        val item = addItems[rng.nextInt(addItems.size)]
        val a = r(rng, 20, 49); val b = r(rng, 6, a - 2 + 1)
        val x = pickName(rng); val y = pickName(rng, x)
        return Question(
            prompt = "${x}有${cnt(a, item.unit)}${item.name}，${y}有${cnt(b, item.unit)}。${x}比${y}多多少${item.unit}？",
            answerText = (a - b).toString(),
            hint = "求相差多少，用大数减小数：$a − $b",
            visual = Visual(item.emoji, "${a} ${item.unit}", a.coerceAtMost(10), "?", "${b} ${item.unit}", b.coerceAtMost(10)),
        )
    }

    // ---------- 看表格 ----------
    private fun table(rng: Random): Question {
        val sports = listOf("游泳" to "🏊", "跑步" to "🏃", "跳远" to "🤸", "跳绳" to "🪢", "拍球" to "🏀")
        val picked = sports.shuffled(rng).take(3)
        var nums: List<Int>
        var tries = 0
        do {
            tries++
            nums = List(3) { r(rng, 10, 41) }
        } while (tries < 200 && (nums[0] == nums[1] || nums[0] == nums[2] || nums[1] == nums[2] ||
                kotlin.math.abs(nums[0] - nums[1]) < 5 || kotlin.math.abs(nums[0] - nums[2]) < 5 || kotlin.math.abs(nums[1] - nums[2]) < 5))
        val i = rng.nextInt(3)
        var j = rng.nextInt(3)
        while (j == i) j = rng.nextInt(3)
        val more = nums[j] > nums[i]
        val word = if (more) "多" else "少"
        return Question(
            prompt = "参加${picked[i].first}的同学比参加${picked[j].first}的同学${word}几人？",
            answerText = kotlin.math.abs(nums[j] - nums[i]).toString(),
            hint = "看表格：${picked[i].first} ${nums[i]} 人，${picked[j].first} ${nums[j]} 人；求相差用大数减小数",
            table = picked.mapIndexed { k, p -> "${p.first} ${p.second} ${nums[k]} 人" },
        )
    }

    // ---------- 乘法 ----------
    private fun mul(rng: Random): Question {
        val item = listOf(
            Item("🍐", "梨", "个"), Item("✏️", "铅笔", "支"), Item("🍬", "糖果", "颗"),
            Item("📗", "本子", "本"), Item("🌸", "花", "朵"), Item("🍎", "苹果", "个"),
        )[rng.nextInt(6)]
        val per = r(rng, 2, 10); val groups = r(rng, 2, 10)
        val holder = if (rng.nextBoolean()) "盘" else "盒"
        return Question(
            prompt = "每${holder}有${cnt(per, item.unit)}${item.name}，${cnt(groups, holder)}一共有多少${item.unit}？",
            answerText = (per * groups).toString(),
            hint = "$groups 个 $per 相加，用乘法：$per × $groups",
            visual = Visual(item.emoji, "每${holder} $per ${item.unit}", per, "×", "${groups} $holder", groups),
        )
    }

    // ---------- 乘加 ----------
    private fun mulPlus(rng: Random): Question {
        var a: Int; var b: Int; var c: Int
        do {
            a = r(rng, 3, 8); b = r(rng, 3, 8); c = r(rng, 3, 12)
        } while (a * b + c > 100)
        val th = listOf(Triple("桌子", "🪑", "人"), Triple("小车", "🚗", "人"), Triple("盘子", "🍎", "个"))[rng.nextInt(3)]
        val base = a * b
        return Question(
            prompt = "每张${th.first}坐${cnt(a, th.third)}，${cnt(b, "张")}${th.first}坐满了，又来了${cnt(c, th.third)}，一共多少${th.third}？",
            answerText = (base + c).toString(),
            hint = "先算坐满的：$a × $b = $base，再加上又来的 $c：$base + $c",
            visual = Visual(th.second, "$b 张 × $a ${th.third}", a, "+", "又来 $c ${th.third}", c.coerceAtMost(10)),
        )
    }

    // ---------- 乘减 ----------
    private fun mulSub(rng: Random): Question {
        var a: Int; var b: Int
        do { a = r(rng, 3, 8); b = r(rng, 3, 8) } while (a * b < 10)
        val total = a * b
        val done = r(rng, 2, total)
        return Question(
            prompt = "每排有${a}棵树，${cnt(b, "排")}一共有${total}棵，已经浇了${cnt(done, "棵")}，还有多少棵没浇？",
            answerText = (total - done).toString(),
            hint = "一共有多少棵：$a × $b = $total，再减去浇过的 $done",
            visual = Visual("🌲", "$b 排 × $a 棵", a, "−", "已浇 $done 棵", done.coerceAtMost(10)),
        )
    }

    // ---------- 除法 ----------
    private fun div(rng: Random): Question {
        val item = listOf(
            Item("🍎", "苹果", "个"), Item("🍬", "糖果", "颗"), Item("✏️", "铅笔", "支"),
            Item("🍐", "梨", "个"), Item("📗", "本子", "本"),
        )[rng.nextInt(5)]
        val per = r(rng, 2, 10); val groups = r(rng, 2, 10)
        val total = per * groups
        if (rng.nextBoolean()) {
            return Question(
                prompt = "有${cnt(total, item.unit)}${item.name}，平均分给${cnt(groups, "个")}小朋友，每人分多少${item.unit}？",
                answerText = per.toString(),
                hint = "把 $total 平均分成 $groups 份，用除法：$total ÷ $groups",
                visual = Visual(item.emoji, "一共 $total ${item.unit}", total.coerceAtMost(10), "÷", "$groups 个小朋友", groups),
            )
        }
        val holder = if (rng.nextBoolean()) "盘" else "袋"
        return Question(
            prompt = "有${cnt(total, item.unit)}${item.name}，每${holder}放${cnt(per, item.unit)}，可以放多少${holder}？",
            answerText = groups.toString(),
            hint = "看 $total 里有几个 $per，用除法：$total ÷ $per",
            visual = Visual(item.emoji, "一共 $total ${item.unit}", total.coerceAtMost(10), "÷", "每${holder} $per ${item.unit}", per),
        )
    }

    // ---------- 加减两步 ----------
    private fun twoStep(rng: Random): Question {
        return when (rng.nextInt(3)) {
            0 -> {
                var a: Int; var b: Int; var c: Int
                do { a = r(rng, 14, 40); b = r(rng, 3, minOf(a - 2, 15) + 1); c = r(rng, 3, 16) } while (a - b + c > 100)
                Question(
                    prompt = "原有鸽子${cnt(a, "只")}，后来飞走了${cnt(b, "只")}，又飞回来${cnt(c, "只")}。现在有多少只鸽子？",
                    answerText = (a - b + c).toString(),
                    hint = "先算飞走后 $a − $b = ${a - b}，再加上飞回的 $c",
                    visual = Visual("🕊️", "原有 $a 只", a.coerceAtMost(10), "− $b + $c", "飞走 $b 只，飞回 $c 只", 0),
                )
            }
            1 -> {
                val a = r(rng, 40, 90); val b = r(rng, 5, 25)
                Question(
                    prompt = "图书室一共有${a}本书，今天借出${cnt(b, "本")}，图书室还剩多少本书？",
                    answerText = (a - b).toString(),
                    hint = "从 $a 里去掉借走的 $b，用减法：$a − $b",
                    visual = Visual("📕", "一共 $a 本", 10, "−", "借出 $b 本", b.coerceAtMost(10)),
                )
            }
            else -> {
                val a = r(rng, 25, 50); val b = r(rng, 4, 15); val c = r(rng, 3, 12)
                Question(
                    prompt = "公交车上有${a}人，到站下去${cnt(b, "人")}，又上来${cnt(c, "人")}，现在车上有多少人？",
                    answerText = (a - b + c).toString(),
                    hint = "先算下去后还剩 $a − $b = ${a - b}，再加上来的 $c",
                    visual = Visual("🧒", "原来 $a 人", 10, "− $b + $c", "下去 $b 人，上来 $c 人", 0),
                )
            }
        }
    }

    // ===================== 混合应用题（两步为主，难度略高；纯文字、不用 emoji） =====================

    private val mixedKeys = listOf(
        "mulplus", "mulsub", "shop", "addsub2", "read2", "divrem",
        "cmp2", "twoq", "bus2", "tree2", "table",
    )

    /** 混合所有应用题（两步为主；部分带 (1)(2) 两小问）。 */
    fun generateMixed(count: Int, rng: Random = Random.Default): List<Question> {
        val out = ArrayList<Question>(count)
        val seen = HashSet<String>()
        var bag: MutableList<String> = mutableListOf()
        var guard = 0
        while (out.size < count && guard < count * 80) {
            guard++
            if (bag.isEmpty()) bag = mixedKeys.shuffled(rng).toMutableList()
            val key = bag.removeAt(0)
            val q = mixedOne(key, rng)
            if (seen.add(q.prompt)) out.add(q)
        }
        while (out.size < count) out.add(mixedOne(mixedKeys[rng.nextInt(mixedKeys.size)], rng))
        return out
    }

    private fun mixedOne(key: String, rng: Random): Question = when (key) {
        "mulplus" -> {
            var a: Int; var b: Int; var c: Int
            do { a = r(rng, 4, 9); b = r(rng, 4, 9); c = r(rng, 5, 16) } while (a * b + c > 100 || a * b < 16)
            val who = pickName(rng)
            Question(
                prompt = "每张桌子坐${cnt(a, "人")}，${cnt(b, "张")}桌子坐满了，又来了${cnt(c, "人")}。一共多少人？",
                answerText = (a * b + c).toString(),
                hint = "先算坐满的：$a × $b = ${a * b}，再加上又来的 $c：${a * b} + $c",
            )
        }
        "mulsub" -> {
            var a: Int; var b: Int
            do { a = r(rng, 4, 9); b = r(rng, 4, 9) } while (a * b < 20)
            val total = a * b
            val c = r(rng, 5, total - 2)
            Question(
                prompt = "每排有${a}棵树，${cnt(b, "排")}一共有${total}棵，已经浇了${cnt(c, "棵")}。还有多少棵没浇？",
                answerText = (total - c).toString(),
                hint = "先算一共有多少棵：$a × $b = $total，再减去浇过的 $c",
            )
        }
        "shop" -> {
            val a = r(rng, 3, 7); val b = r(rng, 3, 9)
            val cost = a * b
            val pay = cost + r(rng, 2, 25)
            val who = pickName(rng)
            Question(
                prompt = "${who}买了${cnt(a, "支")}铅笔，每支 $b 元，付了 $pay 元。应找回多少元？",
                answerText = (pay - cost).toString(),
                hint = "先算花了多少元：$a × $b = $cost，再算找回：$pay − $cost",
            )
        }
        "addsub2" -> {
            val a = r(rng, 40, 70); val b = r(rng, 10, 25); val c = r(rng, 6, 20)
            Question(
                prompt = "书架上有${a}本书，借走${cnt(b, "本")}，又还回来${cnt(c, "本")}。现在书架上有多少本书？",
                answerText = (a - b + c).toString(),
                hint = "先算借走后剩 $a − $b = ${a - b}，再加上还回的 $c",
            )
        }
        "read2" -> {
            var a: Int; var b: Int; var c: Int
            do { a = r(rng, 70, 98); b = r(rng, 15, 30); c = r(rng, 15, 30) } while (a - b - c < 5)
            val who = pickName(rng)
            Question(
                prompt = "一本故事书有 $a 页，${who}第一天看了${cnt(b, "页")}，第二天看了${cnt(c, "页")}。还剩多少页没看？",
                answerText = (a - b - c).toString(),
                hint = "两天一共看了 $b + $c = ${b + c} 页，再用总页数减：$a − ${b + c}",
            )
        }
        "divrem" -> {
            val k = r(rng, 4, 9); val per = r(rng, 3, 9); val rem = r(rng, 1, k)
            val total = k * per + rem
            Question(
                prompt = "有 ${total} 个苹果，平均分给 $k 个小朋友。(1) 每个小朋友分几个？(2) 还剩几个？",
                answerText = "$per；$rem",
                hint = "用除法：$total ÷ $k = $per …… $rem；(1) $per 个　(2) 剩 $rem 个",
            )
        }
        "cmp2" -> {
            val a = r(rng, 3, 7); val b = r(rng, 4, 9)
            val have = a * b
            val c = r(rng, maxOf(5, have - 18), have - 2)
            val x = pickName(rng); val y = pickName(rng, x)
            Question(
                prompt = "${x}买了${cnt(a, "盒")}铅笔，每盒 $b 支，${y}有 ${c} 支铅笔。${x}比${y}多多少支？",
                answerText = (have - c).toString(),
                hint = "先算 ${x} 一共有多少支：$a × $b = $have，再减 $c：$have − $c",
            )
        }
        "twoq" -> {
            val a = r(rng, 28, 50); val b = r(rng, 10, a - 6)
            val x = pickName(rng); val y = pickName(rng, x)
            Question(
                prompt = "${x}有 ${a} 本书，${y}有 ${b} 本书。(1) ${x}比${y}多多少本？(2) 两人一共有多少本？",
                answerText = "${a - b}；${a + b}",
                hint = "(1) $a − $b = ${a - b}　(2) $a + $b = ${a + b}",
            )
        }
        "bus2" -> {
            val a = r(rng, 30, 60); val b = r(rng, 8, 22); val c = r(rng, 5, 18)
            Question(
                prompt = "公交车上有${cnt(a, "人")}，到站下去${cnt(b, "人")}，又上来${cnt(c, "人")}。现在车上有多少人？",
                answerText = (a - b + c).toString(),
                hint = "先算下去后还剩 $a − $b = ${a - b}，再加上来的 $c",
            )
        }
        "tree2" -> {
            val a = r(rng, 4, 9); val b = r(rng, 4, 9); val c = r(rng, 6, 25)
            Question(
                prompt = "每排种${a}棵树，种了${cnt(b, "排")}，还有${cnt(c, "棵")}树没种。一共要种多少棵树？",
                answerText = (a * b + c).toString(),
                hint = "先算已经种了 $a × $b = ${a * b} 棵，再加上没种的 $c",
            )
        }
        "table" -> table(rng)
        else -> mulPlus(rng)
    }
}
