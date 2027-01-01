package com.mathamorim.hidratese

import com.mathamorim.hidratese.cloud.CloudMergeLogic
import com.mathamorim.hidratese.data.model.User
import com.mathamorim.hidratese.data.model.WaterRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudMergeLogicTest {

    @Test
    fun decideProfileMerge_usesLastWriteWins() {
        val local = User(id = 1, name = "Local", weight = 70f, dailyGoal = 2450, updatedAt = 1000L)
        val newerRemote = CloudMergeLogic.CloudUserPayload(
            name = "Remote",
            weight = 72f,
            dailyGoal = 2520,
            birthDate = 0L,
            wakeUpTime = "07:30",
            sleepTime = "22:30",
            onboardingCompleted = true,
            isPermanentNotificationEnabled = true,
            updatedAt = 2000L
        )
        val olderRemote = newerRemote.copy(updatedAt = 500L)

        assertEquals(
            CloudMergeLogic.ProfileMergeAction.APPLY_REMOTE,
            CloudMergeLogic.decideProfileMerge(local, newerRemote)
        )
        assertEquals(
            CloudMergeLogic.ProfileMergeAction.PUSH_LOCAL,
            CloudMergeLogic.decideProfileMerge(local, olderRemote)
        )
        assertEquals(
            CloudMergeLogic.ProfileMergeAction.PUSH_LOCAL,
            CloudMergeLogic.decideProfileMerge(local, null)
        )
        assertEquals(
            CloudMergeLogic.ProfileMergeAction.APPLY_REMOTE,
            CloudMergeLogic.decideProfileMerge(null, newerRemote)
        )
    }

    @Test
    fun mergeRemoteRecords_deduplicatesBySignatureOnFirstLogin() {
        val localRecord = WaterRecord(
            id = 5,
            amount = 300,
            date = "01/01/2027",
            timestamp = 1_798_800_000_000L,
            source = "APP",
            cloudId = "11111111-1111-4111-8111-111111111111",
            updatedAt = 1_798_800_000_000L,
            deletedAt = null,
            pendingSync = true
        )
        val remoteSameSip = CloudMergeLogic.CloudRecordPayload(
            recordUuid = "22222222-2222-4222-8222-222222222222",
            amount = 300,
            date = "01/01/2027",
            timestamp = 1_798_800_000_000L,
            source = "APP",
            updatedAt = 1_798_800_001_000L,
            deletedAt = null
        )

        val upserts = CloudMergeLogic.mergeRemoteRecords(listOf(localRecord), listOf(remoteSameSip))

        assertEquals(1, upserts.size)
        assertEquals(5, upserts.first().id)
        assertEquals("22222222-2222-4222-8222-222222222222", upserts.first().cloudId)
        assertFalse(upserts.first().pendingSync)
    }

    @Test
    fun mergeRemoteRecords_propagatesRemoteDeletionTombstone() {
        val uuid = "33333333-3333-4333-8333-333333333333"
        val localActive = WaterRecord(
            id = 9,
            amount = 500,
            date = "01/01/2027",
            timestamp = 1_798_800_500_000L,
            source = "WIDGET",
            cloudId = uuid,
            updatedAt = 1_798_800_500_000L,
            deletedAt = null,
            pendingSync = false
        )
        val remoteDeleted = CloudMergeLogic.CloudRecordPayload(
            recordUuid = uuid,
            amount = 500,
            date = "01/01/2027",
            timestamp = 1_798_800_500_000L,
            source = "WIDGET",
            updatedAt = 1_798_800_600_000L,
            deletedAt = 1_798_800_600_000L
        )

        val upserts = CloudMergeLogic.mergeRemoteRecords(listOf(localActive), listOf(remoteDeleted))

        assertEquals(1, upserts.size)
        assertNotNull(upserts.first().deletedAt)
        assertEquals(1_798_800_600_000L, upserts.first().deletedAt)
    }

    @Test
    fun mergeRemoteRecords_insertsNewRemoteRecords() {
        val remoteNew = CloudMergeLogic.CloudRecordPayload(
            recordUuid = "44444444-4444-4444-8444-444444444444",
            amount = 200,
            date = "01/01/2027",
            timestamp = 1_798_801_000_000L,
            source = "NOTIFICATION",
            updatedAt = 1_798_801_000_000L,
            deletedAt = null
        )

        val upserts = CloudMergeLogic.mergeRemoteRecords(emptyList(), listOf(remoteNew))

        assertEquals(1, upserts.size)
        assertEquals(0, upserts.first().id)
        assertTrue(upserts.first().amount == 200)
        assertFalse(upserts.first().pendingSync)
    }
}
