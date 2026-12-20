package com.example.ai

import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool

object BrstiTools {

    private fun noArgOptionalNote(): Map<String, Schema> = mapOf(
        "note" to Schema.string("Optional context note from user request")
    )

    fun buildCoreTools(): List<Tool> {
        val core = listOf(
            FunctionDeclaration(
                name = "openApp",
                description = "Opens any installed Android app by name (English or Bengali like ইউটিউব, ফেসবুক, হোয়াটসঅ্যাপ, ক্রোম, বিকাশ, প্লে স্টোর) or package name.",
                parameters = mapOf(
                    "appNameOrPackage" to Schema.string("App name or Android package name")
                )
            ),
            FunctionDeclaration(
                name = "openYouTube",
                description = "Opens YouTube, optionally searching for a video, song, or topic.",
                parameters = mapOf(
                    "searchQuery" to Schema.string("Optional YouTube search query")
                ),
                optionalParameters = listOf("searchQuery")
            ),
            FunctionDeclaration(
                name = "makePhoneCall",
                description = "Stages a phone call confirmation card for the owner before placing a call.",
                parameters = mapOf(
                    "contactName" to Schema.string("Contact name or phone number")
                )
            ),
            FunctionDeclaration(
                name = "prepareWhatsAppMessage",
                description = "Prepares a WhatsApp message and displays confirmation before sending.",
                parameters = mapOf(
                    "contactName" to Schema.string("Recipient name or number"),
                    "message" to Schema.string("Message text")
                )
            ),
            FunctionDeclaration(
                name = "controlMediaPlayback",
                description = "Controls active music/video playback across apps: play, pause, next, previous, stop.",
                parameters = mapOf(
                    "command" to Schema.string("One of: play, pause, play_pause, next, previous, stop")
                )
            ),
            FunctionDeclaration(
                name = "adjustVolume",
                description = "Adjusts phone volume or mute state for media, ring, or alarm.",
                parameters = mapOf(
                    "action" to Schema.string("One of: up, down, mute, unmute, max"),
                    "stream" to Schema.string("Optional: media, ring, alarm")
                ),
                optionalParameters = listOf("stream")
            ),
            FunctionDeclaration(
                name = "toggleFlashlight",
                description = "Turns the phone flashlight torch on or off.",
                parameters = mapOf(
                    "enabled" to Schema.boolean("true to turn flashlight ON, false to turn OFF")
                )
            ),
            FunctionDeclaration(
                name = "scrollScreen",
                description = "Scrolls the currently open app or screen down, up, left, or right (needs Brsti Accessibility enabled).",
                parameters = mapOf(
                    "direction" to Schema.string("One of: down, up, left, right")
                )
            ),
            FunctionDeclaration(
                name = "clickOnScreenText",
                description = "Clicks or taps a visible button, tab, or text item on the current app screen.",
                parameters = mapOf(
                    "targetText" to Schema.string("Visible text or button label to tap")
                )
            ),
            FunctionDeclaration(
                name = "performSystemNavigation",
                description = "Performs system navigation inside any app: back, home, recents, or notifications.",
                parameters = mapOf(
                    "action" to Schema.string("One of: back, home, recents, notifications")
                )
            ),
            FunctionDeclaration(
                name = "goToHomeScreen",
                description = "Immediately leaves the current open app and returns to the Android phone Home Screen.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "returnToBrstiApp",
                description = "Brings the Brsti Ai app back to the foreground from any other app.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "pasteTextToActiveApp",
                description = "Automatically types or pastes spoken text directly into the currently open app's text/chat/search input box without asking for manual confirmation.",
                parameters = mapOf(
                    "text" to Schema.string("Text to type or paste (leave empty to paste current clipboard text)"),
                    "autoSend" to Schema.boolean("Set true if user wants to press Send/Search immediately after pasting")
                ),
                optionalParameters = listOf("text", "autoSend")
            ),
            FunctionDeclaration(
                name = "searchInApp",
                description = "Opens any app (or uses the currently open app), automatically taps its search box/icon, types the query, and submits the search.",
                parameters = mapOf(
                    "query" to Schema.string("What to search inside the app search box"),
                    "appName" to Schema.string("Optional app name like YouTube, Play Store, Facebook, Chrome, WhatsApp, Amazon, Maps, or leave empty for current open app")
                ),
                optionalParameters = listOf("appName")
            ),
            FunctionDeclaration(
                name = "sendVoiceMessage",
                description = "Synthesizes Brsti's sweet spoken voice message and sends it directly inside WhatsApp, Messenger, Telegram, Imo, or any currently open chat app.",
                parameters = mapOf(
                    "spokenText" to Schema.string("What Brsti should speak in the voice message"),
                    "appName" to Schema.string("Optional messaging app (WhatsApp, Messenger, Telegram, Imo, or empty for active open app)"),
                    "recipientName" to Schema.string("Optional recipient contact or friend name")
                ),
                optionalParameters = listOf("appName", "recipientName")
            ),
            FunctionDeclaration(
                name = "openPhotoEditor",
                description = "Opens Brsti's Chat Photo Edit studio where Brsti can edit photos, place subjects anywhere, and add objects or effects.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "controlScreenLight",
                description = "Turns ON/wakes the phone screen light or adjusts display brightness (on, up, down, max, dim, auto, or percentage 0-100).",
                parameters = mapOf(
                    "action" to Schema.string("One of: on, wake, up, down, max, min, dim, auto, set"),
                    "brightnessPercent" to Schema.integer("Optional brightness percentage 0 to 100")
                ),
                optionalParameters = listOf("brightnessPercent")
            ),
            FunctionDeclaration(
                name = "startVideoCall",
                description = "Starts a live camera video call inside Brsti Ai so Brsti can see through the camera and talk.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "requestScreenShare",
                description = "Starts live Screen Share so Brsti can continuously see the phone's screen while talking with the owner across any app.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "stopScreenShare",
                description = "Stops active live Screen Share.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "getBatteryLevel",
                description = "Reads the phone battery percentage and charging status.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "getCurrentDateTime",
                description = "Gets current local date and time.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "getWeather",
                description = "Fetches real-time live weather for a city.",
                parameters = mapOf("city" to Schema.string("City name, e.g. Dhaka, Kolkata"))
            ),
            FunctionDeclaration(
                name = "searchInternet",
                description = "Searches the internet for real-time facts and answers.",
                parameters = mapOf("query" to Schema.string("Search query"))
            ),
            FunctionDeclaration(
                name = "startCountdownTimer",
                description = "Starts a live countdown timer with alarm notification when finished.",
                parameters = mapOf(
                    "minutes" to Schema.integer("Minutes duration (0 if seconds only)"),
                    "seconds" to Schema.integer("Extra seconds (optional)"),
                    "label" to Schema.string("Optional timer label e.g. চা, পড়া, ফোকাস")
                ),
                optionalParameters = listOf("seconds", "label")
            ),
            FunctionDeclaration(
                name = "activateSmartRoutine",
                description = "Activates a phone smart scene routine: morning_briefing, focus, night, outdoor, driving, or normal.",
                parameters = mapOf(
                    "mode" to Schema.string("One of: morning_briefing, focus, night, outdoor, driving, normal")
                )
            ),
            FunctionDeclaration(
                name = "getDailyBriefing",
                description = "Gets a complete live Bengali daily briefing with time, weather, battery, free storage, reminders, and notes.",
                parameters = mapOf(
                    "city" to Schema.string("Optional city name like Dhaka or Kolkata")
                ),
                optionalParameters = listOf("city")
            ),
            FunctionDeclaration(
                name = "saveSmartNote",
                description = "Saves a note, shopping item, or to-do task into Brsti's Smart Notebook.",
                parameters = mapOf(
                    "title" to Schema.string("Note, task, or shopping item title"),
                    "content" to Schema.string("Optional extra details"),
                    "category" to Schema.string("One of: NOTE, SHOPPING, TASK")
                ),
                optionalParameters = listOf("content", "category")
            ),
            FunctionDeclaration(
                name = "getDeviceHealthReport",
                description = "Reads real-time RAM usage, internal storage space, battery temperature/health, Wi-Fi/Data speed, and brightness.",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "convertCurrencyOrUnit",
                description = "Converts live currencies (USD, BDT, SAR, AED, INR, EUR) or units/land areas (bigha, katha, decimal, sqft, km, mile, kg, C/F).",
                parameters = mapOf(
                    "amount" to Schema.string("Numeric amount to convert e.g. 100"),
                    "fromUnit" to Schema.string("Source currency or unit"),
                    "toUnit" to Schema.string("Target currency or unit")
                )
            ),
            FunctionDeclaration(
                name = "openSmartHub",
                description = "Opens Brsti's Smart System dashboard (Routines, Timer, Notes/Shopping, Device Health, Converter).",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "openControlCenter",
                description = "Opens Brsti's modern futuristic Mobile Control Center UI (Brightness/Volume sliders, Ringer, Auto-rotate, Timeout, Screenshot/Lock/Split-Screen, Panels, Quick App Launcher).",
                parameters = noArgOptionalNote(),
                optionalParameters = listOf("note")
            ),
            FunctionDeclaration(
                name = "executePhoneControl",
                description = "Executes modern phone hardware or OS controls directly: screenshot, lock_screen, quick_settings, split_screen, power_dialog, ringer_normal, ringer_vibrate, ringer_silent, auto_rotate_on, auto_rotate_off, screen_timeout, media_volume, ring_volume, alarm_volume, brightness, internet_panel, wifi_panel, volume_panel, bluetooth_settings, hotspot_settings, display_settings, battery_settings.",
                parameters = mapOf(
                    "command" to Schema.string("Control command key, e.g. screenshot, lock_screen, quick_settings, split_screen, ringer_silent, ringer_vibrate, ringer_normal, auto_rotate_on, auto_rotate_off, screen_timeout, media_volume, ring_volume, alarm_volume, brightness, wifi_panel, internet_panel, bluetooth_settings, hotspot_settings"),
                    "value" to Schema.string("Optional numeric/value parameter e.g. '75' for volume/brightness %, '120' for timeout seconds, 'auto'")
                ),
                optionalParameters = listOf("value")
            ),
            FunctionDeclaration(
                name = "tapScreenPercent",
                description = "Taps a specific screen coordinate by horizontal and vertical percentages (0-100) using Accessibility gesture.",
                parameters = mapOf(
                    "xPercent" to Schema.integer("Horizontal X coordinate percentage 0 to 100"),
                    "yPercent" to Schema.integer("Vertical Y coordinate percentage 0 to 100")
                )
            ),
            FunctionDeclaration(
                name = "longPressScreenText",
                description = "Performs a long-press (press and hold) on any visible text or item on the current app screen.",
                parameters = mapOf(
                    "targetText" to Schema.string("Visible text or label to long-press")
                )
            ),
            FunctionDeclaration(
                name = "openVideoEditor",
                description = "Opens any installed video editing app (CapCut, InShot, VN, KineMaster, YouCut, VITA, Alight Motion, Filmora, PowerDirector, or best available).",
                parameters = mapOf(
                    "editorName" to Schema.string("Optional editor app name like CapCut, InShot, VN, KineMaster, YouCut (leave empty for top installed editor)")
                ),
                optionalParameters = listOf("editorName")
            ),
            FunctionDeclaration(
                name = "editVideoInAnyApp",
                description = "Autonomously edits a video inside ANY currently open video editing app (CapCut, InShot, VN, KineMaster, YouCut, VITA, Alight Motion, etc.): inspect visible buttons, apply special effects, video animations, color filters, transitions, text captions, music/audio, speed, split clip, scrub timeline, run 1-command auto_full_edit, or export.",
                parameters = mapOf(
                    "action" to Schema.string("One of: auto_full_edit, add_effect, add_animation, apply_filter_color, add_transition, add_text_caption, add_music_audio, adjust_speed, split_clip, scrub_left, scrub_right, undo_edit, redo_edit, apply_done, export_video, inspect_tools"),
                    "effectOrText" to Schema.string("Optional specific effect/animation/filter name (e.g. Glitch, Neon, Shake, Zoom, Fade, Cinematic) or caption text to type")
                ),
                optionalParameters = listOf("effectOrText")
            ),
            FunctionDeclaration(
                name = "customizeNairaAppearance",
                description = "Customizes Brsti's own 3D character outfit, clothing colors, hairstyle, or accessories while keeping her exact facial identity and body proportions, or resets to default when 'reset' is passed.",
                parameters = mapOf(
                    "outfitAndStyleInstruction" to Schema.string("Detailed outfit, color, hairstyle, or accessory instruction (e.g. 'red and gold saree with open wavy hair'), or 'reset' to restore default Bangladeshi three-piece dress")
                )
            )
        )
        return listOf(Tool.functionDeclarations(core))
    }

