# 学习一下 APK — 需求书 / 开发提示词

> 目录：`/opt/opencode/workspace/apps/kids-math`，仓库 `lf900205/kids-math`（私有）。
> 写于 2026-12-16。**当前阶段：只定需求与提示词，还没写代码**（用户 2026-12-16：「你可以先不用写代码，我们先把提示词这些东西弄好」）。
> 状态：主要需求已于 **2026-12-16 用户确认**（见 `REQUIREMENTS.md` 第 6 节），本文件已同步。下一步才是写代码。

---

## 0. 对话记录（需求怎么定下来的）

| 时间 | 用户原话 | 结论 |
|---|---|---|
| 2026-12-16 | 「新建一个项目。这个主要用来小孩学习的。」 | 新项目 `apps/kids-math` |
| 2026-12-16 | 选「口算/习题练习网页」→「我要把它做成 APP」 | 形态 = 安卓 App（不是网页） |
| 2026-12-16 | 发来两张图：一年级下册「口算 100 道」+「一年级下册数学应用题 80 道」 | 先按图里题型做了 1 年级版 |
| 2026-12-16 | 「现在小孩是二年级。你能自动生成二年级的应用题吗？」 | **孩子 = 二年级**，应用题按二年级课标，全部自动生成 |
| 2026-12-16 | 「里面不只是简单的口算，还有一些应用题。」 | 两个板块：口算 + 应用题 |
| 2026-12-16 | 「主要是用在 10.3 寸的电子墨水屏上面使用。电子墨水屏是安卓 16 的系统。」 | 目标设备 = 10.3 寸墨水屏平板，Android 16；UI 按墨水屏设计 |
| 2026-12-16 | 「你可以先不用写代码，我们先把提示词这些东西弄好。」 | **先定稿本文件，不写代码** |
| 2026-12-16 | 「我们先来确定主要的需求是什么，然后再去写代码。」 | 出 `REQUIREMENTS.md`，逐项问答确认：名字=「学习一下」、题型全选、混合出题、错题只本局回顾、实物图要（先试 emoji） |

---

## 1. 一句话

安卓 App（**应用名「学习一下」**）：给**小学二年级**孩子练**数学**（口算 + 应用题）。**以后还要有语文等其他学科**，所以架构按「**学科 → 板块 → 题型**」三层做成可插拔，数学只是第一个学科模块。**手机 + 10.3 寸墨水屏平板同一个包**（同一套题型、同一套代码）；以后加「发送给家长」——孩子点一下，把当前答题页截图发到家长手机的同一个 App 里看。
选学科 → 选板块 → 选题型 → 出题 → 屏幕键盘输入答案 → 即时判对错（答错给思路）→ 结算评星 → 历史记录自动保存。
**题目全部本地自动生成，不联网、不需要题库文件、不需要后端。**

---

## 2. 目标设备与界面约束（最重要，UI 全按这个来）

| 项 | 值 |
|---|---|
| 设备 | **手机** + **汉王 N10 Pro**（10.3 寸墨水屏，Android 14，1860×2480 @300PPI，**电磁笔点控、无手指触控**）+ 以后普通安卓平板；**同一个 APK**。**按正常平板 App 做**（不按墨水屏限制配色/动画）；控件需笔可点、按钮 ≥ 56dp |
| 系统 | 墨水屏 **Android 16**（API 36）；手机 Android（minSdk 26 兼容） |
| 显示 | 黑白 / 灰度。彩色刷新慢、残影重 → **绝对不能用颜色区分对错或状态** |
| 交互 | 墨水屏刷新慢 → **不要动画、不要水波纹、不要闪烁、不要频繁局部重绘**；点了按钮要等半秒才有反应是正常的，不要连点 |
| 对比 | 背景纯白 `#FFFFFF`，文字纯黑 `#000000`；边框用 2–3dp 实线黑；禁用浅灰字、浅色底 |
| 尺寸 | 按钮高度 ≥ 64dp；题目字号 ≥ 44sp（应用题 ≥ 32sp）；数字键盘按键 ≥ 96dp 见方（横屏） |
| 布局 | **平板横屏左右分栏**：左侧题目区（题号进度、题目、实物小图、答题框），右侧数字键盘（4 列×4 行：1-9、0、退格、确定）；**手机竖屏上下堆叠**：题目在上、键盘在下（3 列×4 行）。用 `res/layout/`（手机）+ `res/layout-sw600dp-land/`（平板横屏）两套布局；**不锁方向** |
| 状态变化 | 每次点击后**一次整屏刷新**（让墨水屏一次刷完，减少残影）；不要逐控件刷 |
| 输入 | App 自带屏幕数字键盘，**不弹系统软键盘**（`EditText` 只读或不用 EditText，改用 TextView 显示输入） |
| 权限 | **不申请 INTERNET**；只申请 `VIBRATE`（可选） |
| 图标 | 纯黑线条图标，不用彩色 emoji 当主要图示（可以用单色文字符号/自绘矢量） |
| 图标/名称 | **应用名「学习一下」**（桌面图标下的字、设置里、标题栏都用它）；图标 = 白底黑框 + 「＋ ＝」 |

