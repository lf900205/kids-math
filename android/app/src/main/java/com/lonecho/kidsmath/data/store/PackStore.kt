package com.lonecho.kidsmath.data.store

import android.content.Context
import com.lonecho.kidsmath.data.model.Question
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** 服务器下发的「卷子包」：一套题（口算 10 题 / 应用题 6 题等）。 */
data class Pack(
    val id: String,
    val section: String,
    val title: String,
    val questions: List<Question>,
)

/**
 * 题库包：从 https://kids.lonecho.com/packs/math.json 拉取，缓存在本机。
 * 拉不到（没网/服务器挂了）就返回空 → 调用方回退到本地生成器。
 */
object PackStore {
    private const val PREFS = "kids_math_packs"
    const val URL_DEFAULT = "https://kids.lonecho.com/packs/math_g2.json"

    fun packs(context: Context, section: String): List<Pack> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("packs", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        return try {
            val arr = JSONObject(raw).optJSONArray("packs") ?: return emptyList()
            val out = ArrayList<Pack>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("section") != section) continue
                val qs = o.optJSONArray("questions") ?: continue
                val list = ArrayList<Question>()
                for (j in 0 until qs.length()) {
                    val q = qs.getJSONObject(j)
                    val hint = q.optString("hint")
                    list.add(
                        Question(
                            prompt = q.optString("prompt"),
                            answerText = q.optString("answer"),
                            hint = if (hint.isEmpty()) null else hint,
                        )
                    )
                }
                if (list.isNotEmpty()) out.add(Pack(o.optString("id"), section, o.optString("title"), list))
            }
            out
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** 下载题库包并缓存；成功返回套数，失败返回 -1。 */
    fun update(context: Context, url: String = URL_DEFAULT): Int {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.requestMethod = "GET"
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()
            val n = JSONObject(text).optJSONArray("packs")?.length() ?: 0
            if (n > 0) {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("packs", text)
                    .putLong("updated_at", System.currentTimeMillis())
                    .apply()
            }
            n
        } catch (e: Exception) {
            -1
        }
    }

    /** 距上次更新超过 6 小时才自动拉一次。 */
    fun shouldRefresh(context: Context): Boolean {
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("updated_at", 0L)
        return System.currentTimeMillis() - last > 6 * 3600 * 1000L
    }

    fun lastPackId(context: Context, section: String): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("last_$section", "") ?: ""

    fun setLastPackId(context: Context, section: String, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("last_$section", id).apply()
    }
}
