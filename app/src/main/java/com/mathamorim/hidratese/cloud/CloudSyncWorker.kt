package com.mathamorim.hidratese.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class CloudSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val forceFullPull = inputData.getBoolean(KEY_FORCE_FULL_PULL, false)
        return when (CloudSyncManager.syncNow(applicationContext, forceFullPull = forceFullPull)) {
            is CloudSyncManager.SyncResult.Success,
            is CloudSyncManager.SyncResult.NotSignedIn -> Result.success()
            is CloudSyncManager.SyncResult.Error -> {
                if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        const val KEY_FORCE_FULL_PULL = "force_full_pull"
        private const val MAX_RETRIES = 3
    }
}