---

## 3. 功能清单

| 功能 | 说明 |
|---|---|
| 学科与板块 | 顶部「学科」选择（v1 只有「数学」；语文等以后显示在同一排；见第 5.4 节）→ 板块 Tab（数学：「口算」「应用题」）；顶部另有两个入口：声音开关、练习记录 |
| 多设备 | 同一个 APK：手机和平板装同一份；**v1 历史记录各设备本地存、不互通**（以后可选同步，家里 NAS/Ubuntu 小接口、默认关） |
| 家庭编号 / 角色 | 装 App → 输**家庭编号**（如名字拼音 / 邀请码）→ 选「我是家长」/「我是学生」；同一编号下设备互通；不填编号=离线单人用 |
| 发送给家长 | 答题页/结算页顶部「发送给家长」：App 把当前答题页画成 PNG + 一行文字（第几题、对了几题、用时）。**v1 兜底：本地生成 PNG → 系统分享面板**；**下一版：App 内收件箱**——上传到**用户美国服务器 `image` 主机的 `/opt/kids-inbox`**，**家长在自己手机的同一个 App 里看**。开关默认关，没网退回系统分享。只截本 App 答题页，不截系统屏幕 |
| 题型 | 见第 5 节清单：口算 10 类 + 应用题 9 类 |
| 题量 | 每局可选「10 题 / 20 题」，默认 10 题（首页顶部「这一组做」里先选好，再点题型卡片开始） |
| 答题 | **试卷式竖排整张卷子**（手机/平板同一份）：一、xx（共 N 题） 1. 题目 （空白） 2. …，上下滑动；括号留空白，孩子用笔写，**App 不识别、不判题**；底部「看答案」（展开/收起正确答案）「草稿本」；顶部标题点一下换一套新题 |
| 判题 | 提交后立刻判：答对 → 显示「✓ 答对了」（黑框 + 对勾 + 粗体字），1.2 秒后自动进入下一题（或点「下一题」）；答错 → 显示「✗ 答错了，正确答案是 N」+ 一行思路提示，「重新答这一题」必须答对才进下一题，计入错题（`wrong` 计数） |
| 进度 | 左上角「第 3 / 10 题」，答题区下方一条 10 段进度条（已答=黑块，当前=空心框） |
| 结算 | 正确率（按第一次是否答对算）、答对题数、用时（mm:ss）、星星（★ 数量：≥90% 3 星、≥70% 2 星、其余 1 星）；按钮「再来一组」（同题型）「换题型」（回首页）「看错题」 |
| 错题回顾 | 结算后列出本局错过的题：题目、你的答案、正确答案、思路 |
| 历史记录 | 每次结算自动存一条：时间、**学科**、题型、正确/总数、用时、星星；最近 30 条；单独的「练习记录」页面；首页显示「累计练习 N 次」 |
| 设置 | 声音开/关（默认开）；「清空历史记录」（需二次确认） |
| 音效 | 用 `ToneGenerator`（系统提示音，无需音频文件）：答对一个短音、答错一个低音；**静音时可关** |

---

## 4. 技术栈（与 `apps/pt-uploader` 同构，降低构建风险）

| 项 | 值 |
|---|---|
| 语言 | Kotlin，纯原生 Android |
| 构建 | Gradle 8.9 + AGP 8.7.3 + Kotlin 1.9.24（抄 pt-uploader） |
| SDK | minSdk 26 / compileSdk 35 / targetSdk 35（Android 16 设备向下兼容；真机验证后再定是否升 36） |
| UI | **XML 布局 + AppCompat**（不引 Compose、不引 Material 彩色组件；尽量用 `TextView`/`LinearLayout`/`GridLayout` + 自绘 drawable） |
| 存储 | SharedPreferences（历史 JSON、设置）；**不用数据库** |
| 包名 | `com.lonecho.kidsmath` |
| 版本 | 初始 `versionCode 1` / `versionName "1.0"` |
| 签名 | 复用 pt-uploader 的 CI Secrets `KEYSTORE_*`（同一套签名，方便安装） |
| 依赖 | 只保留必要项：`androidx.appcompat`、`androidx.core:core-ktx`、`androidx.recyclerview`；不要 okhttp、不要 material 彩色主题 |
| 主题 | `Theme.AppCompat.Light.NoActionBar`，`colorPrimary=#000000`、`colorAccent=#000000`、`windowBackground=#FFFFFF`；状态栏白底黑字 |

