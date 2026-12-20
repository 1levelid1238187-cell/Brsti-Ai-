package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.local.OwnerVoiceProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.IgnoreExtraProperties
import java.security.MessageDigest
import kotlin.random.Random

@Keep
@IgnoreExtraProperties
data class AdminOwnerCloudRecord(
    val ownerUid: String = "",
    val ownerDeviceLabel: String = "",
    val ownerDeviceAnchor: String = "",
    val ownerVoiceEnrolled: Boolean = false,
    val ownerVoiceVerifyEnabled: Boolean = false,
    val voicePitchMeanHz: Double = 0.0,
    val voicePitchStdHz: Double = 0.0,
    val voiceCentroidHz: Double = 0.0,
    val voiceZcrMean: Double = 0.0,
    val voiceMelBands: List<Double> = emptyList(),
    val voiceEnrolledAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toOwnerVoiceProfileOrNull(): OwnerVoiceProfile? {
        if (!ownerVoiceEnrolled || voicePitchMeanHz <= 0.0 || voiceMelBands.isEmpty()) return null
        return OwnerVoiceProfile(
            pitchMeanHz = voicePitchMeanHz.toFloat(),
            pitchStdHz = voicePitchStdHz.toFloat(),
            spectralCentroidHz = voiceCentroidHz.toFloat(),
            zcrMean = voiceZcrMean.toFloat(),
            melBands = voiceMelBands.map { it.toFloat() },
            enrolledAtEpochMs = voiceEnrolledAtMs
        )
    }

    companion object {
        fun fromSnapshot(snap: DocumentSnapshot): AdminOwnerCloudRecord? {
            if (!snap.exists()) return null
            val melRaw = snap.get("voiceMelBands") as? List<*>
            val melDoubles = melRaw?.mapNotNull { (it as? Number)?.toDouble() }.orEmpty().take(24)
            return AdminOwnerCloudRecord(
                ownerUid = snap.getString("ownerUid").orEmpty(),
                ownerDeviceLabel = snap.getString("ownerDeviceLabel").orEmpty(),
                ownerDeviceAnchor = snap.getString("ownerDeviceAnchor").orEmpty(),
                ownerVoiceEnrolled = snap.getBoolean("ownerVoiceEnrolled") ?: false,
                ownerVoiceVerifyEnabled = snap.getBoolean("ownerVoiceVerifyEnabled") ?: false,
                voicePitchMeanHz = (snap.get("voicePitchMeanHz") as? Number)?.toDouble() ?: 0.0,
                voicePitchStdHz = (snap.get("voicePitchStdHz") as? Number)?.toDouble() ?: 0.0,
                voiceCentroidHz = (snap.get("voiceCentroidHz") as? Number)?.toDouble() ?: 0.0,
                voiceZcrMean = (snap.get("voiceZcrMean") as? Number)?.toDouble() ?: 0.0,
                voiceMelBands = melDoubles,
                voiceEnrolledAtMs = (snap.get("voiceEnrolledAtMs") as? Number)?.toLong() ?: 0L,
                createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminSecretCloudConfig(
    val ownerUid: String = "",
    val tempVerifyCode: String = "",
    val groqApiKey: String = "",
    val elevenLabsApiKey: String = "",
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun fromSnapshot(snap: DocumentSnapshot): AdminSecretCloudConfig? {
            if (!snap.exists()) return null
            return AdminSecretCloudConfig(
                ownerUid = snap.getString("ownerUid").orEmpty(),
                tempVerifyCode = snap.getString("tempVerifyCode").orEmpty(),
                groqApiKey = snap.getString("groqApiKey").orEmpty().trim(),
                elevenLabsApiKey = snap.getString("elevenLabsApiKey").orEmpty().trim(),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AdminAiTelemetryCloudSnapshot(
    val ownerUid: String = "",
    val dayKey: String = "",
    val monthKey: String = "",
    val groqDailyRequests: Int = 0,
    val groqDailyTokens: Int = 0,
    val groqMonthlyRequests: Int = 0,
    val groqMonthlyTokens: Int = 0,
    val elevenLabsDailyChars: Int = 0,
    val elevenLabsMonthlyChars: Int = 0,
    val groqLastStatus: String = "",
    val groqLastError: String = "",
    val elevenLabsLastStatus: String = "",
    val elevenLabsLastError: String = "",
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun fromSnapshot(snap: DocumentSnapshot): AdminAiTelemetryCloudSnapshot? {
            if (!snap.exists()) return null
            return AdminAiTelemetryCloudSnapshot(
                ownerUid = snap.getString("ownerUid").orEmpty(),
                dayKey = snap.getString("dayKey").orEmpty(),
                monthKey = snap.getString("monthKey").orEmpty(),
                groqDailyRequests = (snap.get("groqDailyRequests") as? Number)?.toInt() ?: 0,
                groqDailyTokens = (snap.get("groqDailyTokens") as? Number)?.toInt() ?: 0,
                groqMonthlyRequests = (snap.get("groqMonthlyRequests") as? Number)?.toInt() ?: 0,
                groqMonthlyTokens = (snap.get("groqMonthlyTokens") as? Number)?.toInt() ?: 0,
                elevenLabsDailyChars = (snap.get("elevenLabsDailyChars") as? Number)?.toInt() ?: 0,
                elevenLabsMonthlyChars = (snap.get("elevenLabsMonthlyChars") as? Number)?.toInt() ?: 0,
                groqLastStatus = snap.getString("groqLastStatus").orEmpty(),
                groqLastError = snap.getString("groqLastError").orEmpty(),
                elevenLabsLastStatus = snap.getString("elevenLabsLastStatus").orEmpty(),
                elevenLabsLastError = snap.getString("elevenLabsLastError").orEmpty(),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AccessControlCloudConfig(
    val ownerUid: String = "",
    val tempCodeEnabled: Boolean = false,
    val tempVerifyCodeHash: String = "",
    val tempCodeExpiresAtMs: Long = 0L,
    val allowUserVoiceTalk: Boolean = true,
    val allowUserAutoPaste: Boolean = true,
    val callGuardianEnabled: Boolean = true,
    val callAutoRejectEnabled: Boolean = false,
    val callEscalatePhrase: String = "আমি ওর সাথে কথা বলতে চাই",
    val adminName: String = "",
    val adminEmail: String = "",
    val adminDevice: String = "",
    val adminBio: String = "",
    val serverShutdownEnabled: Boolean = false,
    val updatePopupEnabled: Boolean = false,
    val broadcastPopupTitle: String = "Brsti Server Shutdown",
    val broadcastPopupMessage: String = "",
    val updateDownloadUrl: String = "",
    val sharedGeminiApiKey: String = "",
    val sharedGeminiKeyEnabled: Boolean = false,
    val selectedGeminiModel: String = "gemini-3.8-flash",
    val rateLimitRpm: Int = 15,
    val dailyQuotaLimit: Int = 500,
    val offlineModeEnabled: Boolean = true,
    val globalVoiceVerifyEnabled: Boolean = true,
    val creatorName: String = "",
    val creatorBio: String = "",
    val groqEnabled: Boolean = false,
    val selectedGroqModel: String = com.example.ai.GroqElevenLabsRuntime.DEFAULT_GROQ_MODEL,
    val elevenLabsEnabled: Boolean = false,
    val selectedElevenLabsVoiceId: String = "",
    val selectedElevenLabsVoiceName: String = "",
    val selectedElevenLabsVoicePreviewUrl: String = "",
    val selectedVoiceLanguage: String = "bn",
    val aiBackendProxyUrl: String = "",
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun fromSnapshot(snap: DocumentSnapshot): AccessControlCloudConfig {
            if (!snap.exists()) return AccessControlCloudConfig()
            return AccessControlCloudConfig(
                ownerUid = snap.getString("ownerUid").orEmpty(),
                tempCodeEnabled = snap.getBoolean("tempCodeEnabled") ?: false,
                tempVerifyCodeHash = snap.getString("tempVerifyCodeHash").orEmpty(),
                tempCodeExpiresAtMs = (snap.get("tempCodeExpiresAtMs") as? Number)?.toLong() ?: 0L,
                allowUserVoiceTalk = snap.getBoolean("allowUserVoiceTalk") ?: true,
                allowUserAutoPaste = snap.getBoolean("allowUserAutoPaste") ?: true,
                callGuardianEnabled = snap.getBoolean("callGuardianEnabled") ?: true,
                callAutoRejectEnabled = snap.getBoolean("callAutoRejectEnabled") ?: false,
                callEscalatePhrase = snap.getString("callEscalatePhrase")
                    ?.takeIf { it.isNotBlank() } ?: "আমি ওর সাথে কথা বলতে চাই",
                adminName = snap.getString("adminName").orEmpty(),
                adminEmail = snap.getString("adminEmail").orEmpty(),
                adminDevice = snap.getString("adminDevice").orEmpty(),
                adminBio = snap.getString("adminBio").orEmpty(),
                serverShutdownEnabled = snap.getBoolean("serverShutdownEnabled") ?: false,
                updatePopupEnabled = snap.getBoolean("updatePopupEnabled") ?: false,
                broadcastPopupTitle = snap.getString("broadcastPopupTitle")
                    ?.takeIf { it.isNotBlank() } ?: "Brsti Server Shutdown",
                broadcastPopupMessage = snap.getString("broadcastPopupMessage").orEmpty(),
                updateDownloadUrl = snap.getString("updateDownloadUrl").orEmpty(),
                sharedGeminiApiKey = snap.getString("sharedGeminiApiKey").orEmpty().trim(),
                sharedGeminiKeyEnabled = snap.getBoolean("sharedGeminiKeyEnabled") ?: false,
                selectedGeminiModel = com.example.ai.SharedGeminiRuntime.normalizeChatModel(
                    snap.getString("selectedGeminiModel")
                ),
                rateLimitRpm = ((snap.get("rateLimitRpm") as? Number)?.toInt() ?: 15).coerceIn(1, 120),
                dailyQuotaLimit = ((snap.get("dailyQuotaLimit") as? Number)?.toInt() ?: 500).coerceIn(10, 50_000),
                offlineModeEnabled = snap.getBoolean("offlineModeEnabled") ?: true,
                globalVoiceVerifyEnabled = snap.getBoolean("globalVoiceVerifyEnabled") ?: true,
                creatorName = snap.getString("creatorName").orEmpty(),
                creatorBio = snap.getString("creatorBio").orEmpty(),
                groqEnabled = snap.getBoolean("groqEnabled") ?: false,
                selectedGroqModel = com.example.ai.GroqElevenLabsRuntime.normalizeGroqModel(
                    snap.getString("selectedGroqModel")
                ),
                elevenLabsEnabled = snap.getBoolean("elevenLabsEnabled") ?: false,
                selectedElevenLabsVoiceId = snap.getString("selectedElevenLabsVoiceId").orEmpty().trim(),
                selectedElevenLabsVoiceName = snap.getString("selectedElevenLabsVoiceName").orEmpty().trim(),
                selectedElevenLabsVoicePreviewUrl = snap.getString("selectedElevenLabsVoicePreviewUrl").orEmpty().trim(),
                selectedVoiceLanguage = snap.getString("selectedVoiceLanguage")?.takeIf { it.isNotBlank() } ?: "bn",
                aiBackendProxyUrl = snap.getString("aiBackendProxyUrl").orEmpty().trim(),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class AppUserCloudAccount(
    val userId: String = "",
    val displayName: String = "",
    val deviceId: String = "",
    val isOnline: Boolean = false,
    val role: String = "USER",
    val deviceModel: String = "",
    val tempCodeUnlocked: Boolean = false,
    val createdAt: Timestamp? = null,
    val lastActiveAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val roleDisplayLabel: String
        get() = if (role.equals("ADMIN", ignoreCase = true)) "এডমিন" else "ইউজার"

    fun isCurrentlyOnline(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!isOnline) return false
        val lastMs = lastActiveAt?.toDate()?.time ?: return true
        return (nowMs - lastMs) <= 180_000L
    }

    fun effectiveBanDeviceId(): String =
        deviceId.trim().takeIf { it.isNotBlank() } ?: "uid_${userId.take(56)}"

    companion object {
        fun sortForAdminDirectory(users: List<AppUserCloudAccount>): List<AppUserCloudAccount> {
            return users.sortedWith(
                compareByDescending<AppUserCloudAccount> { it.role.equals("ADMIN", ignoreCase = true) }
                    .thenByDescending { it.isCurrentlyOnline() }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: it.lastActiveAt?.toDate()?.time ?: 0L }
                    .thenBy { it.displayName.lowercase() }
            )
        }

        fun fromSnapshot(snap: DocumentSnapshot): AppUserCloudAccount? {
            if (!snap.exists()) return null
            val rawRole = snap.getString("role").orEmpty().uppercase()
            val normalizedRole = if (rawRole == "ADMIN") "ADMIN" else "USER"
            val rawName = snap.getString("displayName").orEmpty().trim()
            return AppUserCloudAccount(
                userId = snap.getString("userId").orEmpty().ifBlank { snap.id },
                displayName = rawName.ifBlank { "বৃষ্টি ইউজার" },
                deviceId = snap.getString("deviceId").orEmpty().trim(),
                isOnline = snap.getBoolean("isOnline") ?: false,
                role = normalizedRole,
                deviceModel = snap.getString("deviceModel").orEmpty(),
                tempCodeUnlocked = snap.getBoolean("tempCodeUnlocked") ?: false,
                createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                lastActiveAt = snap.getTimestamp("lastActiveAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

data class PublishedWebsiteResult(
    val siteId: String,
    val liveUrl: String,
    val localFileUri: String
)

@Keep
@IgnoreExtraProperties
data class BannedDeviceCloudRecord(
    val deviceId: String = "",
    val deviceModel: String = "",
    val bannedByUid: String = "",
    val reason: String = "",
    val autoAbuseBan: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun fromSnapshot(snap: DocumentSnapshot): BannedDeviceCloudRecord? {
            if (!snap.exists()) return null
            return BannedDeviceCloudRecord(
                deviceId = snap.getString("deviceId").orEmpty().ifBlank { snap.id },
                deviceModel = snap.getString("deviceModel").orEmpty(),
                bannedByUid = snap.getString("bannedByUid").orEmpty(),
                reason = snap.getString("reason").orEmpty(),
                autoAbuseBan = snap.getBoolean("autoAbuseBan") ?: false,
                createdAt = snap.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                updatedAt = snap.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        }
    }
}

data class UsersDirectoryUpdate(
    val users: List<AppUserCloudAccount> = emptyList(),
    val errorMessage: String? = null
)

data class CloudSessionBootstrap(
    val roleResolved: Boolean,
    val isAdmin: Boolean,
    val restoredOwnerProfile: OwnerVoiceProfile?,
    val ownerVoiceVerifyEnabled: Boolean,
    val isDeviceBanned: Boolean = false,
    val statusNote: String? = null
)

object BroadcastLinkUtils {
    fun normalizeWebsiteUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:")) {
            return ""
        }
        return if (lower.startsWith("http://") || lower.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}

object TempCodeUtils {
    fun sha256Hex(raw: String): String {
        val normalized = raw.trim()
        if (normalized.isEmpty()) return ""
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateNumericCode(digits: Int = 6): String {
        val len = digits.coerceIn(4, 10)
        val sb = StringBuilder(len)
        repeat(len) {
            sb.append(Random.nextInt(0, 10))
        }
        return sb.toString()
    }

    fun isExpired(expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        return expiresAtMs > 0L && nowMs > expiresAtMs
    }

    fun isEnteredCodeValid(
        enteredCode: String,
        config: AccessControlCloudConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!config.tempCodeEnabled) return true
        val trimmed = enteredCode.trim()
        if (trimmed.isEmpty() || config.tempVerifyCodeHash.isBlank()) return false
        if (isExpired(config.tempCodeExpiresAtMs, nowMs)) return false
        return sha256Hex(trimmed).equals(config.tempVerifyCodeHash, ignoreCase = true)
    }

    fun isUserUnlocked(
        isAdmin: Boolean,
        config: AccessControlCloudConfig,
        userAccount: AppUserCloudAccount?,
        locallyVerifiedHash: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isAdmin) return true
        if (!config.tempCodeEnabled) return true
        if (config.tempVerifyCodeHash.isBlank()) return false
        if (isExpired(config.tempCodeExpiresAtMs, nowMs)) return false
        if (locallyVerifiedHash.equals(config.tempVerifyCodeHash, ignoreCase = true)) return true
        return userAccount?.tempCodeUnlocked == true
    }

    fun canCurrentUserTalk(
        isAdmin: Boolean,
        config: AccessControlCloudConfig,
        userAccount: AppUserCloudAccount?,
        locallyVerifiedHash: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isAdmin) return true
        if (!config.allowUserVoiceTalk) return false
        return isUserUnlocked(isAdmin, config, userAccount, locallyVerifiedHash, nowMs)
    }

    fun canCurrentUserAutoPaste(
        isAdmin: Boolean,
        config: AccessControlCloudConfig,
        userAccount: AppUserCloudAccount?,
        locallyVerifiedHash: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isAdmin) return true
        if (!config.allowUserAutoPaste) return false
        return isUserUnlocked(isAdmin, config, userAccount, locallyVerifiedHash, nowMs)
    }
}
