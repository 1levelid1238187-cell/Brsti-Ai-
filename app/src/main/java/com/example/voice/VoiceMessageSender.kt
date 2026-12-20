package com.example.voice

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.FileProvider
import com.example.ai.FallbackVoicePipeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.roundToInt

private const val TAG = "VoiceMessageSender"
private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"

data class VoiceNoteArtifact(
    val wavFile: File,
    val shareFile: File,
    val shareContentUri: Uri,
    val shareMimeType: String,
    val durationMs: Long
)

/**
 * Synthesizes BRSTI's active sweet female voice (e.g. Pooja / custom tuned preset) into
 * universal playable WAV + AAC .m4a audio and delivers it either as a native live Voice Note via
 * Accessibility mic-hold or as a universal .m4a audio share to WhatsApp, Messenger, Telegram, Imo, etc.
 */
object VoiceMessageSender {

    @Volatile
    var isPlayingVoiceNote: Boolean = false
        private set

    data class ParsedVoiceMessageCommand(
        val spokenText: String,
        val appName: String,
        val recipientName: String
    )

    private val currentChatPronouns = setOf(
        "উনাকে", "উনার", "তাকে", "তার", "ওকে", "ওর", "এনাকে", "একে", "এখানে",
        "তাদের", "তাদেরকে", "him", "her", "them", "this person", "current", "active"
    )

    fun isCurrentChatPronoun(name: String): Boolean {
        val clean = name.trim().lowercase()
        return clean.isEmpty() || currentChatPronouns.contains(clean)
    }

    /**
     * Parses natural Bengali voice commands like:
     * - "উনাকে একটি ভয়েস মেসেজ পাঠাও বল আমি এখন আসছি"
     * - "হোয়াটসঅ্যাপে করিমকে একটা ভয়েস দাও বলো কেমন আছো"
     * - "ভয়েস মেসেজ পাঠাও আমি ব্যস্ত আছি"
     */
    fun parseVoiceMessageCommand(rawText: String): ParsedVoiceMessageCommand? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        val isVoiceIntent = listOf(
            "ভয়েস মেসেজ", "ভয়েস মেসেজ", "ভয়েস নোট", "ভয়েস নোট",
            "ভয়েস পাঠা", "ভয়েস পাঠা", "ভয়েস দাও", "ভয়েস দাও",
            "অডিও মেসেজ", "ভয়েজ মেসেজ", "ভয়েজ মেসেজ", "ভয়েজ পাঠা", "ভয়েজ পাঠা",
            "বয়েস মেসেজ", "বয়েস মেসেজ", "বয়েস পাঠা", "বয়েস পাঠা",
            "বয়ে যেতে পাঠা", "বয়েস দাও", "বয়েস দাও",
            "voice message", "voice note", "audio message"
        ).any { lower.contains(it) }

        if (!isVoiceIntent) return null

        val detectedApp = when {
            lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("whatsapp") -> "WhatsApp"
            lower.contains("মেসেঞ্জার") || lower.contains("messenger") -> "Messenger"
            lower.contains("টেলিগ্রাম") || lower.contains("telegram") -> "Telegram"
            lower.contains("ইমো") || lower.contains("imo") -> "imo"
            lower.contains("ইনস্টা") || lower.contains("ইন্সটা") || lower.contains("instagram") -> "Instagram"
            else -> ""
        }

