package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiCodeStudioEngine"

data class CodeStudioResult(
    val htmlCode: String,
    val bengaliSummary: String
)

/**
 * Generates self-contained interactive HTML5 + CSS3 + JavaScript/Canvas animations,
 * visual effects, greeting cards, particle shows, and UI designs for Brsti Ai Code + Preview Studio.
 * Uses SharedGeminiRuntime automatically when enabled by Admin, falling back to Firebase AI Logic.
 */
object GeminiCodeStudioEngine {

    private val systemPrompt = """
        You are Brsti, a creative front-end visual effects & HTML/CSS/Canvas coder inside an Android preview studio.
        Your job is to output ONE complete, self-contained HTML5 document (`<!DOCTYPE html>`) with embedded `<style>` and `<script>` that creates stunning visual effects, animations, interactive cards, banners, or artwork matching the user's Bengali or English prompt.

        STRICT RULES:
        1. Output ONLY valid HTML code (no prose outside the HTML document). On the very first line, optionally include `<!-- BRSTI_NOTE: 1 short sweet Bengali sentence describing what you built -->`.
        2. 100% self-contained: NEVER rely on external CDN scripts, external images, or external fonts. Use pure CSS3 gradients/keyframes, SVG graphics, and HTML5 `<canvas>` 2D animations.
        3. Make the preview fit smoothly inside a compact mobile WebView (`html, body { margin:0; padding:0; width:100%; height:100%; overflow:hidden; display:flex; align-items:center; justify-content:center; }`).
        4. Support Bengali text cleanly if requested (`font-family: system-ui, 'Noto Sans Bengali', sans-serif`).
        5. Keep visuals vibrant, high-contrast, crisp, and animating continuously at 60fps.
        6. If previous HTML code is provided, modify/enhance it cleanly according to the user's new instruction.
    """.trimIndent()

    suspend fun generateEffectCode(
        prompt: String,
        existingHtml: String = "",
        ownerName: String = "বস"
    ): Result<CodeStudioResult> = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("কী ইফেক্ট বা কোড বানাতে চান তা লিখুন বা মুখে বলুন।"))
        }

        val composedUserPrompt = buildString {
            append("User ($ownerName) request: $cleanPrompt")
            if (existingHtml.isNotBlank()) {
                append("\n\nExisting HTML code to improve or modify:\n```html\n")
                append(existingHtml.take(12_000))
                append("\n```")
            }
        }

        try {
            val rawResponse = if (SharedGeminiRuntime.isActive()) {
                withTimeout(65_000L) {
                    SharedGeminiRuntime.generateChatWithTools(
                        systemInstruction = systemPrompt,
                        contents = listOf(
                            SharedGeminiRuntime.contentObj(
                                role = "user",
                                parts = listOf(SharedGeminiRuntime.textPart(composedUserPrompt))
                            )
                        ),
                        tools = null,
                        deviceActionExecutor = null,
                        temperature = 0.78f,
                        maxOutputTokens = 4096
                    )
                }.getOrThrow()
            } else {
                val primaryModel = SharedGeminiRuntime.getSelectedModel()
                val candidates = listOf(primaryModel, "gemini-3.5-flash-lite").distinct()
                var aiText = ""
                var lastErr: Exception? = null
                for (mName in candidates) {
                    try {
                        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                            modelName = mName,
                            generationConfig = generationConfig {
                                temperature = 0.78f
                                maxOutputTokens = 4096
                                thinkingConfig = thinkingConfig {
                                    thinkingLevel = SharedGeminiRuntime.thinkingLevelFor(mName)
                                }
                            },
                            systemInstruction = content { text(systemPrompt) }
                        )
                        aiText = withTimeout(if (mName == primaryModel) 35_000L else 30_000L) {
                            model.generateContent(composedUserPrompt)
                        }.text.orEmpty()
                        if (aiText.isNotBlank()) break
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastErr = e
                    }
                }
                if (aiText.isBlank() && lastErr != null) throw lastErr
                aiText
            }

            val html = extractHtmlDocument(rawResponse)
            if (html.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("কোড তৈরি করা যায়নি—আরেকটু পরিষ্কারভাবে লিখে চেষ্টা করুন।")
                )
            }
            val note = extractNairaNote(rawResponse)
                .ifBlank { "তোমার কথামতো চমৎকার কোড ও লাইভ ইফেক্ট বানিয়ে দিয়েছি!" }

            Result.success(CodeStudioResult(htmlCode = html, bengaliSummary = note))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Code studio generation failed", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage, "CodeStudio")
            Result.failure(IllegalStateException("কোড ও ইফেক্ট তৈরি করা যায়নি, একটু পর আবার চেষ্টা করুন।"))
        }
    }

    internal fun extractNairaNote(rawResponse: String): String {
        val match = Regex("<!--\\s*(?:BRSTI|NAIRA)_NOTE:\\s*(.*?)\\s*-->", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(rawResponse)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    internal fun extractHtmlDocument(rawResponse: String): String {
        var text = rawResponse.trim()
        if (text.isEmpty()) return ""

        // Strip BRSTI_NOTE / NAIRA_NOTE comment before or after fence extraction
        text = text.replace(Regex("<!--\\s*(?:BRSTI|NAIRA)_NOTE:.*?-->", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "").trim()

        val fencedMatch = Regex("```(?:html|htm)?\\s*\\n([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(text)
        if (fencedMatch != null) {
            text = fencedMatch.groupValues[1].trim()
        } else {
            text = text
                .removePrefix("```html")
                .removePrefix("```htm")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
        }

        if (text.isEmpty()) return ""

        val docIndex = text.indexOf("<!DOCTYPE", ignoreCase = true)
            .takeIf { it >= 0 }
            ?: text.indexOf("<html", ignoreCase = true)
        if (docIndex > 0) {
            text = text.substring(docIndex).trim()
        }

        val looksLikeFullDoc = text.contains("<!DOCTYPE", ignoreCase = true) ||
            text.contains("<html", ignoreCase = true)
        return if (looksLikeFullDoc) {
            text
        } else {
            """
            <!DOCTYPE html>
            <html lang="bn">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #090616; color: #fff; font-family: system-ui, sans-serif; display: flex; align-items: center; justify-content: center; }
              </style>
            </head>
            <body>
            $text
            </body>
            </html>
            """.trimIndent()
        }
    }
}
