package com.aurora.app.alarm

import android.content.Context

class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences("aurora_preferences", Context.MODE_PRIVATE)
    var hour: Int
        get() = prefs.getInt("alarm_hour", 7)
        set(value) { prefs.edit().putInt("alarm_hour", value).apply() }
    var minute: Int
        get() = prefs.getInt("alarm_minute", 0)
        set(value) { prefs.edit().putInt("alarm_minute", value).apply() }
    var enabled: Boolean
        get() = prefs.getBoolean("alarm_enabled", false)
        set(value) { prefs.edit().putBoolean("alarm_enabled", value).apply() }
    var sceneIndex: Int
        get() = prefs.getInt("scene_index", 0)
        set(value) { prefs.edit().putInt("scene_index", value).apply() }
    var brightness: Float
        get() = prefs.getFloat("brightness", 0.65f)
        set(value) { prefs.edit().putFloat("brightness", value).apply() }
}
