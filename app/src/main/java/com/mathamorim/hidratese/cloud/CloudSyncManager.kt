package com.mathamorim.hidratese.cloud

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.gson.Gson
import com.mathamorim.hidratese.data.AppDatabase
import com.mathamorim.hidratese.util.NotificationHelper
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Offline-first encrypted cloud synchronization manager (Room v8 <-> Cloud Firestore `hidrate-se-db`).
 *
 * All personal profile fields and water record payloads are encrypted client-side with the user's
 * isolated AES-256-GCM DEK ([UserCryptoManager]) before leaving the device.
 */
object CloudSyncManager {

    private const val TAG = "CloudSyncManager"
    private const val UNIQUE_SYNC_WORK = "hidrate_cloud_sync_work"
    private const val MIN_AUTO_SYNC_INTERVAL_MS = 30_000L
    private const val FIRESTORE_BATCH_LIMIT = 400

    private val gson = Gson()
    private val syncMutex = Mutex()

    sealed class SyncResult {
        object NotSignedIn : SyncResult()
        data class Success(val pushedRecords: Int, val pulledRecords: Int) : SyncResult()
        data class Error(val message: String) : SyncResult()
    }

    private data class EncryptedRecordBody(
        val amount: Int,
        val date: String,
        val timestamp: Long,
        val source: String
    )

