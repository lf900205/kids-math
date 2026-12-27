package com.lonecho.kidsmath.data.store

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 自动更新：启动时查 https://xuexi.lonecho.com/app/version.json，比 versionCode，
 * 有新版 → 提示 → 点「立即更新」下载 APK → 校验 sha256 → 调起系统安装界面
 * （Android 限制：最后一步「安装」必须用户点一下）。
 *
 * version.json 格式：
 * { "versionCode": 24, "versionName": "1.24",
 *   "apkUrl": "https://xuexi.lonecho.com/app/app-release.apk",
 *   "notes": "更新内容…", "sha256": "…" }
 */
object Updater {
    private const val VERSION_URL = "https://xuexi.lonecho.com/app/version.json"
    private const val PREFS = "kids_math_updater"

    data class Info(
        val versionCode: Int,
        val versionName: String,
        val apkUrl: String,
        val notes: String,
        val sha256: String,
    )

    fun currentVersionCode(context: Context): Int {
        val pm = context.packageManager
        return try {
            val pi = pm.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pi.versionCode
            }
        } catch (e: Exception) {
            0
        }
    }

    fun currentVersionName(context: Context): String {
        val pm = context.packageManager
        return try {
            pm.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
    }

    private fun fetchInfo(): Info? {
        return try {
            val conn = URL(VERSION_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            conn.setRequestProperty("Cache-Control", "no-cache")
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val o = JSONObject(text)
            Info(
                versionCode = o.optInt("versionCode", 0),
                versionName = o.optString("versionName", ""),
                apkUrl = o.optString("apkUrl", ""),
                notes = o.optString("notes", ""),
                sha256 = o.optString("sha256", ""),
            )
        } catch (e: Exception) {
            null
        }
    }

    /** 启动时调用：后台检查，有新版本就弹框。失败静默。 */
    fun check(activity: Activity) {
        val app = activity.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = System.currentTimeMillis() / 86_400_000L
        Thread {
            val info = fetchInfo() ?: return@Thread
            if (info.versionCode <= currentVersionCode(app)) return@Thread
            if (info.apkUrl.isEmpty()) return@Thread
            if (prefs.getLong("skip_day", -1L) == today && prefs.getInt("skip_ver", -1) == info.versionCode) return@Thread
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                AlertDialog.Builder(activity)
                    .setTitle("发现新版本 v${info.versionName}")
                    .setMessage("当前版本 v${currentVersionName(app)}\n\n更新内容：\n${info.notes.ifEmpty { "问题修复与优化" }}")
                    .setPositiveButton("立即更新") { _, _ -> downloadAndInstall(activity, info) }
                    .setNegativeButton("稍后") { _, _ ->
                        prefs.edit().putLong("skip_day", today).putInt("skip_ver", info.versionCode).apply()
                    }
                    .show()
            }
        }.start()
    }

    private fun downloadAndInstall(activity: Activity, info: Info) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(activity, "请先允许「学习一下」安装未知应用，再点一次更新", Toast.LENGTH_LONG).show()
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
                )
            } catch (_: Exception) {
            }
            return
        }
        Toast.makeText(activity, "正在下载新版本 v${info.versionName}…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val dir = File(activity.filesDir, "update")
                dir.mkdirs()
                val file = File(dir, "learn-update.apk")
                val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 60000
                conn.setRequestProperty("Cache-Control", "no-cache")
                conn.inputStream.use { input -> file.outputStream().use { out -> input.copyTo(out) } }
                conn.disconnect()
                if (info.sha256.isNotEmpty()) {
                    val md = MessageDigest.getInstance("SHA-256")
                    val digest = md.digest(file.readBytes()).joinToString("") { "%02x".format(it) }
                    if (!digest.equals(info.sha256, ignoreCase = true)) {
                        file.delete()
                        activity.runOnUiThread { Toast.makeText(activity, "更新包校验失败，请稍后再试", Toast.LENGTH_LONG).show() }
                        return@Thread
                    }
                }
                activity.runOnUiThread { installApk(activity, file) }
            } catch (e: Exception) {
                activity.runOnUiThread { Toast.makeText(activity, "下载更新失败：${e.message}", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun installApk(activity: Activity, file: File) {
        try {
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(activity, "无法调起安装：${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
