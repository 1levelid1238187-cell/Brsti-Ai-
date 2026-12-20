package com.example.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Log
import com.example.data.local.BrstiSettings
import com.example.data.local.MemoryPreferenceEntity
import com.example.device.DeviceActionExecutor
import com.example.ui.state.AssistantMood
import com.example.ui.state.ConnectionStatus
import com.example.ui.state.EmotionTone
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveServerToolCallCancellation
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.LiveSessionResumptionUpdate
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServiceConnectionHandshakeFailedException
import com.google.firebase.ai.type.SessionResumptionConfig
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

private const val TAG = "GeminiLiveManager"
private const val PRIMARY_LIVE_MODEL = "gemini-3.1-flash-live-preview"
private const val INPUT_SAMPLE_RATE = 16000
private const val OUTPUT_SAMPLE_RATE = 24000

private enum class LiveSetupProfile {
    FULL_WITH_TRANSCRIPTION,
    CORE_TOOLS_CLEAN,
    MINIMAL_AUDIO_ONLY
}

@OptIn(PublicPreviewAPI::class)
class GeminiLiveManager(
    private val context: Context,
    private val deviceActionExecutor: DeviceActionExecutor,
    private val securityStore: com.example.data.local.UserSecurityStore =
        com.example.data.local.UserSecurityStore(context.applicationContext)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _mood = MutableStateFlow(AssistantMood.WAITING)
    val mood: StateFlow<AssistantMood> = _mood.asStateFlow()

    private val _emotionTone = MutableStateFlow(EmotionTone.PLAYFUL)
    val emotionTone: StateFlow<EmotionTone> = _emotionTone.asStateFlow()

    private val _userAudioLevel = MutableStateFlow(0f)
    val userAudioLevel: StateFlow<Float> = _userAudioLevel.asStateFlow()

    private val _assistantAudioLevel = MutableStateFlow(0f)
    val assistantAudioLevel: StateFlow<Float> = _assistantAudioLevel.asStateFlow()

    private val _inputTranscript = MutableStateFlow("")
    val inputTranscript: StateFlow<String> = _inputTranscript.asStateFlow()

    private val _outputTranscript = MutableStateFlow("")
    val outputTranscript: StateFlow<String> = _outputTranscript.asStateFlow()

    private val _activeToolLabel = MutableStateFlow<String?>(null)
    val activeToolLabel: StateFlow<String?> = _activeToolLabel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _abuseEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val abuseEvents: SharedFlow<String> = _abuseEvents.asSharedFlow()

    private var liveSession: LiveSession? = null
    private var sessionJob: Job? = null
    private var audioCaptureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private var playbackChannel = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private val isIntentionalStop = AtomicBoolean(false)
    private val isSessionActive = AtomicBoolean(false)
    private val isNetworkAvailable = AtomicBoolean(true)
    private val isFallbackVoiceActive = AtomicBoolean(false)
    @Volatile
    private var liveHandshakeRejectedThisProcess = false
    private var activeSessionHandle: String? = null
    private var lastSettings: BrstiSettings = BrstiSettings()
    private var lastMemories: List<MemoryPreferenceEntity> = emptyList()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastVideoSentMs: Long = 0L
    private var lastScreenSentMs: Long = 0L
    @Volatile
    private var isScreenSharingActive: Boolean = false

    private val userTranscriptBuffer = StringBuilder()
    private val modelTranscriptBuffer = StringBuilder()

    private val fallbackPipeline by lazy {
        FallbackVoicePipeline(
            context = context,
            deviceActionExecutor = deviceActionExecutor,
            onMood = { _mood.value = it },
            onStatus = { _connectionStatus.value = it },
            onUserLevel = { _userAudioLevel.value = it },
            onAssistantLevel = { _assistantAudioLevel.value = it },
            onInputText = {
                _inputTranscript.value = it
                detectEmotionFromText(it)
            },
            onOutputText = { _outputTranscript.value = it },
            onToolLabel = { _activeToolLabel.value = it?.let(::humanizeToolName) },
            onError = { _errorMessage.value = it },
            onAbuseDetected = { reason -> _abuseEvents.tryEmit(reason) },
            securityStore = securityStore
        )
    }

    fun isRunning(): Boolean = isSessionActive.get()

    fun startLiveSession(
        settings: BrstiSettings,
        memories: List<MemoryPreferenceEntity>,
        greetingTriggerPrompt: String? = null
    ) {
        if (isSessionActive.getAndSet(true)) return
        isIntentionalStop.set(false)
        isFallbackVoiceActive.set(false)
        lastSettings = settings
        lastMemories = memories
        _errorMessage.value = null
        ensureSpeakerphoneAudioMode()
        registerNetworkMonitor()

        sessionJob = scope.launch {
            connectWithRetry(greetingTriggerPrompt)
        }
    }

    fun updateSettingsSnapshot(settings: BrstiSettings, memories: List<MemoryPreferenceEntity>) {
        val modulatedVoiceNow = settings.shouldUseModulatedVoice()
        val ownerVoiceGuardNow = settings.effectiveVoiceVerifyEnabled &&
            settings.ownerVoiceProfile?.isEnrolled == true
        lastSettings = settings
        lastMemories = memories
        if (isFallbackVoiceActive.get()) {
            fallbackPipeline.updateSettings(settings, memories)
        } else if ((modulatedVoiceNow || ownerVoiceGuardNow) && isSessionActive.get() && !isIntentionalStop.get()) {
            // Seamlessly switch to turn-verified voice pipeline so Pooja/Custom voice or Owner Voice Guardian takes effect immediately
            scope.launch {
                runCatching { liveSession?.stopReceiving() }
                runCatching { liveSession?.close() }
                liveSession = null
                activateReliableVoiceFallback(null)
            }
        }
    }

    fun onAppCheckTokenVerified() {
        liveHandshakeRejectedThisProcess = false
        _errorMessage.value = null
        fallbackPipeline.onAppCheckTokenVerified()
    }

    /**
     * Streams a live camera frame (recommended ~768x768 JPEG at 1 FPS) during Video Call.
     */
    fun sendLiveVideoFrame(jpegBytes: ByteArray) {
        if (!isSessionActive.get() || isIntentionalStop.get()) return
        val now = System.currentTimeMillis()
        if (now - lastVideoSentMs < 900L) return
        lastVideoSentMs = now

        if (isFallbackVoiceActive.get()) {
            fallbackPipeline.updateCameraFrame(jpegBytes)
            return
        }

        val session = liveSession ?: return
        if (session.isClosed()) return
        scope.launch {
            runCatching {
                session.sendVideoRealtime(InlineData(jpegBytes, "image/jpeg"))
            }.onFailure { err ->
                Log.w(TAG, "Video frame send skipped: ${err.localizedMessage}")
            }
        }
    }

    /**
     * Streams a live Screen Share frame (~1 FPS) while BRSTI talks and listens across apps.
     */
    fun sendScreenShareFrame(jpegBytes: ByteArray) {
        val now = System.currentTimeMillis()
        if (now - lastScreenSentMs < 900L) return
        lastScreenSentMs = now

        fallbackPipeline.updateScreenFrame(jpegBytes)
        if (!isSessionActive.get() || isIntentionalStop.get() || isFallbackVoiceActive.get()) return

        val session = liveSession ?: return
        if (session.isClosed()) return
        scope.launch {
            runCatching {
                session.sendVideoRealtime(InlineData(jpegBytes, "image/jpeg"))
            }.onFailure { err ->
                Log.w(TAG, "Screen share frame send skipped: ${err.localizedMessage}")
            }
        }
    }

    fun onScreenShareStarted() {
        isScreenSharingActive = true
        fallbackPipeline.setScreenShareActive(true)
        if (isSessionActive.get() && !isIntentionalStop.get()) {
            injectContextNote(
                "System note: The owner just started LIVE SCREEN SHARE! You can now see their phone screen across all apps while talking. Greet them naturally in cute Bengali and let them know you can see their screen."
            )
        }
    }

    fun onScreenShareEnded() {
        isScreenSharingActive = false
        fallbackPipeline.clearScreenFrame()
        if (isSessionActive.get() && !isIntentionalStop.get()) {
            injectContextNote(
                "System note: The owner stopped Live Screen Share and returned to voice-only mode."
            )
        }
    }

    fun clearLiveVideoState() {
        fallbackPipeline.clearCameraFrame()
    }

    private fun ensureSpeakerphoneAudioMode() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    private suspend fun connectWithRetry(greetingTriggerPrompt: String?) {
        var attempt = 0
        var initialPrompt = greetingTriggerPrompt
        val useModulatedVoice = lastSettings.shouldUseModulatedVoice()
        val ownerVoiceGuardActive = lastSettings.effectiveVoiceVerifyEnabled &&
            lastSettings.ownerVoiceProfile?.isEnrolled == true
        if (liveHandshakeRejectedThisProcess || useModulatedVoice || ownerVoiceGuardActive || GroqElevenLabsRuntime.isVoiceOrChatActive()) {
            activateReliableVoiceFallback(initialPrompt)
            return
        }
        val attemptsPlan = listOf(
            PRIMARY_LIVE_MODEL to LiveSetupProfile.CORE_TOOLS_CLEAN,
            PRIMARY_LIVE_MODEL to LiveSetupProfile.MINIMAL_AUDIO_ONLY
        )

        while (isSessionActive.get() && !isIntentionalStop.get()) {
            if (!isNetworkAvailable.get()) {
                _connectionStatus.value = ConnectionStatus.RECONNECTING
                _mood.value = AssistantMood.CONNECTING
                _errorMessage.value = null
                delay(2000L)
                continue
            }

            if (attempt >= attemptsPlan.size) {
                // Real device / server handshake fallback: keep talking via HTTPS Gemini + bn-BD SpeechRecognizer/TTS
                activateReliableVoiceFallback(initialPrompt)
                return
            }

            val (modelName, profile) = attemptsPlan[attempt]
            try {
                _connectionStatus.value = if (attempt == 0) {
                    ConnectionStatus.CONNECTING
                } else {
                    ConnectionStatus.RECONNECTING
                }
                _mood.value = AssistantMood.CONNECTING

                val sysInstruction = BrstiPersonality.buildSystemInstruction(
                    settings = lastSettings,
                    memories = lastMemories,
                    customRules = securityStore.getRulesList(),
                    secretMoodMode = securityStore.getSecretMoodMode()
                )
                val voiceName = com.example.data.local.SettingsRepository.sanitizeFemaleVoice(lastSettings.assistantVoice)

                val config = when (profile) {
                    LiveSetupProfile.FULL_WITH_TRANSCRIPTION -> liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        speechConfig = SpeechConfig(voice = Voice(voiceName))
                        inputAudioTranscription = AudioTranscriptionConfig()
                        outputAudioTranscription = AudioTranscriptionConfig()
                        realtimeInputConfig = RealtimeInputConfig.builder()
                            .setAutomaticActivityDetection(
                                ActivityDetectionConfig.builder()
                                    .setStartSensitivity(ActivityDetectionConfig.Sensitivity.HIGH)
                                    .setEndSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                                    .setSilenceDurationMs(550)
                                    .build()
                            )
                            .build()
                    }
                    LiveSetupProfile.CORE_TOOLS_CLEAN -> liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        speechConfig = SpeechConfig(voice = Voice(voiceName))
                        inputAudioTranscription = AudioTranscriptionConfig()
                        outputAudioTranscription = AudioTranscriptionConfig()
                    }
                    LiveSetupProfile.MINIMAL_AUDIO_ONLY -> liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        speechConfig = SpeechConfig(voice = Voice(voiceName))
                    }
                }

                val toolsForProfile = when (profile) {
                    LiveSetupProfile.FULL_WITH_TRANSCRIPTION -> BrstiTools.buildAllTools()
                    LiveSetupProfile.CORE_TOOLS_CLEAN -> BrstiTools.buildCoreTools()
                    LiveSetupProfile.MINIMAL_AUDIO_ONLY -> null
                }

                val liveModel = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
                    modelName = modelName,
                    generationConfig = config,
                    tools = toolsForProfile,
                    systemInstruction = content { text(sysInstruction) }
                )

                val session = withTimeout(25_000L) {
                    val handle = activeSessionHandle
                    if (!handle.isNullOrBlank() && profile == LiveSetupProfile.FULL_WITH_TRANSCRIPTION) {
                        liveModel.connect(SessionResumptionConfig(handle))
                    } else {
                        liveModel.connect()
                    }
                }
                liveSession = session
                attempt = 0
                _connectionStatus.value = ConnectionStatus.CONNECTED
                _mood.value = AssistantMood.LISTENING
                _errorMessage.value = null

                startAudioPlaybackLoop()
                // Brief pause so setup frame settles cleanly before streaming mic PCM
                delay(180L)
                startMicrophoneStreamingLoop(session)

                val promptToSend = initialPrompt
                if (!promptToSend.isNullOrBlank()) {
                    session.send(content("user") { text(promptToSend) }, turnComplete = true)
                    initialPrompt = null
                }

                listenToServerMessages(session)

                // Cleanly closed by server -> seamless 24/7 reconnect
                stopAudioLoopsOnly()
                runCatching { liveSession?.close() }
                liveSession = null

                if (isIntentionalStop.get() || !isSessionActive.get()) break
                delay(500L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stopAudioLoopsOnly()
                runCatching { liveSession?.close() }
                liveSession = null
                activeSessionHandle = null

                if (isIntentionalStop.get() || !isSessionActive.get()) break

                val isHandshakeRejected = e is ServiceConnectionHandshakeFailedException ||
                    e.message?.contains("Channel was closed by the server", ignoreCase = true) == true

                if (isHandshakeRejected) {
                    Log.w(
                        TAG,
                        "Live WebSocket handshake closed by server ($modelName, $profile); switching directly to hybrid HTTPS voice pipeline."
                    )
                    liveHandshakeRejectedThisProcess = true
                    activateReliableVoiceFallback(initialPrompt)
                    return
                } else {
                    Log.w(TAG, "Live session attempt $attempt failed ($modelName, $profile): ${e.localizedMessage}")
                    attempt++
                    _connectionStatus.value = ConnectionStatus.RECONNECTING
                    _mood.value = AssistantMood.CONNECTING
                    delay(300L)
                }
            }
        }
    }

    private suspend fun activateReliableVoiceFallback(initialPrompt: String?) {
        if (!isSessionActive.get() || isIntentionalStop.get()) return
        Log.i(TAG, "Activating reliable hybrid Bengali voice fallback pipeline")
        stopAudioLoopsOnly()
        delay(280L)
        if (!isSessionActive.get() || isIntentionalStop.get()) return
        isFallbackVoiceActive.set(true)
        _errorMessage.value = null
        fallbackPipeline.start(lastSettings, lastMemories, initialPrompt)
    }

    private suspend fun listenToServerMessages(session: LiveSession) {
        session.receive().collect { message ->
            when (message) {
                is LiveServerContent -> handleServerContent(message)
                is LiveServerToolCall -> handleToolCall(session, message)
                is LiveServerToolCallCancellation -> {
                    Log.d(TAG, "Tool call cancelled by interruption: ${message.functionIds}")
                    _activeToolLabel.value = null
                }
                is LiveSessionResumptionUpdate -> {
                    if (message.resumable == true && !message.newHandle.isNullOrBlank()) {
                        activeSessionHandle = message.newHandle
                    }
                }
                is LiveServerGoAway -> {
                    Log.w(TAG, "Server going away in ${message.timeLeft}; preparing seamless reconnect.")
                    _connectionStatus.value = ConnectionStatus.RECONNECTING
                }
            }
        }
    }

    private fun handleServerContent(contentMsg: LiveServerContent) {
        if (contentMsg.interrupted) {
            flushAudioPlayback()
            modelTranscriptBuffer.clear()
            _assistantAudioLevel.value = 0f
            _mood.value = AssistantMood.LISTENING
            return
        }

        contentMsg.inputTranscription?.text?.let { chunk ->
            if (chunk.isNotBlank()) {
                userTranscriptBuffer.append(chunk)
                val text = userTranscriptBuffer.toString().trim()
                _inputTranscript.value = text
                detectEmotionFromText(text)
                if (!lastSettings.currentSpeakerIsAdmin) {
                    AbuseDetector.detectAbuseReason(text)?.let { reason ->
                        _abuseEvents.tryEmit(reason)
                    }
                }
            }
        }

        contentMsg.outputTranscription?.text?.let { chunk ->
            if (chunk.isNotBlank()) {
                modelTranscriptBuffer.append(chunk)
                _outputTranscript.value = modelTranscriptBuffer.toString().trim()
            }
        }

        val parts = contentMsg.content?.parts.orEmpty()
        var hasAudio = false
        for (part in parts) {
            if (part is InlineDataPart && part.mimeType.startsWith("audio/pcm")) {
                hasAudio = true
                playbackChannel.trySend(part.inlineData)
            }
        }
        if (hasAudio) {
            _mood.value = AssistantMood.SPEAKING
            userTranscriptBuffer.clear()
        }

        if (contentMsg.turnComplete) {
            modelTranscriptBuffer.clear()
            userTranscriptBuffer.clear()
            scope.launch {
                delay(280L)
                if (_mood.value == AssistantMood.SPEAKING) {
                    _assistantAudioLevel.value = 0f
                    _mood.value = AssistantMood.LISTENING
                }
            }
        }
    }

    private suspend fun handleToolCall(session: LiveSession, toolCall: LiveServerToolCall) {
        _mood.value = AssistantMood.THINKING
        val responses = mutableListOf<FunctionResponsePart>()
        for (call in toolCall.functionCalls) {
            _activeToolLabel.value = humanizeToolName(call.name)
            val resultJson = try {
                deviceActionExecutor.execute(call.name, call.args)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tool execution failed for ${call.name}", e)
                kotlinx.serialization.json.buildJsonObject {
                    put("success", kotlinx.serialization.json.JsonPrimitive(false))
                    put("error", kotlinx.serialization.json.JsonPrimitive(e.localizedMessage ?: "Tool failed"))
                }
            }
            responses.add(FunctionResponsePart(call.name, resultJson, call.id))
        }
        _activeToolLabel.value = null
        runCatching { session.sendFunctionResponse(responses) }
            .onFailure { Log.e(TAG, "Failed sending function response", it) }
    }

    @SuppressLint("MissingPermission")
    private fun startMicrophoneStreamingLoop(session: LiveSession) {
        audioCaptureJob?.cancel()
        audioCaptureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            var recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                recorder = runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        INPUT_SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    )
                }.getOrNull()
            }

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord failed to initialize")
                _errorMessage.value = "ফোনের মাইক্রোফোন চালু করা যায়নি।"
                return@launch
            }

            audioRecord = recorder
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = runCatching {
                    AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching {
                    NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
                }.getOrNull()
            }

            val chunkSize = 1280
            val buffer = ByteArray(chunkSize)

            try {
                recorder.startRecording()
                while (isActive && isSessionActive.get() && !isIntentionalStop.get() && !session.isClosed()) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        if (com.example.voice.VoiceMessageSender.isPlayingVoiceNote) {
                            _userAudioLevel.value = 0f
                            continue
                        }
                        val pcmCopy = buffer.copyOf(read)
                        val level = computeRmsLevel(pcmCopy, read)
                        _userAudioLevel.value = level
                        session.sendAudioRealtime(InlineData(pcmCopy, "audio/pcm;rate=16000"))
                    } else if (read < 0) {
                        delay(50L)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Microphone streaming error", e)
            } finally {
                _userAudioLevel.value = 0f
                releaseRecorder()
            }
        }
    }

    private fun startAudioPlaybackLoop() {
        playbackJob?.cancel()
        playbackChannel.close()
        playbackChannel = Channel(Channel.UNLIMITED)

        playbackJob = scope.launch {
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4800)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minBuf * 2)
                .build()

            audioTrack = track
            track.play()

            try {
                for (pcmBytes in playbackChannel) {
                    if (!isActive || isIntentionalStop.get()) break
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        track.play()
                    }
                    _assistantAudioLevel.value = computeRmsLevel(pcmBytes, pcmBytes.size)
                    track.write(pcmBytes, 0, pcmBytes.size)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AudioTrack playback error", e)
            } finally {
                _assistantAudioLevel.value = 0f
                releaseTrack()
            }
        }
    }

    private fun flushAudioPlayback() {
        while (playbackChannel.tryReceive().isSuccess) {
            // drain queued stale audio chunks
        }
        runCatching {
            audioTrack?.let { track ->
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.pause()
                    track.flush()
                    track.play()
                }
            }
        }
    }

    fun sendTextPrompt(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        if (!lastSettings.currentSpeakerIsAdmin) {
            AbuseDetector.detectAbuseReason(trimmed)?.let { reason ->
                _abuseEvents.tryEmit(reason)
                return
            }
        }
        _inputTranscript.value = trimmed
        detectEmotionFromText(trimmed)
        if (isFallbackVoiceActive.get()) {
            fallbackPipeline.submitTextPrompt(trimmed)
            return
        }
        scope.launch {
            val session = liveSession
            if (session != null && !session.isClosed()) {
                _mood.value = AssistantMood.THINKING
                runCatching {
                    session.send(content("user") { text(trimmed) }, turnComplete = true)
                }.onFailure {
                    Log.e(TAG, "Failed sending text turn", it)
                    SharedGeminiRuntime.recordApiError(it.localizedMessage, "LiveText")
                    _errorMessage.value = null
                }
            } else {
                startLiveSession(lastSettings, lastMemories, greetingTriggerPrompt = trimmed)
            }
        }
    }

    fun injectContextNote(note: String) {
        if (isFallbackVoiceActive.get()) {
            fallbackPipeline.submitContextNote(note)
            return
        }
        scope.launch {
            val session = liveSession
            if (session != null && !session.isClosed()) {
                runCatching {
                    session.send(content("user") { text(note) }, turnComplete = true)
                }
            }
        }
    }

    fun stopSession(
        nextMood: AssistantMood = AssistantMood.WAITING,
        nextStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED
    ) {
        isIntentionalStop.set(true)
        isSessionActive.set(false)
        if (isFallbackVoiceActive.getAndSet(false)) {
            fallbackPipeline.stop()
        }
        unregisterNetworkMonitor()
        stopAudioLoopsOnly()
        sessionJob?.cancel()
        sessionJob = null
        scope.launch {
            runCatching { liveSession?.stopReceiving() }
            runCatching { liveSession?.close() }
            liveSession = null
        }
        _userAudioLevel.value = 0f
        _assistantAudioLevel.value = 0f
        _activeToolLabel.value = null
        _mood.value = nextMood
        _connectionStatus.value = nextStatus
    }

    private fun stopAudioLoopsOnly() {
        audioCaptureJob?.cancel()
        audioCaptureJob = null
        playbackJob?.cancel()
        playbackJob = null
        playbackChannel.close()
        releaseRecorder()
        releaseTrack()
    }

    private fun releaseRecorder() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching {
            audioRecord?.let { rec ->
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
                rec.release()
            }
        }
        audioRecord = null
    }

    private fun releaseTrack() {
        runCatching {
            audioTrack?.let { trk ->
                if (trk.playState == AudioTrack.PLAYSTATE_PLAYING) trk.stop()
                trk.flush()
                trk.release()
            }
        }
        audioTrack = null
    }

    private fun registerNetworkMonitor() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                isNetworkAvailable.set(false)
                if (isSessionActive.get() && !isIntentionalStop.get()) {
                    _connectionStatus.value = ConnectionStatus.RECONNECTING
                }
            }

            override fun onAvailable(network: Network) {
                isNetworkAvailable.set(true)
                if (isSessionActive.get() && !isIntentionalStop.get() && !isFallbackVoiceActive.get() &&
                    (_connectionStatus.value == ConnectionStatus.ERROR ||
                        _connectionStatus.value == ConnectionStatus.RECONNECTING)
                ) {
                    _errorMessage.value = null
                    sessionJob?.cancel()
                    sessionJob = scope.launch { connectWithRetry(null) }
                }
            }
        }
        networkCallback = cb
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, cb) }
    }

    private fun unregisterNetworkMonitor() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        networkCallback = null
    }

    private fun computeRmsLevel(pcm: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toDouble()
            sum += sample * sample
            count++
            i += 2
        }
        if (count == 0) return 0f
        val rms = sqrt(sum / count)
        return ((rms / 10000.0).toFloat()).coerceIn(0f, 1f)
    }

    private fun detectEmotionFromText(text: String) {
        val lower = text.lowercase()
        _emotionTone.value = when {
            listOf("sad", "upset", "tired", "খারাপ", "মন খারাপ", "দুঃখ", "ক্লান্ত", "কষ্ট").any { lower.contains(it) } -> EmotionTone.EMPATHETIC
            listOf("awesome", "great", "yay", "love", "দারুণ", "খুশি", "ভালো", "মজা", "বাহ").any { lower.contains(it) } -> EmotionTone.EXCITED
            listOf("angry", "hate", "annoying", "রাগ", "বিরক্ত").any { lower.contains(it) } -> EmotionTone.WARM
            listOf("joke", "funny", "tease", "হাসি", "মজা").any { lower.contains(it) } -> EmotionTone.WITTY
            else -> EmotionTone.PLAYFUL
        }
    }

    private fun humanizeToolName(name: String): String = when (name) {
        "openYouTube" -> "YouTube খোলা হচ্ছে…"
        "openApp" -> "অ্যাপ খোলা হচ্ছে…"
        "openAppSettings" -> "বৃষ্টির সেটিংস খোলা হচ্ছে…"
        "openMapsNavigation" -> "Google Maps খোলা হচ্ছে…"
        "openPlayStore" -> "Play Store খোলা হচ্ছে…"
        "controlMediaPlayback" -> "মিডিয়া কন্ট্রোল হচ্ছে…"
        "adjustVolume" -> "ভলিউম ঠিক করা হচ্ছে…"
        "toggleFlashlight" -> "টর্চলাইট চালু/বন্ধ হচ্ছে…"
        "searchInApp" -> "সার্চ বক্সে লেখা হচ্ছে…"
        "sendVoiceMessage" -> "ভয়েস মেসেজ তৈরি ও পাঠানো হচ্ছে…"
        "openPhotoEditor" -> "ফটো এডিট স্টুডিও খোলা হচ্ছে…"
        "controlScreenLight" -> "স্ক্রিনের আলো ঠিক করা হচ্ছে…"
        "startVideoCall" -> "লাইভ ভিডিও কল চালু হচ্ছে…"
        "requestScreenShare" -> "স্ক্রিন শেয়ার চালু হচ্ছে…"
        "stopScreenShare" -> "স্ক্রিন শেয়ার বন্ধ হচ্ছে…"
        "openWhatsApp", "prepareWhatsAppMessage", "sendWhatsAppMessage" -> "WhatsApp প্রস্তুত হচ্ছে…"
        "makePhoneCall", "searchContact" -> "কন্টাক্ট দেখা হচ্ছে…"
        "prepareSMS", "openSMSApp" -> "SMS প্রস্তুত হচ্ছে…"
        "prepareGmail", "openGmailCompose" -> "ইমেইল প্রস্তুত হচ্ছে…"
        "getWeather" -> "আবহাওয়া দেখা হচ্ছে…"
        "searchInternet" -> "ইন্টারনেট সার্চ চলছে…"
        "calculateMath" -> "হিসাব করা হচ্ছে…"
        "setAlarm" -> "অ্যালার্ম সেট হচ্ছে…"
        "createReminder" -> "রিমাইন্ডার সেভ হচ্ছে…"
        "readNotifications" -> "নোটিফিকেশন পড়া হচ্ছে…"
        "customizeNairaAppearance" -> "বৃষ্টির পোশাক ও সাজ বদলানো হচ্ছে…"
        else -> "কাজ চলছে: $name…"
    }
}
