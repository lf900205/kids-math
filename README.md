# 学习一下（安卓壳）

「学习一下」是二年级数学**打印题库网站** `https://xuexi.lonecho.com/` 的安卓壳：打开直接加载网页，
选题、出卷、看答案、远程打印全在网页里；App 只管三件事——

1. **打印走安卓系统打印**：网页点「打印」→ 系统打印面板（A4 纵向）→ 选打印机或存 PDF
2. **顶部状态条显示打印机在线状态**：点状态条填打印机 IP，App 探测 TCP 9100；手机连家里 Wi-Fi 且打印机开着就显示「在线」
3. **软件更新**：启动查 `https://xuexi.lonecho.com/app/version.json`，有新版弹框 → 点「立即更新」下载 APK → 拉起系统安装界面

> v1.23 及以前的答题/手写/判题/墨水屏优化/本地题库/历史/草稿本/声音已全部删除。
> 题目由网页本地生成（`xuexi.lonecho.com` 的 `gen.js`），App 不生成题。

## 包名 / 版本

| 项 | 值 |
|---|---|
| applicationId | `com.lonecho.kidsmath`（沿用 v1，可覆盖升级） |
| 当前版本 | v1.24（versionCode 24） |
| minSdk / targetSdk | 26 / 35 |
| 构建 | Gradle 8.9 + AGP 8.7.3 + Kotlin 1.9.24 |

## 源码

| 路径 | 内容 |
|---|---|
| `android/app/src/main/java/com/lonecho/kidsmath/ui/MainActivity.kt` | 壳：WebView + 打印桥 + 状态条 + 更新检查 |
| `android/app/src/main/java/com/lonecho/kidsmath/data/store/Updater.kt` | 自动更新（`xuexi.lonecho.com/app/version.json`） |
| `android/app/src/main/java/com/lonecho/kidsmath/data/store/PrinterStatus.kt` | 打印机在线探测（TCP 9100，IP 存 SharedPreferences） |
| `android/app/build.gradle` | 包名、版本、签名（`KEYSTORE_*` 环境变量 / `android/local.properties` 的 `KIDS_*`） |
| `.github/workflows/build-apk.yml` | 推 main 或 `v*` tag → 构建 APK → 发 Release → 部署 `app/version.json` + `app-release.apk` 到 `xuexi.lonecho.com` |

## 打印桥（网页 ↔ App）

- 网页 `app.js` 的 `doPrint()`：检测到 `window.__kidsPrintBridge.requestPrint`（App 注入）时，
  给 `body` 加 `class="printing"`（web 的 style.css 里有一套与 `@media print` 等价的打印样式），
  再调 `__kidsPrintBridge.requestPrint()`；浏览器里还是 `window.print()`。
- App 收到后 400ms 调 `PrintManager` + `WebView.createPrintDocumentAdapter()`，A4 纵向。

## 发版

```bash
git tag v1.24 && git push origin v1.24
```

GitHub Actions 需要 Secrets：`KEYSTORE_BASE64 / KEYSTORE_PASSWORD / KEYSTORE_KEY_ALIAS / KEYSTORE_KEY_PASSWORD`
（已有），以及部署用 `IMAGE_SSH_PASS / IMAGE_HOST / IMAGE_USER / IMAGE_PORT`。
