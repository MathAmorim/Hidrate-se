package com.mathamorim.hidratese.data.model

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val iconResId: Int,
    val accentColor: Int = 0xFF06B6D4.toInt(),
    val preserveIconColors: Boolean = false,
    val isUnlocked: Boolean = false,
    val progress: Int = 0,
    val maxProgress: Int = 1,
    val progressUnit: String = "",
    val seriesKey: String? = null
)
