package com.example.device

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

sealed interface OfflineCommandIntent {
    data object GoHome : OfflineCommandIntent
    data object ExitApp : OfflineCommandIntent
    data object GoBack : OfflineCommandIntent
    data object ReturnToNaira : OfflineCommandIntent
    data object OpenRecents : OfflineCommandIntent
    data class OpenApp(val appQuery: String) : OfflineCommandIntent
    data class OpenYouTube(val searchQuery: String = "") : OfflineCommandIntent
    data object OpenCamera : OfflineCommandIntent
    data object OpenGallery : OfflineCommandIntent
    data object OpenCalculator : OfflineCommandIntent
    data object OpenPlayStore : OfflineCommandIntent
    data class OpenSettings(val appSettings: Boolean = false) : OfflineCommandIntent
    data class OpenVideoEditor(val editorName: String = "") : OfflineCommandIntent
    data class ScrollScreen(val direction: String) : OfflineCommandIntent
    data class ToggleFlashlight(val enabled: Boolean) : OfflineCommandIntent
    data class AdjustVolume(val action: String) : OfflineCommandIntent
    data class ScreenBrightness(val action: String, val percent: Int? = null) : OfflineCommandIntent
    data class RingerMode(val mode: String) : OfflineCommandIntent
    data class MediaPlayback(val command: String) : OfflineCommandIntent
    data class PhoneQuickControl(val command: String) : OfflineCommandIntent
    data object GetBattery : OfflineCommandIntent
    data object GetTime : OfflineCommandIntent
    data object GetDate : OfflineCommandIntent
    data class CalculateMath(val expression: String) : OfflineCommandIntent
}

/**
 * Pure on-device offline command router so opening any app, exiting apps,
 * going back / returning to Android Home Screen, scrolling, and device controls
 * always execute immediately even with zero internet connectivity.
 */
object OfflineCommandRouter {

    private val NON_EXIT_STOP_TARGETS = listOf(
        "টর্চ", "ফ্ল্যাশ", "লাইট", "torch", "flash",
        "গান", "ভিডিও", "মিউজিক", "music", "audio",
        "ভলিউম", "সাউন্ড", "volume", "মাইক", "ভয়েস", "ভয়েস",
        "স্ক্রিন শেয়ার", "স্ক্রিন শেয়ার", "screen share",
        "অ্যালার্ম", "টাইমার", "timer", "alarm", "অটো রোটেট"
    )

    private val KNOWN_OPEN_APPS = listOf(
        "হোয়াটসঅ্যাপ" to "whatsapp", "হোয়াটসঅ্যাপ" to "whatsapp", "whatsapp" to "whatsapp",
        "ফেসবুক" to "facebook", "facebook" to "facebook",
        "মেসেঞ্জার" to "messenger", "messenger" to "messenger",
        "ইনস্টাগ্রাম" to "instagram", "ইন্সটাগ্রাম" to "instagram", "ইন্সটা" to "instagram", "ইনস্টা" to "instagram", "instagram" to "instagram",
        "ক্রোম" to "chrome", "chrome" to "chrome",
        "টেলিগ্রাম" to "telegram", "telegram" to "telegram",
        "টিকটক" to "tiktok", "tiktok" to "tiktok",
        "ইমো" to "imo", "imo" to "imo",
        "বিকাশ" to "bkash", "bkash" to "bkash",
        "নগদ" to "nagad", "nagad" to "nagad",
        "রকেট" to "rocket", "rocket" to "rocket",
        "স্পটিফাই" to "spotify", "spotify" to "spotify",
        "জিমেইল" to "gmail", "gmail" to "gmail",
        "ম্যাপস" to "maps", "ম্যাপ" to "maps", "maps" to "maps",
        "ফাইল" to "files", "files" to "files",
        "ঘড়ি" to "clock", "ঘড়ি" to "clock", "clock" to "clock",
        "মেসেজ" to "messages", "এসএমএস" to "messages", "sms" to "messages",
        "ফোন" to "phone", "ডায়ালার" to "phone", "ডায়ালার" to "phone", "dialer" to "phone",
        "দারাজ" to "daraz", "daraz" to "daraz",
        "শেয়ারইট" to "shareit", "শেয়ারইট" to "shareit", "shareit" to "shareit",
        "জুম" to "zoom", "zoom" to "zoom",
        "নেটফ্লিক্স" to "netflix", "netflix" to "netflix",
        "ফ্রি ফায়ার" to "free fire", "ফ্রি ফায়ার" to "free fire", "free fire" to "free fire",
        "পাবজি" to "pubg", "pubg" to "pubg"
    )

