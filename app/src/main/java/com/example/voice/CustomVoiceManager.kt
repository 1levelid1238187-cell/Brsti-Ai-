package com.example.voice

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.ai.FallbackVoicePipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

private const val TAG = "CustomVoiceManager"
private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"

data class UploadedVoiceAnalysis(
    val storedFilePath: String,
    val displayName: String,
    val detectedPitchHz: Float,
    val recommendedTtsPitch: Float,
    val recommendedSpeechRate: Float = 1.04f
)

/**
 * Imports user-selected audio via Android Storage Access Framework (zero storage permissions needed),
 * decodes 16-bit & Float PCM via MediaExtractor/MediaCodec to extract vocal pitch + cadence,
 * and supports both raw audio preview and synthesized BRSTI voice testing.
 */
object CustomVoiceManager {

    private var previewPlayer: MediaPlayer? = null
    private var testTts: TextToSpeech? = null
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }

    suspend fun importAndAnalyzeAudio(
        context: Context,
        uri: Uri
    ): Result<UploadedVoiceAnalysis> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }?.takeIf { it.isNotBlank() } ?: "brsti_custom_voice.audio"

            val destFile = File(context.filesDir, "brsti_custom_voice_sample")
            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("অডিও ফাইল পড়া যায়নি।")

            if (!destFile.exists() || destFile.length() < 128L) {
                throw IllegalStateException("অডিও ফাইলটি খালি বা অকার্যকর।")
            }

            val (detectedHz, ttsPitch, recSpeed) = analyzeVoiceFileProfile(destFile)
            UploadedVoiceAnalysis(
                storedFilePath = destFile.absolutePath,
                displayName = displayName,
                detectedPitchHz = detectedHz,
                recommendedTtsPitch = ttsPitch,
                recommendedSpeechRate = recSpeed
            )
        }
    }

    fun playPreview(
        filePath: String,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stopPreview()
        val file = File(filePath)
        if (!file.exists()) {
            onError("আপলোড করা ভয়েস ফাইলটি পাওয়া যায়নি।")
            return
        }
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPreview()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPreview()
                    onError("অডিও চালানো যায়নি।")
                    true
                }
                prepare()
                start()
            }
            previewPlayer = player
        }.onFailure { err ->
            stopPreview()
            onError(err.localizedMessage ?: "অডিও চালানো যায়নি।")
        }
    }

    fun speakBrstiSynthesizedSample(
        context: Context,
        ownerName: String,
        pitchMultiplier: Float,
        speedMultiplier: Float,
        isPoojaPreset: Boolean = false,
        onStarted: () -> Unit = {},
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val cleanOwner = ownerName.ifBlank { "বস" }
        val sampleLine = if (isPoojaPreset) {
            "হেই $cleanOwner! আমি তোমার পূজা কণ্ঠের মিষ্টি বৃষ্টি! বলো না আজ তোমার কী সাহায্য করব?"
        } else {
            "হেই $cleanOwner! আমি বৃষ্টি, এখন আমি ঠিক এই নতুন কণ্ঠে তোমার সাথে কথা বলছি!"
        }
        speakTextWithVoiceSettings(
            context = context,
            text = sampleLine,
            pitchMultiplier = pitchMultiplier,
            speedMultiplier = speedMultiplier,
            useModulationTrack = true,
            onStarted = onStarted,
            onComplete = onComplete,
            onError = onError
        )
    }

    fun speakTextWithVoiceSettings(
        context: Context,
        text: String,
        pitchMultiplier: Float,
        speedMultiplier: Float,
        useModulationTrack: Boolean,
        onStarted: () -> Unit = {},
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        stopPreview()
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            onComplete()
            return
        }
        onStarted()
        val appCtx = context.applicationContext

        if (com.example.ai.GroqElevenLabsRuntime.isElevenLabsActive()) {
            scope.launch {
                val played = com.example.ai.GroqElevenLabsRuntime.speakWithElevenLabs(
                    context = appCtx,
                    text = cleanText
                )
                if (played) {
                    onComplete()
                } else {
                    speakViaLocalAndroidTts(
                        appCtx = appCtx,
                        cleanText = cleanText,
                        pitchMultiplier = pitchMultiplier,
                        speedMultiplier = speedMultiplier,
                        useModulationTrack = useModulationTrack,
                        onComplete = onComplete,
                        onError = onError
                    )
                }
            }
            return
        }
        speakViaLocalAndroidTts(
            appCtx = appCtx,
            cleanText = cleanText,
            pitchMultiplier = pitchMultiplier,
            speedMultiplier = speedMultiplier,
            useModulationTrack = useModulationTrack,
            onComplete = onComplete,
            onError = onError
        )
    }

    private fun speakViaLocalAndroidTts(
        appCtx: Context,
        cleanText: String,
        pitchMultiplier: Float,
        speedMultiplier: Float,
        useModulationTrack: Boolean,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {

        fun runSpeechWithEngine(engine: TextToSpeech) {
            val safePitch = pitchMultiplier.coerceIn(1.16f, 1.65f)
            val safeSpeed = speedMultiplier.coerceIn(0.88f, 1.32f)
            FallbackVoicePipeline.applyBestFemaleVoice(
                engine = engine,
                languageCode = "bn",
                desiredPitch = safePitch,
                fallbackPitchWhenUnconfirmed = maxOf(safePitch, 1.44f).coerceAtMost(1.65f),
                speechRate = safeSpeed
            )
            scope.launch {
                val played = if (useModulationTrack) {
                    CustomVoiceAudioProcessor.speakModulatedChunk(
                        context = appCtx,
                        tts = engine,
                        text = cleanText,
                        pitchMultiplier = safePitch,
                        speedMultiplier = safeSpeed,
                        onLevel = {}
                    )
                } else {
                    false
                }
                if (played) {
                    onComplete()
                } else {
                    runCatching {
                        engine.setPitch(safePitch)
                        engine.setSpeechRate(safeSpeed)
                        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "brsti_custom_test")
                        onComplete()
                    }.onFailure { err ->
                        onError(err.localizedMessage ?: "কণ্ঠ টেস্ট চালানো যায়নি।")
                    }
                }
            }
        }

        val existing = testTts
        if (existing != null) {
            runSpeechWithEngine(existing)
            return
        }

        val hasGoogle = runCatching {
            appCtx.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
            true
        }.getOrDefault(false)

        if (hasGoogle) {
            testTts = TextToSpeech(appCtx, { status ->
                if (status == TextToSpeech.SUCCESS) {
                    testTts?.let(::runSpeechWithEngine)
                } else {
                    testTts = TextToSpeech(appCtx) { s2 ->
                        if (s2 == TextToSpeech.SUCCESS) {
                            testTts?.let(::runSpeechWithEngine)
                        } else {
                            onError("TTS ইঞ্জিন চালু করা যায়নি।")
                        }
                    }
                }
            }, GOOGLE_TTS_PACKAGE)
        } else {
            testTts = TextToSpeech(appCtx) { s2 ->
                if (s2 == TextToSpeech.SUCCESS) {
                    testTts?.let(::runSpeechWithEngine)
                } else {
                    onError("TTS ইঞ্জিন চালু করা যায়নি।")
                }
            }
        }
    }

    fun stopPreview() {
        CustomVoiceAudioProcessor.stopPlayback()
        com.example.ai.GroqElevenLabsRuntime.stopPlayback()
        runCatching {
            previewPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        previewPlayer = null
    }

    fun deleteStoredVoice(filePath: String) {
        stopPreview()
        if (filePath.isNotBlank()) {
            runCatching { File(filePath).delete() }
        }
    }

    private fun analyzeVoiceFileProfile(file: File): Triple<Float, Float, Float> {
        val decoded = decodeFirstAudioTrackPcm(file, maxDurationMs = 7000L)
        if (decoded == null || decoded.first.size < 4096) {
            return Triple(228f, 1.28f, 1.05f)
        }
        val (pcmShorts, sampleRate) = decoded
        val pitchHz = estimateMedianVocalPitchHz(pcmShorts, sampleRate)
        val recommendedPitch = mapVocalHzToTtsPitch(pitchHz)
        val brightnessSpeed = estimatePreferredSpeed(pcmShorts, sampleRate)
        return Triple(pitchHz, recommendedPitch, brightnessSpeed)
    }

    internal fun mapVocalHzToTtsPitch(detectedPitchHz: Float): Float {
        if (!detectedPitchHz.isFinite() || detectedPitchHz <= 40f) return 1.26f
        // Baseline Bengali female TTS ~195 Hz -> map smoothly inside 0.92f..1.62f
        val ratio = detectedPitchHz / 195f
        return ratio.coerceIn(0.92f, 1.62f)
    }

    private fun estimatePreferredSpeed(samples: ShortArray, sampleRate: Int): Float {
        val frameSize = (sampleRate * 0.025).toInt().coerceIn(200, 1600)
        var voiced = 0
        var total = 0
        var idx = 0
        while (idx + frameSize < samples.size) {
            var sumSq = 0.0
            for (i in 0 until frameSize) {
                val s = samples[idx + i].toDouble() / 32768.0
                sumSq += s * s
            }
            if (sqrt(sumSq / frameSize) > 0.03) voiced++
            total++
            idx += frameSize
        }
        if (total == 0) return 1.04f
        val ratio = voiced.toFloat() / total.toFloat()
        return (0.96f + (ratio * 0.16f)).coerceIn(0.95f, 1.15f)
    }

    private fun decodeFirstAudioTrackPcm(file: File, maxDurationMs: Long): Pair<ShortArray, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return runCatching {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) return@runCatching null

            extractor.selectTrack(audioTrackIdx)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            var sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else 1
            var pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                audioFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)
            ) {
                audioFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val pcmOut = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
            val maxBytes = ((sampleRate * bytesPerSample * channels) * (maxDurationMs / 1000.0))
                .toInt()
                .coerceAtLeast(32000)

            while (!outputDone && pcmOut.size() < maxBytes) {
                if (!inputDone) {
                    val inIdx = codec!!.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec!!.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec!!.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec!!.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec!!.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec!!.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)
                        ) {
                            pcmEncoding = newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec!!.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec!!.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val raw = pcmOut.toByteArray()
            val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val frameCount = raw.size / (4 * channels)
                val mono = ShortArray(frameCount)
                for (i in 0 until frameCount) {
                    var sum = 0.0
                    for (c in 0 until channels) {
                        val f = bb.float
                        if (f.isFinite()) sum += f.coerceIn(-1f, 1f)
                    }
                    mono[i] = ((sum / channels) * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                mono to sampleRate
            } else {
                val frameCount = raw.size / (2 * channels)
                val mono = ShortArray(frameCount)
                for (i in 0 until frameCount) {
                    var sum = 0
                    for (c in 0 until channels) {
                        sum += bb.short.toInt()
                    }
                    mono[i] = (sum / channels).toShort()
                }
                mono to sampleRate
            }
        }.onFailure {
            Log.w(TAG, "Audio pitch decode fallback: ${it.localizedMessage}")
        }.also {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }.getOrNull()
    }

    private fun estimateMedianVocalPitchHz(samples: ShortArray, sampleRate: Int): Float {
        val frameSize = (sampleRate * 0.032).toInt().coerceIn(256, 2048)
        val step = frameSize / 2
        val minLag = (sampleRate / 420).coerceAtLeast(20)
        val maxLag = (sampleRate / 85).coerceAtMost(frameSize - 2)
        if (maxLag <= minLag) return 220f

        val pitches = mutableListOf<Float>()
        var offset = 0
        while (offset + frameSize < samples.size) {
            var energy = 0.0
            for (i in 0 until frameSize) {
                val s = samples[offset + i].toDouble() / 32768.0
                energy += s * s
            }
            val rms = sqrt(energy / frameSize)
            if (rms > 0.020) {
                var bestLag = -1
                var bestCorr = 0.0
                for (lag in minLag..maxLag) {
                    var num = 0.0
                    var denA = 0.0
                    var denB = 0.0
                    for (i in 0 until (frameSize - lag)) {
                        val a = samples[offset + i].toDouble()
                        val b = samples[offset + i + lag].toDouble()
                        num += a * b
                        denA += a * a
                        denB += b * b
                    }
                    val denom = sqrt(denA * denB)
                    val normCorr = if (denom > 1e-6) num / denom else 0.0
                    if (normCorr > bestCorr) {
                        bestCorr = normCorr
                        bestLag = lag
                    }
                }
                if (bestLag > 0 && bestCorr > 0.42 && abs(sampleRate.toFloat() / bestLag) in 80f..420f) {
                    pitches.add(sampleRate.toFloat() / bestLag)
                }
            }
            offset += step
        }

        if (pitches.isEmpty()) return 228f
        pitches.sort()
        return pitches[pitches.size / 2]
    }
}
