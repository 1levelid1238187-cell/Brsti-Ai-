package com.example.ai

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.device.DeviceActionExecutor
import com.google.firebase.ai.type.ThinkingLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "SharedGeminiRuntime"
private const val PREFS_SHARED_KEY = "naira_shared_gemini_prefs"
private const val KEY_SHARED_API_ENABLED = "shared_gemini_key_enabled"
private const val KEY_SHARED_API_VALUE = "shared_gemini_api_key"
private const val KEY_SELECTED_MODEL = "shared_gemini_selected_model"
private const val KEY_RATE_LIMIT_RPM = "shared_gemini_rate_limit_rpm"
private const val KEY_DAILY_QUOTA_LIMIT = "shared_gemini_daily_quota_limit"
private const val KEY_DAILY_QUOTA_COUNT = "shared_gemini_daily_quota_count"
private const val KEY_DAILY_QUOTA_DATE = "shared_gemini_daily_quota_date"
private const val GEMINI_REST_BASE = "https://generativelanguage.googleapis.com/v1beta/models"

data class RestFunctionCall(
    val name: String,
    val args: Map<String, JsonElement>
)

data class RestGenerateOutcome(
    val text: String,
    val rawCandidateContent: JsonObject?,
    val functionCalls: List<RestFunctionCall>
)

data class GeminiApiTelemetry(
    val isEnabled: Boolean = false,
    val hasKeyConfigured: Boolean = false,
    val selectedModel: String = SharedGeminiRuntime.DEFAULT_CHAT_MODEL,
    val activeModel: String = SharedGeminiRuntime.DEFAULT_CHAT_MODEL,
    val rateLimitRpm: Int = SharedGeminiRuntime.DEFAULT_RATE_LIMIT_RPM,
    val rpmUsedLastMinute: Int = 0,
    val dailyQuotaLimit: Int = SharedGeminiRuntime.DEFAULT_DAILY_QUOTA,
    val requestsToday: Int = 0,
    val lastLatencyMs: Long = 0L,
    val lastTestPassed: Boolean? = null,
    val lastTestMessage: String = "",
    val lastErrorSummary: String = "",
    val lastSuccessEpochMs: Long = 0L
)

data class GeminiConnectionTestResult(
    val success: Boolean,
    val modelUsed: String,
    val latencyMs: Long,
    val message: String
)

