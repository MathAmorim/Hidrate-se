package com.mathamorim.hidratese.cloud

import android.content.Context

/**
 * Local preference cache for the signed-in cloud account metadata.
 * Sensitive keys are never stored in plain logs; DEK is kept locally only while signed in
 * so offline writes can be encrypted before queueing sync.
 */
object CloudAccountPrefs {

    private const val PREFS_NAME = "hidrate_cloud_prefs"
    private const val KEY_AUTH_UID = "auth_uid"
    private const val KEY_PUBLIC_UUID = "public_uuid"
    private const val KEY_USER_DEK = "user_dek_b64"
    private const val KEY_LAST_SYNC_AT = "last_sync_at"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_EMAIL = "email"
    private const val KEY_FRIEND_CODE = "friend_code"
    private const val KEY_SHARING_ENABLED = "friends_sharing_enabled"
    private const val KEY_SHARE_BIRTHDAY = "friends_share_birthday"
    private const val KEY_RECEIVE_FRIEND_NUDGES = "friends_receive_nudges"
    private const val KEY_PUBLIC_OWNER_LOCK_ENSURED = "public_owner_lock_ensured"

    fun getPublicUuid(context: Context): String? =
        prefs(context).getString(KEY_PUBLIC_UUID, null)

    fun getUserDek(context: Context): String? =
        prefs(context).getString(KEY_USER_DEK, null)

    fun getAuthUid(context: Context): String? =
        prefs(context).getString(KEY_AUTH_UID, null)

    fun getDisplayName(context: Context): String? =
        prefs(context).getString(KEY_DISPLAY_NAME, null)

    fun getEmail(context: Context): String? =
        prefs(context).getString(KEY_EMAIL, null)

    fun getLastSyncAt(context: Context): Long =
        prefs(context).getLong(KEY_LAST_SYNC_AT, 0L)

    fun getFriendCode(context: Context): String? =
        prefs(context).getString(KEY_FRIEND_CODE, null)

    fun saveFriendCode(context: Context, code: String) {
        prefs(context).edit().putString(KEY_FRIEND_CODE, code).apply()
    }

    fun isSharingEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHARING_ENABLED, true)

    fun setSharingEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHARING_ENABLED, enabled).apply()
    }

    fun isShareBirthdayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHARE_BIRTHDAY, false)

    fun setShareBirthdayEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHARE_BIRTHDAY, enabled).apply()
    }

    fun isReceiveFriendNudgesEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RECEIVE_FRIEND_NUDGES, true)

    fun setReceiveFriendNudgesEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RECEIVE_FRIEND_NUDGES, enabled).apply()
    }

    fun isPublicOwnerLockEnsured(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PUBLIC_OWNER_LOCK_ENSURED, false)

    fun setPublicOwnerLockEnsured(context: Context, ensured: Boolean) {
        prefs(context).edit().putBoolean(KEY_PUBLIC_OWNER_LOCK_ENSURED, ensured).apply()
    }

    fun saveSession(
        context: Context,
        authUid: String,
        publicUuid: String,
        userDekBase64: String,
        displayName: String?,
        email: String?
    ) {
        prefs(context).edit()
            .putString(KEY_AUTH_UID, authUid)
            .putString(KEY_PUBLIC_UUID, publicUuid)
            .putString(KEY_USER_DEK, userDekBase64)
            .putString(KEY_DISPLAY_NAME, displayName)
            .putString(KEY_EMAIL, email)
            .apply()
    }

    fun updateLastSyncAt(context: Context, timestampMs: Long) {
        prefs(context).edit().putLong(KEY_LAST_SYNC_AT, timestampMs).apply()
    }

    fun clearSession(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
