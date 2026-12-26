package com.mathamorim.hidratese.widget

import android.content.Context

/**
 * Persists user customization for home screen widget quick-add buttons:
 * - Button count: 2 or 3 (default 3)
 * - Amounts per slot in ml (50..2000, defaults: 200, 300, 500)
 */
object WidgetPrefs {

    private const val PREFS_NAME = "hidrate_prefs"
    private const val KEY_BUTTON_COUNT = "widget_button_count"
    private const val KEY_SLOT_1_ML = "widget_slot_1_ml"
    private const val KEY_SLOT_2_ML = "widget_slot_2_ml"
    private const val KEY_SLOT_3_ML = "widget_slot_3_ml"

    const val DEFAULT_BUTTON_COUNT = 3
    const val DEFAULT_SLOT_1_ML = 200
    const val DEFAULT_SLOT_2_ML = 300
    const val DEFAULT_SLOT_3_ML = 500
    const val MIN_AMOUNT_ML = 50
    const val MAX_AMOUNT_ML = 2000

    data class Config(
        val buttonCount: Int = DEFAULT_BUTTON_COUNT,
        val slot1Ml: Int = DEFAULT_SLOT_1_ML,
        val slot2Ml: Int = DEFAULT_SLOT_2_ML,
        val slot3Ml: Int = DEFAULT_SLOT_3_ML
    ) {
        fun amountForSlot(slotIndex: Int): Int = when (slotIndex) {
            1 -> slot1Ml
            2 -> slot2Ml
            3 -> slot3Ml
            else -> slot1Ml
        }
    }

    fun sanitizeButtonCount(count: Int): Int = if (count == 2) 2 else 3

    fun sanitizeAmount(amountMl: Int?, fallback: Int): Int {
        if (amountMl == null) return fallback
        return amountMl.coerceIn(MIN_AMOUNT_ML, MAX_AMOUNT_ML)
    }

    fun getConfig(context: Context): Config {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val count = sanitizeButtonCount(prefs.getInt(KEY_BUTTON_COUNT, DEFAULT_BUTTON_COUNT))
        val s1 = sanitizeAmount(prefs.getInt(KEY_SLOT_1_ML, DEFAULT_SLOT_1_ML), DEFAULT_SLOT_1_ML)
        val s2 = sanitizeAmount(prefs.getInt(KEY_SLOT_2_ML, DEFAULT_SLOT_2_ML), DEFAULT_SLOT_2_ML)
        val s3 = sanitizeAmount(prefs.getInt(KEY_SLOT_3_ML, DEFAULT_SLOT_3_ML), DEFAULT_SLOT_3_ML)
        return Config(buttonCount = count, slot1Ml = s1, slot2Ml = s2, slot3Ml = s3)
    }

    fun saveConfig(context: Context, config: Config) {
        val cleanCount = sanitizeButtonCount(config.buttonCount)
        val s1 = sanitizeAmount(config.slot1Ml, DEFAULT_SLOT_1_ML)
        val s2 = sanitizeAmount(config.slot2Ml, DEFAULT_SLOT_2_ML)
        val s3 = sanitizeAmount(config.slot3Ml, DEFAULT_SLOT_3_ML)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BUTTON_COUNT, cleanCount)
            .putInt(KEY_SLOT_1_ML, s1)
            .putInt(KEY_SLOT_2_ML, s2)
            .putInt(KEY_SLOT_3_ML, s3)
            .apply()
    }
}