internal class QuotaTracker(
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val dayProvider: () -> String = {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
) {
    private val minuteTimestamps = ArrayDeque<Long>()
    private var currentDay: String = dayProvider()
    private var dayCount: Int = 0

    @Synchronized
    fun restoreDaily(savedDay: String, savedCount: Int) {
        val today = dayProvider()
        if (savedDay == today) {
            currentDay = today
            dayCount = savedCount.coerceAtLeast(0)
        } else {
            currentDay = today
            dayCount = 0
        }
    }

    @Synchronized
    fun snapshot(rpmLimit: Int, dailyLimit: Int): Pair<Int, Int> {
        rollDayIfNeeded()
        pruneMinuteWindow(timeProvider())
        return minuteTimestamps.size to dayCount
    }

    @Synchronized
    fun tryAcquire(rpmLimit: Int, dailyLimit: Int): String? {
        val now = timeProvider()
        rollDayIfNeeded()
        pruneMinuteWindow(now)

        if (dayCount >= dailyLimit) {
            return "আজকের দৈনিক কোটা ($dailyLimit/${dailyLimit}) পূর্ণ হয়েছে। Admin Panel থেকে কোটা বাড়াতে পারেন।"
        }
        if (minuteTimestamps.size >= rpmLimit) {
            return "মিনিট প্রতি লিমিট ($rpmLimit RPM) অতিক্রম করেছে। অনুগ্রহ করে কয়েক সেকেন্ড পর চেষ্টা করুন।"
        }
        minuteTimestamps.addLast(now)
        dayCount += 1
        return null
    }

    @Synchronized
    fun currentDayKey(): String {
        rollDayIfNeeded()
        return currentDay
    }

    @Synchronized
    fun currentDayCount(): Int {
        rollDayIfNeeded()
        return dayCount
    }

    private fun rollDayIfNeeded() {
        val today = dayProvider()
        if (currentDay != today) {
            currentDay = today
            dayCount = 0
        }
    }

    private fun pruneMinuteWindow(now: Long) {
        val cutoff = now - 60_000L
        while (minuteTimestamps.isNotEmpty() && minuteTimestamps.first() < cutoff) {
            minuteTimestamps.removeFirst()
        }
    }
}

/**
 * Shared Admin Gemini API Key runtime & Google Generative Language REST client.
 * Supports Admin-configured global Gemini API key, model selection, RPM/daily quota limits,
 * automatic model failover across supported Gemini 3.x / 4.x models, and key redaction.
 */
object SharedGeminiRuntime {

    const val DEFAULT_CHAT_MODEL = "gemini-3.8-flash"
    const val DEFAULT_IMAGE_MODEL = "gemini-nano-banana-2.1"
    const val DEFAULT_RATE_LIMIT_RPM = 15
    const val DEFAULT_DAILY_QUOTA = 500

    val SUPPORTED_CHAT_MODELS: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-3.8-flash",
        "gemini-4-hydrogen",
        "gemini-3.5-flash-lite",
        "gemini-4-argon"
    )

    val SUPPORTED_IMAGE_MODELS: List<String> = listOf(
        "gemini-nano-banana-2.1",
        "gemini-3.1-flash-lite-image",
        "gemini-3-pro-image"
    )

    private val API_KEY_REGEX = Regex("AIza[0-9A-Za-z\\-_]{10,}")
    private val QUERY_KEY_REGEX = Regex("([?&]key=)[^&\\s\"']+", RegexOption.IGNORE_CASE)

    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val mediaTypeJson = "application/json; charset=utf-8".toMediaType()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(65, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    private val quotaTracker = QuotaTracker()
    private var appPrefs: SharedPreferences? = null

    @Volatile
    private var initialized = false

    @Volatile
    private var sharedKeyEnabled: Boolean = false

    @Volatile
    private var sharedApiKey: String = ""

    @Volatile
    private var selectedChatModel: String = DEFAULT_CHAT_MODEL

    @Volatile
    private var rateLimitRpm: Int = DEFAULT_RATE_LIMIT_RPM

    @Volatile
    private var dailyQuotaLimit: Int = DEFAULT_DAILY_QUOTA

    @Volatile
    private var usingPersonalUserKey: Boolean = false

    private val _telemetry = MutableStateFlow(GeminiApiTelemetry())
    val telemetry: StateFlow<GeminiApiTelemetry> = _telemetry.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_SHARED_KEY, Context.MODE_PRIVATE)
        appPrefs = prefs
        val userKey = runCatching {
            com.example.data.local.UserSecurityStore(context.applicationContext).getGeminiApiKey()
        }.getOrDefault("")
        usingPersonalUserKey = userKey.isNotBlank()
        sharedKeyEnabled = prefs.getBoolean(KEY_SHARED_API_ENABLED, false) || userKey.isNotBlank()
        sharedApiKey = userKey.ifBlank { prefs.getString(KEY_SHARED_API_VALUE, "").orEmpty().trim() }
        selectedChatModel = normalizeChatModel(prefs.getString(KEY_SELECTED_MODEL, "gemini-2.5-flash"))
        rateLimitRpm = prefs.getInt(KEY_RATE_LIMIT_RPM, DEFAULT_RATE_LIMIT_RPM).coerceIn(1, 120)
        dailyQuotaLimit = prefs.getInt(KEY_DAILY_QUOTA_LIMIT, DEFAULT_DAILY_QUOTA).coerceIn(10, 50_000)
        quotaTracker.restoreDaily(
            savedDay = prefs.getString(KEY_DAILY_QUOTA_DATE, "").orEmpty(),
            savedCount = prefs.getInt(KEY_DAILY_QUOTA_COUNT, 0)
        )
        initialized = true
        publishTelemetry()
    }

    fun updateConfig(
        context: Context,
        enabled: Boolean,
        apiKey: String,
        modelName: String = selectedChatModel,
        rpmLimit: Int = rateLimitRpm,
        dailyQuota: Int = dailyQuotaLimit
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_SHARED_KEY, Context.MODE_PRIVATE)
        appPrefs = prefs
        val userEncryptedKey = runCatching {
            com.example.data.local.UserSecurityStore(context.applicationContext).getGeminiApiKey()
        }.getOrDefault("")
        val cleanKey = apiKey.trim().ifBlank { userEncryptedKey }
        val cleanEnabled = enabled || userEncryptedKey.isNotBlank()
        val cleanModel = normalizeChatModel(modelName)
        val cleanRpm = rpmLimit.coerceIn(1, 120)
        val cleanDaily = dailyQuota.coerceIn(10, 50_000)

        usingPersonalUserKey = userEncryptedKey.isNotBlank()
        sharedKeyEnabled = cleanEnabled
        sharedApiKey = cleanKey
        selectedChatModel = cleanModel
        rateLimitRpm = cleanRpm
        dailyQuotaLimit = cleanDaily
        initialized = true

        prefs.edit()
            .putBoolean(KEY_SHARED_API_ENABLED, cleanEnabled)
            .putString(KEY_SHARED_API_VALUE, cleanKey)
            .putString(KEY_SELECTED_MODEL, cleanModel)
            .putInt(KEY_RATE_LIMIT_RPM, cleanRpm)
            .putInt(KEY_DAILY_QUOTA_LIMIT, cleanDaily)
            .apply()

        publishTelemetry(activeModel = cleanModel)
    }

    fun normalizeChatModel(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        return if (candidate in SUPPORTED_CHAT_MODELS) candidate else "gemini-2.5-flash"
    }

    fun modelCandidatesFor(primaryModel: String = selectedChatModel): List<String> {
        val normalized = normalizeChatModel(primaryModel)
        val liveGoogleAiModels = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash")
        return buildList {
            if (normalized in liveGoogleAiModels) {
                add(normalized)
            }
            liveGoogleAiModels.forEach { m ->
                if (!contains(m)) add(m)
            }
            if (!contains(normalized)) add(normalized)
            SUPPORTED_CHAT_MODELS.forEach { m ->
                if (!contains(m)) add(m)
            }
        }
    }

    fun thinkingLevelFor(modelName: String): ThinkingLevel = when (normalizeChatModel(modelName)) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW
    }

    fun getSelectedModel(): String = normalizeChatModel(selectedChatModel)

    fun isActive(): Boolean = sharedKeyEnabled && sharedApiKey.isNotBlank()

    fun getApiKeyOrNull(): String? = if (isActive()) sharedApiKey else null

    fun sanitizeErrorMessage(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return ""
        return text
            .replace(API_KEY_REGEX, "[KEY_HIDDEN]")
            .replace(QUERY_KEY_REGEX, "$1[HIDDEN]")
    }

    fun recordApiError(raw: String?, source: String = "") {
        val clean = sanitizeErrorMessage(raw)
        if (clean.isBlank()) return
        val labeled = if (source.isNotBlank()) "[$source] $clean" else clean
        publishTelemetry(lastErrorSummary = labeled.take(320))
    }

    private fun publishTelemetry(
        activeModel: String = _telemetry.value.activeModel,
        lastLatencyMs: Long = _telemetry.value.lastLatencyMs,
        lastTestPassed: Boolean? = _telemetry.value.lastTestPassed,
        lastTestMessage: String = _telemetry.value.lastTestMessage,
        lastErrorSummary: String = _telemetry.value.lastErrorSummary,
        lastSuccessEpochMs: Long = _telemetry.value.lastSuccessEpochMs
    ) {
        val (rpmUsed, todayCount) = quotaTracker.snapshot(rateLimitRpm, dailyQuotaLimit)
        appPrefs?.edit()
            ?.putString(KEY_DAILY_QUOTA_DATE, quotaTracker.currentDayKey())
            ?.putInt(KEY_DAILY_QUOTA_COUNT, quotaTracker.currentDayCount())
            ?.apply()
        _telemetry.value = GeminiApiTelemetry(
            isEnabled = sharedKeyEnabled,
            hasKeyConfigured = sharedApiKey.isNotBlank(),
            selectedModel = selectedChatModel,
            activeModel = activeModel,
            rateLimitRpm = rateLimitRpm,
            rpmUsedLastMinute = rpmUsed,
            dailyQuotaLimit = dailyQuotaLimit,
            requestsToday = todayCount,
            lastLatencyMs = lastLatencyMs,
            lastTestPassed = lastTestPassed,
            lastTestMessage = sanitizeErrorMessage(lastTestMessage),
            lastErrorSummary = sanitizeErrorMessage(lastErrorSummary),
            lastSuccessEpochMs = lastSuccessEpochMs
        )
    }

    fun encodeBitmapToJpegBase64(bitmap: Bitmap, quality: Int = 88): String {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 98), baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    }

    fun encodeBytesBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    fun inlinePart(mimeType: String, base64Data: String): JsonObject = buildJsonObject {
        put(
            "inlineData",
            buildJsonObject {
                put("mimeType", JsonPrimitive(mimeType))
                put("data", JsonPrimitive(base64Data))
            }
        )
    }

    fun textPart(text: String): JsonObject = buildJsonObject {
        put("text", JsonPrimitive(text))
    }

    fun contentObj(role: String, parts: List<JsonObject>): JsonObject = buildJsonObject {
        put("role", JsonPrimitive(role))
        put("parts", buildJsonArray { parts.forEach { add(it) } })
    }

    suspend fun testApiConnection(
        candidateKey: String = sharedApiKey,
        modelName: String = selectedChatModel
    ): GeminiConnectionTestResult = withContext(Dispatchers.IO) {
        val keyToTest = candidateKey.trim().ifBlank { sharedApiKey.trim() }
        if (keyToTest.isBlank()) {
            val result = GeminiConnectionTestResult(
                success = false,
                modelUsed = normalizeChatModel(modelName),
                latencyMs = 0L,
                message = "পরীক্ষা করার জন্য আগে একটি Gemini API Key লিখুন।"
            )
            publishTelemetry(
                lastTestPassed = false,
                lastTestMessage = result.message,
                lastErrorSummary = result.message
            )
            return@withContext result
        }

        val candidates = modelCandidatesFor(modelName)
        var lastErrorMsg = "সংযোগ ব্যর্থ হয়েছে।"
        val probeContents = listOf(contentObj("user", listOf(textPart("Reply with OK"))))

        for (candidate in candidates) {
            val startMs = System.currentTimeMillis()
            val res = callGenerateContent(
                apiKey = keyToTest,
                modelName = candidate,
                systemInstruction = null,
                contents = probeContents,
                toolsJson = null,
                temperature = 0.1f,
                maxOutputTokens = 16,
                responseModalities = null
            )
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (res.isSuccess) {
                val msg = "সফল! মডেল '$candidate' সাড়া দিয়েছে (${latency}ms) — সব ডিভাইসে কাজ করবে।"
                publishTelemetry(
                    activeModel = candidate,
                    lastLatencyMs = latency,
                    lastTestPassed = true,
                    lastTestMessage = msg,
                    lastErrorSummary = "",
                    lastSuccessEpochMs = System.currentTimeMillis()
                )
                return@withContext GeminiConnectionTestResult(
                    success = true,
                    modelUsed = candidate,
                    latencyMs = latency,
                    message = msg
                )
            } else {
                val rawErr = sanitizeErrorMessage(res.exceptionOrNull()?.localizedMessage)
                lastErrorMsg = rawErr.ifBlank { "মডেল $candidate সাড়া দেয়নি।" }
                if (isTerminalAuthError(lastErrorMsg)) break
            }
        }

        publishTelemetry(
            lastTestPassed = false,
            lastTestMessage = lastErrorMsg,
            lastErrorSummary = lastErrorMsg
        )
        GeminiConnectionTestResult(
            success = false,
            modelUsed = normalizeChatModel(modelName),
            latencyMs = 0L,
            message = lastErrorMsg
        )
    }

    suspend fun generateChatWithTools(
        systemInstruction: String,
        contents: List<JsonObject>,
        tools: JsonArray? = null,
        deviceActionExecutor: DeviceActionExecutor? = null,
        temperature: Float = 0.72f,
        maxOutputTokens: Int = 900,
        modelCandidates: List<String> = modelCandidatesFor(selectedChatModel),
        onToolExecuted: ((String) -> Unit)? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = getApiKeyOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Shared Gemini API Key চালু নেই।"))

        if (!usingPersonalUserKey) {
            quotaTracker.tryAcquire(rateLimitRpm, dailyQuotaLimit)?.let { quotaMsg ->
                publishTelemetry(lastErrorSummary = quotaMsg)
                return@withContext Result.failure(IllegalStateException(quotaMsg))
            }
        }

        val workingContents = contents.toMutableList()
        var lastError: Throwable? = null
        val safeCandidates = buildList {
            modelCandidates.forEach { if (!contains(it)) add(it) }
            modelCandidatesFor(selectedChatModel).forEach { if (!contains(it)) add(it) }
        }

        for (modelName in safeCandidates) {
            val startMs = System.currentTimeMillis()
            try {
                var outcome = callGenerateContent(
                    apiKey = apiKey,
                    modelName = modelName,
                    systemInstruction = systemInstruction,
                    contents = workingContents,
                    toolsJson = tools,
                    temperature = temperature,
                    maxOutputTokens = maxOutputTokens,
                    responseModalities = null
                ).getOrThrow()

                var round = 0
                while (outcome.functionCalls.isNotEmpty() && deviceActionExecutor != null && round < 4) {
                    round++
                    outcome.rawCandidateContent?.let { workingContents.add(it) }
                    val fnResponseParts = outcome.functionCalls.map { call ->
                        onToolExecuted?.invoke(call.name)
                        val resObj = runCatching {
                            deviceActionExecutor.execute(call.name, call.args)
                        }.getOrElse { err ->
                            buildJsonObject {
                                put("success", JsonPrimitive(false))
                                put("error", JsonPrimitive(err.localizedMessage ?: "Tool failed"))
                            }
                        }
                        buildJsonObject {
                            put(
                                "functionResponse",
                                buildJsonObject {
                                    put("name", JsonPrimitive(call.name))
                                    put("response", resObj)
                                }
                            )
                        }
                    }
                    workingContents.add(contentObj("user", fnResponseParts))
                    outcome = callGenerateContent(
                        apiKey = apiKey,
                        modelName = modelName,
                        systemInstruction = systemInstruction,
                        contents = workingContents,
                        toolsJson = tools,
                        temperature = temperature,
                        maxOutputTokens = maxOutputTokens,
                        responseModalities = null
                    ).getOrThrow()
                }
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                publishTelemetry(
                    activeModel = modelName,
                    lastLatencyMs = latency,
                    lastErrorSummary = "",
                    lastSuccessEpochMs = System.currentTimeMillis()
                )
                return@withContext Result.success(outcome.text)
            } catch (e: Exception) {
                lastError = e
                val msg = sanitizeErrorMessage(e.localizedMessage)
                Log.w(TAG, "REST chat attempt failed on $modelName: $msg")
                if (!shouldFailoverToNextModel(msg)) break
            }
        }
        val finalMsg = sanitizeErrorMessage(lastError?.localizedMessage).ifBlank {
            "Gemini API থেকে উত্তর পাওয়া যায়নি।"
        }
        publishTelemetry(lastErrorSummary = finalMsg)
        Result.failure(IllegalStateException(finalMsg))
    }

    suspend fun generateOrEditImage(
        prompt: String,
        primaryBitmap: Bitmap?,
        secondaryBitmap: Bitmap?
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val apiKey = getApiKeyOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Shared Gemini API Key চালু নেই।"))

        quotaTracker.tryAcquire(rateLimitRpm, dailyQuotaLimit)?.let { quotaMsg ->
            publishTelemetry(lastErrorSummary = quotaMsg)
            return@withContext Result.failure(IllegalStateException(quotaMsg))
        }

        val parts = buildList {
            if (primaryBitmap != null) {
                add(inlinePart("image/jpeg", encodeBitmapToJpegBase64(primaryBitmap, 92)))
            }
            if (secondaryBitmap != null) {
                add(inlinePart("image/jpeg", encodeBitmapToJpegBase64(secondaryBitmap, 90)))
            }
            add(textPart(prompt))
        }
        val contents = listOf(contentObj("user", parts))
        var lastError: Throwable? = null

        for (modelName in SUPPORTED_IMAGE_MODELS) {
            val startMs = System.currentTimeMillis()
            val res = callGenerateContentRaw(
                apiKey = apiKey,
                modelName = modelName,
                systemInstruction = null,
                contents = contents,
                toolsJson = null,
                temperature = 0.8f,
                maxOutputTokens = 2048,
                responseModalities = listOf("IMAGE", "TEXT")
            )
            res.fold(
                onSuccess = { root ->
                    val bitmap = extractBitmapFromResponse(root)
                    if (bitmap != null) {
                        val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                        publishTelemetry(
                            activeModel = modelName,
                            lastLatencyMs = latency,
                            lastErrorSummary = "",
                            lastSuccessEpochMs = System.currentTimeMillis()
                        )
                        return@withContext Result.success(bitmap)
                    }
                    lastError = IllegalStateException("মডেল থেকে এডিট করা ছবি পাওয়া যায়নি।")
                },
                onFailure = { err ->
                    lastError = err
                    val msg = sanitizeErrorMessage(err.localizedMessage)
                    Log.w(TAG, "REST image attempt failed on $modelName: $msg")
                    if (isTerminalAuthError(msg)) {
                        publishTelemetry(lastErrorSummary = msg)
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                }
            )
        }
        val finalMsg = sanitizeErrorMessage(lastError?.localizedMessage).ifBlank { "ফটো এডিট করা যায়নি।" }
        publishTelemetry(lastErrorSummary = finalMsg)
        Result.failure(IllegalStateException(finalMsg))
    }

    internal fun shouldFailoverToNextModel(errorMsg: String): Boolean {
        if (isTerminalAuthError(errorMsg)) return false
        val lower = errorMsg.lowercase()
        return lower.contains("404") ||
            lower.contains("not found") ||
            lower.contains("no longer available") ||
            lower.contains("not supported") ||
            lower.contains("429") ||
            lower.contains("500") ||
            lower.contains("503") ||
            lower.contains("504") ||
            lower.contains("unavailable") ||
            lower.contains("overloaded") ||
            lower.contains("high demand")
    }

    internal fun isTerminalAuthError(errorMsg: String): Boolean {
        val lower = errorMsg.lowercase()
        return lower.contains("api key সঠিক নয়") ||
            lower.contains("api key not valid") ||
            lower.contains("(401)") ||
            lower.contains("(403)") ||
            lower.contains("permission denied")
    }

    private fun callGenerateContent(
        apiKey: String,
        modelName: String,
        systemInstruction: String?,
        contents: List<JsonObject>,
        toolsJson: JsonArray?,
        temperature: Float,
        maxOutputTokens: Int,
        responseModalities: List<String>?
    ): Result<RestGenerateOutcome> {
        return callGenerateContentRaw(
            apiKey = apiKey,
            modelName = modelName,
            systemInstruction = systemInstruction,
            contents = contents,
            toolsJson = toolsJson,
            temperature = temperature,
            maxOutputTokens = maxOutputTokens,
            responseModalities = responseModalities
        ).mapCatching { root ->
            val candidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val candidateContent = candidate?.get("content")?.jsonObject
            val parts = candidateContent?.get("parts")?.jsonArray.orEmpty()

            val textBuilder = StringBuilder()
            val calls = mutableListOf<RestFunctionCall>()
            for (partEl in parts) {
                val p = partEl.jsonObject
                p["text"]?.jsonPrimitive?.contentOrNull?.let { txt ->
                    if (txt.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                        textBuilder.append(txt)
                    }
                }
                p["functionCall"]?.jsonObject?.let { fc ->
                    val name = fc["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val argsObj = fc["args"]?.jsonObject
                    if (name.isNotBlank()) {
                        calls.add(RestFunctionCall(name, argsObj?.toMap().orEmpty()))
                    }
                }
            }
            RestGenerateOutcome(
                text = textBuilder.toString().trim(),
                rawCandidateContent = candidateContent,
                functionCalls = calls
            )
        }
    }

    private fun callGenerateContentRaw(
        apiKey: String,
        modelName: String,
        systemInstruction: String?,
        contents: List<JsonObject>,
        toolsJson: JsonArray?,
        temperature: Float,
        maxOutputTokens: Int,
        responseModalities: List<String>?
    ): Result<JsonObject> {
        val bodyObj = buildJsonObject {
            put("contents", buildJsonArray { contents.forEach { add(it) } })
            if (!systemInstruction.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    buildJsonObject {
                        put("parts", buildJsonArray { add(textPart(systemInstruction)) })
                    }
                )
            }
            if (toolsJson != null && toolsJson.isNotEmpty()) {
                put("tools", toolsJson)
            }
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", JsonPrimitive(temperature))
                    put("maxOutputTokens", JsonPrimitive(maxOutputTokens))
                    if (!responseModalities.isNullOrEmpty()) {
                        put("responseModalities", buildJsonArray {
                            responseModalities.forEach { add(JsonPrimitive(it)) }
                        })
                    }
                }
            )
        }

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val url = "$GEMINI_REST_BASE/$modelName:generateContent?key=$encodedKey"
        val request = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody(mediaTypeJson))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val apiErr = runCatching {
                        jsonParser.parseToJsonElement(rawBody).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    val safeDetail = sanitizeErrorMessage(apiErr ?: rawBody.take(180))
                    val friendly = when {
                        response.code == 400 && (apiErr?.contains("API key", ignoreCase = true) == true) ->
                            "এডমিনের দেওয়া Gemini API Key সঠিক নয় বা নিষ্ক্রিয় আছে।"
                        response.code == 401 || response.code == 403 ->
                            "API Key অনুমতি দিচ্ছে না (${response.code}): ${safeDetail.ifBlank { "Key পরীক্ষা করুন" }}"
                        response.code == 404 ->
                            "মডেল $modelName পাওয়া যায়নি (404): $safeDetail"
                        response.code == 429 ->
                            "API Key কোটা বা লিমিট সাময়িকভাবে শেষ হয়েছে (429)। কিছুক্ষণ পর চেষ্টা করুন।"
                        else -> "Gemini API ত্রুটি (${response.code}): $safeDetail"
                    }
                    return Result.failure(IllegalStateException(friendly))
                }
                val parsed = jsonParser.parseToJsonElement(rawBody).jsonObject
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(sanitizeErrorMessage(e.localizedMessage).ifBlank { "নেটওয়ার্ক সংযোগে সমস্যা হয়েছে।" }))
        }
    }

    private fun extractBitmapFromResponse(root: JsonObject): Bitmap? {
        val parts = root["candidates"]?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            .orEmpty()
        for (el in parts) {
            val inline = el.jsonObject["inlineData"]?.jsonObject ?: continue
            val b64 = inline["data"]?.jsonPrimitive?.contentOrNull ?: continue
            val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: continue
            val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
            if (bmp != null) return bmp
        }
        return null
    }
}
