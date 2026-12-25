package com.mathamorim.hidratese.util

import android.app.Activity
import android.graphics.Color
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Helper to configure Edge-to-Edge display consistently across Activities,
 * preserving each view's original padding while accounting for status and navigation bars.
 */
object WindowInsetsHelper {

    fun enableEdgeToEdge(
        activity: Activity,
        topInsetView: View? = null,
        bottomInsetView: View? = null,
        lightSystemBars: Boolean = false
    ) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightSystemBars
            isAppearanceLightNavigationBars = lightSystemBars
        }

        val initialTopPadding = topInsetView?.paddingTop ?: 0
        val initialTopHeight = topInsetView?.layoutParams?.height ?: 0
        val initialBottomPadding = bottomInsetView?.paddingBottom ?: 0

        val rootView = window.decorView.findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topInsetView?.let { view ->
                if (initialTopHeight > 0) {
                    val lp = view.layoutParams
                    if (lp != null && lp.height != initialTopHeight + systemBars.top) {
                        lp.height = initialTopHeight + systemBars.top
                        view.layoutParams = lp
                    }
                }
                view.updatePadding(top = initialTopPadding + systemBars.top)
            }
            bottomInsetView?.updatePadding(bottom = initialBottomPadding + systemBars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(rootView)
    }
}
