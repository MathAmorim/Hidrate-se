package com.mathamorim.hidratese.cloud

import android.content.Context
import android.util.Log
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.util.DateUtils
import com.mathamorim.hidratese.util.StreakManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Manages privacy-preserving friend codes, requests, mutual friendships, and daily hydration status
 * using only `publicUuid` (never exposing Firebase `authUid`, email, weight, exact ml, or last drink time).
 */
object FriendRepository {

    private const val TAG = "FriendRepository"

    data class IncomingRequest(
        val requestId: String,
        val fromPublicUuid: String,
        val fromName: String,
        val createdAt: Long
    )

    data class FriendsScreenData(
        val myPublicUuid: String,
        val myFriendCode: String,
        val sharingEnabled: Boolean,
        val shareBirthday: Boolean,
        val receiveFriendNudges: Boolean,
        val incomingRequests: List<IncomingRequest>,
        val friends: List<FriendStatusFormatter.DisplayStatus>
    )

    sealed class ActionResult {
        object Success : ActionResult()
        data class Error(val reason: ErrorReason, val detail: String = "") : ActionResult()
    }

    enum class ErrorReason {
        NOT_SIGNED_IN,
        INVALID_CODE,
        CODE_NOT_FOUND,
        CANNOT_ADD_SELF,
        ALREADY_FRIENDS,
        GENERIC
    }

    suspend fun publishDailyStatusIfSignedIn(context: Context) {
        if (!AuthManager.isSignedIn()) return
        runCatching { ensureAndPublishProfile(context.applicationContext) }
            .onFailure { Log.e(TAG, "Failed to publish daily friend status", it) }
    }

    suspend fun ensureAndPublishProfile(context: Context): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val fbUser = AuthManager.currentFirebaseUser()
                ?: throw IllegalStateException("Not signed in")

            var publicUuid = CloudAccountPrefs.getPublicUuid(appContext)
            if (publicUuid.isNullOrBlank()) {
                val session = AuthManager.ensureUserKeyAndSession(appContext, fbUser)
                publicUuid = session.publicUuid
            } else {
                AuthManager.ensurePublicUuidOwnerLock(appContext, fbUser.uid, publicUuid)
            }

            val firestore = AuthManager.getFirestore()
            val profileRef = firestore
                .collection(CloudConstants.COLLECTION_FRIEND_PROFILES)
                .document(publicUuid)

            val existingProfile = profileRef.get().await()
            val friendCode: String = if (existingProfile.exists()) {
                val savedCode = existingProfile.getString("friendCode")
                if (FriendCodeGenerator.isValid(savedCode)) {
                    CloudAccountPrefs.saveFriendCode(appContext, savedCode!!)
                    savedCode
                } else {
                    allocateUniqueFriendCode(firestore, publicUuid, appContext)
                }
            } else {
                allocateUniqueFriendCode(firestore, publicUuid, appContext)
            }

            val db = AppDatabase.getDatabase(appContext)
            val user = db.userDao().getUser()
            val today = DateUtils.getCurrentDate()
            val todayRecords = db.waterRecordDao().getRecordsByDate(today)
            val currentMl = todayRecords.sumOf { it.amount }
            val goalMl = user?.dailyGoal ?: 2000
            val percent = if (goalMl > 0) ((currentMl * 100) / goalMl).coerceIn(0, 999) else 0
            val goalMet = goalMl > 0 && currentMl >= goalMl
            val dailyTotals = db.waterRecordDao().getDailyTotals()
            val streak = StreakManager.calculateStreakFromDailyTotals(dailyTotals, goalMl)

            val sharingEnabled = CloudAccountPrefs.isSharingEnabled(appContext)
            val shareBirthday = CloudAccountPrefs.isShareBirthdayEnabled(appContext)
            val receiveNudges = CloudAccountPrefs.isReceiveFriendNudgesEnabled(appContext)
            val birthdayDayMonth = if (shareBirthday && user != null && user.birthDate > 0L) {
                FriendStatusFormatter.extractDayMonth(user.birthDate)
            } else {
                ""
            }

