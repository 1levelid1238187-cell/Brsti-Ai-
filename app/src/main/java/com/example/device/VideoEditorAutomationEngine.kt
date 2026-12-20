package com.example.device

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.example.service.BrstiAccessibilityService
import kotlinx.coroutines.delay

/**
 * Universal Cross-App Video Editing Automation Engine.
 * Discovers installed Android video editors (CapCut, InShot, VN, KineMaster, YouCut, VITA,
 * Alight Motion, Filmora, PowerDirector, etc.) and automates effects, animations, color filters,
 * transitions, text captions, speed, timeline scrubbing, splitting, and exporting via Accessibility.
 */
object VideoEditorAutomationEngine {

    enum class EditorAction {
        INSPECT_TOOLS,
        ADD_EFFECT,
        ADD_ANIMATION,
        APPLY_FILTER_COLOR,
        ADD_TRANSITION,
        ADD_TEXT_CAPTION,
        ADD_MUSIC_AUDIO,
        ADJUST_SPEED,
        SPLIT_CLIP,
        UNDO_EDIT,
        REDO_EDIT,
        APPLY_DONE,
        SCRUB_LEFT,
        SCRUB_RIGHT,
        EXPORT_VIDEO,
        AUTO_FULL_EDIT
    }

    private data class KnownEditor(
        val packageName: String,
        val displayName: String,
        val aliases: List<String>
    )

    private val KNOWN_EDITORS = listOf(
        KnownEditor("com.lemon.lvoverseas", "CapCut", listOf("capcut", "ক্যাপকাট", "cap cut")),
        KnownEditor("com.camerasideas.instashot", "InShot", listOf("inshot", "ইনশট", "in shot")),
        KnownEditor("com.frontrow.vlog", "VN Editor", listOf("vn", "ভিএন", "vlog")),
        KnownEditor("com.nexstreaming.app.kinemasterfree", "KineMaster", listOf("kinemaster", "কাইনমাস্টার")),
        KnownEditor("com.camerasideas.trimmer", "YouCut", listOf("youcut", "ইউকাট")),
        KnownEditor("com.snowcorp.vita", "VITA", listOf("vita", "ভিটা")),
        KnownEditor("com.alightcreative.motion", "Alight Motion", listOf("alight", "alight motion", "এলাইট")),
        KnownEditor("com.wondershare.filmorago", "Filmora", listOf("filmora", "ফিল্মোরা")),
        KnownEditor("com.cyberlink.powerdirector.DRA140225_01", "PowerDirector", listOf("powerdirector", "পাওয়ারডিরেক্টর"))
    )

    fun isKnownVideoEditorPackage(packageName: String): Boolean {
        val norm = packageName.lowercase().trim()
        return KNOWN_EDITORS.any { it.packageName.equals(norm, ignoreCase = true) }
    }

