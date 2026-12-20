package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.local.OwnerVoiceProfile
import com.example.voice.OwnerVoiceVerifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

private const val TAG = "WakeWordDetector"
private const val SAMPLE_RATE = 16000
private const val RING_BUFFER_BYTES = SAMPLE_RATE * 2 * 2 // 2 seconds of 16kHz 16-bit mono PCM

/**
 * Local AudioRecord energy monitor + Bengali/English SpeechRecognizer wake-word verification
 * with optional on-device OwnerVoiceVerifier check.
 */
class WakeWordDetector(
    private val context: Context,
    private val shouldVerifyOwnerVoice: () -> Boolean = { false },
    private val ownerVoiceProfileProvider: () -> OwnerVoiceProfile? = { null },
    private val onWakeWordDetected: () -> Unit,
    private val onOwnerVoiceRejected: (String) -> Unit = {},
    private val onEnergyUpdate: (Float) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isRunning = AtomicBoolean(false)
    private val isCheckingSpeech = AtomicBoolean(false)

    private var monitorJob: Job? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var recognizerAttemptCount = 0

    private val ringBuffer = ByteArray(RING_BUFFER_BYTES)
    private var ringWritePos = 0
    private var ringFilled = 0

    private val wakeKeywords = listOf(
        "বৃষ্টি", "হেই বৃষ্টি", "এই বৃষ্টি", "ওই বৃষ্টি", "শুনো বৃষ্টি", "হ্যালো বৃষ্টি",
        "brsti", "brishti", "bristi", "hey brsti", "hi brsti", "ok brsti",
        "hey brishti", "hi brishti", "hey bristi", "brstiai"
    )

    fun start() {
        if (isRunning.getAndSet(true)) return
        monitorJob = scope.launch {
            runMonitorLoop()
        }
    }

    fun stop() {
        isRunning.set(false)
        monitorJob?.cancel()
        monitorJob = null
        mainHandler.post {
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
        onEnergyUpdate(0f)
    }

    private fun appendToRingBuffer(chunk: ByteArray, length: Int) {
        synchronized(ringBuffer) {
            for (i in 0 until length) {
                ringBuffer[ringWritePos] = chunk[i]
                ringWritePos = (ringWritePos + 1) % RING_BUFFER_BYTES
                if (ringFilled < RING_BUFFER_BYTES) ringFilled++
            }
        }
    }

    private fun snapshotRingBuffer(): ByteArray {
        synchronized(ringBuffer) {
            if (ringFilled == 0) return ByteArray(0)
            val result = ByteArray(ringFilled)
            val start = if (ringFilled < RING_BUFFER_BYTES) 0 else ringWritePos
            val firstPart = minOf(ringFilled, RING_BUFFER_BYTES - start)
            System.arraycopy(ringBuffer, start, result, 0, firstPart)
            if (firstPart < ringFilled) {
                System.arraycopy(ringBuffer, 0, result, firstPart, ringFilled - firstPart)
            }
            return result
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runMonitorLoop() {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        while (coroutineContext.isActive && isRunning.get()) {
            if (isCheckingSpeech.get()) {
                delay(120L)
                continue
            }

            var recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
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
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 2
                    )
                }.getOrNull()
            }

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                delay(1000L)
                continue
            }

            val buf = ByteArray(1600)
            var speechFrames = 0
            try {
                recorder.startRecording()
                while (coroutineContext.isActive && isRunning.get() && !isCheckingSpeech.get()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        appendToRingBuffer(buf, read)
                        val energy = computeLevel(buf, read)
                        onEnergyUpdate(energy)
                        if (energy > 0.045f) {
                            speechFrames++
                            if (speechFrames >= 2) {
                                break
                            }
                        } else {
                            speechFrames = (speechFrames - 1).coerceAtLeast(0)
                        }
                    } else {
                        delay(50L)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord monitor paused", e)
            } finally {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                    recorder.release()
                }
            }

            if (coroutineContext.isActive && isRunning.get() && speechFrames >= 2) {
                verifyWakeWordWithSpeechRecognizer()
            }
        }
    }

    private suspend fun verifyWakeWordWithSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.d(TAG, "On-device SpeechRecognizer unavailable on this device.")
            delay(600L)
            return
        }
        isCheckingSpeech.set(true)
        mainHandler.post {
            if (!isRunning.get()) {
                isCheckingSpeech.set(false)
                return@post
            }
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(partialResults: Bundle?) {
                        checkResults(partialResults)
                    }
                    override fun onResults(results: Bundle?) {
                        checkResults(results)
                        isCheckingSpeech.set(false)
                    }
                    override fun onError(error: Int) {
                        isCheckingSpeech.set(false)
                    }
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val useEnglish = (recognizerAttemptCount % 3 == 2)
                recognizerAttemptCount++
                val targetLocale = if (useEnglish) "en-US" else "bn-BD"
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLocale)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLocale)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.w(TAG, "SpeechRecognizer check failed", e)
                isCheckingSpeech.set(false)
            }
        }

        var waited = 0L
        while (isCheckingSpeech.get() && waited < 4000L && isRunning.get()) {
            delay(120L)
            waited += 120L
        }
        if (isCheckingSpeech.getAndSet(false)) {
            mainHandler.post { runCatching { speechRecognizer?.cancel() } }
        }
    }

    private fun checkResults(bundle: Bundle?) {
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        val hit = matches.any { candidate ->
            val norm = candidate.lowercase().trim()
            wakeKeywords.any { kw -> norm.contains(kw) }
        }
        if (hit && isRunning.get()) {
            val verifyEnabled = shouldVerifyOwnerVoice()
            val profile = ownerVoiceProfileProvider()
            if (verifyEnabled && profile != null && profile.isEnrolled) {
                val pcmSnapshot = snapshotRingBuffer()
                val verification = OwnerVoiceVerifier.verifyAudioBuffer(pcmSnapshot, profile)
                if (!verification.matched) {
                    Log.i(TAG, "Wake word heard but rejected by OwnerVoiceVerifier: ${verification.reason}")
                    onOwnerVoiceRejected(verification.reason)
                    return
                }
                Log.i(TAG, "Owner voice verified (${verification.similarityPercent}%), waking BRSTI")
            }
            Log.i(TAG, "Wake word detected from matches: $matches")
            stop()
            onWakeWordDetected()
        }
    }

    private fun computeLevel(pcm: ByteArray, length: Int): Float {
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
        return ((sqrt(sum / count) / 9000.0).toFloat()).coerceIn(0f, 1f)
    }
}