        // Split spoken content cleanly after delimiters like "বলো যে", "বল যে", "বলো", "বল", "বলে দে", "যে"
        val speechDelimRegex = Regex(
            "(?:ভয়েস মেসেজ|ভয়েস মেসেজ|ভয়েস নোট|ভয়েস নোট|ভয়েস|ভয়েস|বয়েস|বয়েস|ভয়েজ|ভয়েজ|অডিও মেসেজ|মেসেজ|পাঠাও|পাঠিয়ে দাও|পাঠিয়ে দাও|দাও|voice message|voice note)\\s*(?:করে\\s*)?(?:বলো যে|বল যে|বলো|বল|বলে|যে|say|saying|that)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        )
        val delimMatch = speechDelimRegex.find(text)

        val spokenText: String
        val prefixPart: String
        if (delimMatch != null) {
            spokenText = delimMatch.groupValues[1].trim()
            prefixPart = text.substring(0, delimMatch.range.first).trim()
        } else {
            val cleaned = text
                .replace(Regex("(?:নায়রা|নাইরা|বৃষ্টি)\\s*,?"), "")
                .replace("উনাকে", "").replace("তাকে", "").replace("ওকে", "").replace("এনাকে", "").replace("একে", "")
                .replace("একটি", "").replace("একটা", "")
                .replace("ভয়েস মেসেজ", "").replace("ভয়েস মেসেজ", "")
                .replace("ভয়েস নোট", "").replace("ভয়েস নোট", "")
                .replace("ভয়েস পাঠাও", "").replace("ভয়েস পাঠাও", "")
                .replace("ভয়েস দাও", "").replace("ভয়েস দাও", "")
                .replace("বয়েস মেসেজ", "").replace("বয়েস মেসেজ", "")
                .replace("ভয়েজ মেসেজ", "").replace("ভয়েজ মেসেজ", "")
                .replace("বয়ে যেতে পাঠাও", "")
                .replace("অডিও মেসেজ", "").replace(Regex("voice message|voice note", RegexOption.IGNORE_CASE), "")
                .replace("হোয়াটসঅ্যাপে", "").replace("হোয়াটসঅ্যাপে", "")
                .replace("মেসেঞ্জারে", "").replace("টেলিগ্রামে", "").replace("ইমোতে", "")
                .replace("পাঠিয়ে দাও", "").replace("পাঠিয়ে দাও", "")
                .replace("পাঠাও", "").replace("দাও", "")
                .trim()
            spokenText = cleaned
            prefixPart = text
        }

        // Extract recipient only if an actual name with "-কে" / explicit name is present (never pronouns like উনাকে)
        val stopWords = setOf(
            "নায়রা", "নাইরা", "বৃষ্টি", "আমাকে", "আমাদের", "একটি", "একটা", "যেকোনো", "সব",
            "হোয়াটসঅ্যাপে", "হোয়াটসঅ্যাপে", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ",
            "মেসেঞ্জারে", "মেসেঞ্জার", "টেলিগ্রামে", "টেলিগ্রাম", "ইমোতে", "ইমো",
            "ভয়েস", "ভয়েস", "বয়েস", "বয়েস", "ভয়েজ", "ভয়েজ", "মেসেজ", "নোট", "অডিও"
        )
        val recipientMatch = Regex("([\\p{L}\\p{M}a-zA-Z0-9._-]{2,})কে(?=$|[\\s,।?!.])").findAll(prefixPart)
            .map { it.groupValues[1].trim() }
            .firstOrNull { candidate ->
                val fullWithSuffix = "${candidate}কে"
                !isCurrentChatPronoun(candidate) &&
                    !isCurrentChatPronoun(fullWithSuffix) &&
                    !stopWords.contains(candidate.lowercase())
            }.orEmpty()

        val finalSpeech = spokenText.ifBlank { "হ্যালো! আমি বৃষ্টি বলছি!" }
        return ParsedVoiceMessageCommand(
            spokenText = finalSpeech,
            appName = detectedApp,
            recipientName = recipientMatch
        )
    }

    private val messagingAppPackages = mapOf(
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "হোয়াটসঅ্যাপ" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "messenger" to listOf("com.facebook.orca", "com.facebook.mlite"),
        "মেসেঞ্জার" to listOf("com.facebook.orca", "com.facebook.mlite"),
        "telegram" to listOf("org.telegram.messenger", "org.thunderdog.challegram"),
        "টেলিগ্রাম" to listOf("org.telegram.messenger", "org.thunderdog.challegram"),
        "imo" to listOf("com.imo.android.imoim", "com.imo.android.imoimhd"),
        "ইমো" to listOf("com.imo.android.imoim", "com.imo.android.imoimhd"),
        "instagram" to listOf("com.instagram.android"),
        "ইনস্টাগ্রাম" to listOf("com.instagram.android"),
        "viber" to listOf("com.viber.voip")
    )

