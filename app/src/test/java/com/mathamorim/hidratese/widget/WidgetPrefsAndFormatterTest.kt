package com.mathamorim.hidratese.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPrefsAndFormatterTest {

    @Test
    fun sanitizeButtonCountAllowsOnlyTwoOrThree() {
        assertEquals(2, WidgetPrefs.sanitizeButtonCount(2))
        assertEquals(3, WidgetPrefs.sanitizeButtonCount(3))
        assertEquals(3, WidgetPrefs.sanitizeButtonCount(1))
        assertEquals(3, WidgetPrefs.sanitizeButtonCount(5))
    }

    @Test
    fun sanitizeAmountClampsWithinValidRange() {
        assertEquals(200, WidgetPrefs.sanitizeAmount(null, 200))
        assertEquals(50, WidgetPrefs.sanitizeAmount(10, 200))
        assertEquals(2000, WidgetPrefs.sanitizeAmount(5000, 200))
        assertEquals(350, WidgetPrefs.sanitizeAmount(350, 200))
    }

    @Test
    fun chooseLayoutModeSelectsCompactWideAndExpandedByDimensions() {
        assertEquals(
            WidgetUiFormatter.LayoutMode.COMPACT_4X1,
            WidgetUiFormatter.chooseLayoutMode(minWidthDp = 260, minHeightDp = 70)
        )
        assertEquals(
            WidgetUiFormatter.LayoutMode.WIDE_5X1,
            WidgetUiFormatter.chooseLayoutMode(minWidthDp = 320, minHeightDp = 70)
        )
        assertEquals(
            WidgetUiFormatter.LayoutMode.EXPANDED_4X2,
            WidgetUiFormatter.chooseLayoutMode(minWidthDp = 260, minHeightDp = 110)
        )
        assertEquals(
            WidgetUiFormatter.LayoutMode.EXPANDED_4X2,
            WidgetUiFormatter.chooseLayoutMode(minWidthDp = 340, minHeightDp = 140)
        )
    }

    @Test
    fun chooseCircularLayoutModeSwitchesToWideAt175Dp() {
        assertEquals(
            WidgetUiFormatter.CircularLayoutMode.COMPACT_2X2,
            WidgetUiFormatter.chooseCircularLayoutMode(minWidthDp = 140)
        )
        assertEquals(
            WidgetUiFormatter.CircularLayoutMode.WIDE_HORIZONTAL,
            WidgetUiFormatter.chooseCircularLayoutMode(minWidthDp = 175)
        )
        assertEquals(
            WidgetUiFormatter.CircularLayoutMode.WIDE_HORIZONTAL,
            WidgetUiFormatter.chooseCircularLayoutMode(minWidthDp = 260)
        )
    }

    @Test
    fun chooseCircularButtonSlotsScalesWithWidthAndRespectsConfiguredCount() {
        assertEquals(1, WidgetUiFormatter.chooseCircularButtonSlots(minWidthDp = 140, configuredCount = 3))
        assertEquals(2, WidgetUiFormatter.chooseCircularButtonSlots(minWidthDp = 180, configuredCount = 3))
        assertEquals(3, WidgetUiFormatter.chooseCircularButtonSlots(minWidthDp = 250, configuredCount = 3))
        assertEquals(2, WidgetUiFormatter.chooseCircularButtonSlots(minWidthDp = 250, configuredCount = 2))
    }

    @Test
    fun formatProgressKeepsRealTotalsAndMarksGoalMet() {
        val partial = WidgetUiFormatter.formatProgress(1200, 2400)
        assertEquals(50, partial.percentage)
        assertEquals(50, partial.progressBarValue)
        assertFalse(partial.isGoalMet)
        assertEquals("1200ml / 2400ml", partial.progressText)

        val exceeded = WidgetUiFormatter.formatProgress(3000, 2000)
        assertEquals(150, exceeded.percentage)
        assertEquals(100, exceeded.progressBarValue)
        assertTrue(exceeded.isGoalMet)
        assertEquals("3000ml / 2000ml", exceeded.progressText)
        assertEquals("150%", exceeded.percentageText)
    }

    @Test
    fun buttonLabelsRespectCompactAndExpandedFormats() {
        assertEquals("+250", WidgetUiFormatter.formatButtonLabel(250, includeUnit = false))
        assertEquals("+250ml", WidgetUiFormatter.formatButtonLabel(250, includeUnit = true))
    }
}
