package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.BrstiApplication
import com.example.MainActivity
import com.example.R
import com.example.ui.state.AssistantMood
import com.example.ui.state.ConnectionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val TAG = "BrstiVoiceService"
private const val CHANNEL_ID = "brsti_voice_channel"
private const val NOTIFICATION_ID = 1001

class BrstiVoiceService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeWordDetector: WakeWordDetector? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var overlayManager: BrstiOverlayManager? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val container = (application as BrstiApplication).container
        overlayManager = BrstiOverlayManager(
            context = applicationContext,
            container = container,
            onToggleMute = { toggleMuteFromOverlay() },
            onPasteLatestText = {
                serviceScope.launch {
                    container.deviceActionExecutor.execute(
                        "pasteTextToActiveApp",
                        mapOf(
                            "text" to kotlinx.serialization.json.JsonPrimitive(container.latestQuickText.value),
                            "autoSend" to kotlinx.serialization.json.JsonPrimitive(true)
                        )
                    )
                }
            },
            onSendVoiceNote = {
                serviceScope.launch(Dispatchers.IO) {
                    val quickMsg = container.latestQuickText.value.trim()
                        .ifBlank { "হ্যালো! আমি বৃষ্টি বলছি, কেমন আছো?" }
                    container.deviceActionExecutor.execute(
                        "sendVoiceMessage",
                        mapOf(
                            "spokenText" to kotlinx.serialization.json.JsonPrimitive(quickMsg),
                            "appName" to kotlinx.serialization.json.JsonPrimitive("")
                        )
                    )
                }
            },
            onGoHomeScreen = {
                serviceScope.launch {
                    container.deviceActionExecutor.execute("goToHomeScreen", emptyMap())
                }
            },
            onLetBrstiHandleCall = {
                CallGuardianCoordinator.letBrstiHandleCall(applicationContext)
            },
            onAnswerCallManually = {
                CallGuardianCoordinator.answerCallManually(applicationContext)
            },
            onAcceptForwardedCall = {
                CallGuardianCoordinator.acceptForwardedCall(applicationContext)
            },
            onHangUpScreenedCall = {
                CallGuardianCoordinator.hangUpOrDeclineActiveCall(applicationContext)
            },
            onAutoEditVideo = {
                serviceScope.launch {
                    com.example.device.VideoEditorAutomationEngine.executeVideoEditAction(
                        context = applicationContext,
                        rawAction = "auto_full_edit"
                    )
                }
            },
            onCloseOverlay = {
                serviceScope.launch {
                    container.settingsRepository.setFloatingOverlayEnabled(false)
                    overlayManager?.hide()
                }
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val container = (application as BrstiApplication).container
        val appCheckReady = com.example.ai.AppCheckTokenHelper.isAppCheckReadyForVoice(this)
        container.isAppCheckVerified.value = appCheckReady

        when (intent?.action) {
            ACTION_FORCE_STOP_RESTRICTION -> {
                stopAllVoiceModes()
                overlayManager?.hide()
                releaseCpuWakeLock()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_ASSISTANT -> {
                stopAllVoiceModes()
                serviceScope.launch {
                    val keepOverlay = container.settingsRepository.getSnapshot().floatingOverlayEnabled &&
                        Settings.canDrawOverlays(this@BrstiVoiceService)
                    syncOverlayInternal()
                    if (!keepOverlay) {
                        stopSelf()
                    } else {
                        updateNotification("মাইক মিউট করা আছে • ট্যাপ করে চালু করুন")
                    }
                }
                return START_STICKY
            }
            ACTION_MUTE_KEEP_OVERLAY -> {
                stopAllVoiceModes()
                updateNotification("মাইক মিউট করা আছে • ট্যাপ করে চালু করুন")
                serviceScope.launch { syncOverlayInternal() }
            }
            ACTION_PAUSE_FOR_ENROLLMENT -> {
                pauseAudioOnlyWithoutStoppingService()
                updateNotification("ভয়েস প্রোফাইল রেকর্ড হচ্ছে…")
            }
            ACTION_PAUSE_FOR_CALL_GUARDIAN -> {
                pauseAudioOnlyWithoutStoppingService()
                updateNotification("বৃষ্টি ইনকামিং কল রিসিভ করছে…")
                serviceScope.launch { syncOverlayInternal() }
            }
            ACTION_RESUME_AFTER_CALL -> {
                serviceScope.launch {
                    val settings = container.settingsRepository.getSnapshot()
                    if (appCheckReady && !settings.isMicMuted && settings.alwaysOnListeningEnabled &&
                        com.example.permissions.PermissionManager.hasPermission(this@BrstiVoiceService, android.Manifest.permission.RECORD_AUDIO)
                    ) {
                        val ok = startInForegroundSafe("২৪/৭ শুনছি • \"বৃষ্টি\" বলে কথা বলুন")
                        if (ok) {
                            acquireCpuWakeLock()
                            startLiveVoiceSession(greeting = null)
                        }
                    }
                    syncOverlayInternal()
                }
            }
            ACTION_START_LIVE -> {
                if (!appCheckReady) {
                    stopAllVoiceModes()
                    serviceScope.launch { syncOverlayInternal() }
                    return START_STICKY
                }
                val ok = startInForegroundSafe("২৪/৭ শুনছি • \"বৃষ্টি\" বলে কথা বলুন")
                if (ok) {
                    acquireCpuWakeLock()
                    val autoGreeting = intent.getStringExtra(EXTRA_AUTO_GREETING)?.takeIf { it.isNotBlank() }
                    startLiveVoiceSession(greeting = autoGreeting)
                    serviceScope.launch { syncOverlayInternal() }
                }
            }
            ACTION_START_WAKE_STANDBY -> {
                if (!appCheckReady) {
                    stopAllVoiceModes()
                    serviceScope.launch { syncOverlayInternal() }
                    return START_STICKY
                }
                val ok = startInForegroundSafe("স্ট্যান্ডবাই • \"বৃষ্টি\" বললেই জেগে উঠবে")
                if (ok) {
                    acquireCpuWakeLock()
                    startWakeWordStandby()
                    serviceScope.launch { syncOverlayInternal() }
                }
            }
            ACTION_WAKE_NOW -> {
                if (!appCheckReady) {
                    stopAllVoiceModes()
                    serviceScope.launch { syncOverlayInternal() }
                    return START_STICKY
                }
                val ok = startInForegroundSafe("বৃষ্টি জেগে উঠেছে • কথা বলুন")
                if (ok) {
                    acquireCpuWakeLock()
                    serviceScope.launch {
                        val settings = container.settingsRepository.getSnapshot()
                        startLiveVoiceSession("হেই বৃষ্টি! (${settings.ownerName} তোমাকে ডেকেছে। মিষ্টি বাংলায় ছোট করে উত্তর দাও!)")
                        syncOverlayInternal()
                    }
                }
            }
            ACTION_SYNC_OVERLAY -> {
                serviceScope.launch {
                    syncOverlayInternal()
                }
            }
            else -> {
                startInForegroundSafe("Brsti Ai চালু আছে")
                serviceScope.launch { syncOverlayInternal() }
            }
        }
        return START_STICKY
    }

    private fun toggleMuteFromOverlay() {
        val container = (application as BrstiApplication).container
        serviceScope.launch {
            val currentlyActive = container.isMicActive.value || container.isWakeStandbyActive.value
            if (currentlyActive) {
                container.settingsRepository.setMicMuted(true)
                stopAllVoiceModes()
                updateNotification("মাইক মিউট করা আছে • ট্যাপ করে চালু করুন")
            } else {
                if (!com.example.ai.AppCheckTokenHelper.isAppCheckReadyForVoice(this@BrstiVoiceService)) {
                    container.isAppCheckVerified.value = false
                    val intent = Intent(this@BrstiVoiceService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    runCatching { startActivity(intent) }
                    return@launch
                }
                container.settingsRepository.setMicMuted(false)
                val ok = startInForegroundSafe("২৪/৭ শুনছি • \"বৃষ্টি\" বলে কথা বলুন")
                if (ok) {
                    acquireCpuWakeLock()
                    startLiveVoiceSession(greeting = null)
                }
            }
        }
    }

    private suspend fun syncOverlayInternal() {
        val container = (application as BrstiApplication).container
        val settings = container.settingsRepository.getSnapshot()
        if (settings.floatingOverlayEnabled && Settings.canDrawOverlays(this)) {
            overlayManager?.showIfPermitted()
        } else {
            overlayManager?.hide()
        }
    }

    private fun startInForegroundSafe(statusText: String): Boolean {
        val notification = buildNotification(statusText)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (se: SecurityException) {
            Log.e(TAG, "Foreground mic service blocked by OS state/permission", se)
            val container = (application as BrstiApplication).container
            container.isMicActive.value = false
            container.isWakeStandbyActive.value = false
            false
        }
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    private fun startLiveVoiceSession(greeting: String?) {
        wakeWordDetector?.stop()
        wakeWordDetector = null
        val container = (application as BrstiApplication).container
        container.isWakeStandbyActive.value = false
        container.isMicActive.value = true
        serviceScope.launch {
            val settings = container.settingsRepository.getSnapshot()
            val memories = container.memoryRepository.getMemoriesSnapshot()
            container.geminiLiveManager.startLiveSession(settings, memories, greeting)
        }
    }

    private fun startWakeWordStandby() {
        val container = (application as BrstiApplication).container
        container.geminiLiveManager.stopSession(
            nextMood = AssistantMood.SLEEPING,
            nextStatus = ConnectionStatus.STANDBY
        )
        container.isMicActive.value = false
        container.isWakeStandbyActive.value = true

        wakeWordDetector?.stop()
        wakeWordDetector = WakeWordDetector(
            context = applicationContext,
            shouldVerifyOwnerVoice = {
                container.geminiLiveManager.let {
                    runCatching {
                        kotlinx.coroutines.runBlocking {
                            container.settingsRepository.getSnapshot().effectiveVoiceVerifyEnabled
                        }
                    }.getOrDefault(false)
                }
            },
            ownerVoiceProfileProvider = {
                runCatching {
                    kotlinx.coroutines.runBlocking {
                        container.settingsRepository.getSnapshot().ownerVoiceProfile
                    }
                }.getOrNull()
            },
            onWakeWordDetected = {
                serviceScope.launch {
                    val settings = container.settingsRepository.getSnapshot()
                    container.voiceVerificationNotice.value = null
                    updateNotification("২৪/৭ শুনছি • \"বৃষ্টি\" জেগে উঠেছে!")
                    startLiveVoiceSession("হেই বৃষ্টি! (${settings.ownerName} তোমাকে 'বৃষ্টি' বলে ডেকেছে। মিষ্টি বাংলায় জবাব দাও!)")
                }
            },
            onOwnerVoiceRejected = { reason ->
                container.voiceVerificationNotice.value = reason
            },
            onEnergyUpdate = { level ->
                container.standbyEnergyLevel.value = level
            }
        ).also { it.start() }
    }

    private fun pauseAudioOnlyWithoutStoppingService() {
        wakeWordDetector?.stop()
        wakeWordDetector = null
        val container = (application as BrstiApplication).container
        container.isWakeStandbyActive.value = false
        container.isMicActive.value = false
        container.standbyEnergyLevel.value = 0f
        container.geminiLiveManager.stopSession(
            nextMood = AssistantMood.WAITING,
            nextStatus = ConnectionStatus.DISCONNECTED
        )
    }

    private fun stopAllVoiceModes() {
        pauseAudioOnlyWithoutStoppingService()
        releaseCpuWakeLock()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireCpuWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BrstiAI::VoiceWakeLock").apply {
            setReferenceCounted(false)
            // 12-hour safety cap, renewed on activity
            acquire(12 * 60 * 60 * 1000L)
        }
    }

    private fun releaseCpuWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BrstiVoiceService::class.java).apply { action = ACTION_STOP_ASSISTANT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wakeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, BrstiVoiceService::class.java).apply { action = ACTION_WAKE_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_btn_speak_now, "বৃষ্টি ডাকো", wakeIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "মাইক অফ", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.voice_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.voice_channel_description)
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val container = (application as BrstiApplication).container
        serviceScope.launch {
            val settings = container.settingsRepository.getSnapshot()
            if (!settings.isMicMuted && (settings.alwaysOnListeningEnabled || settings.wakeWordEnabled)) {
                syncOverlayInternal()
            }
        }
    }

    override fun onDestroy() {
        overlayManager?.hide()
        overlayManager = null
        stopAllVoiceModes()
        serviceScope.cancel()
        Log.d(TAG, "BrstiVoiceService destroyed")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START_LIVE = "com.example.action.START_LIVE"
        const val ACTION_START_WAKE_STANDBY = "com.example.action.START_WAKE_STANDBY"
        const val ACTION_WAKE_NOW = "com.example.action.WAKE_NOW"
        const val ACTION_STOP_ASSISTANT = "com.example.action.STOP_ASSISTANT"
        const val ACTION_FORCE_STOP_RESTRICTION = "com.example.action.FORCE_STOP_RESTRICTION"
        const val ACTION_MUTE_KEEP_OVERLAY = "com.example.action.MUTE_KEEP_OVERLAY"
        const val ACTION_SYNC_OVERLAY = "com.example.action.SYNC_OVERLAY"
        const val ACTION_PAUSE_FOR_ENROLLMENT = "com.example.action.PAUSE_FOR_ENROLLMENT"
        const val ACTION_PAUSE_FOR_CALL_GUARDIAN = "com.example.action.PAUSE_FOR_CALL_GUARDIAN"
        const val ACTION_RESUME_AFTER_CALL = "com.example.action.RESUME_AFTER_CALL"
        const val EXTRA_AUTO_GREETING = "com.example.extra.AUTO_GREETING"

        fun startLive(context: Context, autoGreeting: String? = null) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply {
                action = ACTION_START_LIVE
                if (!autoGreeting.isNullOrBlank()) {
                    putExtra(EXTRA_AUTO_GREETING, autoGreeting)
                }
            }
            dispatchService(context, intent)
        }

        fun startWakeStandby(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_START_WAKE_STANDBY }
            dispatchService(context, intent)
        }

        fun triggerWakeNow(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_WAKE_NOW }
            dispatchService(context, intent)
        }

        fun syncOverlay(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_SYNC_OVERLAY }
            runCatching { context.startService(intent) }
        }

        fun pauseForEnrollment(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_PAUSE_FOR_ENROLLMENT }
            runCatching { context.startService(intent) }
        }

        fun pauseForCallGuardian(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_PAUSE_FOR_CALL_GUARDIAN }
            runCatching { context.startService(intent) }
        }

        fun resumeAfterCallGuardianIfPermitted(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_RESUME_AFTER_CALL }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_STOP_ASSISTANT }
            runCatching { context.startService(intent) }
        }

        fun forceStopForRestriction(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_FORCE_STOP_RESTRICTION }
            runCatching { context.startService(intent) }
        }

        fun muteKeepingOverlay(context: Context) {
            val intent = Intent(context, BrstiVoiceService::class.java).apply { action = ACTION_MUTE_KEEP_OVERLAY }
            runCatching { context.startService(intent) }
        }

        private fun dispatchService(context: Context, intent: Intent) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                Log.e(TAG, "Failed dispatching foreground service", it)
            }
        }
    }
}
