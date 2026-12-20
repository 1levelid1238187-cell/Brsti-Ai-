package com.example.data.cloud

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.local.OwnerVoiceProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "AdminCloudRepository"
private const val PREF_DEVICE_ANCHOR = "brsti_cloud_anchor_prefs"
private const val KEY_DEVICE_ANCHOR = "device_anchor_uuid"
private const val KEY_STABLE_DEVICE_ID = "stable_device_ban_id"
private const val KEY_LOCAL_DEVICE_BANNED = "local_device_banned_flag"
private const val KEY_VERIFIED_TEMP_HASH = "verified_temp_code_hash"
private const val KEY_CACHED_IS_ADMIN = "cached_is_admin_role"
private const val KEY_CACHED_SHUTDOWN_ENABLED = "cached_server_shutdown_enabled"
private const val KEY_CACHED_UPDATE_POPUP_ENABLED = "cached_update_popup_enabled"
private const val KEY_CACHED_BROADCAST_TITLE = "cached_broadcast_popup_title"
private const val KEY_CACHED_BROADCAST_MESSAGE = "cached_broadcast_popup_message"
private const val KEY_CACHED_UPDATE_URL = "cached_update_download_url"
private const val KEY_CACHED_GROQ_ENABLED = "cached_groq_enabled"
private const val KEY_CACHED_GROQ_MODEL = "cached_groq_model"
private const val KEY_CACHED_EL_ENABLED = "cached_elevenlabs_enabled"
private const val KEY_CACHED_EL_VOICE_ID = "cached_elevenlabs_voice_id"
private const val KEY_CACHED_EL_VOICE_NAME = "cached_elevenlabs_voice_name"
private const val KEY_CACHED_EL_PREVIEW_URL = "cached_elevenlabs_preview_url"
private const val KEY_CACHED_VOICE_LANG = "cached_voice_language"
private const val KEY_CACHED_PROXY_URL = "cached_ai_backend_proxy_url"

