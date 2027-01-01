package com.mathamorim.hidratese

import com.mathamorim.hidratese.cloud.FriendCodeGenerator
import com.mathamorim.hidratese.cloud.FriendStatusFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendLogicTest {

    @Test
    fun friendCodeGenerator_generatesValidFormat() {
        repeat(25) {
            val code = FriendCodeGenerator.generate()
            assertTrue("Expected valid HDS-XXXX code, got $code", FriendCodeGenerator.isValid(code))
        }
    }

    @Test
    fun friendCodeGenerator_normalizesCommonUserInputs() {
        assertEquals("HDS-7K9P", FriendCodeGenerator.normalizeOrNull("hds-7k9p"))
        assertEquals("HDS-7K9P", FriendCodeGenerator.normalizeOrNull("hds7k9p"))
        assertEquals("HDS-7K9P", FriendCodeGenerator.normalizeOrNull(" 7k9p "))
        assertNull(FriendCodeGenerator.normalizeOrNull("HDS-123"))
        assertNull(FriendCodeGenerator.normalizeOrNull("INVALID-CODE"))
        assertNull(FriendCodeGenerator.normalizeOrNull(""))
    }

    @Test
    fun friendStatusFormatter_resetsPercentOnNewDay() {
        val profile = FriendStatusFormatter.RawFriendProfile(
            publicUuid = "11111111-1111-4111-8111-111111111111",
            displayName = "Ana Silva",
            friendCode = "HDS-7K9P",
            todayDate = "31/12/2026",
            todayPercent = 100,
            todayGoalMet = true,
            currentStreak = 12,
            sharingEnabled = true,
            shareBirthday = false,
            birthdayDayMonth = ""
        )

        val status = FriendStatusFormatter.format(profile, currentDateDdMmYyyy = "01/01/2027")

        assertEquals(0, status.effectivePercent)
        assertFalse(status.effectiveGoalMet)
        assertEquals(12, status.currentStreak)
        assertEquals("AS", status.initials)
    }

    @Test
    fun friendStatusFormatter_respectsSharingDisabledAndOptInBirthday() {
        val base = FriendStatusFormatter.RawFriendProfile(
            publicUuid = "22222222-2222-4222-8222-222222222222",
            displayName = "Matheus Amorim",
            friendCode = "HDS-8M2N",
            todayDate = "01/01/2027",
            todayPercent = 80,
            todayGoalMet = false,
            currentStreak = 5,
            sharingEnabled = false,
            shareBirthday = true,
            birthdayDayMonth = "01/01"
        )

        val paused = FriendStatusFormatter.format(base, currentDateDdMmYyyy = "01/01/2027")
        assertFalse(paused.isSharingEnabled)
        assertEquals(0, paused.effectivePercent)
        assertEquals(0, paused.currentStreak)
        assertTrue(paused.isBirthdayToday)

        val optOutBirthday = FriendStatusFormatter.format(
            base.copy(sharingEnabled = true, shareBirthday = false),
            currentDateDdMmYyyy = "01/01/2027"
        )
        assertTrue(optOutBirthday.isSharingEnabled)
        assertEquals(80, optOutBirthday.effectivePercent)
        assertFalse(optOutBirthday.isBirthdayToday)
    }
}
