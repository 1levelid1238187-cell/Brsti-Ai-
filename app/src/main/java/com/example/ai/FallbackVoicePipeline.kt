package com.example.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.BrstiSettings
import com.example.data.local.MemoryPreferenceEntity
import com.example.device.DeviceActionExecutor
import com.example.device.OfflineCommandRouter
import com.example.ui.state.AssistantMood
import com.example.ui.state.ConnectionStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive as coroutineIsActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.sqrt

private const val TAG = "FallbackVoicePipeline"
private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
private const val VAD_SAMPLE_RATE = 16000
private const val VAD_FRAME_SAMPLES = 640 // 40ms @ 16kHz
private const val VAD_FRAME_BYTES = VAD_FRAME_SAMPLES * 2
private const val VAD_PRE_ROLL_FRAMES = 12 // ~480ms pre-roll
private const val VAD_SILENCE_STOP_MS = 560L
private const val VAD_MIN_SPEECH_MS = 240L
private const val VAD_MAX_SPEECH_MS = 18_000L
private const val VAD_POST_TTS_COOLDOWN_MS = 200L

/**
 * Turn-based 24/7 Bengali voice + camera pipeline using:
 * Primary: Direct AudioRecord Adaptive VAD -> WAV (audio/wav) -> Firebase AI (gemini-3.8-flash + Tools + Camera) -> Female Bengali TTS.
 * Secondary: Android SpeechRecognizer (bn-BD) fallback if AudioRecord hardware fails or App Check blocks cloud inference (preserving local offline tools).
 */