            val displayName = (user?.name?.takeIf { it.isNotBlank() }
                ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                ?: "Hidrate-se").take(60)
            val nowMs = System.currentTimeMillis()

            val payload = mapOf(
                "publicUuid" to publicUuid,
                "displayName" to displayName,
                "friendCode" to friendCode,
                "todayDate" to today,
                "todayPercent" to if (sharingEnabled) percent else 0,
                "todayGoalMet" to (sharingEnabled && goalMet),
                "currentStreak" to if (sharingEnabled) streak else 0,
                "sharingEnabled" to sharingEnabled,
                "shareBirthday" to shareBirthday,
                "birthdayDayMonth" to birthdayDayMonth,
                "allowFriendNudges" to (sharingEnabled && receiveNudges),
                "updatedAt" to nowMs
            )
            profileRef.set(payload).await()

            // Private server-only nudge metadata (never readable by friends)
            val lastDrinkAt = todayRecords.maxOfOrNull { it.timestamp } ?: 0L
            val wakeUpMinutes = FriendStatusFormatter.parseTimeToMinutes(user?.wakeUpTime, 8 * 60)
            val sleepMinutes = FriendStatusFormatter.parseTimeToMinutes(user?.sleepTime, 22 * 60)
            val utcOffsetMinutes = (java.util.TimeZone.getDefault().getOffset(nowMs) / 60_000)
                .coerceIn(-720, 840)

            runCatching {
                firestore.collection(CloudConstants.COLLECTION_NUDGE_SETTINGS)
                    .document(publicUuid)
                    .set(
                        mapOf(
                            "publicUuid" to publicUuid,
                            "lastDrinkAt" to lastDrinkAt,
                            "wakeUpMinutes" to wakeUpMinutes,
                            "sleepMinutes" to sleepMinutes,
                            "utcOffsetMinutes" to utcOffsetMinutes,
                            "allowFriendNudges" to (sharingEnabled && receiveNudges),
                            "updatedAt" to nowMs
                        )
                    ).await()
            }.onFailure { Log.w(TAG, "Failed to update private nudge settings", it) }

