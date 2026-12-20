package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

private val Context.brstiDataStore: DataStore<Preferences> by preferencesDataStore(name = "brsti_settings")

data class OwnerVoiceProfile(
    val pitchMeanHz: Float = 0f,
    val pitchStdHz: Float = 0f,
    val spectralCentroidHz: Float = 0f,
    val zcrMean: Float = 0f,
    val melBands: List<Float> = emptyList(),
    val enrolledAtEpochMs: Long = 0L
) {
    val isEnrolled: Boolean
        get() = melBands.isNotEmpty() && pitchMeanHz > 0f

    fun toJsonString(): String {
        fun safeDouble(v: Float): Double = if (v.isFinite()) v.toDouble() else 0.0
        val obj = buildJsonObject {
            put("pitchMeanHz", safeDouble(pitchMeanHz))
            put("pitchStdHz", safeDouble(pitchStdHz))
            put("spectralCentroidHz", safeDouble(spectralCentroidHz))
            put("zcrMean", safeDouble(zcrMean))
            put("melBands", JsonArray(melBands.map { JsonPrimitive(safeDouble(it)) }))
            put("enrolledAtEpochMs", enrolledAtEpochMs)
        }
        return obj.toString()
    }

    companion object {
        fun fromJsonString(raw: String): OwnerVoiceProfile? = runCatching {
            if (raw.isBlank()) return null
            val obj = Json.parseToJsonElement(raw).jsonObject
            val mel = obj["melBands"]?.jsonArray?.mapNotNull {
                it.jsonPrimitive.floatOrNull
            }.orEmpty()
            OwnerVoiceProfile(
                pitchMeanHz = obj["pitchMeanHz"]?.jsonPrimitive?.floatOrNull ?: 0f,
                pitchStdHz = obj["pitchStdHz"]?.jsonPrimitive?.floatOrNull ?: 0f,
                spectralCentroidHz = obj["spectralCentroidHz"]?.jsonPrimitive?.floatOrNull ?: 0f,
                zcrMean = obj["zcrMean"]?.jsonPrimitive?.floatOrNull ?: 0f,
                melBands = mel,
                enrolledAtEpochMs = obj["enrolledAtEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L
            )
        }.getOrNull()
    }
}

data class BrstiSettings(
    val ownerName: String = "Friend",
    val assistantVoice: String = "Leda",
    val languageMode: String = "bn",
    val alwaysOnListeningEnabled: Boolean = true,
    val isMicMuted: Boolean = false,
    val wakeWordEnabled: Boolean = true,
    val wakeWordPhrase: String = "বৃষ্টি",
    val floatingOverlayEnabled: Boolean = true,
    val ownerVoiceVerifyEnabled: Boolean = false,
    val ownerVoiceProfileJson: String = "",
    val memoryConsentGranted: Boolean = true,
    val liveSubtitlesEnabled: Boolean = false,
    val voiceProfilePreset: String = SettingsRepository.VOICE_PRESET_POOJA,
    val customVoiceAudioPath: String = "",
    val customVoiceDisplayName: String = "",
    val customVoicePitchMultiplier: Float = SettingsRepository.POOJA_DEFAULT_PITCH,
    val customVoiceSpeedMultiplier: Float = SettingsRepository.POOJA_DEFAULT_SPEED,
    val customVoiceDetectedHz: Float = 0f,
    val customVoiceEnabled: Boolean = false,
    val readChatRepliesAloud: Boolean = false,
    val latestQuickText: String = "",
    val cachedAdminName: String = "",
    val cachedAdminEmail: String = "",
    val cachedAdminDevice: String = "",
    val cachedAdminBio: String = "",
    val currentSpeakerIsAdmin: Boolean = false,
    val activeUserUid: String = "",
    val globalVoiceVerifyEnabled: Boolean = true,
    val cachedCreatorName: String = "",
    val cachedCreatorBio: String = "",
    val customFacePhotoUri: String = "",
    val customCharacterImageUri: String = "",
    val characterStyleSummary: String = ""
) {
    val ownerVoiceProfile: OwnerVoiceProfile?
        get() = OwnerVoiceProfile.fromJsonString(ownerVoiceProfileJson)

    val effectiveVoiceVerifyEnabled: Boolean
        get() = ownerVoiceVerifyEnabled && globalVoiceVerifyEnabled

    fun shouldUseModulatedVoice(): Boolean {
        return when (voiceProfilePreset) {
            SettingsRepository.VOICE_PRESET_POOJA -> true
            SettingsRepository.VOICE_PRESET_CUSTOM -> customVoiceAudioPath.isNotBlank() || customVoiceEnabled
            SettingsRepository.VOICE_PRESET_LEDA -> false
            else -> true
        }
    }

    fun effectiveVoicePitch(): Float {
        return when (voiceProfilePreset) {
            SettingsRepository.VOICE_PRESET_POOJA -> customVoicePitchMultiplier.coerceIn(1.16f, 1.65f)
            SettingsRepository.VOICE_PRESET_CUSTOM -> customVoicePitchMultiplier.coerceIn(1.12f, 1.65f)
            else -> 1.0f
        }
    }

    fun effectiveVoiceSpeed(): Float {
        return when (voiceProfilePreset) {
            SettingsRepository.VOICE_PRESET_POOJA -> customVoiceSpeedMultiplier.coerceIn(0.92f, 1.25f)
            SettingsRepository.VOICE_PRESET_CUSTOM -> customVoiceSpeedMultiplier.coerceIn(0.85f, 1.32f)
            else -> 1.0f
        }
    }

    fun activeVoiceDisplayLabel(): String {
        return when (voiceProfilePreset) {
            SettingsRepository.VOICE_PRESET_POOJA -> "Pooja • মিষ্টি এনিমি মেয়ে"
            SettingsRepository.VOICE_PRESET_CUSTOM ->
                customVoiceDisplayName.takeIf { it.isNotBlank() }?.let { "কাস্টম: $it" } ?: "কাস্টম ভয়েস"
            else -> "Leda • স্বাভাবিক মেয়ে কণ্ঠ"
        }
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val ASSISTANT_VOICE = stringPreferencesKey("assistant_voice")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val ALWAYS_ON_LISTENING = booleanPreferencesKey("always_on_listening")
        val IS_MIC_MUTED = booleanPreferencesKey("is_mic_muted")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val FLOATING_OVERLAY_ENABLED = booleanPreferencesKey("floating_overlay_enabled")
        val OWNER_VOICE_VERIFY_ENABLED = booleanPreferencesKey("owner_voice_verify_enabled")
        val OWNER_VOICE_PROFILE_JSON = stringPreferencesKey("owner_voice_profile_json")
        val OWNER_VOICE_PROFILES_BY_UID = stringPreferencesKey("owner_voice_profiles_by_uid_json")
        val LEGACY_VOICE_MIGRATED_UID = stringPreferencesKey("legacy_voice_migrated_uid")
        val ACTIVE_USER_UID = stringPreferencesKey("active_user_uid")
        val GLOBAL_VOICE_VERIFY_ENABLED = booleanPreferencesKey("global_voice_verify_enabled")
        val MEMORY_CONSENT = booleanPreferencesKey("memory_consent")
        val LIVE_SUBTITLES = booleanPreferencesKey("show_spoken_subtitles_v2")
        val VOICE_PROFILE_PRESET = stringPreferencesKey("voice_profile_preset_v1")
        val CUSTOM_VOICE_AUDIO_PATH = stringPreferencesKey("custom_voice_audio_path")
        val CUSTOM_VOICE_DISPLAY_NAME = stringPreferencesKey("custom_voice_display_name")
        val CUSTOM_VOICE_PITCH_MULTIPLIER = floatPreferencesKey("custom_voice_pitch_multiplier")
        val CUSTOM_VOICE_SPEED_MULTIPLIER = floatPreferencesKey("custom_voice_speed_multiplier")
        val CUSTOM_VOICE_DETECTED_HZ = floatPreferencesKey("custom_voice_detected_hz")
        val CUSTOM_VOICE_ENABLED = booleanPreferencesKey("custom_voice_enabled")
        val READ_CHAT_REPLIES_ALOUD = booleanPreferencesKey("read_chat_replies_aloud")
        val LATEST_QUICK_TEXT = stringPreferencesKey("latest_quick_text")
        val CACHED_ADMIN_NAME = stringPreferencesKey("cached_admin_name")
        val CACHED_ADMIN_EMAIL = stringPreferencesKey("cached_admin_email")
        val CACHED_ADMIN_DEVICE = stringPreferencesKey("cached_admin_device")
        val CACHED_ADMIN_BIO = stringPreferencesKey("cached_admin_bio")
        val CURRENT_SPEAKER_IS_ADMIN = booleanPreferencesKey("current_speaker_is_admin")
        val CACHED_CREATOR_NAME = stringPreferencesKey("cached_creator_name")
        val CACHED_CREATOR_BIO = stringPreferencesKey("cached_creator_bio")
        val CUSTOM_FACE_PHOTO_URI = stringPreferencesKey("custom_face_photo_uri")
        val CUSTOM_CHARACTER_IMAGE_URI = stringPreferencesKey("custom_character_image_uri")
        val CHARACTER_STYLE_SUMMARY = stringPreferencesKey("character_style_summary")
    }

    private fun parseProfilesMap(rawJson: String?): MutableMap<String, String> {
        if (rawJson.isNullOrBlank()) return mutableMapOf()
        return runCatching {
            val obj = Json.parseToJsonElement(rawJson).jsonObject
            obj.entries.associate { (k, v) -> k to v.jsonPrimitive.content }.toMutableMap()
        }.getOrElse { mutableMapOf() }
    }

    private fun encodeProfilesMap(map: Map<String, String>): String {
        val obj = buildJsonObject {
            map.forEach { (uid, profileJson) ->
                put(uid, JsonPrimitive(profileJson))
            }
        }
        return obj.toString()
    }

    val settingsFlow: Flow<BrstiSettings> = context.brstiDataStore.data.map { prefs ->
        val customEnabledLegacy = prefs[Keys.CUSTOM_VOICE_ENABLED] ?: false
        val customPath = prefs[Keys.CUSTOM_VOICE_AUDIO_PATH] ?: ""
        val resolvedPreset = prefs[Keys.VOICE_PROFILE_PRESET]
            ?: if (customEnabledLegacy && customPath.isNotBlank()) VOICE_PRESET_CUSTOM else VOICE_PRESET_POOJA
        val defaultPitch = if (resolvedPreset == VOICE_PRESET_POOJA) POOJA_DEFAULT_PITCH else 1.26f
        val activeUid = prefs[Keys.ACTIVE_USER_UID]?.trim().orEmpty()
        val uidKey = activeUid.ifBlank { "_local_" }
        val profileMap = parseProfilesMap(prefs[Keys.OWNER_VOICE_PROFILES_BY_UID])
        val legacyJson = prefs[Keys.OWNER_VOICE_PROFILE_JSON].orEmpty()
        val migratedUid = prefs[Keys.LEGACY_VOICE_MIGRATED_UID].orEmpty()
        val resolvedVoiceJson = when {
            profileMap.containsKey(uidKey) -> profileMap[uidKey].orEmpty()
            legacyJson.isNotBlank() && (migratedUid.isBlank() || migratedUid == uidKey) -> legacyJson
            else -> ""
        }

        BrstiSettings(
            ownerName = prefs[Keys.OWNER_NAME] ?: "বস",
            assistantVoice = SINGLE_CUTE_FEMALE_VOICE,
            languageMode = SINGLE_LANGUAGE_CODE,
            alwaysOnListeningEnabled = prefs[Keys.ALWAYS_ON_LISTENING] ?: true,
            isMicMuted = prefs[Keys.IS_MIC_MUTED] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            wakeWordPhrase = prefs[Keys.WAKE_WORD_PHRASE]
                ?.takeUnless { it.trim() == "নায়রা" || it.trim() == "নাইরা" || it.trim().equals("naira", ignoreCase = true) }
                ?: "বৃষ্টি",
            floatingOverlayEnabled = prefs[Keys.FLOATING_OVERLAY_ENABLED] ?: true,
            ownerVoiceVerifyEnabled = prefs[Keys.OWNER_VOICE_VERIFY_ENABLED] ?: false,
            ownerVoiceProfileJson = resolvedVoiceJson,
            memoryConsentGranted = prefs[Keys.MEMORY_CONSENT] ?: true,
            liveSubtitlesEnabled = prefs[Keys.LIVE_SUBTITLES] ?: false,
            voiceProfilePreset = resolvedPreset,
            customVoiceAudioPath = customPath,
            customVoiceDisplayName = prefs[Keys.CUSTOM_VOICE_DISPLAY_NAME] ?: "",
            customVoicePitchMultiplier = prefs[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] ?: defaultPitch,
            customVoiceSpeedMultiplier = prefs[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] ?: POOJA_DEFAULT_SPEED,
            customVoiceDetectedHz = prefs[Keys.CUSTOM_VOICE_DETECTED_HZ] ?: 0f,
            customVoiceEnabled = customEnabledLegacy,
            readChatRepliesAloud = prefs[Keys.READ_CHAT_REPLIES_ALOUD] ?: false,
            latestQuickText = prefs[Keys.LATEST_QUICK_TEXT] ?: "",
            cachedAdminName = prefs[Keys.CACHED_ADMIN_NAME] ?: "",
            cachedAdminEmail = prefs[Keys.CACHED_ADMIN_EMAIL] ?: "",
            cachedAdminDevice = prefs[Keys.CACHED_ADMIN_DEVICE] ?: "",
            cachedAdminBio = prefs[Keys.CACHED_ADMIN_BIO] ?: "",
            currentSpeakerIsAdmin = prefs[Keys.CURRENT_SPEAKER_IS_ADMIN] ?: false,
            activeUserUid = activeUid,
            globalVoiceVerifyEnabled = prefs[Keys.GLOBAL_VOICE_VERIFY_ENABLED] ?: true,
            cachedCreatorName = prefs[Keys.CACHED_CREATOR_NAME] ?: "",
            cachedCreatorBio = prefs[Keys.CACHED_CREATOR_BIO] ?: "",
            customFacePhotoUri = prefs[Keys.CUSTOM_FACE_PHOTO_URI] ?: "",
            customCharacterImageUri = prefs[Keys.CUSTOM_CHARACTER_IMAGE_URI] ?: "",
            characterStyleSummary = prefs[Keys.CHARACTER_STYLE_SUMMARY] ?: ""
        )
    }

    suspend fun getSnapshot(): BrstiSettings = settingsFlow.first()

    suspend fun setOwnerName(name: String) {
        val sanitized = name.trim().ifEmpty { "বস" }
        context.brstiDataStore.edit { it[Keys.OWNER_NAME] = sanitized }
    }

    suspend fun setAssistantVoice(@Suppress("UNUSED_PARAMETER") voice: String) {
        context.brstiDataStore.edit { it[Keys.ASSISTANT_VOICE] = SINGLE_CUTE_FEMALE_VOICE }
    }

    companion object {
        const val SINGLE_CUTE_FEMALE_VOICE = "Leda"
        const val SINGLE_LANGUAGE_CODE = "bn"
        const val VOICE_PRESET_POOJA = "POOJA"
        const val VOICE_PRESET_LEDA = "LEDA"
        const val VOICE_PRESET_CUSTOM = "CUSTOM"
        const val POOJA_DEFAULT_PITCH = 1.38f
        const val POOJA_DEFAULT_SPEED = 1.04f

        fun sanitizeFemaleVoice(@Suppress("UNUSED_PARAMETER") voice: String): String =
            SINGLE_CUTE_FEMALE_VOICE
    }

    suspend fun setLanguageMode(@Suppress("UNUSED_PARAMETER") mode: String) {
        context.brstiDataStore.edit { it[Keys.LANGUAGE_MODE] = SINGLE_LANGUAGE_CODE }
    }

    suspend fun setAlwaysOnListening(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.ALWAYS_ON_LISTENING] = enabled }
    }

    suspend fun setMicMuted(muted: Boolean) {
        context.brstiDataStore.edit { it[Keys.IS_MIC_MUTED] = muted }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.FLOATING_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setOwnerVoiceVerifyEnabled(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.OWNER_VOICE_VERIFY_ENABLED] = enabled }
    }

    suspend fun setGlobalVoiceVerifyEnabled(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.GLOBAL_VOICE_VERIFY_ENABLED] = enabled }
    }

    suspend fun setActiveUserUid(uid: String) {
        val cleanUid = uid.trim()
        context.brstiDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_USER_UID] = cleanUid
            if (cleanUid.isNotBlank()) {
                val map = parseProfilesMap(prefs[Keys.OWNER_VOICE_PROFILES_BY_UID])
                val legacy = prefs[Keys.OWNER_VOICE_PROFILE_JSON].orEmpty()
                val migratedUid = prefs[Keys.LEGACY_VOICE_MIGRATED_UID].orEmpty()
                if (legacy.isNotBlank() && migratedUid.isBlank()) {
                    map[cleanUid] = legacy
                    prefs[Keys.OWNER_VOICE_PROFILES_BY_UID] = encodeProfilesMap(map)
                    prefs[Keys.LEGACY_VOICE_MIGRATED_UID] = cleanUid
                }
            }
        }
    }

    suspend fun saveOwnerVoiceProfile(profile: OwnerVoiceProfile?, targetUid: String = "") {
        val serialized = profile?.toJsonString() ?: ""
        context.brstiDataStore.edit { prefs ->
            val uidKey = targetUid.trim()
                .ifBlank { prefs[Keys.ACTIVE_USER_UID]?.trim().orEmpty() }
                .ifBlank { "_local_" }
            val map = parseProfilesMap(prefs[Keys.OWNER_VOICE_PROFILES_BY_UID])
            if (profile == null) {
                map.remove(uidKey)
                prefs[Keys.OWNER_VOICE_VERIFY_ENABLED] = false
                if (prefs[Keys.LEGACY_VOICE_MIGRATED_UID] == uidKey || prefs[Keys.LEGACY_VOICE_MIGRATED_UID].isNullOrBlank()) {
                    prefs[Keys.OWNER_VOICE_PROFILE_JSON] = ""
                }
            } else {
                map[uidKey] = serialized
                prefs[Keys.OWNER_VOICE_PROFILE_JSON] = serialized
                if (prefs[Keys.LEGACY_VOICE_MIGRATED_UID].isNullOrBlank()) {
                    prefs[Keys.LEGACY_VOICE_MIGRATED_UID] = uidKey
                }
            }
            prefs[Keys.OWNER_VOICE_PROFILES_BY_UID] = encodeProfilesMap(map)
        }
    }

    suspend fun setMemoryConsent(granted: Boolean) {
        context.brstiDataStore.edit { it[Keys.MEMORY_CONSENT] = granted }
    }

    suspend fun setLiveSubtitles(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.LIVE_SUBTITLES] = enabled }
    }

    suspend fun setVoiceProfilePreset(preset: String) {
        val clean = when (preset.uppercase().trim()) {
            VOICE_PRESET_LEDA -> VOICE_PRESET_LEDA
            VOICE_PRESET_CUSTOM -> VOICE_PRESET_CUSTOM
            else -> VOICE_PRESET_POOJA
        }
        context.brstiDataStore.edit { prefs ->
            prefs[Keys.VOICE_PROFILE_PRESET] = clean
            if (clean == VOICE_PRESET_POOJA) {
                prefs[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] = POOJA_DEFAULT_PITCH
                prefs[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] = POOJA_DEFAULT_SPEED
                prefs[Keys.CUSTOM_VOICE_ENABLED] = false
            } else if (clean == VOICE_PRESET_CUSTOM) {
                prefs[Keys.CUSTOM_VOICE_ENABLED] = true
            } else {
                prefs[Keys.CUSTOM_VOICE_ENABLED] = false
            }
        }
    }

    suspend fun saveCustomVoiceUpload(
        audioPath: String,
        displayName: String,
        detectedHz: Float,
        pitchMultiplier: Float,
        speedMultiplier: Float = 1.04f
    ) {
        context.brstiDataStore.edit {
            it[Keys.VOICE_PROFILE_PRESET] = VOICE_PRESET_CUSTOM
            it[Keys.CUSTOM_VOICE_AUDIO_PATH] = audioPath
            it[Keys.CUSTOM_VOICE_DISPLAY_NAME] = displayName
            it[Keys.CUSTOM_VOICE_DETECTED_HZ] = detectedHz
            it[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] = pitchMultiplier.coerceIn(0.75f, 1.65f)
            it[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] = speedMultiplier.coerceIn(0.85f, 1.32f)
            it[Keys.CUSTOM_VOICE_ENABLED] = true
        }
    }

    suspend fun updateCustomVoiceTuning(pitchMultiplier: Float, speedMultiplier: Float) {
        context.brstiDataStore.edit {
            it[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] = pitchMultiplier.coerceIn(0.75f, 1.65f)
            it[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] = speedMultiplier.coerceIn(0.85f, 1.32f)
        }
    }

    suspend fun setCustomVoiceEnabled(enabled: Boolean) {
        context.brstiDataStore.edit {
            it[Keys.CUSTOM_VOICE_ENABLED] = enabled
            it[Keys.VOICE_PROFILE_PRESET] = if (enabled) VOICE_PRESET_CUSTOM else VOICE_PRESET_POOJA
            if (!enabled) {
                it[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] = POOJA_DEFAULT_PITCH
                it[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] = POOJA_DEFAULT_SPEED
            }
        }
    }

    suspend fun setReadChatRepliesAloud(enabled: Boolean) {
        context.brstiDataStore.edit { it[Keys.READ_CHAT_REPLIES_ALOUD] = enabled }
    }

    suspend fun clearCustomVoiceUpload() {
        context.brstiDataStore.edit {
            it[Keys.VOICE_PROFILE_PRESET] = VOICE_PRESET_POOJA
            it[Keys.CUSTOM_VOICE_AUDIO_PATH] = ""
            it[Keys.CUSTOM_VOICE_DISPLAY_NAME] = ""
            it[Keys.CUSTOM_VOICE_DETECTED_HZ] = 0f
            it[Keys.CUSTOM_VOICE_PITCH_MULTIPLIER] = POOJA_DEFAULT_PITCH
            it[Keys.CUSTOM_VOICE_SPEED_MULTIPLIER] = POOJA_DEFAULT_SPEED
            it[Keys.CUSTOM_VOICE_ENABLED] = false
        }
    }

    suspend fun setLatestQuickText(text: String) {
        val clean = text.trim()
        context.brstiDataStore.edit { it[Keys.LATEST_QUICK_TEXT] = clean }
    }

    suspend fun updateAdminIdentitySnapshot(
        adminName: String,
        adminEmail: String,
        adminDevice: String,
        adminBio: String,
        isCurrentSpeakerAdmin: Boolean,
        creatorName: String = "",
        creatorBio: String = ""
    ) {
        context.brstiDataStore.edit { prefs ->
            prefs[Keys.CACHED_ADMIN_NAME] = adminName.trim().take(80)
            prefs[Keys.CACHED_ADMIN_EMAIL] = adminEmail.trim().take(120)
            prefs[Keys.CACHED_ADMIN_DEVICE] = adminDevice.trim().take(80)
            prefs[Keys.CACHED_ADMIN_BIO] = adminBio.trim().take(400)
            prefs[Keys.CURRENT_SPEAKER_IS_ADMIN] = isCurrentSpeakerAdmin
            prefs[Keys.CACHED_CREATOR_NAME] = creatorName.trim().take(80)
            prefs[Keys.CACHED_CREATOR_BIO] = creatorBio.trim().take(400)
            if (isCurrentSpeakerAdmin && adminName.isNotBlank()) {
                prefs[Keys.OWNER_NAME] = adminName.trim().take(80)
            }
        }
    }

    suspend fun saveCustomFacePhotoUri(uri: String) {
        context.brstiDataStore.edit { it[Keys.CUSTOM_FACE_PHOTO_URI] = uri.trim() }
    }

    suspend fun saveCustomCharacterAppearance(characterUri: String, styleSummary: String) {
        context.brstiDataStore.edit {
            it[Keys.CUSTOM_CHARACTER_IMAGE_URI] = characterUri.trim()
            it[Keys.CHARACTER_STYLE_SUMMARY] = styleSummary.trim().take(240)
        }
    }

    suspend fun resetCharacterAppearance(clearFaceToo: Boolean = false) {
        context.brstiDataStore.edit {
            it[Keys.CUSTOM_CHARACTER_IMAGE_URI] = ""
            it[Keys.CHARACTER_STYLE_SUMMARY] = ""
            if (clearFaceToo) {
                it[Keys.CUSTOM_FACE_PHOTO_URI] = ""
            }
        }
    }
}
