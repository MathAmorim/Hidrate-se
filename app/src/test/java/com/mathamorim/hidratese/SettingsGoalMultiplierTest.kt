package com.mathamorim.hidratese

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsGoalMultiplierTest {

    @Test
    fun `age up to 17 inclusive returns 40 ml per kg`() {
        assertEquals(40, SettingsActivity.calculateMultiplier(10))
        assertEquals(40, SettingsActivity.calculateMultiplier(16))
        assertEquals(40, SettingsActivity.calculateMultiplier(17))
    }

    @Test
    fun `age 18 to 55 returns 35 ml per kg`() {
        assertEquals(35, SettingsActivity.calculateMultiplier(18))
        assertEquals(35, SettingsActivity.calculateMultiplier(30))
        assertEquals(35, SettingsActivity.calculateMultiplier(55))
    }

    @Test
    fun `age 56 to 65 returns 30 ml per kg`() {
        assertEquals(30, SettingsActivity.calculateMultiplier(56))
        assertEquals(30, SettingsActivity.calculateMultiplier(65))
    }

    @Test
    fun `age 66 and above returns 25 ml per kg`() {
        assertEquals(25, SettingsActivity.calculateMultiplier(66))
        assertEquals(25, SettingsActivity.calculateMultiplier(80))
    }

    @Test
    fun `daily goal calculation for 17 year old at 60kg is 2400ml`() {
        assertEquals(2400, SettingsActivity.calculateDailyGoal(60f, 17))
    }

    @Test
    fun `parseWeightInput accepts both comma and dot decimals`() {
        assertEquals(70.5f, SettingsActivity.parseWeightInput("70,5"))
        assertEquals(70.5f, SettingsActivity.parseWeightInput(" 70.5 "))
        assertEquals(82f, SettingsActivity.parseWeightInput("82"))
        assertEquals(null, SettingsActivity.parseWeightInput("abc"))
        assertEquals(null, SettingsActivity.parseWeightInput(""))
    }
}
