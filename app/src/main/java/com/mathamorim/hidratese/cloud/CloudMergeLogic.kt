package com.mathamorim.hidratese.cloud

import com.mathamorim.hidratese.data.model.User
import com.mathamorim.hidratese.data.model.WaterRecord

/**
 * Pure, deterministic offline-first merge rules for Cloud Sync (Room <-> Firestore).
 */
object CloudMergeLogic {

    data class CloudUserPayload(
        val name: String,
        val weight: Float,
        val dailyGoal: Int,
        val birthDate: Long,
        val wakeUpTime: String,
        val sleepTime: String,
        val onboardingCompleted: Boolean,
        val isPermanentNotificationEnabled: Boolean,
        val updatedAt: Long
    )

    data class CloudRecordPayload(
        val recordUuid: String,
        val amount: Int,
        val date: String,
        val timestamp: Long,
        val source: String,
        val updatedAt: Long,
        val deletedAt: Long?
    )

    enum class ProfileMergeAction {
        PUSH_LOCAL,
        APPLY_REMOTE,
        NO_OP
    }

    fun decideProfileMerge(local: User?, remote: CloudUserPayload?): ProfileMergeAction {
        if (local == null && remote == null) return ProfileMergeAction.NO_OP
        if (local == null) return ProfileMergeAction.APPLY_REMOTE
        if (remote == null) return ProfileMergeAction.PUSH_LOCAL
        return when {
            remote.updatedAt > local.updatedAt -> ProfileMergeAction.APPLY_REMOTE
            local.updatedAt > remote.updatedAt -> ProfileMergeAction.PUSH_LOCAL
            else -> ProfileMergeAction.NO_OP
        }
    }

    fun toLocalUser(existingLocalId: Int, remote: CloudUserPayload): User = User(
        id = existingLocalId,
        name = remote.name,
        weight = remote.weight,
        dailyGoal = remote.dailyGoal,
        birthDate = remote.birthDate,
        wakeUpTime = remote.wakeUpTime,
        sleepTime = remote.sleepTime,
        onboardingCompleted = remote.onboardingCompleted,
        isPermanentNotificationEnabled = remote.isPermanentNotificationEnabled,
        updatedAt = remote.updatedAt
    )

    fun toCloudUserPayload(user: User): CloudUserPayload = CloudUserPayload(
        name = user.name,
        weight = user.weight,
        dailyGoal = user.dailyGoal,
        birthDate = user.birthDate,
        wakeUpTime = user.wakeUpTime,
        sleepTime = user.sleepTime,
        onboardingCompleted = user.onboardingCompleted,
        isPermanentNotificationEnabled = user.isPermanentNotificationEnabled,
        updatedAt = user.updatedAt.coerceAtLeast(1L)
    )

    fun signatureOf(timestamp: Long, amount: Int, date: String): String =
        "$timestamp|$amount|$date"

    /**
     * Merges a batch of decrypted remote records against all local records (including tombstones).
     *
     * Rules:
     * 1. Exact match by `cloudId` (UUID v4) takes precedence.
     * 2. Fallback match by `(timestamp, amount, date)` prevents duplicates on first-login merge
     *    across devices that started from the same local `.hds` backup.
     * 3. Last-write-wins via `updatedAt`; tombstones (`deletedAt != null`) propagate cleanly.
     */
    fun mergeRemoteRecords(
        localRecords: List<WaterRecord>,
        remoteRecords: List<CloudRecordPayload>
    ): List<WaterRecord> {
        val localByCloudId = localRecords.associateBy { it.cloudId }.toMutableMap()
        val localBySignature = localRecords
            .groupBy { signatureOf(it.timestamp, it.amount, it.date) }
            .mapValues { it.value.first() }
            .toMutableMap()

        val toUpsert = mutableListOf<WaterRecord>()

        for (remote in remoteRecords) {
            val existingByUuid = localByCloudId[remote.recordUuid]
            val sig = signatureOf(remote.timestamp, remote.amount, remote.date)
            val existing = existingByUuid ?: localBySignature[sig]

            if (existing == null) {
                val inserted = WaterRecord(
                    id = 0,
                    amount = remote.amount,
                    date = remote.date,
                    timestamp = remote.timestamp,
                    source = remote.source,
                    cloudId = remote.recordUuid,
                    updatedAt = remote.updatedAt,
                    deletedAt = remote.deletedAt,
                    pendingSync = false
                )
                toUpsert.add(inserted)
                localByCloudId[remote.recordUuid] = inserted
                localBySignature[sig] = inserted
            } else if (remote.updatedAt >= existing.updatedAt || existingByUuid == null) {
                // Adopt remote cloudId when matched via signature so both devices converge on one UUID
                val mergedUpdatedAt = maxOf(existing.updatedAt, remote.updatedAt)
                val mergedDeletedAt = if (remote.updatedAt >= existing.updatedAt) {
                    remote.deletedAt
                } else {
                    existing.deletedAt
                }
                val updated = existing.copy(
                    amount = remote.amount,
                    date = remote.date,
                    timestamp = remote.timestamp,
                    source = remote.source,
                    cloudId = remote.recordUuid,
                    updatedAt = mergedUpdatedAt,
                    deletedAt = mergedDeletedAt,
                    pendingSync = existing.pendingSync && existing.updatedAt > remote.updatedAt
                )
                if (updated != existing) {
                    toUpsert.add(updated)
                    localByCloudId[remote.recordUuid] = updated
                    localBySignature[sig] = updated
                }
            }
        }

        return toUpsert
    }
}
