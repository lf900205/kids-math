package com.lonecho.kidsmath.data.store

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一次练习的结算记录（带 subject/section 字段，为多学科预留）。 */
data class Attempt(
    val time: Long,
    val subjectId: String,
    val sectionId: String,
    val topicKey: String,
    val correct: Int,
    val total: Int,
    val wrong: Int,
    val durationSec: Int,
    val stars: Int,
) {
    val timeText: String get() = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(time))
    val percent: Int get() = if (total == 0) 0 else correct * 100 / total
}

/** 历史记录存储（SharedPreferences JSON，最多 MAX 条）。 */
class History(context: Context) {

    private val prefs = context.getSharedPreferences("kids_math_history", Context.MODE_PRIVATE)

    companion object {
        const val MAX = 30
    }

    fun all(): List<Attempt> {
        val raw = prefs.getString("attempts", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Attempt(
                    time = o.optLong("time"),
                    subjectId = o.optString("subject", "math"),
                    sectionId = o.optString("section", ""),
                    topicKey = o.optString("topic"),
                    correct = o.optInt("correct"),
                    total = o.optInt("total"),
                    wrong = o.optInt("wrong"),
                    durationSec = o.optInt("dur"),
                    stars = o.optInt("stars"),
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(a: Attempt) {
        val list = (listOf(a) + all()).take(MAX)
        val arr = JSONArray()
        for (x in list) {
            arr.put(JSONObject().apply {
                put("time", x.time)
                put("subject", x.subjectId)
                put("section", x.sectionId)
                put("topic", x.topicKey)
                put("correct", x.correct)
                put("total", x.total)
                put("wrong", x.wrong)
                put("dur", x.durationSec)
                put("stars", x.stars)
            })
        }
        prefs.edit().putString("attempts", arr.toString()).apply()
    }

    fun bumpTotalCount() {
        val n = prefs.getInt("total_count", 0) + 1
        prefs.edit().putInt("total_count", n).apply()
    }

    fun totalCount(): Int = prefs.getInt("total_count", 0)

    fun clear() {
        prefs.edit().remove("attempts").apply()
    }
}
