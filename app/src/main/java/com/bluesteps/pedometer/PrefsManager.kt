package com.bluesteps.pedometer

import android.content.Context
import android.content.SharedPreferences

class PrefsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("bluesteps_prefs", Context.MODE_PRIVATE)

    var dailyGoal: Int
        get() = prefs.getInt("daily_goal", 10000).coerceAtLeast(100)
        set(value) = prefs.edit().putInt("daily_goal", value.coerceAtLeast(100)).apply()

    var stepLengthCm: Int
        get() = prefs.getInt("step_length_cm", 76).coerceIn(40, 120)
        set(value) = prefs.edit().putInt("step_length_cm", value.coerceIn(40, 120)).apply()

    var weightKg: Int
        get() = prefs.getInt("weight_kg", 70).coerceIn(25, 250)
        set(value) = prefs.edit().putInt("weight_kg", value.coerceIn(25, 250)).apply()

    var lockscreenEnabled: Boolean
        get() = prefs.getBoolean("lockscreen_enabled", true)
        set(value) = prefs.edit().putBoolean("lockscreen_enabled", value).apply()

    var lastSensorTotal: Float
        get() = prefs.getFloat("last_sensor_total", -1f)
        set(value) = prefs.edit().putFloat("last_sensor_total", value).apply()

    var lastSensorDate: String
        get() = prefs.getString("last_sensor_date", "") ?: ""
        set(value) = prefs.edit().putString("last_sensor_date", value).apply()
}