    fun scheduleBackgroundSync(context: Context, forceFullPull: Boolean = false) {
        if (!AuthManager.isSignedIn()) return
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(CloudSyncWorker.KEY_FORCE_FULL_PULL to forceFullPull))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_SYNC_WORK, ExistingWorkPolicy.REPLACE, request)
        }.onFailure {
            Log.e(TAG, "Failed to enqueue background cloud sync", it)
        }
    }

    fun scheduleThrottledSyncIfDue(context: Context) {
        if (!AuthManager.isSignedIn()) return
        val lastSync = CloudAccountPrefs.getLastSyncAt(context)
        if (System.currentTimeMillis() - lastSync >= MIN_AUTO_SYNC_INTERVAL_MS) {
            scheduleBackgroundSync(context, forceFullPull = false)
        }
    }

    suspend fun syncNow(context: Context, forceFullPull: Boolean = false): SyncResult =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                val appContext = context.applicationContext
                val fbUser = AuthManager.currentFirebaseUser() ?: return@withLock SyncResult.NotSignedIn

                try {
                    var dek = CloudAccountPrefs.getUserDek(appContext)
                    var publicUuid = CloudAccountPrefs.getPublicUuid(appContext)
                    if (dek.isNullOrBlank() || publicUuid.isNullOrBlank()) {
                        val session = AuthManager.ensureUserKeyAndSession(appContext, fbUser)
                        dek = CloudAccountPrefs.getUserDek(appContext)
                        publicUuid = session.publicUuid
                    }
                    if (dek.isNullOrBlank() || publicUuid.isNullOrBlank()) {
                        return@withLock SyncResult.Error("Missing encryption key for user session.")
                    }

                    val firestore = AuthManager.getFirestore()
                    val db = AppDatabase.getDatabase(appContext)
                    val uid = fbUser.uid

                    // 1. Sync private encrypted user profile (`users/{authUid}`)
                    val profileChangedLocally = syncUserProfile(
                        firestore = firestore,
                        db = db,
                        uid = uid,
                        publicUuid = publicUuid,
                        dek = dek
                    )

                    // 2. Push pending local records (`users/{authUid}/records/{recordUuid}`)
                    val pushedCount = pushPendingRecords(
                        firestore = firestore,
                        db = db,
                        uid = uid,
                        dek = dek
                    )

                    // 3. Pull remote records updated since lastSyncAt (or full pull on first login)
                    val lastSyncAt = CloudAccountPrefs.getLastSyncAt(appContext)
                    val pulledCount = pullRemoteRecords(
                        firestore = firestore,
                        db = db,
                        uid = uid,
                        dek = dek,
                        sinceTimestamp = if (forceFullPull || lastSyncAt <= 0L) 0L else lastSyncAt
                    )

                    CloudAccountPrefs.updateLastSyncAt(appContext, System.currentTimeMillis())
                    FriendRepository.publishDailyStatusIfSignedIn(appContext)

                    if (profileChangedLocally || pulledCount > 0) {
                        val helper = NotificationHelper(appContext)
                        runCatching { helper.scheduleDailyNotificationsOptimized() }
                        runCatching { helper.showPermanentNotification() }
                        runCatching { WaterWidgetProvider.refreshAllWidgetsDirect(appContext) }
                    }

                    SyncResult.Success(pushedRecords = pushedCount, pulledRecords = pulledCount)
                } catch (e: Exception) {
                    Log.e(TAG, "Cloud sync failed", e)
                    SyncResult.Error(e.localizedMessage ?: "Sync error")
                }
            }
        }

    private suspend fun syncUserProfile(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        db: AppDatabase,
        uid: String,
        publicUuid: String,
        dek: String
    ): Boolean {
        val localUser = db.userDao().getUser()
        val userDocRef = firestore.collection(CloudConstants.COLLECTION_USERS).document(uid)
        val remoteSnap = userDocRef.get().await()

        val remotePayload: CloudMergeLogic.CloudUserPayload? = if (remoteSnap.exists()) {
            val ciphertext = remoteSnap.getString("ciphertext")
            val iv = remoteSnap.getString("iv")
            if (!ciphertext.isNullOrBlank() && !iv.isNullOrBlank()) {
                runCatching {
                    val json = UserCryptoManager.decrypt(
                        UserCryptoManager.EncryptedPayload(ciphertext, iv),
                        dek
                    )
                    gson.fromJson(json, CloudMergeLogic.CloudUserPayload::class.java)
                }.getOrNull()
            } else {
                null
            }
        } else {
            null
        }

        return when (CloudMergeLogic.decideProfileMerge(localUser, remotePayload)) {
            CloudMergeLogic.ProfileMergeAction.PUSH_LOCAL -> {
                val user = localUser ?: return false
                val payloadObj = CloudMergeLogic.toCloudUserPayload(user)
                val encrypted = UserCryptoManager.encrypt(gson.toJson(payloadObj), dek)
                val docData = mapOf(
                    "uid" to uid,
                    "publicUuid" to publicUuid,
                    "ciphertext" to encrypted.ciphertextBase64,
                    "iv" to encrypted.ivBase64,
                    "updatedAt" to payloadObj.updatedAt
                )
                userDocRef.set(docData).await()
                false
            }
            CloudMergeLogic.ProfileMergeAction.APPLY_REMOTE -> {
                val remote = remotePayload ?: return false
                val mergedUser = CloudMergeLogic.toLocalUser(localUser?.id ?: 0, remote)
                db.userDao().insertUser(mergedUser)
                true
            }
            CloudMergeLogic.ProfileMergeAction.NO_OP -> false
        }
    }

    private suspend fun pushPendingRecords(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        db: AppDatabase,
        uid: String,
        dek: String
    ): Int {
        val pending = db.waterRecordDao().getPendingSyncRecords()
        if (pending.isEmpty()) return 0

        val recordsCol = firestore
            .collection(CloudConstants.COLLECTION_USERS)
            .document(uid)
            .collection(CloudConstants.SUBCOLLECTION_RECORDS)

        var totalPushed = 0
        for (chunk in pending.chunked(FIRESTORE_BATCH_LIMIT)) {
            val batch = firestore.batch()
            val syncedIds = mutableListOf<String>()

            for (record in chunk) {
                val body = EncryptedRecordBody(
                    amount = record.amount,
                    date = record.date,
                    timestamp = record.timestamp,
                    source = record.source
                )
                val encrypted = UserCryptoManager.encrypt(gson.toJson(body), dek)
                val docMap = hashMapOf<String, Any?>(
                    "recordUuid" to record.cloudId,
                    "ciphertext" to encrypted.ciphertextBase64,
                    "iv" to encrypted.ivBase64,
                    "updatedAt" to record.updatedAt.coerceAtLeast(1L),
                    "deletedAt" to record.deletedAt
                )
                batch.set(recordsCol.document(record.cloudId), docMap)
                syncedIds.add(record.cloudId)
            }

            batch.commit().await()
            db.waterRecordDao().markSyncedByCloudIds(syncedIds)
            totalPushed += syncedIds.size
        }

        return totalPushed
    }

    private suspend fun pullRemoteRecords(
        firestore: com.google.firebase.firestore.FirebaseFirestore,
        db: AppDatabase,
        uid: String,
        dek: String,
        sinceTimestamp: Long
    ): Int {
        val recordsCol = firestore
            .collection(CloudConstants.COLLECTION_USERS)
            .document(uid)
            .collection(CloudConstants.SUBCOLLECTION_RECORDS)

        val querySnapshot = if (sinceTimestamp > 0L) {
            recordsCol.whereGreaterThan("updatedAt", sinceTimestamp).get().await()
        } else {
            recordsCol.get().await()
        }

        if (querySnapshot.isEmpty) return 0

        val remotePayloads = mutableListOf<CloudMergeLogic.CloudRecordPayload>()
        for (doc in querySnapshot.documents) {
            val recordUuid = doc.getString("recordUuid") ?: doc.id
            val ciphertext = doc.getString("ciphertext") ?: continue
            val iv = doc.getString("iv") ?: continue
            val updatedAt = doc.getLong("updatedAt") ?: continue
            val deletedAt = doc.getLong("deletedAt")

            val decryptedBody = runCatching {
                val json = UserCryptoManager.decrypt(
                    UserCryptoManager.EncryptedPayload(ciphertext, iv),
                    dek
                )
                gson.fromJson(json, EncryptedRecordBody::class.java)
            }.getOrNull() ?: continue

            remotePayloads.add(
                CloudMergeLogic.CloudRecordPayload(
                    recordUuid = recordUuid,
                    amount = decryptedBody.amount,
                    date = decryptedBody.date,
                    timestamp = decryptedBody.timestamp,
                    source = decryptedBody.source,
                    updatedAt = updatedAt,
                    deletedAt = deletedAt
                )
            )
        }

        if (remotePayloads.isEmpty()) return 0

        val localAll = db.waterRecordDao().getAllRecordsIncludingDeleted()
        val toUpsert = CloudMergeLogic.mergeRemoteRecords(localAll, remotePayloads)
        if (toUpsert.isNotEmpty()) {
            db.waterRecordDao().insertAll(toUpsert)
        }
        return toUpsert.size
    }
}
