package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.example.voice.VoiceMessageSender
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.abs

private const val TAG = "BrstiAccessibility"

/**
 * Opt-in AccessibilityService allowing BRSTI AI to return to Home Screen from any app,
 * scroll/swipe inside any app, type or paste text directly into any active input box,
 * record/send voice notes, answer/end active app calls, and navigate system screens.
 */
class BrstiAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "BrstiAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand node/gesture execution only; no passive keylogging or background scraping.
    }

    override fun onInterrupt() {
        Log.d(TAG, "BrstiAccessibilityService interrupted")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    fun getForegroundAppPackage(): String? {
        return getActiveForeignAppWindow()?.first
    }

    private fun getActiveForeignAppWindow(): Pair<String, AccessibilityNodeInfo>? {
        val ownPkg = applicationContext.packageName
        val ignoredPrefixes = listOf("com.android.systemui")

        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        val appRoots = allWindows
            .filter { win ->
                win.type == AccessibilityWindowInfo.TYPE_APPLICATION && win.root != null
            }
            .sortedByDescending { if (it.isActive || it.isFocused) 1 else 0 }
            .mapNotNull { it.root }

        for (root in appRoots) {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != ownPkg && ignoredPrefixes.none { pkg.startsWith(it) }) {
                return pkg to root
            }
        }

        val activeRoot = rootInActiveWindow ?: return null
        val activePkg = activeRoot.packageName?.toString().orEmpty()
        return if (activePkg.isNotBlank() && activePkg != ownPkg && ignoredPrefixes.none { activePkg.startsWith(it) }) {
            activePkg to activeRoot
        } else {
            null
        }
    }

    private fun collectCandidateRoots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            windows?.forEach { win ->
                win.root?.let { list.add(it) }
            }
        }
        rootInActiveWindow?.let { r ->
            if (list.none { it == r }) list.add(r)
        }
        return list
    }

    suspend fun scrollScreen(direction: String): Result<String> {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat().coerceAtLeast(360f)
        val h = dm.heightPixels.toFloat().coerceAtLeast(640f)

        val norm = direction.lowercase().trim()
        val (startX, startY, endX, endY) = when (norm) {
            "up", "উপরে" -> listOf(w * 0.50f, h * 0.30f, w * 0.50f, h * 0.78f)
            "left", "বামে" -> listOf(w * 0.84f, h * 0.50f, w * 0.16f, h * 0.50f)
            "right", "ডানে" -> listOf(w * 0.16f, h * 0.50f, w * 0.84f, h * 0.50f)
            else -> listOf(w * 0.50f, h * 0.76f, w * 0.50f, h * 0.26f) // "down"
        }

        val gestureOk = performSwipeGesture(startX, startY, endX, endY, durationMs = 340L)
        if (gestureOk) {
            return Result.success("Scrolled $norm cleanly.")
        }

        val forward = norm == "down" || norm == "নিচে" || norm == "right"
        val nodeAction = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
        val scrolledNode = root?.let { findFirstScrollable(it)?.performAction(nodeAction) } ?: false
        return if (scrolledNode) {
            Result.success("Scrolled $norm using node action.")
        } else {
            Result.failure(IllegalStateException("Could not scroll $norm on this screen."))
        }
    }

    suspend fun clickOnText(query: String): Result<String> {
        val clean = query.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Empty target text"))

        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
            ?: return Result.failure(IllegalStateException("Active screen window unavailable"))

        val matchedNode = findMatchingNode(root, clean)
            ?: return Result.failure(IllegalStateException("No visible button or text matching '$clean'"))

        var clickable: AccessibilityNodeInfo? = matchedNode
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return Result.success("Clicked '$clean'.")
        }

        val rect = Rect()
        matchedNode.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val tapOk = performTapGesture(rect.exactCenterX(), rect.exactCenterY())
            if (tapOk) return Result.success("Tapped '$clean'.")
        }

        return Result.failure(IllegalStateException("Found '$clean' but it could not be clicked."))
    }

    suspend fun pasteOrTypeText(rawText: String, autoSubmit: Boolean = false): Result<String> {
        val textToInsert = rawText.trim()
        if (textToInsert.isEmpty()) {
            return Result.failure(IllegalArgumentException("পেস্ট করার মতো কোনো লেখা নেই।"))
        }

        // Put into system clipboard first so ACTION_PASTE always has the exact text ready.
        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BRSTI", textToInsert))
        }

        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
            ?: return Result.failure(IllegalStateException("বর্তমান অ্যাপের স্ক্রিন পাওয়া যায়নি।"))

        val editable = findBestEditableNode(root)
            ?: return Result.failure(IllegalStateException("এই স্ক্রিনে কোনো লেখার ঘর (Text box) পাওয়া যায়নি।"))

        // Focus or tap the input field first
        if (!editable.isFocused) {
            editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            editable.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            val rect = Rect()
            editable.getBoundsInScreen(rect)
            if (!rect.isEmpty) {
                performTapGesture(rect.exactCenterX(), rect.exactCenterY())
            }
            delay(140L)
        }

        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, textToInsert)
        }
        var inserted = editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        if (!inserted) {
            inserted = editable.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        if (!inserted) {
            val freshFocus = (getActiveForeignAppWindow()?.second ?: rootInActiveWindow)
                ?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (freshFocus != null) {
                inserted = freshFocus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs) ||
                    freshFocus.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
        }

        if (!inserted) {
            return Result.failure(IllegalStateException("ক্লিপবোর্ডে কপি হয়েছে, কিন্তু এই ইনপুট বক্সে স্বয়ংক্রিয়ভাবে বসানো যায়নি।"))
        }

        if (autoSubmit) {
            delay(280L)
            tryTriggerSendOrIme(editable)
        }

        return Result.success(
            if (autoSubmit) "লেখা পেস্ট করে পাঠানো হয়েছে।" else "লেখাটি ইনপুট বক্সে পেস্ট করা হয়েছে।"
        )
    }

    suspend fun tryTriggerSendOrIme(anchorNode: AccessibilityNodeInfo? = null): Boolean {
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return false
        val sendLabels = listOf("send", "পাঠান", "পাঠাও", "submit", "search", "খুঁজুন", "go", "done")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim().orEmpty().lowercase()
            val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val matchesSend = sendLabels.any { lbl ->
                text == lbl || desc == lbl || desc.contains("send") || desc.contains("পাঠান") ||
                    viewId.endsWith(":id/send") || viewId.endsWith("send_button") || viewId.contains("btn_send")
            }
            if (matchesSend && node.isVisibleToUser) {
                var target: AccessibilityNodeInfo? = node
                while (target != null && !target.isClickable) target = target.parent
                if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (!rect.isEmpty && performTapGesture(rect.exactCenterX(), rect.exactCenterY())) {
                    return true
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && anchorNode != null) {
            return anchorNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return false
    }

    suspend fun searchInCurrentApp(rawQuery: String): Result<String> {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            return Result.failure(IllegalArgumentException("সার্চ করার জন্য কিছু লিখে বা বলে দিন।"))
        }

        runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("BRSTI_SEARCH", query))
        }

        var root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
            ?: return Result.failure(IllegalStateException("বর্তমান অ্যাপের স্ক্রিন পাওয়া যায়নি।"))

        var searchField = findSearchEditableNode(root)
        if (searchField == null) {
            val trigger = findSearchTriggerNode(root)
            if (trigger != null) {
                var clickable: AccessibilityNodeInfo? = trigger
                while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                val clicked = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) ?: false
                if (!clicked) {
                    val rect = Rect()
                    trigger.getBoundsInScreen(rect)
                    if (!rect.isEmpty) {
                        performTapGesture(rect.exactCenterX(), rect.exactCenterY())
                    }
                }
                delay(520L)
                root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: root
                searchField = findSearchEditableNode(root) ?: findBestEditableNode(root)
            }
        }

        val targetField = searchField
            ?: return Result.failure(IllegalStateException("এই অ্যাপে সার্চ বক্স পাওয়া যায়নি।"))

        targetField.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetField.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val rect = Rect()
        targetField.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            performTapGesture(rect.exactCenterX(), rect.exactCenterY())
        }
        delay(180L)

        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
        }
        var typed = targetField.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        if (!typed) {
            typed = targetField.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }
        if (!typed) {
            val freshFocus = (getActiveForeignAppWindow()?.second ?: rootInActiveWindow)
                ?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (freshFocus != null) {
                typed = freshFocus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs) ||
                    freshFocus.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
        }
        if (!typed) {
            return Result.failure(IllegalStateException("সার্চ বক্সে লেখা বসানো যায়নি, ক্লিপবোর্ডে কপি করা আছে।"))
        }

        delay(260L)
        val activeFocus = (getActiveForeignAppWindow()?.second ?: rootInActiveWindow)
            ?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: targetField
        tryTriggerSearchSubmit(activeFocus)
        return Result.success("সার্চ বক্সে '$query' লিখে সার্চ করা হয়েছে।")
    }

    private suspend fun tryTriggerSearchSubmit(anchorNode: AccessibilityNodeInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (anchorNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                return true
            }
        }
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return false
        val searchActionLabels = listOf("search", "খুঁজুন", "সার্চ", "go", "submit", "enter", "magnifying")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && !node.isEditable) {
                val text = node.text?.toString()?.trim().orEmpty().lowercase()
                val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                val isSearchSubmit = searchActionLabels.any { kw ->
                    text == kw || desc == kw || desc.contains("search") || desc.contains("খুঁজ") ||
                        viewId.contains("search_go_btn") || viewId.contains("search_submit") ||
                        viewId.endsWith("search_button")
                }
                if (isSearchSubmit) {
                    var target: AccessibilityNodeInfo? = node
                    while (target != null && !target.isClickable) target = target.parent
                    if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (!rect.isEmpty && performTapGesture(rect.exactCenterX(), rect.exactCenterY())) {
                        return true
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return false
    }

    private fun findSearchEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val searchHints = listOf("search", "query", "খুঁজ", "সার্চ", "url", "address", "find")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var anyEditable: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable && node.isVisibleToUser) {
                if (anyEditable == null) anyEditable = node
                val text = node.text?.toString()?.lowercase().orEmpty()
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.lowercase().orEmpty()
                } else ""
                val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
                val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                val looksLikeSearch = searchHints.any { kw ->
                    text.contains(kw) || hint.contains(kw) || desc.contains(kw) || viewId.contains(kw)
                }
                if (looksLikeSearch) return node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return anyEditable
    }

    private fun findSearchTriggerNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val triggerKeywords = listOf("search", "খুঁজ", "সার্চ", "find", "menu_search", "action_search")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var fallbackTrigger: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val text = node.text?.toString()?.trim().orEmpty().lowercase()
                val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                val matches = triggerKeywords.any { kw ->
                    text.contains(kw) || desc.contains(kw) || viewId.contains(kw)
                }
                if (matches) {
                    if (viewId.contains("search") || desc.equals("search", true) || desc.contains("search ")) {
                        return node
                    }
                    if (fallbackTrigger == null) fallbackTrigger = node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return fallbackTrigger
    }

    fun performNavigation(actionName: String): Result<String> = performAdvancedSystemAction(actionName)

    fun performAdvancedSystemAction(actionName: String): Result<String> {
        val norm = actionName.lowercase().trim()
        val code = when (norm) {
            "back", "ব্যাক", "পিছনে" -> GLOBAL_ACTION_BACK
            "home", "হোম" -> GLOBAL_ACTION_HOME
            "recents", "recent", "রিসেন্ট" -> GLOBAL_ACTION_RECENTS
            "notifications", "notification", "নোটিফিকেশন" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings", "quicksettings", "control_panel", "কুইক সেটিংস" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power", "power_dialog", "power_menu", "পাওয়ার" -> GLOBAL_ACTION_POWER_DIALOG
            "split", "split_screen", "স্প্লিট" -> GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            "lock", "lock_screen", "screen_off", "স্ক্রিন লক", "লক" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    GLOBAL_ACTION_LOCK_SCREEN
                } else {
                    return Result.failure(IllegalStateException("এই Android ভার্সনে স্ক্রিন লক সাপোর্ট করে না।"))
                }
            }
            "screenshot", "take_screenshot", "capture_screen", "স্ক্রিনশট" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    GLOBAL_ACTION_TAKE_SCREENSHOT
                } else {
                    return Result.failure(IllegalStateException("এই Android ভার্সনে অটোমেটিক স্ক্রিনশট সাপোর্ট করে না।"))
                }
            }
            else -> return Result.failure(IllegalArgumentException("অসমর্থিত সিস্টেম কমান্ড: $actionName"))
        }
        val ok = performGlobalAction(code)
        return if (ok) {
            Result.success("সিস্টেম কমান্ড সম্পন্ন: $actionName")
        } else {
            Result.failure(IllegalStateException("সিস্টেম এই অ্যাকশনটি চালাতে দেয়নি: $actionName"))
        }
    }

    suspend fun tapScreenByPercent(xPercent: Float, yPercent: Float): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return Result.failure(IllegalStateException("এই ডিভাইসে টাচ জেসচার সাপোর্ট করে না।"))
        }
        val dm = resources.displayMetrics
        val safeX = xPercent.coerceIn(2f, 98f)
        val safeY = yPercent.coerceIn(2f, 98f)
        val px = (dm.widthPixels * safeX) / 100f
        val py = (dm.heightPixels * safeY) / 100f
        val ok = performTapGesture(px, py)
        return if (ok) {
            Result.success("স্ক্রিনের (${safeX.toInt()}%, ${safeY.toInt()}%) অবস্থানে ট্যাপ করা হয়েছে।")
        } else {
            Result.failure(IllegalStateException("নির্দিষ্ট অবস্থানে ট্যাপ করা যায়নি।"))
        }
    }

    suspend fun longPressOnText(targetText: String): Result<String> {
        val clean = targetText.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("কিসের উপর চেপে ধরতে হবে তা বলুন।"))
        }
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
            ?: return Result.failure(IllegalStateException("বর্তমান স্ক্রিনের তথ্য পাওয়া যায়নি।"))
        val match = findMatchingNode(root, clean)
            ?: return Result.failure(IllegalStateException("'$clean' স্ক্রিনে পাওয়া যায়নি।"))

        var clickable: AccessibilityNodeInfo? = match
        while (clickable != null && !clickable.isLongClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
            return Result.success("'$clean'-এর উপর লং-প্রেস করা হয়েছে।")
        }

        val bounds = Rect()
        match.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            val held = performLongHoldGesture(bounds.exactCenterX(), bounds.exactCenterY(), 750L)
            if (held) {
                return Result.success("'$clean'-এর উপর ট্যাপ করে ধরে রাখা হয়েছে।")
            }
        }
        return Result.failure(IllegalStateException("'$clean'-এর উপর লং-প্রেস করা যায়নি।"))
    }

    data class VisibleUiElement(
        val label: String,
        val centerXPercent: Int,
        val centerYPercent: Int,
        val isClickable: Boolean,
        val viewId: String
    )

    fun inspectVisibleUiElements(limit: Int = 45): List<VisibleUiElement> {
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return emptyList()
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat().coerceAtLeast(360f)
        val h = dm.heightPixels.toFloat().coerceAtLeast(640f)
        val results = mutableListOf<VisibleUiElement>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && results.size < limit) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val label = sequenceOf(
                    node.text?.toString()?.trim().orEmpty(),
                    node.contentDescription?.toString()?.trim().orEmpty()
                ).firstOrNull { it.isNotBlank() }.orEmpty()
                val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                if (!bounds.isEmpty && (label.isNotBlank() || node.isClickable)) {
                    val cx = ((bounds.exactCenterX() / w) * 100f).toInt().coerceIn(0, 100)
                    val cy = ((bounds.exactCenterY() / h) * 100f).toInt().coerceIn(0, 100)
                    val resolvedLabel = label.ifBlank { viewId }
                    if (resolvedLabel.isNotBlank()) {
                        results.add(
                            VisibleUiElement(
                                label = resolvedLabel.take(40),
                                centerXPercent = cx,
                                centerYPercent = cy,
                                isClickable = node.isClickable,
                                viewId = viewId
                            )
                        )
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return results
    }

    suspend fun dragPercentGesture(
        x1Percent: Float,
        y1Percent: Float,
        x2Percent: Float,
        y2Percent: Float,
        durationMs: Long = 380L
    ): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat().coerceAtLeast(360f)
        val h = dm.heightPixels.toFloat().coerceAtLeast(640f)
        return performSwipeGesture(
            x1 = w * (x1Percent.coerceIn(2f, 98f) / 100f),
            y1 = h * (y1Percent.coerceIn(2f, 98f) / 100f),
            x2 = w * (x2Percent.coerceIn(2f, 98f) / 100f),
            y2 = h * (y2Percent.coerceIn(2f, 98f) / 100f),
            durationMs = durationMs
        )
    }

    suspend fun clickBestMatchingLabels(
        keywords: List<String>,
        swipeToolbarIfMissing: Boolean = true
    ): Result<String> {
        val cleanKeywords = keywords.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanKeywords.isEmpty()) return Result.failure(IllegalArgumentException("কোনো বাটনের নাম দেওয়া হয়নি।"))

        suspend fun attemptFindAndClick(): Result<String>? {
            val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return null
            for (kw in cleanKeywords) {
                val match = findNodeByTextDescOrViewId(root, kw) ?: continue
                var clickable: AccessibilityNodeInfo? = match
                while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return Result.success(kw)
                }
                val bounds = Rect()
                match.getBoundsInScreen(bounds)
                if (!bounds.isEmpty && performTapGesture(bounds.exactCenterX(), bounds.exactCenterY())) {
                    return Result.success(kw)
                }
            }
            return null
        }

        attemptFindAndClick()?.let { return it }

        if (swipeToolbarIfMissing) {
            // Many video editors place Effects/Animation/Filter inside a bottom horizontal toolbar (~90% Y).
            val swipes = listOf(
                Pair(80f, 22f),
                Pair(80f, 22f),
                Pair(22f, 82f)
            )
            for ((fromX, toX) in swipes) {
                dragPercentGesture(fromX, 90f, toX, 90f, durationMs = 320L)
                delay(280L)
                attemptFindAndClick()?.let { return it }
            }
        }

        return Result.failure(
            IllegalStateException("এই স্ক্রিনে (${cleanKeywords.take(3).joinToString("/")}) বাটন খুঁজে পাওয়া যায়নি।")
        )
    }

    suspend fun tapConfirmCheckmarkIfVisible(): Boolean {
        val confirmKeywords = listOf(
            "apply", "done", "confirm", "save", "ok", "check", "tick",
            "checkmark", "✓", "✔", "সম্পন্ন", "নিশ্চিত", "btn_done", "iv_done", "ic_check", "confirm_btn"
        )
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return false
        for (kw in confirmKeywords) {
            val match = findNodeByTextDescOrViewId(root, kw) ?: continue
            var clickable: AccessibilityNodeInfo? = match
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            val bounds = Rect()
            match.getBoundsInScreen(bounds)
            if (!bounds.isEmpty && performTapGesture(bounds.exactCenterX(), bounds.exactCenterY())) {
                return true
            }
        }
        return false
    }

    suspend fun selectPresetOrFirstEffectCard(preferredName: String): Result<String> {
        val trimmed = preferredName.trim()
        if (trimmed.isNotEmpty()) {
            val found = clickBestMatchingLabels(listOf(trimmed), swipeToolbarIfMissing = false)
            if (found.isSuccess) {
                delay(420L)
                tapConfirmCheckmarkIfVisible()
                return Result.success("'$trimmed' ইফেক্ট/প্রিসেট প্রয়োগ করা হয়েছে।")
            }
        }

        // Look for visible clickable preset cards in lower half (60%..84% Y) avoiding VIP/Pro lock items
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow
        val dm = resources.displayMetrics
        if (root != null) {
            val candidates = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node.isVisibleToUser && node.isClickable) {
                    val r = Rect()
                    node.getBoundsInScreen(r)
                    val label = "${node.text?.toString().orEmpty()} ${node.contentDescription?.toString().orEmpty()}".lowercase()
                    val isProOrCancel = label.contains("pro") || label.contains("vip") ||
                        label.contains("none") || label.contains("cancel") || label.contains("back")
                    if (!isProOrCancel &&
                        r.centerY() in (dm.heightPixels * 0.56f).toInt()..(dm.heightPixels * 0.85f).toInt() &&
                        r.width() in 60..(dm.widthPixels / 2)
                    ) {
                        candidates.add(node to r)
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
            }
            val pick = candidates.drop(1).firstOrNull() ?: candidates.firstOrNull()
            if (pick != null) {
                val ok = pick.first.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
                    performTapGesture(pick.second.exactCenterX(), pick.second.exactCenterY())
                if (ok) {
                    delay(450L)
                    tapConfirmCheckmarkIfVisible()
                    val pickedLabel = pick.first.text?.toString()?.takeIf { it.isNotBlank() } ?: "প্রথম ফ্রি প্রিসেট"
                    return Result.success("'$pickedLabel' প্রিসেট বাছাই করে প্রয়োগ করা হয়েছে।")
                }
            }
        }

        // Clean spatial fallback tap inside lower-left effect grid slot (~28%, 73%)
        val tapped = tapScreenByPercent(28f, 73f).isSuccess
        return if (tapped) {
            delay(450L)
            tapConfirmCheckmarkIfVisible()
            Result.success("ইফেক্ট/অ্যানিমেশন কার্ড সিলেক্ট করে অ্যাপ্লাই করা হয়েছে।")
        } else {
            Result.failure(IllegalStateException("ইফেক্ট কার্ড সিলেক্ট করা যায়নি।"))
        }
    }

    private fun findNodeByTextDescOrViewId(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var partial: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
                if (text.equals(query, ignoreCase = true) || desc.equals(query, ignoreCase = true)) {
                    return node
                }
                if (partial == null && (
                        text.contains(query, ignoreCase = true) ||
                            desc.contains(query, ignoreCase = true) ||
                            viewId.contains(query, ignoreCase = true)
                        )
                ) {
                    partial = node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return partial
    }

    private fun findBestEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focused ->
            if (focused.isEditable) return focused
        }
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var fallbackEditable: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isEditable && node.isVisibleToUser) {
                if (node.isFocused) return node
                fallbackEditable = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return fallbackEditable
    }

    private suspend fun performSwipeGesture(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceAtLeast(100L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAsync(gesture)
    }

    private suspend fun performTapGesture(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAsync(gesture)
    }

    suspend fun recordAndSendVoiceNote(wavFile: File, audioDurationMs: Long): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return Result.failure(IllegalStateException("এই ডিভাইস ভার্সনে ভয়েস রেকর্ড জেসচার সাপোর্ট করে না।"))
        }
        val foreign = getActiveForeignAppWindow()
            ?: return Result.failure(IllegalStateException("ভয়েস নোট সরাসরি রেকর্ড করতে টার্গেট চ্যাট অ্যাপ (যেমন WhatsApp/Messenger/Imo) খোলা থাকতে হবে।"))
        val (activePkg, root) = foreign

        val micNode = findVoiceMicNode(root)
            ?: return Result.failure(IllegalStateException("এই অ্যাপ ($activePkg)-এর চ্যাটে ভয়েস রেকর্ড (মাইক) বাটন পাওয়া যায়নি।"))

        val rect = Rect()
        micNode.getBoundsInScreen(rect)
        if (rect.isEmpty) {
            return Result.failure(IllegalStateException("মাইক বাটনের অবস্থান পাওয়া যায়নি।"))
        }

        val warmUpDelayMs = 680L
        val holdMs = (warmUpDelayMs + audioDurationMs + 500L).coerceIn(2200L, 50_000L)
        var holdCompleted = false
        var playOk = false
        val holdAbortedEarly = java.util.concurrent.atomic.AtomicBoolean(false)

        coroutineScope {
            val holdJob = launch {
                holdCompleted = performLongHoldGesture(
                    x = rect.exactCenterX(),
                    y = rect.exactCenterY(),
                    durationMs = holdMs,
                    onEarlyAbort = { holdAbortedEarly.set(true) }
                )
            }
            delay(warmUpDelayMs)
            if (!holdAbortedEarly.get()) {
                playOk = VoiceMessageSender.playVoiceFileLoudlyForRecording(
                    context = applicationContext,
                    wavFile = wavFile,
                    shouldAbort = { holdAbortedEarly.get() }
                )
            }
            holdJob.join()
        }

        return if (holdCompleted && playOk && !holdAbortedEarly.get()) {
            delay(380L)
            tryTapVoicePreviewSendButton()
            Result.success("চলতি চ্যাটে বৃষ্টির মিষ্টি কণ্ঠে ভয়েস মেসেজ রেকর্ড করে পাঠানো হয়েছে!")
        } else {
            Result.failure(IllegalStateException("ভয়েস রেকর্ড হোল্ড সম্পন্ন হয়নি ($activePkg), সরাসরি অডিও ফাইল শেয়ার করা হচ্ছে।"))
        }
    }

    /**
     * Searches active windows (Phone Dialer, WhatsApp, Messenger, Telegram, Imo, Viber, Instagram)
     * for an incoming call Answer / Accept button or swipe-up target and answers it automatically.
     */
    suspend fun answerActiveAppCall(): Boolean {
        val ownPkg = applicationContext.packageName
        val roots = collectCandidateRoots()
            .filter { it.packageName?.toString() != ownPkg }

        val answerKeywords = listOf(
            "answer", "accept", "pick up", "receive", "join", "audio call",
            "উত্তর", "গ্রহণ", "রিসিভ", "কল ধর"
        )
        val negativeKeywords = listOf(
            "decline", "reject", "hang", "end", "dismiss", "cancel", "mute", "speaker", "কাট", "বাতিল"
        )

        for (root in roots) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node.isVisibleToUser) {
                    val text = node.text?.toString()?.trim().orEmpty().lowercase()
                    val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                    val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                    val combined = "$text $desc $viewId"

                    val isNeg = negativeKeywords.any { combined.contains(it) }
                    val isAnswer = !isNeg && (
                        answerKeywords.any { combined.contains(it) } ||
                            viewId.contains("answer_call") ||
                            viewId.contains("accept_call") ||
                            viewId.endsWith(":id/answer") ||
                            viewId.endsWith(":id/accept")
                        )
                    if (isAnswer) {
                        var target: AccessibilityNodeInfo? = node
                        while (target != null && !target.isClickable) target = target.parent
                        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (!rect.isEmpty && performTapGesture(rect.exactCenterX(), rect.exactCenterY())) {
                            return true
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
            }
        }
        return false
    }

    /**
     * Searches active call / overlay / app windows for red Decline / End Call / Hang Up button
     * across Carrier Dialer, WhatsApp, Messenger, Telegram, Imo, Viber, Instagram.
     */
    suspend fun endActiveAppCall(): Boolean {
        val ownPkg = applicationContext.packageName
        val roots = collectCandidateRoots()
            .filter { it.packageName?.toString() != ownPkg }

        val endKeywords = listOf(
            "end call", "hang up", "hangup", "decline", "reject", "leave", "disconnect",
            "কল কাট", "কেটে দিন", "কাটুন", "বাতিল"
        )

        for (root in roots) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node.isVisibleToUser) {
                    val text = node.text?.toString()?.trim().orEmpty().lowercase()
                    val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                    val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                    val combined = "$text $desc $viewId"

                    val isEndCall = endKeywords.any { combined.contains(it) } ||
                        viewId.contains("end_call") ||
                        viewId.contains("hangup") ||
                        viewId.contains("decline") ||
                        viewId.contains("reject_call") ||
                        viewId.endsWith(":id/end") ||
                        viewId.endsWith(":id/leave")
                    if (isEndCall) {
                        var target: AccessibilityNodeInfo? = node
                        while (target != null && !target.isClickable) target = target.parent
                        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true
                        }
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        if (!rect.isEmpty && performTapGesture(rect.exactCenterX(), rect.exactCenterY())) {
                            return true
                        }
                    }
                }
                for (i in 0 until node.childCount) {
                    node.getChild(i)?.let(queue::addLast)
                }
            }
        }
        return false
    }

    private suspend fun tryTapVoicePreviewSendButton(): Boolean {
        val root = getActiveForeignAppWindow()?.second ?: rootInActiveWindow ?: return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser && !node.isEditable) {
                val text = node.text?.toString()?.trim().orEmpty().lowercase()
                val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                val isExplicitVoiceSend = viewId.contains("voice_send") ||
                    viewId.contains("audio_send") ||
                    desc.contains("send voice") ||
                    desc.contains("send audio") ||
                    text == "send" ||
                    text == "পাঠান"
                if (isExplicitVoiceSend) {
                    var target: AccessibilityNodeInfo? = node
                    while (target != null && !target.isClickable) target = target.parent
                    if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        return true
                    }
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    if (!rect.isEmpty && performTapGesture(rect.exactCenterX(), rect.exactCenterY())) {
                        return true
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return false
    }

    private fun findVoiceMicNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val positiveHints = listOf(
            "record voice", "voice message", "voice note", "hold to record",
            "record a voice", "voice clip", "audio clip", "send a voice",
            "ভয়েস", "ভয়েস", "মাইক", "audio message",
            "voice_note_btn", "voice_note_button", "record_btn", "ptt", "mic", "audio_record"
        )
        val negativeHints = listOf(
            "search", "keyboard", "camera", "emoji", "sticker", "সার্চ", "খুঁজ",
            "video", "call", "send", "পাঠান", "attach", "gallery", "photo", "gif"
        )
        val dm = resources.displayMetrics
        val density = dm.density.coerceAtLeast(1f)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var secondaryMic: AccessibilityNodeInfo? = null
        var bottomEditable: AccessibilityNodeInfo? = null
        val bottomEditRect = Rect()
        val clickableBottomNodes = mutableListOf<Pair<AccessibilityNodeInfo, Rect>>()

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (node.isVisibleToUser) {
                val r = Rect()
                node.getBoundsInScreen(r)
                if (node.isEditable && r.bottom > (dm.heightPixels * 0.45f)) {
                    bottomEditable = node
                    bottomEditRect.set(r)
                } else if (!node.isEditable) {
                    val text = node.text?.toString()?.trim().orEmpty().lowercase()
                    val desc = node.contentDescription?.toString()?.trim().orEmpty().lowercase()
                    val viewId = node.viewIdResourceName?.lowercase().orEmpty()
                    val combined = "$text $desc $viewId"
                    val isExcluded = negativeHints.any { combined.contains(it) }
                    if (!isExcluded) {
                        val strongMatch = viewId.contains("voice_note") ||
                            viewId.contains("record_voice") ||
                            viewId.contains("audio_record") ||
                            viewId.contains("voice_record") ||
                            desc.contains("voice message") ||
                            desc.contains("record voice") ||
                            desc.contains("record a voice") ||
                            desc.contains("voice clip") ||
                            desc.contains("voice note") ||
                            desc.contains("hold to record") ||
                            desc.contains("ভয়েস") ||
                            desc.contains("ভয়েস")
                        if (strongMatch) return node

                        if (secondaryMic == null && positiveHints.any { combined.contains(it) }) {
                            if (r.bottom > (dm.heightPixels * 0.50f)) {
                                secondaryMic = node
                            }
                        }
                        if (node.isClickable && r.bottom > (dm.heightPixels * 0.45f) && !r.isEmpty) {
                            clickableBottomNodes.add(node to r)
                        }
                    }
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        if (secondaryMic != null) return secondaryMic

        // Tier 3 (Spatial composer heuristic): rightmost compact icon beside the bottom message box
        if (bottomEditable != null && !bottomEditRect.isEmpty) {
            val spatialMic = clickableBottomNodes
                .filter { (_, rect) ->
                    abs(rect.centerY() - bottomEditRect.centerY()) < (72 * density) &&
                        rect.centerX() >= bottomEditRect.right - (16 * density) &&
                        rect.width() <= (110 * density)
                }
                .maxByOrNull { (_, rect) -> rect.centerX() }
                ?.first
            if (spatialMic != null) return spatialMic
        }
        return null
    }

    private suspend fun performLongHoldGesture(
        x: Float,
        y: Float,
        durationMs: Long,
        onEarlyAbort: () -> Unit = {}
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            onEarlyAbort()
            return false
        }
        val maxSupported = GestureDescription.getMaxGestureDuration().coerceAtLeast(10_000L)
        val safeDuration = durationMs.coerceIn(500L, maxSupported)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureAsync(
            gesture = gesture,
            timeoutMs = safeDuration + 1800L,
            onCancelledOrRejected = onEarlyAbort
        )
    }

    private suspend fun dispatchGestureAsync(
        gesture: GestureDescription,
        timeoutMs: Long = 1800L,
        onCancelledOrRejected: () -> Unit = {}
    ): Boolean {
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                mainHandler.post {
                    val dispatched = dispatchGesture(
                        gesture,
                        object : GestureResultCallback() {
                            override fun onCompleted(gestureDescription: GestureDescription?) {
                                if (cont.isActive) cont.resume(true)
                            }

                            override fun onCancelled(gestureDescription: GestureDescription?) {
                                onCancelledOrRejected()
                                if (cont.isActive) cont.resume(false)
                            }
                        },
                        mainHandler
                    )
                    if (!dispatched && cont.isActive) {
                        onCancelledOrRejected()
                        cont.resume(false)
                    }
                }
            }
        } ?: false
    }

    private fun findFirstScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstScrollable(child)
            if (found != null) return found
        }
        return null
    }

    private fun findMatchingNode(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var partialMatch: AccessibilityNodeInfo? = null
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.equals(query, ignoreCase = true) || desc.equals(query, ignoreCase = true)) {
                return node
            }
            if (partialMatch == null && (text.contains(query, ignoreCase = true) || desc.contains(query, ignoreCase = true))) {
                partialMatch = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let(queue::addLast)
            }
        }
        return partialMatch
    }

    companion object {
        @Volatile
        var instance: BrstiAccessibilityService? = null

        fun isConnected(): Boolean = instance != null
    }
}
