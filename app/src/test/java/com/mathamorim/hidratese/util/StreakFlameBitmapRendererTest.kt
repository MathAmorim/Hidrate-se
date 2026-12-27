package com.mathamorim.hidratese.util

import com.mathamorim.hidratese.view.StreakFireView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StreakFlameBitmapRendererTest {

    @Test
    fun resolveTierMatchesStreakFireViewBoundaries() {
        assertEquals(StreakFireView.FireTier.DORMANT, StreakFlameBitmapRenderer.resolveTier(0))
        assertEquals(StreakFireView.FireTier.SPARK, StreakFlameBitmapRenderer.resolveTier(1))
        assertEquals(StreakFireView.FireTier.SPARK, StreakFlameBitmapRenderer.resolveTier(2))
        assertEquals(StreakFireView.FireTier.LIVELY, StreakFlameBitmapRenderer.resolveTier(3))
        assertEquals(StreakFireView.FireTier.LIVELY, StreakFlameBitmapRenderer.resolveTier(6))
        assertEquals(StreakFireView.FireTier.INTENSE, StreakFlameBitmapRenderer.resolveTier(7))
        assertEquals(StreakFireView.FireTier.INTENSE, StreakFlameBitmapRenderer.resolveTier(29))
        assertEquals(StreakFireView.FireTier.LEGENDARY, StreakFlameBitmapRenderer.resolveTier(30))
        assertEquals(StreakFireView.FireTier.LEGENDARY, StreakFlameBitmapRenderer.resolveTier(105))
    }

    @Test
    fun resolveBadgeTextColorUsesDormantFallbackAtZeroAndDistinctColorsAbove() {
        val dormant = 0xFF94A3B8.toInt()
        assertEquals(dormant, StreakFlameBitmapRenderer.resolveBadgeTextColor(0, dormant))
        val spark = StreakFlameBitmapRenderer.resolveBadgeTextColor(2, dormant)
        val intense = StreakFlameBitmapRenderer.resolveBadgeTextColor(10, dormant)
        val legendary = StreakFlameBitmapRenderer.resolveBadgeTextColor(35, dormant)
        assertNotEquals(dormant, spark)
        assertNotEquals(spark, legendary)
        assertNotEquals(intense, legendary)
    }
}
