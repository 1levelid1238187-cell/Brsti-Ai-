package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE_ALIAS = "brsti_ai_aes_key_v1"
private const val PREF_FILE = "brsti_secure_store_v1"

private const val KEY_ONBOARDING_DONE = "onboarding_done"
private const val KEY_ENC_GEMINI_API = "enc_gemini_api_key"
private const val KEY_ENC_YOUTUBE_API = "enc_youtube_api_key"
private const val KEY_PIN_ENABLED = "pin_lock_enabled"
private const val KEY_PIN_HASH = "pin_lock_hash"
private const val KEY_PIN_SALT = "pin_lock_salt"
private const val KEY_BIOMETRIC_ENABLED = "biometric_lock_enabled"
private const val KEY_VOICE_LOCK_ENABLED = "voice_lock_enabled"

private const val KEY_IS_PRO = "sub_is_pro"
private const val KEY_PLAN_NAME = "sub_plan_name"
private const val KEY_LICENSE_MASKED = "sub_license_masked"
private const val KEY_ENC_LICENSE_KEY = "enc_pro_license_key"
private const val KEY_FREE_DAILY_MIN = "sub_free_daily_minutes"
private const val KEY_FREE_MODE_ENABLED = "sub_free_mode_enabled"
private const val KEY_USED_SEC_TODAY = "sub_used_seconds_today"
private const val KEY_QUOTA_DATE_KEY = "sub_quota_date_key"
private const val KEY_PRICE_TEXT = "sub_price_text"
private const val KEY_WEBSITE_URL = "sub_website_url"
private const val KEY_PC_LINK_PRO_ONLY = "sub_pc_link_pro_only"
private const val KEY_IS_ADMIN_ACCOUNT = "sub_is_admin_account"
private const val KEY_IS_DEVICE_BANNED = "sub_is_device_banned"
private const val KEY_PREMIUM_LOCKED_FEATURES_JSON = "sub_premium_locked_features_json"

private const val KEY_BRSTI_RULES = "brsti_custom_rules_json"
private const val KEY_SECRET_MOOD = "secret_companion_mood"
private const val KEY_USER_MOOD = "user_mood_tag"
private const val KEY_ENERGY_COUNT = "user_energy_count"
private const val KEY_AUTO_MEMORY = "auto_memory_after_chat"
private const val KEY_APP_LANGUAGE_DISPLAY = "app_language_display"
private const val KEY_BACKUP_EMAIL = "work_email_address"
private const val KEY_SOCIAL_HANDLE = "social_media_handle"
private const val KEY_SOCIAL_TONE = "social_media_tone"
private const val KEY_WA_ANNOUNCE = "whatsapp_announce_enabled"
private const val KEY_WHATSAPP_AUTO_REPLY = "whatsapp_auto_reply_enabled"
private const val KEY_CONNECTORS_JSON = "connected_services_json"
private const val KEY_MAPS_ENABLED = "optional_maps_enabled"
private const val KEY_BATTERY_SAVER_AI = "battery_saver_ai_enabled"
private const val KEY_BACKEND_BASE_URL = "brsti_backend_base_url"
private const val KEY_CUSTOM_LINKS_JSON = "sub_custom_links_json"
private const val KEY_DARK_THEME_ENABLED = "ui_dark_theme_enabled"
private const val KEY_ENC_ADMIN_TOKEN = "enc_hidden_admin_token"
private const val KEY_SUB_EXPIRES_AT_MS = "sub_expires_at_ms"
private const val KEY_BKASH_NUMBER = "sub_bkash_number"
private const val KEY_BKASH_TYPE = "sub_bkash_account_type"
private const val KEY_BKASH_INSTRUCTIONS = "sub_bkash_instructions"
private const val KEY_SUB_PLANS_JSON = "sub_plans_json"
private const val KEY_PENDING_BKASH_JSON = "sub_pending_bkash_json"
private const val KEY_ADMIN_NOTIF_ANNOUNCE = "admin_only_notif_announce_enabled"
private const val KEY_ADMIN_BATTERY_ANNOUNCE = "admin_only_battery_announce_enabled"
private const val KEY_ADMIN_CALL_GUARDIAN = "admin_only_call_guardian_enabled"

data class CustomLinkItem(
    val label: String,
    val url: String
)

