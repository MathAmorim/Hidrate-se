package com.mathamorim.hidratese.cloud

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.FirebaseMessaging
import com.mathamorim.hidratese.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight client for the Cloud Run `hidrate-se-social` service and FCM token registration.
 * Also provides pure invite-link parsing helpers for Deep Links (`hidratese://invite/...` and
 * `https://hidratese.cloud.run/invite/...`).
 */
object FriendNudgeClient {

    private const val TAG = "FriendNudgeClient"
    private const val MAX_TOKENS_PER_USER = 5
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    const val REASON_HOT_WEATHER = "hot_weather"
    const val REASON_INACTIVE = "inactive"

    data class NudgeHint(
        val inactiveHint: Boolean,
        val allowFriendNudges: Boolean
    )

    sealed class SendResult {
        object Sent : SendResult()
        data class CooldownActive(val retryAfterMinutes: Int) : SendResult()
        object RecipientSleeping : SendResult()
        object GoalAlreadyMet : SendResult()
        object RecentlyHydrated : SendResult()
        object NudgesDisabled : SendResult()
        object NoDeviceToken : SendResult()
        data class Error(val detail: String = "") : SendResult()
    }

    fun buildInviteUrl(friendCode: String): String {
        val base = BuildConfig.SOCIAL_API_BASE_URL.trimEnd('/')
        val normalized = FriendCodeGenerator.normalizeOrNull(friendCode) ?: friendCode.trim().uppercase()
        return "$base/invite/$normalized"
    }

    /**
     * Extracts and validates an `HDS-XXXX` code from supported invite URIs:
     * - `hidratese://invite/HDS-7K9P`
     * - `https://hidratese.cloud.run/invite/HDS-7K9P`
     */
    fun extractInviteCodeFromUri(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val cleaned = rawUri.trim().substringBefore('?').substringBefore('#')
        val lower = cleaned.lowercase()
        val candidate = when {
            lower.startsWith("hidratese://invite/") -> cleaned.substring("hidratese://invite/".length)
            lower.contains("/invite/") -> cleaned.substringAfterLast("/invite/")
            else -> return null
        }.trim('/')
        return FriendCodeGenerator.normalizeOrNull(candidate)
    }

    suspend fun registerFcmTokenIfSignedIn(context: Context, explicitToken: String? = null) =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            if (!AuthManager.isSignedIn()) return@withContext
            val publicUuid = CloudAccountPrefs.getPublicUuid(appContext)
            if (publicUuid.isNullOrBlank()) return@withContext
            val fbUser = AuthManager.currentFirebaseUser() ?: return@withContext

            runCatching {
                AuthManager.ensurePublicUuidOwnerLock(appContext, fbUser.uid, publicUuid)
                val token = explicitToken?.takeIf { it.length > 10 }
                    ?: FirebaseMessaging.getInstance().token.await()
                if (token.isNullOrBlank()) return@runCatching

                val firestore = AuthManager.getFirestore()
                val docRef = firestore
                    .collection(CloudConstants.COLLECTION_FCM_TOKENS)
                    .document(publicUuid)

                val existingTokens = runCatching {
                    val snap = docRef.get().await()
                    @Suppress("UNCHECKED_CAST")
                    (snap.get("tokens") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.length > 10 }
                        ?: emptyList()
                }.getOrDefault(emptyList())

                val updated = (listOf(token) + existingTokens.filter { it != token })
                    .take(MAX_TOKENS_PER_USER)

                docRef.set(
                    mapOf(
                        "publicUuid" to publicUuid,
                        "tokens" to updated,
                        "updatedAt" to System.currentTimeMillis()
                    )
                ).await()
            }.onFailure { err ->
                Log.w(TAG, "Could not register FCM token", err)
            }
        }

    suspend fun fetchNudgeHints(friendPublicUuids: List<String>): Map<String, NudgeHint> =
        withContext(Dispatchers.IO) {
            if (friendPublicUuids.isEmpty()) return@withContext emptyMap()
            val idToken = getIdToken() ?: return@withContext emptyMap()

            runCatching {
                val payload = JSONObject().apply {
                    put("friendPublicUuids", JSONArray(friendPublicUuids.take(50)))
                }
                val (code, body) = postJson(
                    path = "/api/friends/nudge-hints",
                    idToken = idToken,
                    body = payload.toString()
                )
                if (code != 200 || body.isBlank()) return@runCatching emptyMap()

                val root = JSONObject(body)
                val hintsObj = root.optJSONObject("hints") ?: return@runCatching emptyMap()
                val result = mutableMapOf<String, NudgeHint>()
                val keys = hintsObj.keys()
                while (keys.hasNext()) {
                    val uuid = keys.next()
                    val item = hintsObj.optJSONObject(uuid) ?: continue
                    result[uuid] = NudgeHint(
                        inactiveHint = item.optBoolean("inactiveHint", false),
                        allowFriendNudges = item.optBoolean("allowFriendNudges", true)
                    )
                }
                result
            }.onFailure { err ->
                Log.w(TAG, "Failed to fetch nudge hints", err)
            }.getOrDefault(emptyMap())
        }

    suspend fun sendNudge(toPublicUuid: String, reason: String): SendResult =
        withContext(Dispatchers.IO) {
            val idToken = getIdToken() ?: return@withContext SendResult.Error("Not signed in")

            runCatching {
                val payload = JSONObject().apply {
                    put("toPublicUuid", toPublicUuid)
                    put("reason", reason)
                }
                val (code, body) = postJson(
                    path = "/api/nudge",
                    idToken = idToken,
                    body = payload.toString()
                )
                if (code == 200) {
                    return@runCatching SendResult.Sent
                }
                val json = runCatching { JSONObject(body) }.getOrNull()
                when (json?.optString("error")) {
                    "COOLDOWN_ACTIVE" -> SendResult.CooldownActive(
                        retryAfterMinutes = json.optInt("retryAfterMinutes", 180).coerceAtLeast(1)
                    )
                    "RECIPIENT_SLEEPING" -> SendResult.RecipientSleeping
                    "GOAL_ALREADY_MET" -> SendResult.GoalAlreadyMet
                    "RECENTLY_HYDRATED" -> SendResult.RecentlyHydrated
                    "NUDGES_DISABLED" -> SendResult.NudgesDisabled
                    "NO_DEVICE_TOKEN" -> SendResult.NoDeviceToken
                    else -> SendResult.Error("HTTP $code")
                }
            }.getOrElse { err ->
                Log.e(TAG, "Failed to send nudge", err)
                SendResult.Error(err.localizedMessage ?: "")
            }
        }

    private suspend fun getIdToken(): String? = runCatching {
        AuthManager.currentFirebaseUser()?.getIdToken(false)?.await()?.token
    }.getOrNull()

    private fun postJson(path: String, idToken: String, body: String): Pair<Int, String> {
        val base = BuildConfig.SOCIAL_API_BASE_URL.trimEnd('/')
        val conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $idToken")
        }
        return try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            status to text
        } finally {
            conn.disconnect()
        }
    }
}
