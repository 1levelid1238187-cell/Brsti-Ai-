package com.example

import com.example.ai.BrstiPersonality
import com.example.data.local.BrstiSettings
import com.example.data.local.MemoryPreferenceEntity
import com.example.device.MathEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun mathEvaluator_handlesArithmeticAndFunctions() {
        val res1 = MathEvaluator.evaluate("(25 * 4) + sqrt(144)")
        assertEquals(112.0, res1.getOrThrow(), 1e-6)

        val res2 = MathEvaluator.evaluate("2 ^ 5 - 10")
        assertEquals(22.0, res2.getOrThrow(), 1e-6)
    }

    @Test
    fun personality_personalizesForOwnerAndRespectsMemoryConsent() {
        val withConsent = BrstiPersonality.buildSystemInstruction(
            settings = BrstiSettings(ownerName = "Swapnil", memoryConsentGranted = true),
            memories = listOf(MemoryPreferenceEntity(key = "tea", value = "Masala Chai"))
        )
        assertTrue(withConsent.contains("Swapnil"))
        assertTrue(withConsent.contains("Masala Chai"))

        val withoutConsent = BrstiPersonality.buildSystemInstruction(
            settings = BrstiSettings(ownerName = "Swapnil", memoryConsentGranted = false),
            memories = listOf(MemoryPreferenceEntity(key = "tea", value = "Masala Chai"))
        )
        assertTrue(!withoutConsent.contains("Masala Chai"))
    }

    @Test
    fun personality_defaultsToBrstiCutePersonaAndInjectsRulesAndMood() {
        val prompt = BrstiPersonality.buildSystemInstruction(
            settings = BrstiSettings(),
            memories = emptyList(),
            customRules = listOf("Always greet in Bengali first", "Keep replies under 2 lines"),
            secretMoodMode = "Playful & Flirty"
        )
        assertTrue(prompt.contains("LANGUAGE & STYLE RULE"))
        assertTrue(prompt.contains("STRICT FEMALE PERSONA & VOICE RULE"))
        assertTrue(prompt.contains("UNLIMITED OPEN CONVERSATION & FAST REPLY RULE"))
        assertTrue(prompt.contains("CLEAN & RESPECTFUL SPEECH RULE"))
        assertTrue(prompt.contains("বৃষ্টি (Brsti Ai)"))
        assertTrue(prompt.contains("Companion Mood Preset: Playful & Flirty"))
        assertTrue(prompt.contains("USER CUSTOM RULES FOR BRSTI"))
        assertTrue(prompt.contains("Always greet in Bengali first"))
        assertTrue(prompt.contains("Keep replies under 2 lines"))
    }

    @Test
    fun settingsRepository_locksSingleCuteFemaleVoiceLeda() {
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Zephyr"))
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Sulafat"))
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Unknown"))
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Aoede"))
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Kore"))
        assertEquals("Leda", com.example.data.local.SettingsRepository.sanitizeFemaleVoice("Leda"))
    }

    @Test
    fun ownerVoiceVerifier_matchesSameHarmonicVoiceAndRejectsDifferentVoice() {
        fun synthVoice(f0Hz: Double, harmonicWeight: Double, seconds: Double = 1.0): ByteArray {
            val sr = 16000
            val count = (sr * seconds).toInt()
            val out = ByteArray(count * 2)
            for (i in 0 until count) {
                val t = i.toDouble() / sr
                val wave = 0.45 * kotlin.math.sin(2.0 * Math.PI * f0Hz * t) +
                    harmonicWeight * kotlin.math.sin(2.0 * Math.PI * f0Hz * 2.0 * t) +
                    0.2 * kotlin.math.sin(2.0 * Math.PI * f0Hz * 5.0 * t)
                val sample = (wave.coerceIn(-1.0, 1.0) * 18000).toInt().toShort()
                out[i * 2] = (sample.toInt() and 0xFF).toByte()
                out[i * 2 + 1] = ((sample.toInt() shr 8) and 0xFF).toByte()
            }
            return out
        }

        val ownerPcm = synthVoice(140.0, 0.35)
        val profile = com.example.voice.OwnerVoiceVerifier.buildProfile(ownerPcm).getOrThrow()
        assertTrue(profile.isEnrolled)

        val sameOwnerResult = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(
            synthVoice(142.0, 0.34),
            profile
        )
        assertTrue(sameOwnerResult.matched)

        val otherSpeakerResult = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(
            synthVoice(315.0, 0.05),
            profile
        )
        assertTrue(!otherSpeakerResult.matched)
    }

    @Test
    fun ownerVoiceProfile_serializesAndDeserializesWithoutCompilerPlugin() {
        val original = com.example.data.local.OwnerVoiceProfile(
            pitchMeanHz = 152.5f,
            pitchStdHz = 14.25f,
            spectralCentroidHz = 1450.0f,
            zcrMean = 0.09f,
            melBands = listOf(0.1f, -0.25f, 0.44f, 0.8f),
            enrolledAtEpochMs = 1794968451141L
        )
        val json = original.toJsonString()
        val decoded = com.example.data.local.OwnerVoiceProfile.fromJsonString(json)
        assertEquals(original, decoded)
        assertTrue(decoded?.isEnrolled == true)

        val withNaN = original.copy(pitchMeanHz = Float.NaN, melBands = listOf(Float.POSITIVE_INFINITY, 0.5f))
        val safeDecoded = com.example.data.local.OwnerVoiceProfile.fromJsonString(withNaN.toJsonString())
        assertTrue(safeDecoded != null)
        assertEquals(0f, safeDecoded!!.pitchMeanHz, 1e-6f)
        assertEquals(listOf(0f, 0.5f), safeDecoded.melBands)
    }

    @Test
    fun fallbackVoicePipeline_buildsValidRiffWavHeader() {
        val pcm = ByteArray(3200) { (it % 127).toByte() }
        val wav = com.example.ai.FallbackVoicePipeline.buildWavBytes(pcm, sampleRate = 16000)

        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))

        // Little-endian total chunk size = pcm.size + 36
        val riffSize = (wav[4].toInt() and 0xff) or
            ((wav[5].toInt() and 0xff) shl 8) or
            ((wav[6].toInt() and 0xff) shl 16) or
            ((wav[7].toInt() and 0xff) shl 24)
        assertEquals(pcm.size + 36, riffSize)

        // Little-endian data sub-chunk size = pcm.size
        val dataSize = (wav[40].toInt() and 0xff) or
            ((wav[41].toInt() and 0xff) shl 8) or
            ((wav[42].toInt() and 0xff) shl 16) or
            ((wav[43].toInt() and 0xff) shl 24)
        assertEquals(pcm.size, dataSize)
    }

    @Test
    fun fallbackVoicePipeline_prefersFemaleBengaliTtsOverMaleVoices() {
        val bnfFemaleIn = com.example.ai.FallbackVoicePipeline.scoreFemaleBengaliVoice(
            voiceName = "bn-in-x-bnf-local",
            countryCode = "IN",
            isNetworkRequired = false,
            features = emptySet()
        )
        val bndMaleBd = com.example.ai.FallbackVoicePipeline.scoreFemaleBengaliVoice(
            voiceName = "bn-bd-x-bnd-local",
            countryCode = "BD",
            isNetworkRequired = false,
            features = emptySet()
        )
        val bnmMaleIn = com.example.ai.FallbackVoicePipeline.scoreFemaleBengaliVoice(
            voiceName = "bn-in-x-bnm-local",
            countryCode = "IN",
            isNetworkRequired = false,
            features = emptySet()
        )
        val metadataFemale = com.example.ai.FallbackVoicePipeline.scoreFemaleBengaliVoice(
            voiceName = "custom-vendor-voice",
            countryCode = "BD",
            isNetworkRequired = false,
            features = setOf("female")
        )

        assertTrue("bn-in-x-bnf-local ($bnfFemaleIn) must outscore bn-bd-x-bnd-local ($bndMaleBd)", bnfFemaleIn > bndMaleBd)
        assertTrue("bn-in-x-bnf-local ($bnfFemaleIn) must outscore bn-in-x-bnm-local ($bnmMaleIn)", bnfFemaleIn > bnmMaleIn)
        assertTrue("bnd male voice should have negative score ($bndMaleBd)", bndMaleBd < 0)
        assertTrue("metadata female voice should have high positive score ($metadataFemale)", metadataFemale >= 400)
    }

    @Test
    fun fallbackVoicePipeline_normalizesQuietPcmWithoutBoostingSilence() {
        val quietPcm = ByteArray(200)
        // Amplitude = 1000 (quiet speech)
        for (i in 0 until 100) {
            val s = if (i % 2 == 0) 1000 else -1000
            quietPcm[i * 2] = (s and 0xFF).toByte()
            quietPcm[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        val normalized = com.example.ai.FallbackVoicePipeline.normalizePcmForAsr(quietPcm)
        val firstSample = ((normalized[1].toInt() shl 8) or (normalized[0].toInt() and 0xFF))
        assertEquals(3500, firstSample)

        val silencePcm = ByteArray(200) { 10 }
        val normalizedSilence = com.example.ai.FallbackVoicePipeline.normalizePcmForAsr(silencePcm)
        // Below maxAbs threshold (<250): peak gain does not amplify background noise
        assertTrue(normalizedSilence.isEmpty().not())
    }

    @Test
    fun customVoiceManager_mapsPitchAndDefaultSubtitlesDisabled() {
        val lowFemalePitch = com.example.voice.CustomVoiceManager.mapVocalHzToTtsPitch(145f)
        val brightFemalePitch = com.example.voice.CustomVoiceManager.mapVocalHzToTtsPitch(275f)
        assertTrue(lowFemalePitch in 0.92f..1.62f)
        assertTrue(brightFemalePitch in 0.92f..1.62f)
        assertTrue(brightFemalePitch > lowFemalePitch)

        val defaultSettings = BrstiSettings()
        assertEquals(false, defaultSettings.liveSubtitlesEnabled)
    }

    @Test
    fun screenShareService_scalesScreenDimensionsEvenlyWithinMax() {
        val (wPortrait, hPortrait) = com.example.service.ScreenShareService.computeScaledDimensions(1080, 2400, maxDim = 768)
        assertTrue(wPortrait in 300..768)
        assertEquals(768, hPortrait)
        assertEquals(0, wPortrait % 2)
        assertEquals(0, hPortrait % 2)

        val (wSmall, hSmall) = com.example.service.ScreenShareService.computeScaledDimensions(360, 640, maxDim = 768)
        assertEquals(360, wSmall)
        assertEquals(640, hSmall)
    }

    @Test
    fun appCheckTokenHelper_validatesUuidFormatStrictly() {
        assertTrue(com.example.ai.AppCheckTokenHelper.isValidUuidFormat("a1b2c3d4-e5f6-4789-abcd-0123456789ef"))
        assertTrue(com.example.ai.AppCheckTokenHelper.isValidUuidFormat("  A1B2C3D4-E5F6-4789-ABCD-0123456789EF  "))
        assertTrue(!com.example.ai.AppCheckTokenHelper.isValidUuidFormat(""))
        assertTrue(!com.example.ai.AppCheckTokenHelper.isValidUuidFormat("not-a-uuid"))
        assertTrue(!com.example.ai.AppCheckTokenHelper.isValidUuidFormat("a1b2c3d4e5f64789abcd0123456789ef"))
    }

    @Test
    fun tempCodeUtils_enforcesTempCodeExpiryAndAdminBypass() {
        val code = "482910"
        val hash = com.example.data.cloud.TempCodeUtils.sha256Hex(code)
        assertEquals(64, hash.length)
        assertEquals(hash, com.example.data.cloud.TempCodeUtils.sha256Hex("  482910 "))

        val now = 1_750_000_000_000L
        val activeConfig = com.example.data.cloud.AccessControlCloudConfig(
            ownerUid = "admin-uid",
            tempCodeEnabled = true,
            tempVerifyCodeHash = hash,
            tempCodeExpiresAtMs = now + 60_000L,
            allowUserVoiceTalk = true,
            allowUserAutoPaste = false
        )

        val userLocked = com.example.data.cloud.AppUserCloudAccount(userId = "u1", role = "USER", tempCodeUnlocked = false)
        assertTrue(!com.example.data.cloud.TempCodeUtils.isUserUnlocked(false, activeConfig, userLocked, "", now))
        assertTrue(!com.example.data.cloud.TempCodeUtils.canCurrentUserTalk(false, activeConfig, userLocked, "", now))

        // Valid code unlocks user for talk, while Admin toggle still restricts user auto-paste
        assertTrue(com.example.data.cloud.TempCodeUtils.isEnteredCodeValid("482910", activeConfig, now))
        assertTrue(!com.example.data.cloud.TempCodeUtils.isEnteredCodeValid("999999", activeConfig, now))
        assertTrue(com.example.data.cloud.TempCodeUtils.canCurrentUserTalk(false, activeConfig, userLocked, hash, now))
        assertTrue(!com.example.data.cloud.TempCodeUtils.canCurrentUserAutoPaste(false, activeConfig, userLocked, hash, now))

        // Expired code re-locks user
        assertTrue(!com.example.data.cloud.TempCodeUtils.isUserUnlocked(false, activeConfig, userLocked.copy(tempCodeUnlocked = true), hash, now + 120_000L))
        assertTrue(!com.example.data.cloud.TempCodeUtils.canCurrentUserTalk(false, activeConfig, userLocked.copy(tempCodeUnlocked = true), hash, now + 120_000L))

        // Admin always bypasses temp code & user lockouts even when expired or locked
        val lockedAllUsersConfig = activeConfig.copy(allowUserVoiceTalk = false, allowUserAutoPaste = false)
        assertTrue(com.example.data.cloud.TempCodeUtils.canCurrentUserTalk(true, lockedAllUsersConfig, null, "", now + 120_000L))
        assertTrue(com.example.data.cloud.TempCodeUtils.canCurrentUserAutoPaste(true, lockedAllUsersConfig, null, "", now + 120_000L))
    }

    @Test
    fun speechSanitizer_removesProfanityMarkdownAndRepeatedSentences() {
        val dirty = "**শোনো বস**, what the fuck! ঠিক আছে। ঠিক আছে। সব সুন্দর চলবে। [SILENCE]"
        val clean = com.example.ai.SpeechSanitizer.sanitizeReply(dirty, "রাহুল")
        assertTrue(!clean.contains("fuck", ignoreCase = true))
        assertTrue(!clean.contains("*"))
        assertTrue(!clean.contains("[SILENCE]"))

        // Duplicate consecutive "ঠিক আছে।" collapsed to a single occurrence while subsequent sentence stays intact
        val occurrences = clean.split("ঠিক আছে।").size - 1
        assertEquals(1, occurrences)
        assertTrue(clean.contains("সব সুন্দর চলবে।"))

        val emptyFallback = com.example.ai.SpeechSanitizer.sanitizeReply("  [SILENCE]  ", "রাহুল")
        assertEquals("", emptyFallback)
    }

    @Test
    fun customVoiceAudioProcessor_parsesValidWavPcmCorrectly() {
        val pcm = ByteArray(1600) { (it % 97).toByte() }
        val wav = com.example.ai.FallbackVoicePipeline.buildWavBytes(pcm, sampleRate = 24000)
        val parsed = com.example.voice.CustomVoiceAudioProcessor.parseWavPcm(wav)

        assertTrue(parsed != null)
        assertEquals(24000, parsed!!.sampleRate)
        assertEquals(1, parsed.channels)
        assertEquals(16, parsed.bitsPerSample)
        assertEquals(pcm.size, parsed.pcmData.size)
        assertEquals(pcm[42], parsed.pcmData[42])
    }

    @Test
    fun settings_defaultsToPoojaSweetAnimeVoicePreset() {
        val poojaDefaults = BrstiSettings()
        assertEquals(com.example.data.local.SettingsRepository.VOICE_PRESET_POOJA, poojaDefaults.voiceProfilePreset)
        assertTrue(poojaDefaults.shouldUseModulatedVoice())
        assertEquals(1.38f, poojaDefaults.effectiveVoicePitch(), 1e-4f)
        assertEquals(1.04f, poojaDefaults.effectiveVoiceSpeed(), 1e-4f)
        assertTrue(poojaDefaults.activeVoiceDisplayLabel().contains("Pooja"))

        val ledaMode = poojaDefaults.copy(
            voiceProfilePreset = com.example.data.local.SettingsRepository.VOICE_PRESET_LEDA
        )
        assertTrue(!ledaMode.shouldUseModulatedVoice())
        assertEquals(1.0f, ledaMode.effectiveVoicePitch(), 1e-4f)
    }

    @Test
    fun personality_teachesVoicePersonaAndNewDeviceToolsWithoutAdminLeak() {
        val settings = BrstiSettings(
            ownerName = "রাহুল",
            voiceProfilePreset = com.example.data.local.SettingsRepository.VOICE_PRESET_POOJA,
            cachedCreatorName = "রাহুল ইসলাম",
            cachedCreatorBio = "প্রিয় রঙ নীল এবং কফি পছন্দ",
            currentSpeakerIsAdmin = true
        )
        val prompt = BrstiPersonality.buildSystemInstruction(settings, emptyList())
        assertTrue(prompt.contains("Pooja"))
        assertTrue(prompt.contains("রাহুল"))
        assertTrue(prompt.contains("রাহুল ইসলাম"))
        assertTrue(prompt.contains("প্রিয় রঙ নীল"))
        assertFalse(prompt.contains("PERMANENT ADMIN & MASTER"))
        assertTrue(prompt.contains("searchInApp"))
        assertTrue(prompt.contains("controlScreenLight"))
        assertTrue(prompt.contains("sendVoiceMessage"))
        assertTrue(prompt.contains("openPhotoEditor"))
    }

    @Test
    fun geminiImageStudio_detectsPhotoEditIntentsAndBuildsPrompts() {
        assertTrue(
            com.example.ai.GeminiImageStudio.isPhotoEditOrGenRequest(
                prompt = "আমাকে কক্সবাজারের সমুদ্র সৈকতে বসিয়ে দাও এবং চোখে সানগ্লাস লাগিয়ে দাও",
                hasAttachedImage = true,
                explicitEditMode = false
            )
        )
        assertTrue(
            com.example.ai.GeminiImageStudio.isPhotoEditOrGenRequest(
                prompt = "বৃষ্টিতে ভেজা সুন্দর একটি এনিমে মেয়ের ছবি বানাও",
                hasAttachedImage = false,
                explicitEditMode = false
            )
        )
        assertTrue(
            !com.example.ai.GeminiImageStudio.isPhotoEditOrGenRequest(
                prompt = "আজকের আবহাওয়া কেমন?",
                hasAttachedImage = false,
                explicitEditMode = false
            )
        )

        val dualPrompt = com.example.ai.GeminiImageStudio.buildEditPrompt(
            userInstruction = "Put subject beside the car",
            hasPrimary = true,
            hasSecondary = true
        )
        assertTrue(dualPrompt.contains("two provided images"))
        assertTrue(dualPrompt.contains("Put subject beside the car"))

        val singlePrompt = com.example.ai.GeminiImageStudio.buildEditPrompt(
            userInstruction = "চোখে কালো চশমা পরাও",
            hasPrimary = true,
            hasSecondary = false
        )
        assertTrue(singlePrompt.contains("Edit the provided photo"))
        assertTrue(singlePrompt.contains("চোখে কালো চশমা পরাও"))
    }

    @Test
    fun voiceMessageSender_resamplesAndDownmixesMono16BitPcmCleanly() {
        // Stereo 4 frames: (1000, 3000) -> 2000; (-2000, 2000) -> 0
        val stereo = byteArrayOf(
            (1000 and 0xFF).toByte(), (1000 shr 8).toByte(),
            (3000 and 0xFF).toByte(), (3000 shr 8).toByte(),
            ((-2000) and 0xFF).toByte(), ((-2000) shr 8).toByte(),
            (2000 and 0xFF).toByte(), (2000 shr 8).toByte()
        )
        val mono = com.example.voice.VoiceMessageSender.convertToMono16BitPcm(stereo, channels = 2)
        assertEquals(4, mono.size)
        val frame0 = ((mono[1].toInt() shl 8) or (mono[0].toInt() and 0xFF)).toShort().toInt()
        val frame1 = ((mono[3].toInt() shl 8) or (mono[2].toInt() and 0xFF)).toShort().toInt()
        assertEquals(2000, frame0)
        assertEquals(0, frame1)

        // Upshifting pitch by 1.25x compacts 200 samples down to 160 samples (even-aligned bytes)
        val monoInput = ByteArray(400) { (it % 120).toByte() }
        val shifted = com.example.voice.VoiceMessageSender.resampleMono16BitPcm(monoInput, speedUpPitchRatio = 1.25f)
        assertEquals(320, shifted.size)
        assertEquals(0, shifted.size % 2)
    }

    @Test
    fun voiceMessageSender_parsesNaturalBengaliVoiceCommandsWithoutTreatingPronounsAsContacts() {
        val currentChatCmd = com.example.voice.VoiceMessageSender.parseVoiceMessageCommand(
            "উনাকে একটি ভয়েস মেসেজ পাঠাও বল আমি এখন আসছি"
        )
        assertTrue(currentChatCmd != null)
        assertEquals("আমি এখন আসছি", currentChatCmd!!.spokenText)
        assertEquals("", currentChatCmd.appName)
        assertEquals("", currentChatCmd.recipientName)

        val whatsappNamedCmd = com.example.voice.VoiceMessageSender.parseVoiceMessageCommand(
            "হোয়াটসঅ্যাপে করিমকে একটি ভয়েস মেসেজ পাঠাও বলো আমি ৫ মিনিটে আসছি"
        )
        assertTrue(whatsappNamedCmd != null)
        assertEquals("WhatsApp", whatsappNamedCmd!!.appName)
        assertEquals("করিম", whatsappNamedCmd.recipientName)
        assertEquals("আমি ৫ মিনিটে আসছি", whatsappNamedCmd.spokenText)

        assertTrue(com.example.voice.VoiceMessageSender.isCurrentChatPronoun("উনাকে"))
        assertTrue(com.example.voice.VoiceMessageSender.isCurrentChatPronoun("তাকে"))
        assertTrue(!com.example.voice.VoiceMessageSender.isCurrentChatPronoun("করিম"))
    }

    @Test
    fun callGuardian_defaultsEnabledAndDetectsUrgentTranscriptPhrases() {
        val defaultCloudConfig = com.example.data.cloud.AccessControlCloudConfig()
        assertTrue("Call Guardian should be active by default for all apps", defaultCloudConfig.callGuardianEnabled)

        val defaultStatus = com.example.service.CallGuardianStatus()
        assertEquals(com.example.service.CallGuardianPhase.IDLE, defaultStatus.phase)
        assertTrue(defaultStatus.enabled)

        assertTrue(
            com.example.service.CallGuardianCoordinator.isUrgentCallerTranscript(
                callerSpeech = "ভাই খুব জরুরি দরকার ছিল, আমি ওর সাথে কথা বলতে চাই",
                customEscalatePhrase = "আমি ওর সাথে কথা বলতে চাই"
            )
        )
        assertTrue(
            !com.example.service.CallGuardianCoordinator.isUrgentCallerTranscript(
                callerSpeech = "নাহ শুধু এমনি কল দিয়েছিলাম",
                customEscalatePhrase = "আমি ওর সাথে কথা বলতে চাই"
            )
        )
        assertTrue(com.example.service.CallGuardianPhase.values().contains(com.example.service.CallGuardianPhase.INCOMING_CHOICE))
    }

    @Test
    fun smartUtilityEngine_convertsUnitsLandAndCurrencies() {
        val landRes = com.example.device.SmartUtilityEngine.convertUnitOrLand(1.0, "বিঘা", "কাঠা")
        assertTrue(landRes.isSuccess)
        assertEquals(20.0, landRes.getOrThrow().outputValue, 0.001)

        val tempRes = com.example.device.SmartUtilityEngine.convertUnitOrLand(100.0, "c", "f")
        assertTrue(tempRes.isSuccess)
        assertEquals(212.0, tempRes.getOrThrow().outputValue, 0.001)

        val distRes = com.example.device.SmartUtilityEngine.convertUnitOrLand(5.0, "km", "m")
        assertTrue(distRes.isSuccess)
        assertEquals(5000.0, distRes.getOrThrow().outputValue, 0.001)

        assertEquals("USD", com.example.device.SmartUtilityEngine.normalizeCurrencyCode("ডলার"))
        assertEquals("BDT", com.example.device.SmartUtilityEngine.normalizeCurrencyCode("টাকা"))
        assertEquals("SAR", com.example.device.SmartUtilityEngine.normalizeCurrencyCode("রিয়াল"))
    }

    @Test
    fun mobileControlManager_convertsVolumeBrightnessTimeoutAndRingerProfilesCleanly() {
        assertEquals(8, com.example.device.MobileControlManager.percentToStreamIndex(50, 15))
        assertEquals(15, com.example.device.MobileControlManager.percentToStreamIndex(100, 15))
        assertEquals(0, com.example.device.MobileControlManager.percentToStreamIndex(-10, 15))
        assertEquals(53, com.example.device.MobileControlManager.streamIndexToPercent(8, 15))

        assertEquals(255, com.example.device.MobileControlManager.percentToBrightnessValue(100))
        assertEquals(14, com.example.device.MobileControlManager.percentToBrightnessValue(5))
        assertEquals(100, com.example.device.MobileControlManager.brightnessValueToPercent(255))

        assertEquals("30সেঃ", com.example.device.MobileControlManager.formatTimeoutLabel(30))
        assertEquals("2মিঃ", com.example.device.MobileControlManager.formatTimeoutLabel(120))
        assertEquals("1মিঃ 30সেঃ", com.example.device.MobileControlManager.formatTimeoutLabel(90))

        assertEquals(
            com.example.device.RingerProfile.SILENT,
            com.example.device.RingerProfile.fromCommand("সাইলেন্ট করো")
        )
        assertEquals(
            com.example.device.RingerProfile.VIBRATE,
            com.example.device.RingerProfile.fromCommand("vibrate")
        )
        assertEquals(
            com.example.device.RingerProfile.NORMAL,
            com.example.device.RingerProfile.fromCommand("রিং চালু")
        )
    }

    @Test
    fun videoEditorAutomationEngine_normalizesActionsAndDetectsEditors() {
        assertEquals(
            com.example.device.VideoEditorAutomationEngine.EditorAction.ADD_EFFECT,
            com.example.device.VideoEditorAutomationEngine.normalizeEditorAction("স্পেশাল ইফেক্ট দাও")
        )
        assertEquals(
            com.example.device.VideoEditorAutomationEngine.EditorAction.ADD_ANIMATION,
            com.example.device.VideoEditorAutomationEngine.normalizeEditorAction("ভিডিও অ্যানিমেশন")
        )
        assertEquals(
            com.example.device.VideoEditorAutomationEngine.EditorAction.APPLY_FILTER_COLOR,
            com.example.device.VideoEditorAutomationEngine.normalizeEditorAction("color filter")
        )
        assertEquals(
            com.example.device.VideoEditorAutomationEngine.EditorAction.AUTO_FULL_EDIT,
            com.example.device.VideoEditorAutomationEngine.normalizeEditorAction("সব নিজে এডিট করো")
        )
        assertEquals(
            com.example.device.VideoEditorAutomationEngine.EditorAction.EXPORT_VIDEO,
            com.example.device.VideoEditorAutomationEngine.normalizeEditorAction("ভিডিও এক্সপোর্ট")
        )

        val fxKeywords = com.example.device.VideoEditorAutomationEngine.keywordsForEditorAction(
            com.example.device.VideoEditorAutomationEngine.EditorAction.ADD_EFFECT
        )
        assertTrue(fxKeywords.contains("Effects"))
        assertTrue(fxKeywords.contains("VFX"))

        assertTrue(com.example.device.VideoEditorAutomationEngine.isKnownVideoEditorPackage("com.lemon.lvoverseas"))
        assertTrue(com.example.device.VideoEditorAutomationEngine.isKnownVideoEditorPackage("com.camerasideas.instashot"))
        assertFalse(com.example.device.VideoEditorAutomationEngine.isKnownVideoEditorPackage("com.whatsapp"))
    }

    @Test
    fun appUserCloudAccount_sortsAdminsFirstThenNewestAndFormatsRoleLabels() {
        val olderUser = com.example.data.cloud.AppUserCloudAccount(
            userId = "u_old",
            displayName = "আরিফ হাসান",
            deviceId = "dev_old123",
            role = "USER",
            deviceModel = "Samsung Galaxy A54",
            createdAt = com.google.firebase.Timestamp(1_700_000_100L, 0)
        )
        val newerUser = com.example.data.cloud.AppUserCloudAccount(
            userId = "u_new",
            displayName = "তানিয়া আক্তার",
            deviceId = "",
            role = "USER",
            deviceModel = "Redmi Note 13",
            createdAt = com.google.firebase.Timestamp(1_700_000_500L, 0)
        )
        val adminOwner = com.example.data.cloud.AppUserCloudAccount(
            userId = "a_owner",
            displayName = "মালিক রাহুল",
            deviceId = "dev_owner999",
            role = "ADMIN",
            deviceModel = "Pixel 9 Pro",
            createdAt = com.google.firebase.Timestamp(1_700_000_000L, 0)
        )

        val sorted = com.example.data.cloud.AppUserCloudAccount.sortForAdminDirectory(
            listOf(olderUser, newerUser, adminOwner)
        )
        assertEquals(listOf("a_owner", "u_new", "u_old"), sorted.map { it.userId })
        assertEquals("এডমিন", adminOwner.roleDisplayLabel)
        assertEquals("ইউজার", newerUser.roleDisplayLabel)
        assertEquals("dev_old123", olderUser.effectiveBanDeviceId())
        assertEquals("uid_u_new", newerUser.effectiveBanDeviceId())
    }

    @Test
    fun broadcastLinkUtils_andDefaultShutdownTitleAreSafe() {
        val defaultCfg = com.example.data.cloud.AccessControlCloudConfig()
        assertEquals("Brsti Server Shutdown", defaultCfg.broadcastPopupTitle)
        assertFalse(defaultCfg.serverShutdownEnabled)
        assertFalse(defaultCfg.updatePopupEnabled)

        assertEquals(
            "https://naira-app.example.com/download",
            com.example.data.cloud.BroadcastLinkUtils.normalizeWebsiteUrl("naira-app.example.com/download")
        )
        assertEquals(
            "https://example.com/apk",
            com.example.data.cloud.BroadcastLinkUtils.normalizeWebsiteUrl("  https://example.com/apk  ")
        )
        assertEquals("", com.example.data.cloud.BroadcastLinkUtils.normalizeWebsiteUrl("javascript:alert(1)"))
    }

    @Test
    fun abuseDetector_flagsProfanityAndAllowsNormalBengaliConversation() {
        assertFalse(com.example.ai.AbuseDetector.containsAbuse(""))
        assertFalse(com.example.ai.AbuseDetector.containsAbuse("বৃষ্টি কেমন আছো? আমার জন্য একটি সুন্দর ছবি এডিট করে দাও।"))
        assertFalse(com.example.ai.AbuseDetector.containsAbuse("Good morning Brsti, build a neon heart canvas animation"))

        assertTrue(com.example.ai.AbuseDetector.containsAbuse("তুই একটা খানকি"))
        assertTrue(com.example.ai.AbuseDetector.containsAbuse("fuck you brsti"))
        assertTrue(com.example.ai.AbuseDetector.containsAbuse("madarchod"))
        assertFalse(com.example.ai.AbuseDetector.detectAbuseReason("হারামি").isNullOrBlank())
    }

    @Test
    fun geminiCodeStudioEngine_extractsHtmlAndNoteFromMarkdownFences() {
        val raw = """
            <!-- NAIRA_NOTE: নিয়ন হার্ট অ্যানিমেশন তৈরি হয়েছে! -->
            ```html
            <!DOCTYPE html>
            <html>
            <body style="background:#000"><canvas id="c"></canvas></body>
            </html>
            ```
        """.trimIndent()

        val note = com.example.ai.GeminiCodeStudioEngine.extractNairaNote(raw)
        val html = com.example.ai.GeminiCodeStudioEngine.extractHtmlDocument(raw)

        assertEquals("নিয়ন হার্ট অ্যানিমেশন তৈরি হয়েছে!", note)
        assertTrue(html.startsWith("<!DOCTYPE html>"))
        assertTrue(html.contains("<canvas id=\"c\"></canvas>"))
        assertFalse(html.contains("NAIRA_NOTE"))
        assertFalse(html.contains("```"))
    }

    @Test
    fun sharedGeminiRuntime_usesSupportedModelsRedactsKeysAndEnforcesQuotas() {
        val supported = com.example.ai.SharedGeminiRuntime.SUPPORTED_CHAT_MODELS
        assertTrue(supported.contains("gemini-2.5-flash"))
        assertTrue(supported.contains("gemini-3.8-flash"))
        assertTrue(supported.contains("gemini-4-hydrogen"))
        assertTrue(supported.contains("gemini-3.5-flash-lite"))
        assertTrue(supported.contains("gemini-4-argon"))
        assertTrue(supported.none { it.contains("gemini-2.0") })

        assertEquals(
            "gemini-2.5-flash",
            com.example.ai.SharedGeminiRuntime.normalizeChatModel("gemini-2.0-flash")
        )
        assertEquals(
            "gemini-4-hydrogen",
            com.example.ai.SharedGeminiRuntime.normalizeChatModel("gemini-4-hydrogen")
        )

        val leaked = "Request failed at https://host/models/m?key=AIzaSyDummyKey1234567890abcd and body AIzaSyAnotherKey9876543210"
        val sanitized = com.example.ai.SharedGeminiRuntime.sanitizeErrorMessage(leaked)
        assertFalse(sanitized.contains("AIzaSyDummyKey"))
        assertFalse(sanitized.contains("AIzaSyAnotherKey"))
        assertTrue(sanitized.contains("[HIDDEN]") || sanitized.contains("[KEY_HIDDEN]"))

        assertTrue(com.example.ai.SharedGeminiRuntime.shouldFailoverToNextModel("মডেল পাওয়া যায়নি (404)"))
        assertTrue(com.example.ai.SharedGeminiRuntime.shouldFailoverToNextModel("Service temporarily unavailable (503)"))
        assertFalse(com.example.ai.SharedGeminiRuntime.shouldFailoverToNextModel("এডমিনের দেওয়া Gemini API Key সঠিক নয় বা নিষ্ক্রিয় আছে।"))
        assertFalse(com.example.ai.SharedGeminiRuntime.shouldFailoverToNextModel("API Key অনুমতি দিচ্ছে না (403)"))

        var fakeClockMs = 1_750_000_000_000L
        var fakeDay = "2026-12-07"
        val tracker = com.example.ai.QuotaTracker(
            timeProvider = { fakeClockMs },
            dayProvider = { fakeDay }
        )
        // Enforce RPM = 2, daily = 3
        assertEquals(null, tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3))
        assertEquals(null, tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3))
        assertTrue(tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3) != null)

        // Advance >60s so RPM window clears; daily count reaches 3
        fakeClockMs += 65_000L
        assertEquals(null, tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3))
        assertTrue(tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3) != null)

        // Next day resets daily count
        fakeDay = "2026-12-08"
        assertEquals(null, tracker.tryAcquire(rpmLimit = 2, dailyLimit = 3))
    }

    @Test
    fun ownerVoiceVerifier_antiSpoofingRejectsNoiseAndPureToneButPassesMultiHarmonicVoice() {
        val sr = 16000
        val count = sr // 1s

        // 1) White noise -> rejected by anti-spoofing liveness
        val rng = java.util.Random(42L)
        val noisePcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val s = ((rng.nextDouble() * 2.0 - 1.0) * 16000).toInt().toShort()
            noisePcm[i * 2] = (s.toInt() and 0xFF).toByte()
            noisePcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val noiseLiveness = com.example.voice.OwnerVoiceVerifier.analyzeLiveness(noisePcm)
        assertFalse(noiseLiveness.passed)

        // 2) Single unmodulated pure sine wave -> rejected by anti-spoofing liveness
        val pureSinePcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val s = (kotlin.math.sin(2.0 * Math.PI * 220.0 * t) * 18000).toInt().toShort()
            pureSinePcm[i * 2] = (s.toInt() and 0xFF).toByte()
            pureSinePcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val sineLiveness = com.example.voice.OwnerVoiceVerifier.analyzeLiveness(pureSinePcm)
        assertFalse(sineLiveness.passed)

        // 3) Heavily clipped speaker distortion -> rejected by anti-spoofing liveness
        val clippedPcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val s = if ((i / 20) % 2 == 0) 32700 else -32700
            clippedPcm[i * 2] = (s and 0xFF).toByte()
            clippedPcm[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
        val clippedLiveness = com.example.voice.OwnerVoiceVerifier.analyzeLiveness(clippedPcm)
        assertFalse(clippedLiveness.passed)

        // 4) Natural multi-harmonic signal passes liveness & challenge phrases are populated
        val voicePcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val wave = 0.45 * kotlin.math.sin(2.0 * Math.PI * 155.0 * t) +
                0.35 * kotlin.math.sin(2.0 * Math.PI * 310.0 * t) +
                0.20 * kotlin.math.sin(2.0 * Math.PI * 775.0 * t)
            val s = (wave.coerceIn(-1.0, 1.0) * 17000).toInt().toShort()
            voicePcm[i * 2] = (s.toInt() and 0xFF).toByte()
            voicePcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        assertTrue(com.example.voice.OwnerVoiceVerifier.analyzeLiveness(voicePcm).passed)
        assertTrue(com.example.voice.OwnerVoiceVerifier.CHALLENGE_PHRASES.size >= 3)
        assertTrue(com.example.voice.OwnerVoiceVerifier.pickChallengePhrase(1).isNotBlank())
    }

    @Test
    fun brstiPersonality_includesCreatorIdentityWhileKeepingBrstiIdentity() {
        val settings = BrstiSettings(
            ownerName = "সাদিয়া",
            cachedAdminName = "মালিক রাহুল",
            cachedCreatorName = "রাহুল ইসলাম",
            cachedCreatorBio = "বাংলাদেশের একজন মোবাইল অ্যাপ ও এআই ডেভেলপার"
        )
        val prompt = BrstiPersonality.buildSystemInstruction(settings, emptyList())
        assertTrue(prompt.contains("বৃষ্টি (Brsti Ai)"))
        assertTrue(prompt.contains("সাদিয়া"))
        assertTrue(prompt.contains("রাহুল ইসলাম"))
        assertTrue(prompt.contains("বাংলাদেশের একজন মোবাইল অ্যাপ ও এআই ডেভেলপার"))
    }

    @Test
    fun accessControlCloudConfig_defaultsAndBoundsAreValid() {
        val cfg = com.example.data.cloud.AccessControlCloudConfig()
        assertEquals("gemini-3.8-flash", cfg.selectedGeminiModel)
        assertEquals(15, cfg.rateLimitRpm)
        assertEquals(500, cfg.dailyQuotaLimit)
        assertTrue(cfg.offlineModeEnabled)
        assertTrue(cfg.globalVoiceVerifyEnabled)
        assertEquals("", cfg.creatorName)
        assertEquals("", cfg.creatorBio)
    }

    @Test
    fun chatMessageEntity_supportsOfflinePendingSyncStatus() {
        val sentMsg = com.example.data.local.ChatMessageEntity(
            text = "হ্যালো বৃষ্টি",
            isFromUser = true
        )
        assertEquals("SENT", sentMsg.syncStatus)
        assertFalse(sentMsg.forcePhotoEdit)

        val pendingMsg = com.example.data.local.ChatMessageEntity(
            text = "অফলাইন প্রশ্ন",
            isFromUser = true,
            syncStatus = "PENDING",
            forcePhotoEdit = true
        )
        assertEquals("PENDING", pendingMsg.syncStatus)
        assertTrue(pendingMsg.forcePhotoEdit)
        assertEquals(3, com.example.data.local.BrstiDatabase.MIGRATION_3_4.startVersion)
        assertEquals(4, com.example.data.local.BrstiDatabase.MIGRATION_3_4.endVersion)
    }

    @Test
    fun offlineCommandRouter_detectsAppOpenExitHomeAndDeviceControls() {
        assertTrue(com.example.device.OfflineCommandRouter.parseIntent("ইউটিউব খোলো") is com.example.device.OfflineCommandIntent.OpenYouTube)
        assertEquals(
            com.example.device.OfflineCommandIntent.OpenVideoEditor("CapCut"),
            com.example.device.OfflineCommandRouter.parseIntent("CapCut ওপেন করো")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.OpenApp("whatsapp"),
            com.example.device.OfflineCommandRouter.parseIntent("হোয়াটসঅ্যাপ খোলো")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.ExitApp,
            com.example.device.OfflineCommandRouter.parseIntent("অ্যাপ থেকে বের হও")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.GoHome,
            com.example.device.OfflineCommandRouter.parseIntent("হোম স্ক্রিনে আনো")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.GoHome,
            com.example.device.OfflineCommandRouter.parseIntent("হোমে যাও")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.GoBack,
            com.example.device.OfflineCommandRouter.parseIntent("ব্যাক করো")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.ToggleFlashlight(true),
            com.example.device.OfflineCommandRouter.parseIntent("টর্চ জ্বালাও")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.AdjustVolume("down"),
            com.example.device.OfflineCommandRouter.parseIntent("ভলিউম কমাও")
        )
        assertTrue(com.example.device.OfflineCommandRouter.parseIntent("২৫ + ৭৫") is com.example.device.OfflineCommandIntent.CalculateMath)
        org.junit.Assert.assertNull(com.example.device.OfflineCommandRouter.parseIntent("বাংলাদেশের রাজধানী কী?"))
    }

    @Test
    fun sharedGeminiRuntime_recordsErrorsForAdminTelemetryOnly() {
        com.example.ai.SharedGeminiRuntime.recordApiError(
            raw = "Gemini error with key=AIzaSyTest1234567890123456789012345",
            source = "Chat"
        )
        val summary = com.example.ai.SharedGeminiRuntime.telemetry.value.lastErrorSummary
        assertTrue(summary.contains("[Chat]"))
        assertTrue(!summary.contains("AIzaSyTest"))
        assertTrue(summary.contains("[KEY_HIDDEN]") || summary.contains("[HIDDEN]"))
    }

    @Test
    fun nairaCharacterRigMath_drivesLipSyncBlinkAndArmGesturesSimultaneously() {
        // Lip open amount closes on WAITING or silence, modulates positively when speaking
        assertEquals(
            0f,
            com.example.ui.components.NairaCharacterRigMath.computeLipOpenAmount(
                mood = com.example.ui.state.AssistantMood.WAITING,
                audioLevel = 0.8f,
                syllablePhaseRad = 1.2f
            ),
            1e-4f
        )
        assertEquals(
            0f,
            com.example.ui.components.NairaCharacterRigMath.computeLipOpenAmount(
                mood = com.example.ui.state.AssistantMood.SPEAKING,
                audioLevel = 0.01f,
                syllablePhaseRad = 1.2f
            ),
            1e-4f
        )
        val lipOpen = com.example.ui.components.NairaCharacterRigMath.computeLipOpenAmount(
            mood = com.example.ui.state.AssistantMood.SPEAKING,
            audioLevel = 0.75f,
            syllablePhaseRad = (Math.PI / 2.0).toFloat()
        )
        assertTrue(lipOpen in 0.7f..0.8f)

        // Eye blink closes fully on SLEEPING, pulses near 0.92f, open otherwise
        assertEquals(
            1f,
            com.example.ui.components.NairaCharacterRigMath.computeBlinkAmount(
                mood = com.example.ui.state.AssistantMood.SLEEPING,
                blinkCycleProgress = 0.2f
            ),
            1e-4f
        )
        assertEquals(
            0f,
            com.example.ui.components.NairaCharacterRigMath.computeBlinkAmount(
                mood = com.example.ui.state.AssistantMood.SPEAKING,
                blinkCycleProgress = 0.4f
            ),
            1e-4f
        )
        assertTrue(
            com.example.ui.components.NairaCharacterRigMath.computeBlinkAmount(
                mood = com.example.ui.state.AssistantMood.SPEAKING,
                blinkCycleProgress = 0.92f
            ) > 0.8f
        )

        // Conversational arm/hand gestures animate asymmetrically during speech
        val gesture = com.example.ui.components.NairaCharacterRigMath.computeArmGestureAngles(
            mood = com.example.ui.state.AssistantMood.SPEAKING,
            emotionTone = com.example.ui.state.EmotionTone.PLAYFUL,
            audioLevel = 0.7f,
            gesturePhaseRad = 1.1f,
            breathPhaseRad = 0.3f,
            walkPhaseRad = 0f,
            isWalking = false
        )
        assertTrue(kotlin.math.abs(gesture.leftAngleDeg) > 1.0f || kotlin.math.abs(gesture.rightAngleDeg) > 1.0f)
        assertTrue(gesture.leftAngleDeg != gesture.rightAngleDeg)
    }

    @Test
    fun customVoiceAudioProcessor_computesCleanRmsGateForLipSync() {
        val silence = ByteArray(1600) { 0 }
        assertEquals(0f, com.example.voice.CustomVoiceAudioProcessor.computeRmsNormalized(silence, 0, silence.size), 1e-4f)

        val speechPcm = ByteArray(1600)
        for (i in 0 until 800) {
            val s = (kotlin.math.sin(2.0 * Math.PI * 220.0 * i / 16000.0) * 6500).toInt().toShort()
            speechPcm[i * 2] = (s.toInt() and 0xFF).toByte()
            speechPcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val level = com.example.voice.CustomVoiceAudioProcessor.computeRmsNormalized(speechPcm, 0, speechPcm.size)
        assertTrue(level in 0.1f..1.0f)
    }

    @Test
    fun geminiImageStudio_detectsCharacterAppearanceAndLocksIdentityPrompt() {
        assertTrue(com.example.ai.GeminiImageStudio.isCharacterAppearanceRequest("তোমার পোশাক বদলে লাল শাড়ি পরো"))
        assertTrue(com.example.ai.GeminiImageStudio.isCharacterAppearanceRequest("বৃষ্টির চুল ও ড্রেস বদলে কালো জ্যাকেট করো"))
        assertTrue(com.example.ai.GeminiImageStudio.isCharacterAppearanceRequest("বাংলাদেশের নরমাল থ্রি-পিস পরিয়ে দাও"))
        assertFalse(com.example.ai.GeminiImageStudio.isCharacterAppearanceRequest("আমাকে লাল শাড়ি পরিয়ে দাও"))
        assertFalse(com.example.ai.GeminiImageStudio.isCharacterAppearanceRequest("আজকের আবহাওয়া কেমন?"))

        val prompt = com.example.ai.GeminiImageStudio.buildCharacterAppearancePrompt(
            styleInstruction = "লাল শাড়ি পরো",
            hasUploadedFace = true
        )
        assertTrue(prompt.contains("FACE IDENTITY (100% LOCKED)"))
        assertTrue(prompt.contains("BODY & POSE PROPORTIONS (100% LOCKED)"))
        assertTrue(prompt.contains("লাল শাড়ি পরো"))
        assertTrue(prompt.contains("uploaded reference face photo"))
    }

    @Test
    fun brstiTools_andSettingsSupportCharacterAppearanceCustomization() {
        val coreTools = com.example.ai.BrstiTools.buildCoreTools()
        val allTools = com.example.ai.BrstiTools.buildAllTools()
        val restToolsJson = com.example.ai.BrstiTools.buildAllRestToolsJson().toString()
        val defaults = BrstiSettings()
        assertEquals("", defaults.customFacePhotoUri)
        assertEquals("", defaults.customCharacterImageUri)
        assertEquals("", defaults.characterStyleSummary)
        assertTrue(coreTools.isNotEmpty())
        assertTrue(allTools.isNotEmpty())
        assertTrue(restToolsJson.contains("\"customizeNairaAppearance\""))
        val personality = BrstiPersonality.buildSystemInstruction(defaults, emptyList())
        assertTrue(personality.contains("customizeNairaAppearance"))
    }

    @Test
    fun groqElevenLabsRuntime_parsesHeadersDurationsSubscriptionsAndRedactsAllKeys() {
        val ms = com.example.ai.GroqElevenLabsRuntime.parseDurationTextToMs("1m30s")
        assertEquals(90_000L, ms)
        assertEquals(6_500L, com.example.ai.GroqElevenLabsRuntime.parseDurationTextToMs("6.5s"))

        val headers = okhttp3.Headers.headersOf(
            "x-ratelimit-limit-requests", "14400",
            "x-ratelimit-remaining-requests", "14390",
            "x-ratelimit-reset-requests", "2m15s",
            "x-ratelimit-limit-tokens", "600000",
            "x-ratelimit-remaining-tokens", "598500",
            "x-ratelimit-reset-tokens", "45s",
            "retry-after", "12"
        )
        val rl = com.example.ai.GroqElevenLabsRuntime.parseGroqHeaders(headers, 200)
        assertEquals(14400, rl.limitRequests)
        assertEquals(14390, rl.remainingRequests)
        assertEquals(10, rl.usedRequestsEstimated)
        assertEquals(600000, rl.limitTokens)
        assertEquals(598500, rl.remainingTokens)
        assertEquals(1500, rl.usedTokensEstimated)
        assertEquals("2m15s", rl.resetRequestsRaw)
        assertEquals(12L, rl.retryAfterSeconds)

        val rawErr = "Failed Bearer gsk_SecretGroq1234567890 with xi-api-key: sk_ElevenSecret123456 and AIzaSyLeak9876543210"
        val cleanErr = com.example.ai.GroqElevenLabsRuntime.sanitizeErrorMessage(rawErr)
        assertFalse(cleanErr.contains("gsk_SecretGroq"))
        assertFalse(cleanErr.contains("sk_ElevenSecret"))
        assertFalse(cleanErr.contains("AIzaSyLeak"))

        val toolsJson = com.example.ai.BrstiTools.buildAllOpenAiToolsJson().toString()
        assertTrue(toolsJson.contains("\"type\":\"function\""))
        assertTrue(toolsJson.contains("\"searchInApp\""))
        assertTrue(toolsJson.contains("\"sendVoiceMessage\""))

        val accessCfg = com.example.data.cloud.AccessControlCloudConfig()
        assertEquals("llama-3.3-70b-versatile", accessCfg.selectedGroqModel)
        assertEquals("bn", accessCfg.selectedVoiceLanguage)
        assertFalse(accessCfg.groqEnabled)
        assertFalse(accessCfg.elevenLabsEnabled)
    }

    @Test
    fun pcPairingMatrix_buildsDeterministic25x25MatrixWithFinderPatterns() {
        val m1 = com.example.ui.components.PcPairingMatrix.buildMatrix("BRSTI-PAIR-884210")
        val m2 = com.example.ui.components.PcPairingMatrix.buildMatrix("BRSTI-PAIR-884210")
        val m3 = com.example.ui.components.PcPairingMatrix.buildMatrix("BRSTI-PAIR-991002")

        assertEquals(25, m1.size)
        m1.forEach { row -> assertEquals(25, row.size) }
        // Deterministic for identical payload
        for (r in 0 until 25) {
            assertTrue(m1[r].contentEquals(m2[r]))
        }
        // Differs for distinct payload
        var diffCount = 0
        for (r in 0 until 25) {
            for (c in 0 until 25) {
                if (m1[r][c] != m3[r][c]) diffCount++
            }
        }
        assertTrue(diffCount > 0)
        // Finder pattern top-left outer ring & center dot
        assertTrue(m1[0][0])
        assertTrue(m1[3][3])
        assertFalse(m1[1][1])
    }

    @Test
    fun browserAndCustomLinks_rejectDangerousSchemesAndBuildSearchUrls() {
        assertEquals("https://www.google.com", com.example.ui.screens.normalizeBrowserInput(""))
        assertEquals("https://www.google.com", com.example.ui.screens.normalizeBrowserInput("javascript:alert(1)"))
        assertEquals("https://www.google.com", com.example.ui.screens.normalizeBrowserInput("data:text/html,<h1>x</h1>"))
        assertEquals("https://www.google.com", com.example.ui.screens.normalizeBrowserInput("file:///etc/passwd"))
        assertEquals("https://example.com/portal", com.example.ui.screens.normalizeBrowserInput("example.com/portal"))
        val searchUrl = com.example.ui.screens.normalizeBrowserInput("brsti ai assistant")
        assertTrue(searchUrl.startsWith("https://www.google.com/search?q="))

        val link = com.example.data.local.CustomLinkItem(label = "Channel", url = "https://t.me/brsti")
        assertEquals("Channel", link.label)
        assertEquals("https://t.me/brsti", link.url)
    }

    @Test
    fun roomV5MultiSession_supportsChatSessionsAndNonDestructiveMigration() {
        assertEquals(4, com.example.data.local.BrstiDatabase.MIGRATION_4_5.startVersion)
        assertEquals(5, com.example.data.local.BrstiDatabase.MIGRATION_4_5.endVersion)
        val session = com.example.data.local.ChatSessionEntity(
            id = "default",
            title = "General Chat"
        )
        assertEquals("default", session.id)
        assertEquals("General Chat", session.title)
        val msg = com.example.data.local.ChatMessageEntity(text = "Hi", isFromUser = true)
        assertEquals("default", msg.sessionId)
    }

    @Test
    fun subscriptionStateSnapshot_enforcesFeatureLocksAndAdminBypass() {
        val freeUser = com.example.data.local.SubscriptionStateSnapshot(
            isPro = false,
            isAdminAccount = false,
            isDeviceBanned = false,
            freeModeEnabled = true,
            freeDailyMinutes = 15,
            usedSecondsToday = 60,
            pcLinkRequiresPro = true,
            premiumLockedFeatures = setOf("browser", "ai_tools", "pc_link")
        )
        assertTrue(freeUser.isFeatureLocked("browser"))
        assertTrue(freeUser.isFeatureLocked("ai_tools"))
        assertTrue(freeUser.isFeatureLocked("pc_link"))
        assertFalse(freeUser.isFeatureLocked("voice_talk"))
        assertEquals(900, freeUser.dailyQuotaSeconds)
        assertEquals(840, freeUser.remainingSecondsToday)
        assertTrue(freeUser.canUseVoiceSession)

        val proUser = freeUser.copy(isPro = true)
        assertFalse(proUser.isFeatureLocked("browser"))
        assertFalse(proUser.isFeatureLocked("ai_tools"))
        assertFalse(proUser.isFeatureLocked("pc_link"))
        assertTrue(proUser.canUseVoiceSession)

        val adminUser = freeUser.copy(
            isAdminAccount = true,
            isDeviceBanned = true,
            freeModeEnabled = false,
            usedSecondsToday = 99999
        )
        assertFalse(adminUser.isFeatureLocked("browser"))
        assertFalse(adminUser.isFeatureLocked("ai_tools"))
        assertFalse(adminUser.isFeatureLocked("pc_link"))
        assertEquals(86400, adminUser.dailyQuotaSeconds)
        assertEquals(86400, adminUser.remainingSecondsToday)
        assertTrue(adminUser.canUseVoiceSession)
    }

    @Test
    fun adminDeviceQuotaRecord_computesOnlineStatusCleanly() {
        val now = 1_750_000_000_000L
        val onlineRecord = com.example.data.cloud.AdminDeviceQuotaRecord(
            deviceId = "dev-online",
            lastSeenMs = now - 60_000L
        )
        val offlineRecord = com.example.data.cloud.AdminDeviceQuotaRecord(
            deviceId = "dev-offline",
            lastSeenMs = now - 240_000L
        )
        val neverSeenRecord = com.example.data.cloud.AdminDeviceQuotaRecord(
            deviceId = "dev-never",
            lastSeenMs = 0L
        )
        assertTrue(onlineRecord.isCurrentlyOnline(now))
        assertFalse(offlineRecord.isCurrentlyOnline(now))
        assertFalse(neverSeenRecord.isCurrentlyOnline(now))
    }

    @Test
    fun apkProjectExporter_buildsValidAndroidGradleZipArchive() {
        val zipBytes = com.example.device.ApkProjectExporter.buildProjectZipBytes(
            appTitle = "Brsti Notes",
            packageId = "com.brstiai.brstinotes",
            htmlContent = "<html><body><h1>Brsti Notes</h1></body></html>"
        )
        assertTrue(zipBytes.isNotEmpty())

        val entries = mutableMapOf<String, String>()
        java.util.zip.ZipInputStream(zipBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val expectedPaths = listOf(
            "settings.gradle.kts",
            "build.gradle.kts",
            "gradle.properties",
            "app/build.gradle.kts",
            "app/src/main/AndroidManifest.xml",
            "app/src/main/res/values/strings.xml",
            "app/src/main/assets/index.html",
            "app/src/main/java/com/brstiai/brstinotes/MainActivity.kt",
            "README_BUILD_APK.txt"
        )
        expectedPaths.forEach { path ->
            assertTrue("Missing zip entry: $path", entries.containsKey(path))
        }
        assertTrue(entries["app/build.gradle.kts"].orEmpty().contains("com.brstiai.brstinotes"))
        assertTrue(entries["app/src/main/res/values/strings.xml"].orEmpty().contains("Brsti Notes"))
        assertTrue(entries["app/src/main/assets/index.html"].orEmpty().contains("<h1>Brsti Notes</h1>"))
    }

    @Test
    fun ownerVoiceVerifier_acceptsEnrolledOwnerAndRejectsBystanderOrCrowd() {
        val sr = 16000
        val count = sr * 2 // 2 seconds

        fun synthHarmonicVoice(f0Hz: Double, weights: Triple<Double, Double, Double>, modDepthHz: Double = 4.0): ByteArray {
            val out = ByteArray(count * 2)
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toDouble() / sr
                val instF0 = f0Hz + modDepthHz * kotlin.math.sin(2.0 * Math.PI * 3.5 * t)
                phase += (2.0 * Math.PI * instF0) / sr
                val wave = weights.first * kotlin.math.sin(phase) +
                    weights.second * kotlin.math.sin(2.0 * phase) +
                    weights.third * kotlin.math.sin(5.0 * phase)
                val s = (wave.coerceIn(-1.0, 1.0) * 16500).toInt().toShort()
                out[i * 2] = (s.toInt() and 0xFF).toByte()
                out[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
            }
            return out
        }

        val ownerVoice = synthHarmonicVoice(145.0, Triple(0.55, 0.30, 0.15))
        val enrolledProfile = com.example.voice.OwnerVoiceVerifier.buildProfile(ownerVoice).getOrThrow()
        assertTrue(enrolledProfile.isEnrolled)

        val ownerRepeat = synthHarmonicVoice(148.0, Triple(0.53, 0.31, 0.16))
        val ownerCheck = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(ownerRepeat, enrolledProfile)
        assertTrue("Expected owner voice to match, got ${ownerCheck.similarityPercent}%: ${ownerCheck.reason}", ownerCheck.matched)

        // Nearby bystander with distinct pitch + timbre must be rejected
        val bystanderVoice = synthHarmonicVoice(260.0, Triple(0.15, 0.45, 0.40))
        val bystanderCheck = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(bystanderVoice, enrolledProfile)
        assertFalse("Expected bystander voice to be rejected", bystanderCheck.matched)

        // Rapid alternating multi-speaker / public crowd chatter must be rejected
        val crowdPcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val t = i.toDouble() / sr
            val freq = when ((i / 1200) % 3) {
                0 -> 115.0
                1 -> 285.0
                else -> 390.0
            }
            val wave = 0.45 * kotlin.math.sin(2.0 * Math.PI * freq * t) +
                0.35 * kotlin.math.sin(2.0 * Math.PI * (freq * 2.0) * t) +
                0.20 * kotlin.math.sin(2.0 * Math.PI * (freq * 4.0) * t)
            val s = (wave.coerceIn(-1.0, 1.0) * 16500).toInt().toShort()
            crowdPcm[i * 2] = (s.toInt() and 0xFF).toByte()
            crowdPcm[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
        }
        val crowdCheck = com.example.voice.OwnerVoiceVerifier.verifyAudioBuffer(crowdPcm, enrolledProfile)
        assertFalse("Expected crowd chatter to be rejected", crowdCheck.matched)
    }

    @Test
    fun offlineCommandRouter_handlesBrstiReturnAndSettingsPhrases() {
        assertEquals(
            com.example.device.OfflineCommandIntent.ReturnToNaira,
            com.example.device.OfflineCommandRouter.parseIntent("বৃষ্টিতে আসো")
        )
        assertEquals(
            com.example.device.OfflineCommandIntent.OpenSettings(appSettings = true),
            com.example.device.OfflineCommandRouter.parseIntent("বৃষ্টির সেটিং")
        )
    }

    @Test
    fun callGuardianAndAdminSiteModels_haveExpectedDefaults() {
        val status = com.example.service.CallGuardianStatus()
        assertEquals(com.example.service.CallGuardianPhase.IDLE, status.phase)
        assertTrue(status.enabled)
        assertEquals("আমি ওর সাথে কথা বলতে চাই", status.escalatePhrase)

        val site = com.example.data.cloud.AdminPublishedSiteRecord(
            siteId = "my-portal",
            title = "Brsti Portal",
            liveUrl = "https://gen-lang-client-0627018852.web.app/site/my-portal",
            sizeBytes = 2048L
        )
        assertEquals("my-portal", site.siteId)
        assertEquals("https://gen-lang-client-0627018852.web.app/site/my-portal", site.liveUrl)
        assertEquals(2048L, site.sizeBytes)
    }

    @Test
    fun kidsStudyContent_coversCompleteBengaliEnglishAndNumbers() {
        assertEquals(11, com.example.ui.screens.KidsStudyContent.sworoborno.size)
        assertEquals("অ", com.example.ui.screens.KidsStudyContent.sworoborno.first().symbol)
        assertEquals("ঔ", com.example.ui.screens.KidsStudyContent.sworoborno.last().symbol)
        assertTrue(com.example.ui.screens.KidsStudyContent.byanjonborno.size >= 38)
        assertEquals("ক", com.example.ui.screens.KidsStudyContent.byanjonborno.first().symbol)
        assertEquals("ঁ", com.example.ui.screens.KidsStudyContent.byanjonborno.last().symbol)
        assertEquals(26, com.example.ui.screens.KidsStudyContent.englishAlphabet.size)
        assertEquals(100, com.example.ui.screens.KidsStudyContent.numbers1To100.size)
        assertEquals("১", com.example.ui.screens.KidsStudyContent.numbers1To100.first().bengaliDigit)
        assertEquals("১০০", com.example.ui.screens.KidsStudyContent.numbers1To100.last().bengaliDigit)
        assertTrue(com.example.ui.screens.KidsStudyContent.bengaliPoems.size >= 6)
        assertTrue(com.example.ui.screens.KidsStudyContent.englishPoems.size >= 5)
        assertTrue(com.example.ui.screens.KidsStudyContent.stories.size >= 6)
    }

    @Test
    fun subscriptionStateSnapshot_enforcesExpiryAndAdminBypass() {
        val now = System.currentTimeMillis()
        val expiredPro = com.example.data.local.SubscriptionStateSnapshot(
            isPro = true,
            isAdminAccount = false,
            subscriptionExpiresAtMs = now - 60_000L,
            premiumLockedFeatures = setOf("chat", "kids_study")
        )
        assertFalse(expiredPro.effectiveIsPro)
        assertTrue(expiredPro.isFeatureLocked("chat"))
        assertTrue(expiredPro.isFeatureLocked("kids_study"))

        val activePro = expiredPro.copy(subscriptionExpiresAtMs = now + 86_400_000L)
        assertTrue(activePro.effectiveIsPro)
        assertFalse(activePro.isFeatureLocked("chat"))

        val adminUser = expiredPro.copy(isAdminAccount = true)
        assertTrue(adminUser.effectiveIsPro)
        assertFalse(adminUser.isFeatureLocked("kids_study"))
    }

    @Test
    fun sharedGeminiRuntime_prioritizesRealV1BetaModelsFirst() {
        val candidates = com.example.ai.SharedGeminiRuntime.modelCandidatesFor("gemini-3.8-flash")
        assertTrue(candidates.isNotEmpty())
        assertEquals("gemini-2.5-flash", candidates.first())
    }

    @Test
    fun fallbackVoicePipeline_enforcesFemaleOnlyScoringForBengaliAndEnglish() {
        val enFemale = com.example.ai.FallbackVoicePipeline.scoreFemaleVoice(
            voiceName = "en-us-x-sfg-local",
            countryCode = "US",
            isNetworkRequired = false,
            features = emptySet(),
            languageCode = "en"
        )
        val enMale = com.example.ai.FallbackVoicePipeline.scoreFemaleVoice(
            voiceName = "en-us-x-tpd-local",
            countryCode = "US",
            isNetworkRequired = false,
            features = emptySet(),
            languageCode = "en"
        )
        val bnFemale = com.example.ai.FallbackVoicePipeline.scoreFemaleVoice(
            voiceName = "bn-bd-x-bnf-local",
            countryCode = "BD",
            isNetworkRequired = false,
            features = emptySet(),
            languageCode = "bn"
        )
        val bnMale = com.example.ai.FallbackVoicePipeline.scoreFemaleVoice(
            voiceName = "bn-bd-x-bnd-local",
            countryCode = "BD",
            isNetworkRequired = false,
            features = emptySet(),
            languageCode = "bn"
        )
        assertTrue(enFemale >= 400)
        assertTrue(enMale < 0)
        assertTrue(bnFemale >= 400)
        assertTrue(bnMale < 0)
    }

    @Test
    fun subscriptionState_formatsCountdownAndExpiresProCorrectly() {
        val now = 1_760_000_000_000L
        val freeState = com.example.data.local.SubscriptionStateSnapshot(
            isPro = false,
            freeModeEnabled = true,
            freeDailyMinutes = 15,
            usedSecondsToday = 65
        )
        assertEquals("13:55", freeState.formatRemainingTime())
        assertEquals(835f / 900f, freeState.remainingFraction(), 0.001f)
        assertTrue(freeState.canUseVoiceSession)

        val exhausted = freeState.copy(usedSecondsToday = 950)
        assertEquals("00:00", exhausted.formatRemainingTime())
        assertEquals(0f, exhausted.remainingFraction(), 0.0001f)
        assertFalse(exhausted.canUseVoiceSession)

        val activeTimedPro = com.example.data.local.SubscriptionStateSnapshot(
            isPro = true,
            freeDailyMinutes = 15,
            usedSecondsToday = 900,
            subscriptionExpiresAtMs = System.currentTimeMillis() + 5L * 86_400_000L + 10_000L
        )
        assertTrue(activeTimedPro.effectiveIsPro)
        assertEquals(6, activeTimedPro.remainingProDays(activeTimedPro.subscriptionExpiresAtMs - (5L * 86_400_000L + 10_000L)))

        val expiredPro = activeTimedPro.copy(subscriptionExpiresAtMs = now - 60_000L)
        assertFalse(expiredPro.effectiveIsPro)
        assertFalse(expiredPro.canUseVoiceSession)

        val lifetimePro = activeTimedPro.copy(subscriptionExpiresAtMs = 0L)
        assertTrue(lifetimePro.effectiveIsPro)
        assertEquals(null, lifetimePro.remainingProDays())
    }
}


