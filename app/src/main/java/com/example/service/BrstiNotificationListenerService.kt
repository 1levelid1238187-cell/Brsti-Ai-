package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationDigestItem(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long
)

class BrstiNotificationListenerService : NotificationListenerService() {

    @Volatile
    private var trackedCallNotificationKey: String? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.packageName != applicationContext.packageName) {
            inspectIncomingCallNotification(sbn)
        }
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.key == trackedCallNotificationKey) {
            trackedCallNotificationKey = null
            CallGuardianCoordinator.onCallEndedRemotely(applicationContext)
        }
        refreshNotifications()
    }

    private fun inspectIncomingCallNotification(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val title = notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = notification.extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val combined = "$title $text $bigText".lowercase()

        // Ignore post-call logs / missed calls so they don't re-trigger Call Guardian
        val endedOrMissed = listOf("missed call", "call ended", "মিসড কল", "কল শেষ", "মিস করেছেন")
            .any { combined.contains(it) }
        if (endedOrMissed) {
            if (sbn.key == trackedCallNotificationKey) {
                trackedCallNotificationKey = null
                CallGuardianCoordinator.onCallEndedRemotely(applicationContext)
            }
            return
        }

        val actions = notification.actions.orEmpty()
        val actionLabels = actions.map { it.title?.toString().orEmpty().lowercase() }
        val hasAnswerButton = actionLabels.any { lbl ->
            listOf("answer", "accept", "pick", "receive", "join", "উত্তর", "গ্রহণ", "রিসিভ")
                .any { lbl.contains(it) }
        }
        val hasDeclineButton = actionLabels.any { lbl ->
            listOf("decline", "reject", "hang up", "hangup", "dismiss", "end", "কাটুন", "বাতিল")
                .any { lbl.contains(it) }
        }

        val isCallCategory = notification.category == Notification.CATEGORY_CALL
        val looksLikeIncomingText = listOf(
            "incoming", "calling", "voice call", "video call", "is calling", "ringing",
            "ইনকামিং", "কল করছে", "ভয়েস কল", "ভয়েস কল", "ভিডিও কল"
        ).any { combined.contains(it) }
        val hasFullScreenCall = notification.fullScreenIntent != null &&
            (isCallCategory || hasAnswerButton || hasDeclineButton || combined.contains("call") || combined.contains("কল"))

        if (!isCallCategory && !hasAnswerButton && !hasFullScreenCall && !(looksLikeIncomingText && (hasDeclineButton || hasAnswerButton))) {
            // Non-call notification: announce ONLY for Admin account with toggle enabled
            val appLabelNonCall = runCatching {
                val info = applicationContext.packageManager.getApplicationInfo(sbn.packageName, 0)
                applicationContext.packageManager.getApplicationLabel(info).toString()
            }.getOrDefault(sbn.packageName)
            val bodyText = bigText.ifBlank { text }
            if (title.isNotBlank() || bodyText.isNotBlank()) {
                AdminAnnouncer.announceIncomingNotification(
                    context = applicationContext,
                    packageName = sbn.packageName,
                    appName = appLabelNonCall,
                    senderTitle = title,
                    messageText = bodyText
                )
            }
            AdminAnnouncer.checkAndAnnounceBattery(applicationContext)
            return
        }

        // Do not confuse an already-answered ongoing call notification (only Hang-up/Mute, no Answer) with a brand new ring
        val guardianPhase = CallGuardianCoordinator.status.value.phase
        if (guardianPhase != CallGuardianPhase.IDLE && !hasAnswerButton && !looksLikeIncomingText) {
            trackedCallNotificationKey = sbn.key
            return
        }

        val answerIntent: PendingIntent? = actions.firstOrNull { act ->
            val label = act.title?.toString().orEmpty().lowercase()
            listOf("answer", "accept", "pick", "receive", "join", "উত্তর", "গ্রহণ", "রিসিভ").any { label.contains(it) }
        }?.actionIntent

        val declineIntent: PendingIntent? = actions.firstOrNull { act ->
            val label = act.title?.toString().orEmpty().lowercase()
            listOf("decline", "reject", "hang up", "hangup", "cancel", "end", "dismiss", "কাটুন", "বাতিল").any { label.contains(it) }
        }?.actionIntent

        val appLabel = runCatching {
            val info = applicationContext.packageManager.getApplicationInfo(sbn.packageName, 0)
            applicationContext.packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName)

        trackedCallNotificationKey = sbn.key
        CallGuardianCoordinator.onIncomingNotificationCall(
            context = applicationContext,
            uniqueKey = "${sbn.packageName}:${title.ifBlank { sbn.key }}",
            appLabel = appLabel,
            callerTitle = title.ifBlank { text },
            answerIntent = answerIntent,
            declineIntent = declineIntent
        )
    }

    private fun refreshNotifications() {
        val current = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        val pm = applicationContext.packageManager
        val items = current
            .filter { it.packageName != applicationContext.packageName }
            .sortedByDescending { it.postTime }
            .take(12)
            .mapNotNull { sbn ->
                val extras = sbn.notification?.extras ?: return@mapNotNull null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val appLabel = runCatching {
                    val info = pm.getApplicationInfo(sbn.packageName, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrDefault(sbn.packageName)
                NotificationDigestItem(
                    key = sbn.key,
                    appName = appLabel,
                    title = title,
                    text = text,
                    postTime = sbn.postTime
                )
            }
        _recentNotifications.value = items
    }

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<NotificationDigestItem>>(emptyList())
        val recentNotifications: StateFlow<List<NotificationDigestItem>> = _recentNotifications.asStateFlow()

        fun isConnected(context: android.content.Context): Boolean {
            if (_isConnected.value) return true
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return enabled.contains(context.packageName)
        }

        fun latestNotifications(limit: Int = 12): List<NotificationDigestItem> {
            return _recentNotifications.value.take(limit.coerceAtLeast(1))
        }

        fun clearRecent() {
            _recentNotifications.value = emptyList()
        }
    }
}
