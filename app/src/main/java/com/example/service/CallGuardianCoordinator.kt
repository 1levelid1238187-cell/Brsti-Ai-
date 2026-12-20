package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.BrstiApplication
import com.example.MainActivity
import com.example.R
import com.example.ai.FallbackVoicePipeline
import com.example.data.cloud.AccessControlCloudConfig
import com.example.voice.VoiceMessageSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

private const val TAG = "CallGuardianCoordinator"
private const val GUARDIAN_CHANNEL_ID = "brsti_call_guardian_alerts_v2"
private const val GUARDIAN_NOTIF_ID = 4901

const val ACTION_ACCEPT_FORWARDED_CALL = "com.example.action.ACCEPT_FORWARDED_CALL"
const val ACTION_LET_BRSTI_HANDLE_CALL = "com.example.action.LET_BRSTI_HANDLE_CALL"
const val ACTION_ANSWER_CALL_MANUALLY = "com.example.action.ANSWER_CALL_MANUALLY"
const val ACTION_HANGUP_SCREENED_CALL = "com.example.action.HANGUP_SCREENED_CALL"

enum class CallGuardianPhase {
    IDLE,
    INCOMING_CHOICE,
    BRSTI_ANSWERING,
    FORWARDED_TO_OWNER,
    OWNER_TALKING
}

data class CallGuardianStatus(
    val enabled: Boolean = true,
    val autoRejectEnabled: Boolean = false,
    val escalatePhrase: String = "আমি ওর সাথে কথা বলতে চাই",
    val phase: CallGuardianPhase = CallGuardianPhase.IDLE,
    val isHandlingCall: Boolean = false,
    val isOwnerMicMuted: Boolean = false,
    val autoHandleSecondsLeft: Int = 0,
    val callerLabel: String = "",
    val appLabel: String = "",
    val lastDecisionSummary: String = "",
    val escalatedUrgent: Boolean = false
)

/**
 * Coordinates AI incoming call reception across Phone (CallScreeningService / PhoneState / TelecomManager)
 * and ALL VoIP apps (WhatsApp, Messenger, Telegram, Imo, Viber, Instagram via NotificationListener + Accessibility).
 *
 * Lifecycle:
 * 1) BRSTI intercepts & answers first (`BRSTI_ANSWERING`) while owner's hardware mic is MUTED (`isMicrophoneMute = true`).
 * 2) BRSTI plays her synthesized Pooja greeting cleanly on speakerphone (unmuting hardware mic ONLY during BRSTI's own audio playback, then immediately re-muting).
 * 3) BRSTI notifies owner and forwards the call (`FORWARDED_TO_OWNER`) with instant "আমি কথা বলব" & "কল কেটে দিন" controls.
 * 4) If owner taps "আমি কথা বলব", owner mic UNMUTES (`OWNER_TALKING`) — and "কল কেটে দিন" remains active to cut anytime!
 */
object CallGuardianCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val _status = MutableStateFlow(CallGuardianStatus())
    val status: StateFlow<CallGuardianStatus> = _status.asStateFlow()

    @Volatile
    private var ownerName: String = "বস"
    @Volatile
    private var voicePitch: Float = 1.38f
    @Volatile
    private var voiceSpeed: Float = 1.04f
    @Volatile
    private var activeDeclineIntent: PendingIntent? = null
    @Volatile
    private var activeAnswerIntent: PendingIntent? = null
    @Volatile
    private var callHandlingJob: Job? = null
    @Volatile
    private var callTts: TextToSpeech? = null
    @Volatile
    private var lastHandledKey: String = ""
    @Volatile
    private var lastHandledAtMs: Long = 0L
    @Volatile
    private var activeCallIsCarrierTelecom: Boolean = false
    @Volatile
    private var pausedBrstiForCall: Boolean = false

    fun syncPolicy(
        config: AccessControlCloudConfig,
        owner: String,
        activePitch: Float = 1.38f,
        activeSpeed: Float = 1.04f
    ) {
        ownerName = owner.ifBlank { "বস" }
        voicePitch = activePitch.coerceIn(0.85f, 1.65f)
        voiceSpeed = activeSpeed.coerceIn(0.85f, 1.25f)
        _status.value = _status.value.copy(
            enabled = config.callGuardianEnabled,
            autoRejectEnabled = config.callAutoRejectEnabled,
            escalatePhrase = config.callEscalatePhrase.ifBlank { "আমি ওর সাথে কথা বলতে চাই" }
        )
    }

    fun onTelecomCallScreening(service: CallScreeningService, callDetails: Call.Details) {
        val current = _status.value
        val handleNumber = callDetails.handle?.schemeSpecificPart?.ifBlank { "অজানা নম্বর" } ?: "অজানা নম্বর"
        val direction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            callDetails.callDirection
        } else {
            Call.Details.DIRECTION_INCOMING
        }
        val adminStore = com.example.data.local.UserSecurityStore(service.applicationContext)
        val allowedForAdmin = adminStore.isAdminUnlockedOrAssigned() && adminStore.isAdminCallGuardianEnabled()
        if (direction != Call.Details.DIRECTION_INCOMING || !current.enabled || !allowedForAdmin) {
            service.respondToCall(
                callDetails,
                CallScreeningService.CallResponse.Builder().build()
            )
            return
        }

        // Silence initial ringer/disturbance so incoming calls go to Brsti first before forwarding to owner
        val responseBuilder = CallScreeningService.CallResponse.Builder()
            .setDisallowCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            responseBuilder.setSilenceCall(true)
        }
        service.respondToCall(callDetails, responseBuilder.build())
        handleIncomingCallEvent(
            context = service.applicationContext,
            uniqueKey = "tel_${handleNumber.filter { it.isDigit() }.ifBlank { handleNumber }}",
            appLabel = "Phone Call",
            callerTitle = handleNumber,
            answerIntent = null,
            declineIntent = null,
            isCarrierTelecom = true
        )
    }

    fun onPhoneStateRinging(context: Context, incomingNumber: String?) {
        if (!_status.value.enabled) return
        val clean = incomingNumber?.trim().orEmpty().ifBlank { "ইনকামিং ফোন কল" }
        val normDigits = clean.filter { it.isDigit() }
        val current = _status.value
        if (current.phase != CallGuardianPhase.IDLE && activeCallIsCarrierTelecom) {
            // Avoid double-triggering if CallScreeningService already picked up this carrier call
            return
        }
        handleIncomingCallEvent(
            context = context.applicationContext,
            uniqueKey = "tel_${normDigits.ifBlank { "carrier" }}",
            appLabel = "Phone Call",
            callerTitle = clean,
            answerIntent = null,
            declineIntent = null,
            isCarrierTelecom = true
        )
    }

    fun onCarrierCallEnded(context: Context) {
        if (activeCallIsCarrierTelecom && _status.value.phase != CallGuardianPhase.IDLE) {
            onCallEndedRemotely(context)
        }
    }

    fun onIncomingNotificationCall(
        context: Context,
        uniqueKey: String,
        appLabel: String,
        callerTitle: String,
        answerIntent: PendingIntent?,
        declineIntent: PendingIntent?
    ) {
        val adminStore = com.example.data.local.UserSecurityStore(context.applicationContext)
        if (!_status.value.enabled || !adminStore.isAdminUnlockedOrAssigned() || !adminStore.isAdminCallGuardianEnabled()) return
        handleIncomingCallEvent(
            context = context.applicationContext,
            uniqueKey = uniqueKey,
            appLabel = appLabel,
            callerTitle = callerTitle.ifBlank { "অজানা কলার" },
            answerIntent = answerIntent,
            declineIntent = declineIntent,
            isCarrierTelecom = false
        )
    }

    private fun handleIncomingCallEvent(
        context: Context,
        uniqueKey: String,
        appLabel: String,
        callerTitle: String,
        answerIntent: PendingIntent?,
        declineIntent: PendingIntent?,
        isCarrierTelecom: Boolean
    ) {
        val now = System.currentTimeMillis()
        val prev = _status.value
        if (uniqueKey == lastHandledKey && (now - lastHandledAtMs) < 12_000L) {
            // Refresh action intents if caller app updated notification actions
            if (answerIntent != null) activeAnswerIntent = answerIntent
            if (declineIntent != null) activeDeclineIntent = declineIntent
            return
        }
        if (prev.phase != CallGuardianPhase.IDLE && (now - lastHandledAtMs) < 12_000L && isCarrierTelecom && activeCallIsCarrierTelecom) {
            return
        }

        lastHandledKey = uniqueKey
        lastHandledAtMs = now
        activeAnswerIntent = answerIntent
        activeDeclineIntent = declineIntent
        activeCallIsCarrierTelecom = isCarrierTelecom

        // Pause BRSTI 24/7 assistant mic immediately so Call Guardian has sole control of audio/mic
        val container = (context.applicationContext as? BrstiApplication)?.container
        if (container != null && (container.isMicActive.value || container.isWakeStandbyActive.value)) {
            pausedBrstiForCall = true
            BrstiVoiceService.pauseForCallGuardian(context)
        }

        // Mute owner's hardware mic immediately so ambient noise / owner voice never leaks
        setHardwareMicrophoneMuted(context, muted = true)

        _status.value = _status.value.copy(
            phase = CallGuardianPhase.BRSTI_ANSWERING,
            isHandlingCall = true,
            isOwnerMicMuted = true,
            autoHandleSecondsLeft = 0,
            callerLabel = callerTitle,
            appLabel = appLabel,
            lastDecisionSummary = "বৃষ্টি $appLabel কলটি আগে ধরছে ($callerTitle)… আপনার মাইক মিউট আছে।",
            escalatedUrgent = false
        )

        callHandlingJob?.cancel()
        callHandlingJob = scope.launch {
            try {
                // Brsti intercepts & answers FIRST before forwarding to the owner
                runBrstiAnsweringSequence(context, callerTitle, appLabel)
            } catch (_: CancellationException) {
                // Handled by user choice, hangup, or remote disconnect
            } catch (e: Exception) {
                Log.w(TAG, "Call guardian dialogue error: ${e.localizedMessage}")
                setHardwareMicrophoneMuted(context, muted = true)
                escalateToOwner(
                    context = context,
                    callerLabel = callerTitle,
                    appLabel = appLabel,
                    reason = "ইনকামিং কল এসেছে ($appLabel)"
                )
            }
        }
    }

    fun letBrstiHandleCall(context: Context) {
        val st = _status.value
        if (st.phase == CallGuardianPhase.IDLE || st.phase == CallGuardianPhase.BRSTI_ANSWERING) return
        callHandlingJob?.cancel()
        callHandlingJob = scope.launch {
            try {
                runBrstiAnsweringSequence(context, st.callerLabel, st.appLabel)
            } catch (_: CancellationException) {
            } catch (e: Exception) {
                Log.w(TAG, "letBrstiHandleCall error: ${e.localizedMessage}")
                escalateToOwner(context, st.callerLabel, st.appLabel, "ইনকামিং কল এসেছে (${st.appLabel})")
            }
        }
    }

    fun answerCallManually(context: Context) {
        val st = _status.value
        if (st.phase == CallGuardianPhase.IDLE) return
        callHandlingJob?.cancel()
        runCatching { callTts?.stop() }

        scope.launch {
            acceptActiveCallIfPermitted(context, activeAnswerIntent, activeCallIsCarrierTelecom)
        }

        setSpeakerphoneEnabled(context, enabled = false)
        setHardwareMicrophoneMuted(context, muted = false)
        cancelGuardianNotification(context)

        _status.value = st.copy(
            phase = CallGuardianPhase.OWNER_TALKING,
            isHandlingCall = true,
            isOwnerMicMuted = false,
            autoHandleSecondsLeft = 0,
            escalatedUrgent = false,
            lastDecisionSummary = "আপনি নিজেই ${st.callerLabel}-এর কলটি ধরেছেন (মাইক চালু আছে)।"
        )
    }

    private suspend fun runBrstiAnsweringSequence(
        context: Context,
        callerTitle: String,
        appLabel: String
    ) {
        _status.value = _status.value.copy(
            phase = CallGuardianPhase.BRSTI_ANSWERING,
            isHandlingCall = true,
            isOwnerMicMuted = true,
            autoHandleSecondsLeft = 0,
            lastDecisionSummary = "বৃষ্টি $appLabel কলটি আগে ধরছে ($callerTitle)… আপনার মাইক মিউট আছে।"
        )
        var accepted = acceptActiveCallIfPermitted(context, activeAnswerIntent, activeCallIsCarrierTelecom)
        if (!accepted) {
            delay(800L)
            accepted = acceptActiveCallIfPermitted(context, activeAnswerIntent, activeCallIsCarrierTelecom)
        }

        if (accepted) {
            delay(650L)
            _status.value = _status.value.copy(
                phase = CallGuardianPhase.BRSTI_ANSWERING,
                isHandlingCall = true,
                isOwnerMicMuted = true,
                lastDecisionSummary = "বৃষ্টি কলার ($callerTitle)-এর সাথে কথা বলছে… আপনার মাইক অফ আছে।"
            )

            val greeting = "হ্যালো, আমি বৃষ্টি বলছি! $ownerName এখন ব্যস্ত আছেন, তাই আমি কলটি রিসিভ করেছি। আমি এখন আপনার কলটি $ownerName-এর কাছে পাঠিয়ে দিচ্ছি, দয়া করে একটু অপেক্ষা করুন।"
            speakBrstiGreetingCleanlyIntoCall(context, greeting)

            if (_status.value.phase == CallGuardianPhase.BRSTI_ANSWERING) {
                escalateToOwner(
                    context = context,
                    callerLabel = callerTitle,
                    appLabel = appLabel,
                    reason = "বৃষ্টি কথা বলেছে — এখন কল আপনার কাছে! কথা বলতে রিসিভ করুন অথবা কেটে দিন।"
                )
            }
        } else {
            escalateToOwner(
                context = context,
                callerLabel = callerTitle,
                appLabel = appLabel,
                reason = "ইনকামিং কল এসেছে ($appLabel) — এখান থেকেই রিসিভ বা কেটে দিন!"
            )
        }
    }

    /**
     * Called when caller speech transcript contains urgent intent or the Admin's escalation phrase.
     */
    fun evaluateCallerSpeechDuringCall(context: Context, callerSpeech: String) {
        val st = _status.value
        if (!st.isHandlingCall) return
        if (isUrgentCallerTranscript(callerSpeech, st.escalatePhrase)) {
            escalateToOwner(
                context = context,
                callerLabel = st.callerLabel,
                appLabel = st.appLabel,
                reason = "কলার বলেছে: \"$callerSpeech\""
            )
        } else if (st.autoRejectEnabled) {
            _status.value = st.copy(
                lastDecisionSummary = "দরকারি মনে না হওয়ায় বৃষ্টি কলটি কেটে দিয়েছে।"
            )
            hangUpOrDeclineActiveCall(context)
        }
    }

    fun isUrgentCallerTranscript(callerSpeech: String, customEscalatePhrase: String): Boolean {
        val lower = callerSpeech.lowercase()
        val phrase = customEscalatePhrase.trim().lowercase()
        return (phrase.isNotEmpty() && lower.contains(phrase)) ||
            lower.contains("কথা বলতে চাই") ||
            lower.contains("ওর সাথে কথা") ||
            lower.contains("জরুরি") ||
            lower.contains("দরকার") ||
            lower.contains("urgent") ||
            lower.contains("important")
    }

    fun escalateToOwner(
        context: Context,
        callerLabel: String,
        appLabel: String,
        reason: String
    ) {
        // Keep owner's hardware mic MUTED until owner explicitly taps "আমি কথা বলব"!
        setHardwareMicrophoneMuted(context, muted = true)
        _status.value = _status.value.copy(
            phase = CallGuardianPhase.FORWARDED_TO_OWNER,
            isHandlingCall = true,
            isOwnerMicMuted = true,
            callerLabel = callerLabel.ifBlank { _status.value.callerLabel },
            appLabel = appLabel.ifBlank { _status.value.appLabel },
            escalatedUrgent = true,
            lastDecisionSummary = reason
        )
        postUrgentCallNotification(context, callerLabel, appLabel, reason)
    }

    /**
     * Owner accepts the forwarded call -> unmute hardware mic so owner can speak freely,
     * keeping "কল কেটে দিন" active in Floating Overlay & VoiceStageScreen.
     */
    fun acceptForwardedCall(context: Context) {
        val st = _status.value
        if (st.phase == CallGuardianPhase.IDLE) return
        callHandlingJob?.cancel()
        runCatching { callTts?.stop() }

        // Ensure call is answered if it hadn't connected before user tapped Accept
        scope.launch {
            if (st.phase == CallGuardianPhase.FORWARDED_TO_OWNER) {
                acceptActiveCallIfPermitted(context, activeAnswerIntent, activeCallIsCarrierTelecom)
            }
        }

        // Unmute owner's hardware microphone & switch speakerphone off for private/normal handoff
        setSpeakerphoneEnabled(context, enabled = false)
        setHardwareMicrophoneMuted(context, muted = false)
        cancelGuardianNotification(context)

        _status.value = st.copy(
            phase = CallGuardianPhase.OWNER_TALKING,
            isHandlingCall = true,
            isOwnerMicMuted = false,
            escalatedUrgent = false,
            lastDecisionSummary = "${st.callerLabel}-এর সাথে আপনি কথা বলছেন (মন না চাইলে নিচে 'কল কেটে দিন' চাপুন)।"
        )
    }

    @SuppressLint("MissingPermission")
    fun hangUpOrDeclineActiveCall(context: Context): Boolean {
        callHandlingJob?.cancel()
        runCatching { callTts?.stop() }
        var acted = false
        activeDeclineIntent?.let { pi ->
            runCatching {
                pi.send()
                acted = true
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            @Suppress("DEPRECATION")
            if (tm?.endCall() == true) {
                acted = true
            }
        }

        val accessibility = BrstiAccessibilityService.instance
        if (accessibility != null) {
            scope.launch {
                accessibility.endActiveAppCall()
            }
            acted = true
        }

        resetAudioAndStateAfterCall(
            context = context,
            summary = if (acted) "কলটি কেটে দেওয়া হয়েছে।" else "কল শেষ হয়েছে।"
        )
        return acted
    }

    fun onCallEndedRemotely(context: Context) {
        if (_status.value.phase == CallGuardianPhase.IDLE) return
        callHandlingJob?.cancel()
        runCatching { callTts?.stop() }
        resetAudioAndStateAfterCall(
            context = context,
            summary = "কলটি শেষ হয়েছে।"
        )
    }

    private fun resetAudioAndStateAfterCall(context: Context, summary: String) {
        setSpeakerphoneEnabled(context, enabled = false)
        setHardwareMicrophoneMuted(context, muted = false)
        cancelGuardianNotification(context)

        activeAnswerIntent = null
        activeDeclineIntent = null
        activeCallIsCarrierTelecom = false

        _status.value = _status.value.copy(
            phase = CallGuardianPhase.IDLE,
            isHandlingCall = false,
            isOwnerMicMuted = false,
            escalatedUrgent = false,
            lastDecisionSummary = summary
        )

        if (pausedBrstiForCall) {
            pausedBrstiForCall = false
            BrstiVoiceService.resumeAfterCallGuardianIfPermitted(context)
        }
    }

    fun dismissGuardianBanner(context: Context? = null) {
        if (context != null) {
            setHardwareMicrophoneMuted(context, muted = false)
            setSpeakerphoneEnabled(context, enabled = false)
            cancelGuardianNotification(context)
        }
        _status.value = _status.value.copy(
            phase = CallGuardianPhase.IDLE,
            isHandlingCall = false,
            isOwnerMicMuted = false,
            escalatedUrgent = false
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun acceptActiveCallIfPermitted(
        context: Context,
        answerIntent: PendingIntent?,
        isCarrierTelecom: Boolean
    ): Boolean {
        if (!isCarrierTelecom && answerIntent != null) {
            val sent = runCatching {
                answerIntent.send()
                true
            }.getOrDefault(false)
            if (sent) return true
        }
        if (isCarrierTelecom && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            val answeredCarrier = runCatching {
                @Suppress("DEPRECATION")
                tm?.acceptRingingCall()
                true
            }.getOrDefault(false)
            if (answeredCarrier) return true
        }

        // Cross-app fallback via Accessibility (WhatsApp, Messenger, Imo, Telegram, Viber, Dialer)
        val accessibility = BrstiAccessibilityService.instance
        if (accessibility != null && accessibility.answerActiveAppCall()) {
            return true
        }
        return false
    }

    /**
     * Plays BRSTI's sweet Pooja voice into the active call via speakerphone.
     * Unmutes hardware mic ONLY while BRSTI's synthesized audio plays, then IMMEDIATELY
     * re-mutes `isMicrophoneMute = true` so owner's voice never enters the call!
     */
    private suspend fun speakBrstiGreetingCleanlyIntoCall(context: Context, message: String) {
        setSpeakerphoneEnabled(context, enabled = true)
        val synthRes = VoiceMessageSender.synthesizeVoiceNoteWav(
            context = context,
            spokenText = message,
            pitchMultiplier = voicePitch,
            speedMultiplier = voiceSpeed
        )
        val artifact = synthRes.getOrNull()
        if (artifact != null && artifact.wavFile.exists()) {
            try {
                // Allow caller to hear BRSTI cleanly via speaker -> device mic coupling
                setHardwareMicrophoneMuted(context, muted = false)
                _status.value = _status.value.copy(isOwnerMicMuted = false)
                VoiceMessageSender.playVoiceFileLoudlyForRecording(
                    context = context,
                    wavFile = artifact.wavFile,
                    shouldAbort = { _status.value.phase != CallGuardianPhase.BRSTI_ANSWERING }
                )
            } finally {
                // Immediately slam owner mic shut right after BRSTI finishes speaking
                setHardwareMicrophoneMuted(context, muted = true)
                _status.value = _status.value.copy(isOwnerMicMuted = true)
            }
        } else {
            // Fallback to direct TextToSpeech if WAV synthesis fails
            try {
                setHardwareMicrophoneMuted(context, muted = false)
                speakGreetingOnCallFallback(context, message)
                delay(4800L)
            } finally {
                setHardwareMicrophoneMuted(context, muted = true)
                _status.value = _status.value.copy(isOwnerMicMuted = true)
            }
        }
    }

    private fun setHardwareMicrophoneMuted(context: Context, muted: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            am.isMicrophoneMute = muted
        }.onFailure {
            Log.w(TAG, "Failed toggling isMicrophoneMute=$muted: ${it.localizedMessage}")
        }
    }

    private fun setSpeakerphoneEnabled(context: Context, enabled: Boolean) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = enabled
        }
    }

    private fun speakGreetingOnCallFallback(context: Context, message: String) {
        mainHandler.post {
            val pitch = voicePitch.coerceIn(1.24f, 1.65f)
            val existing = callTts
            if (existing != null) {
                runCatching {
                    FallbackVoicePipeline.applyBestFemaleVoice(
                        engine = existing,
                        languageCode = "bn",
                        desiredPitch = pitch,
                        fallbackPitchWhenUnconfirmed = maxOf(pitch, 1.44f).coerceAtMost(1.65f),
                        speechRate = 1.02f
                    )
                    existing.speak(message, TextToSpeech.QUEUE_FLUSH, null, "call_guardian_greet")
                }
                return@post
            }
            callTts = FallbackVoicePipeline.createPreferredFemaleTts(context.applicationContext) { engine ->
                if (engine != null) {
                    callTts = engine
                    FallbackVoicePipeline.applyBestFemaleVoice(
                        engine = engine,
                        languageCode = "bn",
                        desiredPitch = pitch,
                        fallbackPitchWhenUnconfirmed = maxOf(pitch, 1.44f).coerceAtMost(1.65f),
                        speechRate = 1.02f
                    )
                    engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "call_guardian_greet")
                }
            }
        }
    }

    private fun cancelGuardianNotification(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(GUARDIAN_NOTIF_ID)
        }
    }

    private fun postUrgentCallNotification(
        context: Context,
        callerLabel: String,
        appLabel: String,
        reason: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val ch = NotificationChannel(
                GUARDIAN_CHANNEL_ID,
                "Brsti জরুরি কল ফরওয়ার্ড অ্যালার্ট",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 200, 350, 200, 450)
                setSound(
                    ringUri,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
            nm.createNotificationChannel(ch)
        }

        val openIntent = PendingIntent.getActivity(
            context,
            49,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val acceptPending = PendingIntent.getBroadcast(
            context,
            51,
            Intent(context, BrstiCallActionReceiver::class.java).apply { action = ACTION_ACCEPT_FORWARDED_CALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val hangupPending = PendingIntent.getBroadcast(
            context,
            52,
            Intent(context, BrstiCallActionReceiver::class.java).apply { action = ACTION_HANGUP_SCREENED_CALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = NotificationCompat.Builder(context, GUARDIAN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("কল আপনার কাছে • $callerLabel ($appLabel)")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_call, "আমি কথা বলব", acceptPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "কল কেটে দিন", hangupPending)
            .build()

        runCatching { nm.notify(GUARDIAN_NOTIF_ID, notif) }
    }
}