    fun parseIntent(rawText: String): OfflineCommandIntent? {
        val text = rawText.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        // 1. Return to Brsti Ai app (check before general open/home rules)
        if (lower.contains("বৃষ্টিতে আসো") || lower.contains("বৃষ্টি অ্যাপে যাও") || lower.contains("বৃষ্টিতে ফেরো") ||
            lower.contains("return to brsti") || lower.contains("back to brsti") ||
            lower.contains("নায়রাতে আসো") || lower.contains("নাইরাতে আসো") ||
            lower.contains("নায়রা অ্যাপে যাও") || lower.contains("নায়রাতে ফেরো") ||
            lower.contains("return to naira") || lower.contains("back to naira")
        ) {
            return OfflineCommandIntent.ReturnToNaira
        }

        // 2. Exit currently open app -> bring user cleanly out to Android Home Screen
        val mentionsNonExitTarget = NON_EXIT_STOP_TARGETS.any { lower.contains(it) }
        if (!mentionsNonExitTarget && (
                lower.contains("অ্যাপ থেকে বের") || lower.contains("অ্যাপস থেকে বের") ||
                    lower.contains("এপ থেকে বের") || lower.contains("অ্যাপ থেকে বাহির") ||
                    lower.contains("বের হও") || lower.contains("বের হয়ে") || lower.contains("বের হয়ে") ||
                    lower.contains("বাইরে আসো") || lower.contains("বাহিরে আসো") ||
                    lower.contains("অ্যাপ বন্ধ") || lower.contains("অ্যাপটা বন্ধ") ||
                    lower.contains("অ্যাপ ক্লোজ") || lower.contains("অ্যাপস বন্ধ") ||
                    lower.contains("exit app") || lower.contains("close app") ||
                    lower.contains("close this app") || lower.contains("leave app") ||
                    lower.contains("quit app") || lower.contains("get out of app")
                )
        ) {
            return OfflineCommandIntent.ExitApp
        }

        // 3. Go to Android Home Screen
        if (lower.contains("হোম স্ক্রিন") || lower.contains("হোমস্ক্রিন") || lower.contains("হোম স্কিন") ||
            lower.contains("হোমে আনো") || lower.contains("হোমে নিয়ে আসো") || lower.contains("হোমে নিয়ে আসো") ||
            lower.contains("হোমে যাও") || lower.contains("হোমে ফিরে") || lower.contains("হোম বাটন") ||
            lower.contains("মিস কিনে") || lower.contains("মিস্কিনে") ||
            lower.contains("home screen") || lower.contains("go home") || lower.contains("go to home") ||
            lower == "হোম" || lower == "home"
        ) {
            return OfflineCommandIntent.GoHome
        }

        // 4. Go Back / Recents / Notifications drawer
        if (lower.contains("ব্যাক করো") || lower.contains("ব্যাক কর") ||
            lower.contains("পিছনে যাও") || lower.contains("পেছনে যাও") ||
            lower.contains("ব্যাক যাও") || lower == "ব্যাক" || lower == "back" ||
            lower.contains("go back")
        ) {
            return OfflineCommandIntent.GoBack
        }
        if (lower.contains("রিসেন্ট") || lower.contains("recent apps") || lower == "recents") {
            return OfflineCommandIntent.OpenRecents
        }
        if (lower.contains("নোটিফিকেশন নামাও") || lower.contains("নোটিফিকেশন দেখাও") ||
            lower.contains("notification panel") || lower.contains("pull notifications")
        ) {
            return OfflineCommandIntent.PhoneQuickControl("notifications")
        }

        // 5. Scrolling / swiping inside any open app
        when {
            lower.contains("স্ক্রল ডাউন") || lower.contains("মিসকল ডাউন") || lower.contains("scroll down") ||
                lower.contains("নিচে নামা") || lower.contains("নিচের দিকে") ->
                return OfflineCommandIntent.ScrollScreen("down")
            lower.contains("স্ক্রল আপ") || lower.contains("মিসকল আপ") || lower.contains("scroll up") ||
                lower.contains("উপরে উঠা") || lower.contains("উপরের দিকে") ->
                return OfflineCommandIntent.ScrollScreen("up")
            lower.contains("ডানে স্ক্রল") || lower.contains("swipe right") ->
                return OfflineCommandIntent.ScrollScreen("right")
            lower.contains("বামে স্ক্রল") || lower.contains("swipe left") ->
                return OfflineCommandIntent.ScrollScreen("left")
        }

        // 6. Flashlight / Torch
        if (lower.contains("টর্চ") || lower.contains("ফ্ল্যাশ") || lower.contains("torch") || lower.contains("flashlight")) {
            val turnOff = lower.contains("বন্ধ") || lower.contains("অফ") || lower.contains("নিভা") || lower.contains("off")
            return OfflineCommandIntent.ToggleFlashlight(!turnOff)
        }

        // 7. Volume controls
        if (lower.contains("ভলিউম") || lower.contains("সাউন্ড") || lower.contains("volume")) {
            val action = when {
                lower.contains("মিউট") || lower.contains("বন্ধ") || lower.contains("mute") -> "mute"
                lower.contains("কমা") || lower.contains("কম") || lower.contains("নিচে") || lower.contains("down") -> "down"
                lower.contains("সর্বোচ্চ") || lower.contains("ফুল") || lower.contains("max") -> "max"
                else -> "up"
            }
            return OfflineCommandIntent.AdjustVolume(action)
        }

        // 8. Ringer modes
        if (lower.contains("সাইলেন্ট") || lower.contains("silent mode") || lower == "silent") {
            return OfflineCommandIntent.RingerMode("ringer_silent")
        }
        if (lower.contains("ভাইব্রেট") || lower.contains("vibrate")) {
            return OfflineCommandIntent.RingerMode("ringer_vibrate")
        }
        if (lower.contains("রিন্জার নরমাল") || lower.contains("সাউন্ড নরমাল") || lower.contains("ringer normal")) {
            return OfflineCommandIntent.RingerMode("ringer_normal")
        }

        // 9. Screen brightness / quick controls
        if (lower.contains("স্ক্রিন আলো") || lower.contains("স্ক্রিনের আলো") || lower.contains("ডিসপ্লে আলো") ||
            lower.contains("ব্রাইটনেস") || lower.contains("brightness") || lower.contains("screen light")
        ) {
            val pctMatch = Regex("(\\d{1,3})").find(lower)?.value?.toIntOrNull()
            val action = when {
                lower.contains("অটো") || lower.contains("auto") -> "auto"
                lower.contains("সর্বোচ্চ") || lower.contains("ফুল") || lower.contains("max") -> "max"
                lower.contains("বাড়া") || lower.contains("বেশি") || lower.contains("up") -> "up"
                lower.contains("কমা") || lower.contains("কম") || lower.contains("dim") || lower.contains("down") -> "down"
                pctMatch != null -> "set"
                else -> "on"
            }
            return OfflineCommandIntent.ScreenBrightness(action, pctMatch?.coerceIn(5, 100))
        }
        if (lower.contains("স্ক্রিনশট") || lower.contains("screenshot")) {
            return OfflineCommandIntent.PhoneQuickControl("screenshot")
        }
        if (lower.contains("স্ক্রিন লক") || lower.contains("lock screen")) {
            return OfflineCommandIntent.PhoneQuickControl("lock_screen")
        }
        if (lower.contains("কুইক সেটিং") || lower.contains("quick settings")) {
            return OfflineCommandIntent.PhoneQuickControl("quick_settings")
        }

        // 10. Media playback
        when {
            lower.contains("গান থামাও") || lower.contains("ভিডিও থামাও") || lower.contains("মিউজিক থামাও") || lower == "pause" ->
                return OfflineCommandIntent.MediaPlayback("pause")
            lower.contains("পরের গান") || lower.contains("নেক্সট গান") ->
                return OfflineCommandIntent.MediaPlayback("next")
            (lower.contains("গান") || lower.contains("মিউজিক")) &&
                (lower.contains("প্লে") || lower.contains("চালাও") || lower.contains("বাজাও")) ->
                return OfflineCommandIntent.MediaPlayback("play")
        }

        // 11. Settings (app vs phone)
        if (lower.contains("বৃষ্টির সেটিং") || lower.contains("নায়রার সেটিং") || lower.contains("নাইরার সেটিং") || lower.contains("অ্যাপ সেটিং")) {
            return OfflineCommandIntent.OpenSettings(appSettings = true)
        }
        if ((lower.contains("সেটিংস") || lower.contains("সেটিং") || lower.contains("settings")) &&
            (lower.contains("খোল") || lower.contains("খুল") || lower.contains("ওপেন") || lower.contains("open") || lower.contains("দেখা") || lower.length <= 22)
        ) {
            return OfflineCommandIntent.OpenSettings(appSettings = false)
        }

        // 12. Dedicated quick apps & video editors
        val isOpenVerb = hasOpenVerb(lower)
        val isBareSingleAppCommand = text.split(Regex("\\s+")).size <= 3 && !text.contains("?") && !text.contains("কী") && !text.contains("কি")

        if ((lower.contains("ক্যাপকাট") || lower.contains("capcut")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenVideoEditor("CapCut")
        }
        if ((lower.contains("ইনশট") || lower.contains("inshot")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenVideoEditor("InShot")
        }
        if ((lower.contains("কাইনমাস্টার") || lower.contains("kinemaster")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenVideoEditor("KineMaster")
        }
        if ((lower.contains("vn editor") || lower.contains("ভিএন অ্যাপ")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenVideoEditor("VN")
        }

        if ((lower.contains("ইউটিউব") || lower.contains("youtube")) && (isOpenVerb || isBareSingleAppCommand)) {
            val query = stripOpenVerbs(
                text.replace("ইউটিউব", "", ignoreCase = true)
                    .replace("youtube", "", ignoreCase = true)
            )
            return OfflineCommandIntent.OpenYouTube(query)
        }
        if ((lower.contains("ক্যামেরা") || lower.contains("camera")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenCamera
        }
        if ((lower.contains("গ্যালারি") || lower.contains("gallery")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenGallery
        }
        if ((lower.contains("ক্যালকুলেটর") || lower.contains("calculator")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenCalculator
        }
        if ((lower.contains("প্লে স্টোর") || lower.contains("play store")) && (isOpenVerb || isBareSingleAppCommand)) {
            return OfflineCommandIntent.OpenPlayStore
        }

        // 13. Known app names (even if user omits "খোলো" or adds it) — don't hijack message-sending prompts!
        val isMessagingPrompt = lower.contains("মেসেজ") || lower.contains("ভয়েস") || lower.contains("ভয়েস") ||
            lower.contains("পাঠাও") || lower.contains("লেখো") || lower.contains("বলো")
        if (!isMessagingPrompt && (isOpenVerb || isBareSingleAppCommand)) {
            val matchedKnown = KNOWN_OPEN_APPS.firstOrNull { (token, _) -> lower.contains(token) }
            if (matchedKnown != null) {
                return OfflineCommandIntent.OpenApp(matchedKnown.second)
            }
        }

        // 14. Generic "অ্যাপ খোলো / <app name> open / <app name> ওপেন করো"
        if (isOpenVerb) {
            val candidate = stripOpenVerbs(text)
            if (candidate.isNotBlank() && !isGenericQuestion(candidate)) {
                return OfflineCommandIntent.OpenApp(candidate)
            }
        }

        // 15. Offline Battery / Time / Date / Offline Math
        if (lower.contains("ব্যাটারি") || lower.contains("চার্জ কত") || lower.contains("battery")) {
            return OfflineCommandIntent.GetBattery
        }
        if (lower.contains("কয়টা বাজে") || lower.contains("কয়টা বাজে") || lower.contains("এখন সময়") ||
            lower.contains("এখন সময়") || lower == "সময়" || lower == "সময়" || lower == "time" ||
            lower.contains("what time")
        ) {
            return OfflineCommandIntent.GetTime
        }
        if (lower.contains("আজকের তারিখ") || lower.contains("তারিখ কত") || lower.contains("আজ কী বার") ||
            lower.contains("আজ কি বার") || lower == "তারিখ" || lower == "date"
        ) {
            return OfflineCommandIntent.GetDate
        }
        if (looksLikeMathExpression(text)) {
            return OfflineCommandIntent.CalculateMath(text)
        }

        return null
    }

    suspend fun tryExecute(
        rawText: String,
        ownerName: String,
        executor: DeviceActionExecutor
    ): String? {
        val intent = parseIntent(rawText) ?: return null
        val owner = ownerName.trim().ifBlank { "বস" }

        suspend fun runTool(name: String, args: Map<String, JsonPrimitive> = emptyMap()): JsonObject? =
            runCatching { executor.execute(name, args) }.getOrNull()

        fun isOk(res: JsonObject?): Boolean =
            res?.get("success")?.jsonPrimitive?.booleanOrNull == true ||
                res?.get("success")?.jsonPrimitive?.contentOrNull == "true"

        return when (intent) {
            OfflineCommandIntent.ExitApp -> {
                val res = runTool("goToHomeScreen")
                if (isOk(res)) "অ্যাপ থেকে বের হয়ে হোম স্ক্রিনে নিয়ে এসেছি $owner!"
                else "অ্যাপ থেকে বের হওয়া যায়নি $owner।"
            }
            OfflineCommandIntent.GoHome -> {
                val res = runTool("goToHomeScreen")
                if (isOk(res)) "হোম স্ক্রিনে নিয়ে এসেছি $owner!"
                else "হোম স্ক্রিনে যাওয়া যায়নি $owner।"
            }
            OfflineCommandIntent.GoBack -> {
                val res = runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("back")))
                if (isOk(res)) "পিছনে এসেছি $owner!"
                else "ব্যাক করতে Accessibility থেকে Brsti Ai চালু করুন $owner, অথবা \"হোম স্ক্রিনে যাও\" বলুন।"
            }
            OfflineCommandIntent.ReturnToNaira -> {
                runTool("returnToBrstiApp")
                "বৃষ্টি অ্যাপে ফিরে এসেছি $owner!"
            }
            OfflineCommandIntent.OpenRecents -> {
                val res = runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("recents")))
                if (isOk(res)) "রিসেন্ট অ্যাপ দেখিয়েছি $owner!"
                else "রিসেন্ট খুলতে Accessibility থেকে Brsti Ai চালু করুন $owner।"
            }
            is OfflineCommandIntent.OpenVideoEditor -> {
                val res = runTool("openVideoEditor", mapOf("editorName" to JsonPrimitive(intent.editorName)))
                if (isOk(res)) "এই যে $owner, ${intent.editorName.ifBlank { "ভিডিও এডিটর" }} খুলে দিয়েছি!"
                else "${intent.editorName} অ্যাপটি ফোনে ইনস্টল করা নেই $owner।"
            }
            is OfflineCommandIntent.OpenYouTube -> {
                val args = if (intent.searchQuery.isBlank()) emptyMap() else mapOf("searchQuery" to JsonPrimitive(intent.searchQuery))
                val res = runTool("openYouTube", args)
                if (isOk(res)) "এই যে $owner, YouTube খুলে দিয়েছি!"
                else "YouTube অ্যাপটা ফোনে খুঁজে পাইনি $owner।"
            }
            OfflineCommandIntent.OpenCamera -> {
                val res = runTool("openCamera")
                if (isOk(res)) "ক্যামেরা খুলে দিয়েছি $owner!"
                else "ক্যামেরা খোলা যায়নি $owner।"
            }
            OfflineCommandIntent.OpenGallery -> {
                val res = runTool("openGallery")
                if (isOk(res)) "গ্যালারি খুলে দিয়েছি $owner!"
                else "গ্যালারি অ্যাপ খোলা যায়নি $owner।"
            }
            OfflineCommandIntent.OpenCalculator -> {
                val res = runTool("openCalculator")
                if (isOk(res)) "ক্যালকুলেটর খুলে দিয়েছি $owner!"
                else "ক্যালকুলেটর অ্যাপ খুঁজে পাইনি $owner।"
            }
            OfflineCommandIntent.OpenPlayStore -> {
                val res = runTool("openPlayStore", mapOf("query" to JsonPrimitive("")))
                if (isOk(res)) "Play Store খুলে দিয়েছি $owner!"
                else "Play Store খোলা যায়নি $owner।"
            }
            is OfflineCommandIntent.OpenSettings -> {
                if (intent.appSettings) {
                    runTool("openAppSettings")
                    "বৃষ্টির সেটিংস খুলে দিয়েছি $owner!"
                } else {
                    runTool("openSettings")
                    "ফোনের সেটিংস খুলে দিয়েছি $owner!"
                }
            }
            is OfflineCommandIntent.OpenApp -> {
                val res = runTool("openApp", mapOf("appNameOrPackage" to JsonPrimitive(intent.appQuery)))
                if (isOk(res)) "এই যে $owner, ${intent.appQuery} খুলে দিয়েছি!"
                else "${intent.appQuery} অ্যাপটা ফোনে খুঁজে পাইনি $owner।"
            }
            is OfflineCommandIntent.ScrollScreen -> {
                val res = runTool("scrollScreen", mapOf("direction" to JsonPrimitive(intent.direction)))
                if (isOk(res)) {
                    when (intent.direction) {
                        "up" -> "উপরে স্ক্রল করেছি $owner!"
                        "right" -> "ডানে সোয়াইপ করেছি $owner!"
                        "left" -> "বামে সোয়াইপ করেছি $owner!"
                        else -> "নিচে স্ক্রল করেছি $owner!"
                    }
                } else {
                    "স্ক্রল চালাতে Accessibility থেকে Brsti Ai চালু করুন $owner।"
                }
            }
            is OfflineCommandIntent.ToggleFlashlight -> {
                val res = runTool("toggleFlashlight", mapOf("enabled" to JsonPrimitive(intent.enabled)))
                if (isOk(res)) {
                    if (intent.enabled) "টর্চলাইট অন করে দিয়েছি $owner!" else "টর্চলাইট বন্ধ করে দিয়েছি $owner!"
                } else {
                    "ফোনের টর্চলাইট নিয়ন্ত্রণ করা যায়নি $owner।"
                }
            }
            is OfflineCommandIntent.AdjustVolume -> {
                runTool("adjustVolume", mapOf("action" to JsonPrimitive(intent.action)))
                "ভলিউম ঠিক করে দিয়েছি $owner!"
            }
            is OfflineCommandIntent.ScreenBrightness -> {
                val args = buildMap {
                    put("action", JsonPrimitive(intent.action))
                    intent.percent?.let { put("brightnessPercent", JsonPrimitive(it)) }
                }
                val res = runTool("controlScreenLight", args)
                res?.get("message")?.jsonPrimitive?.contentOrNull ?: "স্ক্রিনের আলো ঠিক করে দিয়েছি $owner!"
            }
            is OfflineCommandIntent.RingerMode -> {
                val res = runTool("executePhoneControl", mapOf("command" to JsonPrimitive(intent.mode)))
                if (isOk(res)) res?.get("message")?.jsonPrimitive?.contentOrNull ?: "রিংগার মোড পরিবর্তন করেছি $owner!"
                else "রিংগার মোড পরিবর্তনে DND অনুমতি লাগবে $owner।"
            }
            is OfflineCommandIntent.MediaPlayback -> {
                runTool("controlMediaPlayback", mapOf("command" to JsonPrimitive(intent.command)))
                when (intent.command) {
                    "pause" -> "মিডিয়া পজ করে দিয়েছি $owner!"
                    "next" -> "পরের ট্র্যাকে যাচ্ছি $owner!"
                    else -> "মিডিয়া প্লে করেছি $owner!"
                }
            }
            is OfflineCommandIntent.PhoneQuickControl -> {
                val res = if (intent.command == "notifications") {
                    runTool("performSystemNavigation", mapOf("action" to JsonPrimitive("notifications")))
                } else {
                    runTool("executePhoneControl", mapOf("command" to JsonPrimitive(intent.command)))
                }
                if (isOk(res)) res?.get("message")?.jsonPrimitive?.contentOrNull ?: "কাজটা করে দিয়েছি $owner!"
                else "এই কন্ট্রোলের জন্য Accessibility থেকে Brsti Ai চালু করুন $owner।"
            }
            OfflineCommandIntent.GetBattery -> {
                val res = runTool("getBatteryLevel")
                val pct = res?.get("batteryPercent")?.jsonPrimitive?.contentOrNull ?: "?"
                "ফোনের চার্জ এখন $pct% আছে $owner!"
            }
            OfflineCommandIntent.GetTime -> {
                val res = runTool("getCurrentDateTime")
                val time = res?.get("time")?.jsonPrimitive?.contentOrNull ?: ""
                "এখন সময় $time $owner!"
            }
            OfflineCommandIntent.GetDate -> {
                val res = runTool("getCurrentDateTime")
                val date = res?.get("date")?.jsonPrimitive?.contentOrNull ?: ""
                "আজকের তারিখ $date $owner!"
            }
            is OfflineCommandIntent.CalculateMath -> {
                val res = runTool("calculateMath", mapOf("expression" to JsonPrimitive(intent.expression)))
                val formatted = res?.get("formatted")?.jsonPrimitive?.contentOrNull
                    ?: res?.get("result")?.jsonPrimitive?.contentOrNull
                if (!formatted.isNullOrBlank()) "উত্তর হলো: $formatted ($owner)।"
                else null
            }
        }
    }

    private fun hasOpenVerb(lower: String): Boolean {
        return lower.contains("খোলো") || lower.contains("খুলো") || lower.contains("খোল") ||
            lower.contains("ওপেন") || lower.contains("চালু কর") || lower.contains("অন কর") ||
            lower.startsWith("open ") || lower.contains(" open ") || lower.endsWith(" open") ||
            lower.startsWith("launch ") || lower.contains(" launch ") ||
            lower.startsWith("start ")
    }

    private fun stripOpenVerbs(input: String): String {
        return input
            .replace("ওপেন করে দাও", "")
            .replace("ওপেন করো", "")
            .replace("ওপেন কর", "")
            .replace("ওপেন", "")
            .replace("খুলে দাও", "")
            .replace("খোলো", "")
            .replace("খুলো", "")
            .replace("খোল", "")
            .replace("চালু করে দাও", "")
            .replace("চালু করো", "")
            .replace("চালু কর", "")
            .replace("অন করো", "")
            .replace("অন কর", "")
            .replace("অ্যাপটি", "")
            .replace("অ্যাপটা", "")
            .replace("অ্যাপ", "")
            .replace(Regex("\\b(open|launch|start|app|please)\\b", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun isGenericQuestion(candidate: String): Boolean {
        val lower = candidate.lowercase()
        return lower.contains("?") || lower.contains("কেন") || lower.contains("কিভাবে") || lower.contains("কীভাবে")
    }

    private fun looksLikeMathExpression(text: String): Boolean {
        val normalized = text
            .replace('০', '0').replace('১', '1').replace('২', '2')
            .replace('৩', '3').replace('৪', '4').replace('৫', '5')
            .replace('৬', '6').replace('৭', '7').replace('৮', '8')
            .replace('৯', '9')
        val hasDigits = normalized.any { it.isDigit() }
        val hasOp = normalized.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '×' || it == '÷' } ||
            normalized.contains("যোগ") || normalized.contains("বিয়োগ") || normalized.contains("বিয়োগ") ||
            normalized.contains("গুণ") || normalized.contains("ভাগ")
        return hasDigits && hasOp && normalized.length <= 60
    }
}
