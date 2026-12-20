package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiVisionAnalyzer"

class GeminiVisionAnalyzer {
    private val model by lazy {
        val modelName = SharedGeminiRuntime.getSelectedModel()
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = SharedGeminiRuntime.thinkingLevelFor(modelName)
                }
            }
        )
    }

    suspend fun analyzeImage(
        bitmap: Bitmap,
        question: String,
        ownerName: String
    ): Result<String> {
        return try {
            val scaled = scaleBitmapIfNeeded(bitmap, maxDimension = 1280)
            val prompt = question.trim().ifEmpty {
                "Describe what you see in this photo in a warm, natural, concise voice-friendly style for $ownerName."
            }
            val fullPrompt =
                "You are Brsti, a cute, warm young Bengali girl AI companion talking to $ownerName. " +
                    "ALWAYS answer ONLY in sweet, natural, fluent Bengali (বাংলা) with a young girl's affectionate tone—never answer in English or Hindi. " +
                    "Question: $prompt"

            val text = if (SharedGeminiRuntime.isActive()) {
                val userObj = SharedGeminiRuntime.contentObj(
                    role = "user",
                    parts = listOf(
                        SharedGeminiRuntime.inlinePart(
                            "image/jpeg",
                            SharedGeminiRuntime.encodeBitmapToJpegBase64(scaled)
                        ),
                        SharedGeminiRuntime.textPart(fullPrompt)
                    )
                )
                withTimeout(60_000L) {
                    SharedGeminiRuntime.generateChatWithTools(
                        systemInstruction = "",
                        contents = listOf(userObj),
                        tools = null,
                        deviceActionExecutor = null
                    )
                }.getOrThrow().trim()
            } else {
                val response = withTimeout(60_000L) {
                    model.generateContent(
                        content {
                            image(scaled)
                            text(fullPrompt)
                        }
                    )
                }
                response.text?.trim()
            }
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                SharedGeminiRuntime.recordApiError("Empty visual response", "Vision")
                Result.failure(IllegalStateException("ছবিটি বিশ্লেষণ করা যায়নি, আরেকবার চেষ্টা করুন।"))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image analysis timed out", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Timeout 60s", "Vision")
            Result.failure(IllegalStateException("ছবি বিশ্লেষণে সময় বেশি লাগছে, আবার চেষ্টা করুন।", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image analysis failed", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage, "Vision")
            Result.failure(IllegalStateException("ছবিটি বিশ্লেষণ করা যায়নি, একটু পর চেষ্টা করুন।", e))
        }
    }

    private fun scaleBitmapIfNeeded(source: Bitmap, maxDimension: Int): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= maxDimension && height <= maxDimension) return source
        val ratio = width.toFloat() / height.toFloat()
        val targetW: Int
        val targetH: Int
        if (width >= height) {
            targetW = maxDimension
            targetH = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            targetH = maxDimension
            targetW = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }
}
