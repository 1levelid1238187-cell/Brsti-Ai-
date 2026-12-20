package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.example.data.local.BrstiSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryPreferenceEntity
import com.example.device.DeviceActionExecutor
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.ByteArrayOutputStream

private const val TAG = "GeminiChatEngine"
private const val CHAT_MODEL_NAME = "gemini-3.8-flash"
private const val MAX_INLINE_VIDEO_BYTES = 10L * 1024L * 1024L

class GeminiChatEngine(
    private val context: Context,
    private val deviceActionExecutor: DeviceActionExecutor,
    private val securityStore: com.example.data.local.UserSecurityStore =
        com.example.data.local.UserSecurityStore(context.applicationContext)
) {
    @Volatile
    private var cachedModel: GenerativeModel? = null
    private var cachedSignature: String = ""

    fun resetModelCache() {
        cachedModel = null
        cachedSignature = ""
    }

    private fun getOrCreateModel(
        settings: BrstiSettings,
        memories: List<MemoryPreferenceEntity>,
        modelOverride: String? = null
    ): GenerativeModel {
        val activeModelName = SharedGeminiRuntime.normalizeChatModel(
            modelOverride ?: SharedGeminiRuntime.getSelectedModel()
        )
        val signature = buildString {
            append(activeModelName).append('|')
            append(settings.ownerName).append('|')
            append(settings.voiceProfilePreset).append('|')
            append(settings.cachedAdminName).append('|')
            append(settings.cachedAdminEmail).append('|')
            append(settings.cachedAdminDevice).append('|')
            append(settings.cachedAdminBio).append('|')
            append(settings.cachedCreatorName).append('|')
            append(settings.cachedCreatorBio).append('|')
            append(settings.currentSpeakerIsAdmin).append('|')
            append(settings.memoryConsentGranted).append('|')
            append(memories.size).append('|')
            append(securityStore.getSecretMoodMode()).append('|')
            append(securityStore.getRulesList().hashCode())
        }
        val existing = cachedModel
        if (existing != null && cachedSignature == signature) {
            return existing
        }
        val customRules = securityStore.getRulesList()
        val secretMood = securityStore.getSecretMoodMode()
        val created = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = activeModelName,
            tools = BrstiTools.buildAllTools(),
            generationConfig = generationConfig {
                temperature = 0.72f
                maxOutputTokens = 700
                thinkingConfig = thinkingConfig {
                    thinkingLevel = SharedGeminiRuntime.thinkingLevelFor(activeModelName)
                }
            },
            systemInstruction = content {
                text(
                    BrstiPersonality.buildSystemInstruction(
                        settings = settings,
                        memories = memories,
                        customRules = customRules,
                        secretMoodMode = secretMood
                    ) +
                        "\n\nFAST TEXT CHAT MODE: Answer cleanly, quickly, and helpfully in crisp natural Bengali (usually 1–4 short sentences unless a longer guide/story is requested)."
                )
            }
        )
        cachedModel = created
        cachedSignature = signature
        return created
    }

    suspend fun sendChatMessage(
        userText: String,
        settings: BrstiSettings,
        memories: List<MemoryPreferenceEntity>,
        recentHistory: List<ChatMessageEntity>,
        mediaUri: Uri? = null,
        mediaType: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanPrompt = userText.trim()

            var attachedBitmap: Bitmap? = null
            var inlineVideoPart: InlineDataPart? = null
            var sampledVideoFrames: List<Bitmap> = emptyList()

            if (mediaUri != null) {
                when (mediaType) {
                    "IMAGE" -> {
                        attachedBitmap = loadScaledBitmap(mediaUri)
                    }
                    "VIDEO" -> {
                        val loadedVideo = loadVideoPartOrFrames(mediaUri)
                        inlineVideoPart = loadedVideo.first
                        sampledVideoFrames = loadedVideo.second
                    }
                }
            }

            val finalPromptText = when {
                cleanPrompt.isNotBlank() -> cleanPrompt
                mediaType == "VIDEO" -> "বস, এই ভিডিওটি দেখে বাংলায় বুঝিয়ে বলো এখানে কী হচ্ছে।"
                mediaType == "IMAGE" -> "বস, এই ছবিতে কী আছে তা সহজ ও মিষ্টি বাংলায় বলো।"
                else -> "হ্যালো বৃষ্টি!"
            }

            if (GroqElevenLabsRuntime.isGroqActive() && inlineVideoPart == null) {
                val sysInstruction = BrstiPersonality.buildSystemInstruction(
                    settings = settings,
                    memories = memories,
                    customRules = securityStore.getRulesList(),
                    secretMoodMode = securityStore.getSecretMoodMode()
                ) +
                    "\n\nFAST TEXT CHAT MODE: Answer cleanly, quickly, and helpfully in crisp natural Bengali (usually 1–4 short sentences unless a longer guide/story is requested)."
                val groqHistory = recentHistory
                    .takeLast(14)
                    .filter { it.text.isNotBlank() }
                    .map { msg ->
                        ChatTurnMessage(
                            role = if (msg.isFromUser) "user" else "assistant",
                            text = msg.text
                        )
                    }
                val attachedImgs = buildList {
                    attachedBitmap?.let { add(GroqElevenLabsRuntime.encodeBitmapToJpegBase64(it, 82)) }
                    sampledVideoFrames.take(3).forEach { frame ->
                        add(GroqElevenLabsRuntime.encodeBitmapToJpegBase64(frame, 75))
                    }
                }
                val videoPrefix = if (sampledVideoFrames.isNotEmpty()) {
                    "[বসের পাঠানো ভিডিও থেকে নেওয়া ${sampledVideoFrames.size}টি ফ্রেম সাথে দেওয়া হলো]\n"
                } else {
                    ""
                }
                val groqResult = withTimeout(65_000L) {
                    GroqElevenLabsRuntime.generateChatWithTools(
                        systemInstruction = sysInstruction,
                        historyMessages = groqHistory,
                        userPromptText = "$videoPrefix$finalPromptText",
                        attachedImagesBase64 = attachedImgs,
                        toolsJson = BrstiTools.buildAllOpenAiToolsJson(),
                        deviceActionExecutor = deviceActionExecutor,
                        temperature = 0.72f,
                        maxTokens = 700
                    )
                }.getOrThrow()
                val rawGroq = groqResult.trim()
                    .ifBlank { "আচ্ছা ${settings.ownerName.ifBlank { "বস" }}, কাজটা করে দিয়েছি!" }
                return@withContext Result.success(SpeechSanitizer.sanitizeReply(rawGroq, settings.ownerName))
            }

            if (SharedGeminiRuntime.isActive()) {
                val sysInstruction = BrstiPersonality.buildSystemInstruction(
                    settings = settings,
                    memories = memories,
                    customRules = securityStore.getRulesList(),
                    secretMoodMode = securityStore.getSecretMoodMode()
                ) +
                    "\n\nFAST TEXT CHAT MODE: Answer cleanly, quickly, and helpfully in crisp natural Bengali (usually 1–4 short sentences unless a longer guide/story is requested)."
                val restHistory = recentHistory
                    .takeLast(16)
                    .filter { it.text.isNotBlank() }
                    .map { msg ->
                        SharedGeminiRuntime.contentObj(
                            role = if (msg.isFromUser) "user" else "model",
                            parts = listOf(SharedGeminiRuntime.textPart(msg.text))
                        )
                    }
                val userParts = buildList {
                    if (attachedBitmap != null) {
                        add(
                            SharedGeminiRuntime.inlinePart(
                                "image/jpeg",
                                SharedGeminiRuntime.encodeBitmapToJpegBase64(attachedBitmap)
                            )
                        )
                    }
                    if (inlineVideoPart != null) {
                        add(
                            SharedGeminiRuntime.inlinePart(
                                inlineVideoPart.mimeType,
                                SharedGeminiRuntime.encodeBytesBase64(inlineVideoPart.inlineData)
                            )
                        )
                    }
                    sampledVideoFrames.forEach { frame ->
                        add(
                            SharedGeminiRuntime.inlinePart(
                                "image/jpeg",
                                SharedGeminiRuntime.encodeBitmapToJpegBase64(frame)
                            )
                        )
                    }
                    val videoPrefix = if (sampledVideoFrames.isNotEmpty()) {
                        "[বসের পাঠানো ভিডিও থেকে নেওয়া ${sampledVideoFrames.size}টি ফ্রেম সাথে দেওয়া হলো]\n"
                    } else {
                        ""
                    }
                    add(SharedGeminiRuntime.textPart("$videoPrefix$finalPromptText"))
                }
                val restResult = withTimeout(65_000L) {
                    SharedGeminiRuntime.generateChatWithTools(
                        systemInstruction = sysInstruction,
                        contents = restHistory + SharedGeminiRuntime.contentObj("user", userParts),
                        tools = BrstiTools.buildAllRestToolsJson(),
                        deviceActionExecutor = deviceActionExecutor,
                        temperature = 0.72f,
                        maxOutputTokens = 700
                    )
                }.getOrThrow()
                val rawRest = restResult.trim()
                    .ifBlank { "আচ্ছা ${settings.ownerName.ifBlank { "বস" }}, কাজটা করে দিয়েছি!" }
                return@withContext Result.success(SpeechSanitizer.sanitizeReply(rawRest, settings.ownerName))
            }

            val historyContents = recentHistory
                .takeLast(16)
                .filter { it.text.isNotBlank() }
                .map { msg ->
                    content(if (msg.isFromUser) "user" else "model") {
                        text(msg.text)
                    }
                }

            val userContent: Content = content("user") {
                if (attachedBitmap != null) {
                    image(attachedBitmap)
                }
                if (inlineVideoPart != null) {
                    part(inlineVideoPart)
                }
                if (sampledVideoFrames.isNotEmpty()) {
                    sampledVideoFrames.forEach { frame -> image(frame) }
                }
                val videoPrefix = if (sampledVideoFrames.isNotEmpty()) {
                    "[বসের পাঠানো ভিডিও থেকে নেওয়া ${sampledVideoFrames.size}টি ফ্রেম সাথে দেওয়া হলো]\n"
                } else {
                    ""
                }
                text("$videoPrefix$finalPromptText")
            }

            suspend fun runWithModel(modelOverride: String?): String {
                val model = getOrCreateModel(settings, memories, modelOverride = modelOverride)
                val chat = model.startChat(history = historyContents)
                var response = withTimeout(60_000L) {
                    chat.sendMessage(userContent)
                }
                var rounds = 0
                while (response.functionCalls.isNotEmpty() && rounds < 4) {
                    rounds++
                    val fnResponses = response.functionCalls.map { call: FunctionCallPart ->
                        val resJson = runCatching {
                            deviceActionExecutor.execute(call.name, call.args)
                        }.getOrElse { err ->
                            buildJsonObject {
                                put("success", JsonPrimitive(false))
                                put("error", JsonPrimitive(err.localizedMessage ?: "Tool execution failed"))
                            }
                        }
                        FunctionResponsePart(call.name, resJson, call.id)
                    }
                    response = withTimeout(60_000L) {
                        chat.sendMessage(content("function") { fnResponses.forEach { part(it) } })
                    }
                }
                val rawReply = response.text?.trim().orEmpty()
                    .ifBlank { "আচ্ছা ${settings.ownerName.ifBlank { "বস" }}, কাজটা করে দিয়েছি!" }
                return SpeechSanitizer.sanitizeReply(rawReply, settings.ownerName)
            }

            val primaryModel = SharedGeminiRuntime.getSelectedModel()
            val reply = try {
                runWithModel(primaryModel)
            } catch (primaryErr: Exception) {
                if (primaryErr is CancellationException) throw primaryErr
                val rawErr = primaryErr.localizedMessage.orEmpty()
                if (SharedGeminiRuntime.shouldFailoverToNextModel(rawErr) && primaryModel != "gemini-3.5-flash-lite") {
                    runWithModel("gemini-3.5-flash-lite")
                } else {
                    throw primaryErr
                }
            }

            Result.success(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat message send failed", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage, "Chat")
            Result.failure(IllegalStateException("এই মুহূর্তে উত্তর আনা যায়নি, একটু পর আবার চেষ্টা করুন।"))
        }
    }

    private fun loadScaledBitmap(uri: Uri, maxDim: Int = 1280): Bitmap? =
        GeminiImageStudio.loadScaledBitmap(context, uri, maxDim)

    private fun loadVideoPartOrFrames(uri: Uri): Pair<InlineDataPart?, List<Bitmap>> {
        val mime = context.contentResolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"
        val sizeBytes = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)

        if (sizeBytes in 1L..MAX_INLINE_VIDEO_BYTES) {
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_INLINE_VIDEO_BYTES) return@use null
                        baos.write(buf, 0, read)
                    }
                    baos.toByteArray()
                }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                return InlineDataPart(bytes, mime) to emptyList()
            }
        }

        // Large video fallback: extract up to 4 evenly-spaced frames cleanly without OOM
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 4000L
            val checkpoints = listOf(0.10, 0.35, 0.62, 0.88)
            for (ratio in checkpoints) {
                val us = (durationMs * ratio * 1000.0).toLong().coerceAtLeast(0L)
                val rawFrame = retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (rawFrame != null) {
                    frames.add(scaleBitmapIfNeeded(rawFrame, 960))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed extracting video frames: ${e.localizedMessage}")
        } finally {
            runCatching { retriever.release() }
        }
        return null to frames
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }
}
