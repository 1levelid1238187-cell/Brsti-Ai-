package com.example.device

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.MemoryAndReminderRepository
import com.example.data.network.OnlineToolsClient
import com.example.permissions.PermissionManager
import com.example.service.BrstiNotificationListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TIMER_CHANNEL_ID = "brsti_smart_timer_alerts"
private const val TIMER_NOTIF_ID = 5201

enum class SmartSceneMode(val id: String, val bengaliTitle: String, val subtitle: String) {
    NORMAL("normal", "স্বাভাবিক মোড", "ব্যালেন্সড আলো ও সাউন্ড"),
    FOCUS("focus", "ফোকাস ও স্টাডি", "নীরব রিং • আরামদায়ক আলো • ২৫ মিঃ পমোডোরো"),
    NIGHT("night", "নাইট ও স্লিপ", "কম আলো • টর্চ ও মিডিয়া বন্ধ"),
    OUTDOOR("outdoor", "আউটডোর বুস্ট", "সর্বোচ্চ আলো ও পূর্ণ ভলিউম"),
    DRIVING("driving", "ড্রাইভ ও ভ্রমণ", "হ্যান্ডস-ফ্রি ভয়েস • কল গার্ডিয়ান চালু")
}

data class SmartTimerState(
    val label: String = "ফোকাস টাইমার",
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false
)

object SmartSystemsManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _timerState = MutableStateFlow(SmartTimerState())
    val timerState: StateFlow<SmartTimerState> = _timerState.asStateFlow()

    private val _activeScene = MutableStateFlow(SmartSceneMode.NORMAL)
    val activeScene: StateFlow<SmartSceneMode> = _activeScene.asStateFlow()

    private val _lastBriefing = MutableStateFlow<String?>(null)
    val lastBriefing: StateFlow<String?> = _lastBriefing.asStateFlow()

    private var timerJob: Job? = null

    fun startTimer(context: Context, totalSeconds: Int, label: String = "বৃষ্টি টাইমার") {
        val safeSecs = totalSeconds.coerceIn(5, 12 * 3600)
        val cleanLabel = label.trim().ifBlank { "বৃষ্টি টাইমার" }
        timerJob?.cancel()
        _timerState.value = SmartTimerState(
            label = cleanLabel,
            totalSeconds = safeSecs,
            remainingSeconds = safeSecs,
            isRunning = true,
            isFinished = false
        )
        timerJob = scope.launch {
            while (_timerState.value.isRunning && _timerState.value.remainingSeconds > 0) {
                delay(1000L)
                val cur = _timerState.value
                if (!cur.isRunning) break
                val next = (cur.remainingSeconds - 1).coerceAtLeast(0)
                if (next == 0) {
                    _timerState.value = cur.copy(
                        remainingSeconds = 0,
                        isRunning = false,
                        isFinished = true
                    )
                    postTimerFinishedNotification(context.applicationContext, cleanLabel)
                    break
                } else {
                    _timerState.value = cur.copy(remainingSeconds = next)
                }
            }
        }
    }

    fun pauseOrResumeTimer(context: Context) {
        val cur = _timerState.value
        if (cur.remainingSeconds <= 0) return
        if (cur.isRunning) {
            timerJob?.cancel()
            _timerState.value = cur.copy(isRunning = false)
        } else {
            startTimerRemaining(context, cur.remainingSeconds, cur.totalSeconds, cur.label)
        }
    }

    private fun startTimerRemaining(context: Context, remaining: Int, total: Int, label: String) {
        timerJob?.cancel()
        _timerState.value = SmartTimerState(
            label = label,
            totalSeconds = total.coerceAtLeast(remaining),
            remainingSeconds = remaining,
            isRunning = true,
            isFinished = false
        )
        timerJob = scope.launch {
            while (_timerState.value.isRunning && _timerState.value.remainingSeconds > 0) {
                delay(1000L)
                val cur = _timerState.value
                if (!cur.isRunning) break
                val next = (cur.remainingSeconds - 1).coerceAtLeast(0)
                if (next == 0) {
                    _timerState.value = cur.copy(remainingSeconds = 0, isRunning = false, isFinished = true)
                    postTimerFinishedNotification(context.applicationContext, label)
                    break
                } else {
                    _timerState.value = cur.copy(remainingSeconds = next)
                }
            }
        }
    }

    fun stopAndResetTimer(context: Context? = null) {
        timerJob?.cancel()
        _timerState.value = SmartTimerState()
        context?.let {
            runCatching {
                val nm = it.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(TIMER_NOTIF_ID)
            }
        }
    }

    fun setSceneMode(mode: SmartSceneMode) {
        _activeScene.value = mode
    }

    suspend fun buildMorningBriefing(
        context: Context,
        ownerName: String,
        city: String,
        onlineToolsClient: OnlineToolsClient,
        memoryRepo: MemoryAndReminderRepository
    ): String {
        val now = Date()
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now)
        val health = SmartUtilityEngine.captureDeviceHealth(context)
        val reminders = runCatching { memoryRepo.getRemindersSnapshot().filter { !it.isCompleted } }.getOrDefault(emptyList())
        val notes = runCatching { memoryRepo.getSmartNotesSnapshot().filter { !it.isChecked } }.getOrDefault(emptyList())
        val weatherRes = onlineToolsClient.fetchWeather(city.ifBlank { "Dhaka" }).getOrNull()
        val notifCount = if (PermissionManager.captureSnapshot(context).notificationListenerEnabled) {
            BrstiNotificationListenerService.recentNotifications.value.size
        } else -1

        val sb = StringBuilder()
        sb.append("শুভ সময় $ownerName! এখন $timeFmt, $dateFmt। ")
        if (weatherRes != null) {
            sb.append("${weatherRes.locationName}-এর আবহাওয়া ${weatherRes.temperatureCelsius.toInt()}°C (${weatherRes.conditionSummary}, আর্দ্রতা ${weatherRes.humidityPercent}%)। ")
        }
        sb.append("ফোনের ব্যাটারি ${health.batteryPercent}%${if (health.isCharging) " (চার্জ হচ্ছে)" else ""} এবং ফ্রি স্টোরেজ ${String.format(Locale.US, "%.1f", health.storageFreeGb)} GB। ")
        if (reminders.isNotEmpty()) {
            sb.append("বাকি রিমাইন্ডার ${reminders.size}টি (প্রথমটি: ${reminders.first().title})। ")
        }
        if (notes.isNotEmpty()) {
            sb.append("নোট/বাজার তালিকায় ${notes.size}টি কাজ জমা আছে। ")
        }
        if (notifCount > 0) {
            sb.append("সাম্প্রতিক ${notifCount}টি নোটিফিকেশন রয়েছে।")
        }
        val text = sb.toString().trim()
        _lastBriefing.value = text
        return text
    }

    private fun postTimerFinishedNotification(context: Context, label: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ch = NotificationChannel(
                TIMER_CHANNEL_ID,
                "Brsti স্মার্ট টাইমার অ্যালার্ট",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 450, 200, 450, 200, 600)
                setSound(
                    sound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            nm.createNotificationChannel(ch)
        }

        val openIntent = PendingIntent.getActivity(
            context,
            52,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(context, TIMER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("সময় শেষ হয়েছে! • $label")
            .setContentText("বৃষ্টির দেওয়া $label কাউন্টডাউন শেষ হয়েছে।")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        runCatching { nm.notify(TIMER_NOTIF_ID, notif) }
    }
}