---

## 5. 题型清单（二年级，人教版课标）

### 5.1 口算（10 类）

| key | 显示名 | 规则 / 模板例子 | 答案约束 |
|---|---|---|---|
| `add100` | 100 以内加法 | `35 + 27 = ?`（含进位） | 结果 ≤ 100 |
| `sub100` | 100 以内减法 | `62 − 28 = ?`（含退位） | 结果 ≥ 0 |
| `addsub100` | 100 以内加减混合 | `27 + 15 − 8 = ?`、`85 − 30 − 8 = ?` | 中间结果 0..100 |
| `fill100` | 100 以内填括号 | `35 + ( ) = 50`、`( ) − 20 = 35`、`62 − ( ) = 28`；**答案 = 括号里应填的数** | 括号值是 0..100 的自然数 |
| `add3` | 三个数相加 | `24 + 15 + 9 = ?` | 结果 ≤ 100 |
| `sub3` | 连减 | `85 − 20 − 9 = ?` | 结果 ≥ 0 |
| `mul` | 表内乘法 | `7 × 8 = ?` | 1–9 口诀 |
| `div` | 表内除法 | `56 ÷ 7 = ?` | 被除数 ≤ 81，整除 |
| `muldiv` | 乘除混合 | `6 × 7 ÷ 6 = ?` | 先乘后除，整除 |
| `fillmul` | 乘法填括号 | `( ) × 7 = 56`、`7 × ( ) = 56` | 答案 = 括号里的数 |

> 生成规则：每局题数 `count`，同局内尽量去重（`text` 完全相同的重抽）；最多重抽 `count × 60` 次后允许重复补足。

### 5.2 应用题（9 类，全部自动生成）

| key | 显示名 | 模板例子 | 答案约束 |
|---|---|---|---|
| `wd_add` | 求一共（加法） | 「小明有 35 本书，妈妈又买来 8 本，一共有多少本？」 | 和 ≤ 100 |
| `wd_sub` | 求还剩 / 求原来 | 「树上有 42 只小鸟，飞走了 9 只，还剩几只？」；「从书架上拿走 27 本，还剩 9 本，原来有多少本？」 | 差 ≥ 0；和 ≤ 100 |
| `wd_compare` | 比多少 | 「第一小组种了 14 棵树，第二小组种了 9 棵，第一小组比第二小组多种了几棵？」；「小明有 35 本书，小丽有 20 本，小明比小丽多多少本？」 | 大数减小数 |
| `wd_table` | 看表格比多少 | 表格 3 行（如「游泳 25 人 / 跑步 30 人 / 跳远 20 人」），问「参加游泳的比参加跑步的少几人？」 | 大数减小数；3 个数两两相差 ≥ 5 |
| `wd_mul` | 乘法应用题 | 「每盘有 6 个梨，4 盘一共有多少个？」「每盒铅笔 8 支，5 盒一共多少支？」 | 1–9 口诀 |
| `wd_mulplus` | 乘加两步 | 「每张桌子坐 4 人，5 张桌子坐满了，又来了 3 人，一共多少人？」 | `a×b+c ≤ 100` |
| `wd_mulsub` | 乘减两步 | 「每排有 6 棵树，5 排一共有 30 棵，已经浇了 8 棵，还有多少棵没浇？」 | `a×b−c ≥ 0` |
| `wd_div` | 除法应用题 | 「有 24 个苹果，平均分给 4 个小朋友，每人分几个？」；「有 24 个苹果，每盘放 6 个，可以放几盘？」 | 整除，商 2..9 |
| `wd_twostep` | 加减两步 | 「原有鸽子 12 只，飞走 6 只，又飞回来 10 只，现在有多少只？」；「图书室有 85 本，借出 8 本，还剩多少本？」；「公交车上有 25 人，下去 4 人，又上来 3 人，现在有多少人？」 | 中间结果 0..100，结果 0..100 |

**硬约束（生成器必须保证，测试要覆盖）**：