data class SubscriptionPlanItem(
    val id: String,
    val name: String,
    val priceBdt: Int,
    val durationDays: Int
)

data class BkashPendingRequestSnapshot(
    val requestId: String = "",
    val planName: String = "",
    val amountBdt: Int = 0,
    val durationDays: Int = 30,
    val senderNumber: String = "",
    val trxId: String = "",
    val status: String = "PENDING",
    val createdAtMs: Long = 0L
)

data class SubscriptionStateSnapshot(
    val isPro: Boolean = false,
    val isAdminAccount: Boolean = false,
    val isDeviceBanned: Boolean = false,
    val planName: String = "Free Mode",
    val licenseMasked: String = "",
    val subscriptionExpiresAtMs: Long = 0L,
    val freeModeEnabled: Boolean = true,
    val freeDailyMinutes: Int = 15,
    val usedSecondsToday: Int = 0,
    val dateKey: String = UserSecurityStore.currentDateKey(),
    val licensePriceText: String = "৳299 Monthly Pro",
    val websiteUrl: String = UserSecurityStore.DEFAULT_WEBSITE_URL,
    val bkashNumber: String = "",
    val bkashAccountType: String = "Personal",
    val bkashInstructions: String = UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS,
    val subscriptionPlans: List<SubscriptionPlanItem> = UserSecurityStore.DEFAULT_PLANS,
    val pendingBkashRequest: BkashPendingRequestSnapshot? = null,
    val pcLinkRequiresPro: Boolean = true,
    val premiumLockedFeatures: Set<String> = setOf("pc_link"),
    val customLinks: List<CustomLinkItem> = emptyList()
) {
    val effectiveIsPro: Boolean
        get() = isAdminAccount || (isPro && (subscriptionExpiresAtMs == 0L || subscriptionExpiresAtMs > System.currentTimeMillis()))

    val dailyQuotaSeconds: Int
        get() = if (isAdminAccount) 86400 else if (freeModeEnabled) freeDailyMinutes * 60 else 0

    val remainingSecondsToday: Int
        get() = if (isAdminAccount) 86400 else if (effectiveIsPro) dailyQuotaSeconds else (dailyQuotaSeconds - usedSecondsToday).coerceAtLeast(0)

    val canUseVoiceSession: Boolean
        get() = isAdminAccount || (!isDeviceBanned && (effectiveIsPro || (freeModeEnabled && remainingSecondsToday > 0)))

    fun isFeatureLocked(featureKey: String): Boolean {
        if (effectiveIsPro || isAdminAccount) return false
        if (featureKey == "pc_link") {
            return pcLinkRequiresPro || premiumLockedFeatures.contains("pc_link")
        }
        return premiumLockedFeatures.contains(featureKey)
    }

    fun formatRemainingTime(): String {
        val secs = remainingSecondsToday.coerceAtLeast(0)
        val hours = secs / 3600
        val minutes = (secs % 3600) / 60
        val remSecs = secs % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(java.util.Locale.US, hours, minutes, remSecs)
        } else {
            "%02d:%02d".format(java.util.Locale.US, minutes, remSecs)
        }
    }

    fun remainingFraction(): Float {
        if (isAdminAccount || effectiveIsPro) return 1f
        val total = dailyQuotaSeconds
        if (!freeModeEnabled || total <= 0) return 0f
        return (remainingSecondsToday.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun remainingProDays(nowMs: Long = System.currentTimeMillis()): Int? {
        if (!effectiveIsPro || isAdminAccount) return null
        if (subscriptionExpiresAtMs <= 0L) return null // Lifetime
        val diff = (subscriptionExpiresAtMs - nowMs).coerceAtLeast(0L)
        if (diff == 0L) return 0
        val dayMs = 86_400_000L
        return ((diff + dayMs - 1L) / dayMs).toInt()
    }
}

data class SecurityAndPrefsSnapshot(
    val onboardingCompleted: Boolean = false,
    val geminiApiKeyMasked: String = "",
    val hasGeminiApiKey: Boolean = false,
    val hasYoutubeApiKey: Boolean = false,
    val pinLockEnabled: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val voiceLockEnabled: Boolean = false,
    val brstiRules: List<String> = emptyList(),
    val secretMoodMode: String = "Sweet & Caring",
    val userMoodTag: String = "Badhiya",
    val energyCount: Int = 1,
    val autoMemoryAfterChat: Boolean = true,
    val appLanguageDisplay: String = "Hinglish / Bengali",
    val workEmailAddress: String = "",
    val whatsappAnnounceEnabled: Boolean = true,
    val whatsappAutoReplyEnabled: Boolean = false,
    val adminNotificationAnnounceEnabled: Boolean = true,
    val adminBatteryAnnounceEnabled: Boolean = true,
    val adminCallGuardianEnabled: Boolean = true,
    val socialHandle: String = "",
    val socialTone: String = "Friendly & Creative",
    val connectedServices: Set<String> = emptySet(),
    val optionalMapsEnabled: Boolean = true,
    val batterySaverAiEnabled: Boolean = false,
    val darkThemeEnabled: Boolean = false,
    val backendBaseUrl: String = UserSecurityStore.DEFAULT_BACKEND_URL,
    val subscription: SubscriptionStateSnapshot = SubscriptionStateSnapshot()
)

/**
 * Hardware-backed Android Keystore AES-GCM encrypted local store for API keys,
 * 6-digit PIN hash, onboarding completion, custom Brsti rules, and subscription quota cache.
 */
class UserSecurityStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(buildSnapshot())
    val state: StateFlow<SubscriptionStateSnapshot> = MutableStateFlow(_state.value.subscription).also {
        // synced via _fullState below
    }

    private val _fullState = MutableStateFlow(buildSnapshot())
    val fullState: StateFlow<SecurityAndPrefsSnapshot> = _fullState.asStateFlow()

    fun refresh() {
        _fullState.value = buildSnapshot()
    }

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, completed).apply()
        refresh()
    }

    fun getGeminiApiKey(): String = decrypt(prefs.getString(KEY_ENC_GEMINI_API, "").orEmpty())

    fun saveGeminiApiKey(key: String) {
        val clean = key.trim()
        prefs.edit().putString(KEY_ENC_GEMINI_API, if (clean.isEmpty()) "" else encrypt(clean)).apply()
        refresh()
    }

    fun getYoutubeApiKey(): String = decrypt(prefs.getString(KEY_ENC_YOUTUBE_API, "").orEmpty())

    fun saveYoutubeApiKey(key: String) {
        val clean = key.trim()
        prefs.edit().putString(KEY_ENC_YOUTUBE_API, if (clean.isEmpty()) "" else encrypt(clean)).apply()
        refresh()
    }

    fun getLicenseKey(): String = decrypt(prefs.getString(KEY_ENC_LICENSE_KEY, "").orEmpty())

    fun saveSixDigitPin(pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length != 6 || !clean.all { it.isDigit() }) return false
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
        val hashHex = hashPin(clean, saltHex)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltHex)
            .putString(KEY_PIN_HASH, hashHex)
            .putBoolean(KEY_PIN_ENABLED, true)
            .apply()
        refresh()
        return true
    }

    fun verifySixDigitPin(pin: String): Boolean {
        val clean = pin.trim()
        val saltHex = prefs.getString(KEY_PIN_SALT, "").orEmpty()
        val expectedHash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        if (saltHex.isEmpty() || expectedHash.isEmpty()) return false
        return MessageDigest.isEqual(
            hashPin(clean, saltHex).toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    fun setPinLockEnabled(enabled: Boolean) {
        val hasPin = prefs.getString(KEY_PIN_HASH, "").orEmpty().isNotBlank()
        prefs.edit().putBoolean(KEY_PIN_ENABLED, enabled && hasPin).apply()
        refresh()
    }

    fun clearPinLock() {
        prefs.edit()
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .putBoolean(KEY_PIN_ENABLED, false)
            .apply()
        refresh()
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        refresh()
    }

    fun setVoiceLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_LOCK_ENABLED, enabled).apply()
        refresh()
    }

    fun getAdminToken(): String = decrypt(prefs.getString(KEY_ENC_ADMIN_TOKEN, "").orEmpty())

    fun saveAdminToken(token: String) {
        val clean = token.trim()
        prefs.edit().putString(KEY_ENC_ADMIN_TOKEN, if (clean.isEmpty()) "" else encrypt(clean)).apply()
    }

    fun clearAdminToken() {
        prefs.edit().remove(KEY_ENC_ADMIN_TOKEN).apply()
    }

    fun setDarkThemeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME_ENABLED, enabled).apply()
        refresh()
    }

    fun isAdminNotificationAnnounceEnabled(): Boolean =
        prefs.getBoolean(KEY_ADMIN_NOTIF_ANNOUNCE, true)

    fun setAdminNotificationAnnounceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADMIN_NOTIF_ANNOUNCE, enabled).apply()
        refresh()
    }

    fun isAdminBatteryAnnounceEnabled(): Boolean =
        prefs.getBoolean(KEY_ADMIN_BATTERY_ANNOUNCE, true)

    fun setAdminBatteryAnnounceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADMIN_BATTERY_ANNOUNCE, enabled).apply()
        refresh()
    }

    fun isAdminCallGuardianEnabled(): Boolean =
        prefs.getBoolean(KEY_ADMIN_CALL_GUARDIAN, true)

    fun setAdminCallGuardianEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ADMIN_CALL_GUARDIAN, enabled).apply()
        refresh()
    }

    fun isAdminUnlockedOrAssigned(): Boolean {
        val hasToken = getAdminToken().isNotBlank()
        val isCloudAdmin = prefs.getBoolean(KEY_IS_ADMIN_ACCOUNT, false)
        return hasToken || isCloudAdmin
    }

    fun savePendingBkashRequest(pending: BkashPendingRequestSnapshot?) {
        val editor = prefs.edit()
        if (pending == null) {
            editor.remove(KEY_PENDING_BKASH_JSON)
        } else {
            val json = org.json.JSONObject()
                .put("requestId", pending.requestId)
                .put("planName", pending.planName)
                .put("amountBdt", pending.amountBdt)
                .put("durationDays", pending.durationDays)
                .put("senderNumber", pending.senderNumber)
                .put("trxId", pending.trxId)
                .put("status", pending.status)
                .put("createdAtMs", pending.createdAtMs)
                .toString()
            editor.putString(KEY_PENDING_BKASH_JSON, json)
        }
        editor.apply()
        refresh()
    }

    fun updateSubscriptionFromServer(
        isPro: Boolean,
        planName: String,
        licenseMasked: String,
        rawLicenseKey: String? = null,
        subscriptionExpiresAtMs: Long? = null,
        freeModeEnabled: Boolean,
        freeDailyMinutes: Int,
        usedSecondsToday: Int,
        dateKey: String,
        licensePriceText: String,
        websiteUrl: String,
        bkashNumber: String? = null,
        bkashAccountType: String? = null,
        bkashInstructions: String? = null,
        subscriptionPlans: List<SubscriptionPlanItem>? = null,
        pendingBkashRequest: BkashPendingRequestSnapshot? = null,
        clearPendingBkashRequest: Boolean = false,
        pcLinkRequiresPro: Boolean,
        customLinks: List<CustomLinkItem>? = null,
        isAdminAccount: Boolean? = null,
        isDeviceBanned: Boolean? = null,
        premiumLockedFeatures: Set<String>? = null
    ) {
        val editor = prefs.edit()
            .putBoolean(KEY_IS_PRO, isPro)
            .putString(KEY_PLAN_NAME, planName)
            .putString(KEY_LICENSE_MASKED, licenseMasked)
            .putBoolean(KEY_FREE_MODE_ENABLED, freeModeEnabled)
            .putInt(KEY_FREE_DAILY_MIN, freeDailyMinutes.coerceIn(1, 1440))
            .putInt(KEY_USED_SEC_TODAY, usedSecondsToday.coerceAtLeast(0))
            .putString(KEY_QUOTA_DATE_KEY, dateKey.ifBlank { currentDateKey() })
            .putString(KEY_PRICE_TEXT, licensePriceText.ifBlank { "৳299 Monthly Pro" })
            .putString(KEY_WEBSITE_URL, websiteUrl.trim())
            .putBoolean(KEY_PC_LINK_PRO_ONLY, pcLinkRequiresPro)
        if (subscriptionExpiresAtMs != null) {
            editor.putLong(KEY_SUB_EXPIRES_AT_MS, subscriptionExpiresAtMs.coerceAtLeast(0L))
        }
        if (bkashNumber != null) {
            editor.putString(KEY_BKASH_NUMBER, bkashNumber.trim())
        }
        if (bkashAccountType != null) {
            editor.putString(KEY_BKASH_TYPE, bkashAccountType.trim().ifBlank { "Personal" })
        }
        if (bkashInstructions != null) {
            editor.putString(KEY_BKASH_INSTRUCTIONS, bkashInstructions.trim().ifBlank { DEFAULT_BKASH_INSTRUCTIONS })
        }
        if (subscriptionPlans != null) {
            editor.putString(KEY_SUB_PLANS_JSON, encodePlansJson(subscriptionPlans))
        }
        if (pendingBkashRequest != null) {
            val json = org.json.JSONObject()
                .put("requestId", pendingBkashRequest.requestId)
                .put("planName", pendingBkashRequest.planName)
                .put("amountBdt", pendingBkashRequest.amountBdt)
                .put("durationDays", pendingBkashRequest.durationDays)
                .put("senderNumber", pendingBkashRequest.senderNumber)
                .put("trxId", pendingBkashRequest.trxId)
                .put("status", pendingBkashRequest.status)
                .put("createdAtMs", pendingBkashRequest.createdAtMs)
                .toString()
            editor.putString(KEY_PENDING_BKASH_JSON, json)
        } else if (clearPendingBkashRequest) {
            editor.remove(KEY_PENDING_BKASH_JSON)
        }
        if (isAdminAccount != null) {
            editor.putBoolean(KEY_IS_ADMIN_ACCOUNT, isAdminAccount)
        }
        if (isDeviceBanned != null) {
            editor.putBoolean(KEY_IS_DEVICE_BANNED, isDeviceBanned && !(isAdminAccount ?: prefs.getBoolean(KEY_IS_ADMIN_ACCOUNT, false)))
        }
        if (premiumLockedFeatures != null) {
            editor.putString(KEY_PREMIUM_LOCKED_FEATURES_JSON, JsonArray(premiumLockedFeatures.map { JsonPrimitive(it) }).toString())
        }
        if (customLinks != null) {
            editor.putString(KEY_CUSTOM_LINKS_JSON, encodeCustomLinksJson(customLinks))
        }
        if (!rawLicenseKey.isNullOrBlank()) {
            editor.putString(KEY_ENC_LICENSE_KEY, encrypt(rawLicenseKey.trim()))
        } else if (!isPro) {
            editor.remove(KEY_ENC_LICENSE_KEY)
        }
        editor.apply()
        refresh()
    }

    fun incrementLocalUsedSeconds(addSec: Int): Int {
        val today = currentDateKey()
        val storedDate = prefs.getString(KEY_QUOTA_DATE_KEY, "").orEmpty()
        val current = if (storedDate == today) prefs.getInt(KEY_USED_SEC_TODAY, 0) else 0
        val updated = (current + addSec).coerceAtLeast(0)
        prefs.edit()
            .putString(KEY_QUOTA_DATE_KEY, today)
            .putInt(KEY_USED_SEC_TODAY, updated)
            .apply()
        refresh()
        return updated
    }

    fun addBrstiRule(rule: String) {
        val clean = rule.trim()
        if (clean.isEmpty()) return
        val list = getRulesList().toMutableList()
        if (list.none { it.equals(clean, ignoreCase = true) }) {
            list.add(0, clean)
            saveRulesList(list)
        }
    }

    fun removeBrstiRule(rule: String) {
        val list = getRulesList().filterNot { it == rule }
        saveRulesList(list)
    }

    fun getRulesList(): List<String> {
        val raw = prefs.getString(KEY_BRSTI_RULES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
        }.getOrElse { emptyList() }
    }

    private fun saveRulesList(rules: List<String>) {
        val arr = JsonArray(rules.map { JsonPrimitive(it) })
        prefs.edit().putString(KEY_BRSTI_RULES, arr.toString()).apply()
        refresh()
    }

    fun setSecretMoodMode(mode: String) {
        prefs.edit().putString(KEY_SECRET_MOOD, mode.trim()).apply()
        refresh()
    }

    fun getSecretMoodMode(): String =
        prefs.getString(KEY_SECRET_MOOD, "Sweet & Caring")?.takeIf { it.isNotBlank() } ?: "Sweet & Caring"

    fun setUserMoodTag(mood: String) {
        prefs.edit().putString(KEY_USER_MOOD, mood.trim()).apply()
        refresh()
    }

    fun incrementEnergy() {
        val next = (prefs.getInt(KEY_ENERGY_COUNT, 1) + 1).coerceAtMost(9999)
        prefs.edit().putInt(KEY_ENERGY_COUNT, next).apply()
        refresh()
    }

    fun setAutoMemoryAfterChat(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_MEMORY, enabled).apply()
        refresh()
    }

    fun setAppLanguageDisplay(label: String) {
        prefs.edit().putString(KEY_APP_LANGUAGE_DISPLAY, label).apply()
        refresh()
    }

    fun saveWorkCommsSettings(
        email: String,
        waAnnounce: Boolean,
        waAutoReply: Boolean,
        socialHandle: String,
        socialTone: String
    ) {
        prefs.edit()
            .putString(KEY_BACKUP_EMAIL, email.trim())
            .putBoolean(KEY_WA_ANNOUNCE, waAnnounce)
            .putBoolean(KEY_WHATSAPP_AUTO_REPLY, waAutoReply)
            .putString(KEY_SOCIAL_HANDLE, socialHandle.trim())
            .putString(KEY_SOCIAL_TONE, socialTone.trim())
            .apply()
        refresh()
    }

    fun toggleConnector(name: String) {
        val current = getConnectedServices().toMutableSet()
        if (current.contains(name)) current.remove(name) else current.add(name)
        val arr = JsonArray(current.map { JsonPrimitive(it) })
        prefs.edit().putString(KEY_CONNECTORS_JSON, arr.toString()).apply()
        refresh()
    }

    fun setSystemOptions(mapsEnabled: Boolean, batterySaverAi: Boolean, backendBaseUrl: String) {
        prefs.edit()
            .putBoolean(KEY_MAPS_ENABLED, mapsEnabled)
            .putBoolean(KEY_BATTERY_SAVER_AI, batterySaverAi)
            .putString(KEY_BACKEND_BASE_URL, backendBaseUrl.trim().ifBlank { DEFAULT_BACKEND_URL })
            .apply()
        refresh()
    }

    fun getBackendBaseUrl(): String =
        prefs.getString(KEY_BACKEND_BASE_URL, DEFAULT_BACKEND_URL)?.takeIf { it.isNotBlank() } ?: DEFAULT_BACKEND_URL

    private fun getConnectedServices(): Set<String> {
        val raw = prefs.getString(KEY_CONNECTORS_JSON, "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.map { it.jsonPrimitive.content }.toSet()
        }.getOrElse { emptySet() }
    }

    private fun buildSnapshot(): SecurityAndPrefsSnapshot {
        val geminiKey = getGeminiApiKey()
        val ytKey = getYoutubeApiKey()
        val pinHash = prefs.getString(KEY_PIN_HASH, "").orEmpty()
        val today = currentDateKey()
        val savedDate = prefs.getString(KEY_QUOTA_DATE_KEY, today) ?: today
        val usedToday = if (savedDate == today) prefs.getInt(KEY_USED_SEC_TODAY, 0) else 0

        val sub = SubscriptionStateSnapshot(
            isPro = prefs.getBoolean(KEY_IS_PRO, false),
            isAdminAccount = prefs.getBoolean(KEY_IS_ADMIN_ACCOUNT, false),
            isDeviceBanned = prefs.getBoolean(KEY_IS_DEVICE_BANNED, false) && !prefs.getBoolean(KEY_IS_ADMIN_ACCOUNT, false),
            planName = prefs.getString(KEY_PLAN_NAME, "Free Mode") ?: "Free Mode",
            licenseMasked = prefs.getString(KEY_LICENSE_MASKED, "") ?: "",
            subscriptionExpiresAtMs = prefs.getLong(KEY_SUB_EXPIRES_AT_MS, 0L),
            freeModeEnabled = prefs.getBoolean(KEY_FREE_MODE_ENABLED, true),
            freeDailyMinutes = prefs.getInt(KEY_FREE_DAILY_MIN, 15).coerceIn(1, 1440),
            usedSecondsToday = usedToday,
            dateKey = today,
            licensePriceText = prefs.getString(KEY_PRICE_TEXT, "৳299 Monthly Pro") ?: "৳299 Monthly Pro",
            websiteUrl = if (prefs.contains(KEY_WEBSITE_URL)) {
                prefs.getString(KEY_WEBSITE_URL, "").orEmpty()
            } else {
                DEFAULT_WEBSITE_URL
            },
            bkashNumber = prefs.getString(KEY_BKASH_NUMBER, "").orEmpty(),
            bkashAccountType = prefs.getString(KEY_BKASH_TYPE, "Personal") ?: "Personal",
            bkashInstructions = prefs.getString(KEY_BKASH_INSTRUCTIONS, DEFAULT_BKASH_INSTRUCTIONS) ?: DEFAULT_BKASH_INSTRUCTIONS,
            subscriptionPlans = decodePlansJson(prefs.getString(KEY_SUB_PLANS_JSON, "").orEmpty()),
            pendingBkashRequest = decodePendingBkashJson(prefs.getString(KEY_PENDING_BKASH_JSON, "").orEmpty()),
            pcLinkRequiresPro = prefs.getBoolean(KEY_PC_LINK_PRO_ONLY, true),
            premiumLockedFeatures = decodeLockedFeaturesJson(prefs.getString(KEY_PREMIUM_LOCKED_FEATURES_JSON, "").orEmpty()),
            customLinks = decodeCustomLinksJson(prefs.getString(KEY_CUSTOM_LINKS_JSON, "").orEmpty())
        )

        return SecurityAndPrefsSnapshot(
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            geminiApiKeyMasked = if (geminiKey.length > 8) "${geminiKey.take(4)}••••${geminiKey.takeLast(4)}" else if (geminiKey.isNotEmpty()) "••••" else "",
            hasGeminiApiKey = geminiKey.isNotBlank(),
            hasYoutubeApiKey = ytKey.isNotBlank(),
            pinLockEnabled = prefs.getBoolean(KEY_PIN_ENABLED, false) && pinHash.isNotBlank(),
            hasPinConfigured = pinHash.isNotBlank(),
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false),
            voiceLockEnabled = prefs.getBoolean(KEY_VOICE_LOCK_ENABLED, false),
            brstiRules = getRulesList(),
            secretMoodMode = prefs.getString(KEY_SECRET_MOOD, "Sweet & Caring") ?: "Sweet & Caring",
            userMoodTag = prefs.getString(KEY_USER_MOOD, "Badhiya") ?: "Badhiya",
            energyCount = prefs.getInt(KEY_ENERGY_COUNT, 1),
            autoMemoryAfterChat = prefs.getBoolean(KEY_AUTO_MEMORY, true),
            appLanguageDisplay = prefs.getString(KEY_APP_LANGUAGE_DISPLAY, "Hinglish / Bengali") ?: "Hinglish / Bengali",
            workEmailAddress = prefs.getString(KEY_BACKUP_EMAIL, "") ?: "",
            whatsappAnnounceEnabled = prefs.getBoolean(KEY_WA_ANNOUNCE, true),
            whatsappAutoReplyEnabled = prefs.getBoolean(KEY_WHATSAPP_AUTO_REPLY, false),
            adminNotificationAnnounceEnabled = prefs.getBoolean(KEY_ADMIN_NOTIF_ANNOUNCE, true),
            adminBatteryAnnounceEnabled = prefs.getBoolean(KEY_ADMIN_BATTERY_ANNOUNCE, true),
            adminCallGuardianEnabled = prefs.getBoolean(KEY_ADMIN_CALL_GUARDIAN, true),
            socialHandle = prefs.getString(KEY_SOCIAL_HANDLE, "") ?: "",
            socialTone = prefs.getString(KEY_SOCIAL_TONE, "Friendly & Creative") ?: "Friendly & Creative",
            connectedServices = getConnectedServices(),
            optionalMapsEnabled = prefs.getBoolean(KEY_MAPS_ENABLED, true),
            batterySaverAiEnabled = prefs.getBoolean(KEY_BATTERY_SAVER_AI, false),
            darkThemeEnabled = prefs.getBoolean(KEY_DARK_THEME_ENABLED, false),
            backendBaseUrl = getBackendBaseUrl(),
            subscription = sub
        )
    }

    private fun encodeCustomLinksJson(items: List<CustomLinkItem>): String {
        val arr = org.json.JSONArray()
        items.take(8).forEach { item ->
            val cleanLabel = item.label.trim().take(40)
            val cleanUrl = item.url.trim().take(300)
            if (cleanLabel.isNotEmpty() && cleanUrl.isNotEmpty()) {
                arr.put(org.json.JSONObject().put("label", cleanLabel).put("url", cleanUrl))
            }
        }
        return arr.toString()
    }

    private fun decodeLockedFeaturesJson(raw: String): Set<String> {
        if (raw.isBlank()) return setOf("pc_link")
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray
                .map { it.jsonPrimitive.content.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        }.getOrElse { setOf("pc_link") }
    }

    private fun encodePlansJson(items: List<SubscriptionPlanItem>): String {
        val arr = org.json.JSONArray()
        items.take(8).forEach { p ->
            if (p.name.isNotBlank() && p.priceBdt > 0) {
                arr.put(
                    org.json.JSONObject()
                        .put("id", p.id.trim())
                        .put("name", p.name.trim())
                        .put("priceBdt", p.priceBdt)
                        .put("durationDays", p.durationDays.coerceIn(1, 3650))
                )
            }
        }
        return arr.toString()
    }

    private fun decodePlansJson(raw: String): List<SubscriptionPlanItem> {
        if (raw.isBlank()) return DEFAULT_PLANS
        return runCatching {
            val arr = org.json.JSONArray(raw)
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val price = o.optInt("priceBdt", 0)
                    val days = o.optInt("durationDays", 30).coerceIn(1, 3650)
                    if (name.isNotEmpty() && price > 0) {
                        add(
                            SubscriptionPlanItem(
                                id = o.optString("id").ifBlank { "plan_$i" },
                                name = name,
                                priceBdt = price,
                                durationDays = days
                            )
                        )
                    }
                }
            }
            list.ifEmpty { DEFAULT_PLANS }
        }.getOrElse { DEFAULT_PLANS }
    }

    private fun decodePendingBkashJson(raw: String): BkashPendingRequestSnapshot? {
        if (raw.isBlank()) return null
        return runCatching {
            val o = org.json.JSONObject(raw)
            val trx = o.optString("trxId").trim()
            if (trx.isBlank()) null else BkashPendingRequestSnapshot(
                requestId = o.optString("requestId"),
                planName = o.optString("planName"),
                amountBdt = o.optInt("amountBdt", 0),
                durationDays = o.optInt("durationDays", 30),
                senderNumber = o.optString("senderNumber"),
                trxId = trx,
                status = o.optString("status", "PENDING"),
                createdAtMs = o.optLong("createdAtMs", 0L)
            )
        }.getOrNull()
    }

    private fun decodeCustomLinksJson(raw: String): List<CustomLinkItem> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val label = obj.optString("label").trim()
                    val url = obj.optString("url").trim()
                    if (label.isNotEmpty() && url.isNotEmpty()) {
                        add(CustomLinkItem(label = label, url = url))
                    }
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun hashPin(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("brsti-pin:$saltHex:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        "v1:$ivB64:$dataB64"
    }.getOrDefault("")

    private fun decrypt(encoded: String): String {
        if (encoded.isBlank()) return ""
        return runCatching {
            val parts = encoded.split(":")
            if (parts.size != 3 || parts[0] != "v1") return ""
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val data = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }

    companion object {
        const val DEFAULT_BACKEND_URL =
            "https://us-central1-gen-lang-client-0627018852.cloudfunctions.net/nairaAiProxy"
        const val DEFAULT_WEBSITE_URL = "https://gen-lang-client-0627018852.web.app"
        const val DEFAULT_BKASH_INSTRUCTIONS =
            "bKash Send Money / Payment করে নিচে আপনার নম্বর ও Transaction ID (TrxID) দিন। অ্যাডমিন যাচাই করে Pro চালু করে দেবেন।"

        val DEFAULT_PLANS: List<SubscriptionPlanItem> = listOf(
            SubscriptionPlanItem("weekly_7", "Weekly Pro (7 Days)", 99, 7),
            SubscriptionPlanItem("monthly_30", "Monthly Pro (30 Days)", 299, 30),
            SubscriptionPlanItem("yearly_365", "Yearly Pro (365 Days)", 1999, 365)
        )

        fun currentDateKey(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("Asia/Dhaka")
            return fmt.format(Date())
        }
    }
}
