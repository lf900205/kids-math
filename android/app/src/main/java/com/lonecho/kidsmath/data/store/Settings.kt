package com.lonecho.kidsmath.data.store

import android.content.Context

/** 设置：声音、家庭编号、角色、分享开关等（默认关网络功能）。 */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("kids_math_settings", Context.MODE_PRIVATE)

    var soundOn: Boolean
        get() = prefs.getBoolean("sound_on", true)
        set(v) = prefs.edit().putBoolean("sound_on", v).apply()

    var count: Int
        get() = prefs.getInt("count", 10)
        set(v) = prefs.edit().putInt("count", v).apply()

    var shareEnabled: Boolean
        get() = prefs.getBoolean("share_enabled", false)
        set(v) = prefs.edit().putBoolean("share_enabled", v).apply()

    var familyCode: String
        get() = prefs.getString("family_code", "") ?: ""
        set(v) = prefs.edit().putString("family_code", v.trim()).apply()

    /** "student" 或 "parent" */
    var role: String
        get() = prefs.getString("role", "student") ?: "student"
        set(v) = prefs.edit().putString("role", v).apply()

    var familyUrl: String
        get() = prefs.getString("family_url", "https://kids.lonecho.com") ?: "https://kids.lonecho.com"
        set(v) = prefs.edit().putString("family_url", v.trim()).apply()
}