1. 任意题 `answer >= 0`；口算/应用题结果 **≤ 100**（乘法/除法不超过 81）。
2. 减法不出现负数中间结果；加法不出现 > 100 的中间结果。
3. 除法一定整除；乘法因数 2..9。
4. 括号题：括号里的数是非负整数，且把答案代回去等式成立。
5. 同一题型连出 200 题不抛异常、不出现「0 题」「超过 100」「负数答案」。
6. 应用题题干 ≤ 40 个汉字（`wd_table` 的表格行另算）。

### 5.3 应用题模板写法（生成器参考实现思路）

```
add:       "{name} 有 {a} {unit}{item}，妈妈又买来 {b} {unit}，一共有多少{unit}？"        a∈[14,45], b∈[4,19]
sub:       "{place} 有 {a} {unit}{item}，{verb} {b} {unit}，还剩多少{unit}？"           a∈[18,59], b∈[4,min(a-1,27)]
original:  "从{place}拿走 {took} {unit}{item}，还剩 {left} {unit}，{place}原来有多少{unit}？"  took∈[10,35], left∈[6,18]
compare:   "第一小组种了 {x} 棵树，第二小组种了 {y} 棵。第一小组比第二小组多/少种了几棵？"   x∈[14,29], y∈[5,x-2]
table:     表格行 "游泳 25 人""跑步 30 人""跳远 20 人"，问 "参加A的比参加B的少/多几人？"
mul:       "每{holder} 有 {per} {unit}{item}，{groups} {holder}一共有多少{unit}？"         per,groups∈[2,9]
mulplus:   "每张{thing}坐 {a} {person}，{b} 张{thing}坐满了，又来了 {c} {person}，一共多少{person}？" a,b∈[3,7], c∈[3,11], a*b+c≤100
mulsub:    "每排有 {a} 棵树，{b} 排一共有 {a*b} 棵，已经浇了 {c} 棵，还有多少棵没浇？"      a,b∈[3,7], c∈[2,a*b-1]
div:       "有 {total} {unit}{item}，平均分给 {groups} 个小朋友，每人分多少{unit}？"        total=per*groups, per,groups∈[2,9]
div:       "有 {total} {unit}{item}，每{holder} 放 {per} {unit}，可以放多少{holder}？"
twostep:   "原有鸽子 {a} 只，后来飞走了 {b} 只，又飞回来 {c} 只。现在有多少只鸽子？"      a∈[14,39], b∈[3,a-2], c∈[3,15]
twostep:   "图书室一共有 {a} 本书，今天借出 {b} 本，图书室还剩多少本书？"                  a∈[40,89], b∈[5,24]
twostep:   "公交车上有 {a} 人，到站下去 {b} 人，又上来 {c} 人，现在车上有多少人？"          a∈[25,49], b∈[4,14], c∈[3,11]
```

- 人物名：`小明 小红 乐乐 丫丫 东东 朵朵 天天`（同题不重复）
- 物品池：`🍎苹果/个、🍊橘子/个、🍬糖果/颗、✏️铅笔/支、📗本子/本、⚽皮球/个、🌸花/朵、🍪饼干/块、📕书/本`；减法用会走掉的：`🐦小鸟/只、🐟小鱼/条、🦋蝴蝶/只、🍎苹果/个、🍬糖果/颗、🍪饼干/块、✏️铅笔/支、🌸花/朵`
- 动词：`🐟游走了 / 🐦🦋飞走了 / 🍎🍬🍪吃掉了 / ✏️用掉了 / 🌸摘走了`
- **画图**（`Visual`）：每道应用题带一个实物图描述：`emoji、topLabel、topCount、sign(+ − × ÷ ?)、bottomLabel、bottomCount`。答题页在题目下方画出来：第一行 `topCount` 个 emoji（最多 10 个，超出显示「×N」），中间大号运算符，第二行 `bottomCount` 个。**墨水屏上 emoji 可能是黑白轮廓，看得清就行；若真机显示为方块，改用「●」或自绘矢量图兜底。**
- **提示**（`hint`）：答错后显示的一行思路，例如「把 35 和 8 合起来，用加法：35 + 8」「先算 4 × 5 = 20，再加上 3」。

### 5.4 多学科预留：以后加「语文」时不再改架构

> 用户 2026-12-16：「以后还要有语文的题目。所以你现在先要流出来一些东西。」
> 完整说明见 `REQUIREMENTS.md` 第 8 节；这里是给写代码的人看的数据模型与目录约定。

**数据模型（`data/model/`）**