class FallbackVoicePipeline(
    private val context: Context,
    private val deviceActionExecutor: DeviceActionExecutor,
    private val onMood: (AssistantMood) -> Unit,
    private val onStatus: (ConnectionStatus) -> Unit,
    private val onUserLevel: (Float) -> Unit,
    private val onAssistantLevel: (Float) -> Unit,
    private val onInputText: (String) -> Unit,
    private val onOutputText: (String) -> Unit,
    private val onToolLabel: (String?) -> Unit,
    private val onError: (String?) -> Unit,
    private val onAbuseDetected: (String) -> Unit = {},
    private val securityStore: com.example.data.local.UserSecurityStore =
        com.example.data.local.UserSecurityStore(context.applicationContext)
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private val ttsReady = AtomicBoolean(false)
    private val isActive = AtomicBoolean(false)
    private val isSpeaking = AtomicBoolean(false)
    private val isProcessingTurn = AtomicBoolean(false)
    private val isListening = AtomicBoolean(false)

    private var vadCaptureJob: Job? = null
    private var speakWaveJob: Job? = null
    private var ttsWatchdogJob: Job? = null
    private var listenWatchdogJob: Job? = null
    private val activeUtteranceId = AtomicReference<String?>(null)
    private val activeSpeechDoneCallback = AtomicReference<(() -> Unit)?>(null)
    private var consecutiveSttErrors = 0
    private var consecutiveAudioRecordErrors = 0
    @Volatile
    private var preferSpeechRecognizerFallback = false
    @Volatile
    private var cloudAiBlockedByAppCheck = false
    private val hasSpokenAppCheckNotice = AtomicBoolean(false)
    @Volatile
    private var lastUtteranceText = ""
    @Volatile
    private var lastUtteranceTimeMs = 0L
    @Volatile
    private var selectedVoiceConfirmedFemale = false

    private var currentSettings: BrstiSettings = BrstiSettings()
    private var currentMemories: List<MemoryPreferenceEntity> = emptyList()
    private val conversationHistory = mutableListOf<Content>()
    private val restHistory = mutableListOf<Pair<Boolean, String>>()

    @Volatile
    private var latestCameraFrameJpeg: ByteArray? = null
    @Volatile
    private var latestScreenFrameJpeg: ByteArray? = null
    @Volatile
    private var isScreenShareActive: Boolean = false

    private fun createGenerativeModel(): com.google.firebase.ai.GenerativeModel {
        val activeModel = SharedGeminiRuntime.getSelectedModel()
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = activeModel,
            tools = BrstiTools.buildAllTools(),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = SharedGeminiRuntime.thinkingLevelFor(activeModel)
                }
            },
            systemInstruction = content {
                text(
                    BrstiPersonality.buildSystemInstruction(
                        settings = currentSettings,
                        memories = currentMemories,
                        customRules = securityStore.getRulesList(),
                        secretMoodMode = securityStore.getSecretMoodMode()
                    )
                )
            }
        )
    }

    @Volatile
    private var cachedModel: com.google.firebase.ai.GenerativeModel? = null

    private fun getOrCreateModel(): com.google.firebase.ai.GenerativeModel =
        cachedModel ?: createGenerativeModel().also { cachedModel = it }

    fun start(
        settings: BrstiSettings,
        memories: List<MemoryPreferenceEntity>,
        initialPrompt: String? = null
    ) {
        currentSettings = settings
        currentMemories = memories
        cachedModel = createGenerativeModel()
        if (isActive.getAndSet(true)) return

        isSpeaking.set(false)
        isProcessingTurn.set(false)
        isListening.set(false)
        consecutiveSttErrors = 0
        consecutiveAudioRecordErrors = 0
        preferSpeechRecognizerFallback = false
        cloudAiBlockedByAppCheck = false
        hasSpokenAppCheckNotice.set(false)
        lastUtteranceText = ""
        lastUtteranceTimeMs = 0L

        onStatus(ConnectionStatus.CONNECTED)
        onMood(AssistantMood.LISTENING)
        onError(null)

        initTts {
            if (!isActive.get()) return@initTts
            if (!initialPrompt.isNullOrBlank()) {
                handleUserUtterance(initialPrompt)
            } else {
                val owner = settings.ownerName.ifBlank { "বস" }
                speakBengali("হেই $owner! আমি বৃষ্টি, এখন আমি শুনছি—যা খুশি বলো না!") {
                    scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                }
            }
        }
    }

    fun updateSettings(settings: BrstiSettings, memories: List<MemoryPreferenceEntity>) {
        val modelChanged = currentSettings.languageMode != settings.languageMode ||
            currentSettings.ownerName != settings.ownerName ||
            currentSettings.voiceProfilePreset != settings.voiceProfilePreset ||
            currentSettings.cachedAdminName != settings.cachedAdminName ||
            currentSettings.cachedAdminEmail != settings.cachedAdminEmail ||
            currentSettings.cachedAdminDevice != settings.cachedAdminDevice ||
            currentSettings.cachedAdminBio != settings.cachedAdminBio ||
            currentSettings.cachedCreatorName != settings.cachedCreatorName ||
            currentSettings.cachedCreatorBio != settings.cachedCreatorBio ||
            currentSettings.currentSpeakerIsAdmin != settings.currentSpeakerIsAdmin ||
            currentSettings.memoryConsentGranted != settings.memoryConsentGranted
        val voiceChanged = currentSettings.voiceProfilePreset != settings.voiceProfilePreset ||
            currentSettings.customVoiceEnabled != settings.customVoiceEnabled ||
            currentSettings.customVoiceAudioPath != settings.customVoiceAudioPath ||
            currentSettings.customVoicePitchMultiplier != settings.customVoicePitchMultiplier ||
            currentSettings.customVoiceSpeedMultiplier != settings.customVoiceSpeedMultiplier ||
            currentSettings.languageMode != settings.languageMode
        currentSettings = settings
        currentMemories = memories
        cloudAiBlockedByAppCheck = false
        hasSpokenAppCheckNotice.set(false)
        if (modelChanged) {
            cachedModel = createGenerativeModel()
        }
        if (voiceChanged) {
            mainHandler.post { tts?.let(::applyFemaleTtsVoice) }
        }
    }

    fun onAppCheckTokenVerified() {
        cloudAiBlockedByAppCheck = false
        hasSpokenAppCheckNotice.set(false)
        preferSpeechRecognizerFallback = false
        cachedModel = createGenerativeModel()
        onError(null)
    }

    fun updateCameraFrame(jpegBytes: ByteArray) {
        latestCameraFrameJpeg = jpegBytes
    }

    fun clearCameraFrame() {
        latestCameraFrameJpeg = null
    }

    fun updateScreenFrame(jpegBytes: ByteArray) {
        latestScreenFrameJpeg = jpegBytes
        isScreenShareActive = true
    }

    fun setScreenShareActive(active: Boolean) {
        isScreenShareActive = active
        if (!active) latestScreenFrameJpeg = null
    }

    fun clearScreenFrame() {
        isScreenShareActive = false
        latestScreenFrameJpeg = null
    }

    fun submitTextPrompt(text: String) {
        if (!isActive.get()) return
        if (isSpeaking.get()) {
            com.example.voice.CustomVoiceAudioProcessor.stopPlayback()
            GroqElevenLabsRuntime.stopPlayback()
            mainHandler.post { runCatching { tts?.stop() } }
            finishSpeechAndContinue(activeUtteranceId.get())
        }
        onInputText(text)
        handleUserUtterance(text)
    }

    fun submitContextNote(note: String) {
        if (!isActive.get() || note.isBlank()) return
        if (isProcessingTurn.get() || isSpeaking.get()) return
        handleUserUtterance(note)
    }

    fun stop() {
        isActive.set(false)
        isSpeaking.set(false)
        isProcessingTurn.set(false)
        isListening.set(false)
        vadCaptureJob?.cancel()
        vadCaptureJob = null
        speakWaveJob?.cancel()
        speakWaveJob = null
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = null
        listenWatchdogJob?.cancel()
        listenWatchdogJob = null
        activeUtteranceId.set(null)
        activeSpeechDoneCallback.set(null)
        com.example.voice.CustomVoiceAudioProcessor.stopPlayback()
        GroqElevenLabsRuntime.stopPlayback()

        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            runCatching { tts?.stop() }
            runCatching { tts?.shutdown() }
            tts = null
            ttsReady.set(false)
        }
        onUserLevel(0f)
        onAssistantLevel(0f)
    }

    private fun initTts(onReady: () -> Unit) {
        mainHandler.post {
            if (tts != null && ttsReady.get()) {
                applyFemaleTtsVoice(tts!!)
                onReady()
                return@post
            }

            val hasGoogleTts = runCatching {
                context.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
                true
            }.getOrDefault(false)

            fun createSystemFallbackTts() {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        tts?.let(::applyFemaleTtsVoice)
                        ttsReady.set(true)
                    } else {
                        Log.w(TAG, "System fallback TextToSpeech init failed with status=$status")
                    }
                    onReady()
                }
            }

            if (hasGoogleTts) {
                tts = TextToSpeech(
                    context.applicationContext,
                    { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            tts?.let(::applyFemaleTtsVoice)
                            ttsReady.set(true)
                            onReady()
                        } else {
                            Log.w(TAG, "Google TTS failed ($status); falling back to default engine")
                            runCatching { tts?.shutdown() }
                            createSystemFallbackTts()
                        }
                    },
                    GOOGLE_TTS_PACKAGE
                )
            } else {
                createSystemFallbackTts()
            }
        }
    }

    private fun applyFemaleTtsVoice(engine: TextToSpeech) {
        val useModulated = currentSettings.shouldUseModulatedVoice()
        val desiredPitch = if (useModulated) {
            currentSettings.effectiveVoicePitch().coerceAtLeast(1.18f)
        } else {
            1.28f
        }
        val speed = if (useModulated) {
            currentSettings.effectiveVoiceSpeed()
        } else {
            1.04f
        }
        selectedVoiceConfirmedFemale = applyBestFemaleVoice(
            engine = engine,
            languageCode = "bn",
            desiredPitch = desiredPitch,
            fallbackPitchWhenUnconfirmed = maxOf(desiredPitch, 1.44f).coerceAtMost(1.65f),
            speechRate = speed
        )
    }

    private fun isNetworkAvailableNow(): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun scheduleListenNext(delayMs: Long = 260L) {
        if (!isActive.get()) return
        mainHandler.postDelayed({
            if (isActive.get() && !isSpeaking.get() && !isProcessingTurn.get() && !isListening.get()) {
                val offlineSttReady = !isNetworkAvailableNow() && SpeechRecognizer.isRecognitionAvailable(context)
                if (preferSpeechRecognizerFallback || offlineSttReady) {
                    startSpeechListening()
                } else {
                    startDirectAudioVadListening()
                }
            }
        }, delayMs)
    }

    @SuppressLint("MissingPermission")
    private fun startDirectAudioVadListening() {
        if (!isActive.get() || isSpeaking.get() || isProcessingTurn.get()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onError("মাইক্রোফোন পারমিশন নেই! দয়া করে মাইক্রোফোন অনুমতি দিন।")
            return
        }

        vadCaptureJob?.cancel()
        isListening.set(true)
        onMood(AssistantMood.LISTENING)
        onStatus(ConnectionStatus.CONNECTED)

        vadCaptureJob = scope.launch {
            var recorder: AudioRecord? = null
            var aec: AcousticEchoCanceler? = null
            var ns: NoiseSuppressor? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    VAD_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(VAD_FRAME_BYTES * 4)
                val bufSize = maxOf(minBuf * 2, VAD_FRAME_BYTES * 8)

                recorder = listOf(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    MediaRecorder.AudioSource.MIC
                ).firstNotNullOfOrNull { src ->
                    runCatching {
                        AudioRecord(
                            src,
                            VAD_SAMPLE_RATE,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufSize
                        ).also { r ->
                            if (r.state != AudioRecord.STATE_INITIALIZED) {
                                r.release()
                                throw IllegalStateException("AudioRecord not initialized for source=$src")
                            }
                        }
                    }.getOrNull()
                }

                if (recorder == null) {
                    throw IllegalStateException("Microphone AudioRecord unavailable")
                }

                if (AcousticEchoCanceler.isAvailable()) {
                    aec = runCatching {
                        AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                    }.getOrNull()
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = runCatching {
                        NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                    }.getOrNull()
                }

                recorder.startRecording()
                consecutiveAudioRecordErrors = 0

                val shortBuf = ShortArray(VAD_FRAME_SAMPLES)
                val preRoll = ArrayDeque<ByteArray>(VAD_PRE_ROLL_FRAMES + 2)
                var pcmCapture: ByteArrayOutputStream? = null

                var noiseFloor = 0.012f
                var calibrationFrames = 0
                var speechStarted = false
                var hotFrames = 0
                var speechStartMs = 0L
                var lastVoiceMs = 0L

                while (coroutineIsActive && this@FallbackVoicePipeline.isActive.get() && !isSpeaking.get() && !isProcessingTurn.get()) {
                    if (com.example.voice.VoiceMessageSender.isPlayingVoiceNote) {
                        preRoll.clear()
                        speechStarted = false
                        pcmCapture = null
                        delay(75L)
                        continue
                    }
                    val read = recorder.read(shortBuf, 0, VAD_FRAME_SAMPLES)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_BAD_VALUE) {
                            throw IllegalStateException("AudioRecord read error=$read")
                        }
                        delay(20L)
                        continue
                    }

                    var sumSq = 0.0
                    val frameBytes = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val s = shortBuf[i].toInt()
                        sumSq += s.toDouble() * s.toDouble()
                        frameBytes[i * 2] = (s and 0xFF).toByte()
                        frameBytes[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    val rms = (sqrt(sumSq / read) / 32768.0).toFloat()
                    val now = System.currentTimeMillis()

                    if (!speechStarted) {
                        if (calibrationFrames < 5) {
                            noiseFloor = if (calibrationFrames == 0) {
                                rms.coerceIn(0.005f, 0.055f)
                            } else {
                                ((noiseFloor * 0.65f) + (rms * 0.35f)).coerceIn(0.004f, 0.055f)
                            }
                            calibrationFrames++
                        } else {
                            noiseFloor = ((noiseFloor * 0.94f) + (rms * 0.06f)).coerceIn(0.004f, 0.055f)
                        }
                    }

                    val visualLevel = ((rms - noiseFloor).coerceAtLeast(0f) * 9.5f).coerceIn(0f, 1f)
                    onUserLevel(visualLevel)

                    // Responsive VAD thresholds calibrated for Bengali speech onset without fan noise false triggers
                    val startThreshold = maxOf(0.022f, noiseFloor * 2.4f)
                    val keepThreshold = maxOf(0.013f, noiseFloor * 1.45f)

                    if (!speechStarted) {
                        if (preRoll.size >= VAD_PRE_ROLL_FRAMES) {
                            preRoll.removeFirst()
                        }
                        preRoll.addLast(frameBytes)

                        if (rms >= startThreshold) {
                            hotFrames++
                            if (hotFrames >= 2 || rms >= startThreshold * 1.65f) {
                                speechStarted = true
                                speechStartMs = now
                                lastVoiceMs = now
                                pcmCapture = ByteArrayOutputStream(VAD_SAMPLE_RATE * 4)
                                preRoll.forEach { pcmCapture.write(it) }
                                preRoll.clear()
                            }
                        } else {
                            hotFrames = 0
                        }
                    } else {
                        pcmCapture?.write(frameBytes)
                        if (rms >= keepThreshold) {
                            lastVoiceMs = now
                        }
                        val speechDuration = now - speechStartMs
                        val silenceGap = now - lastVoiceMs
                        if (silenceGap >= VAD_SILENCE_STOP_MS || speechDuration >= VAD_MAX_SPEECH_MS) {
                            val rawPcm = pcmCapture?.toByteArray() ?: ByteArray(0)
                            pcmCapture = null
                            speechStarted = false
                            hotFrames = 0
                            onUserLevel(0f)

                            if (speechDuration >= VAD_MIN_SPEECH_MS && rawPcm.size >= VAD_FRAME_BYTES * 4) {
                                val normalizedPcm = normalizePcmForAsr(rawPcm)
                                val wavBytes = buildWavBytes(normalizedPcm, VAD_SAMPLE_RATE)
                                isListening.set(false)
                                handleUserAudio(wavBytes)
                                return@launch
                            } else {
                                // Brief transient tap/noise: keep listening smoothly without interruption
                                if (this@FallbackVoicePipeline.isActive.get()) {
                                    onInputText("")
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Direct AudioRecord VAD capture failed: ${e.localizedMessage}")
                consecutiveAudioRecordErrors++
                isListening.set(false)
                onUserLevel(0f)
                if (this@FallbackVoicePipeline.isActive.get() && !isSpeaking.get() && !isProcessingTurn.get()) {
                    if (consecutiveAudioRecordErrors >= 2 && SpeechRecognizer.isRecognitionAvailable(context)) {
                        preferSpeechRecognizerFallback = true
                        scheduleListenNext(320L)
                    } else {
                        scheduleListenNext(450L)
                    }
                }
            } finally {
                isListening.set(false)
                onUserLevel(0f)
                runCatching { aec?.release() }
                runCatching { ns?.release() }
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }
    }

    private fun startSpeechListening() {
        if (!isActive.get() || isSpeaking.get() || isProcessingTurn.get()) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("মাইক্রোফোন বা ভয়েস সার্ভিসে সমস্যা হচ্ছে। মাইক মিউট করে আবার চালু করুন।")
            return
        }

        mainHandler.post {
            if (!isActive.get() || isSpeaking.get() || isProcessingTurn.get()) return@post
            isListening.set(true)
            runCatching { speechRecognizer?.destroy() }
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            speechRecognizer = recognizer

            listenWatchdogJob?.cancel()
            listenWatchdogJob = scope.launch {
                delay(22_000L)
                if (isActive.get() && isListening.get() && !isProcessingTurn.get() && !isSpeaking.get()) {
                    Log.d(TAG, "SpeechRecognizer watchdog resetting silent session")
                    isListening.set(false)
                    mainHandler.post { runCatching { speechRecognizer?.cancel() } }
                    scheduleListenNext(320L)
                }
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    onMood(AssistantMood.LISTENING)
                    onStatus(ConnectionStatus.CONNECTED)
                }

                override fun onBeginningOfSpeech() {
                    consecutiveSttErrors = 0
                    onUserLevel(0.45f)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val level = ((rmsdB + 2f) / 10f).coerceIn(0f, 1f)
                    onUserLevel(level)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    onUserLevel(0f)
                }

                override fun onError(error: Int) {
                    isListening.set(false)
                    listenWatchdogJob?.cancel()
                    onUserLevel(0f)
                    runCatching { speechRecognizer?.destroy() }
                    speechRecognizer = null
                    if (!isActive.get() || isSpeaking.get() || isProcessingTurn.get()) return
                    consecutiveSttErrors++
                    val retryDelay = when {
                        consecutiveSttErrors >= 8 -> 2200L
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            error == SpeechRecognizer.ERROR_CLIENT -> 650L
                        error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 220L
                        else -> (450L + (consecutiveSttErrors.coerceAtMost(4) * 180L))
                    }
                    scheduleListenNext(retryDelay)
                }

                override fun onResults(results: Bundle?) {
                    isListening.set(false)
                    listenWatchdogJob?.cancel()
                    onUserLevel(0f)
                    consecutiveSttErrors = 0
                    val matches = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
                        .orEmpty()
                    val text = matches.firstOrNull { candidate ->
                        val lower = candidate.lowercase()
                        listOf(
                            "হোম", "পেস্ট", "টেক্সট", "ট্যাক্স", "টাইপ", "স্ক্রল",
                            "মিসকল", "হোয়াটসঅ্যাপ", "মেসেজ", "এসএমএস", "খোলো",
                            "বৃষ্টি", "ব্যাক", "রিসেন্ট", "ক্লিক"
                        ).any { lower.contains(it) }
                    } ?: matches.firstOrNull().orEmpty()

                    if (text.isNotBlank()) {
                        onInputText(text)
                        handleUserUtterance(text)
                    } else {
                        scheduleListenNext(220L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        onInputText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val localeTag = "bn-BD"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 900L)
            }
            runCatching { recognizer.startListening(intent) }
                .onFailure {
                    isListening.set(false)
                    listenWatchdogJob?.cancel()
                    scheduleListenNext(900L)
                }
        }
    }

    private fun handleUserAudio(wavBytes: ByteArray) {
        if (!isActive.get()) return
        val voiceProfile = currentSettings.ownerVoiceProfile
        if (currentSettings.effectiveVoiceVerifyEnabled &&
            voiceProfile != null &&
            voiceProfile.isEnrolled &&
            wavBytes.size > 44 + 1600
        ) {
            val pcmBytes = wavBytes.copyOfRange(44, wavBytes.size)
            val verifyRes = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(pcmBytes, voiceProfile)
            if (!verifyRes.matched) {
                Log.i(TAG, "Voice Guardian rejected non-owner/bystander voice: ${verifyRes.reason}")
                onInputText("")
                onError(null)
                onMood(AssistantMood.LISTENING)
                scheduleListenNext(180L)
                return
            }
        }
        if (!isNetworkAvailableNow()) {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                preferSpeechRecognizerFallback = true
                onOutputText("অফলাইনে আছি, কমান্ড বলুন...")
            }
            scheduleListenNext(180L)
            return
        }
        val useSharedRest = SharedGeminiRuntime.isActive()
        val useGroq = GroqElevenLabsRuntime.isGroqActive()
        if (cloudAiBlockedByAppCheck && !useSharedRest && !useGroq) {
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                preferSpeechRecognizerFallback = true
            }
            scheduleListenNext(260L)
            return
        }
        if (isProcessingTurn.getAndSet(true)) return

        isListening.set(false)
        listenWatchdogJob?.cancel()
        onMood(AssistantMood.THINKING)

        scope.launch {
            try {
                val useScreen = isScreenShareActive && latestScreenFrameJpeg != null
                val frameJpeg = if (useScreen) latestScreenFrameJpeg else latestCameraFrameJpeg
                val frameBitmap = frameJpeg?.let { bytes ->
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }

                // 1) Groq Whisper STT -> Local / Groq Chat Completions + Tools (when Groq active)
                if (useGroq) {
                    val transcript = withTimeout(25_000L) {
                        GroqElevenLabsRuntime.transcribeAudioWav(wavBytes)
                    }.getOrNull().orEmpty().trim()

                    if (transcript.isBlank()) {
                        onInputText("")
                        isProcessingTurn.set(false)
                        scheduleListenNext(240L)
                        return@launch
                    }
                    onInputText(transcript)

                    if (!currentSettings.currentSpeakerIsAdmin) {
                        AbuseDetector.detectAbuseReason(transcript)?.let { reason ->
                            isProcessingTurn.set(false)
                            onAbuseDetected(reason)
                            return@launch
                        }
                    }

                    val localHandled = runCatching { tryExecuteResilientLocalCommand(transcript) }.getOrNull()
                    if (localHandled != null) {
                        isProcessingTurn.set(false)
                        onOutputText(localHandled)
                        onError(null)
                        speakBengali(localHandled) {
                            scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                        }
                        return@launch
                    }

                    val sysInstruction = BrstiPersonality.buildSystemInstruction(
                        settings = currentSettings,
                        memories = currentMemories,
                        customRules = securityStore.getRulesList(),
                        secretMoodMode = securityStore.getSecretMoodMode()
                    )
                    val groqHistory = restHistory.takeLast(14).map { (isUser, msg) ->
                        ChatTurnMessage(role = if (isUser) "user" else "assistant", text = msg)
                    }
                    val attachedImgs = if (frameBitmap != null) {
                        listOf(GroqElevenLabsRuntime.encodeBitmapToJpegBase64(frameBitmap, 80))
                    } else {
                        emptyList()
                    }
                    val promptText = if (useScreen && frameBitmap != null) {
                        "[লাইভ স্ক্রিন শেয়ার চালু: সাথে থাকা ছবিটি বসের ফোনের বর্তমান স্ক্রিন]\n$transcript"
                    } else {
                        transcript
                    }
                    val groqReply = withTimeout(55_000L) {
                        GroqElevenLabsRuntime.generateChatWithTools(
                            systemInstruction = sysInstruction,
                            historyMessages = groqHistory,
                            userPromptText = promptText,
                            attachedImagesBase64 = attachedImgs,
                            toolsJson = BrstiTools.buildAllOpenAiToolsJson(),
                            deviceActionExecutor = deviceActionExecutor
                        )
                    }.getOrThrow()

                    val cleanGroqReply = SpeechSanitizer.sanitizeReply(groqReply, currentSettings.ownerName)
                        .ifBlank { "আচ্ছা ${currentSettings.ownerName.ifBlank { "বস" }}, কাজটা হয়ে গেছে! আর কিছু লাগবে?" }

                    restHistory.add(true to transcript)
                    restHistory.add(false to cleanGroqReply)
                    while (restHistory.size > 40) restHistory.removeAt(0)

                    onOutputText(cleanGroqReply)
                    onError(null)
                    isProcessingTurn.set(false)
                    speakBengali(cleanGroqReply) {
                        scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                    }
                    return@launch
                }

                val visualInstruction = when {
                    useScreen && frameBitmap != null ->
                        "বস এখন লাইভ স্ক্রিন শেয়ার চালু রেখে এই অডিওতে কথা বলেছেন—সাথে থাকা ছবিটি বসের ফোনের বর্তমান স্ক্রিন! স্ক্রিনে যা দেখা যাচ্ছে বা লেখা আছে তা ভালো করে দেখে বসের প্রশ্ন বা নির্দেশের মিষ্টি ও সঠিক বাংলা উত্তর দাও (ফোনের কাজের নির্দেশ যেমন স্ক্রল/ক্লিক/অ্যাপ খোলা/পেস্ট দিলে যথাযথ টুল কল করো)। "
                    frameBitmap != null ->
                        "বস লাইভ ক্যামেরা চালু রেখে এই অডিওতে কথা বলেছেন—সাথে থাকা ছবিটি দেখে মিষ্টি বাংলায় উত্তর দাও (ফোনের কাজের নির্দেশ দিলে যথাযথ টুল কল করো)। "
                    else ->
                        "বস এই অডিওতে কথা বলেছেন। মন দিয়ে শুনে বসের প্রশ্ন, গল্প বা নির্দেশ বোঝো এবং শুধু বাংলায় মিষ্টি মেয়ের মতো সম্পূর্ণ উত্তর দাও (অ্যাপ খোলা, স্ক্রল ডাউন, ক্লিক, কল বা 'উনাকে/কাউকে ভয়েস মেসেজ পাঠাও বলো ...' নির্দেশ দিলে সাথে সাথে তোমার মিষ্টি কণ্ঠে sendVoiceMessage বা যথাযথ টুল কল করো)। "
                }
                val abuseGuardNote = if (!currentSettings.currentSpeakerIsAdmin) {
                    " যদি ইউজার অডিওতে তোমাকে উদ্দেশ্য করে অশ্লীল গালি, নোংরা গালিগালাজ বা চরম অপমানজনক খারাপ ভাষা বলে, তবে কোনো টুল কল না করে শুধুমাত্র [ABUSE_DETECTED] উত্তর দাও।"
                } else {
                    ""
                }
                val fullAudioPrompt = visualInstruction +
                    "যদি অডিওতে স্পষ্ট কোনো মানুষের কথা না থাকে (শুধু নীরবতা, ফ্যানের শব্দ বা হালকা ব্যাকগ্রাউন্ড আওয়াজ থাকে), তাহলে শুধুমাত্র [SILENCE] উত্তর দাও।" +
                    abuseGuardNote

                val executedTools = mutableListOf<String>()
                val rawReply = if (SharedGeminiRuntime.isActive()) {
                    val sysInstruction = BrstiPersonality.buildSystemInstruction(
                        settings = currentSettings,
                        memories = currentMemories,
                        customRules = securityStore.getRulesList(),
                        secretMoodMode = securityStore.getSecretMoodMode()
                    )
                    val restContents = restHistory.takeLast(30).map { (isUser, msg) ->
                        SharedGeminiRuntime.contentObj(
                            role = if (isUser) "user" else "model",
                            parts = listOf(SharedGeminiRuntime.textPart(msg))
                        )
                    }
                    val userParts = buildList {
                        if (frameBitmap != null) {
                            add(
                                SharedGeminiRuntime.inlinePart(
                                    "image/jpeg",
                                    SharedGeminiRuntime.encodeBitmapToJpegBase64(frameBitmap, 82)
                                )
                            )
                        }
                        add(
                            SharedGeminiRuntime.inlinePart(
                                "audio/wav",
                                SharedGeminiRuntime.encodeBytesBase64(wavBytes)
                            )
                        )
                        add(SharedGeminiRuntime.textPart(fullAudioPrompt))
                    }
                    val resText = withTimeout(60_000L) {
                        SharedGeminiRuntime.generateChatWithTools(
                            systemInstruction = sysInstruction,
                            contents = restContents + SharedGeminiRuntime.contentObj("user", userParts),
                            tools = BrstiTools.buildAllRestToolsJson(),
                            deviceActionExecutor = deviceActionExecutor,
                            onToolExecuted = { toolName ->
                                executedTools.add(toolName)
                                onToolLabel(toolName)
                            }
                        )
                    }.getOrThrow()
                    onToolLabel(null)
                    resText.trim()
                } else {
                    val chat = getOrCreateModel().startChat(history = conversationHistory.takeLast(40))
                    val userMessage = content("user") {
                        if (frameBitmap != null) image(frameBitmap)
                        part(InlineDataPart(wavBytes, "audio/wav"))
                        text(fullAudioPrompt)
                    }

                    var response = withTimeout(55_000L) {
                        chat.sendMessage(userMessage)
                    }

                    var toolRound = 0
                    while (response.functionCalls.isNotEmpty() && toolRound < 4) {
                        toolRound++
                        val fnResponses = response.functionCalls.map { call: FunctionCallPart ->
                            executedTools.add(call.name)
                            onToolLabel(call.name)
                            val resultJson = runCatching {
                                deviceActionExecutor.execute(call.name, call.args)
                            }.getOrElse { err ->
                                buildJsonObject {
                                    put("success", JsonPrimitive(false))
                                    put("error", JsonPrimitive(err.localizedMessage ?: "Tool failed"))
                                }
                            }
                            FunctionResponsePart(call.name, resultJson, call.id)
                        }
                        onToolLabel(null)
                        response = withTimeout(55_000L) {
                            chat.sendMessage(content("function") { fnResponses.forEach { part(it) } })
                        }
                    }
                    response.text?.trim().orEmpty()
                }

                if (!currentSettings.currentSpeakerIsAdmin &&
                    rawReply.contains("[ABUSE_DETECTED]", ignoreCase = true)
                ) {
                    isProcessingTurn.set(false)
                    onAbuseDetected("বৃষ্টির সাথে গালি বা অশালীন ভাষা ব্যবহার করায় ডিভাইস অটো-ব্যান করা হয়েছে।")
                    return@launch
                }

                if (rawReply.contains("[SILENCE]", ignoreCase = true) && executedTools.isEmpty()) {
                    onInputText("")
                    isProcessingTurn.set(false)
                    scheduleListenNext(240L)
                    return@launch
                }

                val cleanReply = SpeechSanitizer.sanitizeReply(rawReply, currentSettings.ownerName)
                val replyText = cleanReply
                    .ifBlank { "আচ্ছা ${currentSettings.ownerName.ifBlank { "বস" }}, কাজটা হয়ে গেছে! আর কিছু লাগবে?" }

                val historyUserSummary = if (executedTools.isNotEmpty()) {
                    "[বস মুখে কথা বলেছেন; সম্পন্ন টুল: ${executedTools.joinToString(", ")}]"
                } else {
                    "[বস মুখে অডিওতে কথা বলেছেন]"
                }
                conversationHistory.add(content("user") { text(historyUserSummary) })
                conversationHistory.add(content("model") { text(replyText) })
                while (conversationHistory.size > 40) {
                    conversationHistory.removeAt(0)
                }
                restHistory.add(true to historyUserSummary)
                restHistory.add(false to replyText)
                while (restHistory.size > 40) {
                    restHistory.removeAt(0)
                }

                onOutputText(replyText)
                onError(null)
                isProcessingTurn.set(false)

                speakBengali(replyText) {
                    scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                }
            } catch (e: CancellationException) {
                isProcessingTurn.set(false)
                throw e
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Gemini audio response timed out", e)
                SharedGeminiRuntime.recordApiError("Voice audio response timed out", "VoiceAudio")
                isProcessingTurn.set(false)
                onToolLabel(null)
                onError(null)
                val timeoutReply = "উত্তর আসতে একটু দেরি হচ্ছে বস, আরেকবার বলো তো!"
                onOutputText(timeoutReply)
                speakBengali(timeoutReply) {
                    scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gemini audio generation error: ${e.localizedMessage}")
                SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Voice audio error", "VoiceAudio")
                isProcessingTurn.set(false)
                onToolLabel(null)
                onError(null)

                val errMsg = SharedGeminiRuntime.sanitizeErrorMessage(e.localizedMessage)
                val isAppCheck = errMsg.contains("App Check", ignoreCase = true)
                if (isAppCheck && !SharedGeminiRuntime.isActive()) {
                    cloudAiBlockedByAppCheck = true
                    if (SpeechRecognizer.isRecognitionAvailable(context)) {
                        preferSpeechRecognizerFallback = true
                    }
                    if (hasSpokenAppCheckNotice.compareAndSet(false, true)) {
                        val notice = "বস, এখন অন-ডিভাইস মোডে আছি—যেকোনো অ্যাপ খোলা, হোম স্ক্রিনে আনা, স্ক্রল, টর্চ ও ফোনের কমান্ড বলতে পারো!"
                        onOutputText(notice)
                        speakBengali(notice) {
                            scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                        }
                    } else {
                        scheduleListenNext(400L)
                    }
                } else {
                    val friendlyApology = "আরেকবার বলো তো বস, ঠিকমতো শুনতে পাইনি!"
                    onOutputText(friendlyApology)
                    speakBengali(friendlyApology) {
                        scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                    }
                }
            }
        }
    }

    private fun handleUserUtterance(userText: String) {
        if (!isActive.get()) return
        val cleanText = userText.trim()
        if (cleanText.isEmpty()) {
            scheduleListenNext(240L)
            return
        }
        if (!currentSettings.currentSpeakerIsAdmin) {
            AbuseDetector.detectAbuseReason(cleanText)?.let { reason ->
                onAbuseDetected(reason)
                return
            }
        }
        val nowMs = System.currentTimeMillis()
        if (cleanText.equals(lastUtteranceText, ignoreCase = true) && (nowMs - lastUtteranceTimeMs) < 2800L) {
            scheduleListenNext(260L)
            return
        }
        lastUtteranceText = cleanText
        lastUtteranceTimeMs = nowMs

        if (isProcessingTurn.getAndSet(true)) return

        isListening.set(false)
        vadCaptureJob?.cancel()
        listenWatchdogJob?.cancel()
        mainHandler.post { runCatching { speechRecognizer?.cancel() } }
        onMood(AssistantMood.THINKING)

        scope.launch {
            val useSharedRest = SharedGeminiRuntime.isActive()
            val useGroq = GroqElevenLabsRuntime.isGroqActive()
            val offlineNow = !isNetworkAvailableNow()
            if (offlineNow || (cloudAiBlockedByAppCheck && !useSharedRest && !useGroq)) {
                val localReply = runCatching { tryExecuteResilientLocalCommand(cleanText) }.getOrNull()
                isProcessingTurn.set(false)
                if (localReply != null) {
                    onOutputText(localReply)
                    speakBengali(localReply) {
                        scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                    }
                } else if (offlineNow) {
                    val offlineHint = "অফলাইনে অ্যাপ খোলা, বের হওয়া বা হোম স্ক্রিনে আনার কমান্ড বলুন।"
                    onOutputText(offlineHint)
                    speakBengali(offlineHint) {
                        scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                    }
                } else {
                    // Never repeat the App Check apology over and over on unmatched speech/noise.
                    scheduleListenNext(260L)
                }
                return@launch
            }

            try {
                val useScreen = isScreenShareActive && latestScreenFrameJpeg != null
                val frameJpeg = if (useScreen) latestScreenFrameJpeg else latestCameraFrameJpeg
                val frameBitmap = frameJpeg?.let { bytes ->
                    runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                }

                val rawReply = if (useGroq) {
                    val sysInstruction = BrstiPersonality.buildSystemInstruction(
                        settings = currentSettings,
                        memories = currentMemories,
                        customRules = securityStore.getRulesList(),
                        secretMoodMode = securityStore.getSecretMoodMode()
                    )
                    val groqHistory = restHistory.takeLast(14).map { (isUser, msg) ->
                        ChatTurnMessage(role = if (isUser) "user" else "assistant", text = msg)
                    }
                    val attachedImgs = if (frameBitmap != null) {
                        listOf(GroqElevenLabsRuntime.encodeBitmapToJpegBase64(frameBitmap, 80))
                    } else {
                        emptyList()
                    }
                    val promptLine = if (useScreen && frameBitmap != null) {
                        "[লাইভ স্ক্রিন শেয়ার চালু: সাথে থাকা ছবিটি বসের ফোনের বর্তমান স্ক্রিন]\n$cleanText"
                    } else {
                        cleanText
                    }
                    val resText = withTimeout(55_000L) {
                        GroqElevenLabsRuntime.generateChatWithTools(
                            systemInstruction = sysInstruction,
                            historyMessages = groqHistory,
                            userPromptText = promptLine,
                            attachedImagesBase64 = attachedImgs,
                            toolsJson = BrstiTools.buildAllOpenAiToolsJson(),
                            deviceActionExecutor = deviceActionExecutor
                        )
                    }.getOrThrow()
                    onToolLabel(null)
                    resText.trim()
                } else if (useSharedRest) {
                    val sysInstruction = BrstiPersonality.buildSystemInstruction(
                        settings = currentSettings,
                        memories = currentMemories,
                        customRules = securityStore.getRulesList(),
                        secretMoodMode = securityStore.getSecretMoodMode()
                    )
                    val restContents = restHistory.takeLast(30).map { (isUser, msg) ->
                        SharedGeminiRuntime.contentObj(
                            role = if (isUser) "user" else "model",
                            parts = listOf(SharedGeminiRuntime.textPart(msg))
                        )
                    }
                    val userParts = buildList {
                        if (frameBitmap != null) {
                            add(
                                SharedGeminiRuntime.inlinePart(
                                    "image/jpeg",
                                    SharedGeminiRuntime.encodeBitmapToJpegBase64(frameBitmap, 82)
                                )
                            )
                        }
                        val promptLine = if (useScreen && frameBitmap != null) {
                            "[লাইভ স্ক্রিন শেয়ার চালু: সাথে থাকা ছবিটি বসের ফোনের বর্তমান স্ক্রিন]\n$cleanText"
                        } else {
                            cleanText
                        }
                        add(SharedGeminiRuntime.textPart(promptLine))
                    }
                    val resText = withTimeout(60_000L) {
                        SharedGeminiRuntime.generateChatWithTools(
                            systemInstruction = sysInstruction,
                            contents = restContents + SharedGeminiRuntime.contentObj("user", userParts),
                            tools = BrstiTools.buildAllRestToolsJson(),
                            deviceActionExecutor = deviceActionExecutor,
                            onToolExecuted = { toolName -> onToolLabel(toolName) }
                        )
                    }.getOrThrow()
                    onToolLabel(null)
                    resText.trim()
                } else {
                    val chat = getOrCreateModel().startChat(history = conversationHistory.takeLast(40))
                    val userMessage = content("user") {
                        if (frameBitmap != null) image(frameBitmap)
                        if (useScreen && frameBitmap != null) {
                            text("[লাইভ স্ক্রিন শেয়ার চালু: সাথে থাকা ছবিটি বসের ফোনের বর্তমান স্ক্রিন]\n$cleanText")
                        } else {
                            text(cleanText)
                        }
                    }

                    var response = withTimeout(55_000L) {
                        chat.sendMessage(userMessage)
                    }

                    var toolRound = 0
                    while (response.functionCalls.isNotEmpty() && toolRound < 4) {
                        toolRound++
                        val fnResponses = response.functionCalls.map { call: FunctionCallPart ->
                            onToolLabel(call.name)
                            val resultJson = runCatching {
                                deviceActionExecutor.execute(call.name, call.args)
                            }.getOrElse { err ->
                                buildJsonObject {
                                    put("success", JsonPrimitive(false))
                                    put("error", JsonPrimitive(err.localizedMessage ?: "Tool failed"))
                                }
                            }
                            FunctionResponsePart(call.name, resultJson, call.id)
                        }
                        onToolLabel(null)
                        response = withTimeout(55_000L) {
                            chat.sendMessage(content("function") { fnResponses.forEach { part(it) } })
                        }
                    }
                    response.text?.trim().orEmpty()
                }

                val cleanReply = SpeechSanitizer.sanitizeReply(rawReply, currentSettings.ownerName)
                val replyText = cleanReply
                    .ifBlank { "আচ্ছা ${currentSettings.ownerName.ifBlank { "বস" }}, কাজটা হয়ে গেছে! আর কিছু লাগবে?" }

                conversationHistory.add(content("user") { text(cleanText) })
                conversationHistory.add(content("model") { text(replyText) })
                while (conversationHistory.size > 40) {
                    conversationHistory.removeAt(0)
                }
                restHistory.add(true to cleanText)
                restHistory.add(false to replyText)
                while (restHistory.size > 40) {
                    restHistory.removeAt(0)
                }

                onOutputText(replyText)
                onError(null)
                isProcessingTurn.set(false)

                speakBengali(replyText) {
                    scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                }
            } catch (e: CancellationException) {
                isProcessingTurn.set(false)
                throw e
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Gemini response timed out", e)
                SharedGeminiRuntime.recordApiError("Voice text response timed out", "VoiceText")
                isProcessingTurn.set(false)
                onToolLabel(null)
                onError(null)
                val localReply = runCatching { tryExecuteResilientLocalCommand(cleanText) }.getOrNull()
                if (localReply != null) {
                    onOutputText(localReply)
                    speakBengali(localReply) { scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS) }
                } else {
                    val timeoutReply = "উত্তর আসতে একটু দেরি হচ্ছে বস, আরেকবার বলো তো!"
                    onOutputText(timeoutReply)
                    speakBengali(timeoutReply) { scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fallback AI generation error: ${e.localizedMessage}")
                SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Voice text error", "VoiceText")
                isProcessingTurn.set(false)
                onToolLabel(null)
                onError(null)

                val localReply = runCatching { tryExecuteResilientLocalCommand(cleanText) }.getOrNull()
                if (localReply != null) {
                    onOutputText(localReply)
                    speakBengali(localReply) {
                        scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                    }
                } else {
                    val errMsg = SharedGeminiRuntime.sanitizeErrorMessage(e.localizedMessage)
                    val isAppCheck = errMsg.contains("App Check", ignoreCase = true)
                    if (isAppCheck && !SharedGeminiRuntime.isActive()) {
                        cloudAiBlockedByAppCheck = true
                        if (SpeechRecognizer.isRecognitionAvailable(context)) {
                            preferSpeechRecognizerFallback = true
                        }
                        if (hasSpokenAppCheckNotice.compareAndSet(false, true)) {
                            val notice = "বস, এখন অন-ডিভাইস মোডে আছি—যেকোনো অ্যাপ খোলা, হোম স্ক্রিনে আনা, স্ক্রল, টর্চ ও ফোনের কমান্ড বলতে পারো!"
                            onOutputText(notice)
                            speakBengali(notice) {
                                scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                            }
                        } else {
                            scheduleListenNext(260L)
                        }
                    } else {
                        val friendlyApology = "আরেকবার বলো তো বস, ঠিকমতো বুঝতে পারিনি!"
                        onOutputText(friendlyApology)
                        speakBengali(friendlyApology) {
                            scheduleListenNext(VAD_POST_TTS_COOLDOWN_MS)
                        }
                    }
                }
            }
        }
    }

    /**
     * Resilient on-device & open-web command execution for controlling all apps, scrolling,
     * clicking, media, system actions, and friendly Bengali small talk.
     */
    private suspend fun tryExecuteResilientLocalCommand(rawText: String): String? {
        val text = rawText.trim()
        val lower = text.lowercase()
        val owner = currentSettings.ownerName.ifBlank { "বস" }

        OfflineCommandRouter.tryExecute(text, owner, deviceActionExecutor)?.let { handled ->
            return handled
        }

        suspend fun runTool(name: String, args: Map<String, JsonPrimitive>): JsonObject? {
            onToolLabel(name)
            val res = runCatching { deviceActionExecutor.execute(name, args) }.getOrNull()
            onToolLabel(null)
            return res
        }

        fun isOk(res: JsonObject?): Boolean =
            res?.get("success")?.jsonPrimitive?.booleanOrNull == true ||
                res?.get("success")?.jsonPrimitive?.contentOrNull == "true"

        return when {
            // Cross-app scrolling (including STT phonetics like "মিসকল ডাউন" for "স্ক্রল ডাউন")
            lower.contains("স্ক্রল ডাউন") || lower.contains("মিসকল ডাউন") || lower.contains("scroll down") ||
                lower.contains("নিচে নামা") || lower.contains("নিচে যাও") || lower.contains("নিচের দিকে") -> {
                val res = runTool("scrollScreen", mapOf("direction" to JsonPrimitive("down")))
                if (isOk(res)) "নিচে স্ক্রল করেছি $owner!"
                else "অ্যাপের ভেতর স্ক্রল চালাতে Accessibility থেকে Brsti Ai চালু করে দাও $owner!"
            }
            lower.contains("স্ক্রল আপ") || lower.contains("মিসকল আপ") || lower.contains("scroll up") ||
                lower.contains("উপরে যাও") || lower.contains("উপরে উঠা") || lower.contains("উপরের দিকে") -> {
                val res = runTool("scrollScreen", mapOf("direction" to JsonPrimitive("up")))
                if (isOk(res)) "উপরে স্ক্রল করেছি $owner!"
                else "অ্যাপের ভেতর স্ক্রল চালাতে Accessibility থেকে Brsti Ai চালু করে দাও $owner!"
            }
            lower.contains("ডানে স্ক্রল") || lower.contains("swipe right") || lower.contains("ডানে যাও") -> {
                val res = runTool("scrollScreen", mapOf("direction" to JsonPrimitive("right")))
                if (isOk(res)) "ডানে সোয়াইপ করেছি $owner!" else "Accessibility থেকে Brsti Ai চালু করে দাও $owner!"
            }
            lower.contains("বামে স্ক্রল") || lower.contains("swipe left") || lower.contains("বামে যাও") -> {
                val res = runTool("scrollScreen", mapOf("direction" to JsonPrimitive("left")))
                if (isOk(res)) "বামে সোয়াইপ করেছি $owner!" else "Accessibility থেকে Brsti Ai চালু করে দাও $owner!"
            }
            lower.contains("ব্যাক করো") || lower.contains("পিছনে যাও") || lower == "ব্যাক" || lower == "back" || lower.contains("go back") -> {
                val res = runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("back")))
                if (isOk(res)) "পিছনে এসেছি $owner!" else "ব্যাক কমান্ডের জন্য Accessibility চালু করে দাও $owner!"
            }
            lower.contains("রিসেন্ট") || lower.contains("recent") -> {
                val res = runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("recents")))
                if (isOk(res)) "রিসেন্ট অ্যাপ দেখিয়েছি $owner!" else "Accessibility চালু করলে রিসেন্ট খুলতে পারব $owner!"
            }
            lower.contains("নোটিফিকেশন নামাও") || lower.contains("নোটিফিকেশন দেখাও") -> {
                val res = runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("notifications")))
                if (isOk(res)) "নোটিফিকেশন প্যানেল নামিয়েছি $owner!" else "Accessibility চালু করলে নোটিফিকেশন নামাতে পারব $owner!"
            }
            lower.contains("ক্লিক") || lower.contains("চাপো") || lower.contains("ট্যাপ") || lower.startsWith("click ") || lower.startsWith("tap ") -> {
                val target = text
                    .replace("ক্লিক করো", "").replace("ক্লিক", "")
                    .replace("চাপো", "").replace("ট্যাপ করো", "").replace("ট্যাপ", "")
                    .replace("click", "", ignoreCase = true)
                    .replace("tap", "", ignoreCase = true)
                    .trim()
                if (target.isNotBlank()) {
                    val res = runTool("clickOnScreenText", mapOf("targetText" to JsonPrimitive(target)))
                    if (isOk(res)) "$target ক্লিক করেছি $owner!"
                    else res?.get("error")?.jsonPrimitive?.contentOrNull ?: "স্ক্রিনে $target খুঁজে পাইনি $owner!"
                } else null
            }

            // Return to Home Screen from any app
            lower.contains("হোম স্ক্রিন") || lower.contains("হোমস্ক্রিন") || lower.contains("হোমে যাও") ||
                lower.contains("হোমে আনো") || lower.contains("হোমে নিয়ে আসো") || lower.contains("হোমে নিয়ে আসো") ||
                lower.contains("বাইরে আসো") || lower.contains("home screen") || lower.contains("go home") -> {
                val res = runTool("goToHomeScreen", emptyMap())
                if (isOk(res)) "হোম স্ক্রিনে নিয়ে এসেছি $owner!"
                else "হোম স্ক্রিনে আনতে পারিনি $owner।"
            }
            // Return to Brsti Ai app
            lower.contains("বৃষ্টিতে আসো") || lower.contains("বৃষ্টি অ্যাপে যাও") || lower.contains("বৃষ্টিতে ফেরো") ||
                lower.contains("return to brsti") || lower.contains("open brsti") ||
                lower.contains("নায়রাতে আসো") || lower.contains("নায়রা অ্যাপে যাও") || lower.contains("নায়রাতে ফেরো") ||
                lower.contains("নাইরাতে আসো") || lower.contains("return to naira") || lower.contains("open naira") -> {
                runTool("returnToBrstiApp", emptyMap())
                "বৃষ্টি অ্যাপে ফিরে এসেছি $owner!"
            }
            // Direct paste/type text into ANY currently open app without confirmation popups
            lower.contains("পেস্ট") || lower.contains("টেক্সট পেস্ট") || lower.contains("ট্যাক্স পেস্ট") ||
                lower.contains("এখানে লেখো") || lower.contains("টাইপ করো") || lower.contains("লিখে দাও") ||
                lower.contains("paste") || lower.startsWith("type ") -> {
                val autoSend = lower.contains("পাঠাও") || lower.contains("সেন্ড") || lower.contains("send")
                val extractedText = text
                    .replace("টেক্সট পেস্ট করো", "").replace("ট্যাক্স পেস্ট করো", "")
                    .replace("টেক্সট পেস্ট", "").replace("ট্যাক্স পেস্ট", "")
                    .replace("পেস্ট করে পাঠাও", "").replace("পেস্ট করে দাও", "")
                    .replace("পেস্ট করো", "").replace("পেস্ট কর", "").replace("পেস্ট", "")
                    .replace("এখানে লেখো", "").replace("টাইপ করো", "").replace("লিখে দাও", "")
                    .replace("paste", "", ignoreCase = true)
                    .replace("type", "", ignoreCase = true)
                    .replace("send", "", ignoreCase = true)
                    .replace("পাঠাও", "").replace("সেন্ড করো", "")
                    .trim()
                val res = runTool(
                    "pasteTextToActiveApp",
                    mapOf(
                        "text" to JsonPrimitive(extractedText),
                        "autoSend" to JsonPrimitive(autoSend)
                    )
                )
                if (isOk(res)) "সরাসরি লিখে দিয়েছি $owner!"
                else res?.get("error")?.jsonPrimitive?.contentOrNull
                    ?: "যেকোনো অ্যাপে টেক্সট পেস্ট করতে একবার Accessibility চালু করে দাও $owner!"
            }
            // Live Screen Share start / stop
            (lower.contains("স্ক্রিন শেয়ার") || lower.contains("স্ক্রিন শেয়ার") ||
                lower.contains("স্কিন শেয়ার") || lower.contains("স্কিন শেয়ার") ||
                lower.contains("screen share")) &&
                (lower.contains("বন্ধ") || lower.contains("অফ") || lower.contains("থামা") || lower.contains("stop")) -> {
                runTool("stopScreenShare", emptyMap())
                "স্ক্রিন শেয়ার বন্ধ করে দিয়েছি $owner!"
            }
            lower.contains("স্ক্রিন শেয়ার") || lower.contains("স্ক্রিন শেয়ার") ||
                lower.contains("স্কিন শেয়ার") || lower.contains("স্কিন শেয়ার") ||
                lower.contains("স্ক্রিন দেখো") || lower.contains("screen share") -> {
                runTool("requestScreenShare", emptyMap())
                "স্ক্রিন শেয়ার চালু করার অনুমতি বক্স খুলে দিয়েছি $owner!"
            }
            // Live video call & apps
            lower.contains("ভিডিও কল") || lower.contains("video call") -> {
                runTool("startVideoCall", emptyMap())
                "লাইভ ভিডিও কল চালু করে দিয়েছি $owner!"
            }
            lower.contains("ইউটিউব") || lower.contains("youtube") -> {
                val query = text.replace("ইউটিউব", "", ignoreCase = true)
                    .replace("youtube", "", ignoreCase = true)
                    .replace("খোলো", "").replace("খুলো", "").replace("চালু করো", "")
                    .replace("ওপেন করো", "").replace("open", "", ignoreCase = true)
                    .trim()
                runTool("openYouTube", if (query.isBlank()) emptyMap() else mapOf("searchQuery" to JsonPrimitive(query)))
                "এই যে $owner, YouTube খুলে দিয়েছি!"
            }
            // Direct Cross-App Voice Messaging ("উনাকে একটি ভয়েস মেসেজ পাঠাও বল আমি...", "হোয়াটসঅ্যাপে ভয়েস দাও")
            // Evaluated BEFORE text WhatsApp/SMS so voice-message requests never fall back to plain text.
            com.example.voice.VoiceMessageSender.parseVoiceMessageCommand(text) != null -> {
                val parsedVoice = com.example.voice.VoiceMessageSender.parseVoiceMessageCommand(text)!!
                val argsMap = buildMap<String, JsonPrimitive> {
                    put("spokenText", JsonPrimitive(parsedVoice.spokenText))
                    if (parsedVoice.appName.isNotBlank()) put("appName", JsonPrimitive(parsedVoice.appName))
                    if (parsedVoice.recipientName.isNotBlank()) put("recipientName", JsonPrimitive(parsedVoice.recipientName))
                }
                val res = runTool("sendVoiceMessage", argsMap)
                if (isOk(res)) {
                    res?.get("message")?.jsonPrimitive?.contentOrNull ?: "আমার কণ্ঠে ভয়েস মেসেজ পাঠিয়ে দিয়েছি $owner!"
                } else {
                    res?.get("error")?.jsonPrimitive?.contentOrNull ?: "ভয়েস মেসেজ তৈরি করে শেয়ার অপশন খুলে দিয়েছি $owner!"
                }
            }
            (lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("whatsapp")) &&
                (lower.contains("মেসেজ") || lower.contains("ট্যাক্স") || lower.contains("টেক্সট") ||
                    lower.contains("বলো") || lower.contains("লেখো") || lower.contains("পাঠাও") || lower.contains("send")) -> {
                val cleaned = text
                    .replace("হোয়াটসঅ্যাপে", "").replace("হোয়াটসঅ্যাপে", "")
                    .replace("হোয়াটসঅ্যাপ", "").replace("হোয়াটসঅ্যাপ", "")
                    .replace("whatsapp", "", ignoreCase = true)
                    .replace("মেসেজ দাও", "").replace("মেসেজ পাঠাও", "").replace("মেসেজ", "")
                    .replace("টেক্সট পাঠাও", "").replace("ট্যাক্স পাঠাও", "").replace("টেক্সট", "").replace("ট্যাক্স", "")
                    .replace("পাঠাও", "").replace("বলো", "|").replace("লেখো", "|").replace("কে ", " | ")
                    .trim()
                val parts = cleaned.split("|").map { it.trim() }.filter { it.isNotBlank() }
                val targetContact = parts.getOrNull(0).orEmpty()
                val msg = parts.drop(1).joinToString(" ").trim()
                runTool(
                    "prepareWhatsAppMessage",
                    mapOf("contactName" to JsonPrimitive(targetContact), "message" to JsonPrimitive(msg))
                )
                "WhatsApp-এ মেসেজ প্রস্তুত করে দিয়েছি $owner!"
            }
            lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("whatsapp") -> {
                runTool("openWhatsApp", emptyMap())
                "WhatsApp খুলে দিয়েছি $owner!"
            }
            lower.contains("এসএমএস") || lower.contains("মেসেজ পাঠাও") || lower.contains("মেসেজ দাও") ||
                lower.contains("sms") -> {
                val cleaned = text
                    .replace("এসএমএস", "").replace("মেসেজ পাঠাও", "").replace("মেসেজ দাও", "")
                    .replace("মেসেজ", "").replace("sms", "", ignoreCase = true)
                    .replace("বলো", "|").replace("লেখো", "|").replace("কে ", " | ")
                    .trim()
                val parts = cleaned.split("|").map { it.trim() }.filter { it.isNotBlank() }
                val targetContact = parts.getOrNull(0).orEmpty()
                val msg = parts.drop(1).joinToString(" ").trim()
                runTool(
                    "prepareSMS",
                    mapOf("contactName" to JsonPrimitive(targetContact), "message" to JsonPrimitive(msg))
                )
                "সরাসরি SMS খুলে দিয়েছি $owner!"
            }
            lower.contains("ফেসবুক") || lower.contains("facebook") -> {
                runTool("openFacebook", emptyMap())
                "Facebook খুলে দিয়েছি $owner!"
            }
            lower.contains("ইনস্টা") || lower.contains("ইন্সটা") || lower.contains("instagram") -> {
                runTool("openInstagram", emptyMap())
                "Instagram খুলে দিয়েছি $owner!"
            }
            lower.contains("ক্যামেরা") || lower.contains("camera") -> {
                runTool("openCamera", emptyMap())
                "ক্যামেরা খুলে দিয়েছি $owner!"
            }
            lower.contains("গ্যালারি") || lower.contains("gallery") -> {
                runTool("openGallery", emptyMap())
                "গ্যালারি খুলে দিয়েছি $owner!"
            }
            lower.contains("ক্যালকুলেটর") || lower.contains("calculator") -> {
                runTool("openCalculator", emptyMap())
                "ক্যালকুলেটর খুলে দিয়েছি $owner!"
            }
            lower.contains("প্লে স্টোর") || lower.contains("play store") -> {
                runTool("openPlayStore", mapOf("query" to JsonPrimitive("")))
                "Play Store খুলে দিয়েছি $owner!"
            }
            lower.contains("টর্চ") || lower.contains("ফ্ল্যাশ") || lower.contains("torch") || lower.contains("flashlight") -> {
                val turnOff = lower.contains("বন্ধ") || lower.contains("অফ") || lower.contains("off")
                runTool("toggleFlashlight", mapOf("enabled" to JsonPrimitive(!turnOff)))
                if (turnOff) "টর্চলাইট বন্ধ করে দিয়েছি $owner!" else "টর্চলাইট অন করে দিয়েছি $owner!"
            }
            // Phone Screen Light / Display Brightness control
            lower.contains("স্ক্রিন আলো") || lower.contains("স্ক্রিনের আলো") || lower.contains("স্কিন আলো") ||
                lower.contains("ডিসপ্লে আলো") || lower.contains("ডিসপ্লের আলো") ||
                lower.contains("ব্রাইটনেস") || lower.contains("brightness") || lower.contains("screen light") -> {
                val pctMatch = Regex("(\\d{1,3})").find(lower)?.value?.toIntOrNull()
                val action = when {
                    lower.contains("অটো") || lower.contains("auto") -> "auto"
                    lower.contains("সর্বোচ্চ") || lower.contains("ফুল") || lower.contains("max") -> "max"
                    lower.contains("বাড়া") || lower.contains("বেশি") || lower.contains("up") -> "up"
                    lower.contains("কমা") || lower.contains("কম") || lower.contains("dim") || lower.contains("down") -> "down"
                    pctMatch != null -> "set"
                    else -> "on"
                }
                val argsMap = buildMap<String, JsonPrimitive> {
                    put("action", JsonPrimitive(action))
                    if (pctMatch != null) put("brightnessPercent", JsonPrimitive(pctMatch.coerceIn(5, 100)))
                }
                val res = runTool("controlScreenLight", argsMap)
                res?.get("message")?.jsonPrimitive?.contentOrNull ?: "ফোনের স্ক্রিনের আলো চালু ও ঠিক করে দিয়েছি $owner!"
            }
            // Universal In-App Search Box automation
            lower.contains("সার্চ বক্স") || lower.contains("সাজ বক্স") || lower.contains("সার্চবক্স") ||
                lower.contains("সার্চ কর") || lower.contains("খুঁজে দাও") || lower.startsWith("search ") -> {
                val detectedApp = when {
                    lower.contains("ইউটিউব") || lower.contains("youtube") -> "YouTube"
                    lower.contains("প্লে স্টোর") || lower.contains("play store") -> "Play Store"
                    lower.contains("ফেসবুক") || lower.contains("facebook") -> "Facebook"
                    lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("whatsapp") -> "WhatsApp"
                    lower.contains("ক্রোম") || lower.contains("chrome") -> "Chrome"
                    lower.contains("ম্যাপ") || lower.contains("maps") -> "Maps"
                    else -> ""
                }
                val cleanedQuery = text
                    .replace("সার্চ বক্সে", "").replace("সাজ বক্সে", "")
                    .replace("সার্চ বক্স", "").replace("সাজ বক্স", "").replace("সার্চবক্সে", "")
                    .replace("সার্চ করো", "").replace("সার্চ কর", "").replace("খুঁজে দাও", "")
                    .replace("লিখে সার্চ", "").replace("লিখে", "")
                    .replace("ইউটিউবে", "").replace("প্লে স্টোরে", "").replace("ফেসবুকে", "")
                    .replace("ক্রোমে", "").replace("হোয়াটসঅ্যাপে", "").replace("হোয়াটসঅ্যাপে", "")
                    .replace("youtube", "", ignoreCase = true)
                    .replace("play store", "", ignoreCase = true)
                    .replace("facebook", "", ignoreCase = true)
                    .replace("chrome", "", ignoreCase = true)
                    .replace("search", "", ignoreCase = true)
                    .trim()
                val res = runTool(
                    "searchInApp",
                    mapOf("appName" to JsonPrimitive(detectedApp), "query" to JsonPrimitive(cleanedQuery))
                )
                if (isOk(res)) {
                    res?.get("message")?.jsonPrimitive?.contentOrNull ?: "সার্চ বক্সে লিখে সার্চ করে দিয়েছি $owner!"
                } else {
                    res?.get("error")?.jsonPrimitive?.contentOrNull
                        ?: "যেকোনো অ্যাপের সার্চ বক্সে লিখে দিতে Accessibility থেকে Brsti Ai চালু করে দাও $owner!"
                }
            }
            // Open AI Photo Editing Chat Studio
            lower.contains("ফটো এডিট") || lower.contains("ছবি এডিট") ||
                lower.contains("ফটো বানা") || lower.contains("ছবি বানা") -> {
                runTool("openPhotoEditor", emptyMap())
                "চ্যাট ফটো এডিট স্টুডিও খুলে দিয়েছি $owner! ওখানে ছবি দিয়ে বললেই সুন্দর করে এডিট করে দেব!"
            }
            // Permanent Admin & Owner Identity questions
            lower.contains("এডমিন") || lower.contains("অ্যাডমিন") || lower.contains("মালিক") ||
                lower.contains("admin") || lower.contains("owner") ||
                lower.contains("আমার তথ্য") || lower.contains("আমার পরিচিতি") -> {
                val adminName = currentSettings.cachedAdminName.ifBlank { owner }
                val devPart = currentSettings.cachedAdminDevice.takeIf { it.isNotBlank() }?.let { " ডিভাইস: $it।" }.orEmpty()
                val bioPart = currentSettings.cachedAdminBio.takeIf { it.isNotBlank() }?.let { " পরিচিতি: $it।" }.orEmpty()
                if (currentSettings.currentSpeakerIsAdmin) {
                    "তুমিই আমার একমাত্র এডমিন ও মালিক, $adminName!$devPart$bioPart"
                } else {
                    "আমার স্থায়ী এডমিন ও মালিক হলেন $adminName!$devPart$bioPart"
                }
            }
            lower.contains("ভলিউম") || lower.contains("সাউন্ড") || lower.contains("volume") -> {
                val action = when {
                    lower.contains("মিউট") || lower.contains("mute") -> "mute"
                    lower.contains("কমা") || lower.contains("কম") || lower.contains("down") -> "down"
                    lower.contains("ফুল") || lower.contains("max") -> "max"
                    else -> "up"
                }
                runTool("adjustVolume", mapOf("action" to JsonPrimitive(action)))
                "ভলিউম ঠিক করে দিয়েছি $owner!"
            }
            lower.contains("গান থামাও") || lower.contains("ভিডিও থামাও") || lower.contains("pause") -> {
                runTool("controlMediaPlayback", mapOf("command" to JsonPrimitive("pause")))
                "পজ করে দিয়েছি $owner!"
            }
            lower.contains("পরের গান") || lower.contains("নেক্সট") || lower.contains("next") -> {
                runTool("controlMediaPlayback", mapOf("command" to JsonPrimitive("next")))
                "পরেরটায় যাচ্ছি $owner!"
            }
            lower.contains("প্লে করো") || lower.contains("চালাও") && (lower.contains("গান") || lower.contains("ভিডিও")) -> {
                runTool("controlMediaPlayback", mapOf("command" to JsonPrimitive("play")))
                "প্লে করে দিয়েছি $owner!"
            }
            lower.contains("বৃষ্টির সেটিং") || lower.contains("নায়রার সেটিং") || lower.contains("নাইরার সেটিং") || lower.contains("অ্যাপ সেটিং") || lower.contains("সেটিং দেখাও") -> {
                runTool("openAppSettings", emptyMap())
                "বৃষ্টির সেটিংস খুলে দিয়েছি $owner!"
            }
            lower.contains("সেটিং") || lower.contains("setting") -> {
                runTool("openSettings", emptyMap())
                "ফোনের সেটিংস খুলে দিয়েছি $owner!"
            }
            lower.contains("ব্যাটারি") || lower.contains("চার্জ") || lower.contains("battery") -> {
                val res = deviceActionExecutor.execute("getBatteryLevel", emptyMap())
                val pct = res["batteryPercent"]?.jsonPrimitive?.contentOrNull ?: "?"
                "ফোনের চার্জ এখন $pct শতাংশ আছে $owner!"
            }
            lower.contains("সময়") || lower.contains("কয়টা") || lower.contains("কয়টা") || lower.contains("time") -> {
                val res = deviceActionExecutor.execute("getCurrentDateTime", emptyMap())
                val time = res["time"]?.jsonPrimitive?.contentOrNull ?: ""
                "এখন সময় $time $owner!"
            }
            lower.contains("তারিখ") || lower.contains("কী বার") || lower.contains("কি বার") || lower.contains("date") -> {
                val res = deviceActionExecutor.execute("getCurrentDateTime", emptyMap())
                val date = res["date"]?.jsonPrimitive?.contentOrNull ?: ""
                "আজকের তারিখ $date $owner!"
            }
            lower.contains("আবহাওয়া") || lower.contains("আবহাওয়া") || lower.contains("weather") -> {
                val res = deviceActionExecutor.execute("getWeather", mapOf("city" to JsonPrimitive("Dhaka")))
                val temp = res["temperatureCelsius"]?.jsonPrimitive?.contentOrNull
                val loc = res["location"]?.jsonPrimitive?.contentOrNull ?: "ঢাকা"
                if (temp != null) "$loc-র তাপমাত্রা এখন $temp ডিগ্রি সেলসিয়াস!" else null
            }
            lower.contains("খোলো") || lower.contains("খুলো") || lower.contains("ওপেন") || lower.contains("চালু করো") || lower.contains("open ") -> {
                val cleaned = text
                    .replace("খোলো", "").replace("খুলো", "")
                    .replace("ওপেন করো", "").replace("ওপেন", "")
                    .replace("চালু করো", "").replace("অ্যাপ", "")
                    .replace("open", "", ignoreCase = true)
                    .trim()
                if (cleaned.isNotBlank()) {
                    val res = runTool("openApp", mapOf("appNameOrPackage" to JsonPrimitive(cleaned)))
                    if (isOk(res)) "এই যে $owner, $cleaned খুলে দিয়েছি!"
                    else "$cleaned অ্যাপটা ফোনে খুঁজে পাইনি $owner।"
                } else null
            }
            // Friendly Bengali small talk offline
            lower.contains("কেমন আছ") || lower.contains("ভালো আছ") ->
                "আমি একদম দারুণ আছি $owner! তুমি কেমন আছো বলো তো?"
            lower.contains("তোমার নাম") || lower.contains("তুমি কে") ->
                "আমি বৃষ্টি, $owner-এর কিউট বাংলা এআই সঙ্গী!"
            lower.contains("হ্যালো") || lower.contains("হাই") || lower == "বৃষ্টি" || lower == "নায়রা" || lower == "নাইরা" ->
                "হেই $owner! বলো না, আমি মন দিয়ে শুনছি।"
            lower.contains("ধন্যবাদ") || lower.contains("থ্যাংক") ->
                "ওয়েলকাম $owner! তোমার কাজ করে দিতে আমার খুব ভালো লাগে।"
            else -> null
        }
    }

    private fun finishSpeechAndContinue(utteranceId: String?) {
        if (utteranceId != null && activeUtteranceId.get() != null && activeUtteranceId.get() != utteranceId) {
            return
        }
        activeUtteranceId.set(null)
        ttsWatchdogJob?.cancel()
        ttsWatchdogJob = null
        isSpeaking.set(false)
        speakWaveJob?.cancel()
        speakWaveJob = null
        onAssistantLevel(0f)
        if (isActive.get()) {
            onMood(AssistantMood.LISTENING)
        }
        val callback = activeSpeechDoneCallback.getAndSet(null)
        callback?.invoke()
    }

    private fun speakBengali(text: String, onDone: () -> Unit) {
        if (!isActive.get()) return
        val spokenText = SpeechSanitizer.sanitizeReply(text, currentSettings.ownerName)
        if (spokenText.isEmpty()) {
            onMood(AssistantMood.LISTENING)
            onDone()
            return
        }

        if (GroqElevenLabsRuntime.isElevenLabsActive()) {
            val elChunks = splitForTts(spokenText, maxLen = 1600)
            val finalUtteranceId = UUID.randomUUID().toString()
            activeUtteranceId.set(finalUtteranceId)
            activeSpeechDoneCallback.set(onDone)
            isSpeaking.set(true)
            onMood(AssistantMood.SPEAKING)
            speakWaveJob?.cancel()
            ttsWatchdogJob?.cancel()
            val expectedMs = maxOf(16_000L, spokenText.length * 190L)
            ttsWatchdogJob = scope.launch {
                delay(expectedMs)
                if (activeUtteranceId.get() == finalUtteranceId && isSpeaking.get()) {
                    Log.w(TAG, "ElevenLabs TTS watchdog fired; resuming listening")
                    GroqElevenLabsRuntime.stopPlayback()
                    finishSpeechAndContinue(finalUtteranceId)
                }
            }
            scope.launch {
                var allElOk = true
                for (chunk in elChunks) {
                    if (!this@FallbackVoicePipeline.isActive.get() || activeUtteranceId.get() != finalUtteranceId) {
                        return@launch
                    }
                    val ok = GroqElevenLabsRuntime.speakWithElevenLabs(
                        context = context,
                        text = chunk,
                        onLevel = { lvl -> onAssistantLevel(lvl) }
                    )
                    if (!ok) {
                        allElOk = false
                        break
                    }
                }
                if (allElOk) {
                    if (activeUtteranceId.get() == finalUtteranceId) {
                        finishSpeechAndContinue(finalUtteranceId)
                    }
                } else {
                    val fallbackEngine = tts
                    if (fallbackEngine != null && ttsReady.get() && activeUtteranceId.get() == finalUtteranceId) {
                        speakViaStandardEngine(fallbackEngine, splitForTts(spokenText, maxLen = 2800), finalUtteranceId)
                    } else if (activeUtteranceId.get() == finalUtteranceId) {
                        finishSpeechAndContinue(finalUtteranceId)
                    }
                }
            }
            return
        }

        val engine = tts
        if (engine == null || !ttsReady.get()) {
            onMood(AssistantMood.LISTENING)
            onDone()
            return
        }

        // Split long unlimited answers into safe TTS chunks (< 2800 chars each) so nothing gets truncated.
        val chunks = splitForTts(spokenText, maxLen = 2800)
        val finalUtteranceId = UUID.randomUUID().toString()
        activeUtteranceId.set(finalUtteranceId)
        activeSpeechDoneCallback.set(onDone)
        isSpeaking.set(true)
        onMood(AssistantMood.SPEAKING)

        val useModulatedVoice = currentSettings.shouldUseModulatedVoice()

        if (useModulatedVoice) {
            speakWaveJob?.cancel()
            ttsWatchdogJob?.cancel()
            val expectedMs = maxOf(12_000L, spokenText.length * 165L)
            ttsWatchdogJob = scope.launch {
                delay(expectedMs)
                if (activeUtteranceId.get() == finalUtteranceId && isSpeaking.get()) {
                    Log.w(TAG, "Modulated TTS watchdog fired; resuming listening")
                    com.example.voice.CustomVoiceAudioProcessor.stopPlayback()
                    finishSpeechAndContinue(finalUtteranceId)
                }
            }
            scope.launch {
                val targetPitch = currentSettings.effectiveVoicePitch()
                val targetSpeed = currentSettings.effectiveVoiceSpeed()
                var modulatedOk = true
                for (chunk in chunks) {
                    if (!this@FallbackVoicePipeline.isActive.get() || activeUtteranceId.get() != finalUtteranceId) {
                        return@launch
                    }
                    val ok = com.example.voice.CustomVoiceAudioProcessor.speakModulatedChunk(
                        context = context,
                        tts = engine,
                        text = chunk,
                        pitchMultiplier = targetPitch,
                        speedMultiplier = targetSpeed,
                        onLevel = { lvl -> onAssistantLevel(lvl) }
                    )
                    if (!ok) {
                        modulatedOk = false
                        break
                    }
                }
                if (modulatedOk) {
                    if (activeUtteranceId.get() == finalUtteranceId) {
                        finishSpeechAndContinue(finalUtteranceId)
                    }
                } else if (activeUtteranceId.get() == finalUtteranceId) {
                    speakViaStandardEngine(engine, chunks, finalUtteranceId)
                }
            }
            return
        }

        speakWaveJob?.cancel()
        speakWaveJob = scope.launch {
            var phase = 0f
            while (isActive.get() && isSpeaking.get()) {
                phase += 0.45f
                val wave = (0.35f + 0.48f * kotlin.math.abs(kotlin.math.sin(phase))).coerceIn(0.15f, 0.94f)
                onAssistantLevel(wave)
                delay(70L)
            }
            onAssistantLevel(0f)
        }

        // Watchdog ensures TTS never stalls the 24/7 loop even if an OEM engine drops callbacks
        ttsWatchdogJob?.cancel()
        val expectedMs = maxOf(10_000L, spokenText.length * 145L)
        ttsWatchdogJob = scope.launch {
            delay(expectedMs)
            if (activeUtteranceId.get() == finalUtteranceId && isSpeaking.get()) {
                Log.w(TAG, "TTS completion watchdog fired; resuming listening")
                finishSpeechAndContinue(finalUtteranceId)
            }
        }

        speakViaStandardEngine(engine, chunks, finalUtteranceId)
    }

    private fun speakViaStandardEngine(
        engine: TextToSpeech,
        chunks: List<String>,
        finalUtteranceId: String
    ) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}

            override fun onDone(id: String?) {
                if (id == finalUtteranceId) {
                    finishSpeechAndContinue(id)
                }
            }

            override fun onStop(id: String?, interrupted: Boolean) {
                if (id == finalUtteranceId) {
                    finishSpeechAndContinue(id)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                if (id == finalUtteranceId) {
                    finishSpeechAndContinue(id)
                }
            }
        })

        mainHandler.post {
            applyFemaleTtsVoice(engine)
            var allQueued = true
            chunks.forEachIndexed { index, chunk ->
                val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val uid = if (index == chunks.lastIndex) finalUtteranceId else "${finalUtteranceId}_$index"
                val res = runCatching {
                    engine.speak(chunk, queueMode, null, uid)
                }.getOrDefault(TextToSpeech.ERROR)
                if (res != TextToSpeech.SUCCESS) {
                    allQueued = false
                }
            }
            if (!allQueued) {
                Log.w(TAG, "TextToSpeech.speak failed to queue one or more chunks")
                finishSpeechAndContinue(finalUtteranceId)
            }
        }
    }

    private fun splitForTts(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val end = (start + maxLen).coerceAtMost(text.length)
            if (end == text.length) {
                result.add(text.substring(start).trim())
                break
            }
            val splitAt = text.lastIndexOfAny(charArrayOf('।', '.', '?', '!', '\n', ' '), startIndex = end - 1)
                .takeIf { it > start + maxLen / 2 } ?: end
            result.add(text.substring(start, splitAt).trim())
            start = splitAt
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return result.filter { it.isNotEmpty() }.ifEmpty { listOf(text.take(maxLen)) }
    }

    companion object {
        /**
         * Scores Bengali Android TTS voices so confirmed FEMALE voices (-bnf, -a, -c, female features)
         * ALWAYS beat MALE voices (-bnd, -bnm, -bin, -b, -d) across bn-IN and bn-BD packs.
         */
        internal fun scoreFemaleBengaliVoice(
            voiceName: String,
            countryCode: String,
            isNetworkRequired: Boolean,
            features: Set<String>? = null
        ): Int {
            val lower = voiceName.lowercase()
            val featLower = features?.joinToString(" ")?.lowercase().orEmpty()

            val femaleHints = listOf(
                "bnf", "bna", "bnc", "bnn", "-a-", "-c-", "female", "woman", "girl",
                "wavenet-a", "wavenet-c", "standard-a", "standard-c",
                "neural2-a", "neural2-c", "f00", "nabanita", "tanisha",
                "priya", "pooja", "ananya", "neha", "maya", "tara", "rhea", "nisha"
            )
            val maleHints = listOf(
                "bnd", "bnm", "bin", "bnx", "bmb", "-b-", "-d-", "male", "man", "boy",
                "wavenet-b", "wavenet-d", "standard-b", "standard-d",
                "neural2-b", "neural2-d", "m00", "pradeep", "bashkar",
                "sagar", "amit", "arjun", "rahul", "rohan", "kabir", "vijay", "hemant"
            )

            var score = 0
            if (featLower.contains("female")) score += 600
            if (featLower.contains("male") && !featLower.contains("female")) score -= 700
            if (femaleHints.any { lower.contains(it) }) score += 550
            if (maleHints.any { lower.contains(it) } && !femaleHints.any { lower.contains(it) }) score -= 650
            if (!isNetworkRequired) score += 30
            if (countryCode.equals("BD", ignoreCase = true)) score += 25
            if (countryCode.equals("IN", ignoreCase = true)) score += 20
            return score
        }

        /**
         * Scores Android TTS voices for any language ("bn", "en", etc.), strictly penalizing male voices.
         */
        fun scoreFemaleVoice(
            voiceName: String,
            countryCode: String,
            isNetworkRequired: Boolean,
            features: Set<String>? = null,
            languageCode: String = "bn"
        ): Int {
            if (languageCode.equals("bn", ignoreCase = true) || languageCode.equals("ben", ignoreCase = true)) {
                return scoreFemaleBengaliVoice(voiceName, countryCode, isNetworkRequired, features)
            }
            val lower = voiceName.lowercase()
            val featLower = features?.joinToString(" ")?.lowercase().orEmpty()
            val femaleHints = listOf(
                "female", "woman", "girl", "sfg", "tpf", "iob", "iog", "tpc",
                "aria", "jenny", "sonia", "emma", "amy", "maya", "zira", "samantha",
                "victoria", "karen", "moira", "tessa", "neerja", "swara", "kalpana",
                "wavenet-c", "wavenet-e", "wavenet-f", "neural2-c", "neural2-e", "neural2-f"
            )
            val maleHints = listOf(
                "male", "man", "boy", "tpd", "iol", "iom", "david", "mark", "guy",
                "ryan", "eric", "brian", "christopher", "george", "daniel", "rishi",
                "pradeep", "bashkar", "hemant", "wavenet-b", "wavenet-d", "neural2-b", "neural2-d"
            )
            var score = 0
            if (featLower.contains("female")) score += 600
            if (featLower.contains("male") && !featLower.contains("female")) score -= 700
            if (femaleHints.any { lower.contains(it) }) score += 550
            if (maleHints.any { lower.contains(it) } && !femaleHints.any { lower.contains(it) }) score -= 650
            if (!isNetworkRequired) score += 30
            if (countryCode.equals("US", ignoreCase = true)) score += 20
            if (countryCode.equals("GB", ignoreCase = true) || countryCode.equals("IN", ignoreCase = true)) score += 15
            return score
        }

        /**
         * Centralized female-only TTS voice selector used across the entire app.
         * NEVER assigns a confirmed male voice (score < 0). If no female voice pack exists on-device,
         * applies a sweet feminine pitch boost so the voice stays unmistakably female.
         */
        fun applyBestFemaleVoice(
            engine: TextToSpeech,
            languageCode: String = "bn",
            desiredPitch: Float = 1.32f,
            fallbackPitchWhenUnconfirmed: Float = 1.44f,
            speechRate: Float = 1.02f
        ): Boolean {
            return runCatching {
                val isBn = languageCode.equals("bn", ignoreCase = true) || languageCode.equals("ben", ignoreCase = true)
                val matching = engine.voices?.filter { v ->
                    val lang = v.locale.language
                    if (isBn) lang.equals("bn", ignoreCase = true) || lang.equals("ben", ignoreCase = true)
                    else lang.equals(languageCode, ignoreCase = true)
                }.orEmpty()

                val scored = matching.map { voice ->
                    voice to scoreFemaleVoice(
                        voiceName = voice.name,
                        countryCode = voice.locale.country,
                        isNetworkRequired = voice.isNetworkConnectionRequired,
                        features = voice.features,
                        languageCode = languageCode
                    )
                }

                // Strictly exclude confirmed male voices (score < 0)
                val bestNonMale = scored.filter { it.second >= 0 }.maxByOrNull { it.second }
                val confirmedFemale = bestNonMale != null && bestNonMale.second >= 400

                if (bestNonMale != null) {
                    val chosen = bestNonMale.first
                    engine.setLanguage(chosen.locale)
                    engine.voice = chosen
                    Log.d(TAG, "Selected female TTS voice=${chosen.name} locale=${chosen.locale} score=${bestNonMale.second}")
                } else {
                    if (isBn) {
                        val bdRes = engine.setLanguage(Locale("bn", "BD"))
                        if (bdRes == TextToSpeech.LANG_MISSING_DATA || bdRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                            engine.setLanguage(Locale("bn", "IN"))
                        }
                    } else {
                        engine.setLanguage(Locale.US)
                    }
                    Log.d(TAG, "No non-male $languageCode voice pack found; applying feminine pitch boost=$fallbackPitchWhenUnconfirmed")
                }

                val targetPitch = if (confirmedFemale) {
                    desiredPitch.coerceIn(1.10f, 1.65f)
                } else {
                    fallbackPitchWhenUnconfirmed.coerceIn(1.36f, 1.65f)
                }
                engine.setPitch(targetPitch)
                engine.setSpeechRate(speechRate.coerceIn(0.82f, 1.32f))
                confirmedFemale
            }.getOrDefault(false)
        }

        /**
         * Initializes TextToSpeech preferring Google TTS (which ships high-quality female Bengali/English packs).
         */
        fun createPreferredFemaleTts(
            context: Context,
            onReady: (TextToSpeech?) -> Unit
        ): TextToSpeech {
            val appCtx = context.applicationContext
            val hasGoogleTts = runCatching {
                appCtx.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
                true
            }.getOrDefault(false)

            var ref: TextToSpeech? = null
            if (hasGoogleTts) {
                ref = TextToSpeech(
                    appCtx,
                    { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            onReady(ref)
                        } else {
                            runCatching { ref?.shutdown() }
                            var fallbackRef: TextToSpeech? = null
                            fallbackRef = TextToSpeech(appCtx) { s2 ->
                                onReady(if (s2 == TextToSpeech.SUCCESS) fallbackRef else null)
                            }
                            ref = fallbackRef
                        }
                    },
                    GOOGLE_TTS_PACKAGE
                )
            } else {
                ref = TextToSpeech(appCtx) { s2 ->
                    onReady(if (s2 == TextToSpeech.SUCCESS) ref else null)
                }
            }
            return ref!!
        }

        /**
         * Safely normalizes quiet 16-bit signed mono PCM speech toward a healthy ASR level
         * without distorting loud speech or magnifying dead silence.
         */
        internal fun normalizePcmForAsr(pcmBytes: ByteArray): ByteArray {
            if (pcmBytes.size < 2) return pcmBytes
            val sampleCount = pcmBytes.size / 2
            var maxAbs = 0
            for (i in 0 until sampleCount) {
                val lo = pcmBytes[i * 2].toInt() and 0xFF
                val hi = pcmBytes[i * 2 + 1].toInt()
                val s = (hi shl 8) or lo
                val abs = kotlin.math.abs(s)
                if (abs > maxAbs) maxAbs = abs
            }
            if (maxAbs < 250 || maxAbs >= 16000) return pcmBytes

            val gain = minOf(3.5f, 21000f / maxAbs.toFloat())
            val out = ByteArray(pcmBytes.size)
            for (i in 0 until sampleCount) {
                val lo = pcmBytes[i * 2].toInt() and 0xFF
                val hi = pcmBytes[i * 2 + 1].toInt()
                val s = (hi shl 8) or lo
                val scaled = (s * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out[i * 2] = (scaled and 0xFF).toByte()
                out[i * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
            }
            return out
        }

        /**
         * Encodes 16-bit signed mono PCM audio into a standard 44-byte RIFF/WAVE payload.
         */
        internal fun buildWavBytes(pcmBytes: ByteArray, sampleRate: Int = VAD_SAMPLE_RATE): ByteArray {
            val totalDataLen = pcmBytes.size + 36
            val channels = 1
            val bitsPerSample = 16
            val byteRate = sampleRate * channels * bitsPerSample / 8
            val blockAlign = channels * bitsPerSample / 8

            val header = ByteArray(44)
            // RIFF chunk descriptor
            header[0] = 'R'.code.toByte()
            header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte()
            header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xff).toByte()
            header[5] = ((totalDataLen shr 8) and 0xff).toByte()
            header[6] = ((totalDataLen shr 16) and 0xff).toByte()
            header[7] = ((totalDataLen shr 24) and 0xff).toByte()
            header[8] = 'W'.code.toByte()
            header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte()
            header[11] = 'E'.code.toByte()
            // fmt sub-chunk
            header[12] = 'f'.code.toByte()
            header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte()
            header[15] = ' '.code.toByte()
            header[16] = 16 // Subchunk1Size for PCM
            header[17] = 0
            header[18] = 0
            header[19] = 0
            header[20] = 1 // AudioFormat = 1 (PCM)
            header[21] = 0
            header[22] = channels.toByte()
            header[23] = 0
            header[24] = (sampleRate and 0xff).toByte()
            header[25] = ((sampleRate shr 8) and 0xff).toByte()
            header[26] = ((sampleRate shr 16) and 0xff).toByte()
            header[27] = ((sampleRate shr 24) and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = blockAlign.toByte()
            header[33] = 0
            header[34] = bitsPerSample.toByte()
            header[35] = 0
            // data sub-chunk
            header[36] = 'd'.code.toByte()
            header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte()
            header[39] = 'a'.code.toByte()
            header[40] = (pcmBytes.size and 0xff).toByte()
            header[41] = ((pcmBytes.size shr 8) and 0xff).toByte()
            header[42] = ((pcmBytes.size shr 16) and 0xff).toByte()
            header[43] = ((pcmBytes.size shr 24) and 0xff).toByte()

            return ByteArray(44 + pcmBytes.size).apply {
                System.arraycopy(header, 0, this, 0, 44)
                System.arraycopy(pcmBytes, 0, this, 44, pcmBytes.size)
            }
        }
    }
}
