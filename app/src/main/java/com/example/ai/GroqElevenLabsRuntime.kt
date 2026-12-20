package com.example.ai

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.device.DeviceActionExecutor
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.max

private const val TAG = "GroqElevenLabsRuntime"
private const val PREFS_NAME = "naira_groq_elevenlabs_usage_v1"

enum class ProviderHealthStatus {
    INACTIVE,
    CONNECTED,
    ERROR,
    RATE_LIMITED,
    QUOTA_EXCEEDED
}

data class GroqRateLimitSnapshot(
    val limitRequests: Int? = null,
    val remainingRequests: Int? = null,
    val resetRequestsRaw: String = "",
    val limitTokens: Int? = null,
    val remainingTokens: Int? = null,
    val resetTokensRaw: String = "",
    val retryAfterSeconds: Long? = null,
    val estimatedResetAtEpochMs: Long? = null,
    val lastHttpStatus: Int = 0
) {
    val usedRequestsEstimated: Int?
        get() = if (limitRequests != null && remainingRequests != null) {
            (limitRequests - remainingRequests).coerceAtLeast(0)
        } else null

    val usedTokensEstimated: Int?
        get() = if (limitTokens != null && remainingTokens != null) {
            (limitTokens - remainingTokens).coerceAtLeast(0)
        } else null
}

data class ElevenLabsVoiceItem(
    val voiceId: String,
    val name: String,
    val category: String = "",
    val previewUrl: String = "",
    val accent: String = "",
    val gender: String = "",
    val description: String = ""
)

data class ElevenLabsSubscriptionSnapshot(
    val tier: String = "",
    val status: String = "",
    val characterCount: Int = 0,
    val characterLimit: Int = 0,
    val nextResetUnixSeconds: Long? = null
) {
    val remainingCharacters: Int
        get() = (characterLimit - characterCount).coerceAtLeast(0)
}

data class LiveAiMonitoringSnapshot(
    val groqConfigured: Boolean = false,
    val groqEnabled: Boolean = false,
    val groqModel: String = GroqElevenLabsRuntime.DEFAULT_GROQ_MODEL,
    val groqStatus: ProviderHealthStatus = ProviderHealthStatus.INACTIVE,
    val groqErrorReason: String = "",
    val groqAuthOrBillingAlert: String = "",
    val groqRateLimits: GroqRateLimitSnapshot = GroqRateLimitSnapshot(),
    val groqDailyRequests: Int = 0,
    val groqDailyTokens: Int = 0,
    val groqMonthlyRequests: Int = 0,
    val groqMonthlyTokens: Int = 0,
    val elevenLabsConfigured: Boolean = false,
    val elevenLabsEnabled: Boolean = false,
    val selectedVoiceId: String = "",
    val selectedVoiceName: String = "",
    val selectedVoiceLanguage: String = "bn",
    val elevenLabsStatus: ProviderHealthStatus = ProviderHealthStatus.INACTIVE,
    val elevenLabsErrorReason: String = "",
    val elevenLabsAuthOrBillingAlert: String = "",
    val elevenLabsSubscription: ElevenLabsSubscriptionSnapshot? = null,
    val elevenLabsDailyChars: Int = 0,
    val elevenLabsMonthlyChars: Int = 0,
    val proxyUrlConfigured: Boolean = false,
    val lastUpdatedEpochMs: Long = 0L
)

data class ProviderConnectionTestResult(
    val success: Boolean,
    val statusCode: Int,
    val message: String,
    val detail: String = ""
)

data class ChatTurnMessage(
    val role: String,
    val text: String
)

/**
 * Unified runtime for Groq (STT Whisper + Fast LLM Chat + Vision + Tool Calling) and
 * ElevenLabs (Voice Library, Preview, Global Voice Sync, TTS Audio + Lip Sync), plus
 * Admin-only real-time API/quota/billing monitoring strictly backed by real HTTP responses.
 *
 * Security invariants:
 * - Regular user devices NEVER hold or receive raw `groqApiKey` or `elevenLabsApiKey`.
 * - Multi-device execution uses Firebase Cloud Functions Secret Manager proxy (`aiBackendProxyUrl`)
 *   authenticated by Firebase Auth ID Token + Firebase App Check Token.
 * - On the verified Admin device (`isAdminDevice == true`), Admin-only `/admin_meta/secrets` keys
 *   enable direct Admin configuration, voice loading/previewing, testing, and live monitoring.
 */
object GroqElevenLabsRuntime {

    const val DEFAULT_GROQ_MODEL = "llama-3.3-70b-versatile"
    const val DEFAULT_GROQ_VISION_MODEL = "meta-llama/llama-4-scout-17b-16e-instruct"
    const val DEFAULT_GROQ_STT_MODEL = "whisper-large-v3-turbo"
    const val DEFAULT_ELEVENLABS_TTS_MODEL = "eleven_multilingual_v2"

    val SUPPORTED_GROQ_MODELS = listOf(
        "llama-3.3-70b-versatile",
        "llama-3.1-8b-instant",
        "meta-llama/llama-4-scout-17b-16e-instruct",
        "qwen/qwen3-32b",
        "openai/gpt-oss-120b"
    )

    val SUPPORTED_VOICE_LANGUAGES = listOf(
        "bn" to "বাংলা",
        "en" to "English",
        "hi" to "हिन्दी",
        "ur" to "اردو"
    )

    private const val GROQ_API_BASE = "https://api.groq.com/openai/v1"
    private const val ELEVEN_API_BASE = "https://api.elevenlabs.io/v1"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(55, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    // Volatile runtime state — API keys ONLY populated on verified Admin device
    @Volatile private var adminGroqKey: String = ""
    @Volatile private var adminElevenLabsKey: String = ""
    @Volatile private var isCurrentDeviceAdmin: Boolean = false

    @Volatile private var globalGroqEnabled: Boolean = false
    @Volatile private var globalGroqModel: String = DEFAULT_GROQ_MODEL
    @Volatile private var globalElevenEnabled: Boolean = false
    @Volatile private var globalElevenVoiceId: String = ""
    @Volatile private var globalElevenVoiceName: String = ""
    @Volatile private var globalElevenPreviewUrl: String = ""
    @Volatile private var globalVoiceLanguage: String = "bn"
    @Volatile private var backendProxyUrl: String = ""

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var adminTelemetrySyncCallback: ((LiveAiMonitoringSnapshot) -> Unit)? = null

    private val _monitoring = MutableStateFlow(LiveAiMonitoringSnapshot())
    val monitoring: StateFlow<LiveAiMonitoringSnapshot> = _monitoring.asStateFlow()

    fun initPrefs(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            loadCountersFromPrefs()
        }
    }

    fun setAdminTelemetrySyncCallback(callback: ((LiveAiMonitoringSnapshot) -> Unit)?) {
        adminTelemetrySyncCallback = callback
    }

