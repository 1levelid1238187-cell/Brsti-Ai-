package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.os.Build
import android.util.Log
import com.example.voice.CustomVoiceAudioProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.roundToInt

private const val TAG = "GroqAudioDecoder"

/**
 * Decodes ElevenLabs MP3 audio bytes to mono 16-bit PCM for both real-time AudioTrack playback
 * with RMS lip-sync metering (`onLevel`) and universal WAV/.m4a voice-note synthesis.
 */
object GroqAudioDecoder {

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var activePreviewPlayer: MediaPlayer? = null

    @Volatile
    private var stopRequested: Boolean = false

    fun stopPlayback() {
        stopRequested = true
        runCatching {
            activeTrack?.let { tr ->
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    tr.pause()
                }
                tr.flush()
                tr.stop()
                tr.release()
            }
        }
        activeTrack = null

        runCatching {
            activePreviewPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        }
        activePreviewPlayer = null
    }

    suspend fun playEncodedAudioWithLevels(
        context: Context,
        audioBytes: ByteArray,
        fileExtension: String = "mp3",
        onLevel: (Float) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        if (audioBytes.size < 64) return@withContext false
        stopRequested = false
        val decoded = decodeAudioBytesToMono16Pcm(context, audioBytes, fileExtension)
            ?: return@withContext false

        val (pcmBytes, sampleRate) = decoded
        if (pcmBytes.size < 32 || stopRequested) return@withContext false

        val sr = sampleRate.coerceIn(8000, 48000)
        val minBuf = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)
        val chunkBytes = ((sr / 25) * 2).coerceIn(1024, 4096)

        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeTrack = track
            track.play()

            var offset = 0
            while (offset < pcmBytes.size && !stopRequested) {
                val len = minOf(chunkBytes, pcmBytes.size - offset)
                val level = CustomVoiceAudioProcessor.computeRmsNormalized(pcmBytes, offset, len)
                onLevel(level)
                val written = track.write(pcmBytes, offset, len)
                if (written < 0) break
                offset += len
            }
            if (!stopRequested) {
                runCatching { track.stop() }
            }
            onLevel(0f)
            !stopRequested
        } catch (e: CancellationException) {
            onLevel(0f)
            throw e
        } catch (e: Exception) {
            onLevel(0f)
            Log.w(TAG, "ElevenLabs AudioTrack playback failed: ${e.localizedMessage}")
            false
        } finally {
            runCatching { track?.release() }
            if (activeTrack === track) {
                activeTrack = null
            }
        }
    }

    suspend fun playPreviewFile(
        file: File,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = withContext(Dispatchers.Main.immediate) {
        stopPlayback()
        if (!file.exists() || file.length() < 64L) {
            onError("ভয়েস প্রিভিউ অডিও খালি।")
            return@withContext
        }
        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onComplete()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onError("ভয়েস প্রিভিউ চালানো যায়নি।")
                    true
                }
                prepare()
                start()
            }
            activePreviewPlayer = player
        }.onFailure { err ->
            stopPlayback()
            onError(err.localizedMessage ?: "ভয়েস প্রিভিউ চালানো যায়নি।")
        }
    }

    suspend fun decodeAudioBytesToMono16Pcm(
        context: Context,
        audioBytes: ByteArray,
        fileExtension: String = "mp3"
    ): Pair<ByteArray, Int>? = withContext(Dispatchers.IO) {
        if (audioBytes.size < 32) return@withContext null
        val tempFile = File(context.cacheDir, "el_tts_${UUID.randomUUID()}.$fileExtension")
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            tempFile.writeBytes(audioBytes)
            extractor.setDataSource(tempFile.absolutePath)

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
            if (audioTrackIdx < 0 || audioFormat == null) return@withContext null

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
            var safetyCycles = 0

            while (!outputDone && safetyCycles < 12000) {
                safetyCycles++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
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
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val raw = pcmOut.toByteArray()
            if (raw.size < 16) return@withContext null

            val monoBytes = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                val frameCount = raw.size / (4 * channels)
                val out = ByteArray(frameCount * 2)
                for (i in 0 until frameCount) {
                    var sum = 0.0
                    for (c in 0 until channels) {
                        val f = bb.float
                        if (f.isFinite()) sum += f.coerceIn(-1f, 1f)
                    }
                    val s = ((sum / channels) * 32767.0).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out[i * 2] = (s and 0xFF).toByte()
                    out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                out
            } else if (channels > 1) {
                val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                val frameCount = raw.size / (2 * channels)
                val out = ByteArray(frameCount * 2)
                for (i in 0 until frameCount) {
                    var sum = 0
                    for (c in 0 until channels) {
                        sum += bb.short.toInt()
                    }
                    val s = (sum / channels).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out[i * 2] = (s and 0xFF).toByte()
                    out[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                out
            } else {
                raw
            }

            monoBytes to sampleRate.coerceAtLeast(8000)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "MP3 PCM decode error: ${e.localizedMessage}")
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { tempFile.delete() }
        }
    }
}
