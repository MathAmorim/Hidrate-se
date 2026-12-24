package com.mathamorim.hidratese.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AchievementEarlyBirdTest {

    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun millisAt(hour: Int, minute: Int): Long {
        return LocalDateTime.of(2026, 12, 24, hour, minute)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun `late night drinking at 03h39 does not unlock Madrugador`() {
        assertFalse(AchievementRepository.isEarlyBirdTimestamp(millisAt(0, 15), zone))
        assertFalse(AchievementRepository.isEarlyBirdTimestamp(millisAt(3, 39), zone))
        assertFalse(AchievementRepository.isEarlyBirdTimestamp(millisAt(4, 59), zone))
    }

    @Test
    fun `morning drinking between 05h00 and 08h59 unlocks Madrugador`() {
        assertTrue(AchievementRepository.isEarlyBirdTimestamp(millisAt(5, 0), zone))
        assertTrue(AchievementRepository.isEarlyBirdTimestamp(millisAt(7, 30), zone))
        assertTrue(AchievementRepository.isEarlyBirdTimestamp(millisAt(8, 59), zone))
    }

    @Test
    fun `drinking at 09h00 or later does not unlock Madrugador`() {
        assertFalse(AchievementRepository.isEarlyBirdTimestamp(millisAt(9, 0), zone))
        assertFalse(AchievementRepository.isEarlyBirdTimestamp(millisAt(14, 0), zone))
    }
}