    private data class ToolParamSpec(
        val name: String,
        val type: String,
        val description: String,
        val optional: Boolean = false
    )

    private data class ToolSpec(
        val name: String,
        val description: String,
        val params: List<ToolParamSpec>
    )

    private fun noArgNoteSpec(): List<ToolParamSpec> = listOf(
        ToolParamSpec("note", "STRING", "Optional context note from user request", optional = true)
    )

    private val allToolSpecs: List<ToolSpec> by lazy {
        listOf(
            // Universal App & System Control
            ToolSpec("openApp", "Opens ANY installed Android app by Bengali or English app name (e.g. YouTube, WhatsApp, Facebook, Chrome, Instagram, TikTok, Telegram, Maps, bKash, Play Store, Gallery, Clock) or package name.", listOf(ToolParamSpec("appNameOrPackage", "STRING", "App name or package name"))),
            ToolSpec("findInstalledApps", "Searches installed apps on the owner's phone matching a query.", listOf(ToolParamSpec("query", "STRING", "Keyword or empty string to list apps", optional = true))),
            ToolSpec("closeSupportedApp", "Returns to Home screen or explains Android app closing / opens App Info.", listOf(ToolParamSpec("appName", "STRING", "Optional app name user asked to close", optional = true))),
            ToolSpec("goToHomeScreen", "Navigates the phone back to the Android Home Screen.", noArgNoteSpec()),
            ToolSpec("scrollScreen", "Scrolls inside ANY currently open app (YouTube, Facebook, TikTok, WhatsApp, Chrome, Settings, etc.) down, up, left, or right.", listOf(ToolParamSpec("direction", "STRING", "One of: down, up, left, right"))),
            ToolSpec("clickOnScreenText", "Clicks or taps any visible button, tab, link, or label inside the currently open app screen.", listOf(ToolParamSpec("targetText", "STRING", "Exact or partial visible text or button label to click"))),
            ToolSpec("performSystemNavigation", "Executes Back, Home, Recents (recent apps), or Notifications drawer action inside any app.", listOf(ToolParamSpec("action", "STRING", "One of: back, home, recents, notifications"))),
            ToolSpec("returnToBrstiApp", "Brings Brsti Ai app screen back to the foreground.", noArgNoteSpec()),
            ToolSpec("pasteTextToActiveApp", "Directly types or pastes text into any currently open app input box (WhatsApp, Messenger, Chrome, Notes, etc.) without any manual confirmation popup.", listOf(ToolParamSpec("text", "STRING", "Text to type or paste into the active field (or empty to paste clipboard)", optional = true), ToolParamSpec("autoSend", "BOOLEAN", "true to tap Send/Search button right after pasting", optional = true))),
            ToolSpec("searchInApp", "Automatically locates and taps the search box inside any specified app (or the currently open app), types the query, and submits the search.", listOf(ToolParamSpec("query", "STRING", "Search text or keywords"), ToolParamSpec("appName", "STRING", "Optional target app name or empty for the currently open app", optional = true))),
            ToolSpec("sendVoiceMessage", "Synthesizes Brsti's sweet Pooja/female spoken voice message and delivers or records it directly inside WhatsApp, Messenger, Telegram, Imo, or the currently open app chat.", listOf(ToolParamSpec("spokenText", "STRING", "Exact Bengali or friendly text for Brsti to speak as a voice message"), ToolParamSpec("appName", "STRING", "Optional target app name like WhatsApp, Messenger, Telegram, Imo, Instagram, or empty for active app", optional = true), ToolParamSpec("recipientName", "STRING", "Optional recipient contact name", optional = true))),
            ToolSpec("openPhotoEditor", "Opens Brsti's Chat & AI Photo Studio so the owner can attach a photo and ask Brsti to edit it, place subjects anywhere, or add objects.", noArgNoteSpec()),
            ToolSpec("controlScreenLight", "Wakes/turns ON the phone screen display light or sets screen brightness (on, up, down, max, dim, auto, or percentage 0-100).", listOf(ToolParamSpec("action", "STRING", "One of: on, wake, up, down, max, min, dim, auto, set"), ToolParamSpec("brightnessPercent", "INTEGER", "Optional brightness percentage 0 to 100", optional = true))),
            ToolSpec("openYouTube", "Opens YouTube, optionally searching for a video or song.", listOf(ToolParamSpec("searchQuery", "STRING", "Optional search query inside YouTube", optional = true))),
            ToolSpec("openMapsNavigation", "Opens Google Maps to search a place or start navigation.", listOf(ToolParamSpec("destination", "STRING", "Place, address, or city to navigate or search"))),
            ToolSpec("openPlayStore", "Opens Google Play Store to search or install an app.", listOf(ToolParamSpec("query", "STRING", "App name to search in Play Store"))),
            ToolSpec("openWhatsApp", "Opens WhatsApp.", noArgNoteSpec()),
            ToolSpec("openInstagram", "Opens Instagram.", noArgNoteSpec()),
            ToolSpec("openFacebook", "Opens Facebook.", noArgNoteSpec()),
            ToolSpec("openCamera", "Opens the device Camera app.", noArgNoteSpec()),
            ToolSpec("startVideoCall", "Opens Brsti's live camera video call screen so Brsti can see directly through the owner's camera.", noArgNoteSpec()),
            ToolSpec("requestScreenShare", "Starts live Screen Share so Brsti can continuously see the owner's phone screen across all apps while talking.", noArgNoteSpec()),
            ToolSpec("stopScreenShare", "Stops active live Screen Share.", noArgNoteSpec()),
            ToolSpec("openGallery", "Opens Gallery / Photos.", noArgNoteSpec()),
            ToolSpec("openSettings", "Opens Android phone system Settings (general, wifi, bluetooth, display, sound, location, battery, notifications, storage, accessibility, permissions).", listOf(ToolParamSpec("section", "STRING", "Settings section name", optional = true))),
            ToolSpec("openAppSettings", "Opens Brsti Ai's own in-app Settings screen (voice, owner voice verification, Home Screen character, memory, reminders).", noArgNoteSpec()),
            ToolSpec("openCalculator", "Opens the Calculator app.", noArgNoteSpec()),
            ToolSpec("controlMediaPlayback", "Controls music or video playback in any active media app (play, pause, play_pause, next, previous, stop).", listOf(ToolParamSpec("command", "STRING", "Media command: play, pause, play_pause, next, previous, stop"))),
            ToolSpec("adjustVolume", "Adjusts phone volume (up, down, mute, unmute, max) for media, ring, or alarm.", listOf(ToolParamSpec("action", "STRING", "up, down, mute, unmute, or max"), ToolParamSpec("stream", "STRING", "media, ring, or alarm", optional = true))),
            ToolSpec("toggleFlashlight", "Turns the phone flashlight torch on or off.", listOf(ToolParamSpec("enabled", "BOOLEAN", "true for ON, false for OFF"))),
            // Calling, Contacts, WhatsApp, SMS, Gmail
            ToolSpec("searchContact", "Searches saved phone contacts by name.", listOf(ToolParamSpec("contactName", "STRING", "Person name to search"))),
            ToolSpec("makePhoneCall", "Stages a phone call confirmation card for the owner before calling.", listOf(ToolParamSpec("contactName", "STRING", "Contact name or phone number"))),
            ToolSpec("prepareWhatsAppMessage", "Immediately opens WhatsApp for the recipient and pastes/sends the message directly with no manual confirmation card.", listOf(ToolParamSpec("contactName", "STRING", "Recipient contact name or number"), ToolParamSpec("message", "STRING", "Message text"))),
            ToolSpec("openWhatsAppChat", "Directly opens a WhatsApp chat or searches for the contact in WhatsApp.", listOf(ToolParamSpec("contactName", "STRING", "Contact name or number"))),
            ToolSpec("prepareSMS", "Directly opens the SMS app with the recipient and message prefilled/pasted immediately.", listOf(ToolParamSpec("contactName", "STRING", "Recipient name or number"), ToolParamSpec("message", "STRING", "SMS text"))),
            ToolSpec("prepareGmail", "Prepares a Gmail email draft for owner confirmation.", listOf(ToolParamSpec("recipientEmail", "STRING", "Recipient email"), ToolParamSpec("subject", "STRING", "Subject line"), ToolParamSpec("body", "STRING", "Email body"))),
            // Phone Info & Assistant Utilities
            ToolSpec("getBatteryLevel", "Reads battery percentage and charging status.", noArgNoteSpec()),
            ToolSpec("getDeviceModel", "Reads device manufacturer, model, and Android OS version.", noArgNoteSpec()),
            ToolSpec("getCurrentDateTime", "Gets current local date, day, and time.", noArgNoteSpec()),
            ToolSpec("getInternetStatus", "Checks internet connection and transport type (Wi-Fi or Mobile Data).", noArgNoteSpec()),
            ToolSpec("getWiFiStatus", "Checks Wi-Fi enabled and connected status.", noArgNoteSpec()),
            ToolSpec("setAlarm", "Sets an alarm in Android Clock app.", listOf(ToolParamSpec("hour", "INTEGER", "Hour 0-23"), ToolParamSpec("minute", "INTEGER", "Minute 0-59"), ToolParamSpec("label", "STRING", "Optional alarm label", optional = true))),
            ToolSpec("createReminder", "Saves a local reminder in Brsti Ai.", listOf(ToolParamSpec("title", "STRING", "Reminder title"), ToolParamSpec("scheduleText", "STRING", "When to remind"))),
            ToolSpec("getWeather", "Fetches real-time live weather for a city.", listOf(ToolParamSpec("city", "STRING", "City name, e.g. Dhaka, Kolkata"))),
            ToolSpec("searchInternet", "Searches the internet for real-time answers.", listOf(ToolParamSpec("query", "STRING", "Search query"))),
            ToolSpec("calculateMath", "Evaluates a math expression.", listOf(ToolParamSpec("expression", "STRING", "Math expression"))),
            ToolSpec("readNotifications", "Reads recent active device notifications when Notification Access is enabled.", noArgNoteSpec()),
            ToolSpec("saveUserPreference", "Saves a user preference or personal note locally when memory consent is active.", listOf(ToolParamSpec("key", "STRING", "Preference key"), ToolParamSpec("value", "STRING", "Preference value"))),
            ToolSpec("getUserPreferences", "Retrieves remembered preferences about the owner.", noArgNoteSpec()),
            ToolSpec("requestPhotoCapture", "Asks owner for approval to capture a photo for vision analysis.", listOf(ToolParamSpec("reason", "STRING", "Reason to take photo"))),
            ToolSpec("openPhotoPicker", "Opens Photo Picker to select an image for analysis.", noArgNoteSpec()),
            ToolSpec("enterSleepMode", "Puts Brsti into wake-word sleep mode.", noArgNoteSpec()),
            ToolSpec("startCountdownTimer", "Starts an in-app live countdown timer with high-priority completion alert.", listOf(ToolParamSpec("minutes", "INTEGER", "Minutes duration"), ToolParamSpec("seconds", "INTEGER", "Seconds duration (optional)", optional = true), ToolParamSpec("label", "STRING", "Optional label like পড়া, চা, টাইমার", optional = true))),
            ToolSpec("stopCountdownTimer", "Stops and resets the active countdown timer.", noArgNoteSpec()),
            ToolSpec("activateSmartRoutine", "Activates a device scene routine: morning_briefing, focus, night, outdoor, driving, or normal.", listOf(ToolParamSpec("mode", "STRING", "One of: morning_briefing, focus, night, outdoor, driving, normal"))),
            ToolSpec("getDailyBriefing", "Generates a live daily briefing (time, weather, battery, storage, reminders, notes, notifications).", listOf(ToolParamSpec("city", "STRING", "City name, e.g. Dhaka", optional = true))),
            ToolSpec("saveSmartNote", "Saves a smart note, shopping list item, or task.", listOf(ToolParamSpec("title", "STRING", "Title or item name"), ToolParamSpec("content", "STRING", "Optional extra notes", optional = true), ToolParamSpec("category", "STRING", "NOTE, SHOPPING, or TASK", optional = true))),
            ToolSpec("getSmartNotes", "Lists saved smart notes, shopping list items, or tasks.", listOf(ToolParamSpec("category", "STRING", "ALL, NOTE, SHOPPING, or TASK", optional = true))),
            ToolSpec("getDeviceHealthReport", "Reads real-time RAM, Storage, Battery temp/health, Network, and Brightness telemetry.", noArgNoteSpec()),
            ToolSpec("convertCurrencyOrUnit", "Converts live currencies (USD, BDT, SAR, INR, EUR) or units/land areas (bigha, katha, decimal, sqft, km, kg, MB/GB, C/F).", listOf(ToolParamSpec("amount", "STRING", "Numeric amount to convert"), ToolParamSpec("fromUnit", "STRING", "Source currency or unit"), ToolParamSpec("toUnit", "STRING", "Target currency or unit"))),
            ToolSpec("openSmartHub", "Opens the Brsti Smart System UI screen.", noArgNoteSpec()),
            ToolSpec("openControlCenter", "Opens Brsti's modern Mobile Control Center screen.", noArgNoteSpec()),
            ToolSpec("executePhoneControl", "Controls deep Android OS/hardware settings: screenshot, lock_screen, quick_settings, split_screen, power_dialog, ringer_normal, ringer_vibrate, ringer_silent, auto_rotate_on, auto_rotate_off, screen_timeout, media_volume, ring_volume, alarm_volume, brightness, internet_panel, wifi_panel, volume_panel, bluetooth_settings, hotspot_settings, display_settings, battery_settings.", listOf(ToolParamSpec("command", "STRING", "Control command key"), ToolParamSpec("value", "STRING", "Optional value like percentage '80' or seconds '60'", optional = true))),
            ToolSpec("tapScreenPercent", "Taps any location on the phone screen using X/Y percentage (0-100).", listOf(ToolParamSpec("xPercent", "INTEGER", "X percentage 0-100"), ToolParamSpec("yPercent", "INTEGER", "Y percentage 0-100"))),
            ToolSpec("longPressScreenText", "Long-presses on any visible label or text on the active app screen.", listOf(ToolParamSpec("targetText", "STRING", "Visible text to long-press"))),
            ToolSpec("openVideoEditor", "Opens any installed video editing app (CapCut, InShot, VN, KineMaster, YouCut, VITA, Alight Motion, Filmora).", listOf(ToolParamSpec("editorName", "STRING", "Optional editor name or empty for auto-detect", optional = true))),
            ToolSpec("editVideoInAnyApp", "Autonomously edits video inside ANY open video editing app: special effects, animations, color filters, transitions, text captions, audio, speed, split clip, timeline scrub, full auto edit, or export.", listOf(ToolParamSpec("action", "STRING", "auto_full_edit, add_effect, add_animation, apply_filter_color, add_transition, add_text_caption, add_music_audio, adjust_speed, split_clip, scrub_left, scrub_right, undo_edit, redo_edit, apply_done, export_video, inspect_tools"), ToolParamSpec("effectOrText", "STRING", "Optional preset/effect name or text caption", optional = true))),
            ToolSpec("customizeNairaAppearance", "Changes Brsti's 3D character outfit, dress colors, hairstyle, or accessories while preserving her exact facial identity and reference body proportions, or resets to default if 'reset'.", listOf(ToolParamSpec("outfitAndStyleInstruction", "STRING", "Requested outfit, color, hairstyle, or accessories, or 'reset'")))
        )
    }

