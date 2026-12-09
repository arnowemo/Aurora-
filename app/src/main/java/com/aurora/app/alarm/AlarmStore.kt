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
    var repeatDaysMask: Int
        get() = prefs.getInt("repeat_days_mask", 127).coerceIn(1, 127)
        set(value) { prefs.edit().putInt("repeat_days_mask", value.coerceIn(1, 127)).apply() }
    var sceneIndex: Int
        get() = prefs.getInt("scene_index", 0)
        set(value) { prefs.edit().putInt("scene_index", value).apply() }
    var brightness: Float
        get() = prefs.getFloat("brightness", 0.65f)
        set(value) { prefs.edit().putFloat("brightness", value.coerceIn(0.05f, 1f)).apply() }
    var sunriseDurationMinutes: Int
        get() = prefs.getInt("sunrise_duration_minutes", 30).coerceIn(5, 60)
        set(value) { prefs.edit().putInt("sunrise_duration_minutes", value.coerceIn(5, 60)).apply() }
    var alarmSoundUri: String?
        get() = prefs.getString("alarm_sound_uri", null)
        set(value) { prefs.edit().putString("alarm_sound_uri", value).apply() }
    var alarmMaxVolume: Float
        get() = prefs.getFloat("alarm_max_volume", 0.85f).coerceIn(0.1f, 1f)
        set(value) { prefs.edit().putFloat("alarm_max_volume", value.coerceIn(0.1f, 1f)).apply() }
}
