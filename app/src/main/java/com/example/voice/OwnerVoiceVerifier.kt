package com.example.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.data.local.OwnerVoiceProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val VERIFY_SAMPLE_RATE = 16000
private const val FRAME_SAMPLES = 512 // 32ms @ 16kHz
private const val HOP_SAMPLES = 256   // 16ms hop
private const val NUM_MEL_BANDS = 16

data class VoiceLivenessResult(
    val passed: Boolean,
    val score: Float,
    val reason: String
)

data class VoiceVerifyResult(
    val matched: Boolean,
    val similarityPercent: Int,
    val measuredPitchHz: Float,
    val reason: String,
    val livenessPassed: Boolean = true,
    val livenessScore: Float = 1f
)

/**
 * Pure Kotlin on-device speaker verification using:
 * 1) Voiced-frame RMS gating + acoustic anti-spoofing liveness analysis
 * 2) Autocorrelation fundamental pitch (F0) statistics
 * 3) 16-band normalized Log-Mel spectral envelope + spectral centroid + ZCR
 */
object OwnerVoiceVerifier {

    val CHALLENGE_PHRASES: List<String> = listOf(
        "হেই বৃষ্টি, আমি তোমার আসল মালিক বলছি",
        "বৃষ্টি, আজকের আবহাওয়া ও সময় বলো তো",
        "আমি Brsti Ai-এর নিবন্ধিত ব্যবহারকারী",
        "বৃষ্টি, আমার কণ্ঠস্বর যাচাই করে লক খোলো",
        "শুভ দিন বৃষ্টি, এখনই কথা শুরু করো"
    )

    fun pickChallengePhrase(seed: Int = (System.currentTimeMillis() / 1000L).toInt()): String {
        val index = kotlin.math.abs(seed) % CHALLENGE_PHRASES.size
        return CHALLENGE_PHRASES[index]
    }