| 类型 | 关键字段 | 说明 |
|---|---|---|
| `Subject` | `id: String`（`math` / `chinese` / `english`…）、`name`（显示名）、`enabled: Boolean`、`sections: List<Section>` | 学科注册表；`CHINESE` 在 v1 里 `enabled=false` 占位 |
| `Section` | `id`、`name`、`subjectId`、`icon`（单色符号）、`generator: QuestionGenerator` | 如 math 的 `quick` 口算、`word` 应用题 |
| `Topic` | `key`、`subjectId`、`sectionId`、`title`、`subtitle`、`inputMode: InputMode`、`emoji` | 题型；首页按「当前学科 → 当前板块」过滤 |
| `Question` | `prompt: String`、`answerText: String`（**答案的字符串形式**）、`hint: String?`、`visual: Visual?`、`table: List<String>?`、`inputMode: InputMode` | 数学答案就是 `"62"` 这种字符串；判题只比字符串，**不假设是 Int** |
| `InputMode` | `NUMERIC`（v1 数学）、预留 `CHOICE`（选项按钮）、`PINYIN`、`HANZI`、`TEXT` | 答题页按 `inputMode` 装配键盘组件 |
| `Grader` | `fun check(q: Question, input: String): Boolean`；默认 `input.trim() == q.answerText` | 语文以后可自定义判题（如忽略声调） |
| `QuestionGenerator` | `interface { fun generate(topic: Topic, count: Int, rng: Random): List<Question> }` | 每个板块/题型给一个实现；数学在 `data/math/` |
| `Attempt` | `time`、`subjectId`、`sectionId`、`topicKey`、`correct`、`total`、`wrong`、`durSec`、`stars` | 存储必须带 `subjectId`，不能只存 `topicKey` |

**答题流程通用化**

```
MainActivity（学科选择 → 板块 Tab → 题型网格）
   └─ QuizActivity(subjectId, sectionId, topicKey, count)
          ├─ generator = Registry.generator(sectionId, topicKey)
          ├─ 题目区：prompt / visual / table（通用）
          ├─ 键盘区：按 inputMode 选择 NumberPad（v1） / ChoicePad / PinyinPad …（以后）
          ├─ 判题：Grader.check(question, inputText)
          └─ 结算 → History.add(Attempt(..., subjectId, sectionId, topicKey))
```

**目录约定（写代码前就按这个建目录）**

```
java/com/lonecho/kidsmath/
├── data/
│   ├── model/           Subject.kt, Section.kt, Topic.kt, Question.kt, InputMode.kt, Grader.kt, Attempt.kt
│   ├── registry/        Subjects.kt（学科/板块/题型注册表，唯一写死学科的地方）
│   ├── math/            QuickGenerator.kt, WordBank.kt, MathTopics.kt
│   ├── chinese/         （v2 才填；v1 连目录都可以不建，或只放 README 占位）
│   └── store/           History.kt, Settings.kt
└── ui/
    ├── MainActivity.kt, QuizActivity.kt, HistoryActivity.kt, TopicAdapter.kt
    └── keyboard/        NumberPad.kt（v1）；以后 ChoicePad.kt、PinyinPad.kt
```

**验收（写代码时必须能过）**

1. 数学代码里**不出现**「口算/应用题」写死的页面逻辑；所有题型从注册表来。
2. 把 `Subjects.CHINESE` 的 `enabled` 改成 `true`（哪怕只有一个占位板块）时，首页应出现「语文」且能编译运行；去掉占位后 `enabled` 改回 `false`。
3. `History` 存出来的 JSON 带 `subject` 字段。
4. 不要在 v1 写任何语文题目内容（不做空壳误导）。

---

## 6. 页面与交互（线框）

### 6.1 首页（横屏）

```
┌──────────────────────────────────────────────────────────────┐
│ 学习一下                         二年级 · 累计练习 12 次   ♪  🕘 │
│ 学科： [ 数学 ] （以后 [ 语文 ] [ 英语 ] ... 出现在这一排）      │
│ ┌──────────────┐ ┌──────────────┐                            │
│ │    口算      │ │    应用题    │  ← 当前学科的板块 Tab（选中=黑底白字）│
│ └──────────────┘ └──────────────┘                            │
│ 这一组做： [10 题] [20 题]                                    │
│ ┌────────────┐ ┌────────────┐ ┌────────────┐ ┌────────────┐  │
│ │ 100 以内   │ │ 100 以内   │ │ 加减混合   │ │ 填括号     │  │
│ │  加法      │ │  减法      │ │            │ │            │  │
│ │ 35 + 27=?  │ │ 62 − 28=?  │ │ 27+15−8=?  │ │ 35+( )=50  │  │
│ └────────────┘ └────────────┘ └────────────┘ └────────────┘  │
│ ... 共 10 张口算卡片（4 列网格，可上下滑）                      │
└──────────────────────────────────────────────────────────────┘
```

