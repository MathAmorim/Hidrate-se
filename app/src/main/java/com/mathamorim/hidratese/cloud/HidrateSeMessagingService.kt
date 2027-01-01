package com.mathamorim.hidratese.cloud

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.mathamorim.hidratese.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives data-only FCM friend nudges so notifications are rendered locally in the user's
 * selected app language (EN/PT/ES) with synchronized quick-add water actions.
 */
class HidrateSeMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            FriendNudgeClient.registerFcmTokenIfSignedIn(applicationContext, explicitToken = token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data["type"] != "friend_nudge") return
        if (!CloudAccountPrefs.isReceiveFriendNudgesEnabled(applicationContext)) return

        val fromName = data["fromName"]?.trim()?.take(60).orEmpty().ifBlank { "Hidrate-se" }
        val reason = data["reason"] ?: FriendNudgeClient.REASON_HOT_WEATHER

        val helper = NotificationHelper(applicationContext)
        helper.createNotificationChannel()
        helper.showFriendNudgeNotification(fromName = fromName, reason = reason)
    }
}
