#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成 App 用的「卷子包」JSON（数学：口算混合卷 + 应用题混合卷）。
输出：math.json（放到 kids.lonecho.com/packs/math.json）

用法：python3 pack_gen.py [输出路径] [随机种子]
"""
import json, random, sys, datetime

NAMES = ["小明", "小红", "乐乐", "丫丫", "东东", "朵朵", "天天"]
QUICK_KEYS = ["add100", "sub100", "addsub100", "fill100", "add3", "sub3", "mul", "div", "muldiv", "fillmul"]
WORD_KEYS = ["mulplus", "mulsub", "shop", "addsub2", "read2", "divrem", "cmp2", "twoq", "bus2", "tree2", "table"]


def cnt(n, unit):
    return ("两" if n == 2 else str(n)) + unit


# ---------------- 口算 ----------------
def q_add100(r):
    a = r.randint(10, 89); b = r.randint(5, 100 - a)
    return f"{a} + {b} = ?", str(a + b), ""


def q_sub100(r):
    a = r.randint(30, 99); b = r.randint(5, a - 1)
    return f"{a} − {b} = ?", str(a - b), ""


def q_addsub100(r):
    if r.random() < 0.5:
        a = r.randint(10, 59); b = r.randint(5, 100 - a); c = r.randint(5, a + b)
        return f"{a} + {b} − {c} = ?", str(a + b - c), ""
    a = r.randint(20, 99); b = r.randint(5, a); c = r.randint(3, 100 - (a - b))
    return f"{a} − {b} + {c} = ?", str(a - b + c), ""


def q_fill100(r):
    k = r.randint(0, 3)
    if k == 0:
        x = r.randint(10, 59); ans = r.randint(5, 100 - x)
        return f"{x} + (  ) = {x + ans}", str(ans), ""
    if k == 1:
        ans = r.randint(5, 59); y = r.randint(5, 100 - ans)
        return f"(  ) + {y} = {ans + y}", str(ans), ""
    if k == 2:
        a = r.randint(20, 99); ans = r.randint(4, a - 1); y = a - ans
        return f"{a} − (  ) = {y}", str(ans), ""
    y = r.randint(5, 39); ans = r.randint(10, 100 - y)
    return f"(  ) − {y} = {ans - y}", str(ans), ""


def q_add3(r):
    a = r.randint(10, 39); b = r.randint(5, 39); c = r.randint(5, 100 - a - b)
    return f"{a} + {b} + {c} = ?", str(a + b + c), ""


def q_sub3(r):
    a = r.randint(40, 99); b = r.randint(5, a - 6); c = r.randint(3, a - b)
    return f"{a} − {b} − {c} = ?", str(a - b - c), ""


def q_mul(r):
    a = r.randint(2, 9); b = r.randint(2, 9)
    return f"{a} × {b} = ?", str(a * b), ""


def q_div(r):
    b = r.randint(2, 9); ans = r.randint(2, 9)
    return f"{b * ans} ÷ {b} = ?", str(ans), ""


def q_muldiv(r):
    for _ in range(100):
        a = r.randint(2, 9); b = r.randint(2, 9); c = r.randint(2, 9)
        if (a * b) % c == 0:
            return f"{a} × {b} ÷ {c} = ?", str(a * b // c), ""
    return "2 × 3 ÷ 6 = ?", "1", ""


def q_fillmul(r):
    a = r.randint(2, 9); b = r.randint(2, 9)
    if r.random() < 0.5:
        return f"(  ) × {b} = {a * b}", str(a), ""
    return f"{a} × (  ) = {a * b}", str(b), ""


QUICK = {"add100": q_add100, "sub100": q_sub100, "addsub100": q_addsub100, "fill100": q_fill100,
         "add3": q_add3, "sub3": q_sub3, "mul": q_mul, "div": q_div, "muldiv": q_muldiv, "fillmul": q_fillmul}


# ---------------- 应用题（两步为主，纯文字） ----------------
def w_mulplus(r):
    while True:
        a = r.randint(4, 8); b = r.randint(4, 8); c = r.randint(5, 16)
        if a * b + c <= 100 and a * b >= 16:
            break
    return (f"每张桌子坐 {a} 人，{b} 张桌子坐满了，又来了 {c} 人。一共多少人？",
            str(a * b + c), f"先算坐满的：{a} × {b} = {a * b}，再加上又来的 {c}：{a * b} + {c}")


def w_mulsub(r):
    while True:
        a = r.randint(4, 8); b = r.randint(4, 8)
        if a * b >= 20:
            break
    total = a * b; c = r.randint(5, total - 2)
    return (f"每排有 {a} 棵树，{b} 排一共有 {total} 棵，已经浇了 {c} 棵。还有多少棵没浇？",
            str(total - c), f"先算一共有多少棵：{a} × {b} = {total}，再减去浇过的 {c}")


def w_shop(r):
    a = r.randint(3, 6); b = r.randint(3, 8); cost = a * b; pay = cost + r.randint(2, 24)
    who = r.choice(NAMES)
    return (f"{who}买了 {a} 支铅笔，每支 {b} 元，付了 {pay} 元。应找回多少元？",
            str(pay - cost), f"先算花了多少元：{a} × {b} = {cost}，再算找回：{pay} − {cost}")


def w_addsub2(r):
    a = r.randint(40, 69); b = r.randint(10, 25); c = r.randint(6, 20)
    return (f"书架上有 {a} 本书，借走 {b} 本，又还回来 {c} 本。现在书架上有多少本书？",
            str(a - b + c), f"先算借走后剩 {a} − {b} = {a - b}，再加上还回的 {c}")


def w_read2(r):
    while True:
        a = r.randint(70, 98); b = r.randint(15, 30); c = r.randint(15, 30)
        if a - b - c >= 5:
            break
    who = r.choice(NAMES)
    return (f"一本故事书有 {a} 页，{who}第一天看了 {b} 页，第二天看了 {c} 页。还剩多少页没看？",
            str(a - b - c), f"两天一共看了 {b} + {c} = {b + c} 页，再用总页数减：{a} − {b + c}")


def w_divrem(r):
    k = r.randint(4, 9); per = r.randint(3, 9); rem = r.randint(1, k - 1)
    total = k * per + rem
    return (f"有 {total} 个苹果，平均分给 {k} 个小朋友。(1) 每个小朋友分几个？(2) 还剩几个？",
            f"{per}；{rem}", f"用除法：{total} ÷ {k} = {per} …… {rem}；(1) {per} 个　(2) 剩 {rem} 个")


def w_cmp2(r):
    a = r.randint(3, 6); b = r.randint(4, 8); have = a * b
    c = r.randint(max(5, have - 18), have - 2)
    x = r.choice(NAMES); y = r.choice([n for n in NAMES if n != x])
    return (f"{x}买了 {a} 盒铅笔，每盒 {b} 支，{y}有 {c} 支铅笔。{x}比{y}多多少支？",
            str(have - c), f"先算 {x} 一共有多少支：{a} × {b} = {have}，再减 {c}：{have} − {c}")


def w_twoq(r):
    a = r.randint(28, 50); b = r.randint(10, a - 6)
    x = r.choice(NAMES); y = r.choice([n for n in NAMES if n != x])
    return (f"{x}有 {a} 本书，{y}有 {b} 本书。(1) {x}比{y}多多少本？(2) 两人一共有多少本？",
            f"{a - b}；{a + b}", f"(1) {a} − {b} = {a - b}　(2) {a} + {b} = {a + b}")


def w_bus2(r):
    a = r.randint(30, 60); b = r.randint(8, 22); c = r.randint(5, 18)
    return (f"公交车上有 {a} 人，到站下去 {b} 人，又上来 {c} 人。现在车上有多少人？",
            str(a - b + c), f"先算下去后还剩 {a} − {b} = {a - b}，再加上来的 {c}")


def w_tree2(r):
    a = r.randint(4, 8); b = r.randint(4, 8); c = r.randint(6, 25)
    return (f"每排种 {a} 棵树，种了 {b} 排，还有 {c} 棵树没种。一共要种多少棵树？",
            str(a * b + c), f"先算已经种了 {a} × {b} = {a * b} 棵，再加上没种的 {c}")


def w_table(r):
    sports = [("游泳", "🏊"), ("跑步", "🏃"), ("跳远", "🤸"), ("跳绳", "🪢"), ("拍球", "🏀")]
    picked = r.sample(sports, 3)
    while True:
        nums = [r.randint(10, 40) for _ in range(3)]
        if all(abs(nums[i] - nums[j]) >= 5 for i in range(3) for j in range(i + 1, 3)):
            break
    i = r.randint(0, 2); j = r.choice([k for k in range(3) if k != i])
    word = "多" if nums[j] > nums[i] else "少"
    table = "　".join(f"{picked[k][0]} {nums[k]} 人" for k in range(3))
    return (f"{table}\n参加{picked[i][0]}的同学比参加{picked[j][0]}的同学{word}几人？",
            str(abs(nums[j] - nums[i])), f"看表格：{picked[i][0]} {nums[i]} 人，{picked[j][0]} {nums[j]} 人；求相差用大数减小数")


WORD = {"mulplus": w_mulplus, "mulsub": w_mulsub, "shop": w_shop, "addsub2": w_addsub2, "read2": w_read2,
        "divrem": w_divrem, "cmp2": w_cmp2, "twoq": w_twoq, "bus2": w_bus2, "tree2": w_tree2, "table": w_table}


def make_pack(section, rng, count):
    keys = QUICK_KEYS if section == "quick" else WORD_KEYS
    fn = QUICK if section == "quick" else WORD
    qs = []
    seen = set()
    bag = []
    guard = 0
    while len(qs) < count and guard < count * 60:
        guard += 1
        if not bag:
            bag = keys[:]
            rng.shuffle(bag)
        key = bag.pop()
        prompt, ans, hint = fn[key](rng)
        if prompt in seen:
            continue
        seen.add(prompt)
        qs.append({"prompt": prompt, "answer": ans, "hint": hint})
    while len(qs) < count:
        key = rng.choice(keys)
        prompt, ans, hint = fn[key](rng)
        qs.append({"prompt": prompt, "answer": ans, "hint": hint})
    return qs


def main():
    out_path = sys.argv[1] if len(sys.argv) > 1 else "math_g2.json"
    seed = int(sys.argv[2]) if len(sys.argv) > 2 else None
    rng = random.Random(seed)
    today = datetime.date.today().strftime("%Y%m%d")
    # 学科/年级/册次/教材版本 —— 以后加三、四年级或语文，就是多几个同结构的文件
    # （math_g3.json / math_g4.json / chinese_g2.json / chinese_g3.json …），App 按需下载
    meta = {"subject": "math", "subject_name": "数学", "grade": 2, "term": "上", "edition": "北师大版"}
    packs = []
    for i in range(1, 13):   # 12 套口算（每套 10 题，混合全部口算题型）
        packs.append({
            "id": f"math-g2-quick-{today}-{i:02d}", "section": "quick",
            "title": f"口算练习 · 第 {i} 套", "difficulty": 2,
            **meta,
            "questions": make_pack("quick", rng, 10),
        })
    for i in range(1, 9):    # 8 套应用题（每套 6 题，两步题为主）
        packs.append({
            "id": f"math-g2-word-{today}-{i:02d}", "section": "word",
            "title": f"应用题练习 · 第 {i} 套", "difficulty": 3,
            **meta,
            "questions": make_pack("word", rng, 6),
        })
    for p in packs:
        for q in p["questions"]:
            q.setdefault("inputMode", "numeric")
    doc = {"version": 2, "date": today, "generated_at": datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S"),
           **meta, "packs": packs}
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1)
    print("wrote", out_path, "packs", len(packs), "bytes", len(open(out_path, "rb").read()))


if __name__ == "__main__":
    main()