    fun normalizeEditorAction(rawAction: String): EditorAction {
        val norm = rawAction.lowercase().trim()
        return when {
            norm.contains("auto") || norm.contains("full") || norm.contains("all") || norm.contains("সব") || norm.contains("নিজে") ->
                EditorAction.AUTO_FULL_EDIT
            norm.contains("inspect") || norm.contains("scan") || norm.contains("দেখ") || norm.contains("tools") ->
                EditorAction.INSPECT_TOOLS
            norm.contains("effect") || norm.contains("fx") || norm.contains("vfx") || norm.contains("ইফেক্ট") ->
                EditorAction.ADD_EFFECT
            norm.contains("anim") || norm.contains("motion") || norm.contains("combo") || norm.contains("অ্যানিমেশন") ->
                EditorAction.ADD_ANIMATION
            norm.contains("filter") || norm.contains("color") || norm.contains("adjust") || norm.contains("কালার") || norm.contains("ফিল্টার") ->
                EditorAction.APPLY_FILTER_COLOR
            norm.contains("trans") || norm.contains("ট্রানজিশন") ->
                EditorAction.ADD_TRANSITION
            norm.contains("text") || norm.contains("caption") || norm.contains("title") || norm.contains("লেখা") ->
                EditorAction.ADD_TEXT_CAPTION
            norm.contains("audio") || norm.contains("music") || norm.contains("sound") || norm.contains("গান") || norm.contains("অডিও") ->
                EditorAction.ADD_MUSIC_AUDIO
            norm.contains("speed") || norm.contains("slow") || norm.contains("fast") || norm.contains("স্পিড") ->
                EditorAction.ADJUST_SPEED
            norm.contains("split") || norm.contains("cut") || norm.contains("trim") || norm.contains("কাট") ->
                EditorAction.SPLIT_CLIP
            norm.contains("undo") || norm.contains("আগে") ->
                EditorAction.UNDO_EDIT
            norm.contains("redo") ->
                EditorAction.REDO_EDIT
            norm.contains("scrub_left") || norm.contains("timeline_left") || norm.contains("left") ->
                EditorAction.SCRUB_LEFT
            norm.contains("scrub_right") || norm.contains("timeline_right") || norm.contains("right") ->
                EditorAction.SCRUB_RIGHT
            norm.contains("export") || norm.contains("save") || norm.contains("render") || norm.contains("এক্সপোর্ট") ->
                EditorAction.EXPORT_VIDEO
            norm.contains("done") || norm.contains("apply") || norm.contains("confirm") ->
                EditorAction.APPLY_DONE
            else -> EditorAction.AUTO_FULL_EDIT
        }
    }

    fun keywordsForEditorAction(action: EditorAction): List<String> = when (action) {
        EditorAction.ADD_EFFECT -> listOf(
            "Effects", "Effect", "Video effects", "Body effects", "VFX", "FX", "Magic", "ইফেক্ট"
        )
        EditorAction.ADD_ANIMATION -> listOf(
            "Animation", "Animate", "In", "Out", "Combo", "Motion", "Keyframe", "অ্যানিমেশন"
        )
        EditorAction.APPLY_FILTER_COLOR -> listOf(
            "Filters", "Filter", "Adjust", "Color", "Grading", "LUT", "Beauty", "ফিল্টার", "কালার"
        )
        EditorAction.ADD_TRANSITION -> listOf(
            "Transition", "Transitions", "ট্রানজিশন"
        )
        EditorAction.ADD_TEXT_CAPTION -> listOf(
            "Text", "Add text", "Captions", "Auto captions", "Title", "Sticker", "টেক্সট"
        )
        EditorAction.ADD_MUSIC_AUDIO -> listOf(
            "Audio", "Sounds", "Music", "Soundtrack", "Voiceover", "Extract", "অডিও", "গান"
        )
        EditorAction.ADJUST_SPEED -> listOf(
            "Speed", "Curve", "Normal", "Slow", "স্পিড"
        )
        EditorAction.SPLIT_CLIP -> listOf(
            "Split", "Cut", "Trim", "Slice", "কাট", "স্প্লিট"
        )
        EditorAction.UNDO_EDIT -> listOf("Undo", "undo", "iv_undo", "btn_undo")
        EditorAction.REDO_EDIT -> listOf("Redo", "redo", "iv_redo", "btn_redo")
        EditorAction.EXPORT_VIDEO -> listOf(
            "Export", "Save", "Share", "Produce", "Render", "1080P", "Done", "এক্সপোর্ট", "সেভ"
        )
        EditorAction.APPLY_DONE -> listOf("Apply", "Done", "Confirm", "Save", "OK", "✓", "✔")
        else -> emptyList()
    }

