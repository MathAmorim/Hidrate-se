package com.mathamorim.hidratese

import com.mathamorim.hidratese.cloud.FriendNudgeClient
import com.mathamorim.hidratese.cloud.FriendStatusFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendNudgeInviteTest {

    @Test
    fun extractInviteCodeFromUri_handlesCustomSchemeAndHttps() {
        assertEquals(
            "HDS-7K9P",
            FriendNudgeClient.extractInviteCodeFromUri("hidratese://invite/HDS-7K9P")
        )
        assertEquals(
            "HDS-7K9P",
            FriendNudgeClient.extractInviteCodeFromUri("https://hidratese.cloud.run/invite/hds-7k9p?ref=share")
        )
        assertEquals(
            "HDS-2A3B",
            FriendNudgeClient.extractInviteCodeFromUri("https://hidratese.cloud.run/invite/HDS-2A3B/")
        )
    }

    @Test
    fun extractInviteCodeFromUri_rejectsInvalidAndUnrelatedUris() {
        assertNull(FriendNudgeClient.extractInviteCodeFromUri(null))
        assertNull(FriendNudgeClient.extractInviteCodeFromUri(""))
        assertNull(FriendNudgeClient.extractInviteCodeFromUri("https://hidratese.cloud.run/invite/INVALID"))
        assertNull(FriendNudgeClient.extractInviteCodeFromUri("https://hidratese.cloud.run/invite/HDS-01IO"))
        assertNull(FriendNudgeClient.extractInviteCodeFromUri("https://example.com/other/HDS-7K9P"))
    }

    @Test
    fun parseTimeToMinutes_parsesValidAndFallsBackOnInvalid() {
        assertEquals(8 * 60 + 30, FriendStatusFormatter.parseTimeToMinutes("08:30", 480))
        assertEquals(23 * 60 + 59, FriendStatusFormatter.parseTimeToMinutes("23:59", 1320))
        assertEquals(480, FriendStatusFormatter.parseTimeToMinutes("invalid", 480))
        assertEquals(1320, FriendStatusFormatter.parseTimeToMinutes("25:00", 1320))
    }

    @Test
    fun formatter_suppressesInactiveHintWhenGoalMetOrNudgesDisabled() {
        val base = FriendStatusFormatter.RawFriendProfile(
            publicUuid = "11111111-1111-4111-8111-111111111111",
            displayName = "Ana",
            friendCode = "HDS-7K9P",
            todayDate = "01/01/2027",
            todayPercent = 40,
            todayGoalMet = false,
            currentStreak = 3,
            sharingEnabled = true,
            shareBirthday = false,
            birthdayDayMonth = "",
            allowFriendNudges = true
        )

        val eligible = FriendStatusFormatter.format(base, "01/01/2027", inactiveHint = true)
        assertTrue(eligible.allowFriendNudges)
        assertTrue(eligible.inactiveHint)

        val goalMet = FriendStatusFormatter.format(base.copy(todayPercent = 100, todayGoalMet = true), "01/01/2027", inactiveHint = true)
        assertFalse(goalMet.inactiveHint)

        val disabled = FriendStatusFormatter.format(base.copy(allowFriendNudges = false), "01/01/2027", inactiveHint = true)
        assertFalse(disabled.allowFriendNudges)
        assertFalse(disabled.inactiveHint)
    }
}
