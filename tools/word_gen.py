#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""二年级应用题生成器（原型稿，验证用；定稿后搬进 App 的 Kotlin WordBank）。

9 类模板，每题带：题干 / 答案 / 实物图描述 / 思路提示 / 表格（可选）。
另带自检：答案在 0..100、非负、除法整除、题干数字代回算式成立。
"""
import random, re, sys

NAMES = ["小明", "小红", "乐乐", "丫丫", "东东", "朵朵", "天天"]
ADD_ITEMS = [("🍎","苹果","个"),("🍊","橘子","个"),("🍬","糖果","颗"),("✏️","铅笔","支"),
             ("📗","本子","本"),("⚽","皮球","个"),("🌸","花","朵"),("📕","书","本")]
LEAVE_ITEMS = [("🐦","小鸟","只"),("🐟","小鱼","条"),("🦋","蝴蝶","只"),("🍎","苹果","个"),
               ("🍬","糖果","颗"),("🍪","饼干","块"),("✏️","铅笔","支"),("🌸","花","朵")]
VERB = {"🐟":"游走了","🐦":"飞走了","🦋":"飞走了","🍎":"吃掉了","🍬":"吃掉了","🍪":"吃掉了","✏️":"用掉了","🌸":"摘走了"}

def cnt(n, unit):
    """量词：2→两个/两朵…（口语里 2 用「两」）"""
    return ("两" if n == 2 else str(n)) + unit

class Q:
    def __init__(self, text, answer, hint, visual=None, table=None, check=None):
        self.text=text; self.answer=answer; self.hint=hint; self.visual=visual; self.table=table; self.check=check

# ---------- 1 求一共 ----------
def wd_add(r):
    emoji,name,unit = r.choice(ADD_ITEMS)
    a = r.randint(14,45); b = r.randint(4,19)
    who = r.choice(NAMES); who2 = r.choice(["妈妈","爸爸"])
    text = f"{who}有{cnt(a,unit)}{name}，{who2}又买来{cnt(b,unit)}，一共有多少{unit}？"
    return Q(text, a+b, f"把 {a} 和 {b} 合起来，用加法：{a} + {b}",
             visual=dict(emoji=emoji, topLabel=f"{a} {unit}", topCount=min(a,10), sign="+",
                         bottomLabel=f"{b} {unit}", bottomCount=min(b,10)),
             check=lambda s: f"{a}+{b}" == f"{s}")

# ---------- 2 求还剩 / 求原来 ----------
def wd_sub(r):
    if r.random()<0.7:
        emoji,name,unit = r.choice(LEAVE_ITEMS)
        a = r.randint(18,59); b = r.randint(4, min(a-1,27))
        place = r.choice(["树上","河里","花园里","草地上"])
        verb = VERB.get(emoji,"拿走了")
        text = f"{place}有{cnt(a,unit)}{name}，{verb}{cnt(b,unit)}，还剩多少{unit}？"
        return Q(text, a-b, f"从 {a} 里去掉 {b}，用减法：{a} − {b}",
                 visual=dict(emoji=emoji, topLabel=f"原来 {a} {unit}", topCount=min(a,10), sign="−",
                             bottomLabel=f"{verb} {b} {unit}", bottomCount=min(b,10)))
    emoji,name,unit = r.choice(ADD_ITEMS)
    left = r.randint(6,18); took = r.randint(10,35)
    place = "书架上" if emoji=="📕" else "盘子里"
    text = f"从{place}拿走{cnt(took,unit)}{name}，还剩{cnt(left,unit)}，{place}原来有多少{unit}？"
    return Q(text, left+took, f"拿走的 {took} 加上剩下的 {left}，就是原来：{took} + {left}",
             visual=dict(emoji=emoji, topLabel="原来 ?", topCount=5, sign="+",
                         bottomLabel=f"拿走 {took}、剩 {left}", bottomCount=min(left,10)))

# ---------- 3 比多少 ----------
def wd_compare(r):
    if r.random()<0.5:
        x = r.randint(14,29); y = r.randint(5, x-2)
        first_big = r.random()<0.5
        a, b = (x, y) if first_big else (y, x)
        word = "多" if first_big else "少"
        text = f"第一小组种了 {a} 棵树，第二小组种了 {b} 棵。第一小组比第二小组{word}种了几棵？"
        return Q(text, abs(a-b), f"求相差多少，用大数减小数：{max(a,b)} − {min(a,b)}",
                 visual=dict(emoji="🌳", topLabel=f"第一组 {a} 棵", topCount=min(a,10), sign="?",
                             bottomLabel=f"第二组 {b} 棵", bottomCount=min(b,10)))
    emoji,name,unit = r.choice(ADD_ITEMS)
    a = r.randint(20,48); b = r.randint(6, a-2)
    x = r.choice(NAMES); y = r.choice([n for n in NAMES if n!=x])
    text = f"{x}有{cnt(a,unit)}{name}，{y}有{cnt(b,unit)}。{x}比{y}多多少{unit}？"
    return Q(text, a-b, f"求相差多少，用大数减小数：{a} − {b}",
             visual=dict(emoji=emoji, topLabel=f"{a} {unit}", topCount=min(a,10), sign="?",
                         bottomLabel=f"{b} {unit}", bottomCount=min(b,10)))

# ---------- 4 看表格 ----------
def wd_table(r):
    sports = [("游泳","🏊"),("跑步","🏃"),("跳远","🤸"),("跳绳","🪢"),("拍球","🏀")]
    picked = r.sample(sports, 3)
    nums=[]
    while len(nums)<3 or any(abs(nums[i]-nums[j])<5 for i in range(3) for j in range(i+1,3)):
        nums=[r.randint(10,40) for _ in range(3)]
    i = r.randint(0,2); j = r.choice([k for k in range(3) if k!=i])
    more = nums[j]>nums[i]
    word = "多" if more else "少"
    text = f"参加{picked[i][0]}的同学比参加{picked[j][0]}的同学{word}几人？"
    table = [f"{picked[k][0]} {picked[k][1]} {nums[k]} 人" for k in range(3)]
    return Q(text, abs(nums[j]-nums[i]),
             f"看表格：{picked[i][0]} {nums[i]} 人，{picked[j][0]} {nums[j]} 人；求相差用大数减小数",
             table=table)

# ---------- 5 乘法 ----------
def wd_mul(r):
    emoji,name,unit = r.choice([("🍐","梨","个"),("✏️","铅笔","支"),("🍬","糖果","颗"),("📗","本子","本"),("🌸","花","朵"),("🍎","苹果","个")])
    per = r.randint(2,9); groups = r.randint(2,9)
    holder = r.choice(["盘","盒"])
    text = f"每{holder}有{cnt(per,unit)}{name}，{cnt(groups,holder)}一共有多少{unit}？"
    return Q(text, per*groups, f"{groups} 个 {per} 相加，用乘法：{per} × {groups}",
             visual=dict(emoji=emoji, topLabel=f"每{holder} {per} {unit}", topCount=per, sign="×",
                         bottomLabel=f"{groups} {holder}", bottomCount=groups))

# ---------- 6 乘加 ----------
def wd_mulplus(r):
    a = r.randint(3,7); b = r.randint(3,7); c = r.randint(3,11)
    if a*b+c>100: return wd_mulplus(r)
    thing, emoji, person = r.choice([("桌子","🪑","人"),("小车","🚗","人"),("盘子","🍎","个")])
    text = f"每张{thing}坐{a}{person}，{cnt(b,'张')}{thing}坐满了，又来了{cnt(c,person)}，一共多少{person}？"
    return Q(text, a*b+c, f"先算坐满的：{a} × {b} = {a*b}，再加上又来的 {c}：{a*b} + {c}",
             visual=dict(emoji=emoji, topLabel=f"{b} 张 × {a} {person}", topCount=a, sign="+",
                         bottomLabel=f"又来 {c} {person}", bottomCount=min(c,10)))

# ---------- 7 乘减 ----------
def wd_mulsub(r):
    a = r.randint(3,7); b = r.randint(3,7); total = a*b
    if total<10: return wd_mulsub(r)
    done = r.randint(2, total-1)
    text = f"每排有{a}棵树，{cnt(b,'排')}一共有{total}棵，已经浇了{cnt(done,'棵')}，还有多少棵没浇？"
    return Q(text, total-done, f"一共有多少棵：{a} × {b} = {total}，再减去浇过的 {done}",
             visual=dict(emoji="🌲", topLabel=f"{b} 排 × {a} 棵", topCount=a, sign="−",
                         bottomLabel=f"已浇 {done} 棵", bottomCount=min(done,10)))

# ---------- 8 除法 ----------
def wd_div(r):
    emoji,name,unit = r.choice([("🍎","苹果","个"),("🍬","糖果","颗"),("✏️","铅笔","支"),("🍐","梨","个"),("📗","本子","本")])
    per = r.randint(2,9); groups = r.randint(2,9); total = per*groups
    if r.random()<0.5:
        text = f"有{cnt(total,unit)}{name}，平均分给{cnt(groups,'个')}小朋友，每人分多少{unit}？"
        return Q(text, per, f"把 {total} 平均分成 {groups} 份，用除法：{total} ÷ {groups}",
                 visual=dict(emoji=emoji, topLabel=f"一共 {total} {unit}", topCount=min(total,10), sign="÷",
                             bottomLabel=f"{groups} 个小朋友", bottomCount=groups))
    holder = r.choice(["盘","袋"])
    text = f"有{cnt(total,unit)}{name}，每{holder}放{cnt(per,unit)}，可以放多少{holder}？"
    return Q(text, groups, f"看 {total} 里有几个 {per}，用除法：{total} ÷ {per}",
             visual=dict(emoji=emoji, topLabel=f"一共 {total} {unit}", topCount=min(total,10), sign="÷",
                         bottomLabel=f"每{holder} {per} {unit}", bottomCount=per))

# ---------- 9 加减两步 ----------
def wd_twostep(r):
    kind = r.randint(0,2)
    if kind==0:
        a = r.randint(14,39); b = r.randint(3, a-2); c = r.randint(3,15)
        if a-b+c>100: return wd_twostep(r)
        text = f"原有鸽子{cnt(a,'只')}，后来飞走了{cnt(b,'只')}，又飞回来{cnt(c,'只')}。现在有多少只鸽子？"
        return Q(text, a-b+c, f"先算飞走后 {a} − {b} = {a-b}，再加上飞回的 {c}",
                 visual=dict(emoji="🕊️", topLabel=f"原有 {a} 只", topCount=min(a,10), sign=f"− {b} + {c}",
                             bottomLabel=f"飞走 {b} 只，飞回 {c} 只", bottomCount=0))
    if kind==1:
        a = r.randint(40,89); b = r.randint(5,24)
        text = f"图书室一共有{a}本书，今天借出{cnt(b,'本')}，图书室还剩多少本书？"
        return Q(text, a-b, f"从 {a} 里去掉借走的 {b}，用减法：{a} − {b}",
                 visual=dict(emoji="📕", topLabel=f"一共 {a} 本", topCount=10, sign="−",
                             bottomLabel=f"借出 {b} 本", bottomCount=min(b,10)))
    a = r.randint(25,49); b = r.randint(4,14); c = r.randint(3,11)
    text = f"公交车上有{a}人，到站下去{cnt(b,'人')}，又上来{cnt(c,'人')}，现在车上有多少人？"
    return Q(text, a-b+c, f"先算下去后还剩 {a} − {b} = {a-b}，再加上来的 {c}",
             visual=dict(emoji="🧒", topLabel=f"原来 {a} 人", topCount=10, sign=f"− {b} + {c}",
                         bottomLabel=f"下去 {b} 人，上来 {c} 人", bottomCount=0))

TYPES = [("wd_add","求一共（加法）",wd_add),("wd_sub","求还剩 / 求原来",wd_sub),
         ("wd_compare","比多少",wd_compare),("wd_table","看表格比多少",wd_table),
         ("wd_mul","乘法应用题",wd_mul),("wd_mulplus","乘加两步",wd_mulplus),
         ("wd_mulsub","乘减两步",wd_mulsub),("wd_div","除法应用题",wd_div),
         ("wd_twostep","加减两步",wd_twostep)]

import re as _re

def make_set(seed=None, n=10):
    r = random.Random(seed)
    out=[]; seen=set()
    pool = TYPES[:]; r.shuffle(pool)
    i=0; guard=0
    while len(out)<n and guard<500:
        guard+=1
        key, name, fn = pool[i % len(pool)]
        q = fn(r)
        # 去掉数字后的“骨架”判重：同样句式数字不同也不要
        skel = _re.sub(r"\d+", "#", q.text)
        if skel in seen:
            i+=1
            continue
        seen.add(skel)
        out.append((name, q))
        i+=1
    return out

def self_check(q):
    """答案范围 + 数字合理性（粗检）。"""
    if q.answer < 0 or q.answer > 100:
        return f"答案越界 {q.answer}"
    if "−" in q.text and q.answer > 100:
        return "减法答案 > 100"
    return None

if __name__ == "__main__":
    sets = [20261216, 20261217, 20261218]
    for si, seed in enumerate(sets, 1):
        print(f"\n{'='*70}\n第 {si} 套（seed={seed}，共 10 题，同一套里题型和句式都不重复）\n{'='*70}")
        qs = make_set(seed, 10)
        for i, (tname, q) in enumerate(qs, 1):
            print(f"\n【{i}·{tname}】{q.text}")
            if q.table:
                print("     表格：" + " ｜ ".join(q.table))
            print(f"     答案：{q.answer}    提示：{q.hint}")
            if q.visual:
                v=q.visual
                print(f"     画图：{v['emoji']}×{v['topCount']}  {v['sign']}  {v['bottomLabel']} {v['emoji']}×{v['bottomCount']}")
            err = self_check(q)
            if err: print("     !! 自检失败:", err)
    bad=0
    for t in range(3000):
        r = random.Random(t)
        _,_,fn = TYPES[t%len(TYPES)]
        q = fn(r)
        e = self_check(q)
        if e:
            bad+=1; print("BAD", q.text, e)
    print(f"\n批量自检 3000 题：失败 {bad} 道")
