package com.example.service

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.speech.tts.TextToSpeech
import com.example.data.local.UserSecurityStore
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Strictly Admin-ONLY voice announcer:
 * 1) Reads incoming message notifications aloud with App Name + Sender/Account Name + message text.
 * 2) Announces exact battery percentage on demand or at key battery thresholds / charger state changes.
 *
 * Regular (non-Admin) users NEVER hear these announcements.
 */
object AdminAnnouncer {
    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false
    @Volatile
    private var pendingText: String? = null
    @Volatile
    private var lastAnnouncedBatteryBucket: Int = -1
    @Volatile
    private var lastChargingState: Boolean? = null

    private val recentMessageCache = ConcurrentHashMap<String, Long>()
    private const val DEDUP_WINDOW_MS = 12_000L

    private fun isEligibleAdmin(context: Context): Boolean {
        val store = UserSecurityStore(context.applicationContext)
        return store.isAdminUnlockedOrAssigned()
    }

    fun announceIncomingNotification(
        context: Context,
        packageName: String,
        appName: String,
        senderTitle: String,
        messageText: String
    ) {
        val appCtx = context.applicationContext
        val store = UserSecurityStore(appCtx)
        if (!store.isAdminUnlockedOrAssigned() || !store.isAdminNotificationAnnounceEnabled()) return

        val cleanSender = senderTitle.trim()
        val cleanText = messageText.trim()
        if (cleanSender.isBlank() && cleanText.isBlank()) return

        val dedupKey = "$packageName|$cleanSender|${cleanText.take(60)}"
        val now = System.currentTimeMillis()
        val prev = recentMessageCache[dedupKey]
        if (prev != null && now - prev < DEDUP_WINDOW_MS) return
        recentMessageCache[dedupKey] = now
        if (recentMessageCache.size > 40) {
            recentMessageCache.entries.removeIf { now - it.value > 60_000L }
        }

        val safeApp = appName.trim().ifBlank { "অ্যাপ" }
        val spokenText = cleanText.take(160)
        val announcement = buildString {
            append(safeApp)
            append(" থেকে ")
            if (cleanSender.isNotBlank()) {
                append(cleanSender)
                append(" মেসেজ দিয়েছে")
            } else {
                append("নতুন নোটিফিকেশন এসেছে")
            }
            if (spokenText.isNotBlank()) {
                append(": ")
                append(spokenText)
            }
        }
        speakText(appCtx, announcement)
    }

    fun checkAndAnnounceBattery(context: Context) {
        val appCtx = context.applicationContext
        val store = UserSecurityStore(appCtx)
        if (!store.isAdminUnlockedOrAssigned() || !store.isAdminBatteryAnnounceEnabled()) return

        val statusIntent = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = statusIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = statusIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return
        val percent = ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        val status = statusIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val prevCharge = lastChargingState
        lastChargingState = isCharging
        if (prevCharge != null && prevCharge != isCharging) {
            val stateMsg = if (isCharging) {
                "চার্জিং শুরু হয়েছে। এখন ব্যাটারি $percent শতাংশ।"
            } else {
                "চার্জার খুলে নেওয়া হয়েছে। এখন ব্যাটারি $percent শতাংশ।"
            }
            speakText(appCtx, stateMsg)
            return
        }

        val milestones = listOf(100, 80, 50, 30, 20, 15, 10, 5)
        if (percent in milestones && lastAnnouncedBatteryBucket != percent) {
            lastAnnouncedBatteryBucket = percent
            val extra = when {
                percent <= 15 && !isCharging -> " অনুগ্রহ করে চার্জ দিন।"
                percent == 100 -> " ব্যাটারি ফুল চার্জ হয়েছে।"
                else -> ""
            }
            speakText(appCtx, "আপনার ফোনের ব্যাটারি এখন $percent শতাংশ।$extra")
        }
    }

    fun speakCurrentBatteryPercent(context: Context): Int {
        val appCtx = context.applicationContext
        val statusIntent = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val percent = if (level >= 0) ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100) else -1
        if (percent >= 0 && isEligibleAdmin(appCtx)) {
            speakText(appCtx, "বস, আপনার ফোনের ব্যাটারি এখন $percent শতাংশ।")
        }
        return percent
    }

    private fun speakText(context: Context, text: String) {
        if (ttsReady && tts != null) {
            tts?.let { engine ->
                com.example.ai.FallbackVoicePipeline.applyBestFemaleVoice(
                    engine = engine,
                    languageCode = "bn",
                    desiredPitch = 1.32f,
                    fallbackPitchWhenUnconfirmed = 1.44f,
                    speechRate = 1.02f
                )
                engine.speak(text, TextToSpeech.QUEUE_ADD, null, "brsti_admin_${System.currentTimeMillis()}")
            }
            return
        }
        pendingText = text
        if (tts == null) {
            tts = com.example.ai.FallbackVoicePipeline.createPreferredFemaleTts(context.applicationContext) { engine ->
                if (engine != null) {
                    tts = engine
                    com.example.ai.FallbackVoicePipeline.applyBestFemaleVoice(
                        engine = engine,
                        languageCode = "bn",
                        desiredPitch = 1.32f,
                        fallbackPitchWhenUnconfirmed = 1.44f,
                        speechRate = 1.02f
                    )
                    ttsReady = true
                    val queued = pendingText
                    pendingText = null
                    if (!queued.isNullOrBlank()) {
                        engine.speak(queued, TextToSpeech.QUEUE_ADD, null, "brsti_admin_${System.currentTimeMillis()}")
                    }
                }
            }
        }
    }
}
