package com.mathamorim.hidratese.view

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterWaveViewTest {

    @Test
    fun `clampProgress bounds values between 0 and 1`() {
        assertEquals(0f, WaterWaveView.clampProgress(-25), 0.0001f)
        assertEquals(0f, WaterWaveView.clampProgress(0), 0.0001f)
        assertEquals(0.5f, WaterWaveView.clampProgress(50), 0.0001f)
        assertEquals(1f, WaterWaveView.clampProgress(100), 0.0001f)
        assertEquals(1f, WaterWaveView.clampProgress(240), 0.0001f)
    }

    @Test
    fun `water level Y decreases monotonically as progress rises`() {
        val height = 280f
        val y0 = WaterWaveView.computeWaterLevelY(height, 0f)
        val y50 = WaterWaveView.computeWaterLevelY(height, 0.5f)
        val y100 = WaterWaveView.computeWaterLevelY(height, 1f)

        assertTrue("0% should sit near bottom", y0 > height * 0.85f)
        assertTrue("50% should be higher than 0%", y50 < y0)
        assertTrue("100% should be higher than 50%", y100 < y50)
        assertTrue("100% should stay inside top edge", y100 >= 0f)
    }

    @Test
    fun `ripple boost increases wave amplitude and dampens near 100 percent`() {
        val height = 280f
        val calmMid = WaterWaveView.computeWaveAmplitude(height, 0.5f, 0f)
        val rippledMid = WaterWaveView.computeWaveAmplitude(height, 0.5f, 1f)
        val calmFull = WaterWaveView.computeWaveAmplitude(height, 1f, 0f)

        assertTrue("Ripple should boost amplitude", rippledMid > calmMid)
        assertTrue("Full glass should have calmer wave than half glass", calmFull < calmMid)
    }
}