- 首页三层：**学科一排**（从注册表 `Subjects` 生成，只显示 `enabled=true` 的；v1 只有「数学」）→ **板块 Tab** → **题型网格**。
- 卡片：白底、2dp 黑框、圆角 8dp；标题黑体 22sp；例子小字 16sp；点卡片 → 进入答题页。
- 应用题 Tab 同样 4 列网格，卡片带一个单色小图标（文字符号即可，如「＋」「×」「÷」「?」）。
- 右上角 ♪ = 声音开关（开/关两态，图标或「声」字切换）；🕘 = 练习记录。
- 墨迹屏提示：点击卡片后等 1 秒再进页面，不要连点。
- 语文以后加了，就是在「学科：」那一排多一个「语文」按钮，下面的板块 Tab 和题型网格跟着换，**页面骨架不改**。

### 6.2 答题页（横屏左右分栏）

```
┌──────────────────────────────────────────┬───────────────────┐
│  第 3 / 10 题   ★★☆                       │   1    2    3     │
│                                          │                   │
│           35 + 27 = ?                    │   4    5    6     │
│         （应用题：题干 2–3 行 + 实物图）    │                   │
│                                          │   7    8    9     │
│         ┌──────────┐                     │                   │
│         │    62    │  ← 输入框（大框）     │   ⌫    0    ✓    │
│         └──────────┘                     │                   │
│   ■ ■ □ □ □ □ □ □ □ □  ← 10 段进度         │                   │
│  ┌────────────────────────────────────┐  │                   │
│  │ ✗ 答错了，正确答案是 62              │  │                   │
│  │ 先算 35 + 27，个位 5+7=12 写 2 进 1  │  │                   │
│  │              [ 重新答这一题 ]        │  │                   │
│  └────────────────────────────────────┘  │                   │
└──────────────────────────────────────────┴───────────────────┘
```

- 数字键盘：4 列 × 4 行，按键 96dp×96dp（横屏 10.3 寸左右），黑框白底，按下 = 黑底白字瞬时态（不是动画，松手恢复）。`✓` 键写「确定」两个大字。
- 输入框最多 3 位数字；退格在空时无反应。
- **不弹系统软键盘**：不要用 `EditText`，用 `TextView` + 自己的键盘。
- 判题后停在本题，显示反馈；答对时显示「下一题」按钮（同时点屏幕任意处也可继续？——不要，交给按钮，墨水屏防误触）。
- 应用题实物图：在题目下方用 `emoji` 平铺，墨水屏黑白显示。超过 10 个显示「×N」。
- 看表格题：题目下方画一个 3 行黑框表格（项目 + 人数），再显示问题。

### 6.3 结算页（可复用答题页布局，盖在上面）

```
        这一组完成！
        ★ ★ ★
   答对 9 / 10 题   正确率 90%   用时 01:23
   [ 再来一组 ]  [ 换题型 ]  [ 看错题 ]
   错题：3. 42 − 9 = ?  你答 34，正确 33
         （提示：从 42 里去掉 9，用减法：42 − 9）
```

### 6.4 练习记录页

- 列表：每行「12-16 14:05  100 以内加法  9/10  ★★★  01:23」；最近 30 条；空时显示「还没有练习记录」。
- 右上角「清空」→ 弹框二次确认（墨水屏风格：黑框白底、大按钮）。

### 6.5 发送给家长（v1 兜底 / 下一版 App 内收件箱）

```
孩子平板（答题页）                         家长手机（同一个 App）
┌──────────────────────────┐              ┌──────────────────────────┐
│ 第 3/10 题   [发送给家长] │──截图 PNG──▶│ 家长收件箱                │
│ 35 + 27 = 62  ✓          │   + 一行字    │ 12-16 14:05 小明 数学     │
│ ■ ■ □ □ □ □ □ □ □ □      │   （家里小接口）│  100以内加法 9/10 01:23  │
│ [重新答这一题]            │              │  [ 看截图 ]               │
└──────────────────────────┘              └──────────────────────────┘
```