    /**
     * Updates non-secret global voice & model selection synced across ALL devices via `/app_config/access`.
     */
    fun updateGlobalNonSecretConfig(
        groqEnabled: Boolean,
        groqModel: String,
        elevenLabsEnabled: Boolean,
        voiceId: String,
        voiceName: String,
        voicePreviewUrl: String,
        voiceLanguage: String,
        proxyUrl: String
    ) {
        globalGroqEnabled = groqEnabled
        globalGroqModel = normalizeGroqModel(groqModel)
        globalElevenEnabled = elevenLabsEnabled
        globalElevenVoiceId = voiceId.trim()
        globalElevenVoiceName = voiceName.trim()
        globalElevenPreviewUrl = voicePreviewUrl.trim()
        globalVoiceLanguage = voiceLanguage.trim().ifBlank { "bn" }
        backendProxyUrl = proxyUrl.trim().trimEnd('/')

        updateMonitoring { cur ->
            val gConfigured = isGroqConfigured()
            val eConfigured = isElevenLabsConfigured()
            cur.copy(
                groqConfigured = gConfigured,
                groqEnabled = globalGroqEnabled,
                groqModel = globalGroqModel,
                groqStatus = if (!globalGroqEnabled || !gConfigured) ProviderHealthStatus.INACTIVE else cur.groqStatus,
                elevenLabsConfigured = eConfigured,
                elevenLabsEnabled = globalElevenEnabled,
                selectedVoiceId = globalElevenVoiceId,
                selectedVoiceName = globalElevenVoiceName,
                selectedVoiceLanguage = globalVoiceLanguage,
                elevenLabsStatus = if (!globalElevenEnabled || !eConfigured) ProviderHealthStatus.INACTIVE else cur.elevenLabsStatus,
                proxyUrlConfigured = backendProxyUrl.isNotBlank()
            )
        }
    }

    /**
     * Sets raw provider secrets strictly when [isAdmin] is verified true.
     * Immediately scrubs keys from memory whenever [isAdmin] becomes false (e.g. sign-out or regular user).
     */
    fun updateAdminSecrets(
        isAdmin: Boolean,
        groqKey: String,
        elevenLabsKey: String
    ) {
        isCurrentDeviceAdmin = isAdmin
        if (isAdmin) {
            adminGroqKey = groqKey.trim()
            adminElevenLabsKey = elevenLabsKey.trim()
        } else {
            adminGroqKey = ""
            adminElevenLabsKey = ""
        }
        updateMonitoring { cur ->
            cur.copy(
                groqConfigured = isGroqConfigured(),
                elevenLabsConfigured = isElevenLabsConfigured()
            )
        }
    }

    fun clearAllAdminSecrets() {
        isCurrentDeviceAdmin = false
        adminGroqKey = ""
        adminElevenLabsKey = ""
        updateMonitoring { cur ->
            cur.copy(
                groqConfigured = isGroqConfigured(),
                elevenLabsConfigured = isElevenLabsConfigured()
            )
        }
    }

    fun normalizeGroqModel(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        return clean.ifBlank { DEFAULT_GROQ_MODEL }
    }

    fun isGroqConfigured(): Boolean =
        backendProxyUrl.isNotBlank() || (isCurrentDeviceAdmin && adminGroqKey.isNotBlank())

    fun isElevenLabsConfigured(): Boolean =
        backendProxyUrl.isNotBlank() || (isCurrentDeviceAdmin && adminElevenLabsKey.isNotBlank())

    fun isGroqActive(): Boolean = globalGroqEnabled && isGroqConfigured()

    fun isElevenLabsActive(): Boolean =
        globalElevenEnabled && isElevenLabsConfigured() && globalElevenVoiceId.isNotBlank()

    fun isVoiceOrChatActive(): Boolean = isGroqActive() || isElevenLabsActive()

    fun getSelectedVoiceId(): String = globalElevenVoiceId
    fun getSelectedVoiceLanguage(): String = globalVoiceLanguage
    fun getSelectedGroqModel(): String = globalGroqModel
    fun getBackendProxyUrl(): String = backendProxyUrl

    fun sanitizeErrorMessage(raw: String?): String {
        val msg = raw.orEmpty()
            .replace(Regex("gsk_[A-Za-z0-9_-]{6,}"), "[KEY_HIDDEN]")
            .replace(Regex("sk_[A-Za-z0-9_-]{6,}"), "[KEY_HIDDEN]")
            .replace(Regex("AIza[A-Za-z0-9_-]{12,}"), "[KEY_HIDDEN]")
            .replace(Regex("xi-api-key[:=\\s]+[A-Za-z0-9_-]+", RegexOption.IGNORE_CASE), "xi-api-key:[KEY_HIDDEN]")
            .replace(Regex("Bearer\\s+[A-Za-z0-9_.-]+", RegexOption.IGNORE_CASE), "Bearer [HIDDEN]")
            .trim()
        return if (msg.length > 260) "${msg.take(260)}…" else msg
    }

    // ==================== CONNECTION TESTS ====================

