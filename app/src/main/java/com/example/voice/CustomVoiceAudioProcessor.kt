package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.sqrt

private const val TAG = "CustomVoiceAudioProc"

/**
 * Renders synthesized TTS audio into WAV and plays it via AudioTrack with real
 * hardware PlaybackParams pitch & speed shaping, providing genuine audible voice
 * transformation across devices even when OEM TTS engines ignore small setPitch calls.
 */
object CustomVoiceAudioProcessor {

    @Volatile
    private var activeTrack: AudioTrack? = null

    fun stopPlayback() {
        runCatching {
            activeTrack?.let { tr ->
                if (tr.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    tr.pause()
                    tr.flush()
                    tr.stop()
                }
                tr.release()
            }
        }
        activeTrack = null
    }

    suspend fun speakModulatedChunk(
        context: Context,
        tts: TextToSpeech,
        text: String,
        pitchMultiplier: Float,
        speedMultiplier: Float,
        onLevel: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext true

        val tempWav = File(context.cacheDir, "brsti_tts_${UUID.randomUUID()}.wav")
        try {
            val synthesized = synthesizeToFileSuspend(tts, cleanText, tempWav)
            if (!synthesized || !tempWav.exists() || tempWav.length() < 64L) {
                return@withContext false
            }
            val parsed = parseWavPcm(tempWav.readBytes()) ?: return@withContext false
            playPcmWithPitchAndSpeed(
                pcmBytes = parsed.pcmData,
                sampleRate = parsed.sampleRate,
                channels = parsed.channels,
                bitsPerSample = parsed.bitsPerSample,
                pitchMultiplier = pitchMultiplier.coerceIn(0.75f, 1.65f),
                speedMultiplier = speedMultiplier.coerceIn(0.85f, 1.32f),
                onLevel = onLevel
            )
        } catch (e: CancellationException) {
            stopPlayback()
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Modulated playback failed, will fallback: ${e.localizedMessage}")
            false
        } finally {
            runCatching { tempWav.delete() }
        }
    }

