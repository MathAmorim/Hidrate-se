package com.mathamorim.hidratese.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakFireViewTest {

    @Test
    fun `resolveTier maps streak days across all five fire tiers`() {
        assertEquals(StreakFireView.FireTier.DORMANT, StreakFireView.resolveTier(-1))
        assertEquals(StreakFireView.FireTier.DORMANT, StreakFireView.resolveTier(0))
        assertEquals(StreakFireView.FireTier.SPARK, StreakFireView.resolveTier(1))
        assertEquals(StreakFireView.FireTier.SPARK, StreakFireView.resolveTier(2))
        assertEquals(StreakFireView.FireTier.LIVELY, StreakFireView.resolveTier(3))
        assertEquals(StreakFireView.FireTier.LIVELY, StreakFireView.resolveTier(6))
        assertEquals(StreakFireView.FireTier.INTENSE, StreakFireView.resolveTier(7))
        assertEquals(StreakFireView.FireTier.INTENSE, StreakFireView.resolveTier(29))
        assertEquals(StreakFireView.FireTier.LEGENDARY, StreakFireView.resolveTier(30))
        assertEquals(StreakFireView.FireTier.LEGENDARY, StreakFireView.resolveTier(100))
    }

    @Test
    fun `flame height increases with tier and ignite boost while staying bounded`() {
        val dormant = StreakFireView.computeFlameHeightRatio(StreakFireView.FireTier.DORMANT, 0f, 0.5f)
        val lively = StreakFireView.computeFlameHeightRatio(StreakFireView.FireTier.LIVELY, 0f, 0.5f)
        val ignitedLively = StreakFireView.computeFlameHeightRatio(StreakFireView.FireTier.LIVELY, 1f, 0.5f)
        val ignitedLegendary = StreakFireView.computeFlameHeightRatio(StreakFireView.FireTier.LEGENDARY, 1f, 1f)

        assertTrue("Lively flame should be taller than dormant", lively > dormant)
        assertTrue("Ignite boost should heighten flame", ignitedLively > lively)
        assertTrue("Flame height should stay safely inside bounds", ignitedLegendary <= 0.94f)
    }

    @Test
    fun `dormant tier has zero active embers and higher tiers scale up`() {
        assertEquals(0, StreakFireView.FireTier.DORMANT.activeEmbers)
        assertTrue(StreakFireView.FireTier.SPARK.activeEmbers > 0)
        assertTrue(StreakFireView.FireTier.LEGENDARY.activeEmbers >= StreakFireView.FireTier.LIVELY.activeEmbers)
    }
}
