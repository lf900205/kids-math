# 学习一下

安卓 App（应用名「学习一下」）：给小学二年级孩子练**口算 + 应用题**，手机和 10.3 寸电子墨水屏平板同一套。题目全部本地自动生成，不联网、不需要服务器。

- 需求与开发提示词：`PROMPT.md`
- 主要需求（已确认）：`REQUIREMENTS.md`
- 应用题生成器验证原稿：`tools/word_gen.py`

## 功能

- 数学：口算 10 类（100 以内加减/混合/填括号/三个数相加/连减/表内乘法/表内除法/乘除混合/乘法填括号）+ 应用题 9 类（求一共/求还剩求原来/比多少/看表格/乘法/乘加/乘减/除法/加减两步），全部自动生成
- 答题：**试卷式竖排整张卷子**，上下滑动（一、100 以内加法（共 10 题） 1. 27 + 19 = （空白） 2. …）；每题下面**手写答题框**（手机/平板都能写，不识别、不判题）；底部「看答案」可展开每题正确答案对照，「草稿本」写竖式；「发送给家长」截整张卷子
- **换题**：答题页顶部点标题 → 「换一套新题」弹窗；结算页有「再来一组」（同题型新题）、「换一套题目（自动生成新的）」、「回首页」
- 换一套：答题页 / 试卷页底部有「换一套」按钮，点一下立即重新生成一套新题；重新从首页进入题型也会生成新题
- 首页：紧凑单列列表（图标 + 题型名 + 例子 + ›），学科/板块/题量一行一行；安卓平板左侧控制栏 + 右侧列表；手机竖屏单列
- 记录：自动保存最近 30 条，累计次数
- 发送给家长：v1 = 本地生成截图 + 系统分享（下一步：家庭编号 + 家长 App 内收件箱，中转放 `image` 主机）


## 题库服务器（kids.lonecho.com）

- 地址：`https://kids.lonecho.com/packs/math_g2.json`（静态 JSON，照片机 `image` 154.81.164.4 的 nginx 子域名，**不是 CF**；同机 x-ui/xray 未动）
- 生成：服务器 `/opt/kids-packs/pack_gen.py`（源 = 本仓库 `tools/pack_gen.py`），cron 每天 04:30 重新生成；本机 `python3 tools/pack_gen.py 输出.json`
- 文件结构：顶层 `subject / subject_name / grade / term / edition`；`packs[]` 每套带 `id / section(quick|word|paper) / title / difficulty / questions[{prompt,answer,hint}]`
- **以后加三年级/四年级/语文**：就是加同结构文件（`math_g3.json`、`chinese_g2.json` …），生成脚本扩对应模块；App 按「学科+年级」下载对应文件即可（PackStore 目前固定用它现在这一份）
- App 行为：启动时 6 小时一次静默拉取题库包（成功 Toast「题库已更新（N 套）」），**失败/断网走本地混合生成器兜底**；「换一套」优先换下一下载的包，没包时本地生成
- 服务器 nginx 配置：`/www/server/panel/vhost/nginx/kids.lonecho.com.conf`（listen 127.0.0.1:8443 ssl，证书 lonecho-wildcard），DNS：CF `kids.lonecho.com` A → 154.81.164.4（灰云）

## 试卷（新）

- 首页板块多了「试卷」：**北师大版二年级数学上册期末检测卷**（照学校期末卷版式抄：一、我会填；二、我会算；三、列竖式计算；四、解决问题；时间 60 分钟 满分 100 分）
- 「一、我会填」「二、我会算」的**括号本身可手写**（`InlineBlanksView`：题目文字里的 `（##）` 变成蓝框小格，笔/手指直接写在格子里，多个空各写各的）；「三、列竖式」「四、解决问题」答案在下方大答题框里写；底部「看答案」把答案填进括号对照（显示用时）；「草稿本」；「发送给家长」截整张卷子

## 设备

- 汉王 N10 Pro（10.3 寸墨水屏，Android 14，电磁笔点控，无手指触控）+ 手机 + 以后普通安卓平板，同一个 APK
- 按正常平板 App 做（不用按墨水屏标准限制配色）；控件都能用笔点

## 安装

APK 在 GitHub Releases（`v*` 标签）或 Actions artifact：

```
https://github.com/lf900205/kids-math/releases
```

平板/手机开「允许安装未知来源应用」→ 点 APK 安装。

## 构建

- 云端：推 `main` 或手动运行 `.github/workflows/build-apk.yml`；打 `v1.0` 标签发 Release。
- 本地：`cd android && gradle assembleRelease`（需要 Android SDK 35 + JDK 17）。
