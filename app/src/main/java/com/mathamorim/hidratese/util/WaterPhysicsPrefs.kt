package com.mathamorim.hidratese.util

import android.content.Context

object WaterPhysicsPrefs {

    private const val PREFS_NAME = "hidrate_prefs"
    private const val KEY_SENSOR_PHYSICS_ENABLED = "water_sensor_physics_enabled"

    fun isEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SENSOR_PHYSICS_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SENSOR_PHYSICS_ENABLED, enabled)
            .apply()
    }
}