    fun findInstalledVideoEditors(context: Context): List<LauncherAppShortcut> {
        val pm = context.packageManager
        val discovered = mutableListOf<LauncherAppShortcut>()
        val seenPkgs = mutableSetOf<String>()

        for (known in KNOWN_EDITORS) {
            val launchIntent = pm.getLaunchIntentForPackage(known.packageName) ?: continue
            if (seenPkgs.add(known.packageName)) {
                discovered.add(
                    LauncherAppShortcut(
                        label = known.displayName,
                        packageName = known.packageName
                    )
                )
            }
            launchIntent.action // keeps inspection clean
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val keywords = listOf("capcut", "inshot", "kinemaster", "youcut", "vita", "filmora", "video edit", "editor", "alight", "powerdirector", "vlog")
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || seenPkgs.contains(pkg)) continue
            val label = info.loadLabel(pm)?.toString().orEmpty()
            val hay = "$label $pkg".lowercase()
            if (keywords.any { hay.contains(it) }) {
                seenPkgs.add(pkg)
                discovered.add(LauncherAppShortcut(label = label.ifBlank { pkg }, packageName = pkg))
            }
        }
        return discovered
    }

    fun openVideoEditor(context: Context, editorName: String): Result<String> {
        val pm = context.packageManager
        val clean = editorName.trim().lowercase()
        val installed = findInstalledVideoEditors(context)

        val chosen = if (clean.isNotEmpty()) {
            installed.firstOrNull { app ->
                app.label.lowercase().contains(clean) ||
                    app.packageName.lowercase().contains(clean) ||
                    KNOWN_EDITORS.any { ke ->
                        ke.packageName == app.packageName && ke.aliases.any { alias -> clean.contains(alias) }
                    }
            }
        } else {
            installed.firstOrNull()
        }

        if (chosen != null) {
            val intent = pm.getLaunchIntentForPackage(chosen.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent != null) {
                return runCatching {
                    context.startActivity(intent)
                    "${chosen.label} ভিডিও এডিটর চালু করা হয়েছে। প্রজেক্ট/ভিডিও খোলা থাকলে বলুন কী ইফেক্ট, অ্যানিমেশন বা কালার দেবো!"
                }
            }
        }

        return Result.failure(
            IllegalStateException(
                if (clean.isBlank()) {
                    "ফোনে কোনো ভিডিও এডিটিং অ্যাপ (যেমন CapCut, InShot, VN) ইনস্টল পাওয়া যায়নি।"
                } else {
                    "'$editorName' ভিডিও এডিটরটি ফোনে ইনস্টল করা নেই।"
                }
            )
        )
    }

    suspend fun executeVideoEditAction(
        context: Context,
        rawAction: String,
        effectOrPreset: String = ""
    ): Result<String> {
        val service = BrstiAccessibilityService.instance
            ?: return Result.failure(
                IllegalStateException("অন্য অ্যাপের ভেতর অটোমেটিক ভিডিও এডিট করতে সেটিংস থেকে Brsti Ai App & Scroll Control চালু করুন।")
            )

        val action = normalizeEditorAction(rawAction)
        if (action == EditorAction.INSPECT_TOOLS) {
            val activePkg = service.getForegroundAppPackage() ?: "অজানা স্ক্রিন"
            val items = service.inspectVisibleUiElements(limit = 35)
            val summary = items
                .filter { it.label.isNotBlank() }
                .distinctBy { it.label }
                .take(22)
                .joinToString(", ") { "${it.label}(${it.centerXPercent}%,${it.centerYPercent}%)" }
            return Result.success("সক্রিয় অ্যাপ: $activePkg | দৃশ্যমান বাটন: $summary")
        }

        // If user is currently inside BRSTI app itself, open the top installed video editor first
        if (service.getForegroundAppPackage() == null) {
            val opened = openVideoEditor(context, "")
            if (opened.isFailure) return opened
            delay(1400L)
        }

        return when (action) {
            EditorAction.AUTO_FULL_EDIT -> runAutoFullEditSequence(service, effectOrPreset)
            EditorAction.ADD_EFFECT -> applyPanelToolAndPreset(service, EditorAction.ADD_EFFECT, effectOrPreset)
            EditorAction.ADD_ANIMATION -> applyAnimationSequence(service, effectOrPreset)
            EditorAction.APPLY_FILTER_COLOR -> applyPanelToolAndPreset(service, EditorAction.APPLY_FILTER_COLOR, effectOrPreset)
            EditorAction.ADD_TRANSITION -> applyPanelToolAndPreset(service, EditorAction.ADD_TRANSITION, effectOrPreset)
            EditorAction.ADD_TEXT_CAPTION -> applyTextCaptionSequence(service, effectOrPreset)
            EditorAction.ADD_MUSIC_AUDIO -> {
                service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.ADD_MUSIC_AUDIO))
                    .map { "অডিও/মিউজিক মেনু খোলা হয়েছে। পছন্দের সাউন্ড বা মিউজিক বেছে নিন।" }
            }
            EditorAction.ADJUST_SPEED -> applyPanelToolAndPreset(service, EditorAction.ADJUST_SPEED, effectOrPreset)
            EditorAction.SPLIT_CLIP -> executeSplitClip(service)
            EditorAction.UNDO_EDIT -> service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.UNDO_EDIT), swipeToolbarIfMissing = false)
                .map { "শেষ পরিবর্তন Undo করা হয়েছে।" }
            EditorAction.REDO_EDIT -> service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.REDO_EDIT), swipeToolbarIfMissing = false)
                .map { "পরিবর্তন Redo করা হয়েছে।" }
            EditorAction.APPLY_DONE -> {
                val ok = service.tapConfirmCheckmarkIfVisible()
                if (ok) Result.success("পরিবর্তন নিশ্চিত (Apply ✓) করা হয়েছে।")
                else Result.failure(IllegalStateException("এই স্ক্রিনে Apply/Confirm বাটন পাওয়া যায়নি।"))
            }
            EditorAction.SCRUB_LEFT -> {
                val ok = service.dragPercentGesture(28f, 72f, 76f, 72f, durationMs = 420L)
                if (ok) Result.success("টাইমলাইন বাম দিকে (পিছনে) স্ক্রল করা হয়েছে।")
                else Result.failure(IllegalStateException("টাইমলাইন সরানো যায়নি।"))
            }
            EditorAction.SCRUB_RIGHT -> {
                val ok = service.dragPercentGesture(76f, 72f, 28f, 72f, durationMs = 420L)
                if (ok) Result.success("টাইমলাইন ডান দিকে (সামনে) স্ক্রল করা হয়েছে।")
                else Result.failure(IllegalStateException("টাইমলাইন সরানো যায়নি।"))
            }
            EditorAction.EXPORT_VIDEO -> executeExportSequence(service)
            EditorAction.INSPECT_TOOLS -> Result.success("টুলস স্ক্যান সম্পন্ন।")
        }
    }

    private suspend fun applyPanelToolAndPreset(
        service: BrstiAccessibilityService,
        action: EditorAction,
        preferredPreset: String
    ): Result<String> {
        val openTab = service.clickBestMatchingLabels(keywordsForEditorAction(action), swipeToolbarIfMissing = true)
        if (openTab.isFailure) return openTab
        delay(650L)

        // CapCut's Effects menu has sub-tabs like "Video effects" / "Body effects"
        if (action == EditorAction.ADD_EFFECT) {
            val subTab = service.clickBestMatchingLabels(listOf("Video effects", "Video FX", "Basic"), swipeToolbarIfMissing = false)
            if (subTab.isSuccess) {
                delay(700L)
            }
        }
        return service.selectPresetOrFirstEffectCard(preferredPreset)
    }

    private suspend fun applyAnimationSequence(
        service: BrstiAccessibilityService,
        preferredPreset: String
    ): Result<String> {
        var openTab = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.ADD_ANIMATION), swipeToolbarIfMissing = true)
        if (openTab.isFailure) {
            // In some editors Animation only appears after selecting Edit or tapping the clip on timeline (~70% Y)
            service.tapScreenByPercent(45f, 70f)
            delay(380L)
            openTab = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.ADD_ANIMATION), swipeToolbarIfMissing = true)
        }
        if (openTab.isFailure) return openTab

        delay(550L)
        service.clickBestMatchingLabels(listOf("Combo", "In", "Overall"), swipeToolbarIfMissing = false)
        delay(550L)
        return service.selectPresetOrFirstEffectCard(preferredPreset)
    }

    private suspend fun applyTextCaptionSequence(
        service: BrstiAccessibilityService,
        captionText: String
    ): Result<String> {
        val openText = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.ADD_TEXT_CAPTION), swipeToolbarIfMissing = true)
        if (openText.isFailure) return openText
        delay(500L)
        service.clickBestMatchingLabels(listOf("Add text", "Enter text", "New text", "+ Text"), swipeToolbarIfMissing = false)
        delay(500L)
        if (captionText.isNotBlank()) {
            val typed = service.pasteOrTypeText(captionText.trim(), autoSubmit = false)
            delay(350L)
            service.tapConfirmCheckmarkIfVisible()
            if (typed.isSuccess) {
                return Result.success("ভিডিওতে টেক্সট ক্যাপশন '$captionText' বসিয়ে অ্যাপ্লাই করা হয়েছে।")
            }
        }
        return Result.success("টেক্সট এডিটিং টুল খোলা হয়েছে।")
    }

    private suspend fun executeSplitClip(service: BrstiAccessibilityService): Result<String> {
        var splitRes = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.SPLIT_CLIP), swipeToolbarIfMissing = true)
        if (splitRes.isFailure) {
            // Select Edit / timeline clip first
            service.clickBestMatchingLabels(listOf("Edit"), swipeToolbarIfMissing = false)
            delay(350L)
            splitRes = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.SPLIT_CLIP), swipeToolbarIfMissing = true)
        }
        return splitRes.map { "কার্সরের জায়গায় ভিডিও ক্লিপ স্প্লিট/কাট করা হয়েছে।" }
    }

    private suspend fun executeExportSequence(service: BrstiAccessibilityService): Result<String> {
        val exp = service.clickBestMatchingLabels(keywordsForEditorAction(EditorAction.EXPORT_VIDEO), swipeToolbarIfMissing = false)
        if (exp.isFailure) return exp
        delay(750L)
        service.clickBestMatchingLabels(listOf("Export", "Save", "Save video", "Download", "Done"), swipeToolbarIfMissing = false)
        return Result.success("ভিডিও এক্সপোর্ট/সেভ প্রক্রিয়া শুরু করা হয়েছে!")
    }

    private suspend fun runAutoFullEditSequence(
        service: BrstiAccessibilityService,
        preferredStyle: String
    ): Result<String> {
        val completedSteps = mutableListOf<String>()

        // Step 1: Ensure we return to main editor toolbar if inside any sub-menu
        service.tapConfirmCheckmarkIfVisible()
        delay(320L)

        // Step 2: Apply Video Effects
        val fxResult = applyPanelToolAndPreset(service, EditorAction.ADD_EFFECT, preferredStyle)
        if (fxResult.isSuccess) {
            completedSteps.add("স্পেশাল ইফেক্ট")
        }
        delay(450L)
        service.tapConfirmCheckmarkIfVisible()
        delay(320L)

        // Step 3: Apply Animation
        val animResult = applyAnimationSequence(service, preferredStyle)
        if (animResult.isSuccess) {
            completedSteps.add("অ্যানিমেশন")
        }
        delay(450L)
        service.tapConfirmCheckmarkIfVisible()
        delay(320L)

        // Step 4: Apply Color / Filter
        val filterResult = applyPanelToolAndPreset(service, EditorAction.APPLY_FILTER_COLOR, preferredStyle)
        if (filterResult.isSuccess) {
            completedSteps.add("কালার/ফিল্টার")
        }
        delay(420L)
        service.tapConfirmCheckmarkIfVisible()

        return if (completedSteps.isNotEmpty()) {
            Result.success("স্বয়ংক্রিয় ভিডিও এডিট সম্পন্ন: ${completedSteps.joinToString(" + ")} যুক্ত করা হয়েছে!")
        } else {
            val activePkg = service.getForegroundAppPackage() ?: "ভিডিও এডিটর"
            Result.failure(
                IllegalStateException("$activePkg-এ প্রজেক্ট/ভিডিও টাইমলাইন খোলা থাকা অবস্থায় আবার বলুন (অথবা নিচের টাইমলাইন/ইফেক্ট মেনুতে থাকা অবস্থায় চেষ্টা করুন)।")
            )
        }
    }
}