class AdminCloudRepository(
    private val context: Context
) {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id)
    )
    private val prefs = context.applicationContext.getSharedPreferences(PREF_DEVICE_ANCHOR, Context.MODE_PRIVATE)

    private val ownerDocRef get() = firestore.collection("admin_meta").document("owner")
    private val secretDocRef get() = firestore.collection("admin_meta").document("secrets")
    private val telemetryDocRef get() = firestore.collection("admin_meta").document("telemetry")
    private val accessDocRef get() = firestore.collection("app_config").document("access")
    private fun userDocRef(uid: String) = firestore.collection("app_users").document(uid)
    private fun bannedDeviceDocRef(deviceId: String) = firestore.collection("banned_devices").document(deviceId)

    fun getOrCreateDeviceAnchor(): String {
        val existing = prefs.getString(KEY_DEVICE_ANCHOR, null)
        if (!existing.isNullOrBlank()) return existing
        val created = "dev-${UUID.randomUUID().toString().take(24)}"
        prefs.edit().putString(KEY_DEVICE_ANCHOR, created).apply()
        return created
    }

    /**
     * Deterministic hardware-scoped device ID (survives switching Gmail accounts and app reinstalls).
     */
    fun getStableDeviceId(): String {
        val cached = prefs.getString(KEY_STABLE_DEVICE_ID, null)
        if (!cached.isNullOrBlank() && cached.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return cached
        }
        val rawAndroidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim().orEmpty()
        val stable = if (rawAndroidId.isNotBlank() && rawAndroidId != "9774d56d682e549c") {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("naira-device:$rawAndroidId".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            "dev_${digest.take(28)}"
        } else {
            "dev_${UUID.randomUUID().toString().replace("-", "").take(28)}"
        }
        prefs.edit().putString(KEY_STABLE_DEVICE_ID, stable).apply()
        return stable
    }

    fun isLocallyCachedDeviceBanned(): Boolean =
        prefs.getBoolean(KEY_LOCAL_DEVICE_BANNED, false)

    private fun setLocallyCachedDeviceBanned(banned: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_DEVICE_BANNED, banned).apply()
    }

    fun getLocallyVerifiedTempHash(): String =
        prefs.getString(KEY_VERIFIED_TEMP_HASH, "").orEmpty()

    fun setLocallyVerifiedTempHash(hash: String) {
        prefs.edit().putString(KEY_VERIFIED_TEMP_HASH, hash).apply()
    }

    fun isCachedAdminRole(): Boolean =
        prefs.getBoolean(KEY_CACHED_IS_ADMIN, false)

    private fun setCachedAdminRole(isAdmin: Boolean) {
        prefs.edit().putBoolean(KEY_CACHED_IS_ADMIN, isAdmin).apply()
    }

    fun loadCachedAccessConfig(): AccessControlCloudConfig {
        return AccessControlCloudConfig(
            serverShutdownEnabled = prefs.getBoolean(KEY_CACHED_SHUTDOWN_ENABLED, false),
            updatePopupEnabled = prefs.getBoolean(KEY_CACHED_UPDATE_POPUP_ENABLED, false),
            broadcastPopupTitle = prefs.getString(KEY_CACHED_BROADCAST_TITLE, "Brsti Server Shutdown")
                ?.takeIf { it.isNotBlank() } ?: "Brsti Server Shutdown",
            broadcastPopupMessage = prefs.getString(KEY_CACHED_BROADCAST_MESSAGE, "").orEmpty(),
            updateDownloadUrl = prefs.getString(KEY_CACHED_UPDATE_URL, "").orEmpty(),
            groqEnabled = prefs.getBoolean(KEY_CACHED_GROQ_ENABLED, false),
            selectedGroqModel = prefs.getString(KEY_CACHED_GROQ_MODEL, com.example.ai.GroqElevenLabsRuntime.DEFAULT_GROQ_MODEL)
                ?.takeIf { it.isNotBlank() } ?: com.example.ai.GroqElevenLabsRuntime.DEFAULT_GROQ_MODEL,
            elevenLabsEnabled = prefs.getBoolean(KEY_CACHED_EL_ENABLED, false),
            selectedElevenLabsVoiceId = prefs.getString(KEY_CACHED_EL_VOICE_ID, "").orEmpty(),
            selectedElevenLabsVoiceName = prefs.getString(KEY_CACHED_EL_VOICE_NAME, "").orEmpty(),
            selectedElevenLabsVoicePreviewUrl = prefs.getString(KEY_CACHED_EL_PREVIEW_URL, "").orEmpty(),
            selectedVoiceLanguage = prefs.getString(KEY_CACHED_VOICE_LANG, "bn") ?: "bn",
            aiBackendProxyUrl = prefs.getString(KEY_CACHED_PROXY_URL, "").orEmpty()
        )
    }

    private fun cacheAccessConfig(cfg: AccessControlCloudConfig) {
        prefs.edit()
            .putBoolean(KEY_CACHED_SHUTDOWN_ENABLED, cfg.serverShutdownEnabled)
            .putBoolean(KEY_CACHED_UPDATE_POPUP_ENABLED, cfg.updatePopupEnabled)
            .putString(KEY_CACHED_BROADCAST_TITLE, cfg.broadcastPopupTitle)
            .putString(KEY_CACHED_BROADCAST_MESSAGE, cfg.broadcastPopupMessage)
            .putString(KEY_CACHED_UPDATE_URL, cfg.updateDownloadUrl)
            .putBoolean(KEY_CACHED_GROQ_ENABLED, cfg.groqEnabled)
            .putString(KEY_CACHED_GROQ_MODEL, cfg.selectedGroqModel)
            .putBoolean(KEY_CACHED_EL_ENABLED, cfg.elevenLabsEnabled)
            .putString(KEY_CACHED_EL_VOICE_ID, cfg.selectedElevenLabsVoiceId)
            .putString(KEY_CACHED_EL_VOICE_NAME, cfg.selectedElevenLabsVoiceName)
            .putString(KEY_CACHED_EL_PREVIEW_URL, cfg.selectedElevenLabsVoicePreviewUrl)
            .putString(KEY_CACHED_VOICE_LANG, cfg.selectedVoiceLanguage)
            .putString(KEY_CACHED_PROXY_URL, cfg.aiBackendProxyUrl)
            .apply()
    }

    private fun currentDeviceLabel(): String {
        val brand = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val combined = listOf(brand, model)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(" ")
        return (combined.ifBlank { "Android Device" }).take(80)
    }

    private fun currentDisplayName(): String {
        val user = auth.currentUser
        val name = user?.displayName?.trim().orEmpty()
            .ifBlank { user?.providerData?.firstOrNull { !it.displayName.isNullOrBlank() }?.displayName?.trim().orEmpty() }
        if (name.isNotBlank()) return name.take(60)
        return "বৃষ্টি ইউজার"
    }

    /**
     * Permanently binds the very first installer/speaker as ADMIN inside /admin_meta/owner.
     * On uninstall/reinstall with the Admin's Google account, restores ADMIN lock and cloud voiceprint.
     * Any subsequent installer gets registered strictly as a regular USER.
     */
    suspend fun syncSessionAndResolveRole(
        localProfile: OwnerVoiceProfile?,
        localVoiceVerifyEnabled: Boolean
    ): Result<CloudSessionBootstrap> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("অ্যাকাউন্ট সাইন ইন করা নেই।"))
        val uid = user.uid
        val deviceLabel = currentDeviceLabel()
        val deviceAnchor = getOrCreateDeviceAnchor()

        return try {
            var isAdmin = false
            var restoredProfile: OwnerVoiceProfile? = null
            var cloudVerifyEnabled = localVoiceVerifyEnabled

            val ownerSnap: DocumentSnapshot? = try {
                ownerDocRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val ffe = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (ffe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // /admin_meta/owner already exists and belongs to another UID!
                    null
                } else {
                    throw e
                }
            }

            if (ownerSnap != null && !ownerSnap.exists()) {
                // First ever installer -> atomically claim singleton /admin_meta/owner
                val enrolled = localProfile?.isEnrolled == true
                val melList = localProfile?.melBands
                    ?.take(24)
                    ?.map { if (it.isFinite()) it.toDouble() else 0.0 }
                    .orEmpty()
                val ownerCreatePayload = hashMapOf<String, Any>(
                    "ownerUid" to uid,
                    "ownerDeviceLabel" to deviceLabel,
                    "ownerDeviceAnchor" to deviceAnchor,
                    "ownerVoiceEnrolled" to enrolled,
                    "ownerVoiceVerifyEnabled" to (enrolled && localVoiceVerifyEnabled),
                    "voicePitchMeanHz" to (localProfile?.pitchMeanHz?.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 1000.0) ?: 0.0),
                    "voicePitchStdHz" to (localProfile?.pitchStdHz?.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 500.0) ?: 0.0),
                    "voiceCentroidHz" to (localProfile?.spectralCentroidHz?.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 12000.0) ?: 0.0),
                    "voiceZcrMean" to (localProfile?.zcrMean?.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 1.0) ?: 0.0),
                    "voiceMelBands" to melList,
                    "voiceEnrolledAtMs" to (localProfile?.enrolledAtEpochMs?.coerceAtLeast(0L) ?: 0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                try {
                    ownerDocRef.set(ownerCreatePayload).await()
                    isAdmin = true
                    restoredProfile = localProfile
                    ensureDefaultConfigAndSecrets(uid)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val ffe = generateSequence(e as Throwable) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (ffe?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        ffe?.code == FirebaseFirestoreException.Code.ALREADY_EXISTS
                    ) {
                        isAdmin = false
                    } else {
                        throw e
                    }
                }
            } else if (ownerSnap != null && ownerSnap.exists()) {
                val record = AdminOwnerCloudRecord.fromSnapshot(ownerSnap)
                if (record != null && record.ownerUid == uid) {
                    isAdmin = true
                    restoredProfile = record.toOwnerVoiceProfileOrNull() ?: localProfile
                    cloudVerifyEnabled = record.ownerVoiceVerifyEnabled
                    // Refresh Admin device label if reinstated after uninstall/reinstall
                    runCatching {
                        ownerDocRef.update(
                            mapOf(
                                "ownerDeviceLabel" to deviceLabel,
                                "ownerDeviceAnchor" to deviceAnchor,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    ensureDefaultConfigAndSecrets(uid)
                }
            }

            // Ensure current user record exists in /app_users/{uid} (without storing Gmail for privacy)
            upsertCurrentUserDoc(
                uid = uid,
                role = if (isAdmin) "ADMIN" else "USER",
                displayName = currentDisplayName(),
                deviceModel = deviceLabel,
                deviceId = getStableDeviceId()
            )

            setCachedAdminRole(isAdmin)
            val banned = checkCurrentDeviceBanned(isAdmin = isAdmin, uid = uid)

            Result.success(
                CloudSessionBootstrap(
                    roleResolved = true,
                    isAdmin = isAdmin,
                    restoredOwnerProfile = restoredProfile,
                    ownerVoiceVerifyEnabled = cloudVerifyEnabled,
                    isDeviceBanned = banned
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val friendly = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "admin_meta/owner")
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    private suspend fun ensureDefaultConfigAndSecrets(ownerUid: String) {
        val secretSnap = runCatching { secretDocRef.get().await() }.getOrNull()
        if (secretSnap == null || !secretSnap.exists()) {
            runCatching {
                secretDocRef.set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "tempVerifyCode" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        val adminDisplayName = currentDisplayName().take(80)
        val adminEmail = auth.currentUser?.email?.trim().orEmpty().take(120)
        val adminDevice = currentDeviceLabel().take(80)

        val accessSnap = runCatching { accessDocRef.get().await() }.getOrNull()
        if (accessSnap == null || !accessSnap.exists()) {
            runCatching {
                accessDocRef.set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "tempCodeEnabled" to false,
                        "tempVerifyCodeHash" to "",
                        "tempCodeExpiresAtMs" to 0L,
                        "allowUserVoiceTalk" to true,
                        "allowUserAutoPaste" to true,
                        "callGuardianEnabled" to true,
                        "callGuardianInitializedV2" to true,
                        "callAutoRejectEnabled" to false,
                        "callEscalatePhrase" to "আমি ওর সাথে কথা বলতে চাই",
                        "adminName" to adminDisplayName,
                        "adminEmail" to adminEmail,
                        "adminDevice" to adminDevice,
                        "adminBio" to "",
                        "selectedGeminiModel" to com.example.ai.SharedGeminiRuntime.DEFAULT_CHAT_MODEL,
                        "rateLimitRpm" to com.example.ai.SharedGeminiRuntime.DEFAULT_RATE_LIMIT_RPM,
                        "dailyQuotaLimit" to com.example.ai.SharedGeminiRuntime.DEFAULT_DAILY_QUOTA,
                        "offlineModeEnabled" to true,
                        "globalVoiceVerifyEnabled" to true,
                        "creatorName" to adminDisplayName,
                        "creatorBio" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } else {
            val patch = mutableMapOf<String, Any>()
            if (accessSnap.getString("adminName").isNullOrBlank() && adminDisplayName.isNotBlank()) {
                patch["adminName"] = adminDisplayName
            }
            if (accessSnap.getString("adminEmail").isNullOrBlank() && adminEmail.isNotBlank()) {
                patch["adminEmail"] = adminEmail
            }
            if (accessSnap.getString("adminDevice").isNullOrBlank() && adminDevice.isNotBlank()) {
                patch["adminDevice"] = adminDevice
            }
            if (accessSnap.getBoolean("callGuardianInitializedV2") != true) {
                patch["callGuardianEnabled"] = true
                patch["callGuardianInitializedV2"] = true
            }
            if (patch.isNotEmpty()) {
                patch["updatedAt"] = FieldValue.serverTimestamp()
                runCatching { accessDocRef.update(patch).await() }
            }
        }
    }

    private suspend fun upsertCurrentUserDoc(
        uid: String,
        role: String,
        displayName: String,
        deviceModel: String,
        deviceId: String = getStableDeviceId()
    ) {
        val docRef = userDocRef(uid)
        val safeName = displayName.trim().ifBlank { "বৃষ্টি ইউজার" }.take(60)
        val safeDevice = deviceModel.trim().ifBlank { "Android Device" }.take(80)
        val safeDeviceId = deviceId.trim().take(64)
        val snap = docRef.get().await()
        if (snap.exists()) {
            val updateMap = mutableMapOf<String, Any>(
                "displayName" to safeName,
                "deviceModel" to safeDevice,
                "isOnline" to true,
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeDeviceId.isNotBlank()) {
                updateMap["deviceId"] = safeDeviceId
            }
            docRef.update(updateMap).await()
        } else {
            val createMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to safeName,
                "isOnline" to true,
                "role" to role,
                "deviceModel" to safeDevice,
                "tempCodeUnlocked" to (role == "ADMIN"),
                "createdAt" to FieldValue.serverTimestamp(),
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeDeviceId.isNotBlank()) {
                createMap["deviceId"] = safeDeviceId
            }
            docRef.set(createMap).await()
        }
    }

    suspend fun setUserOnlinePresence(isOnline: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            val updateMap = mutableMapOf<String, Any>(
                "isOnline" to isOnline,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isOnline) {
                updateMap["lastActiveAt"] = FieldValue.serverTimestamp()
            }
            userDocRef(uid).update(updateMap).await()
        }.onFailure { err ->
            Log.d(TAG, "Presence update skipped ($isOnline): ${err.localizedMessage}")
        }
    }

    suspend fun updateCurrentUserDisplayName(newName: String) {
        val uid = auth.currentUser?.uid ?: return
        val clean = newName.trim().take(60)
        if (clean.isEmpty()) return
        runCatching {
            userDocRef(uid).update(
                mapOf(
                    "displayName" to clean,
                    "isOnline" to true,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { err ->
            Log.w(TAG, "Failed to update user displayName in cloud: ${err.localizedMessage}")
        }
    }

    /**
     * Permanently syncs the Admin's enrolled voiceprint to /admin_meta/owner so it survives app uninstall/reinstall.
     */
    suspend fun syncAdminVoiceprintToCloud(
        profile: OwnerVoiceProfile,
        verifyEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        return try {
            val melList = profile.melBands.take(24).map { if (it.isFinite()) it.toDouble() else 0.0 }
            val updateMap = mapOf<String, Any>(
                "ownerDeviceLabel" to currentDeviceLabel(),
                "ownerDeviceAnchor" to getOrCreateDeviceAnchor(),
                "ownerVoiceEnrolled" to profile.isEnrolled,
                "ownerVoiceVerifyEnabled" to verifyEnabled,
                "voicePitchMeanHz" to profile.pitchMeanHz.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 1000.0).let { it ?: 0.0 },
                "voicePitchStdHz" to profile.pitchStdHz.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 500.0).let { it ?: 0.0 },
                "voiceCentroidHz" to profile.spectralCentroidHz.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 12000.0).let { it ?: 0.0 },
                "voiceZcrMean" to profile.zcrMean.takeIf { it.isFinite() }?.toDouble()?.coerceIn(0.0, 1.0).let { it ?: 0.0 },
                "voiceMelBands" to melList,
                "voiceEnrolledAtMs" to profile.enrolledAtEpochMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ownerDocRef.update(updateMap).await()
            Log.d(TAG, "Admin cloud voiceprint synced for uid=$uid")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "admin_meta/owner")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun saveAdminAccessAndSecrets(
        plaintextTempCode: String,
        tempCodeEnabled: Boolean,
        tempCodeExpiresAtMs: Long,
        allowUserVoiceTalk: Boolean,
        allowUserAutoPaste: Boolean,
        callGuardianEnabled: Boolean,
        callAutoRejectEnabled: Boolean,
        callEscalatePhrase: String,
        adminName: String = "",
        adminBio: String = "",
        offlineModeEnabled: Boolean = true,
        globalVoiceVerifyEnabled: Boolean = true,
        creatorName: String = "",
        creatorBio: String = ""
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanCode = plaintextTempCode.trim().take(32)
        val cleanPhrase = callEscalatePhrase.trim().ifBlank { "আমি ওর সাথে কথা বলতে চাই" }.take(120)
        val hash = if (cleanCode.isNotEmpty()) TempCodeUtils.sha256Hex(cleanCode) else ""
        val cleanAdminName = adminName.trim().ifBlank { currentDisplayName() }.take(80)
        val cleanAdminEmail = auth.currentUser?.email?.trim().orEmpty().take(120)
        val cleanAdminDevice = currentDeviceLabel().take(80)
        val cleanAdminBio = adminBio.trim().take(400)
        val cleanCreatorName = creatorName.trim().take(80)
        val cleanCreatorBio = creatorBio.trim().take(400)

        return try {
            val secretExists = runCatching { secretDocRef.get().await().exists() }.getOrDefault(false)
            if (secretExists) {
                secretDocRef.update(
                    mapOf(
                        "tempVerifyCode" to cleanCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                secretDocRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "tempVerifyCode" to cleanCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val accessExists = runCatching { accessDocRef.get().await().exists() }.getOrDefault(false)
            if (accessExists) {
                accessDocRef.update(
                    mapOf(
                        "tempCodeEnabled" to tempCodeEnabled,
                        "tempVerifyCodeHash" to hash,
                        "tempCodeExpiresAtMs" to tempCodeExpiresAtMs.coerceAtLeast(0L),
                        "allowUserVoiceTalk" to allowUserVoiceTalk,
                        "allowUserAutoPaste" to allowUserAutoPaste,
                        "callGuardianEnabled" to callGuardianEnabled,
                        "callAutoRejectEnabled" to callAutoRejectEnabled,
                        "callEscalatePhrase" to cleanPhrase,
                        "adminName" to cleanAdminName,
                        "adminEmail" to cleanAdminEmail,
                        "adminDevice" to cleanAdminDevice,
                        "adminBio" to cleanAdminBio,
                        "offlineModeEnabled" to offlineModeEnabled,
                        "globalVoiceVerifyEnabled" to globalVoiceVerifyEnabled,
                        "creatorName" to cleanCreatorName,
                        "creatorBio" to cleanCreatorBio,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                accessDocRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "tempCodeEnabled" to tempCodeEnabled,
                        "tempVerifyCodeHash" to hash,
                        "tempCodeExpiresAtMs" to tempCodeExpiresAtMs.coerceAtLeast(0L),
                        "allowUserVoiceTalk" to allowUserVoiceTalk,
                        "allowUserAutoPaste" to allowUserAutoPaste,
                        "callGuardianEnabled" to callGuardianEnabled,
                        "callAutoRejectEnabled" to callAutoRejectEnabled,
                        "callEscalatePhrase" to cleanPhrase,
                        "adminName" to cleanAdminName,
                        "adminEmail" to cleanAdminEmail,
                        "adminDevice" to cleanAdminDevice,
                        "adminBio" to cleanAdminBio,
                        "offlineModeEnabled" to offlineModeEnabled,
                        "globalVoiceVerifyEnabled" to globalVoiceVerifyEnabled,
                        "creatorName" to cleanCreatorName,
                        "creatorBio" to cleanCreatorBio,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "app_config/access")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun verifyTempCodeForUser(
        enteredCode: String,
        config: AccessControlCloudConfig
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        if (!TempCodeUtils.isEnteredCodeValid(enteredCode, config)) {
            return Result.success(false)
        }
        return try {
            setLocallyVerifiedTempHash(config.tempVerifyCodeHash)
            userDocRef(uid).update(
                mapOf(
                    "tempCodeUnlocked" to true,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.UPDATE, "app_users/$uid")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    fun observeAccessConfig(): Flow<AccessControlCloudConfig> = callbackFlow {
        val reg = accessDocRef.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "Access config listener error: ${err.localizedMessage}")
                return@addSnapshotListener
            }
            if (snap != null) {
                val cfg = AccessControlCloudConfig.fromSnapshot(snap)
                cacheAccessConfig(cfg)
                trySend(cfg)
            }
        }
        awaitClose { reg.remove() }
    }.catch { err ->
        if (err is CancellationException) throw err
        val ffe = generateSequence(err) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (ffe == null && err is CancellationException) throw err
        FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "app_config/access")
        emit(loadCachedAccessConfig())
    }

    fun observeAdminSecrets(isAdmin: Boolean): Flow<AdminSecretCloudConfig?> {
        if (!isAdmin) return flowOf(null)
        return callbackFlow {
            val reg = secretDocRef.addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Secrets listener error: ${err.localizedMessage}")
                    return@addSnapshotListener
                }
                trySend(snap?.let { AdminSecretCloudConfig.fromSnapshot(it) })
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "admin_meta/secrets")
            emit(null)
        }
    }

    fun observeRegisteredUsers(isAdmin: Boolean): Flow<UsersDirectoryUpdate> {
        if (!isAdmin) return flowOf(UsersDirectoryUpdate())
        return callbackFlow {
            val query = firestore.collection("app_users")
            val reg = query.addSnapshotListener { snap, err ->
                if (err != null) {
                    val friendly = FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "app_users")
                    Log.w(TAG, "Users directory listener error: $friendly")
                    trySend(UsersDirectoryUpdate(emptyList(), errorMessage = friendly))
                    return@addSnapshotListener
                }
                val users = snap?.documents
                    ?.mapNotNull { AppUserCloudAccount.fromSnapshot(it) }
                    ?.let { AppUserCloudAccount.sortForAdminDirectory(it) }
                    .orEmpty()
                trySend(UsersDirectoryUpdate(users = users, errorMessage = null))
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            val friendly = FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "app_users")
            emit(UsersDirectoryUpdate(emptyList(), errorMessage = friendly))
        }
    }

    suspend fun fetchRegisteredUsersOnce(isAdmin: Boolean): Result<List<AppUserCloudAccount>> {
        if (!isAdmin) return Result.success(emptyList())
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        return try {
            // Best-effort ensure current Admin's own record is synced before listing
            runCatching {
                upsertCurrentUserDoc(
                    uid = uid,
                    role = "ADMIN",
                    displayName = currentDisplayName(),
                    deviceModel = currentDeviceLabel()
                )
            }
            val snap = firestore.collection("app_users").get().await()
            val users = snap.documents
                .mapNotNull { AppUserCloudAccount.fromSnapshot(it) }
                .let { AppUserCloudAccount.sortForAdminDirectory(it) }
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val friendly = FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, "app_users")
            Result.failure(IllegalStateException(friendly, e))
        }
    }

    suspend fun saveBroadcastConfig(
        serverShutdownEnabled: Boolean,
        updatePopupEnabled: Boolean,
        broadcastPopupTitle: String,
        broadcastPopupMessage: String,
        updateDownloadUrl: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanTitle = broadcastPopupTitle.trim().ifBlank { "Brsti Server Shutdown" }.take(100)
        val cleanMsg = broadcastPopupMessage.trim().take(400)
        val cleanUrl = BroadcastLinkUtils.normalizeWebsiteUrl(updateDownloadUrl).take(500)

        return try {
            val accessExists = runCatching { accessDocRef.get().await().exists() }.getOrDefault(false)
            if (accessExists) {
                accessDocRef.update(
                    mapOf(
                        "serverShutdownEnabled" to serverShutdownEnabled,
                        "updatePopupEnabled" to updatePopupEnabled,
                        "broadcastPopupTitle" to cleanTitle,
                        "broadcastPopupMessage" to cleanMsg,
                        "updateDownloadUrl" to cleanUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                accessDocRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "tempCodeEnabled" to false,
                        "tempVerifyCodeHash" to "",
                        "tempCodeExpiresAtMs" to 0L,
                        "allowUserVoiceTalk" to true,
                        "allowUserAutoPaste" to true,
                        "callGuardianEnabled" to true,
                        "callAutoRejectEnabled" to false,
                        "callEscalatePhrase" to "আমি ওর সাথে কথা বলতে চাই",
                        "adminName" to currentDisplayName().take(80),
                        "adminEmail" to auth.currentUser?.email?.trim().orEmpty().take(120),
                        "adminDevice" to currentDeviceLabel().take(80),
                        "adminBio" to "",
                        "serverShutdownEnabled" to serverShutdownEnabled,
                        "updatePopupEnabled" to updatePopupEnabled,
                        "broadcastPopupTitle" to cleanTitle,
                        "broadcastPopupMessage" to cleanMsg,
                        "updateDownloadUrl" to cleanUrl,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            prefs.edit()
                .putBoolean(KEY_CACHED_SHUTDOWN_ENABLED, serverShutdownEnabled)
                .putBoolean(KEY_CACHED_UPDATE_POPUP_ENABLED, updatePopupEnabled)
                .putString(KEY_CACHED_BROADCAST_TITLE, cleanTitle)
                .putString(KEY_CACHED_BROADCAST_MESSAGE, cleanMsg)
                .putString(KEY_CACHED_UPDATE_URL, cleanUrl)
                .apply()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "app_config/access")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun checkCurrentDeviceBanned(
        isAdmin: Boolean,
        uid: String = auth.currentUser?.uid.orEmpty()
    ): Boolean {
        if (isAdmin) {
            setLocallyCachedDeviceBanned(false)
            return false
        }
        val stableId = getStableDeviceId()
        return try {
            val hwBanned = bannedDeviceDocRef(stableId).get().await().exists()
            val uidFallbackBanned = if (uid.isNotBlank()) {
                runCatching { bannedDeviceDocRef("uid_${uid.take(56)}").get().await().exists() }.getOrDefault(false)
            } else {
                false
            }
            val banned = hwBanned || uidFallbackBanned
            setLocallyCachedDeviceBanned(banned)
            banned
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Device ban check fallback to local cache: ${e.localizedMessage}")
            isLocallyCachedDeviceBanned()
        }
    }

    fun observeCurrentDeviceBan(isAdmin: Boolean, uid: String?): Flow<Boolean> {
        if (isAdmin) {
            setLocallyCachedDeviceBanned(false)
            return flowOf(false)
        }
        val stableId = getStableDeviceId()
        val fallbackId = uid?.takeIf { it.isNotBlank() }?.let { "uid_${it.take(56)}" }
        return callbackFlow {
            var hwBanned = false
            var uidBanned = false
            val reg1 = bannedDeviceDocRef(stableId).addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "HW ban listener error: ${err.localizedMessage}")
                    return@addSnapshotListener
                }
                hwBanned = snap?.exists() == true
                val combined = hwBanned || uidBanned
                setLocallyCachedDeviceBanned(combined)
                trySend(combined)
            }
            val reg2 = fallbackId?.let { fId ->
                bannedDeviceDocRef(fId).addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.w(TAG, "UID ban listener error: ${err.localizedMessage}")
                        return@addSnapshotListener
                    }
                    uidBanned = snap?.exists() == true
                    val combined = hwBanned || uidBanned
                    setLocallyCachedDeviceBanned(combined)
                    trySend(combined)
                }
            }
            awaitClose {
                reg1.remove()
                reg2?.remove()
            }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(isLocallyCachedDeviceBanned())
        }
    }

    fun observeBannedDevices(isAdmin: Boolean): Flow<Set<String>> {
        if (!isAdmin) return flowOf(emptySet())
        return callbackFlow {
            val reg = firestore.collection("banned_devices").addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Banned devices listener error: ${err.localizedMessage}")
                    return@addSnapshotListener
                }
                val ids = snap?.documents
                    ?.mapNotNull { BannedDeviceCloudRecord.fromSnapshot(it)?.deviceId }
                    ?.toSet()
                    .orEmpty()
                trySend(ids)
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, "banned_devices")
            emit(emptySet())
        }
    }

    fun observeBannedDeviceRecords(isAdmin: Boolean): Flow<Map<String, BannedDeviceCloudRecord>> {
        if (!isAdmin) return flowOf(emptyMap())
        return callbackFlow {
            val reg = firestore.collection("banned_devices").addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                val map = snap?.documents
                    ?.mapNotNull { BannedDeviceCloudRecord.fromSnapshot(it) }
                    ?.associateBy { it.deviceId }
                    .orEmpty()
                trySend(map)
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(emptyMap())
        }
    }

    suspend fun saveSharedGeminiApiKey(
        apiKey: String,
        enabled: Boolean,
        selectedGeminiModel: String = com.example.ai.SharedGeminiRuntime.DEFAULT_CHAT_MODEL,
        rateLimitRpm: Int = com.example.ai.SharedGeminiRuntime.DEFAULT_RATE_LIMIT_RPM,
        dailyQuotaLimit: Int = com.example.ai.SharedGeminiRuntime.DEFAULT_DAILY_QUOTA
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanKey = apiKey.trim().take(160)
        val cleanModel = com.example.ai.SharedGeminiRuntime.normalizeChatModel(selectedGeminiModel)
        val cleanRpm = rateLimitRpm.coerceIn(1, 120)
        val cleanDaily = dailyQuotaLimit.coerceIn(10, 50_000)
        if (enabled && cleanKey.isBlank()) {
            return Result.failure(IllegalArgumentException("চালু করার আগে সঠিক Gemini API Key বসান।"))
        }
        return try {
            val accessExists = runCatching { accessDocRef.get().await().exists() }.getOrDefault(false)
            if (accessExists) {
                accessDocRef.update(
                    mapOf(
                        "sharedGeminiApiKey" to cleanKey,
                        "sharedGeminiKeyEnabled" to enabled,
                        "selectedGeminiModel" to cleanModel,
                        "rateLimitRpm" to cleanRpm,
                        "dailyQuotaLimit" to cleanDaily,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                accessDocRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "tempCodeEnabled" to false,
                        "tempVerifyCodeHash" to "",
                        "tempCodeExpiresAtMs" to 0L,
                        "allowUserVoiceTalk" to true,
                        "allowUserAutoPaste" to true,
                        "callGuardianEnabled" to true,
                        "callAutoRejectEnabled" to false,
                        "callEscalatePhrase" to "আমি ওর সাথে কথা বলতে চাই",
                        "adminName" to currentDisplayName().take(80),
                        "adminEmail" to auth.currentUser?.email?.trim().orEmpty().take(120),
                        "adminDevice" to currentDeviceLabel().take(80),
                        "adminBio" to "",
                        "sharedGeminiApiKey" to cleanKey,
                        "sharedGeminiKeyEnabled" to enabled,
                        "selectedGeminiModel" to cleanModel,
                        "rateLimitRpm" to cleanRpm,
                        "dailyQuotaLimit" to cleanDaily,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "app_config/access")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    private suspend fun upsertAdminSecretField(uid: String, fieldName: String, secretValue: String) {
        val secretSnap = runCatching { secretDocRef.get().await() }.getOrNull()
        if (secretSnap != null && secretSnap.exists()) {
            secretDocRef.update(
                mapOf(
                    fieldName to secretValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            secretDocRef.set(
                mapOf(
                    "ownerUid" to uid,
                    "tempVerifyCode" to "",
                    fieldName to secretValue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun updateOrCreateAccessFields(uid: String, fields: Map<String, Any>) {
        val accessExists = runCatching { accessDocRef.get().await().exists() }.getOrDefault(false)
        if (accessExists) {
            accessDocRef.update(fields + ("updatedAt" to FieldValue.serverTimestamp())).await()
        } else {
            val base = mutableMapOf<String, Any>(
                "ownerUid" to uid,
                "tempCodeEnabled" to false,
                "tempVerifyCodeHash" to "",
                "tempCodeExpiresAtMs" to 0L,
                "allowUserVoiceTalk" to true,
                "allowUserAutoPaste" to true,
                "callGuardianEnabled" to true,
                "callAutoRejectEnabled" to false,
                "callEscalatePhrase" to "আমি ওর সাথে কথা বলতে চাই",
                "adminName" to currentDisplayName().take(80),
                "adminEmail" to auth.currentUser?.email?.trim().orEmpty().take(120),
                "adminDevice" to currentDeviceLabel().take(80),
                "adminBio" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            base.putAll(fields)
            accessDocRef.set(base).await()
        }
    }

    suspend fun saveGroqAdminSettings(
        apiKey: String,
        enabled: Boolean,
        selectedGroqModel: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanKey = apiKey.trim().take(240)
        val cleanModel = com.example.ai.GroqElevenLabsRuntime.normalizeGroqModel(selectedGroqModel).take(100)
        if (enabled && cleanKey.isBlank() && com.example.ai.GroqElevenLabsRuntime.getBackendProxyUrl().isBlank()) {
            return Result.failure(IllegalArgumentException("চালু করার আগে Groq API Key বসান।"))
        }
        return try {
            upsertAdminSecretField(uid, "groqApiKey", cleanKey)
            updateOrCreateAccessFields(
                uid,
                mapOf(
                    "groqEnabled" to enabled,
                    "selectedGroqModel" to cleanModel
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "admin_meta/secrets")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun saveElevenLabsAdminSettings(
        apiKey: String,
        enabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanKey = apiKey.trim().take(240)
        if (enabled && cleanKey.isBlank() && com.example.ai.GroqElevenLabsRuntime.getBackendProxyUrl().isBlank()) {
            return Result.failure(IllegalArgumentException("চালু করার আগে ElevenLabs API Key বসান।"))
        }
        return try {
            upsertAdminSecretField(uid, "elevenLabsApiKey", cleanKey)
            updateOrCreateAccessFields(
                uid,
                mapOf(
                    "elevenLabsEnabled" to enabled
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "admin_meta/secrets")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun saveSelectedGlobalVoice(
        voiceId: String,
        voiceName: String,
        previewUrl: String,
        languageCode: String,
        elevenLabsEnabled: Boolean = true
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val cleanVoiceId = voiceId.trim().take(100)
        if (cleanVoiceId.isBlank()) {
            return Result.failure(IllegalArgumentException("একটি ElevenLabs ভয়েস নির্বাচন করুন।"))
        }
        return try {
            updateOrCreateAccessFields(
                uid,
                mapOf(
                    "elevenLabsEnabled" to elevenLabsEnabled,
                    "selectedElevenLabsVoiceId" to cleanVoiceId,
                    "selectedElevenLabsVoiceName" to voiceName.trim().take(120),
                    "selectedElevenLabsVoicePreviewUrl" to previewUrl.trim().take(400),
                    "selectedVoiceLanguage" to languageCode.trim().ifBlank { "bn" }.take(24)
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "app_config/access")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun saveAiBackendProxyUrl(proxyUrl: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val raw = proxyUrl.trim().trimEnd('/').take(400)
        val cleanUrl = if (raw.isBlank()) "" else BroadcastLinkUtils.normalizeWebsiteUrl(raw).take(400)
        return try {
            updateOrCreateAccessFields(
                uid,
                mapOf("aiBackendProxyUrl" to cleanUrl)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "app_config/access")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun saveAdminTelemetrySnapshot(snapshot: com.example.ai.LiveAiMonitoringSnapshot): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val (dayKey, monthKey) = com.example.ai.GroqElevenLabsRuntime.currentDayAndMonthKeys()
        return try {
            val exists = runCatching { telemetryDocRef.get().await().exists() }.getOrDefault(false)
            val fields = mapOf(
                "dayKey" to dayKey,
                "monthKey" to monthKey,
                "groqDailyRequests" to snapshot.groqDailyRequests,
                "groqDailyTokens" to snapshot.groqDailyTokens,
                "groqMonthlyRequests" to snapshot.groqMonthlyRequests,
                "groqMonthlyTokens" to snapshot.groqMonthlyTokens,
                "elevenLabsDailyChars" to snapshot.elevenLabsDailyChars,
                "elevenLabsMonthlyChars" to snapshot.elevenLabsMonthlyChars,
                "groqLastStatus" to snapshot.groqStatus.name.take(40),
                "groqLastError" to snapshot.groqErrorReason.take(400),
                "elevenLabsLastStatus" to snapshot.elevenLabsStatus.name.take(40),
                "elevenLabsLastError" to snapshot.elevenLabsErrorReason.take(400),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                telemetryDocRef.update(fields).await()
            } else {
                telemetryDocRef.set(fields + ("ownerUid" to uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Admin telemetry sync skipped: ${e.localizedMessage}")
            Result.failure(e)
        }
    }

    fun observeAdminTelemetry(isAdmin: Boolean): Flow<AdminAiTelemetryCloudSnapshot?> {
        if (!isAdmin) return flowOf(null)
        return callbackFlow {
            val reg = telemetryDocRef.addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Admin telemetry listener error: ${err.localizedMessage}")
                    return@addSnapshotListener
                }
                trySend(snap?.let { AdminAiTelemetryCloudSnapshot.fromSnapshot(it) })
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            emit(null)
        }
    }

    suspend fun autoBanCurrentDeviceForAbuse(reason: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        val stableId = getStableDeviceId().take(64)
        val safeModel = currentDeviceLabel().take(80)
        val safeReason = reason.trim()
            .ifBlank { "বৃষ্টির সাথে গালি বা খারাপ ভাষা ব্যবহার করায় ডিভাইস অটো-ব্যান করা হয়েছে।" }
            .take(240)
        setLocallyCachedDeviceBanned(true)
        return try {
            bannedDeviceDocRef(stableId).set(
                mapOf(
                    "deviceId" to stableId,
                    "deviceModel" to safeModel,
                    "bannedByUid" to uid,
                    "reason" to safeReason,
                    "autoAbuseBan" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "banned_devices/$stableId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun banUserDevice(account: AppUserCloudAccount): Result<Unit> {
        val adminUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("সাইন ইন করা নেই।"))
        if (account.role.equals("ADMIN", ignoreCase = true) || account.userId == adminUid) {
            return Result.failure(IllegalStateException("এডমিনের নিজস্ব ডিভাইস ব্যান করা যাবে না।"))
        }
        val selfStableId = getStableDeviceId()
        val targetDeviceId = account.effectiveBanDeviceId().take(64)
        if (targetDeviceId == selfStableId) {
            return Result.failure(IllegalStateException("এডমিনের নিজস্ব ডিভাইস ব্যান করা যাবে না।"))
        }
        val targetIds = buildSet {
            add(targetDeviceId)
            if (account.userId.isNotBlank()) {
                val uidKey = "uid_${account.userId.take(56)}"
                if (uidKey != selfStableId) add(uidKey)
            }
        }
        val safeModel = account.deviceModel.trim().ifBlank { "Android Device" }.take(80)
        return try {
            targetIds.forEach { devId ->
                bannedDeviceDocRef(devId).set(
                    mapOf(
                        "deviceId" to devId,
                        "deviceModel" to safeModel,
                        "bannedByUid" to adminUid,
                        "reason" to "এডমিন কর্তৃক ডিভাইস ব্যান করা হয়েছে",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, "banned_devices/$targetDeviceId")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    suspend fun unbanUserDevice(account: AppUserCloudAccount): Result<Unit> {
        val targetIds = buildSet {
            add(account.effectiveBanDeviceId().take(64))
            if (account.userId.isNotBlank()) {
                add("uid_${account.userId.take(56)}")
            }
        }
        return try {
            targetIds.forEach { devId ->
                bannedDeviceDocRef(devId).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, "banned_devices/${account.effectiveBanDeviceId()}")
            Result.failure(IllegalStateException(msg, e))
        }
    }

    fun observeSelfUser(uid: String?): Flow<AppUserCloudAccount?> {
        if (uid.isNullOrBlank()) return flowOf(null)
        return callbackFlow {
            val reg = userDocRef(uid).addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "Self user listener error: ${err.localizedMessage}")
                    return@addSnapshotListener
                }
                trySend(snap?.let { AppUserCloudAccount.fromSnapshot(it) })
            }
            awaitClose { reg.remove() }
        }.catch { err ->
            if (err is CancellationException) throw err
            FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, "app_users/$uid")
            emit(null)
        }
    }

    suspend fun publishWebsiteHtml(
        title: String,
        html: String
    ): Result<PublishedWebsiteResult> = withContext(Dispatchers.IO) {
        val cleanHtml = html.trim()
        if (cleanHtml.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("পাবলিশ করার জন্য HTML কোড পাওয়া যায়নি।"))
        }
        if (cleanHtml.length > 340_000) {
            return@withContext Result.failure(IllegalStateException("HTML ফাইলটি ৩৪০ কেবির বেশি হয়ে গেছে।"))
        }
        val cleanTitle = title.trim().ifBlank { "Brsti Web Studio" }.take(100)
        val siteId = "site_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        // Always materialize local HTML file so Chrome/browser can open it reliably via FileProvider
        val localFileUri = runCatching {
            val dir = File(context.filesDir, "naira_websites").apply { mkdirs() }
            val file = File(dir, "$siteId.html")
            file.writeText(cleanHtml, Charsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file).toString()
        }.getOrElse { err ->
            return@withContext Result.failure(IllegalStateException("লোকাল HTML ফাইল তৈরি করা যায়নি: ${err.localizedMessage}", err))
        }

        val uid = auth.currentUser?.uid.orEmpty()
        var liveUrl = ""

        // Save to Firestore published_sites collection if signed in
        if (uid.isNotBlank()) {
            runCatching {
                firestore.collection("published_sites").document(siteId).set(
                    mapOf(
                        "siteId" to siteId,
                        "ownerUid" to uid,
                        "title" to cleanTitle,
                        "html" to cleanHtml,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }.onFailure { err ->
                Log.w(TAG, "published_sites Firestore write skipped: ${err.localizedMessage}")
            }
        }

        // If Cloud Function proxy URL is configured, publish there to get a real public https://.../site/:siteId URL
        val proxyBase = com.example.ai.GroqElevenLabsRuntime.getBackendProxyUrl().trim().trimEnd('/')
        if (proxyBase.isNotBlank() && uid.isNotBlank()) {
            runCatching {
                val idToken = auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
                if (idToken.isNotBlank()) {
                    val payload = JSONObject().apply {
                        put("siteId", siteId)
                        put("title", cleanTitle)
                        put("html", cleanHtml)
                    }
                    val httpClient = OkHttpClient.Builder()
                        .connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder()
                        .url("$proxyBase/site/publish")
                        .header("Authorization", "Bearer $idToken")
                        .header("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    httpClient.newCall(req).execute().use { res ->
                        val bodyStr = res.body?.string().orEmpty()
                        if (res.isSuccessful && bodyStr.isNotBlank()) {
                            val obj = JSONObject(bodyStr)
                            val returnedUrl = obj.optString("publicUrl").trim()
                            if (returnedUrl.startsWith("https://") || returnedUrl.startsWith("http://")) {
                                liveUrl = returnedUrl
                            }
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Cloud proxy website publish fallback to local FileProvider: ${err.localizedMessage}")
            }
        }

        Result.success(
            PublishedWebsiteResult(
                siteId = siteId,
                liveUrl = liveUrl,
                localFileUri = localFileUri
            )
        )
    }
}
