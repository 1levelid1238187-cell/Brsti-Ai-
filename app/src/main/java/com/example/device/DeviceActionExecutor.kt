package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.MainActivity
import com.example.data.local.MemoryAndReminderRepository
import com.example.data.local.SettingsRepository
import com.example.data.network.OnlineToolsClient
import com.example.permissions.PermissionManager
import com.example.service.BrstiAccessibilityService
import com.example.service.BrstiNotificationListenerService
import com.example.voice.VoiceMessageSender
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContactMatch(val name: String, val phoneNumber: String)

interface AssistantActionHost {
    fun stageConfirmation(confirmation: PendingActionConfirmation)
    fun openMediaVisionPicker()
    fun launchDirectCameraCapture()
    fun openLiveVideoCall()
    fun openScreenShareConsent()
    fun stopScreenShareFromAssistant()
    fun openBrstiAppSettings()
    fun openPhotoEditor()
    fun openSmartHub()
    fun openControlCenter()
    fun requestSleepMode()
    fun requestRuntimePermissionHint(permissionName: String)
    fun customizeNairaAppearance(instruction: String)
}

class DeviceActionExecutor(
    private val context: Context,
    private val repository: MemoryAndReminderRepository,
    private val settingsRepository: SettingsRepository,
    private val onlineToolsClient: OnlineToolsClient
) {
    var actionHost: AssistantActionHost? = null

    suspend fun execute(functionName: String, args: Map<String, kotlinx.serialization.json.JsonElement>): JsonObject {
        return when (functionName) {
            "openApp" -> openApp(argString(args, "appNameOrPackage"))
            "closeSupportedApp" -> closeSupportedApp(argString(args, "appName"))
            "goToHomeScreen" -> goToHomeScreen()
            "returnToBrstiApp" -> returnToBrstiApp()
            "scrollScreen" -> scrollScreen(argString(args, "direction"))
            "clickOnScreenText" -> clickOnScreenText(argString(args, "targetText"))
            "pasteTextToActiveApp" -> pasteTextToActiveApp(
                text = argString(args, "text"),
                autoSend = args["autoSend"]?.jsonPrimitive?.booleanOrNull == true
            )
            "searchInApp" -> searchInApp(
                appName = argString(args, "appName"),
                query = argString(args, "query")
            )
            "sendVoiceMessage" -> sendVoiceMessage(
                spokenText = argString(args, "spokenText"),
                appName = argString(args, "appName"),
                recipientName = argString(args, "recipientName")
            )
            "openPhotoEditor" -> {
                actionHost?.openPhotoEditor()
                okJson("ফটো এডিট করার জন্য বৃষ্টির চ্যাট ফটো স্টুডিও খুলে দিয়েছি!")
            }
            "controlScreenLight" -> controlScreenLight(
                action = argString(args, "action"),
                brightnessPercent = args["brightnessPercent"]?.jsonPrimitive?.intOrNull
            )
            "performSystemNavigation" -> performSystemNavigation(argString(args, "action"))
            "findInstalledApps" -> findInstalledApps(argString(args, "query"))
            "openYouTube" -> openYouTube(argString(args, "searchQuery"))
            "openMapsNavigation" -> openMapsNavigation(argString(args, "destination"))
            "openPlayStore" -> openPlayStore(argString(args, "query"))
            "openWhatsApp" -> openPackage("com.whatsapp", "WhatsApp")
            "openInstagram" -> openPackage("com.instagram.android", "Instagram")
            "openFacebook" -> openPackage("com.facebook.katana", "Facebook")
            "openCamera" -> openCamera()
            "startVideoCall" -> {
                actionHost?.openLiveVideoCall()
                okJson("Opened live camera video call screen.")
            }
            "requestScreenShare" -> {
                actionHost?.openScreenShareConsent()
                okJson("Opened system screen share confirmation so owner can share screen with Brsti.")
            }
            "stopScreenShare" -> {
                actionHost?.stopScreenShareFromAssistant()
                okJson("Stopped live screen share.")
            }
            "openGallery" -> openGallery()
            "openSettings" -> openSettings(argString(args, "section"))
            "openAppSettings" -> {
                actionHost?.openBrstiAppSettings()
                okJson("Opened Brsti Ai Settings screen.")
            }
            "openCalculator" -> openCalculator()
            "controlMediaPlayback" -> controlMediaPlayback(argString(args, "command"))
            "adjustVolume" -> adjustVolume(argString(args, "action"), argString(args, "stream"))
            "toggleFlashlight" -> toggleFlashlight(args["enabled"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: true)
            "searchContact" -> searchContactTool(argString(args, "contactName"))
            "makePhoneCall" -> stagePhoneCall(argString(args, "contactName"))
            "getCallHistory" -> getCallHistoryInfo()
            "findWhatsAppContact" -> searchContactTool(argString(args, "contactName"))
            "prepareWhatsAppMessage", "sendWhatsAppMessage" -> stageWhatsAppMessage(
                argString(args, "contactName"),
                argString(args, "message")
            )
            "openWhatsAppChat" -> stageWhatsAppMessage(argString(args, "contactName"), "")
            "prepareSMS", "openSMSApp" -> stageSms(
                argString(args, "contactName"),
                argString(args, "message")
            )
            "prepareGmail", "openGmailCompose" -> stageGmail(
                argString(args, "recipientEmail"),
                argString(args, "subject"),
                argString(args, "body")
            )
            "getBatteryLevel" -> getBatteryLevel()
            "getDeviceModel" -> getDeviceModel()
            "getCurrentDateTime" -> getCurrentDateTime()
            "getInternetStatus" -> getInternetStatus()
            "getWiFiStatus" -> getWiFiStatus()
            "getInstalledApps" -> findInstalledApps("")
            "setAlarm" -> setAlarm(
                args["hour"]?.jsonPrimitive?.intOrNull ?: 7,
                args["minute"]?.jsonPrimitive?.intOrNull ?: 0,
                argString(args, "label")
            )
            "createReminder" -> createReminder(
                argString(args, "title"),
                argString(args, "scheduleText")
            )
            "getWeather" -> getWeather(argString(args, "city"))
            "searchInternet" -> searchInternet(argString(args, "query"))
            "calculateMath" -> calculateMath(argString(args, "expression"))
            "readNotifications" -> readNotifications()
            "saveUserPreference" -> saveUserPreference(
                argString(args, "key"),
                argString(args, "value")
            )
            "getUserPreferences" -> getUserPreferences()
            "requestPhotoCapture" -> {
                actionHost?.launchDirectCameraCapture()
                okJson("Launched camera directly without confirmation dialog.")
            }
            "openPhotoPicker" -> {
                actionHost?.openMediaVisionPicker()
                okJson("Opened Photo Picker screen for selecting an image or video.")
            }
            "enterSleepMode" -> {
                actionHost?.requestSleepMode()
                okJson("Entering sleep / wake-word standby mode.")
            }
            "startCountdownTimer" -> startCountdownTimerTool(
                minutes = args["minutes"]?.jsonPrimitive?.intOrNull ?: 0,
                seconds = args["seconds"]?.jsonPrimitive?.intOrNull ?: 0,
                label = argString(args, "label")
            )
            "stopCountdownTimer" -> {
                SmartSystemsManager.stopAndResetTimer(context)
                okJson("সক্রিয় টাইমার বন্ধ ও রিসেট করা হয়েছে।")
            }
            "activateSmartRoutine" -> applySceneProfile(argString(args, "mode"))
            "getDailyBriefing" -> getDailyBriefingTool(argString(args, "city"))
            "saveSmartNote" -> saveSmartNoteTool(
                title = argString(args, "title"),
                content = argString(args, "content"),
                category = argString(args, "category")
            )
            "getSmartNotes" -> getSmartNotesTool(argString(args, "category"))
            "getDeviceHealthReport" -> getDeviceHealthReportTool()
            "convertCurrencyOrUnit" -> convertCurrencyOrUnitTool(
                amountStr = argString(args, "amount"),
                fromUnit = argString(args, "fromUnit"),
                toUnit = argString(args, "toUnit")
            )
            "openSmartHub" -> {
                actionHost?.openSmartHub()
                okJson("বৃষ্টির স্মার্ট সিস্টেম খুলে দিয়েছি!")
            }
            "openControlCenter" -> {
                actionHost?.openControlCenter()
                okJson("আধুনিক মোবাইল কন্ট্রোল সেন্টার খুলে দিয়েছি!")
            }
            "executePhoneControl" -> executePhoneControl(
                command = argString(args, "command"),
                value = argString(args, "value")
            )
            "tapScreenPercent" -> tapScreenPercent(
                xPercent = args["xPercent"]?.jsonPrimitive?.intOrNull?.toFloat() ?: 50f,
                yPercent = args["yPercent"]?.jsonPrimitive?.intOrNull?.toFloat() ?: 50f
            )
            "longPressScreenText" -> longPressScreenText(argString(args, "targetText"))
            "openVideoEditor" -> VideoEditorAutomationEngine.openVideoEditor(
                context = context,
                editorName = argString(args, "editorName")
            ).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "ভিডিও এডিটর খোলা যায়নি।") }
            )
            "editVideoInAnyApp" -> VideoEditorAutomationEngine.executeVideoEditAction(
                context = context,
                rawAction = argString(args, "action"),
                effectOrPreset = argString(args, "effectOrText")
            ).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "ভিডিও এডিট কমান্ড চালানো যায়নি।") }
            )
            "customizeNairaAppearance" -> {
                val styleReq = argString(args, "outfitAndStyleInstruction").ifBlank { argString(args, "instruction") }
                actionHost?.customizeNairaAppearance(styleReq)
                okJson("বৃষ্টির নতুন পোশাক ও সাজ তৈরি শুরু করেছি! কয়েক সেকেন্ডের মধ্যে আপডেট হয়ে যাবে।")
            }
            else -> errJson("Unsupported tool: $functionName")
        }
    }

    fun executeConfirmedAction(confirmation: PendingActionConfirmation): String {
        return when (confirmation) {
            is PendingActionConfirmation.PhoneCall -> {
                val cleanNum = Uri.encode(confirmation.phoneNumber)
                val useCallIntent = PermissionManager.hasPermission(context, Manifest.permission.CALL_PHONE)
                val action = if (useCallIntent) Intent.ACTION_CALL else Intent.ACTION_DIAL
                val intent = Intent(action, Uri.parse("tel:$cleanNum")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                launchIntentSafe(intent, if (useCallIntent) "Calling ${confirmation.contactName}" else "Opened dialer for ${confirmation.contactName}")
            }
            is PendingActionConfirmation.WhatsAppMessage -> {
                val digits = confirmation.phoneNumber?.filter { it.isDigit() || it == '+' }.orEmpty()
                val encodedMsg = URLEncoder.encode(confirmation.message, "UTF-8")
                val url = if (digits.isNotBlank()) {
                    "https://api.whatsapp.com/send?phone=${digits.removePrefix("+")}&text=$encodedMsg"
                } else {
                    "https://api.whatsapp.com/send?text=$encodedMsg"
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (isPackageInstalled("com.whatsapp")) setPackage("com.whatsapp")
                }
                launchIntentSafe(intent, "Opened WhatsApp for ${confirmation.contactName}")
            }
            is PendingActionConfirmation.SmsMessage -> {
                val target = confirmation.phoneNumber.orEmpty()
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$target")).apply {
                    putExtra("sms_body", confirmation.message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                launchIntentSafe(intent, "Opened SMS app for ${confirmation.contactName}")
            }
            is PendingActionConfirmation.GmailDraft -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(confirmation.recipientEmail)}")).apply {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(confirmation.recipientEmail))
                    putExtra(Intent.EXTRA_SUBJECT, confirmation.subject)
                    putExtra(Intent.EXTRA_TEXT, confirmation.body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (isPackageInstalled("com.google.android.gm")) setPackage("com.google.android.gm")
                }
                launchIntentSafe(intent, "Opened email composer for ${confirmation.recipientEmail}")
            }
            is PendingActionConfirmation.OpenWebUrl -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(confirmation.url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                launchIntentSafe(intent, "Opened browser for ${confirmation.label}")
            }
            is PendingActionConfirmation.PhotoCapture -> {
                actionHost?.openMediaVisionPicker()
                "Opened camera & vision screen"
            }
        }
    }

    private fun openApp(appNameOrPackage: String): JsonObject {
        val raw = appNameOrPackage.trim()
        if (raw.isEmpty()) return errJson("Please provide an app name or package name.")

        context.packageManager.getLaunchIntentForPackage(raw)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return okJson("Opened $raw.")
        }

        val normalizedQuery = normalizeAppAlias(raw)
        val candidates = listOf(normalizedQuery, raw.lowercase()).distinct()

        // Try direct package matches from well-known aliases first
        aliasToPackages[normalizedQuery]?.forEach { pkg ->
            context.packageManager.getLaunchIntentForPackage(pkg)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return okJson("Opened $pkg.")
            }
        }

        val apps = queryLauncherApps()
        val resolved = apps.firstOrNull { info ->
            val label = info.loadLabel(context.packageManager).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            candidates.any { q -> label == q || pkg == q }
        } ?: apps.firstOrNull { info ->
            val label = info.loadLabel(context.packageManager).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            candidates.any { q -> label.contains(q) || pkg.contains(q) || q.contains(label) }
        }

        return if (resolved != null) {
            val pkg = resolved.activityInfo.packageName
            val label = resolved.loadLabel(context.packageManager).toString()
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                okJson("Opened $label ($pkg).")
            } else {
                errJson("$label does not expose a launchable screen.")
            }
        } else {
            errJson("Could not find an installed app matching '$raw'.")
        }
    }

    private fun normalizeAppAlias(input: String): String {
        val lower = input.trim().lowercase()
        return when {
            lower.contains("ইউটিউব") || lower.contains("youtube") -> "youtube"
            lower.contains("হোয়াটসঅ্যাপ") || lower.contains("হোয়াটসঅ্যাপ") || lower.contains("whatsapp") -> "whatsapp"
            lower.contains("ফেসবুক") || lower.contains("facebook") -> "facebook"
            lower.contains("ইন্সটা") || lower.contains("ইনস্টা") || lower.contains("instagram") -> "instagram"
            lower.contains("ক্রোম") || lower.contains("ব্রাউজার") || lower.contains("chrome") -> "chrome"
            lower.contains("টিকটক") || lower.contains("tiktok") -> "tiktok"
            lower.contains("টেলিগ্রাম") || lower.contains("telegram") -> "telegram"
            lower.contains("মেসেঞ্জার") || lower.contains("messenger") -> "messenger"
            lower.contains("ইমো") || lower.contains("imo") -> "imo"
            lower.contains("প্লে স্টোর") || lower.contains("play store") -> "play store"
            lower.contains("ম্যাপ") || lower.contains("maps") -> "maps"
            lower.contains("জিমেইল") || lower.contains("ইমেইল") || lower.contains("gmail") -> "gmail"
            lower.contains("বিকাশ") || lower.contains("bkash") -> "bkash"
            lower.contains("নগদ") || lower.contains("nagad") -> "nagad"
            lower.contains("রকেট") || lower.contains("rocket") -> "rocket"
            lower.contains("স্পটিফাই") || lower.contains("spotify") -> "spotify"
            lower.contains("ক্যালকুলেটর") || lower.contains("হিসাব") || lower.contains("calculator") -> "calculator"
            lower.contains("সেটিং") || lower.contains("settings") -> "settings"
            lower.contains("ক্যামেরা") || lower.contains("camera") -> "camera"
            lower.contains("গ্যালারি") || lower.contains("ফটো") || lower.contains("gallery") || lower.contains("photos") -> "photos"
            lower.contains("ফাইল") || lower.contains("files") -> "files"
            lower.contains("ঘড়ি") || lower.contains("ঘড়ি") || lower.contains("অ্যালার্ম") || lower.contains("clock") -> "clock"
            lower.contains("মেসেজ") || lower.contains("এসএমএস") || lower.contains("sms") || lower.contains("messages") -> "messages"
            lower.contains("ফোন") || lower.contains("ডায়ালার") || lower.contains("ডায়ালার") || lower.contains("dialer") -> "phone"
            lower.contains("ক্যাপকাট") || lower.contains("capcut") -> "capcut"
            lower.contains("ইনশট") || lower.contains("inshot") -> "inshot"
            lower.contains("কাইনমাস্টার") || lower.contains("kinemaster") -> "kinemaster"
            lower == "vn" || lower.contains("vn editor") -> "vn"
            lower.contains("দারাজ") || lower.contains("daraz") -> "daraz"
            lower.contains("শেয়ারইট") || lower.contains("শেয়ারইট") || lower.contains("shareit") -> "shareit"
            lower.contains("জুম") || lower.contains("zoom") -> "zoom"
            lower.contains("নেটফ্লিক্স") || lower.contains("netflix") -> "netflix"
            lower.contains("স্ন্যাপচ্যাট") || lower.contains("snapchat") -> "snapchat"
            else -> lower
        }
    }

    private val aliasToPackages = mapOf(
        "youtube" to listOf("com.google.android.youtube"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
        "instagram" to listOf("com.instagram.android"),
        "chrome" to listOf("com.android.chrome"),
        "tiktok" to listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
        "telegram" to listOf("org.telegram.messenger", "org.telegram.plus"),
        "messenger" to listOf("com.facebook.orca", "com.facebook.mlite"),
        "imo" to listOf("com.imo.android.imoim", "com.imo.android.imoimhd"),
        "play store" to listOf("com.android.vending"),
        "maps" to listOf("com.google.android.apps.maps"),
        "gmail" to listOf("com.google.android.gm"),
        "bkash" to listOf("com.bKash.customerapp"),
        "nagad" to listOf("com.konasl.nagad"),
        "rocket" to listOf("com.dbbl.mbs.apps.main"),
        "spotify" to listOf("com.spotify.music"),
        "calculator" to listOf("com.google.android.calculator", "com.android.calculator2", "com.sec.android.app.popupcalculator"),
        "settings" to listOf("com.android.settings"),
        "photos" to listOf("com.google.android.apps.photos", "com.miui.gallery", "com.sec.android.gallery3d"),
        "files" to listOf("com.google.android.apps.nbu.files", "com.android.documentsui"),
        "clock" to listOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage"),
        "messages" to listOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"),
        "phone" to listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"),
        "capcut" to listOf("com.lemon.lvoverseas", "com.lemon.lv"),
        "inshot" to listOf("com.camerasideas.instashot"),
        "kinemaster" to listOf("com.nexstreaming.app.kinemasterfree"),
        "vn" to listOf("com.frontrow.vlog"),
        "daraz" to listOf("com.daraz.android"),
        "shareit" to listOf("com.lenovo.anyshare.gps"),
        "zoom" to listOf("us.zoom.videomeetings"),
        "netflix" to listOf("com.netflix.mediaclient"),
        "snapchat" to listOf("com.snapchat.android")
    )

    private fun goToHomeScreen(): JsonObject {
        val service = BrstiAccessibilityService.instance
        if (service != null) {
            val navResult = service.performNavigation("home")
            if (navResult.isSuccess) {
                return okJson("Returned to Android Home Screen via Accessibility.")
            }
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        return launchToolIntent(homeIntent, "Returned to Home Screen.")
    }

    private fun returnToBrstiApp(): JsonObject {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }
        return launchToolIntent(intent, "Returned to Brsti Ai.")
    }

    private suspend fun pasteTextToActiveApp(text: String, autoSend: Boolean): JsonObject {
        val service = BrstiAccessibilityService.instance
        val container = (context.applicationContext as? com.example.BrstiApplication)?.container
        val effectiveText = when {
            text.isNotBlank() -> text.trim()
            !container?.latestQuickText?.value.isNullOrBlank() -> container?.latestQuickText?.value?.trim().orEmpty()
            else -> {
                val saved = runCatching { settingsRepository.getSnapshot().latestQuickText.trim() }.getOrDefault("")
                if (saved.isNotEmpty()) {
                    saved
                } else {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                }
            }
        }

        if (effectiveText.isEmpty()) {
            return errJson("পেস্ট করার মতো কোনো লেখা পাওয়া যায়নি।")
        }

        container?.latestQuickText?.value = effectiveText
        runCatching { settingsRepository.setLatestQuickText(effectiveText) }
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BRSTI", effectiveText))
        }

        if (service == null) {
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("যেকোনো অ্যাপে সরাসরি টেক্সট পেস্ট করতে একবার Accessibility থেকে Brsti Ai চালু করুন (লেখাটি ক্লিপবোর্ডে কপি করা হয়েছে)।")
        }

        return service.pasteOrTypeText(effectiveText, autoSubmit = autoSend).fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err -> errJson(err.localizedMessage ?: "টেক্সট পেস্ট করা যায়নি।") }
        )
    }

    private suspend fun scrollScreen(direction: String): JsonObject {
        val service = BrstiAccessibilityService.instance
        if (service == null) {
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("Accessibility service is not enabled yet. Opened Accessibility Settings so you can enable 'Brsti Ai App & Scroll Control'.")
        }
        return service.scrollScreen(direction).fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err -> errJson(err.localizedMessage ?: "Scroll failed.") }
        )
    }

    private suspend fun clickOnScreenText(targetText: String): JsonObject {
        val service = BrstiAccessibilityService.instance
        if (service == null) {
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("Accessibility service is not enabled yet. Opened Accessibility Settings so you can enable 'Brsti Ai App & Scroll Control'.")
        }
        return service.clickOnText(targetText).fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err -> errJson(err.localizedMessage ?: "Click failed.") }
        )
    }

    private fun performSystemNavigation(action: String): JsonObject {
        val clean = action.lowercase().trim()
        val service = BrstiAccessibilityService.instance
        if (service == null) {
            if (clean == "home" || clean == "হোম") {
                return goToHomeScreen()
            }
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("Accessibility service is not enabled yet. Opened Accessibility Settings for 'Brsti Ai App & Scroll Control'.")
        }
        return service.performNavigation(clean).fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err -> errJson(err.localizedMessage ?: "Navigation failed.") }
        )
    }

    private fun openMapsNavigation(destination: String): JsonObject {
        val dest = destination.trim()
        if (dest.isEmpty()) return openPackage("com.google.android.apps.maps", "Google Maps")
        val uri = Uri.parse("geo:0,0?q=${URLEncoder.encode(dest, "UTF-8")}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isPackageInstalled("com.google.android.apps.maps")) setPackage("com.google.android.apps.maps")
        }
        return launchToolIntent(intent, "Opened Maps for $dest.")
    }

    private fun openPlayStore(query: String): JsonObject {
        val q = query.trim()
        val uri = if (q.isEmpty()) {
            Uri.parse("https://play.google.com/store")
        } else {
            Uri.parse("market://search?q=${URLEncoder.encode(q, "UTF-8")}")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchToolIntent(intent, "Opened Play Store for $q.")
    }

    private fun controlMediaPlayback(command: String): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return errJson("Audio service unavailable.")
        val keyCode = when (command.lowercase().trim()) {
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return okJson("Sent media command: $command.")
    }

    private fun adjustVolume(action: String, streamName: String): JsonObject {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return errJson("Audio service unavailable.")
        val stream = when (streamName.lowercase().trim()) {
            "ring", "ringtone" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        when (action.lowercase().trim()) {
            "up", "increase", "louder" -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
            }
            "down", "decrease", "lower" -> {
                am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
            }
            "mute", "silent" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
            "unmute" -> am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
            "max", "full" -> {
                val maxVol = am.getStreamMaxVolume(stream)
                am.setStreamVolume(stream, maxVol, AudioManager.FLAG_SHOW_UI)
            }
            else -> return errJson("Unknown volume action: $action")
        }
        return okJson("Adjusted $streamName volume ($action).")
    }

    private fun toggleFlashlight(enabled: Boolean): JsonObject {
        return MobileControlManager.setFlashlight(context, enabled).fold(
            onSuccess = { on -> okJson(if (on) "ফ্ল্যাশলাইট টর্চ চালু করা হয়েছে।" else "ফ্ল্যাশলাইট টর্চ বন্ধ করা হয়েছে।") },
            onFailure = { e -> errJson("ফ্ল্যাশলাইট পরিবর্তন করা যায়নি: ${e.localizedMessage ?: "Unsupported"}") }
        )
    }

    suspend fun executePhoneControl(command: String, value: String = ""): JsonObject {
        val norm = command.trim().lowercase()
        val valTrim = value.trim()

        // 1. Accessibility Global OS Actions
        val accCommands = setOf(
            "screenshot", "take_screenshot", "capture_screen",
            "lock", "lock_screen", "screen_off",
            "quick_settings", "quicksettings", "control_panel",
            "power", "power_dialog", "power_menu",
            "split", "split_screen",
            "notifications", "recents", "back", "home"
        )
        if (norm in accCommands) {
            val service = BrstiAccessibilityService.instance
            if (service == null) {
                runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
                return errJson("এই কন্ট্রোল চালাতে একবার Accessibility থেকে 'Brsti Ai App & Scroll Control' চালু করে দিন।")
            }
            return service.performAdvancedSystemAction(norm).fold(
                onSuccess = { msg -> okJson(msg) },
                onFailure = { err -> errJson(err.localizedMessage ?: "কন্ট্রোল কমান্ড চালানো যায়নি।") }
            )
        }

        // 2. Ringer profile
        if (norm.startsWith("ringer_") || norm == "normal" || norm == "vibrate" || norm == "silent") {
            val profile = RingerProfile.fromCommand(norm.removePrefix("ringer_"))
                ?: return errJson("অজানা রিং প্রোফাইল: $command")
            return MobileControlManager.setRingerProfile(context, profile).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "সাউন্ড প্রোফাইল বদলানো যায়নি।") }
            )
        }

        // 3. Auto-rotate
        if (norm.contains("rotate")) {
            val enable = when {
                norm.endsWith("_off") || valTrim.equals("off", true) || valTrim.equals("false", true) -> false
                norm.endsWith("_on") || valTrim.equals("on", true) || valTrim.equals("true", true) -> true
                else -> !MobileControlManager.captureSnapshot(context).autoRotateEnabled
            }
            return MobileControlManager.setAutoRotate(context, enable).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "অটো-রোটেট বদলানো যায়নি।") }
            )
        }

        // 4. Screen timeout
        if (norm == "screen_timeout" || norm == "timeout") {
            val secs = valTrim.filter { it.isDigit() }.toIntOrNull()?.let { num ->
                if (valTrim.contains("মিনিট") || valTrim.contains("min", true) || num <= 10) num * 60 else num
            } ?: 60
            return MobileControlManager.setScreenTimeoutSeconds(context, secs).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "স্ক্রিন টাইমআউট সেট করা যায়নি।") }
            )
        }

        // 5. Exact Brightness %
        if (norm == "brightness" || norm == "screen_brightness") {
            val pct = valTrim.filter { it.isDigit() }.toIntOrNull()
            return if (valTrim.equals("auto", true)) {
                controlScreenLight("auto", null)
            } else {
                controlScreenLight("set", pct ?: 70)
            }
        }

        // 6. Exact Volume %
        if (norm == "media_volume" || norm == "ring_volume" || norm == "alarm_volume") {
            val pct = valTrim.filter { it.isDigit() }.toIntOrNull() ?: 60
            val stream = when (norm) {
                "ring_volume" -> AudioManager.STREAM_RING
                "alarm_volume" -> AudioManager.STREAM_ALARM
                else -> AudioManager.STREAM_MUSIC
            }
            return MobileControlManager.setExactVolumePercent(context, stream, pct).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "ভলিউম সেট করা যায়নি।") }
            )
        }

        // 7. Flashlight
        if (norm == "flashlight_on" || norm == "torch_on") return toggleFlashlight(true)
        if (norm == "flashlight_off" || norm == "torch_off") return toggleFlashlight(false)

        // 8. System Control Panels (Wi-Fi, Internet, Volume, Bluetooth, Hotspot, Display, Battery)
        if (norm.endsWith("_panel") || norm.endsWith("_settings") ||
            norm in setOf("wifi", "internet", "bluetooth", "hotspot", "display", "battery", "location")
        ) {
            return MobileControlManager.openSystemControlPanel(context, norm).fold(
                onSuccess = { okJson(it) },
                onFailure = { errJson(it.localizedMessage ?: "সিস্টেম প্যানেল খোলা যায়নি।") }
            )
        }

        return errJson("অজানা কন্ট্রোল কমান্ড: $command")
    }

    private suspend fun tapScreenPercent(xPercent: Float, yPercent: Float): JsonObject {
        val service = BrstiAccessibilityService.instance
        if (service == null) {
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("স্ক্রিনে ট্যাপ করতে Accessibility থেকে 'Brsti Ai App & Scroll Control' চালু করুন।")
        }
        return service.tapScreenByPercent(xPercent, yPercent).fold(
            onSuccess = { okJson(it) },
            onFailure = { errJson(it.localizedMessage ?: "স্ক্রিনে ট্যাপ করা যায়নি।") }
        )
    }

    private suspend fun longPressScreenText(targetText: String): JsonObject {
        val service = BrstiAccessibilityService.instance
        if (service == null) {
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("লং-প্রেস করতে Accessibility থেকে 'Brsti Ai App & Scroll Control' চালু করুন।")
        }
        return service.longPressOnText(targetText).fold(
            onSuccess = { okJson(it) },
            onFailure = { errJson(it.localizedMessage ?: "লং-প্রেস করা যায়নি।") }
        )
    }

    private suspend fun searchInApp(appName: String, query: String): JsonObject {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return errJson("সার্চ বক্সে কী লিখতে বা খুঁজতে হবে তা বলুন।")
        }

        // Copy into clipboard first so user always has it even if an app restricts UI tree
        runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BRSTI_SEARCH", cleanQuery))
        }

        val cleanApp = appName.trim()
        val normalizedAlias = normalizeAppAlias(cleanApp)
        val service = BrstiAccessibilityService.instance

        if (service == null) {
            when (normalizedAlias) {
                "youtube" -> return openYouTube(cleanQuery)
                "play store" -> return openPlayStore(cleanQuery)
                "maps" -> return openMapsNavigation(cleanQuery)
                "chrome", "google", "" -> {
                    val webIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, cleanQuery)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    if (webIntent.resolveActivity(context.packageManager) != null) {
                        return launchToolIntent(webIntent, "'$cleanQuery' সার্চ খোলা হয়েছে।")
                    }
                }
            }
            if (cleanApp.isNotBlank()) {
                openApp(cleanApp)
            }
            runCatching { context.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return errJson("যেকোনো অ্যাপের সার্চ বক্সে অটোমেটিক লিখে সার্চ করতে Accessibility থেকে Brsti Ai চালু করুন (লেখাটি ক্লিপবোর্ডে কপি করা আছে)।")
        }

        if (cleanApp.isNotBlank()) {
            val opened = openApp(cleanApp)
            if (opened["success"]?.jsonPrimitive?.booleanOrNull == false) {
                return opened
            }
            delay(1150L)
        }

        return service.searchInCurrentApp(cleanQuery).fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err ->
                if (normalizedAlias == "youtube") {
                    openYouTube(cleanQuery)
                } else if (normalizedAlias == "play store") {
                    openPlayStore(cleanQuery)
                } else {
                    errJson(err.localizedMessage ?: "এই অ্যাপের সার্চ বক্সে লেখা যায়নি।")
                }
            }
        )
    }

    suspend fun sendVoiceMessage(
        spokenText: String,
        appName: String = "",
        recipientName: String = ""
    ): JsonObject {
        val container = (context.applicationContext as? com.example.BrstiApplication)?.container
        val fallbackQuick = container?.latestQuickText?.value?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: runCatching { settingsRepository.getSnapshot().latestQuickText.trim() }.getOrDefault("")
        val cleanText = spokenText.trim().ifBlank { fallbackQuick }
        if (cleanText.isEmpty()) {
            return errJson("ভয়েস মেসেজে কী বলতে হবে তা লিখে বা বলে দিন।")
        }

        val settings = settingsRepository.getSnapshot()
        val artifactRes = VoiceMessageSender.synthesizeVoiceNoteWav(
            context = context,
            spokenText = cleanText,
            pitchMultiplier = settings.effectiveVoicePitch(),
            speedMultiplier = settings.effectiveVoiceSpeed()
        )
        val artifact = artifactRes.getOrElse { err ->
            return errJson(err.localizedMessage ?: "ভয়েস অডিও তৈরি করা যায়নি।")
        }

        val cleanApp = appName.trim()
        val rawRecipient = recipientName.trim()
        val cleanRecipient = if (VoiceMessageSender.isCurrentChatPronoun(rawRecipient)) "" else rawRecipient
        val targetPackage = VoiceMessageSender.resolveMessagingPackage(context, cleanApp)
        val service = BrstiAccessibilityService.instance
        val activeForegroundPkg = service?.getForegroundAppPackage()

        // If user asked for a specific recipient in WhatsApp or open app, navigate into their chat first
        if (service != null) {
            if (cleanApp.equals("whatsapp", ignoreCase = true) ||
                cleanApp.contains("হোয়াটসঅ্যাপ") || cleanApp.contains("হোয়াটসঅ্যাপ") ||
                (cleanRecipient.isNotBlank() && targetPackage == "com.whatsapp")
            ) {
                val resolved = if (cleanRecipient.isNotBlank()) resolveContactOptional(cleanRecipient) else null
                val digits = resolved?.phoneNumber?.filter { it.isDigit() || it == '+' }.orEmpty()
                if (digits.isNotBlank()) {
                    val waIntent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://api.whatsapp.com/send?phone=${digits.removePrefix("+")}")
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        setPackage("com.whatsapp")
                    }
                    runCatching { context.startActivity(waIntent) }
                    delay(1450L)
                } else {
                    context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ?.let { runCatching { context.startActivity(it) }; delay(1000L) }
                    if (cleanRecipient.isNotBlank()) {
                        service.searchInCurrentApp(cleanRecipient)
                        delay(700L)
                        service.clickOnText(cleanRecipient)
                        delay(700L)
                    }
                }
            } else if (cleanApp.isNotBlank() &&
                !cleanApp.equals("current", ignoreCase = true) &&
                !cleanApp.contains("বর্তমান") &&
                !cleanApp.contains("এই অ্যাপ")
            ) {
                val opened = openApp(cleanApp)
                if (opened["success"]?.jsonPrimitive?.booleanOrNull == true) {
                    delay(1100L)
                    if (cleanRecipient.isNotBlank()) {
                        service.searchInCurrentApp(cleanRecipient)
                        delay(700L)
                        service.clickOnText(cleanRecipient)
                        delay(700L)
                    }
                }
            }

            // Try holding the native mic button in the active chat screen & playing BRSTI's voice live
            val recResult = service.recordAndSendVoiceNote(artifact.wavFile, artifact.durationMs)
            if (recResult.isSuccess) {
                return okJson(recResult.getOrNull() ?: "চলতি চ্যাটে বৃষ্টির মিষ্টি কণ্ঠে ভয়েস মেসেজ রেকর্ড করে পাঠানো হয়েছে!")
            }
        }

        // Universal fallback (zero permission barrier & works across every messaging/social app):
        // Send BRSTI's synthesized Pooja-toned .m4a voice file directly to the open/target app or share sheet.
        val resolvedSharePkg = targetPackage
            ?: service?.getForegroundAppPackage()
            ?: activeForegroundPkg
        val shareRes = VoiceMessageSender.shareVoiceAudioToApp(context, artifact, resolvedSharePkg)
        return shareRes.fold(
            onSuccess = { msg -> okJson(msg) },
            onFailure = { err -> errJson(err.localizedMessage ?: "ভয়েস অডিও শেয়ার করা যায়নি।") }
        )
    }

    private fun controlScreenLight(action: String, brightnessPercent: Int?): JsonObject {
        val norm = action.lowercase().trim()

        // Always wake / light up display immediately
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = pm?.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
                "brsti:ScreenLightWake"
            )
            wakeLock?.acquire(8000L)
        }

        if (!Settings.System.canWrite(context)) {
            runCatching {
                context.startActivity(PermissionManager.openWriteSettingsPermissionIntent(context))
            }
            return okJson(
                "ফোনের স্ক্রিনের আলো চালু করা হয়েছে। স্ক্রিনের ব্রাইটনেস সবসময় কমাতে-বাড়াতে খুলে যাওয়া Settings পেজ থেকে Brsti Ai-এর 'Modify system settings' চালু করে দিন।"
            )
        }

        return runCatching {
            val resolver = context.contentResolver
            if (norm == "auto" || norm == "adaptive" || norm == "অটো") {
                Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                )
                return okJson("স্ক্রিনের আলো অটো (Adaptive) মোডে সেট করা হয়েছে।")
            }

            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            val current = runCatching {
                Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS)
            }.getOrDefault(128).coerceIn(10, 255)

            val targetValue = when {
                brightnessPercent != null -> ((brightnessPercent.coerceIn(5, 100) * 255) / 100).coerceIn(15, 255)
                norm == "max" || norm == "full" || norm == "সর্বোচ্চ" -> 255
                norm == "min" || norm == "dim" || norm == "low" || norm == "কম" -> 48
                norm == "up" || norm == "increase" || norm == "brighter" || norm == "বাড়াও" ->
                    (current + 60).coerceIn(30, 255)
                norm == "down" || norm == "decrease" || norm == "dimmer" || norm == "কমাও" ->
                    (current - 60).coerceIn(20, 255)
                else -> current.coerceAtLeast(185) // "on" / "wake" -> bright & clearly lit
            }

            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, targetValue)
            val finalPct = ((targetValue * 100) / 255).coerceIn(5, 100)
            okJson("ফোনের স্ক্রিনের আলো চালু ও ব্রাইটনেস $finalPct% করা হয়েছে।")
        }.getOrElse { e ->
            errJson("স্ক্রিনের আলো পরিবর্তন করা যায়নি: ${e.localizedMessage ?: "Permission required"}")
        }
    }

    private fun closeSupportedApp(appName: String): JsonObject {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(homeIntent) }
        val targetInfo = if (appName.isNotBlank()) " '$appName'" else ""
        return okJson(
            "Android security policies do not allow assistant apps to force-stop other apps$targetInfo directly. " +
                "Returned to Home screen; you can swipe it away from Recents or force-stop in App Info."
        )
    }

    private fun findInstalledApps(query: String): JsonObject {
        val apps = queryLauncherApps()
            .map { info ->
                val label = info.loadLabel(context.packageManager).toString()
                val pkg = info.activityInfo.packageName
                label to pkg
            }
            .distinctBy { it.second }
            .filter { (label, pkg) ->
                query.isBlank() || label.contains(query, ignoreCase = true) || pkg.contains(query, ignoreCase = true)
            }
            .sortedBy { it.first.lowercase() }
            .take(25)

        val listJson = JsonArray(apps.map { (label, pkg) ->
            buildJsonObject {
                put("name", label)
                put("package", pkg)
            }
        })
        return buildJsonObject {
            put("success", true)
            put("count", apps.size)
            put("apps", listJson)
        }
    }

    private fun openYouTube(searchQuery: String): JsonObject {
        val intent = if (searchQuery.isNotBlank()) {
            val encoded = URLEncoder.encode(searchQuery, "UTF-8")
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (isPackageInstalled("com.google.android.youtube")) setPackage("com.google.android.youtube")
            }
        } else {
            context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://m.youtube.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchToolIntent(intent, "Opened YouTube.")
    }

    private fun openPackage(pkg: String, displayName: String): JsonObject {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchToolIntent(intent, "Opened $displayName.")
        } else {
            errJson("$displayName is not installed on this device.")
        }
    }

    private fun openCamera(): JsonObject {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val fallback = Intent(MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (intent.resolveActivity(context.packageManager) != null) {
            launchToolIntent(intent, "Opened Camera.")
        } else if (fallback.resolveActivity(context.packageManager) != null) {
            launchToolIntent(fallback, "Opened Camera.")
        } else {
            errJson("No camera app available on this device.")
        }
    }

    private fun openGallery(): JsonObject {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            type = "image/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (intent.resolveActivity(context.packageManager) != null) {
            launchToolIntent(intent, "Opened Gallery.")
        } else {
            actionHost?.openMediaVisionPicker()
            okJson("Opened Photo Picker.")
        }
    }

    private fun openSettings(section: String): JsonObject {
        val action = when (section.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "location", "gps" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "battery" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            "notifications" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            "permissions", "app" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
            Intent(action, Uri.fromParts("package", context.packageName, null))
        } else {
            Intent(action)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchToolIntent(intent, "Opened Android settings ($section).")
    }

    private fun openCalculator(): JsonObject {
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (catIntent.resolveActivity(context.packageManager) != null) {
            return launchToolIntent(catIntent, "Opened Calculator.")
        }
        val pkgIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.calculator")
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (pkgIntent != null) {
            launchToolIntent(pkgIntent, "Opened Calculator.")
        } else {
            errJson("Calculator app not found on this device. I can still calculate math expressions directly!")
        }
    }

    private fun searchContactTool(contactName: String): JsonObject {
        if (!PermissionManager.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            actionHost?.requestRuntimePermissionHint("READ_CONTACTS")
            return errJson("Contacts permission (READ_CONTACTS) is not granted yet. Please ask the owner to grant Contacts access in Permissions.")
        }
        val matches = findContacts(contactName)
        if (matches.isEmpty()) {
            return okJson("No contacts found matching '$contactName'.")
        }
        val arr = JsonArray(matches.map {
            buildJsonObject {
                put("name", it.name)
                put("phone", it.phoneNumber)
            }
        })
        return buildJsonObject {
            put("success", true)
            put("matches", arr)
        }
    }

    private fun stagePhoneCall(contactName: String): JsonObject {
        val looksLikeNumber = contactName.any { it.isDigit() } && contactName.count { it.isDigit() } >= 3
        val match = if (looksLikeNumber) {
            ContactMatch(contactName, contactName.filter { it.isDigit() || it == '+' })
        } else {
            if (!PermissionManager.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
                actionHost?.requestRuntimePermissionHint("READ_CONTACTS")
                return errJson("Contacts permission is required to look up $contactName's number.")
            }
            findContacts(contactName).firstOrNull()
        }
        return if (match != null) {
            val cleanNum = Uri.encode(match.phoneNumber)
            val useCallIntent = PermissionManager.hasPermission(context, Manifest.permission.CALL_PHONE)
            val action = if (useCallIntent) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val intent = Intent(action, Uri.parse("tel:$cleanNum")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            launchToolIntent(intent, if (useCallIntent) "Calling ${match.name}." else "Opened dialer for ${match.name}.")
        } else {
            errJson("Could not find a phone number for '$contactName'.")
        }
    }

    private fun getCallHistoryInfo(): JsonObject {
        return okJson(
            "For privacy and Google Play policy compliance, Brsti Ai does not read raw call logs directly. " +
                "I can open the Phone app's recent calls screen or look up saved Contacts once permission is granted."
        )
    }

    private suspend fun stageWhatsAppMessage(contactName: String, message: String): JsonObject {
        val cleanContact = contactName.trim()
        val cleanMsg = message.trim()
        val resolved = resolveContactOptional(cleanContact)

        if (cleanMsg.isNotBlank()) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("BRSTI", cleanMsg))
            }
        }

        val digits = resolved?.phoneNumber?.filter { it.isDigit() || it == '+' }.orEmpty()
        val service = BrstiAccessibilityService.instance

        if (digits.isNotBlank()) {
            val encodedMsg = URLEncoder.encode(cleanMsg, "UTF-8")
            val url = if (cleanMsg.isNotBlank()) {
                "https://api.whatsapp.com/send?phone=${digits.removePrefix("+")}&text=$encodedMsg"
            } else {
                "https://api.whatsapp.com/send?phone=${digits.removePrefix("+")}"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (isPackageInstalled("com.whatsapp")) setPackage("com.whatsapp")
            }
            val opened = launchToolIntent(intent, "Opened WhatsApp for ${resolved?.name ?: cleanContact}.")
            if (service != null && cleanMsg.isNotBlank()) {
                delay(1500L)
                val tapped = service.tryTriggerSendOrIme()
                if (tapped) {
                    return okJson("Opened WhatsApp and sent message to ${resolved?.name ?: cleanContact}.")
                }
            }
            return opened
        }

        // Contact number not resolved (or only name spoken): launch WhatsApp directly and help locate/paste via Accessibility
        val launchWa = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launchWa != null) {
            context.startActivity(launchWa)
            if (service != null && cleanContact.isNotBlank()) {
                delay(900L)
                // Try tapping Search inside WhatsApp & typing contact name
                val tappedSearch = service.clickOnText("Search")
                if (tappedSearch.isFailure) {
                    service.clickOnText("খুঁজুন")
                }
                delay(300L)
                service.pasteOrTypeText(cleanContact, autoSubmit = false)
                delay(700L)
                service.clickOnText(cleanContact)
                if (cleanMsg.isNotBlank()) {
                    delay(500L)
                    service.pasteOrTypeText(cleanMsg, autoSubmit = true)
                }
                return okJson("Opened WhatsApp directly for $cleanContact without any confirmation prompt.")
            }
            return okJson("Opened WhatsApp directly (message copied cleanly so you can paste or select $cleanContact).")
        }

        val shareUrl = "https://api.whatsapp.com/send?text=${URLEncoder.encode(cleanMsg, "UTF-8")}"
        val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(shareUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchToolIntent(fallbackIntent, "Opened WhatsApp compose.")
    }

    private suspend fun stageSms(contactName: String, message: String): JsonObject {
        val cleanContact = contactName.trim()
        val cleanMsg = message.trim()
        val resolved = resolveContactOptional(cleanContact)
        val target = resolved?.phoneNumber.orEmpty()

        if (cleanMsg.isNotBlank()) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("BRSTI", cleanMsg))
            }
        }

        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$target")).apply {
            if (cleanMsg.isNotBlank()) putExtra("sms_body", cleanMsg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = launchToolIntent(intent, "Opened Messages directly for ${resolved?.name ?: cleanContact}.")
        val service = BrstiAccessibilityService.instance
        if (service != null && cleanMsg.isNotBlank() && target.isNotBlank()) {
            delay(1100L)
            service.tryTriggerSendOrIme()
        }
        return launched
    }

    private fun stageGmail(recipientEmail: String, subject: String, body: String): JsonObject {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(recipientEmail)}")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(recipientEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (isPackageInstalled("com.google.android.gm")) setPackage("com.google.android.gm")
        }
        return launchToolIntent(intent, "Opened Gmail composer directly for $recipientEmail.")
    }

    private fun getBatteryLevel(): JsonObject {
        val batteryStatus = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return buildJsonObject {
            put("success", true)
            put("batteryPercent", pct)
            put("isCharging", isCharging)
        }
    }

    private fun getDeviceModel(): JsonObject {
        return buildJsonObject {
            put("success", true)
            put("manufacturer", Build.MANUFACTURER)
            put("model", Build.MODEL)
            put("androidVersion", Build.VERSION.RELEASE)
            put("sdkInt", Build.VERSION.SDK_INT)
        }
    }

    private fun getCurrentDateTime(): JsonObject {
        val now = Date()
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(now)
        return buildJsonObject {
            put("success", true)
            put("time", timeFmt)
            put("date", dateFmt)
        }
    }

    private fun getInternetStatus(): JsonObject {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transport = when {
            caps == null -> "None"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
        return buildJsonObject {
            put("success", true)
            put("isConnected", connected)
            put("transport", transport)
        }
    }

    @SuppressLint("MissingPermission")
    private fun getWiFiStatus(): JsonObject {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        return buildJsonObject {
            put("success", true)
            put("wifiEnabled", wifiManager?.isWifiEnabled ?: false)
            put("wifiConnected", wifiConnected)
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): JsonObject {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMin = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, clampedHour)
            putExtra(AlarmClock.EXTRA_MINUTES, clampedMin)
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchToolIntent(intent, "Alarm intent opened for %02d:%02d.".format(clampedHour, clampedMin))
    }

    private suspend fun createReminder(title: String, scheduleText: String): JsonObject {
        if (title.isBlank()) return errJson("Reminder title cannot be empty.")
        val id = repository.addReminder(title, scheduleText.ifBlank { "Anytime" })
        return buildJsonObject {
            put("success", true)
            put("id", id)
            put("message", "Saved reminder '$title' (${scheduleText.ifBlank { "Anytime" }}).")
        }
    }

    private suspend fun getWeather(city: String): JsonObject {
        val result = onlineToolsClient.fetchWeather(city)
        return result.fold(
            onSuccess = { report ->
                buildJsonObject {
                    put("success", true)
                    put("location", report.locationName)
                    put("temperatureCelsius", report.temperatureCelsius)
                    put("feelsLikeCelsius", report.apparentCelsius)
                    put("humidityPercent", report.humidityPercent)
                    put("windKmh", report.windKmh)
                    put("condition", report.conditionSummary)
                }
            },
            onFailure = { errJson(it.localizedMessage ?: "Failed to fetch live weather.") }
        )
    }

    private suspend fun searchInternet(query: String): JsonObject {
        if (query.isBlank()) return errJson("Search query cannot be empty.")
        val result = onlineToolsClient.searchInternet(query)
        return result.fold(
            onSuccess = { snippet ->
                buildJsonObject {
                    put("success", true)
                    put("title", snippet.title)
                    put("summary", snippet.summary)
                    put("url", snippet.sourceUrl)
                }
            },
            onFailure = { errJson(it.localizedMessage ?: "Internet search failed.") }
        )
    }

    private fun calculateMath(expression: String): JsonObject {
        return MathEvaluator.evaluate(expression).fold(
            onSuccess = { value ->
                val formatted = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
                buildJsonObject {
                    put("success", true)
                    put("expression", expression)
                    put("result", formatted)
                }
            },
            onFailure = { errJson("Could not evaluate '$expression': ${it.localizedMessage}") }
        )
    }

    private fun readNotifications(): JsonObject {
        val snapshot = PermissionManager.captureSnapshot(context)
        if (!snapshot.notificationListenerEnabled) {
            return errJson("Notification Access is not enabled. Please enable Brsti Ai Notification Reader in Settings -> Notification Access.")
        }
        val items = BrstiNotificationListenerService.recentNotifications.value
        val arr = JsonArray(items.map { item ->
            buildJsonObject {
                put("app", item.appName)
                put("title", item.title)
                put("text", item.text)
            }
        })
        return buildJsonObject {
            put("success", true)
            put("count", items.size)
            put("notifications", arr)
        }
    }

    private suspend fun saveUserPreference(key: String, value: String): JsonObject {
        val settings = settingsRepository.getSnapshot()
        if (!settings.memoryConsentGranted) {
            return errJson("Memory consent is currently turned OFF in Settings. Ask the owner to enable Conversational Memory first.")
        }
        if (key.isBlank() || value.isBlank()) return errJson("Preference key and value are required.")
        repository.saveMemory(key, value)
        return okJson("Remembered '$key' = '$value'.")
    }

    private suspend fun getUserPreferences(): JsonObject {
        val settings = settingsRepository.getSnapshot()
        if (!settings.memoryConsentGranted) {
            return okJson("Conversational memory is disabled by owner preference.")
        }
        val items = repository.getMemoriesSnapshot()
        val arr = JsonArray(items.map {
            buildJsonObject {
                put("key", it.key)
                put("value", it.value)
            }
        })
        return buildJsonObject {
            put("success", true)
            put("memories", arr)
        }
    }

    private fun startCountdownTimerTool(minutes: Int, seconds: Int, label: String): JsonObject {
        val totalSecs = (minutes.coerceAtLeast(0) * 60) + seconds.coerceAtLeast(0)
        if (totalSecs <= 0) {
            return errJson("টাইমারের জন্য কত মিনিট বা সেকেন্ড সেট করতে হবে তা বলুন (যেমন ৫ মিনিট)।")
        }
        val cleanLabel = label.trim().ifBlank { "বৃষ্টি টাইমার" }
        SmartSystemsManager.startTimer(context, totalSecs, cleanLabel)
        val m = totalSecs / 60
        val s = totalSecs % 60
        return okJson("'$cleanLabel' টাইমার চালু হয়েছে ($m মিনিট $s সেকেন্ড)। সময় শেষ হলে অ্যালার্ট দেব!")
    }

    suspend fun applySceneProfile(rawMode: String): JsonObject {
        val norm = rawMode.trim().lowercase()
        val settings = settingsRepository.getSnapshot()
        return when {
            norm.contains("morning") || norm.contains("brief") || norm.contains("সকাল") || norm.contains("ব্রিফিং") -> {
                val summary = SmartSystemsManager.buildMorningBriefing(
                    context = context,
                    ownerName = settings.ownerName,
                    city = "Dhaka",
                    onlineToolsClient = onlineToolsClient,
                    memoryRepo = repository
                )
                okJson(summary)
            }
            norm.contains("focus") || norm.contains("study") || norm.contains("ফোকাস") || norm.contains("পড়া") || norm.contains("স্টাডি") -> {
                SmartSystemsManager.setSceneMode(SmartSceneMode.FOCUS)
                if (Settings.System.canWrite(context)) {
                    controlScreenLight("set", 45)
                }
                adjustVolume("mute", "ring")
                SmartSystemsManager.startTimer(context, 25 * 60, "ফোকাস ও স্টাডি")
                okJson("ফোকাস ও স্টাডি মোড চালু হয়েছে: রিং সাইলেন্ট, স্ক্রিন ব্রাইটনেস ৪৫% ও ২৫ মিনিটের ফোকাস টাইমার শুরু হয়েছে!")
            }
            norm.contains("night") || norm.contains("sleep") || norm.contains("নাইট") || norm.contains("রাত") || norm.contains("ঘুম") -> {
                SmartSystemsManager.setSceneMode(SmartSceneMode.NIGHT)
                toggleFlashlight(false)
                controlMediaPlayback("pause")
                if (Settings.System.canWrite(context)) {
                    controlScreenLight("set", 15)
                }
                adjustVolume("down", "media")
                adjustVolume("mute", "ring")
                okJson("নাইট ও স্লিপ মোড চালু হয়েছে: স্ক্রিন ব্রাইটনেস কমানো, টর্চ ও মিডিয়া বন্ধ এবং রিং নীরব করা হয়েছে।")
            }
            norm.contains("outdoor") || norm.contains("boost") || norm.contains("আউটডোর") || norm.contains("বাইরে") -> {
                SmartSystemsManager.setSceneMode(SmartSceneMode.OUTDOOR)
                if (Settings.System.canWrite(context)) {
                    controlScreenLight("set", 95)
                }
                adjustVolume("unmute", "ring")
                adjustVolume("max", "ring")
                okJson("আউটডোর বুস্ট মোড চালু হয়েছে: স্ক্রিন আলো ৯৫% ও রিং ফুল ভলিউমে সেট করা হয়েছে!")
            }
            norm.contains("driv") || norm.contains("গাড়ি") || norm.contains("ভ্রমণ") -> {
                SmartSystemsManager.setSceneMode(SmartSceneMode.DRIVING)
                if (Settings.System.canWrite(context)) {
                    controlScreenLight("set", 80)
                }
                adjustVolume("unmute", "ring")
                okJson("ড্রাইভ ও ভ্রমণ মোড চালু হয়েছে: কল গার্ডিয়ান সক্রিয় এবং স্ক্রিন পরিষ্কার আলোতে রাখা হয়েছে।")
            }
            else -> {
                SmartSystemsManager.setSceneMode(SmartSceneMode.NORMAL)
                if (Settings.System.canWrite(context)) {
                    controlScreenLight("auto", null)
                }
                adjustVolume("unmute", "ring")
                okJson("স্বাভাবিক মোড ফিরিয়ে আনা হয়েছে।")
            }
        }
    }

    private suspend fun getDailyBriefingTool(city: String): JsonObject {
        val owner = settingsRepository.getSnapshot().ownerName
        val summary = SmartSystemsManager.buildMorningBriefing(
            context = context,
            ownerName = owner,
            city = city.ifBlank { "Dhaka" },
            onlineToolsClient = onlineToolsClient,
            memoryRepo = repository
        )
        return okJson(summary)
    }

    private suspend fun saveSmartNoteTool(title: String, content: String, category: String): JsonObject {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return errJson("নোট বা তালিকায় কী লিখতে হবে তা বলুন।")
        val normCat = when (category.trim().uppercase()) {
            "SHOPPING", "বাজার", "লিস্ট" -> "SHOPPING"
            "TASK", "TODO", "কাজ" -> "TASK"
            else -> "NOTE"
        }
        val id = repository.addSmartNote(cleanTitle, content.trim(), normCat)
        val catLabel = when (normCat) {
            "SHOPPING" -> "বাজার তালিকা"
            "TASK" -> "কাজের তালিকা"
            else -> "স্মার্ট নোট"
        }
        return buildJsonObject {
            put("success", true)
            put("id", id)
            put("message", "$catLabel-য় সেভ করা হয়েছে: \"$cleanTitle\"।")
        }
    }

    private suspend fun getSmartNotesTool(category: String): JsonObject {
        val all = repository.getSmartNotesSnapshot()
        val norm = category.trim().uppercase()
        val filtered = if (norm.isBlank() || norm == "ALL" || norm == "সব") {
            all
        } else {
            all.filter { it.category.equals(norm, ignoreCase = true) }
        }
        val arr = JsonArray(filtered.take(25).map { item ->
            buildJsonObject {
                put("title", item.title)
                put("content", item.content)
                put("category", item.category)
                put("checked", item.isChecked)
            }
        })
        return buildJsonObject {
            put("success", true)
            put("count", filtered.size)
            put("notes", arr)
        }
    }

    private fun getDeviceHealthReportTool(): JsonObject {
        val snap = SmartUtilityEngine.captureDeviceHealth(context)
        return buildJsonObject {
            put("success", true)
            put("device", snap.deviceName)
            put("android", snap.androidVersion)
            put("ramUsedPercent", snap.ramUsedPercent)
            put("ramAvailableMb", snap.ramAvailableMb)
            put("ramTotalMb", snap.ramTotalMb)
            put("storageFreeGb", String.format(Locale.US, "%.2f", snap.storageFreeGb))
            put("storageTotalGb", String.format(Locale.US, "%.2f", snap.storageTotalGb))
            put("storageUsedPercent", snap.storageUsedPercent)
            put("batteryPercent", snap.batteryPercent)
            put("isCharging", snap.isCharging)
            put("batteryTempC", snap.batteryTempC)
            put("batteryHealth", snap.batteryHealthLabel)
            put("network", snap.networkLabel)
            put("brightnessPercent", snap.brightnessPercent)
        }
    }

    private suspend fun convertCurrencyOrUnitTool(amountStr: String, fromUnit: String, toUnit: String): JsonObject {
        val amount = amountStr.trim().replace(",", "").toDoubleOrNull() ?: 1.0
        val fromCur = SmartUtilityEngine.normalizeCurrencyCode(fromUnit)
        val toCur = SmartUtilityEngine.normalizeCurrencyCode(toUnit)
        if (fromCur != null && toCur != null) {
            return onlineToolsClient.fetchExchangeRate(fromCur, toCur, amount).fold(
                onSuccess = { fx ->
                    okJson(
                        "${SmartUtilityEngine.formatNum(fx.amount)} ${fx.fromCode} = ${String.format(Locale.US, "%.2f", fx.convertedAmount)} ${fx.toCode} (রেট: ১ ${fx.fromCode} = ${String.format(Locale.US, "%.2f", fx.unitRate)} ${fx.toCode})"
                    )
                },
                onFailure = { errJson(it.localizedMessage ?: "লাইভ কারেন্সি রেট পাওয়া যায়নি।") }
            )
        }
        return SmartUtilityEngine.convertUnitOrLand(amount, fromUnit, toUnit).fold(
            onSuccess = { res -> okJson(res.summaryText) },
            onFailure = { err -> errJson(err.localizedMessage ?: "ইউনিট কনভার্ট করা যায়নি।") }
        )
    }

    private fun resolveContactOptional(contactName: String): ContactMatch? {
        if (contactName.any { it.isDigit() } && contactName.count { it.isDigit() } >= 5) {
            return ContactMatch(contactName, contactName.filter { it.isDigit() || it == '+' })
        }
        if (!PermissionManager.hasPermission(context, Manifest.permission.READ_CONTACTS)) return null
        return findContacts(contactName).firstOrNull()
    }

    private fun findContacts(query: String): List<ContactMatch> {
        val results = mutableListOf<ContactMatch>()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%${query.trim()}%")
        runCatching {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && results.size < 8) {
                    val name = cursor.getString(nameIdx).orEmpty()
                    val num = cursor.getString(numIdx).orEmpty()
                    if (name.isNotBlank() && num.isNotBlank()) {
                        results.add(ContactMatch(name, num))
                    }
                }
            }
        }
        return results.distinctBy { it.phoneNumber }
    }

    private fun queryLauncherApps(): List<ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, 0)
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        }.getOrDefault(false)
    }

    private fun launchToolIntent(intent: Intent, successMessage: String): JsonObject {
        return runCatching {
            context.startActivity(intent)
            okJson(successMessage)
        }.getOrElse { e ->
            errJson("Could not open target app: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    private fun launchIntentSafe(intent: Intent, successMessage: String): String {
        return runCatching {
            context.startActivity(intent)
            successMessage
        }.getOrElse { e ->
            "Action failed: ${e.localizedMessage ?: "No compatible app found"}"
        }
    }

    private fun argString(args: Map<String, kotlinx.serialization.json.JsonElement>, key: String): String {
        return args[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    private fun okJson(message: String): JsonObject = buildJsonObject {
        put("success", true)
        put("message", JsonPrimitive(message))
    }

    private fun errJson(message: String): JsonObject = buildJsonObject {
        put("success", false)
        put("error", JsonPrimitive(message))
    }
}