    @SuppressLint("MissingPermission")
    suspend fun recordSample(
        durationMs: Long,
        onLevel: (Float) -> Unit = {},
        onProgress: (Float) -> Unit = {}
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val minBuf = AudioRecord.getMinBufferSize(
                VERIFY_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            var recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    VERIFY_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    VERIFY_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }

            check(recorder.state == AudioRecord.STATE_INITIALIZED) {
                "মাইক্রোফোন চালু করা যাচ্ছে না।"
            }

            val totalBytesNeeded = ((VERIFY_SAMPLE_RATE * 2) * (durationMs / 1000.0)).toInt()
            val out = ByteArray(totalBytesNeeded)
            var offset = 0
            val chunk = ByteArray(1280)

            try {
                recorder.startRecording()
                val startTime = System.currentTimeMillis()
                while (offset < totalBytesNeeded) {
                    val toRead = minOf(chunk.size, totalBytesNeeded - offset)
                    val read = recorder.read(chunk, 0, toRead)
                    if (read > 0) {
                        System.arraycopy(chunk, 0, out, offset, read)
                        offset += read
                        onLevel(computeRmsNormalized(chunk, read))
                        onProgress((offset.toFloat() / totalBytesNeeded.toFloat()).coerceIn(0f, 1f))
                    } else {
                        delay(20L)
                        if (System.currentTimeMillis() - startTime > durationMs + 2500L) break
                    }
                }
            } finally {
                onLevel(0f)
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                    recorder.release()
                }
            }
            out.copyOf(offset)
        }
    }

    fun analyzeLiveness(pcmBytes: ByteArray): VoiceLivenessResult {
        return analyzeLiveness(pcmBytesToFloats(pcmBytes))
    }

    fun analyzeLiveness(samples: FloatArray): VoiceLivenessResult {
        val features = extractFeatures(samples)
            ?: return VoiceLivenessResult(
                passed = false,
                score = 0f,
                reason = "লাইভ কণ্ঠস্বর স্পষ্ট শোনা যায়নি (অডিও খালি বা খুব কম)।"
            )

        if (features.clippedFraction > 0.18f) {
            return VoiceLivenessResult(
                passed = false,
                score = 0.25f,
                reason = "অতিরিক্ত স্পিকার ডিস্টরশন/ক্লিপিং শনাক্ত হয়েছে — সরাসরি মাইক্রোফোনে স্পষ্ট কথা বলুন।"
            )
        }

        // Static / white noise has uniformly distributed spectral energy across Mel bands and lacks pitch periodicity
        if (features.spectralFlatness > 0.72f || (features.voicedPitchRatio < 0.20f && features.spectralFlatness > 0.50f)) {
            return VoiceLivenessResult(
                passed = false,
                score = 0.20f,
                reason = "অ্যাকুস্টিক অ্যান্টি-স্পুফিং সতর্কতা: মানুষের স্বাভাবিক কণ্ঠের বদলে নয়েজ বা যান্ত্রিক শব্দ পাওয়া গেছে।"
            )
        }

        // Single pure sine-wave tone concentrates energy into a single narrow frequency band
        if (features.activeSpectralBands < 2 && features.spectralFlatness < 0.08f) {
            return VoiceLivenessResult(
                passed = false,
                score = 0.30f,
                reason = "অ্যান্টি-স্পুফিং সতর্কতা: একক-ফ্রিকোয়েন্সি কৃত্রিম টোন শনাক্ত হয়েছে।"
            )
        }

        val flatnessComponent = (1f - (features.spectralFlatness / 0.75f)).coerceIn(0f, 1f)
        val periodicityComponent = features.voicedPitchRatio.coerceIn(0f, 1f)
        val score = ((flatnessComponent * 0.5f) + (periodicityComponent * 0.5f)).coerceIn(0f, 1f)
        return VoiceLivenessResult(
            passed = true,
            score = score,
            reason = "লাইভ মানব কণ্ঠস্বর নিশ্চিত"
        )
    }

    fun buildProfile(pcmBytes: ByteArray): Result<OwnerVoiceProfile> {
        val samples = pcmBytesToFloats(pcmBytes)
        val liveness = analyzeLiveness(samples)
        if (!liveness.passed) {
            return Result.failure(IllegalStateException(liveness.reason))
        }
        val features = extractFeatures(samples)
            ?: return Result.failure(IllegalStateException("পরিষ্কার কণ্ঠস্বর শোনা যায়নি। অনুগ্রহ করে একটু জোরে ৩ সেকেন্ড কথা বলুন।"))
        return Result.success(
            OwnerVoiceProfile(
                pitchMeanHz = features.pitchMeanHz,
                pitchStdHz = features.pitchStdHz,
                spectralCentroidHz = features.centroidHz,
                zcrMean = features.zcrMean,
                melBands = features.melBands,
                enrolledAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    fun verifyAudioBuffer(pcmBytes: ByteArray, profile: OwnerVoiceProfile): VoiceVerifyResult {
        if (!profile.isEnrolled) {
            return VoiceVerifyResult(
                matched = true,
                similarityPercent = 100,
                measuredPitchHz = 0f,
                reason = "Owner voice profile not enrolled yet",
                livenessPassed = true,
                livenessScore = 1f
            )
        }
        val samples = pcmBytesToFloats(pcmBytes)
        val normSamples = normalizeForDistance(samples)
        val liveness = analyzeLiveness(normSamples)
        if (!liveness.passed) {
            return VoiceVerifyResult(
                matched = false,
                similarityPercent = 0,
                measuredPitchHz = 0f,
                reason = liveness.reason,
                livenessPassed = false,
                livenessScore = liveness.score
            )
        }
        val features = extractFeatures(normSamples)
            ?: return VoiceVerifyResult(
                matched = false,
                similarityPercent = 0,
                measuredPitchHz = 0f,
                reason = "কণ্ঠস্বর স্পষ্ট বোঝা যায়নি।",
                livenessPassed = false,
                livenessScore = 0f
            )

        val melCosine = cosineSimilarity(features.melBands, profile.melBands).coerceIn(0f, 1f)
        val pitchDiffRatio = abs(features.pitchMeanHz - profile.pitchMeanHz) /
            profile.pitchMeanHz.coerceAtLeast(80f)
        val pitchScore = (1f - (pitchDiffRatio / 0.30f)).coerceIn(0f, 1f)

        val centroidDiffRatio = abs(features.centroidHz - profile.spectralCentroidHz) /
            profile.spectralCentroidHz.coerceAtLeast(400f)
        val centroidScore = (1f - (centroidDiffRatio / 0.42f)).coerceIn(0f, 1f)

        // Strongly penalize nearby bystanders, overlapping speakers, and public crowd chatter
        val maxAllowedStd = maxOf(62f, profile.pitchStdHz * 2.0f)
        val pitchDriftExcess = ((features.pitchStdHz - maxAllowedStd) / 60f).coerceIn(0f, 0.28f)
        val crowdChatterPenalty = if (features.voicedPitchRatio < 0.32f && features.spectralFlatness > 0.42f) 0.20f else 0f

        val rawCombined = (melCosine * 0.64f) + (pitchScore * 0.25f) + (centroidScore * 0.11f)
        val combined = (rawCombined - pitchDriftExcess - crowdChatterPenalty).coerceIn(0f, 1f)
        val percent = (combined * 100f).toInt().coerceIn(0, 100)
        val strictTimbreOk = melCosine >= 0.80f && pitchDiffRatio <= 0.32f
        val matched = percent >= 76 && strictTimbreOk && liveness.passed

        return VoiceVerifyResult(
            matched = matched,
            similarityPercent = percent,
            measuredPitchHz = features.pitchMeanHz,
            reason = if (matched) {
                "মালিকের কণ্ঠস্বর মিলেছে ($percent%)"
            } else {
                "কণ্ঠস্বর মালিকের সাথে মেলেনি ($percent%) — আশেপাশের অন্য কারো কণ্ঠ উপেক্ষা করা হয়েছে।"
            },
            livenessPassed = liveness.passed,
            livenessScore = liveness.score
        )
    }

    private fun normalizeForDistance(samples: FloatArray): FloatArray {
        var peak = 0f
        for (s in samples) {
            val a = abs(s)
            if (a > peak) peak = a
        }
        // Only apply gentle AGC if signal is clearly above noise floor (>0.04) but quiet (<0.55)
        if (peak < 0.04f || peak >= 0.55f) return samples
        val gain = (0.65f / peak).coerceAtMost(3.5f)
        return FloatArray(samples.size) { i -> (samples[i] * gain).coerceIn(-0.98f, 0.98f) }
    }

    private data class ExtractedFeatures(
        val pitchMeanHz: Float,
        val pitchStdHz: Float,
        val centroidHz: Float,
        val zcrMean: Float,
        val melBands: List<Float>,
        val spectralFlatness: Float,
        val activeSpectralBands: Int,
        val voicedPitchRatio: Float,
        val clippedFraction: Float
    )

    private fun extractFeatures(samples: FloatArray): ExtractedFeatures? {
        if (samples.size < FRAME_SAMPLES * 4) return null

        val hamming = FloatArray(FRAME_SAMPLES) { i ->
            (0.54 - 0.46 * cos(2.0 * PI * i / (FRAME_SAMPLES - 1))).toFloat()
        }
        val melCentersHz = buildMelCenterFrequencies(NUM_MEL_BANDS, 140.0, 6800.0)
        val bandAccum = DoubleArray(NUM_MEL_BANDS)
        val rawMagAccum = DoubleArray(NUM_MEL_BANDS)
        val pitches = mutableListOf<Float>()
        val centroids = mutableListOf<Float>()
        val zcrs = mutableListOf<Float>()

        var voicedFrames = 0
        var totalVoicedSamples = 0
        var clippedSamples = 0
        var idx = 0
        while (idx + FRAME_SAMPLES <= samples.size) {
            var energy = 0.0
            var zeroCrossings = 0
            var frameClipped = 0
            for (i in 0 until FRAME_SAMPLES) {
                val s = samples[idx + i]
                energy += s * s
                if (abs(s) >= 0.985f) {
                    frameClipped++
                }
                if (i > 0 && ((samples[idx + i - 1] >= 0f && s < 0f) || (samples[idx + i - 1] < 0f && s >= 0f))) {
                    zeroCrossings++
                }
            }
            val rms = sqrt(energy / FRAME_SAMPLES)
            if (rms > 0.015) {
                voicedFrames++
                totalVoicedSamples += FRAME_SAMPLES
                clippedSamples += frameClipped
                zcrs += zeroCrossings.toFloat() / FRAME_SAMPLES

                val pitch = estimatePitchHz(samples, idx, FRAME_SAMPLES)
                if (pitch in 70f..400f) {
                    pitches += pitch
                }

                // Goertzel-style energy at each Mel center frequency
                var weightedFreqSum = 0.0
                var magSum = 0.0
                for (b in 0 until NUM_MEL_BANDS) {
                    val freq = melCentersHz[b]
                    val mag = goertzelMagnitude(samples, idx, FRAME_SAMPLES, hamming, freq)
                    rawMagAccum[b] += mag
                    bandAccum[b] += ln(1.0 + mag)
                    weightedFreqSum += freq * mag
                    magSum += mag
                }
                if (magSum > 1e-6) {
                    centroids += (weightedFreqSum / magSum).toFloat()
                }
            }
            idx += HOP_SAMPLES
        }

        if (voicedFrames < 6) return null

        val avgMel = DoubleArray(NUM_MEL_BANDS) { bandAccum[it] / voicedFrames }
        val avgRawMag = DoubleArray(NUM_MEL_BANDS) { (rawMagAccum[it] / voicedFrames).coerceAtLeast(1e-6) }
        val arithMean = avgRawMag.average().coerceAtLeast(1e-6)
        val geoMean = kotlin.math.exp(avgRawMag.map { ln(it) }.average())
        val spectralFlatness = (geoMean / arithMean).toFloat().coerceIn(0f, 1f)
        val maxMag = avgRawMag.maxOrNull()?.coerceAtLeast(1e-6) ?: 1e-6
        val activeSpectralBands = avgRawMag.count { it >= maxMag * 0.14 }

        val meanMel = avgMel.average()
        val centered = DoubleArray(NUM_MEL_BANDS) { avgMel[it] - meanMel }
        val norm = sqrt(centered.sumOf { it * it }).coerceAtLeast(1e-6)
        val normalizedMel = centered.map { (it / norm).toFloat() }

        val pitchMean = if (pitches.isNotEmpty()) pitches.average().toFloat() else 165f
        val pitchStd = if (pitches.size > 1) {
            sqrt(pitches.map { (it - pitchMean).toDouble().pow(2.0) }.average()).toFloat()
        } else {
            20f
        }
        val centroidMean = if (centroids.isNotEmpty()) centroids.average().toFloat() else 1400f
        val zcrMean = if (zcrs.isNotEmpty()) zcrs.average().toFloat() else 0.08f
        val voicedPitchRatio = (pitches.size.toFloat() / voicedFrames.toFloat()).coerceIn(0f, 1f)
        val clippedFraction = if (totalVoicedSamples > 0) {
            (clippedSamples.toFloat() / totalVoicedSamples.toFloat()).coerceIn(0f, 1f)
        } else 0f

        return ExtractedFeatures(
            pitchMeanHz = pitchMean,
            pitchStdHz = pitchStd,
            centroidHz = centroidMean,
            zcrMean = zcrMean,
            melBands = normalizedMel,
            spectralFlatness = spectralFlatness,
            activeSpectralBands = activeSpectralBands,
            voicedPitchRatio = voicedPitchRatio,
            clippedFraction = clippedFraction
        )
    }

    private fun estimatePitchHz(samples: FloatArray, start: Int, len: Int): Float {
        val minLag = VERIFY_SAMPLE_RATE / 400 // 40 samples (400 Hz)
        val maxLag = VERIFY_SAMPLE_RATE / 70  // 228 samples (70 Hz)
        var bestLag = -1
        var bestCorr = 0.0

        var zeroLagEnergy = 0.0
        for (i in 0 until len) {
            val s = samples[start + i].toDouble()
            zeroLagEnergy += s * s
        }
        if (zeroLagEnergy < 1e-6) return 0f

        for (lag in minLag..minOf(maxLag, len - 1)) {
            var corr = 0.0
            for (i in 0 until (len - lag)) {
                corr += samples[start + i] * samples[start + i + lag]
            }
            val normalized = corr / zeroLagEnergy
            if (normalized > bestCorr) {
                bestCorr = normalized
                bestLag = lag
            }
        }
        return if (bestLag > 0 && bestCorr > 0.25) {
            VERIFY_SAMPLE_RATE.toFloat() / bestLag.toFloat()
        } else {
            0f
        }
    }

    private fun goertzelMagnitude(
        samples: FloatArray,
        start: Int,
        len: Int,
        window: FloatArray,
        targetFreqHz: Double
    ): Double {
        val k = (0.5 + (len * targetFreqHz) / VERIFY_SAMPLE_RATE).toInt()
        val omega = (2.0 * PI * k) / len
        val coeff = 2.0 * cos(omega)
        var q0: Double
        var q1 = 0.0
        var q2 = 0.0
        for (i in 0 until len) {
            q0 = coeff * q1 - q2 + (samples[start + i] * window[i])
            q2 = q1
            q1 = q0
        }
        val real = q1 - q2 * cos(omega)
        val imag = q2 * sin(omega)
        return sqrt(real * real + imag * imag)
    }

    private fun buildMelCenterFrequencies(count: Int, lowHz: Double, highHz: Double): DoubleArray {
        fun hzToMel(hz: Double) = 2595.0 * kotlin.math.log10(1.0 + hz / 700.0)
        fun melToHz(mel: Double) = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)
        val lowMel = hzToMel(lowHz)
        val highMel = hzToMel(highHz)
        return DoubleArray(count) { i ->
            val mel = lowMel + (highMel - lowMel) * (i + 1) / (count + 1)
            melToHz(mel)
        }
    }

    private fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
        val n = minOf(a.size, b.size)
        if (n == 0) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in 0 until n) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-6) (dot / denom).toFloat() else 0f
    }

    private fun pcmBytesToFloats(pcm: ByteArray): FloatArray {
        val count = pcm.size / 2
        return FloatArray(count) { i ->
            val lo = pcm[i * 2].toInt() and 0xFF
            val hi = pcm[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort()
            sample / 32768f
        }
    }

    private fun computeRmsNormalized(pcm: ByteArray, length: Int): Float {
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
        return (sqrt(sum / count) / 9000.0).toFloat().coerceIn(0f, 1f)
    }
}
