package com.mathamorim.hidratese.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.content.Intent
import androidx.room.withTransaction
import com.mathamorim.hidratese.widget.WaterWidgetProvider
import com.mathamorim.hidratese.data.model.BackupData
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class BackupManager(private val context: Context) {

    private val gson = Gson()

    suspend fun performBackup(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getDatabase(context)
            val user = db.userDao().getUser()
            val records = db.waterRecordDao().getAllRecords()

            val backupData = BackupData(user, records)
            val jsonData = gson.toJson(backupData)
            
            val encryptedData = encrypt(jsonData)
            
            val fileName = "backup_hidratese_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.hds"
            val uri = saveFileToDownloads(fileName, encryptedData)
            
            if (uri != null) {
                Result.success(context.getString(com.mathamorim.hidratese.R.string.backup_saved_format, fileName))
            } else {
                Result.failure(Exception(context.getString(com.mathamorim.hidratese.R.string.backup_err_save)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun performRestore(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception(context.getString(com.mathamorim.hidratese.R.string.backup_err_open_file)))

            val encryptedBytes = inputStream.use { it.readBytes() }

            val jsonData = decrypt(encryptedBytes)
            val backupData = gson.fromJson(jsonData, BackupData::class.java)
                ?: return@withContext Result.failure(Exception(context.getString(com.mathamorim.hidratese.R.string.backup_err_invalid_file)))

            val db = AppDatabase.getDatabase(context)
            db.withTransaction {
                db.waterRecordDao().deleteAll()
                db.userDao().deleteAll()

                val now = System.currentTimeMillis()
                if (backupData.user != null) {
                    db.userDao().insertUser(backupData.user.copy(updatedAt = now))
                }

                if (backupData.records.isNotEmpty()) {
                    val sanitizedRecords = backupData.records.map { raw ->
                        val validCloudId = raw.cloudId
                            ?.takeIf { it.length == 36 }
                            ?: java.util.UUID.randomUUID().toString()
                        raw.copy(
                            cloudId = validCloudId,
                            updatedAt = if (raw.updatedAt > 0L) raw.updatedAt else raw.timestamp.coerceAtLeast(now),
                            deletedAt = null,
                            pendingSync = true
                        )
                    }
                    db.waterRecordDao().insertAll(sanitizedRecords)
                }
            }

            // Resync notified achievements so restoring an older/empty backup allows re-unlock banners
            val restoredUnlockedIds = AchievementRepository(db.waterRecordDao(), db.userDao(), context)
                .getAchievements()
                .asSequence()
                .filter { it.isUnlocked }
                .map { it.id }
                .toSet()
            context.getSharedPreferences("hidrate_prefs", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("notified_achievements", restoredUnlockedIds)
                .apply()

            // Sync alarms first, then permanent notification & all widgets
            val notificationHelper = com.mathamorim.hidratese.util.NotificationHelper(context)
            notificationHelper.createNotificationChannel()
            notificationHelper.scheduleDailyNotificationsOptimized()
            if (backupData.user?.isPermanentNotificationEnabled == true) {
                notificationHelper.showPermanentNotification()
            } else {
                notificationHelper.hidePermanentNotification()
            }

            // Update all widgets & queue cloud sync if signed in
            WaterWidgetProvider.requestWidgetUpdate(context)
            com.mathamorim.hidratese.cloud.CloudSyncManager.scheduleBackgroundSync(context)

            Result.success(context.getString(com.mathamorim.hidratese.R.string.backup_restore_success))
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(Exception(context.getString(com.mathamorim.hidratese.R.string.backup_err_restore_failed)))
        }
    }

    private fun encrypt(data: String): ByteArray = encryptPayload(data)

    private fun decrypt(encryptedData: ByteArray): String = decryptPayload(encryptedData)

    companion object {
        // Hardcoded key for simplicity as per plan. In production, use Android Keystore.
        // 32 bytes for AES-256
        private val SECRET_KEY_BYTES = "HidrateSeAppBackupKey2024Secret!".toByteArray(StandardCharsets.UTF_8)
        private const val ALGORITHM = "AES/GCM/NoPadding"
        private const val TAG_LENGTH_BIT = 128
        private const val IV_LENGTH_BYTE = 12

        internal fun encryptPayload(data: String): ByteArray {
            val cipher = Cipher.getInstance(ALGORITHM)
            val keySpec = SecretKeySpec(SECRET_KEY_BYTES, "AES")

            val iv = ByteArray(IV_LENGTH_BYTE)
            java.security.SecureRandom().nextBytes(iv)
            val ivSpec = GCMParameterSpec(TAG_LENGTH_BIT, iv)

            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
            val cipherText = cipher.doFinal(data.toByteArray(StandardCharsets.UTF_8))

            val output = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, output, 0, iv.size)
            System.arraycopy(cipherText, 0, output, iv.size, cipherText.size)
            return output
        }

        internal fun decryptPayload(encryptedData: ByteArray): String {
            require(encryptedData.size > IV_LENGTH_BYTE) {
                "Arquivo de backup corrompido ou vazio."
            }

            val cipher = Cipher.getInstance(ALGORITHM)
            val keySpec = SecretKeySpec(SECRET_KEY_BYTES, "AES")

            val iv = ByteArray(IV_LENGTH_BYTE)
            System.arraycopy(encryptedData, 0, iv, 0, iv.size)
            val ivSpec = GCMParameterSpec(TAG_LENGTH_BIT, iv)

            val cipherTextSize = encryptedData.size - iv.size
            val cipherText = ByteArray(cipherTextSize)
            System.arraycopy(encryptedData, iv.size, cipherText, 0, cipherTextSize)

            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val plainTextBytes = cipher.doFinal(cipherText)
            return String(plainTextBytes, StandardCharsets.UTF_8)
        }
    }

    private fun saveFileToDownloads(fileName: String, data: ByteArray): Uri? {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)

        return if (uri != null) {
            try {
                val outputStream: OutputStream? = resolver.openOutputStream(uri)
                outputStream?.use { it.write(data) }
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                null
            }
        } else {
            null
        }
    }
}
