package com.example.ai

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "GeminiImageStudio"
private const val IMAGE_MODEL_NAME = "gemini-nano-banana-2.1"

/**
 * Runtime AI photo editing, compositing ("place anywhere"), item/outfit addition,
 * and image creation using Firebase AI Logic (gemini-nano-banana-2.1).
 */
object GeminiImageStudio {

    private val imageModel: GenerativeModel by lazy {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
        }
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = IMAGE_MODEL_NAME,
            generationConfig = config
        )
    }

    fun isPhotoEditOrGenRequest(
        prompt: String,
        hasAttachedImage: Boolean,
        explicitEditMode: Boolean
    ): Boolean {
        if (explicitEditMode) return true
        val lower = prompt.lowercase().trim()
        if (lower.isEmpty()) return false

        val strongPhotoEditVerbs = listOf(
            "ফটো এডিট", "ছবি এডিট", "এডিট করে দাও", "এডিট করো", "বসিয়ে দাও", "বসিয়ে দাও",
            "বসাও", "লাগিয়ে দাও", "লাগিয়ে দাও", "লাগাও", "পরিয়ে দাও", "পরিয়ে দাও",
            "পরাও", "ব্যাকগ্রাউন্ড", "পেছনে দাও", "পাশে বসাও", "পাশে দাও",
            "সাজিয়ে দাও", "সাজিয়ে দাও", "ছবি বানাও", "ফটো বানাও", "ছবি তৈরি",
            "ফটো তৈরি", "আঁকো", "বানিয়ে দাও", "বানিয়ে দাও", "এনিমে বানাও", "কার্টুন বানাও",
            "edit photo", "edit this", "photo edit", "place me", "put me", "change background",
            "add to photo", "generate photo", "create image", "make photo"
        )
        if (strongPhotoEditVerbs.any { lower.contains(it) }) return true

        if (hasAttachedImage) {
            val editWithPhotoHints = listOf(
                "এডিট", "বসা", "লাগা", "পরা", "বদলা", "পরিবর্তন", "সাজা", "রিমুভ",
                "মুছে", "আলো", "উজ্জ্বল", "সুন্দর করে", "রঙ", "পোশাক", "চশমা", "টুপী",
                "টুপি", "মুকুট", "ফুল", "গাড়ি", "বাইক", "পাহাড়", "সমুদ্র", "চাঁদ",
                "edit", "add", "put", "place", "wear", "dress", "glasses", "remove", "replace"
            )
            if (editWithPhotoHints.any { lower.contains(it) }) return true
        }
        return false
    }

    fun isCharacterAppearanceRequest(prompt: String): Boolean {
        val lower = prompt.lowercase().trim()
        if (lower.isEmpty()) return false
        val refersToUserPhoto = listOf("আমাকে", "আমার ছবি", "এই ছবি", "ওই ছবি", "my photo", "me in")
            .any { lower.contains(it) }
        if (refersToUserPhoto) return false

        val explicitCharacterTarget = listOf(
            "তোমার পোশাক", "তোমার জামা", "তোমার ড্রেস", "তোমার শাড়ি", "তোমার শাড়ি",
            "তোমার চুল", "তোমার সাজ", "তোমার রঙ", "তোমার রং", "তোমার লুক", "তোমার চেহারা",
            "বৃষ্টির পোশাক", "বৃষ্টির ড্রেস", "বৃষ্টির চুল", "বৃষ্টির সাজ", "বৃষ্টির চেহারা",
            "নায়রার পোশাক", "নায়রার ড্রেস", "নায়রার চুল", "নায়রার সাজ", "নায়রার চেহারা",
            "নিজের পোশাক", "নিজের ড্রেস", "নিজের চুল", "অ্যাভাটার", "ক্যারেক্টার",
            "brsti outfit", "brsti dress", "customize brsti",
            "naira outfit", "naira dress", "your outfit", "your dress", "your clothes",
            "your hair", "your hairstyle", "customize naira", "change your"
        )
        if (explicitCharacterTarget.any { lower.contains(it) }) return true

        val secondPersonWearCommands = listOf(
            "পোশাক পরো", "পোশাক বদলা", "পোশাক পরিবর্তন", "ড্রেস পরো", "ড্রেস বদলা",
            "জামা পরো", "জামা বদলা", "শাড়ি পরো", "শাড়ি পরো", "থ্রি-পিস", "থ্রিপিস", "থ্রীপি",
            "সালোয়ার কামিজ", "সালওয়ার কামিজ", "ওড়না", "ওড়না", "হুডি পরো", "জ্যাকেট পরো",
            "চুল বাঁধো", "চুল খোলো", "চুল বদলা", "সাজো", "পোশাক ঠিক করো",
            "wear a ", "put on a ", "dress up in"
        )
        return secondPersonWearCommands.any { lower.contains(it) }
    }

    suspend fun savePickedFacePhotoInternally(
        context: Context,
        pickedUri: Uri
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = loadScaledBitmap(context, pickedUri, maxDim = 1024)
                ?: throw IllegalStateException("নির্বাচিত মুখের ছবিটি পড়া যায়নি, অনুগ্রহ করে অন্য একটি স্পষ্ট ছবি দিন।")
            val dir = File(context.filesDir, "naira_avatar").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("custom_face_") }?.forEach { it.delete() }
            val outFile = File(dir, "custom_face_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
                out.flush()
            }
            Uri.fromFile(outFile)
        }
    }

    internal fun buildCharacterAppearancePrompt(
        styleInstruction: String,
        hasUploadedFace: Boolean
    ): String {
        val cleanStyle = styleInstruction.trim().ifBlank {
            "Keep a cute, stylish outfit with harmonious studio colors."
        }
        val faceSourceDesc = if (hasUploadedFace) {
            "Image 1 is the user's uploaded reference face photo."
        } else {
            "Image 1 is Brsti's canonical realistic character face portrait."
        }
        return """
            Create a single photorealistic full-body human character portrait of Brsti following these strict identity & body rules:
            - FACE IDENTITY (100% LOCKED): $faceSourceDesc Preserve the EXACT face identity, eyes, eyebrows, nose shape, lips, skin tone, facial proportions, and sweet gentle expression from Image 1 without altering the face structure or turning it into a different person.
            - BODY & POSE PROPORTIONS (100% LOCKED): Image 2 is the exact reference body. Keep the EXACT same slim standing body proportions, straight front-facing posture, relaxed arms down at both sides, head angle, and full upper-body framing (from top of hair bow down to mid-thigh) on a clean solid dark navy #0A1124 studio background.
            - CUSTOM OUTFIT & DESIGN INSTRUCTION (APPLY ONLY THIS): "$cleanStyle"
            - Seamlessly adapt ONLY the clothing, outfit design, colors, fabric textures, hairstyle/bow, or accessories requested above with crisp 3D photorealistic rendering and soft studio lighting.
            - Never add text, logos, watermarks, or multiple people.
        """.trimIndent()
    }

    suspend fun generateCustomNairaCharacter(
        context: Context,
        styleInstruction: String,
        customFaceUri: String = ""
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val cleanStyle = styleInstruction.trim()
        if (cleanStyle.isEmpty() && customFaceUri.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("পোশাক বা ডিজাইন পরিবর্তনের নির্দেশনা লিখুন অথবা একটি মুখের ছবি দিন।")
            )
        }

        val bodyBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.img_naira_fullbody_real)
            ?: return@withContext Result.failure(IllegalStateException("রেফারেন্স বডি ছবি লোড করা যায়নি।"))

        val hasCustomFace = customFaceUri.isNotBlank()
        val faceBitmap = if (hasCustomFace) {
            loadScaledBitmap(context, Uri.parse(customFaceUri), maxDim = 1024)
                ?: return@withContext Result.failure(
                    IllegalStateException("আপলোড করা মুখের ছবিটি লোড করা যায়নি, অনুগ্রহ করে আবার সিলেক্ট করুন।")
                )
        } else {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_naira_same_face_icon)
                ?: bodyBitmap
        }

        val prompt = buildCharacterAppearancePrompt(
            styleInstruction = cleanStyle.ifBlank {
                "Wear the modest everyday Bangladeshi pastel teal-blue and cream floral three-piece salwar kameez with three-quarter sleeves, matching palazzo pants, and a soft chiffon dupatta (orna) neatly draped across the front, matching Image 1's exact face seamlessly with Image 2's body."
            },
            hasUploadedFace = hasCustomFace
        )

        try {
            val generatedBitmap = if (SharedGeminiRuntime.isActive()) {
                withTimeout(65_000L) {
                    SharedGeminiRuntime.generateOrEditImage(
                        prompt = prompt,
                        primaryBitmap = faceBitmap,
                        secondaryBitmap = bodyBitmap
                    )
                }.getOrThrow()
            } else {
                val response = withTimeout(65_000L) {
                    imageModel.generateContent(
                        content {
                            image(faceBitmap)
                            image(bodyBitmap)
                            text(prompt)
                        }
                    )
                }
                response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
                    ?: return@withContext Result.failure(
                        IllegalStateException("নতুন ক্যারেক্টার সাজ তৈরি করা যায়নি। একটু পর আবার চেষ্টা করুন।")
                    )
            }

            val dir = File(context.filesDir, "naira_avatar").apply { mkdirs() }
            dir.listFiles()?.filter { it.name.startsWith("custom_char_") }?.forEach { it.delete() }
            val outFile = File(dir, "custom_char_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}.png")
            FileOutputStream(outFile).use { out ->
                generatedBitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
                out.flush()
            }
            Result.success(Uri.fromFile(outFile))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Custom character generation timed out", e)
            SharedGeminiRuntime.recordApiError("Character customization timeout", "CharacterStudio")
            Result.failure(IllegalStateException("নতুন সাজ তৈরি করতে সময় বেশি লাগছে, একটু পর আবার চেষ্টা করুন।"))
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Custom character quota exceeded", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Quota exceeded", "CharacterStudio")
            Result.failure(IllegalStateException("এই মুহূর্তে এআই ব্যস্ত আছে, কিছুক্ষণ পর আবার চেষ্টা করুন।"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Custom character generation failed", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage, "CharacterStudio")
            Result.failure(IllegalStateException("ক্যারেক্টারের সাজ পরিবর্তন করা যায়নি, আবার চেষ্টা করুন।"))
        }
    }

    suspend fun generateOrEditPhoto(
        context: Context,
        userInstruction: String,
        primaryImageUri: Uri? = null,
        secondaryImageUri: Uri? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val cleanPrompt = userInstruction.trim()
        if (cleanPrompt.isEmpty() && primaryImageUri == null) {
            return@withContext Result.failure(
                IllegalArgumentException("ফটো এডিট বা তৈরির জন্য কী করতে হবে তা লিখে দিন।")
            )
        }

        val primaryBitmap = primaryImageUri?.let { loadScaledBitmap(context, it, maxDim = 1536) }
        val secondaryBitmap = secondaryImageUri?.let { loadScaledBitmap(context, it, maxDim = 1280) }

        if (primaryImageUri != null && primaryBitmap == null) {
            return@withContext Result.failure(
                IllegalStateException("নির্বাচিত ছবিটি লোড করা যায়নি, অনুগ্রহ করে আরেকটি ছবি দিন।")
            )
        }

        val composedInstruction = buildEditPrompt(
            userInstruction = cleanPrompt,
            hasPrimary = primaryBitmap != null,
            hasSecondary = secondaryBitmap != null
        )

        try {
            val generatedBitmap = if (SharedGeminiRuntime.isActive()) {
                withTimeout(65_000L) {
                    SharedGeminiRuntime.generateOrEditImage(
                        prompt = composedInstruction,
                        primaryBitmap = primaryBitmap,
                        secondaryBitmap = secondaryBitmap
                    )
                }.getOrThrow()
            } else {
                val response = withTimeout(60_000L) {
                    imageModel.generateContent(
                        content {
                            if (primaryBitmap != null) image(primaryBitmap)
                            if (secondaryBitmap != null) image(secondaryBitmap)
                            text(composedInstruction)
                        }
                    )
                }

                response.candidates
                    .firstOrNull()
                    ?.content
                    ?.parts
                    ?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                    ?.image
                    ?: return@withContext Result.failure(
                        IllegalStateException("মডেল থেকে এডিট করা ছবি পাওয়া যায়নি। অন্যভাবে লিখে আবার চেষ্টা করুন।")
                    )
            }

            val savedUri = saveBitmapInternally(context, generatedBitmap)
            Result.success(savedUri)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Photo edit timed out", e)
            SharedGeminiRuntime.recordApiError("Photo edit timeout 60s", "PhotoEdit")
            Result.failure(
                IllegalStateException("ফটো এডিট করতে সময় বেশি লাগছে, একটু পর আবার চেষ্টা করুন।")
            )
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Photo edit quota exceeded", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Quota exceeded", "PhotoEdit")
            Result.failure(
                IllegalStateException("এই মুহূর্তে ফটো এডিট ব্যস্ত আছে, কিছুক্ষণ পর আবার চেষ্টা করুন।")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Photo edit/generation failed", e)
            SharedGeminiRuntime.recordApiError(e.localizedMessage, "PhotoEdit")
            Result.failure(IllegalStateException("ফটো এডিট করা যায়নি, একটু পর আবার চেষ্টা করুন।"))
        }
    }

    internal fun buildEditPrompt(
        userInstruction: String,
        hasPrimary: Boolean,
        hasSecondary: Boolean
    ): String {
        val req = userInstruction.ifBlank { "Make this photo look vibrant, studio-lit, clean, and beautiful." }
        return when {
            hasPrimary && hasSecondary -> """
                Carefully edit and composite the two provided images cleanly and naturally according to the user's request:
                "$req"
                Instructions:
                - Seamless realistic lighting, shadows, perspective, and skin-tone matching when placing subjects from image 1 into or beside image 2, or adding elements cleanly.
                - Preserve facial identity and key features faithfully unless asked to stylize.
                - Produce one clean, high-resolution, polished final photo without borders or watermarks.
            """.trimIndent()
            hasPrimary -> """
                Edit the provided photo beautifully and photorealistically according to the user's request:
                "$req"
                Instructions:
                - If asked to place the person/subject in a new place or background, seamlessly extract and composite them with realistic lighting, depth, shadows, and natural perspective.
                - If asked to add or put items/accessories/outfits/objects onto the photo, attach them cleanly with accurate proportions and realistic shading.
                - Preserve the person's facial identity faithfully unless a stylistic transform (like anime/cartoon) is requested.
                - Return a clean, high-quality finished image without extra text overlays unless requested.
            """.trimIndent()
            else -> """
                Create a vivid, high-quality, detailed image according to this request:
                "$req"
                Ensure balanced composition, rich lighting, crisp textures, and aesthetic finish.
            """.trimIndent()
        }
    }

    private fun saveBitmapInternally(context: Context, bitmap: Bitmap): Uri {
        val dir = File(context.filesDir, "brsti_edited_photos").apply { mkdirs() }
        val file = File(dir, "brsti_edit_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 96, out)
            out.flush()
        }
        return Uri.fromFile(file)
    }

    fun resolveShareableUri(context: Context, uriString: String): Uri? {
        val parsed = Uri.parse(uriString)
        return when (parsed.scheme) {
            "content" -> parsed
            "file" -> {
                val f = parsed.path?.let(::File) ?: return null
                if (!f.exists()) return null
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                }.getOrElse {
                    // Copy into edited_photos so FileProvider always covers it
                    val dir = File(context.filesDir, "brsti_edited_photos").apply { mkdirs() }
                    val copy = File(dir, "share_${System.currentTimeMillis()}.png")
                    f.copyTo(copy, overwrite = true)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
                }
            }
            else -> parsed
        }
    }

    suspend fun saveImageUriToGallery(context: Context, uriString: String): Result<String> = withContext(Dispatchers.IO) {
        val bitmap = loadScaledBitmap(context, Uri.parse(uriString), maxDim = 2048)
            ?: return@withContext Result.failure(IllegalStateException("সংরক্ষণ করার জন্য ছবিটি পাওয়া যায়নি।"))
        saveBitmapToGallery(context, bitmap, folderName = "Brsti Ai", prefix = "Brsti_Edit_")
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        folderName: String = "Brsti Studio",
        prefix: String = "Brsti_Studio_"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val filename = "$prefix${System.currentTimeMillis()}.png"
            val resolver = context.contentResolver

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$folderName")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("গ্যালারিতে ছবি সেভ করার জায়গা তৈরি করা যায়নি।")

            resolver.openOutputStream(insertedUri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 98, out)) {
                    throw IllegalStateException("ছবি রাইট করা যায়নি।")
                }
            } ?: throw IllegalStateException("গ্যালারি স্ট্রিম খোলা যায়নি।")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(insertedUri, values, null, null)
            }
            "গ্যালারিতে (Pictures/$folderName) সেভ হয়েছে!"
        }
    }

    fun shareImageUri(context: Context, uriString: String): Result<Unit> = runCatching {
        val shareUri = resolveShareableUri(context, uriString)
            ?: throw IllegalStateException("শেয়ার করার জন্য ছবিটি পাওয়া যায়নি।")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "এডিট করা ছবি শেয়ার করুন").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
        return runCatching {
            val raw = if (uri.scheme == "file" && uri.path != null) {
                val options = android.graphics.BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                android.graphics.BitmapFactory.decodeFile(uri.path, options)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.isMutableRequired = true
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
            } ?: return@runCatching null

            val w = raw.width
            val h = raw.height
            if (w <= maxDim && h <= maxDim) {
                raw
            } else {
                val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (w * ratio).toInt().coerceAtLeast(1),
                    (h * ratio).toInt().coerceAtLeast(1),
                    true
                )
            }
        }.getOrNull()
    }
}