    suspend fun testGroqConnection(overrideKey: String? = null): ProviderConnectionTestResult =
        withContext(Dispatchers.IO) {
            val useProxy = backendProxyUrl.isNotBlank() && overrideKey == null
            val keyToUse = overrideKey?.trim()?.takeIf { it.isNotBlank() } ?: adminGroqKey
            if (!useProxy && keyToUse.isBlank()) {
                return@withContext ProviderConnectionTestResult(
                    success = false,
                    statusCode = 0,
                    message = "Groq API Key পাওয়া যায়নি।"
                )
            }

            try {
                val request = if (useProxy) {
                    buildProxyGetRequest("$backendProxyUrl/admin/monitoring")
                } else {
                    Request.Builder()
                        .url("$GROQ_API_BASE/models")
                        .header("Authorization", "Bearer $keyToUse")
                        .get()
                        .build()
                }

                client.newCall(request).execute().use { res ->
                    val code = res.code
                    val bodyStr = res.body?.string().orEmpty()
                    if (useProxy) {
                        val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                        val groqObj = root?.get("groq")?.jsonObject
                        val gOk = groqObj?.get("ok")?.jsonPrimitive?.booleanOrNull == true
                        val gCode = groqObj?.get("statusCode")?.jsonPrimitive?.intOrNull ?: code
                        val gErr = groqObj?.get("error")?.jsonPrimitive?.content.orEmpty()
                        val rlObj = groqObj?.get("rateLimits")?.jsonObject
                        applyGroqMonitoringJson(gOk, gCode, rlObj, gErr)
                        if (gOk) {
                            ProviderConnectionTestResult(true, gCode, "Groq কানেকশন সফল (Proxy)", "Secret Manager থেকে সংযুক্ত")
                        } else {
                            ProviderConnectionTestResult(false, gCode, "Groq কানেকশন ব্যর্থ ($gCode)", sanitizeErrorMessage(gErr))
                        }
                    } else {
                        val rateSnapshot = parseGroqHeaders(res.headers, code)
                        if (res.isSuccessful) {
                            val modelsCount = runCatching {
                                json.parseToJsonElement(bodyStr).jsonObject["data"]?.jsonArray?.size ?: 0
                            }.getOrDefault(0)
                            recordGroqSuccessMonitoring(rateSnapshot)
                            ProviderConnectionTestResult(
                                success = true,
                                statusCode = code,
                                message = "Groq কানেকশন সফল! ($modelsCount টি মডেল পাওয়া গেছে)"
                            )
                        } else {
                            val errDetail = parseGroqErrorMessage(bodyStr, code)
                            recordGroqFailureMonitoring(code, errDetail, rateSnapshot)
                            ProviderConnectionTestResult(false, code, "Groq কানেকশন ব্যর্থ ($code)", errDetail)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safe = sanitizeErrorMessage(e.localizedMessage ?: "Network error")
                recordGroqFailureMonitoring(0, safe, null)
                ProviderConnectionTestResult(false, 0, "Groq নেটওয়ার্ক সমস্যা", safe)
            }
        }

    suspend fun testElevenLabsConnection(overrideKey: String? = null): ProviderConnectionTestResult =
        withContext(Dispatchers.IO) {
            val useProxy = backendProxyUrl.isNotBlank() && overrideKey == null
            val keyToUse = overrideKey?.trim()?.takeIf { it.isNotBlank() } ?: adminElevenLabsKey
            if (!useProxy && keyToUse.isBlank()) {
                return@withContext ProviderConnectionTestResult(
                    success = false,
                    statusCode = 0,
                    message = "ElevenLabs API Key পাওয়া যায়নি।"
                )
            }

            try {
                val request = if (useProxy) {
                    buildProxyGetRequest("$backendProxyUrl/admin/monitoring")
                } else {
                    Request.Builder()
                        .url("$ELEVEN_API_BASE/user/subscription")
                        .header("xi-api-key", keyToUse)
                        .get()
                        .build()
                }

                client.newCall(request).execute().use { res ->
                    val code = res.code
                    val bodyStr = res.body?.string().orEmpty()
                    if (useProxy) {
                        val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                        val elObj = root?.get("elevenLabs")?.jsonObject
                        val eOk = elObj?.get("ok")?.jsonPrimitive?.booleanOrNull == true
                        val eCode = elObj?.get("statusCode")?.jsonPrimitive?.intOrNull ?: code
                        val eErr = elObj?.get("error")?.jsonPrimitive?.content.orEmpty()
                        val subObj = elObj?.get("subscription")?.jsonObject
                        val parsedSub = subObj?.let { parseElevenLabsSubscriptionObj(it) }
                        applyElevenLabsMonitoring(eOk, eCode, parsedSub, eErr)
                        if (eOk && parsedSub != null) {
                            ProviderConnectionTestResult(
                                true,
                                eCode,
                                "ElevenLabs সংযুক্ত! (${parsedSub.remainingCharacters} অক্ষর বাকি)",
                                "Tier: ${parsedSub.tier.ifBlank { "standard" }}"
                            )
                        } else {
                            ProviderConnectionTestResult(false, eCode, "ElevenLabs কানেকশন ব্যর্থ ($eCode)", sanitizeErrorMessage(eErr))
                        }
                    } else {
                        if (res.isSuccessful) {
                            val sub = runCatching {
                                parseElevenLabsSubscriptionObj(json.parseToJsonElement(bodyStr).jsonObject)
                            }.getOrNull()
                            applyElevenLabsMonitoring(true, code, sub, "")
                            val remText = sub?.let { "${it.remainingCharacters}/${it.characterLimit} বাকি" } ?: "সফল"
                            ProviderConnectionTestResult(true, code, "ElevenLabs কানেকশন সফল! ($remText)")
                        } else {
                            val errDetail = parseElevenLabsErrorMessage(bodyStr, code)
                            applyElevenLabsMonitoring(false, code, null, errDetail)
                            ProviderConnectionTestResult(false, code, "ElevenLabs কানেকশন ব্যর্থ ($code)", errDetail)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safe = sanitizeErrorMessage(e.localizedMessage ?: "Network error")
                applyElevenLabsMonitoring(false, 0, null, safe)
                ProviderConnectionTestResult(false, 0, "ElevenLabs নেটওয়ার্ক সমস্যা", safe)
            }
        }

    // ==================== ELEVENLABS VOICE LIBRARY & MONITORING ====================

    suspend fun fetchVoices(overrideKey: String? = null): Result<List<ElevenLabsVoiceItem>> =
        withContext(Dispatchers.IO) {
            val useProxy = backendProxyUrl.isNotBlank() && overrideKey == null
            val keyToUse = overrideKey?.trim()?.takeIf { it.isNotBlank() } ?: adminElevenLabsKey
            if (!useProxy && keyToUse.isBlank()) {
                return@withContext Result.failure(IllegalStateException("ElevenLabs API Key দিন।"))
            }
            try {
                val request = if (useProxy) {
                    buildProxyGetRequest("$backendProxyUrl/admin/voices")
                } else {
                    Request.Builder()
                        .url("$ELEVEN_API_BASE/voices")
                        .header("xi-api-key", keyToUse)
                        .get()
                        .build()
                }
                client.newCall(request).execute().use { res ->
                    val bodyStr = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        val err = parseElevenLabsErrorMessage(bodyStr, res.code)
                        applyElevenLabsMonitoring(false, res.code, null, err)
                        return@withContext Result.failure(IllegalStateException(err))
                    }
                    val root = json.parseToJsonElement(bodyStr).jsonObject
                    val arr = root["voices"]?.jsonArray ?: JsonArray(emptyList())
                    val items = arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val id = obj["voice_id"]?.jsonPrimitive?.content?.trim().orEmpty()
                        val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
                        if (id.isBlank() || name.isBlank()) return@mapNotNull null
                        val labels = runCatching { obj["labels"]?.jsonObject }.getOrNull()
                        ElevenLabsVoiceItem(
                            voiceId = id,
                            name = name,
                            category = obj["category"]?.jsonPrimitive?.content.orEmpty(),
                            previewUrl = obj["preview_url"]?.jsonPrimitive?.content.orEmpty(),
                            accent = labels?.get("accent")?.jsonPrimitive?.content.orEmpty(),
                            gender = labels?.get("gender")?.jsonPrimitive?.content.orEmpty(),
                            description = labels?.get("description")?.jsonPrimitive?.content.orEmpty()
                        )
                    }.filterNot {
                        it.gender.equals("male", ignoreCase = true) ||
                            it.name.lowercase().let { n ->
                                n.contains("adam") || n.contains("antoni") || n.contains("arnold") ||
                                    n.contains("bill") || n.contains("brian") || n.contains("callum") ||
                                    n.contains("charlie") || n.contains("chris") || n.contains("daniel") ||
                                    n.contains("eric") || n.contains("george") || n.contains("harry") ||
                                    n.contains("liam") || n.contains("roger") || n.contains("sam") ||
                                    n.contains("will") || n.contains("male")
                            }
                    }.sortedWith(compareBy<ElevenLabsVoiceItem> {
                        if (it.gender.equals("female", ignoreCase = true)) 0 else 1
                    }.thenBy { it.name })
                    Result.success(items)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safe = sanitizeErrorMessage(e.localizedMessage ?: "Voice library load failed")
                Result.failure(IllegalStateException(safe))
            }
        }

    suspend fun refreshAllMonitoring(
        overrideGroqKey: String? = null,
        overrideElevenKey: String? = null
    ): LiveAiMonitoringSnapshot = withContext(Dispatchers.IO) {
        if (!isCurrentDeviceAdmin) return@withContext _monitoring.value
        val useProxy = backendProxyUrl.isNotBlank() && overrideGroqKey == null && overrideElevenKey == null
        if (useProxy) {
            runCatching {
                val request = buildProxyGetRequest("$backendProxyUrl/admin/monitoring")
                client.newCall(request).execute().use { res ->
                    val bodyStr = res.body?.string().orEmpty()
                    val root = json.parseToJsonElement(bodyStr).jsonObject
                    val groqObj = root["groq"]?.jsonObject
                    if (groqObj != null) {
                        val ok = groqObj["ok"]?.jsonPrimitive?.booleanOrNull == true
                        val code = groqObj["statusCode"]?.jsonPrimitive?.intOrNull ?: res.code
                        val err = groqObj["error"]?.jsonPrimitive?.content.orEmpty()
                        applyGroqMonitoringJson(ok, code, groqObj["rateLimits"]?.jsonObject, err)
                    }
                    val elObj = root["elevenLabs"]?.jsonObject
                    if (elObj != null) {
                        val ok = elObj["ok"]?.jsonPrimitive?.booleanOrNull == true
                        val code = elObj["statusCode"]?.jsonPrimitive?.intOrNull ?: res.code
                        val err = elObj["error"]?.jsonPrimitive?.content.orEmpty()
                        val sub = elObj["subscription"]?.jsonObject?.let(::parseElevenLabsSubscriptionObj)
                        applyElevenLabsMonitoring(ok, code, sub, err)
                    }
                }
            }
            return@withContext _monitoring.value
        }

        val gKey = overrideGroqKey?.trim()?.takeIf { it.isNotBlank() } ?: adminGroqKey
        if (gKey.isNotBlank()) {
            testGroqConnection(gKey)
        }
        val eKey = overrideElevenKey?.trim()?.takeIf { it.isNotBlank() } ?: adminElevenLabsKey
        if (eKey.isNotBlank()) {
            testElevenLabsConnection(eKey)
        }
        _monitoring.value
    }

    // ==================== VOICE PREVIEW & ELEVENLABS TTS ====================

    suspend fun playVoicePreview(
        context: Context,
        voice: ElevenLabsVoiceItem,
        overrideKey: String? = null,
        onComplete: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        stopPlayback()
        try {
            if (voice.previewUrl.isNotBlank()) {
                val req = Request.Builder().url(voice.previewUrl).get().build()
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        val bytes = res.body?.bytes()
                        if (bytes != null && bytes.size > 128) {
                            val file = File(context.cacheDir, "el_preview_${voice.voiceId}.mp3")
                            file.writeBytes(bytes)
                            GroqAudioDecoder.playPreviewFile(file, onComplete, onError)
                            return@withContext
                        }
                    }
                }
            }
            // Fallback: synthesize short sample directly via ElevenLabs TTS
            val sampleText = "হ্যালো! আমি বৃষ্টি, আপনার নির্বাচিত ভয়েসে কথা বলছি।"
            val res = synthesizeSpeechAudioBytes(
                text = sampleText,
                voiceIdOverride = voice.voiceId,
                overrideKey = overrideKey
            )
            val audio = res.getOrElse { err ->
                onError(sanitizeErrorMessage(err.localizedMessage ?: "প্রিভিউ শোনা যায়নি"))
                return@withContext
            }
            val file = File(context.cacheDir, "el_preview_${voice.voiceId}.mp3")
            file.writeBytes(audio)
            GroqAudioDecoder.playPreviewFile(file, onComplete, onError)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onError(sanitizeErrorMessage(e.localizedMessage ?: "প্রিভিউ সমস্যা"))
        }
    }

    suspend fun synthesizeSpeechAudioBytes(
        text: String,
        voiceIdOverride: String? = null,
        overrideKey: String? = null
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return@withContext Result.failure(IllegalArgumentException("খালি লেখা"))
        val voiceId = (voiceIdOverride ?: globalElevenVoiceId).trim()
        if (voiceId.isBlank()) return@withContext Result.failure(IllegalStateException("কোনো ElevenLabs Voice নির্বাচন করা নেই"))

        val useProxy = backendProxyUrl.isNotBlank() && overrideKey == null
        val directKey = overrideKey?.trim()?.takeIf { it.isNotBlank() } ?: adminElevenLabsKey
        if (!useProxy && directKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API Key পাওয়া যায়নি"))
        }

        val payloadJson = buildJsonObject {
            put("text", JsonPrimitive(cleanText))
            put("model_id", JsonPrimitive(DEFAULT_ELEVENLABS_TTS_MODEL))
            put(
                "voice_settings",
                buildJsonObject {
                    put("stability", JsonPrimitive(0.45))
                    put("similarity_boost", JsonPrimitive(0.80))
                    put("style", JsonPrimitive(0.35))
                    put("use_speaker_boost", JsonPrimitive(true))
                }
            )
            if (useProxy) {
                put("voiceId", JsonPrimitive(voiceId))
                put("output_format", JsonPrimitive("mp3_44100_128"))
            }
        }

        try {
            val req = if (useProxy) {
                buildProxyPostRequest("$backendProxyUrl/ai/elevenlabs-tts", payloadJson.toString())
            } else {
                val encodedVoice = URLEncoder.encode(voiceId, "UTF-8")
                Request.Builder()
                    .url("$ELEVEN_API_BASE/text-to-speech/$encodedVoice?output_format=mp3_44100_128")
                    .header("xi-api-key", directKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "audio/mpeg")
                    .post(payloadJson.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            }

            client.newCall(req).execute().use { res ->
                val code = res.code
                if (!res.isSuccessful) {
                    val errBody = res.body?.string().orEmpty()
                    val errReason = parseElevenLabsErrorMessage(errBody, code)
                    applyElevenLabsMonitoring(false, code, null, errReason)
                    return@withContext Result.failure(IllegalStateException(errReason))
                }
                val bytes = res.body?.bytes() ?: ByteArray(0)
                if (bytes.size < 64) {
                    return@withContext Result.failure(IllegalStateException("অডিও ডাটা খালি"))
                }
                val charCost = res.header("character-cost")?.toIntOrNull() ?: cleanText.length
                incrementElevenLabsChars(charCost, code)
                Result.success(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safe = sanitizeErrorMessage(e.localizedMessage ?: "ElevenLabs TTS error")
            applyElevenLabsMonitoring(false, 0, null, safe)
            Result.failure(IllegalStateException(safe))
        }
    }

    suspend fun speakWithElevenLabs(
        context: Context,
        text: String,
        onLevel: (Float) -> Unit = {}
    ): Boolean {
        if (!isElevenLabsActive()) return false
        val bytes = synthesizeSpeechAudioBytes(text).getOrNull() ?: return false
        return GroqAudioDecoder.playEncodedAudioWithLevels(
            context = context,
            audioBytes = bytes,
            fileExtension = "mp3",
            onLevel = onLevel
        )
    }

    fun stopPlayback() {
        GroqAudioDecoder.stopPlayback()
    }

    // ==================== GROQ STT WHISPER ====================

    suspend fun transcribeAudioWav(
        wavBytes: ByteArray,
        languageHint: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isGroqActive()) return@withContext Result.failure(IllegalStateException("Groq সক্রিয় নয়"))
        if (wavBytes.size < 256) return@withContext Result.failure(IllegalArgumentException("অডিও ছোট"))

        val useProxy = backendProxyUrl.isNotBlank()
        val lang = (languageHint ?: globalVoiceLanguage).trim().ifBlank { "bn" }
        val promptHint = if (lang == "bn") "বৃষ্টি, আমি বাংলায় কথা বলছি।" else ""

        try {
            val req = if (useProxy) {
                val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
                val bodyJson = buildJsonObject {
                    put("audioBase64", JsonPrimitive(b64))
                    put("model", JsonPrimitive(DEFAULT_GROQ_STT_MODEL))
                    put("language", JsonPrimitive(lang))
                    put("prompt", JsonPrimitive(promptHint))
                }
                buildProxyPostRequest("$backendProxyUrl/ai/groq-transcribe", bodyJson.toString())
            } else {
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        "speech.wav",
                        wavBytes.toRequestBody("audio/wav".toMediaType())
                    )
                    .addFormDataPart("model", DEFAULT_GROQ_STT_MODEL)
                    .addFormDataPart("language", lang)
                    .apply {
                        if (promptHint.isNotBlank()) addFormDataPart("prompt", promptHint)
                    }
                    .build()
                Request.Builder()
                    .url("$GROQ_API_BASE/audio/transcriptions")
                    .header("Authorization", "Bearer $adminGroqKey")
                    .post(multipart)
                    .build()
            }

            client.newCall(req).execute().use { res ->
                val code = res.code
                val bodyStr = res.body?.string().orEmpty()
                val rl = parseGroqHeaders(res.headers, code)
                if (!res.isSuccessful) {
                    val err = parseGroqErrorMessage(bodyStr, code)
                    recordGroqFailureMonitoring(code, err, rl)
                    return@withContext Result.failure(IllegalStateException(err))
                }
                recordGroqUsageAndSuccess(tokensUsed = 0, rateSnapshot = rl)
                val transcript = runCatching {
                    json.parseToJsonElement(bodyStr).jsonObject["text"]?.jsonPrimitive?.content.orEmpty()
                }.getOrDefault("").trim()
                Result.success(transcript)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safe = sanitizeErrorMessage(e.localizedMessage ?: "Whisper STT error")
            recordGroqFailureMonitoring(0, safe, null)
            Result.failure(IllegalStateException(safe))
        }
    }

    // ==================== GROQ CHAT COMPLETIONS WITH TOOLS ====================

    suspend fun generateChatWithTools(
        systemInstruction: String,
        historyMessages: List<ChatTurnMessage>,
        userPromptText: String,
        attachedImagesBase64: List<String> = emptyList(),
        toolsJson: JsonArray = BrstiTools.buildAllOpenAiToolsJson(),
        deviceActionExecutor: DeviceActionExecutor? = null,
        temperature: Float = 0.72f,
        maxTokens: Int = 700
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isGroqActive()) {
            return@withContext Result.failure(IllegalStateException("Groq সক্রিয় নয়"))
        }

        val effectiveModel = if (attachedImagesBase64.isNotEmpty() &&
            !globalGroqModel.contains("llama-4", ignoreCase = true)
        ) {
            DEFAULT_GROQ_VISION_MODEL
        } else {
            globalGroqModel
        }

        val conversation = mutableListOf<JsonObject>()
        conversation.add(
            buildJsonObject {
                put("role", JsonPrimitive("system"))
                put("content", JsonPrimitive(systemInstruction))
            }
        )
        historyMessages.takeLast(14).forEach { msg ->
            if (msg.text.isNotBlank()) {
                val r = if (msg.role.equals("user", ignoreCase = true)) "user" else "assistant"
                conversation.add(
                    buildJsonObject {
                        put("role", JsonPrimitive(r))
                        put("content", JsonPrimitive(msg.text))
                    }
                )
            }
        }

        if (attachedImagesBase64.isEmpty()) {
            conversation.add(
                buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", JsonPrimitive(userPromptText))
                }
            )
        } else {
            val partsArr = buildJsonArray {
                add(
                    buildJsonObject {
                        put("type", JsonPrimitive("text"))
                        put("text", JsonPrimitive(userPromptText))
                    }
                )
                attachedImagesBase64.take(4).forEach { b64 ->
                    add(
                        buildJsonObject {
                            put("type", JsonPrimitive("image_url"))
                            put(
                                "image_url",
                                buildJsonObject {
                                    put("url", JsonPrimitive("data:image/jpeg;base64,$b64"))
                                }
                            )
                        }
                    )
                }
            }
            conversation.add(
                buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", partsArr)
                }
            )
        }

        var rounds = 0
        while (rounds < 4) {
            rounds++
            val requestBody = buildJsonObject {
                put("model", JsonPrimitive(effectiveModel))
                put("messages", JsonArray(conversation))
                if (toolsJson.isNotEmpty()) {
                    put("tools", toolsJson)
                    put("tool_choice", JsonPrimitive("auto"))
                }
                put("temperature", JsonPrimitive(temperature.toDouble()))
                put("max_tokens", JsonPrimitive(maxTokens))
            }

            val resp = executeGroqChatHttp(requestBody.toString())
            if (resp.isFailure) {
                return@withContext Result.failure(resp.exceptionOrNull()!!)
            }

            val root = resp.getOrThrow()
            val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?: return@withContext Result.failure(IllegalStateException("Groq থেকে উত্তর পাওয়া যায়নি"))
            val message = choice["message"]?.jsonObject
                ?: return@withContext Result.failure(IllegalStateException("Groq মেসেজ খালি"))

            val toolCalls = runCatching { message["tool_calls"]?.jsonArray }.getOrNull().orEmpty()
            val textReply = runCatching { message["content"]?.jsonPrimitive?.content }.getOrNull().orEmpty().trim()

            if (toolCalls.isEmpty() || deviceActionExecutor == null) {
                if (textReply.isNotBlank()) return@withContext Result.success(textReply)
                return@withContext Result.failure(IllegalStateException("Groq খালি উত্তর দিয়েছে"))
            }

            // Append assistant message with tool_calls
            conversation.add(message)

            for (callEl in toolCalls) {
                val callObj = callEl.jsonObject
                val callId = callObj["id"]?.jsonPrimitive?.content.orEmpty().ifBlank { "call_${rounds}" }
                val fnObj = callObj["function"]?.jsonObject ?: continue
                val fnName = fnObj["name"]?.jsonPrimitive?.content.orEmpty()
                val argsRaw = fnObj["arguments"]?.jsonPrimitive?.content.orEmpty()
                val argsMap: Map<String, kotlinx.serialization.json.JsonElement> = runCatching {
                    json.parseToJsonElement(argsRaw).jsonObject
                }.getOrDefault(emptyMap())

                val toolOutcome = runCatching {
                    deviceActionExecutor.execute(fnName, argsMap)
                }.getOrElse { err ->
                    buildJsonObject { put("error", JsonPrimitive(err.localizedMessage ?: "Tool error")) }
                }

                conversation.add(
                    buildJsonObject {
                        put("role", JsonPrimitive("tool"))
                        put("tool_call_id", JsonPrimitive(callId))
                        put("content", JsonPrimitive(toolOutcome.toString()))
                    }
                )
            }
        }
        Result.failure(IllegalStateException("Groq টুল কল সীমা অতিক্রম করেছে"))
    }

    fun encodeBitmapToJpegBase64(bitmap: Bitmap, quality: Int = 82): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(45, 95), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    // ==================== INTERNAL HTTP & MONITORING ====================

    private suspend fun executeGroqChatHttp(bodyJson: String): Result<JsonObject> {
        val useProxy = backendProxyUrl.isNotBlank()
        if (!useProxy && adminGroqKey.isBlank()) {
            return Result.failure(IllegalStateException("Groq API Key সেট করা নেই"))
        }
        return try {
            val req = if (useProxy) {
                buildProxyPostRequest("$backendProxyUrl/ai/groq-chat", bodyJson)
            } else {
                Request.Builder()
                    .url("$GROQ_API_BASE/chat/completions")
                    .header("Authorization", "Bearer $adminGroqKey")
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toRequestBody("application/json".toMediaType()))
                    .build()
            }

            client.newCall(req).execute().use { res ->
                val code = res.code
                val rawBody = res.body?.string().orEmpty()
                val rl = parseGroqHeaders(res.headers, code)
                if (!res.isSuccessful) {
                    val errReason = parseGroqErrorMessage(rawBody, code)
                    recordGroqFailureMonitoring(code, errReason, rl)
                    return Result.failure(IllegalStateException(errReason))
                }
                val parsed = json.parseToJsonElement(rawBody).jsonObject
                val tokens = parsed["usage"]?.jsonObject?.get("total_tokens")?.jsonPrimitive?.intOrNull ?: 0
                recordGroqUsageAndSuccess(tokensUsed = tokens, rateSnapshot = rl)
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safe = sanitizeErrorMessage(e.localizedMessage ?: "Groq network error")
            recordGroqFailureMonitoring(0, safe, null)
            Result.failure(IllegalStateException(safe))
        }
    }

    private suspend fun buildProxyGetRequest(url: String): Request {
        val (idToken, appCheckToken) = fetchFirebaseSecurityHeaders()
        return Request.Builder()
            .url(url)
            .apply {
                if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken")
                if (appCheckToken.isNotBlank()) header("X-Firebase-AppCheck", appCheckToken)
            }
            .get()
            .build()
    }

    private suspend fun buildProxyPostRequest(url: String, jsonBody: String): Request {
        val (idToken, appCheckToken) = fetchFirebaseSecurityHeaders()
        return Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .apply {
                if (idToken.isNotBlank()) header("Authorization", "Bearer $idToken")
                if (appCheckToken.isNotBlank()) header("X-Firebase-AppCheck", appCheckToken)
            }
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    private suspend fun fetchFirebaseSecurityHeaders(): Pair<String, String> {
        val user = FirebaseAuth.getInstance().currentUser
        val idToken = if (user != null) {
            runCatching { user.getIdToken(false).await().token.orEmpty() }.getOrDefault("")
        } else {
            ""
        }
        val appCheckToken = runCatching {
            FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
        }.getOrDefault("")
        return idToken to appCheckToken
    }

    internal fun parseGroqHeaders(headers: okhttp3.Headers, statusCode: Int): GroqRateLimitSnapshot {
        val limitReq = headers["x-ratelimit-limit-requests"]?.trim()?.toIntOrNull()
        val remReq = headers["x-ratelimit-remaining-requests"]?.trim()?.toIntOrNull()
        val resetReq = headers["x-ratelimit-reset-requests"]?.trim().orEmpty()
        val limitTok = headers["x-ratelimit-limit-tokens"]?.trim()?.toIntOrNull()
        val remTok = headers["x-ratelimit-remaining-tokens"]?.trim()?.toIntOrNull()
        val resetTok = headers["x-ratelimit-reset-tokens"]?.trim().orEmpty()
        val retryAfter = headers["retry-after"]?.trim()?.toLongOrNull()

        val estimatedWaitMs = max(
            (retryAfter ?: 0L) * 1000L,
            max(parseDurationTextToMs(resetReq), parseDurationTextToMs(resetTok))
        )
        val estimatedEpoch = if (estimatedWaitMs > 0L) System.currentTimeMillis() + estimatedWaitMs else null

        return GroqRateLimitSnapshot(
            limitRequests = limitReq,
            remainingRequests = remReq,
            resetRequestsRaw = resetReq,
            limitTokens = limitTok,
            remainingTokens = remTok,
            resetTokensRaw = resetTok,
            retryAfterSeconds = retryAfter,
            estimatedResetAtEpochMs = estimatedEpoch,
            lastHttpStatus = statusCode
        )
    }

    internal fun parseDurationTextToMs(raw: String): Long {
        val clean = raw.trim()
        if (clean.isEmpty()) return 0L
        var totalMs = 0L
        val regex = Regex("(\\d+(?:\\.\\d+)?)(ms|h|m|s)")
        val matches = regex.findAll(clean).toList()
        if (matches.isEmpty()) {
            return (clean.toDoubleOrNull()?.times(1000.0))?.toLong() ?: 0L
        }
        for (m in matches) {
            val num = m.groupValues[1].toDoubleOrNull() ?: 0.0
            totalMs += when (m.groupValues[2]) {
                "h" -> (num * 3_600_000.0).toLong()
                "m" -> (num * 60_000.0).toLong()
                "s" -> (num * 1000.0).toLong()
                "ms" -> num.toLong()
                else -> 0L
            }
        }
        return totalMs
    }

    internal fun parseGroqErrorMessage(rawBody: String, statusCode: Int): String {
        val parsedMsg = runCatching {
            json.parseToJsonElement(rawBody).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        }.getOrNull()?.trim().orEmpty()
        val prefix = when (statusCode) {
            401 -> "Authentication ব্যর্থ (Invalid Groq Key)"
            402, 403 -> "Billing / Account অনুমোদন সমস্যা ($statusCode)"
            429 -> "Rate Limit / Quota শেষ (429)"
            in 500..599 -> "Groq সার্ভার সমস্যা ($statusCode)"
            else -> "HTTP $statusCode"
        }
        return sanitizeErrorMessage(if (parsedMsg.isNotBlank()) "$prefix: $parsedMsg" else prefix)
    }

    internal fun parseElevenLabsErrorMessage(rawBody: String, statusCode: Int): String {
        val parsedDetail = runCatching {
            val obj = json.parseToJsonElement(rawBody).jsonObject
            val detail = obj["detail"]
            when {
                detail is JsonObject -> detail["message"]?.jsonPrimitive?.content
                detail is JsonPrimitive -> detail.content
                else -> obj["error"]?.jsonPrimitive?.content
            }
        }.getOrNull()?.trim().orEmpty()
        val prefix = when (statusCode) {
            401 -> "Authentication ব্যর্থ (Invalid ElevenLabs Key)"
            402 -> "Credits শেষ / Billing প্রয়োজন (402)"
            403 -> "অনুমতি সীমিত বা Subscription সমস্যা (403)"
            429 -> "ElevenLabs Rate Limit (429)"
            in 500..599 -> "ElevenLabs সার্ভার সমস্যা ($statusCode)"
            else -> "HTTP $statusCode"
        }
        return sanitizeErrorMessage(if (parsedDetail.isNotBlank()) "$prefix: $parsedDetail" else prefix)
    }

    internal fun parseElevenLabsSubscriptionObj(obj: JsonObject): ElevenLabsSubscriptionSnapshot {
        return ElevenLabsSubscriptionSnapshot(
            tier = obj["tier"]?.jsonPrimitive?.content.orEmpty(),
            status = obj["status"]?.jsonPrimitive?.content.orEmpty(),
            characterCount = obj["character_count"]?.jsonPrimitive?.intOrNull ?: 0,
            characterLimit = obj["character_limit"]?.jsonPrimitive?.intOrNull ?: 0,
            nextResetUnixSeconds = obj["next_character_count_reset_unix"]?.jsonPrimitive?.longOrNull
        )
    }

    private fun recordGroqSuccessMonitoring(rateSnapshot: GroqRateLimitSnapshot) {
        updateMonitoring { cur ->
            val mergedRl = mergeRateLimits(cur.groqRateLimits, rateSnapshot)
            cur.copy(
                groqConfigured = isGroqConfigured(),
                groqEnabled = globalGroqEnabled,
                groqModel = globalGroqModel,
                groqStatus = if (globalGroqEnabled) ProviderHealthStatus.CONNECTED else ProviderHealthStatus.INACTIVE,
                groqErrorReason = "",
                groqAuthOrBillingAlert = "",
                groqRateLimits = mergedRl,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
    }

    private fun recordGroqUsageAndSuccess(tokensUsed: Int, rateSnapshot: GroqRateLimitSnapshot) {
        rolloverCountersIfNeeded()
        val sp = prefs
        val dReq = (sp?.getInt("groq_daily_requests", 0) ?: _monitoring.value.groqDailyRequests) + 1
        val dTok = (sp?.getInt("groq_daily_tokens", 0) ?: _monitoring.value.groqDailyTokens) + tokensUsed.coerceAtLeast(0)
        val mReq = (sp?.getInt("groq_monthly_requests", 0) ?: _monitoring.value.groqMonthlyRequests) + 1
        val mTok = (sp?.getInt("groq_monthly_tokens", 0) ?: _monitoring.value.groqMonthlyTokens) + tokensUsed.coerceAtLeast(0)
        sp?.edit()
            ?.putInt("groq_daily_requests", dReq)
            ?.putInt("groq_daily_tokens", dTok)
            ?.putInt("groq_monthly_requests", mReq)
            ?.putInt("groq_monthly_tokens", mTok)
            ?.apply()

        updateMonitoring { cur ->
            val mergedRl = mergeRateLimits(cur.groqRateLimits, rateSnapshot)
            cur.copy(
                groqConfigured = isGroqConfigured(),
                groqEnabled = globalGroqEnabled,
                groqModel = globalGroqModel,
                groqStatus = ProviderHealthStatus.CONNECTED,
                groqErrorReason = "",
                groqAuthOrBillingAlert = "",
                groqRateLimits = mergedRl,
                groqDailyRequests = dReq,
                groqDailyTokens = dTok,
                groqMonthlyRequests = mReq,
                groqMonthlyTokens = mTok,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
        notifyTelemetrySync()
    }

    private fun recordGroqFailureMonitoring(
        statusCode: Int,
        reason: String,
        rateSnapshot: GroqRateLimitSnapshot?
    ) {
        val status = when (statusCode) {
            429 -> ProviderHealthStatus.RATE_LIMITED
            402 -> ProviderHealthStatus.QUOTA_EXCEEDED
            else -> ProviderHealthStatus.ERROR
        }
        val billingAlert = when (statusCode) {
            401 -> "Groq API Key অবৈধ বা বাতিল হয়েছে (401)।"
            402, 403 -> "Groq অ্যাকাউন্ট বিলিং বা অ্যাক্সেস সীমা পরীক্ষা করুন ($statusCode)।"
            429 -> "Groq Rate Limit অতিক্রম করেছে; রিসেট সময় পর্যন্ত অপেক্ষা করুন।"
            else -> ""
        }
        updateMonitoring { cur ->
            val mergedRl = if (rateSnapshot != null) mergeRateLimits(cur.groqRateLimits, rateSnapshot) else cur.groqRateLimits
            cur.copy(
                groqConfigured = isGroqConfigured(),
                groqStatus = status,
                groqErrorReason = sanitizeErrorMessage(reason),
                groqAuthOrBillingAlert = billingAlert,
                groqRateLimits = mergedRl,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
        notifyTelemetrySync()
    }

    private fun applyGroqMonitoringJson(
        ok: Boolean,
        statusCode: Int,
        rlObj: JsonObject?,
        errReason: String
    ) {
        val rl = if (rlObj != null) {
            val resetReq = rlObj["resetRequests"]?.jsonPrimitive?.content.orEmpty()
            val resetTok = rlObj["resetTokens"]?.jsonPrimitive?.content.orEmpty()
            val retryAfter = rlObj["retryAfter"]?.jsonPrimitive?.content?.toLongOrNull()
            val waitMs = max((retryAfter ?: 0L) * 1000L, max(parseDurationTextToMs(resetReq), parseDurationTextToMs(resetTok)))
            GroqRateLimitSnapshot(
                limitRequests = rlObj["limitRequests"]?.jsonPrimitive?.content?.toIntOrNull(),
                remainingRequests = rlObj["remainingRequests"]?.jsonPrimitive?.content?.toIntOrNull(),
                resetRequestsRaw = resetReq,
                limitTokens = rlObj["limitTokens"]?.jsonPrimitive?.content?.toIntOrNull(),
                remainingTokens = rlObj["remainingTokens"]?.jsonPrimitive?.content?.toIntOrNull(),
                resetTokensRaw = resetTok,
                retryAfterSeconds = retryAfter,
                estimatedResetAtEpochMs = if (waitMs > 0L) System.currentTimeMillis() + waitMs else null,
                lastHttpStatus = statusCode
            )
        } else {
            GroqRateLimitSnapshot(lastHttpStatus = statusCode)
        }
        if (ok) {
            recordGroqSuccessMonitoring(rl)
        } else {
            recordGroqFailureMonitoring(statusCode, errReason, rl)
        }
    }

    private fun incrementElevenLabsChars(chars: Int, statusCode: Int) {
        rolloverCountersIfNeeded()
        val sp = prefs
        val dChar = (sp?.getInt("el_daily_chars", 0) ?: _monitoring.value.elevenLabsDailyChars) + chars.coerceAtLeast(0)
        val mChar = (sp?.getInt("el_monthly_chars", 0) ?: _monitoring.value.elevenLabsMonthlyChars) + chars.coerceAtLeast(0)
        sp?.edit()
            ?.putInt("el_daily_chars", dChar)
            ?.putInt("el_monthly_chars", mChar)
            ?.apply()

        updateMonitoring { cur ->
            val updatedSub = cur.elevenLabsSubscription?.let { sub ->
                sub.copy(characterCount = (sub.characterCount + chars).coerceAtMost(sub.characterLimit.coerceAtLeast(sub.characterCount + chars)))
            }
            cur.copy(
                elevenLabsStatus = ProviderHealthStatus.CONNECTED,
                elevenLabsErrorReason = "",
                elevenLabsAuthOrBillingAlert = "",
                elevenLabsDailyChars = dChar,
                elevenLabsMonthlyChars = mChar,
                elevenLabsSubscription = updatedSub,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
        notifyTelemetrySync()
    }

    private fun applyElevenLabsMonitoring(
        ok: Boolean,
        statusCode: Int,
        sub: ElevenLabsSubscriptionSnapshot?,
        errReason: String
    ) {
        val status = when {
            ok && sub != null && sub.characterLimit > 0 && sub.remainingCharacters <= 0 -> ProviderHealthStatus.QUOTA_EXCEEDED
            ok -> ProviderHealthStatus.CONNECTED
            statusCode == 429 -> ProviderHealthStatus.RATE_LIMITED
            statusCode == 402 -> ProviderHealthStatus.QUOTA_EXCEEDED
            else -> ProviderHealthStatus.ERROR
        }
        val billingAlert = when {
            statusCode == 401 -> "ElevenLabs API Key অবৈধ বা মেয়াদ শেষ (401)।"
            statusCode == 402 -> "ElevenLabs ক্রেডিট শেষ বা বিলিং অ্যাকশন প্রয়োজন (402)।"
            statusCode == 403 -> "ElevenLabs প্ল্যান বা অ্যাক্সেস অনুমোদন নেই (403)।"
            sub != null && sub.characterLimit > 0 && sub.remainingCharacters <= 0 ->
                "ElevenLabs-এর মাসিক অক্ষর ক্রেডিট শেষ! রিসেট তারিখ পর্যন্ত অপেক্ষা করুন বা প্ল্যান আপগ্রেড করুন।"
            sub != null && sub.characterLimit > 0 && sub.remainingCharacters < (sub.characterLimit * 0.1f) ->
                "সতর্কতা: ElevenLabs ক্রেডিট ১০%-এর নিচে (${sub.remainingCharacters} বাকি)।"
            else -> ""
        }
        updateMonitoring { cur ->
            cur.copy(
                elevenLabsConfigured = isElevenLabsConfigured(),
                elevenLabsEnabled = globalElevenEnabled,
                selectedVoiceId = globalElevenVoiceId,
                selectedVoiceName = globalElevenVoiceName,
                selectedVoiceLanguage = globalVoiceLanguage,
                elevenLabsStatus = if (!ok || isElevenLabsConfigured()) status else ProviderHealthStatus.INACTIVE,
                elevenLabsErrorReason = if (ok) "" else sanitizeErrorMessage(errReason),
                elevenLabsAuthOrBillingAlert = billingAlert,
                elevenLabsSubscription = sub ?: cur.elevenLabsSubscription,
                lastUpdatedEpochMs = System.currentTimeMillis()
            )
        }
        notifyTelemetrySync()
    }

    private fun mergeRateLimits(old: GroqRateLimitSnapshot, newSnap: GroqRateLimitSnapshot): GroqRateLimitSnapshot {
        return GroqRateLimitSnapshot(
            limitRequests = newSnap.limitRequests ?: old.limitRequests,
            remainingRequests = newSnap.remainingRequests ?: old.remainingRequests,
            resetRequestsRaw = newSnap.resetRequestsRaw.ifBlank { old.resetRequestsRaw },
            limitTokens = newSnap.limitTokens ?: old.limitTokens,
            remainingTokens = newSnap.remainingTokens ?: old.remainingTokens,
            resetTokensRaw = newSnap.resetTokensRaw.ifBlank { old.resetTokensRaw },
            retryAfterSeconds = newSnap.retryAfterSeconds ?: old.retryAfterSeconds,
            estimatedResetAtEpochMs = newSnap.estimatedResetAtEpochMs ?: old.estimatedResetAtEpochMs,
            lastHttpStatus = if (newSnap.lastHttpStatus != 0) newSnap.lastHttpStatus else old.lastHttpStatus
        )
    }

    private fun rolloverCountersIfNeeded() {
        val sp = prefs ?: return
        val now = Date()
        val curDay = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(now)
        val curMonth = curDay.substring(0, 7)

        val savedDay = sp.getString("day_key", "").orEmpty()
        val savedMonth = sp.getString("month_key", "").orEmpty()
        val editor = sp.edit()
        var changed = false
        if (savedDay != curDay) {
            editor.putString("day_key", curDay)
                .putInt("groq_daily_requests", 0)
                .putInt("groq_daily_tokens", 0)
                .putInt("el_daily_chars", 0)
            changed = true
        }
        if (savedMonth != curMonth) {
            editor.putString("month_key", curMonth)
                .putInt("groq_monthly_requests", 0)
                .putInt("groq_monthly_tokens", 0)
                .putInt("el_monthly_chars", 0)
            changed = true
        }
        if (changed) editor.apply()
    }

    private fun loadCountersFromPrefs() {
        rolloverCountersIfNeeded()
        val sp = prefs ?: return
        updateMonitoring { cur ->
            cur.copy(
                groqDailyRequests = sp.getInt("groq_daily_requests", 0),
                groqDailyTokens = sp.getInt("groq_daily_tokens", 0),
                groqMonthlyRequests = sp.getInt("groq_monthly_requests", 0),
                groqMonthlyTokens = sp.getInt("groq_monthly_tokens", 0),
                elevenLabsDailyChars = sp.getInt("el_daily_chars", 0),
                elevenLabsMonthlyChars = sp.getInt("el_monthly_chars", 0)
            )
        }
    }

    fun mergeCloudTelemetrySnapshot(
        dayKey: String,
        monthKey: String,
        groqDailyReq: Int,
        groqDailyTok: Int,
        groqMonthlyReq: Int,
        groqMonthlyTok: Int,
        elDailyChars: Int,
        elMonthlyChars: Int
    ) {
        rolloverCountersIfNeeded()
        val sp = prefs
        val localDay = sp?.getString("day_key", "").orEmpty()
        val localMonth = sp?.getString("month_key", "").orEmpty()

        val mergedDailyReq = if (dayKey == localDay) max(_monitoring.value.groqDailyRequests, groqDailyReq) else _monitoring.value.groqDailyRequests
        val mergedDailyTok = if (dayKey == localDay) max(_monitoring.value.groqDailyTokens, groqDailyTok) else _monitoring.value.groqDailyTokens
        val mergedMonthlyReq = if (monthKey == localMonth) max(_monitoring.value.groqMonthlyRequests, groqMonthlyReq) else _monitoring.value.groqMonthlyRequests
        val mergedMonthlyTok = if (monthKey == localMonth) max(_monitoring.value.groqMonthlyTokens, groqMonthlyTok) else _monitoring.value.groqMonthlyTokens
        val mergedElDaily = if (dayKey == localDay) max(_monitoring.value.elevenLabsDailyChars, elDailyChars) else _monitoring.value.elevenLabsDailyChars
        val mergedElMonthly = if (monthKey == localMonth) max(_monitoring.value.elevenLabsMonthlyChars, elMonthlyChars) else _monitoring.value.elevenLabsMonthlyChars

        sp?.edit()
            ?.putInt("groq_daily_requests", mergedDailyReq)
            ?.putInt("groq_daily_tokens", mergedDailyTok)
            ?.putInt("groq_monthly_requests", mergedMonthlyReq)
            ?.putInt("groq_monthly_tokens", mergedMonthlyTok)
            ?.putInt("el_daily_chars", mergedElDaily)
            ?.putInt("el_monthly_chars", mergedElMonthly)
            ?.apply()

        updateMonitoring { cur ->
            cur.copy(
                groqDailyRequests = mergedDailyReq,
                groqDailyTokens = mergedDailyTok,
                groqMonthlyRequests = mergedMonthlyReq,
                groqMonthlyTokens = mergedMonthlyTok,
                elevenLabsDailyChars = mergedElDaily,
                elevenLabsMonthlyChars = mergedElMonthly
            )
        }
    }

    private fun notifyTelemetrySync() {
        if (!isCurrentDeviceAdmin) return
        runCatching { adminTelemetrySyncCallback?.invoke(_monitoring.value) }
    }

    private inline fun updateMonitoring(transform: (LiveAiMonitoringSnapshot) -> LiveAiMonitoringSnapshot) {
        _monitoring.value = transform(_monitoring.value)
    }

    fun currentDayAndMonthKeys(): Pair<String, String> {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(Date())
        return day to day.substring(0, 7)
    }
}
