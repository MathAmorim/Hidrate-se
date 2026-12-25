package com.mathamorim.hidratese

import android.app.Application
import com.mathamorim.hidratese.util.ThemeManager

class HidrateSeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeManager.applySavedThemeMode(this)
    }
}