            FriendNudgeClient.registerFcmTokenIfSignedIn(appContext)
            publicUuid to friendCode
        }

    private suspend fun allocateUniqueFriendCode(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        publicUuid: String,
        appContext: Context
    ): String {
        val cached = CloudAccountPrefs.getFriendCode(appContext)
        if (FriendCodeGenerator.isValid(cached)) {
            val cachedRef = firestore.collection(CloudConstants.COLLECTION_FRIEND_CODES).document(cached!!)
            val snap = cachedRef.get().await()
            if (snap.exists() && snap.getString("publicUuid") == publicUuid) {
                return cached
            }
        }

        val codesCol = firestore.collection(CloudConstants.COLLECTION_FRIEND_CODES)
        repeat(8) {
            val candidate = FriendCodeGenerator.generate()
            val docRef = codesCol.document(candidate)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val data = mapOf(
                    "code" to candidate,
                    "publicUuid" to publicUuid,
                    "createdAt" to System.currentTimeMillis()
                )
                docRef.set(data).await()
                CloudAccountPrefs.saveFriendCode(appContext, candidate)
                return candidate
            }
        }
        throw IllegalStateException("Could not allocate a unique friend code")
    }

    suspend fun loadFriendsScreenData(context: Context): FriendsScreenData =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val (myPublicUuid, myFriendCode) = ensureAndPublishProfile(appContext)
            val firestore = AuthManager.getFirestore()

            // 1. Incoming pending requests (aligned with Firestore rule: toPublicUuid == myPublicUuid())
            val reqSnapshot = firestore
                .collection(CloudConstants.COLLECTION_FRIEND_REQUESTS)
                .whereEqualTo("toPublicUuid", myPublicUuid)
                .get()
                .await()

            val incoming = reqSnapshot.documents
                .filter { it.getString("status") == "pending" }
                .mapNotNull { doc ->
                    val fromUuid = doc.getString("fromPublicUuid") ?: return@mapNotNull null
                    val fromName = doc.getString("fromName") ?: "Hidrate-se"
                    val createdAt = doc.getLong("createdAt") ?: 0L
                    IncomingRequest(
                        requestId = doc.id,
                        fromPublicUuid = fromUuid,
                        fromName = fromName,
                        createdAt = createdAt
                    )
                }
                .sortedByDescending { it.createdAt }

            // 2. Accepted friendships -> load each friend's profile
            val friendsSnap = firestore
                .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                .document(myPublicUuid)
                .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                .get()
                .await()

            val today = DateUtils.getCurrentDate()
            val profilesCol = firestore.collection(CloudConstants.COLLECTION_FRIEND_PROFILES)
            val rawProfiles = mutableListOf<FriendStatusFormatter.RawFriendProfile>()

            for (doc in friendsSnap.documents) {
                val friendUuid = doc.getString("friendPublicUuid") ?: doc.id
                val profileSnap = runCatching { profilesCol.document(friendUuid).get().await() }.getOrNull()
                if (profileSnap == null || !profileSnap.exists()) continue

                rawProfiles.add(
                    FriendStatusFormatter.RawFriendProfile(
                        publicUuid = friendUuid,
                        displayName = profileSnap.getString("displayName") ?: "Hidrate-se",
                        friendCode = profileSnap.getString("friendCode") ?: "",
                        todayDate = profileSnap.getString("todayDate") ?: "",
                        todayPercent = (profileSnap.getLong("todayPercent") ?: 0L).toInt(),
                        todayGoalMet = profileSnap.getBoolean("todayGoalMet") ?: false,
                        currentStreak = (profileSnap.getLong("currentStreak") ?: 0L).toInt(),
                        sharingEnabled = profileSnap.getBoolean("sharingEnabled") ?: true,
                        shareBirthday = profileSnap.getBoolean("shareBirthday") ?: false,
                        birthdayDayMonth = profileSnap.getString("birthdayDayMonth") ?: "",
                        allowFriendNudges = profileSnap.getBoolean("allowFriendNudges") ?: true
                    )
                )
            }

            val nudgeHints = FriendNudgeClient.fetchNudgeHints(rawProfiles.map { it.publicUuid })
            val friendStatuses = rawProfiles.map { raw ->
                val hint = nudgeHints[raw.publicUuid]
                val effectiveProfile = if (hint != null) {
                    raw.copy(allowFriendNudges = raw.allowFriendNudges && hint.allowFriendNudges)
                } else {
                    raw
                }
                FriendStatusFormatter.format(
                    profile = effectiveProfile,
                    currentDateDdMmYyyy = today,
                    inactiveHint = hint?.inactiveHint == true
                )
            }

            val sortedFriends = friendStatuses.sortedWith(
                compareByDescending<FriendStatusFormatter.DisplayStatus> { it.isBirthdayToday }
                    .thenByDescending { it.effectivePercent }
                    .thenByDescending { it.currentStreak }
                    .thenBy { it.displayName.lowercase() }
            )

            FriendsScreenData(
                myPublicUuid = myPublicUuid,
                myFriendCode = myFriendCode,
                sharingEnabled = CloudAccountPrefs.isSharingEnabled(appContext),
                shareBirthday = CloudAccountPrefs.isShareBirthdayEnabled(appContext),
                receiveFriendNudges = CloudAccountPrefs.isReceiveFriendNudgesEnabled(appContext),
                incomingRequests = incoming,
                friends = sortedFriends
            )
        }

    suspend fun sendFriendRequestByCode(context: Context, rawCode: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (!AuthManager.isSignedIn()) return@withContext ActionResult.Error(ErrorReason.NOT_SIGNED_IN)
            val normalizedCode = FriendCodeGenerator.normalizeOrNull(rawCode)
                ?: return@withContext ActionResult.Error(ErrorReason.INVALID_CODE)

            try {
                val appContext = context.applicationContext
                val (myPublicUuid, _) = ensureAndPublishProfile(appContext)
                val firestore = AuthManager.getFirestore()

                val codeSnap = firestore
                    .collection(CloudConstants.COLLECTION_FRIEND_CODES)
                    .document(normalizedCode)
                    .get()
                    .await()

                if (!codeSnap.exists()) {
                    return@withContext ActionResult.Error(ErrorReason.CODE_NOT_FOUND)
                }

                val targetUuid = codeSnap.getString("publicUuid")
                    ?: return@withContext ActionResult.Error(ErrorReason.CODE_NOT_FOUND)

                if (targetUuid == myPublicUuid) {
                    return@withContext ActionResult.Error(ErrorReason.CANNOT_ADD_SELF)
                }

                val existingFriendship = firestore
                    .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(myPublicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .document(targetUuid)
                    .get()
                    .await()

                if (existingFriendship.exists()) {
                    return@withContext ActionResult.Error(ErrorReason.ALREADY_FRIENDS)
                }

                val db = AppDatabase.getDatabase(appContext)
                val myName = (db.userDao().getUser()?.name?.takeIf { it.isNotBlank() }
                    ?: AuthManager.currentFirebaseUser()?.displayName?.takeIf { it.isNotBlank() }
                    ?: "Hidrate-se").take(60)

                val requestId = "${myPublicUuid}_${targetUuid}"
                val reqDocRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIEND_REQUESTS)
                    .document(requestId)
                // Clean up any stale prior request (e.g., after unfriending) so create succeeds cleanly
                runCatching { reqDocRef.delete().await() }

                val now = System.currentTimeMillis()
                val reqData = mapOf(
                    "fromPublicUuid" to myPublicUuid,
                    "fromName" to myName,
                    "toPublicUuid" to targetUuid,
                    "status" to "pending",
                    "createdAt" to now,
                    "updatedAt" to now
                )
                reqDocRef.set(reqData).await()

                ActionResult.Success
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send friend request", e)
                ActionResult.Error(ErrorReason.GENERIC, e.localizedMessage ?: "")
            }
        }

    suspend fun acceptFriendRequest(context: Context, request: IncomingRequest): ActionResult =
        withContext(Dispatchers.IO) {
            if (!AuthManager.isSignedIn()) return@withContext ActionResult.Error(ErrorReason.NOT_SIGNED_IN)
            try {
                val appContext = context.applicationContext
                val (myPublicUuid, _) = ensureAndPublishProfile(appContext)
                val firestore = AuthManager.getFirestore()
                val now = maxOf(System.currentTimeMillis(), request.createdAt)

                val reqRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIEND_REQUESTS)
                    .document(request.requestId)
                val myFriendRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(myPublicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .document(request.fromPublicUuid)
                val theirFriendRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(request.fromPublicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .document(myPublicUuid)

                val batch = firestore.batch()
                batch.update(reqRef, mapOf("status" to "accepted", "updatedAt" to now))
                batch.set(myFriendRef, mapOf("friendPublicUuid" to request.fromPublicUuid, "since" to now))
                batch.set(theirFriendRef, mapOf("friendPublicUuid" to myPublicUuid, "since" to now))
                batch.commit().await()

                ActionResult.Success
            } catch (e: Exception) {
                Log.e(TAG, "Failed to accept friend request", e)
                ActionResult.Error(ErrorReason.GENERIC, e.localizedMessage ?: "")
            }
        }

    suspend fun rejectFriendRequest(context: Context, request: IncomingRequest): ActionResult =
        withContext(Dispatchers.IO) {
            if (!AuthManager.isSignedIn()) return@withContext ActionResult.Error(ErrorReason.NOT_SIGNED_IN)
            try {
                val firestore = AuthManager.getFirestore()
                firestore
                    .collection(CloudConstants.COLLECTION_FRIEND_REQUESTS)
                    .document(request.requestId)
                    .delete()
                    .await()
                ActionResult.Success
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reject friend request", e)
                ActionResult.Error(ErrorReason.GENERIC, e.localizedMessage ?: "")
            }
        }

    suspend fun removeFriend(context: Context, friendPublicUuid: String): ActionResult =
        withContext(Dispatchers.IO) {
            if (!AuthManager.isSignedIn()) return@withContext ActionResult.Error(ErrorReason.NOT_SIGNED_IN)
            try {
                val appContext = context.applicationContext
                val myPublicUuid = CloudAccountPrefs.getPublicUuid(appContext)
                    ?: return@withContext ActionResult.Error(ErrorReason.NOT_SIGNED_IN)
                val firestore = AuthManager.getFirestore()

                val myFriendRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(myPublicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .document(friendPublicUuid)
                val theirFriendRef = firestore
                    .collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(friendPublicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .document(myPublicUuid)

                val batch = firestore.batch()
                batch.delete(myFriendRef)
                batch.delete(theirFriendRef)
                batch.commit().await()

                // Also clean up historical friend request docs so users can re-add cleanly later
                val reqCol = firestore.collection(CloudConstants.COLLECTION_FRIEND_REQUESTS)
                runCatching { reqCol.document("${myPublicUuid}_${friendPublicUuid}").delete().await() }
                runCatching { reqCol.document("${friendPublicUuid}_${myPublicUuid}").delete().await() }

                ActionResult.Success
            } catch (e: Exception) {
                Log.e(TAG, "Failed to remove friend", e)
                ActionResult.Error(ErrorReason.GENERIC, e.localizedMessage ?: "")
            }
        }

    /**
     * Cleans up social profile, friend code, and friendships prior to Crypto-Shredding key deletion.
     */
    suspend fun deleteSocialDataForAccount(context: Context, publicUuid: String) {
        withContext(Dispatchers.IO) {
            val firestore = AuthManager.getFirestore()
            val profileRef = firestore
                .collection(CloudConstants.COLLECTION_FRIEND_PROFILES)
                .document(publicUuid)
            val profileSnap = runCatching { profileRef.get().await() }.getOrNull()
            val friendCode = profileSnap?.getString("friendCode")
                ?: CloudAccountPrefs.getFriendCode(context)

            // Remove mutual friendship links
            val friendsSnap = runCatching {
                firestore.collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                    .document(publicUuid)
                    .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                    .get()
                    .await()
            }.getOrNull()

            if (friendsSnap != null && !friendsSnap.isEmpty) {
                val batch = firestore.batch()
                for (doc in friendsSnap.documents) {
                    val friendUuid = doc.getString("friendPublicUuid") ?: doc.id
                    batch.delete(doc.reference)
                    batch.delete(
                        firestore.collection(CloudConstants.COLLECTION_FRIENDSHIPS)
                            .document(friendUuid)
                            .collection(CloudConstants.SUBCOLLECTION_FRIENDS)
                            .document(publicUuid)
                    )
                }
                runCatching { batch.commit().await() }
            }

            if (!friendCode.isNullOrBlank()) {
                runCatching {
                    firestore.collection(CloudConstants.COLLECTION_FRIEND_CODES)
                        .document(friendCode)
                        .delete()
                        .await()
                }
            }

            runCatching {
                firestore.collection(CloudConstants.COLLECTION_NUDGE_SETTINGS)
                    .document(publicUuid)
                    .delete()
                    .await()
            }
            runCatching {
                firestore.collection(CloudConstants.COLLECTION_FCM_TOKENS)
                    .document(publicUuid)
                    .delete()
                    .await()
            }
            runCatching { profileRef.delete().await() }
        }
    }
}