    fun resolveMessagingPackage(context: Context, appNameOrAlias: String): String? {
        val clean = appNameOrAlias.trim().lowercase()
        if (clean.isEmpty() || clean == "current" || clean == "active" || clean == "এই অ্যাপ") return null
        val pm = context.packageManager

        messagingAppPackages[clean]?.firstOrNull { isInstalled(pm, it) }?.let { return it }
        messagingAppPackages.entries.firstOrNull { (k, _) -> clean.contains(k) }?.value
            ?.firstOrNull { isInstalled(pm, it) }?.let { return it }

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        return apps.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains(clean) || pkg == clean
        }?.activityInfo?.packageName
    }

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            pm.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    suspend fun synthesizeVoiceNoteWav(
        context: Context,
        spokenText: String,
        pitchMultiplier: Float,
        speedMultiplier: Float
    ): Result<VoiceNoteArtifact> = withContext(Dispatchers.IO) {
        val cleanText = spokenText.trim()
        if (cleanText.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("ভয়েস মেসেজের জন্য কথা বা লেখা দিন।"))
        }

        val dir = File(context.cacheDir, "brsti_voice_notes").apply { mkdirs() }
        // Keep cache tidy
        runCatching {
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(12)?.forEach { it.delete() }
        }
        val stamp = System.currentTimeMillis()
        val rawTemp = File(dir, "raw_${UUID.randomUUID()}.wav")
        val finalWav = File(dir, "brsti_voice_${stamp}.wav")
        val finalM4a = File(dir, "brsti_voice_${stamp}.m4a")

        if (com.example.ai.GroqElevenLabsRuntime.isElevenLabsActive()) {
            val mp3Bytes = com.example.ai.GroqElevenLabsRuntime.synthesizeSpeechAudioBytes(cleanText).getOrNull()
            val decoded = mp3Bytes?.let {
                com.example.ai.GroqAudioDecoder.decodeAudioBytesToMono16Pcm(context, it, "mp3")
            }
            if (decoded != null && decoded.first.size >= 64) {
                val (monoPcm, sampleRate) = decoded
                val wrappedWav = FallbackVoicePipeline.buildWavBytes(monoPcm, sampleRate)
                finalWav.writeBytes(wrappedWav)
                val m4aEncoded = runCatching {
                    encodeMono16BitPcmToM4a(monoPcm, sampleRate, finalM4a)
                }.getOrDefault(false) && finalM4a.exists() && finalM4a.length() > 128L
                val shareFile = if (m4aEncoded) finalM4a else finalWav
                val shareMime = if (m4aEncoded) "audio/mp4" else "audio/wav"
                val durationMs = ((monoPcm.size.toLong() * 1000L) / (sampleRate * 2L)).coerceIn(700L, 60_000L)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
                return@withContext Result.success(
                    VoiceNoteArtifact(
                        wavFile = finalWav,
                        shareFile = shareFile,
                        shareContentUri = uri,
                        shareMimeType = shareMime,
                        durationMs = durationMs
                    )
                )
            }
        }

        val tts = initTempTts(context)
            ?: return@withContext Result.failure(IllegalStateException("TTS ভয়েস ইঞ্জিন চালু করা যায়নি।"))

        try {
            val targetPitch = pitchMultiplier.coerceIn(0.82f, 1.60f)
            val targetSpeed = speedMultiplier.coerceIn(0.85f, 1.25f)
            val pcmPitchShift = if (targetPitch > 1.08f) {
                (1.0f + ((targetPitch - 1.0f) * 0.62f)).coerceIn(1.0f, 1.28f)
            } else {
                targetPitch.coerceIn(0.82f, 1.0f)
            }
            val ttsPrePitch = (targetPitch / pcmPitchShift).coerceIn(0.95f, 1.32f)
            val ttsPreRate = (targetSpeed / pcmPitchShift).coerceIn(0.68f, 1.20f)

            val ok = synthesizeToFileWithSettings(tts, cleanText, rawTemp, ttsPrePitch, ttsPreRate)
            if (!ok || !rawTemp.exists() || rawTemp.length() < 64L) {
                return@withContext Result.failure(IllegalStateException("ভয়েস অডিও ফাইল তৈরি করা যায়নি।"))
            }

            val parsed = CustomVoiceAudioProcessor.parseWavPcm(rawTemp.readBytes())
                ?: return@withContext Result.failure(IllegalStateException("অডিও ফরম্যাট প্রসেস করা যায়নি।"))

            val mono16 = convertToMono16BitPcm(parsed.pcmData, parsed.channels)
            val shiftedPcm = resampleMono16BitPcm(mono16, pcmPitchShift)
            val sampleRate = parsed.sampleRate.coerceAtLeast(8000)
            val wrappedWav = FallbackVoicePipeline.buildWavBytes(shiftedPcm, sampleRate)
            finalWav.writeBytes(wrappedWav)

            // Encode universal AAC .m4a alongside WAV so Messenger / Instagram / Imo / WhatsApp accept audio shares reliably.
            val m4aEncoded = runCatching {
                encodeMono16BitPcmToM4a(shiftedPcm, sampleRate, finalM4a)
            }.getOrDefault(false) && finalM4a.exists() && finalM4a.length() > 128L

            val shareFile = if (m4aEncoded) finalM4a else finalWav
            val shareMime = if (m4aEncoded) "audio/mp4" else "audio/wav"

            val byteCount = shiftedPcm.size.coerceAtLeast(2)
            val durationMs = ((byteCount.toLong() * 1000L) / (sampleRate * 2L)).coerceIn(700L, 60_000L)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
            Result.success(
                VoiceNoteArtifact(
                    wavFile = finalWav,
                    shareFile = shareFile,
                    shareContentUri = uri,
                    shareMimeType = shareMime,
                    durationMs = durationMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice synthesis failed", e)
            Result.failure(e)
        } finally {
            runCatching { rawTemp.delete() }
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    private fun encodeMono16BitPcmToM4a(pcmData: ByteArray, sampleRate: Int, outFile: File): Boolean {
        if (pcmData.size < 32) return false
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val format = MediaFormat.createAudioFormat(mime, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 64_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }

        val encoder = MediaCodec.createEncoderByType(mime)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var trackIndex = -1
        return try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val bufferInfo = MediaCodec.BufferInfo()
            var inputOffset = 0
            var totalSamplesPresented = 0L
            var inputDone = false
            var outputDone = false
            var safetyCycles = 0

            while (!outputDone && safetyCycles < 4000) {
                safetyCycles++
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val remaining = pcmData.size - inputOffset
                            if (remaining <= 0) {
                                val eosPtsUs = (totalSamplesPresented * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, 0, eosPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val chunk = remaining.coerceAtMost(inBuf.capacity())
                                inBuf.put(pcmData, inputOffset, chunk)
                                val ptsUs = (totalSamplesPresented * 1_000_000L) / sampleRate
                                encoder.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0)
                                inputOffset += chunk
                                totalSamplesPresented += (chunk / 2)
                            }
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 8_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encodedBuf = encoder.getOutputBuffer(outIdx)
                        if (encodedBuf != null && bufferInfo.size > 0 &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted
                        ) {
                            encodedBuf.position(bufferInfo.offset)
                            encodedBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedBuf, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            muxerStarted && outFile.exists() && outFile.length() > 128L
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching {
                if (muxerStarted) muxer?.stop()
                muxer?.release()
            }
        }
    }

    fun shareVoiceAudioToApp(
        context: Context,
        artifact: VoiceNoteArtifact,
        targetPackage: String? = null
    ): Result<String> = runCatching {
        val mimesToTry = listOf(artifact.shareMimeType, "audio/*").distinct()
        if (!targetPackage.isNullOrBlank()) {
            for (mime in mimesToTry) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, artifact.shareContentUri)
                    setPackage(targetPackage)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return@runCatching "ভয়েস অডিও ফাইল (.m4a) নির্দিষ্ট চ্যাট অ্যাপে পাঠানোর জন্য খুলে দেওয়া হয়েছে!"
                }
            }
        }

        val chooserIntent = Intent(Intent.ACTION_SEND).apply {
            type = artifact.shareMimeType
            putExtra(Intent.EXTRA_STREAM, artifact.shareContentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(chooserIntent, "যেকোনো অ্যাপে বৃষ্টির ভয়েস মেসেজ পাঠান").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        "যেকোনো অ্যাপে পাঠাতে বৃষ্টির ভয়েস শেয়ার অপশন খোলা হয়েছে!"
    }

    suspend fun playVoiceFileLoudlyForRecording(
        context: Context,
        wavFile: File,
        preserveCallAudioMode: Boolean = false,
        shouldAbort: () -> Boolean = { false }
    ): Boolean = withContext(Dispatchers.IO) {
        if (!wavFile.exists() || shouldAbort()) return@withContext false
        isPlayingVoiceNote = true
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val prevMode = am?.mode
        val prevSpeaker = @Suppress("DEPRECATION") am?.isSpeakerphoneOn
        val prevVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC)
        val maxVol = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15

        try {
            if (am != null) {
                if (!preserveCallAudioMode) {
                    am.mode = AudioManager.MODE_NORMAL
                }
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = true
                val desiredVol = (maxVol * 0.92f).roundToInt().coerceAtLeast(1)
                if (prevVol != null && prevVol < desiredVol) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, desiredVol, 0)
                }
            }

            if (shouldAbort()) return@withContext false

            var completed = false
            var failed = false
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(wavFile.absolutePath)
                setOnCompletionListener { completed = true }
                setOnErrorListener { _, _, _ ->
                    failed = true
                    completed = true
                    true
                }
                prepare()
                start()
            }

            var waited = 0L
            while (!completed && waited < 45_000L) {
                if (shouldAbort()) {
                    failed = true
                    break
                }
                delay(70L)
                waited += 70L
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing && waited > 450L) break
            }
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            !failed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Loud voice playback failed: ${e.localizedMessage}")
            false
        } finally {
            isPlayingVoiceNote = false
            if (am != null && prevVol != null) {
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, prevVol, 0) }
            }
            if (am != null && prevSpeaker != null) {
                @Suppress("DEPRECATION")
                runCatching { am.isSpeakerphoneOn = prevSpeaker }
            }
            if (!preserveCallAudioMode && am != null && prevMode != null) {
                runCatching { am.mode = prevMode }
            }
        }
    }

    internal fun convertToMono16BitPcm(pcmData: ByteArray, channels: Int): ByteArray {
        if (channels <= 1) return pcmData
        val frameBytes = channels * 2
        val frames = pcmData.size / frameBytes
        val out = ByteArray(frames * 2)
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until channels) {
                val idx = f * frameBytes + c * 2
                val lo = pcmData[idx].toInt() and 0xFF
                val hi = pcmData[idx + 1].toInt()
                sum += ((hi shl 8) or lo).toShort().toInt()
            }
            val mono = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[f * 2] = (mono and 0xFF).toByte()
            out[f * 2 + 1] = ((mono shr 8) and 0xFF).toByte()
        }
        return out
    }

    /**
     * Pure-Kotlin linear PCM resampler to bake pitch sweetness cleanly into exported mono 16-bit PCM.
     */
    internal fun resampleMono16BitPcm(monoPcm: ByteArray, speedUpPitchRatio: Float): ByteArray {
        val ratio = speedUpPitchRatio.coerceIn(0.75f, 1.50f)
        if (kotlin.math.abs(ratio - 1.0f) < 0.02f || monoPcm.size < 4) return monoPcm
        val inSamples = monoPcm.size / 2
        val outSamples = (inSamples / ratio).toInt().coerceAtLeast(1)
        val out = ByteArray(outSamples * 2)
        for (i in 0 until outSamples) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inSamples - 1)
            val idx1 = (idx0 + 1).coerceIn(0, inSamples - 1)
            val frac = srcPos - idx0
            val s0 = (((monoPcm[idx0 * 2 + 1].toInt() shl 8) or (monoPcm[idx0 * 2].toInt() and 0xFF)).toShort()).toFloat()
            val s1 = (((monoPcm[idx1 * 2 + 1].toInt() shl 8) or (monoPcm[idx1 * 2].toInt() and 0xFF)).toShort()).toFloat()
            val interp = (s0 + (s1 - s0) * frac).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i * 2] = (interp and 0xFF).toByte()
            out[i * 2 + 1] = ((interp shr 8) and 0xFF).toByte()
        }
        return out
    }

    private suspend fun initTempTts(context: Context): TextToSpeech? = suspendCancellableCoroutine { cont ->
        val appCtx = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        var finished = false
        val timeout = Runnable {
            if (!finished && cont.isActive) {
                finished = true
                cont.resume(null)
            }
        }
        handler.postDelayed(timeout, 6500L)

        handler.post {
            val hasGoogle = runCatching {
                appCtx.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
                true
            }.getOrDefault(false)

            var ref: TextToSpeech? = null
            val listener = TextToSpeech.OnInitListener { status ->
                handler.removeCallbacks(timeout)
                if (!finished && cont.isActive) {
                    finished = true
                    if (status == TextToSpeech.SUCCESS) {
                        ref?.let { engine ->
                            selectBestBengaliFemaleVoice(engine)
                        }
                        cont.resume(ref)
                    } else {
                        runCatching { ref?.shutdown() }
                        cont.resume(null)
                    }
                }
            }
            ref = if (hasGoogle) {
                TextToSpeech(appCtx, listener, GOOGLE_TTS_PACKAGE)
            } else {
                TextToSpeech(appCtx, listener)
            }
        }

        cont.invokeOnCancellation {
            handler.removeCallbacks(timeout)
        }
    }

    private fun selectBestBengaliFemaleVoice(engine: TextToSpeech) {
        FallbackVoicePipeline.applyBestFemaleVoice(
            engine = engine,
            languageCode = "bn",
            desiredPitch = 1.32f,
            fallbackPitchWhenUnconfirmed = 1.44f,
            speechRate = 1.02f
        )
    }

    private suspend fun synthesizeToFileWithSettings(
        tts: TextToSpeech,
        text: String,
        outFile: File,
        pitch: Float,
        rate: Float
    ): Boolean = suspendCancellableCoroutine { cont ->
        val uid = "voice_note_${UUID.randomUUID()}"
        val handler = Handler(Looper.getMainLooper())
        val timeout = Runnable {
            if (cont.isActive) cont.resume(false)
        }
        handler.postDelayed(timeout, 15_000L)

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeout)
                    if (cont.isActive) cont.resume(true)
                }
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeout)
                    if (cont.isActive) cont.resume(false)
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeout)
                    if (cont.isActive) cont.resume(false)
                }
            }
        })

        handler.post {
            runCatching {
                tts.setPitch(pitch)
                tts.setSpeechRate(rate)
                val res = tts.synthesizeToFile(text, Bundle(), outFile, uid)
                if (res != TextToSpeech.SUCCESS) {
                    handler.removeCallbacks(timeout)
                    if (cont.isActive) cont.resume(false)
                }
            }.onFailure {
                handler.removeCallbacks(timeout)
                if (cont.isActive) cont.resume(false)
            }
        }

        cont.invokeOnCancellation {
            handler.removeCallbacks(timeout)
        }
    }
}