    private suspend fun synthesizeToFileSuspend(
        tts: TextToSpeech,
        text: String,
        outFile: File
    ): Boolean = suspendCancellableCoroutine { cont ->
        val uid = "synth_${UUID.randomUUID()}"
        val handler = Handler(Looper.getMainLooper())
        val timeoutRunnable = Runnable {
            if (cont.isActive) cont.resume(false)
        }
        handler.postDelayed(timeoutRunnable, 12_000L)

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeoutRunnable)
                    if (cont.isActive) cont.resume(true)
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeoutRunnable)
                    if (cont.isActive) cont.resume(false)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == uid) {
                    handler.removeCallbacks(timeoutRunnable)
                    if (cont.isActive) cont.resume(false)
                }
            }
        })

        handler.post {
            // Synthesize neutral pitch/rate so AudioTrack PlaybackParams applies the full custom voice shift cleanly
            runCatching {
                tts.setPitch(1.0f)
                tts.setSpeechRate(1.0f)
                val res = tts.synthesizeToFile(text, Bundle(), outFile, uid)
                if (res != TextToSpeech.SUCCESS) {
                    handler.removeCallbacks(timeoutRunnable)
                    if (cont.isActive) cont.resume(false)
                }
            }.onFailure {
                handler.removeCallbacks(timeoutRunnable)
                if (cont.isActive) cont.resume(false)
            }
        }

        cont.invokeOnCancellation {
            handler.removeCallbacks(timeoutRunnable)
        }
    }

    private suspend fun playPcmWithPitchAndSpeed(
        pcmBytes: ByteArray,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        pitchMultiplier: Float,
        speedMultiplier: Float,
        onLevel: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        if (pcmBytes.isEmpty() || bitsPerSample != 16) return@withContext false

        val channelMask = if (channels >= 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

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
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuf * 2, 16384))
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return@withContext false
        }

        stopPlayback()
        activeTrack = track

        val appliedParams = runCatching {
            track.playbackParams = PlaybackParams()
                .setPitch(pitchMultiplier)
                .setSpeed(speedMultiplier)
            true
        }.getOrDefault(false)

        if (!appliedParams) {
            runCatching { track.release() }
            activeTrack = null
            return@withContext false
        }

        try {
            track.play()
            val chunkSize = 1600
            var offset = 0
            while (isActive && offset < pcmBytes.size && activeTrack === track) {
                val toWrite = minOf(chunkSize, pcmBytes.size - offset)
                val written = track.write(pcmBytes, offset, toWrite)
                if (written <= 0) break
                onLevel(computeRmsNormalized(pcmBytes, offset, written))
                offset += written
            }
            // Wait briefly for trailing tail frames in AudioTrack buffer to finish playing
            val totalFrames = pcmBytes.size / (channels * 2)
            val tailWaitMs = ((totalFrames * 1000L / sampleRate.coerceAtLeast(8000)) / speedMultiplier)
                .toLong()
                .coerceIn(120L, 1400L)
            var waited = 0L
            while (isActive && waited < tailWaitMs && activeTrack === track) {
                val headPos = runCatching { track.playbackHeadPosition }.getOrDefault(totalFrames)
                if (headPos >= (totalFrames * 0.96).toInt()) break
                delay(40L)
                waited += 40L
            }
            onLevel(0f)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack stream failed: ${e.localizedMessage}")
            false
        } finally {
            onLevel(0f)
            if (activeTrack === track) {
                activeTrack = null
            }
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
                track.release()
            }
        }
    }

    internal fun computeRmsNormalized(pcm: ByteArray, offset: Int, len: Int): Float {
        if (len < 4) return 0f
        var sum = 0.0
        var count = 0
        var i = offset
        val end = minOf(pcm.size, offset + len)
        while (i + 1 < end) {
            val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toDouble()
            sum += s * s
            count++
            i += 2
        }
        if (count == 0) return 0f
        val rms = sqrt(sum / count)
        if (rms < 220.0) return 0f
        return ((rms / 8200.0).toFloat()).coerceIn(0.08f, 1.0f)
    }

    internal data class ParsedWavPcm(
        val sampleRate: Int,
        val channels: Int,
        val bitsPerSample: Int,
        val pcmData: ByteArray
    )

    internal fun parseWavPcm(wavBytes: ByteArray): ParsedWavPcm? {
        if (wavBytes.size < 44) return null
        if (String(wavBytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
            String(wavBytes, 8, 4, Charsets.US_ASCII) != "WAVE"
        ) return null

        var pos = 12
        var sampleRate = 22050
        var channels = 1
        var bitsPerSample = 16
        var dataOffset = -1
        var dataLen = 0

        while (pos + 8 <= wavBytes.size) {
            val chunkId = String(wavBytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(wavBytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val payloadStart = pos + 8
            if (chunkId == "fmt " && chunkSize >= 16 && payloadStart + 16 <= wavBytes.size) {
                val bb = ByteBuffer.wrap(wavBytes, payloadStart, 16).order(ByteOrder.LITTLE_ENDIAN)
                bb.short // audioFormat
                channels = bb.short.toInt().coerceAtLeast(1)
                sampleRate = bb.int.coerceAtLeast(8000)
                bb.int // byteRate
                bb.short // blockAlign
                bitsPerSample = bb.short.toInt()
            } else if (chunkId == "data" && payloadStart < wavBytes.size) {
                dataOffset = payloadStart
                dataLen = minOf(chunkSize.coerceAtLeast(0), wavBytes.size - payloadStart)
                break
            }
            val step = (8 + chunkSize + (chunkSize and 1)).coerceAtLeast(8)
            pos += step
        }

        if (dataOffset < 0 || dataLen <= 0) return null
        return ParsedWavPcm(
            sampleRate = sampleRate,
            channels = channels,
            bitsPerSample = bitsPerSample,
            pcmData = wavBytes.copyOfRange(dataOffset, dataOffset + dataLen)
        )
    }
}