- 身份：装 App 先填**家庭编号**（如 `xiaoming` 或家长端生成的 `xm-3f9a2c`）+ 选**角色**（家长 / 学生）；记住，设置里可切换。
- v1 实现：`ShareHelper.shareQuestionPage(activity)` → 当前答题容器 `draw(Canvas)` 生成 PNG（存 `cacheDir/share/`）→ `FileProvider` → `Intent.ACTION_SEND`。没网也能用。
- 下一版：`ParentSync` 接口（`send(family, png, meta)` / `fetchInbox(family)`）；地址固定 `https://kids.lonecho.com`（可在设置里改），按编号隔离。**中转放用户美国服务器 `image` 主机（不是 CF）**：
  - `/opt/kids-inbox/inbox.py`（Python 3.9 标准库）→ systemd `kids-inbox`，只听 `127.0.0.1:18080`
  - nginx 子域名 `kids.lonecho.com` 反代 18080，证书复用 `lonecho-wildcard`；不新开公网端口
  - 数据 `/opt/kids-inbox/data/<家庭编号>/`，只收 App 生成的 PNG ≤ 200KB；cron 每天删 90 天前
  - **铁律：这台同时跑 x-ui/xray 代理（10001/10443）和 `image.lonecho.com`——不碰它们；改 nginx 前备份、`nginx -t` 通过才 reload**
  - 状态：**只写进文档，还没建**；等用户说「上收件箱」再做
- 截图里要有：题型、题号、题目全文、孩子的答案、对错、进度点；结算页分享则多「正确率、用时、星级」。
- 不传历史记录、不传孩子姓名以外的任何信息（可以在截图里只写题型，不写孩子名）。

---

## 7. 数据与存储

| 数据 | 存在哪 | 结构 |
|---|---|---|
| 练习记录 | SharedPreferences `kids_math_history`，key `attempts`（JSON 数组，最多 30 条） | `{time, subject, section, topic, correct, total, wrong, dur, stars}`（`subject`/`section` 为多学科预留，v1 固定 `math`/`quick`或`word`） |
| 累计次数 | 同上 key `total_count` | int |
| 设置 | SharedPreferences `kids_math_settings`，key `sound_on`、`share_enabled`（默认 false）、`family_code`（家庭编号）、`role`（`student`/`parent`）、`family_url`（默认 `https://kids.lonecho.com`） | boolean / string |
| 家长收件箱 | SharedPreferences `kids_math_inbox`，key `items`（JSON 数组） | `{time, topicKey, correct, total, pngFile}`（v2 用；v1 无） |

- 不做账号、不做云同步、不做数据库。
- 每次结算后写入；历史页倒序显示。

---

## 8. 墨水屏专项注意事项（踩坑写死）

| 事项 | 做法 |
|---|---|
| 颜色 | 全部 `#000000` / `#FFFFFF`；禁用 `primary` 彩色、禁用 Material 3 动态取色（`Theme.Material3.Light.NoActionBar` 也要把 primary 改成黑，或直接用 `Theme.AppCompat.Light.NoActionBar`） |
| 动画 | 全局关闭窗口动画（阅读器自己有，但 App 内不要写任何 `ObjectAnimator`/`Transition`/`Ripple`） |
| 刷新 | 一次交互只改一次 UI；进度条不要每输入一位就重绘（输入框单独刷新即可） |
| 横屏 | Manifest **不要**写 `screenOrientation="portrait"`；首页/答题页横竖屏都能用，`configChanges="orientation|screenSize"` 保留状态（用 `onSaveInstanceState` 或 ViewModel 保存当前题） |
| 防止误触 | 按钮最小 64dp；「确定」「重新答这一题」之间留 24dp 间距 |
| 大字体 | 题目 48sp（口算）/ 32sp（应用题）；数字键盘 36sp |
| 状态栏 | 白底黑字（`windowLightStatusBar=true`） |
| 真机验证 | 必须在 10.3 寸墨水屏 Android 16 上实测：emoji 能不能显示、点击响应延迟、横屏布局、系统返回手势 |

---

## 9. 文件结构（代码阶段目标，**现在还没有这些文件**）