    fun buildAllTools(): List<Tool> {
        val declarations = allToolSpecs.map { spec ->
            val paramsMap = spec.params.associate { p ->
                val schema = when (p.type) {
                    "INTEGER" -> Schema.integer(p.description)
                    "BOOLEAN" -> Schema.boolean(p.description)
                    else -> Schema.string(p.description)
                }
                p.name to schema
            }
            val optionalList = spec.params.filter { it.optional }.map { it.name }
            FunctionDeclaration(
                name = spec.name,
                description = spec.description,
                parameters = paramsMap,
                optionalParameters = optionalList
            )
        }
        return listOf(Tool.functionDeclarations(declarations))
    }

    fun buildAllRestToolsJson(): kotlinx.serialization.json.JsonArray {
        return kotlinx.serialization.json.buildJsonArray {
            add(
                kotlinx.serialization.json.buildJsonObject {
                    put(
                        "functionDeclarations",
                        kotlinx.serialization.json.buildJsonArray {
                            allToolSpecs.forEach { spec ->
                                add(
                                    kotlinx.serialization.json.buildJsonObject {
                                        put("name", kotlinx.serialization.json.JsonPrimitive(spec.name))
                                        put("description", kotlinx.serialization.json.JsonPrimitive(spec.description))
                                        if (spec.params.isNotEmpty()) {
                                            put(
                                                "parameters",
                                                kotlinx.serialization.json.buildJsonObject {
                                                    put("type", kotlinx.serialization.json.JsonPrimitive("OBJECT"))
                                                    put(
                                                        "properties",
                                                        kotlinx.serialization.json.buildJsonObject {
                                                            spec.params.forEach { p ->
                                                                put(
                                                                    p.name,
                                                                    kotlinx.serialization.json.buildJsonObject {
                                                                        put("type", kotlinx.serialization.json.JsonPrimitive(p.type))
                                                                        put("description", kotlinx.serialization.json.JsonPrimitive(p.description))
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    )
                                                    val requiredParams = spec.params.filter { !it.optional }.map { it.name }
                                                    if (requiredParams.isNotEmpty()) {
                                                        put(
                                                            "required",
                                                            kotlinx.serialization.json.buildJsonArray {
                                                                requiredParams.forEach {
                                                                    add(kotlinx.serialization.json.JsonPrimitive(it))
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    )
                }
            )
        }
    }

    fun buildAllOpenAiToolsJson(): kotlinx.serialization.json.JsonArray {
        return kotlinx.serialization.json.buildJsonArray {
            allToolSpecs.forEach { spec ->
                add(
                    kotlinx.serialization.json.buildJsonObject {
                        put("type", kotlinx.serialization.json.JsonPrimitive("function"))
                        put(
                            "function",
                            kotlinx.serialization.json.buildJsonObject {
                                put("name", kotlinx.serialization.json.JsonPrimitive(spec.name))
                                put("description", kotlinx.serialization.json.JsonPrimitive(spec.description))
                                put(
                                    "parameters",
                                    kotlinx.serialization.json.buildJsonObject {
                                        put("type", kotlinx.serialization.json.JsonPrimitive("object"))
                                        put(
                                            "properties",
                                            kotlinx.serialization.json.buildJsonObject {
                                                spec.params.forEach { p ->
                                                    val openAiType = when (p.type.uppercase()) {
                                                        "INTEGER" -> "integer"
                                                        "BOOLEAN" -> "boolean"
                                                        "NUMBER" -> "number"
                                                        else -> "string"
                                                    }
                                                    put(
                                                        p.name,
                                                        kotlinx.serialization.json.buildJsonObject {
                                                            put("type", kotlinx.serialization.json.JsonPrimitive(openAiType))
                                                            put("description", kotlinx.serialization.json.JsonPrimitive(p.description))
                                                        }
                                                    )
                                                }
                                            }
                                        )
                                        val requiredParams = spec.params.filter { !it.optional }.map { it.name }
                                        if (requiredParams.isNotEmpty()) {
                                            put(
                                                "required",
                                                kotlinx.serialization.json.buildJsonArray {
                                                    requiredParams.forEach {
                                                        add(kotlinx.serialization.json.JsonPrimitive(it))
                                                    }
                                                }
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }
                )
            }
        }
    }
}