```
apps/kids-math/
├── PROMPT.md                     本文件（需求 + 提示词）
├── REQUIREMENTS.md               主要需求（已确认）+ 多学科预留
├── README.md                     怎么装、怎么用、怎么构建（代码完成后写）
├── .github/workflows/build-apk.yml
├── android/                      Gradle 工程（套 pt-uploader 的 build.gradle/settings.gradle）
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/lonecho/kidsmath/
│       │   ├── data/
│       │   │   ├── model/        Subject.kt, Section.kt, Topic.kt, Question.kt, InputMode.kt, Grader.kt, Attempt.kt
│       │   │   ├── registry/     Subjects.kt（学科/板块/题型注册表；v1 只有 MATH）
│       │   │   ├── math/         QuickGenerator.kt（口算 10 类）, WordBank.kt（应用题 9 类）, MathTopics.kt
│       │   │   ├── chinese/      v2 才填，v1 不建（或只放 README 占位）
│       │   │   └── store/        History.kt（SharedPreferences JSON）, Settings.kt, Sound.kt
│       │   └── ui/
│       │       ├── MainActivity.kt       首页（学科一排 + 板块 Tab + 题量 + 题型网格 + 声音/记录入口）
│       │       ├── QuizActivity.kt       答题页（题目/画图/键盘组件/反馈/结算/错题）
│       │       ├── HistoryActivity.kt    练习记录页
│       │       ├── TopicAdapter.kt       首页题型网格 adapter
│       │       └── keyboard/             NumberPad.kt（v1）；以后 ChoicePad.kt、PinyinPad.kt
│       └── res/
│           ├── layout/activity_main.xml, activity_quiz.xml, activity_history.xml, item_topic.xml, item_history.xml   （手机/默认）
│           ├── layout-sw600dp-land/activity_main.xml, activity_quiz.xml   （平板横屏，左右分栏）
│           ├── drawable/  bg_box.xml（黑框白底）, bg_box_inverse.xml（黑底白字）, bg_key.xml, bg_progress.xml, ic_launcher*.xml
│           └── values/colors.xml, strings.xml（app_name=学习一下）, themes.xml
└── apk/                          构建产物放这里（本地构建时）
```

---

## 10. 构建与发布（同 pt-uploader 流程）

1. GitHub 新建私有仓库 `lf900205/kids-math`（先建空仓库）。
2. 本机 `git init` → 推 `main` → `.github/workflows/build-apk.yml` 自动构建（推 `main` 或手动触发）。
3. CI Secrets 复用 `KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEYSTORE_KEY_ALIAS` / `KEYSTORE_KEY_PASSWORD`（与 pt-uploader 同一套，从 pt-uploader 仓库读取后写入 kids-math 仓库的 Secrets）。
4. 构建产物：`android/app/build/outputs/apk/release/app-release.apk`；打标签 `v1.0` 发 Release，APK 命名为 `kids-math-v1.0-release.apk`。
5. 安装：墨水屏平板开「允许安装未知来源应用」→ 浏览器/文件管理器点 APK 安装。
6. **本机构建**（可选）：当前机器有 JDK 17，没有 Android SDK，本地编译需要先装 `platforms;android-35` + `build-tools;35.0.0`（或直接依赖 GitHub Actions 云构建）。

---

## 11. 用户确认后才能做的事

- [x] 用户确认主要需求（2026-12-16，见 `REQUIREMENTS.md` 第 6 节）
- [x] 应用名「学习一下」；包名 `com.lonecho.kidsmath`
- [x] 二年级上下册**混合出题**
- [x] 错题**只做本局回顾**，不做跨局错题本
- [x] 应用题实物图：要，先试 emoji，墨水屏显示不好再换自绘
- [x] 题型全选：口算 10 类 + 应用题 9 类
- [x] **以后加语文**：架构预留多学科（学科 → 板块 → 题型 + 可插拔键盘/判题，v1 只实现数学）
- [x] **手机 + 墨水屏平板同一套 App**（v1 历史记录各设备本地存、不互通）
- [x] **本地运行、不需要服务器**；以后联网功能（AI 打分 / 发送给家长 / 同步）都做成开关默认关
- [x] **发送给家长**：孩子点「发送给家长」→ 截图 → 家长手机 App 里看（中转放 `image` 主机；v1 先做本地截图 + 系统分享兜底）
- [x] **家庭编号 + 家长/学生角色**（装 App → 输编号 → 选角色）
- [x] **中转放用户美国服务器 `image` 主机**（不是 CF）：`/opt/kids-inbox/inbox.py` + systemd 18080 + nginx `kids.lonecho.com` 反代；**只写进文档，还没动服务器**
- [x] **应用题 3 套样题用户已看过并确认**（2026-12-16「这样就可以了」）→ 以 `tools/word_gen.py` 为定稿参考，Kotlin 版原样搬进 App
- [x] 语文写字的识别：客观题本地判；手写用系统离线手写识别（本地）；拍照批改/AI 判作文可选、默认关
- 下一步（等用户说「开始写代码」）：建仓库 → 写代码 → 推 Actions → 出 APK

---

## 12. 明确的「不做」

- **v1 不做语文内容**（只预留学科注册表/模型/键盘插槽，见 5.4）。
- 不做网页版；不做 iOS；不做账号/云同步/家长端报告/语音朗读。
- 不做三年级以上多位数乘除、分数、小数。
- 不联网、不申请 INTERNET 权限、不接任何后端或 AI。
- 不用 Jetpack Compose；不用彩色主题；不用动画。
