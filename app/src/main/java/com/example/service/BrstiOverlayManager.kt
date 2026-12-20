package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.AppContainer
import com.example.MainActivity
import com.example.data.local.BrstiSettings
import com.example.ui.components.BrstiAnimeCharacter
import com.example.ui.state.AssistantMood
import com.example.ui.theme.BrstiTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "BrstiOverlayManager"
const val EXTRA_OPEN_VIDEO_CALL = "extra_open_video_call"
const val EXTRA_START_SCREEN_SHARE = "extra_start_screen_share"

/**
 * Large, tall, full-body 3D animated anime character ("বৃষ্টি") floating over the Android Home Screen / Launcher
 * with reactive voice aura ripples around her while she talks and listens 24/7.
 */
class BrstiOverlayManager(
    private val context: Context,
    private val container: AppContainer,
    private val onToggleMute: () -> Unit,
    private val onPasteLatestText: () -> Unit,
    private val onSendVoiceNote: () -> Unit,
    private val onGoHomeScreen: () -> Unit,
    private val onLetBrstiHandleCall: () -> Unit = {},
    private val onAnswerCallManually: () -> Unit = {},
    private val onAcceptForwardedCall: () -> Unit = {},
    private val onHangUpScreenedCall: () -> Unit = {},
    private val onAutoEditVideo: () -> Unit = {},
    private val onCloseOverlay: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun isShowing(): Boolean = composeView != null

    fun showIfPermitted() {
        if (composeView != null) return
        if (!Settings.canDrawOverlays(context)) return

        runCatching {
            val metrics = context.resources.displayMetrics
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                },
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (metrics.widthPixels - (220 * metrics.density).toInt()).coerceAtLeast(16)
                y = (metrics.heightPixels * 0.36f).toInt()
            }
            layoutParams = params

            val owner = OverlayLifecycleOwner().apply {
                performRestore(null)
                handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
                handleLifecycleEvent(Lifecycle.Event.ON_START)
                handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            lifecycleOwner = owner

            val view = ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setViewTreeLifecycleOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setContent {
                    BrstiTheme {
                        FloatingAnimeOverlayContent(
                            container = container,
                            onDragDelta = { dx, dy ->
                                val lp = this@BrstiOverlayManager.layoutParams ?: return@FloatingAnimeOverlayContent
                                val viewW = this.width.takeIf { it > 0 } ?: (200 * metrics.density).toInt()
                                val minX = 4
                                val maxX = (metrics.widthPixels - viewW - 4).coerceAtLeast(minX)
                                lp.x = (lp.x + dx.roundToInt()).coerceIn(minX, maxX)
                                lp.y = (lp.y + dy.roundToInt()).coerceIn(24, metrics.heightPixels - 280)
                                runCatching { windowManager.updateViewLayout(this, lp) }
                            },
                            onWalkStep = { dxPx, fallbackWidthPx ->
                                val lp = this@BrstiOverlayManager.layoutParams ?: return@FloatingAnimeOverlayContent false
                                if (this@BrstiOverlayManager.composeView !== this) return@FloatingAnimeOverlayContent false
                                val viewW = this.width.takeIf { it > 0 } ?: fallbackWidthPx.roundToInt()
                                val minX = 4
                                val maxX = (metrics.widthPixels - viewW - 4).coerceAtLeast(minX)
                                if (maxX <= minX) return@FloatingAnimeOverlayContent false
                                val nextX = lp.x + dxPx.roundToInt()
                                val hitEdge = when {
                                    nextX <= minX -> {
                                        lp.x = minX
                                        true
                                    }
                                    nextX >= maxX -> {
                                        lp.x = maxX
                                        true
                                    }
                                    else -> {
                                        lp.x = nextX
                                        false
                                    }
                                }
                                runCatching { windowManager.updateViewLayout(this, lp) }
                                hitEdge
                            },
                            onToggleMute = onToggleMute,
                            onPasteLatestText = onPasteLatestText,
                            onSendVoiceNote = onSendVoiceNote,
                            onGoHomeScreen = onGoHomeScreen,
                            onLetBrstiHandleCall = onLetBrstiHandleCall,
                            onAnswerCallManually = onAnswerCallManually,
                            onAcceptForwardedCall = onAcceptForwardedCall,
                            onHangUpScreenedCall = onHangUpScreenedCall,
                            onAutoEditVideo = onAutoEditVideo,
                            onOpenApp = { openVideoCall ->
                                val intent = Intent(context, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    if (openVideoCall) putExtra(EXTRA_OPEN_VIDEO_CALL, true)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            onToggleScreenShare = { currentlySharing ->
                                if (currentlySharing) {
                                    ScreenShareService.stop(context)
                                } else {
                                    val intent = Intent(context, MainActivity::class.java).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        putExtra(EXTRA_START_SCREEN_SHARE, true)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                            },
                            onHideOverlay = onCloseOverlay
                        )
                    }
                }
            }

            composeView = view
            windowManager.addView(view, params)
            Log.d(TAG, "Full-body floating anime overlay attached")
        }.onFailure {
            Log.e(TAG, "Failed to attach overlay", it)
            hide()
        }
    }

    fun hide() {
        val view = composeView
        composeView = null
        if (view != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
        lifecycleOwner?.let { owner ->
            runCatching {
                owner.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                owner.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                owner.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
                owner.viewModelStore.clear()
            }
        }
        lifecycleOwner = null
        layoutParams = null
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun performRestore(savedState: Bundle?) {
        savedStateController.performRestore(savedState)
    }

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        lifecycleRegistry.handleLifecycleEvent(event)
    }
}

@Composable
private fun FloatingAnimeOverlayContent(
    container: AppContainer,
    onDragDelta: (Float, Float) -> Unit,
    onWalkStep: (dxPx: Float, fallbackWidthPx: Float) -> Boolean,
    onToggleMute: () -> Unit,
    onPasteLatestText: () -> Unit,
    onSendVoiceNote: () -> Unit,
    onGoHomeScreen: () -> Unit,
    onLetBrstiHandleCall: () -> Unit,
    onAnswerCallManually: () -> Unit,
    onAcceptForwardedCall: () -> Unit,
    onHangUpScreenedCall: () -> Unit,
    onAutoEditVideo: () -> Unit,
    onOpenApp: (Boolean) -> Unit,
    onToggleScreenShare: (Boolean) -> Unit,
    onHideOverlay: () -> Unit
) {
    val mood by container.geminiLiveManager.mood.collectAsStateWithLifecycle()
    val isMicActive by container.isMicActive.collectAsStateWithLifecycle()
    val isStandby by container.isWakeStandbyActive.collectAsStateWithLifecycle()
    val isScreenSharing by container.isScreenSharing.collectAsStateWithLifecycle()
    val callGuardianStatus by CallGuardianCoordinator.status.collectAsStateWithLifecycle()
    val timerState by com.example.device.SmartSystemsManager.timerState.collectAsStateWithLifecycle()
    val userLevel by container.geminiLiveManager.userAudioLevel.collectAsStateWithLifecycle()
    val assistantLevel by container.geminiLiveManager.assistantAudioLevel.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = BrstiSettings())
    var showControls by remember { mutableStateOf(false) }
    var extraLargeMode by remember { mutableStateOf(true) }
    var walkEnabled by remember { mutableStateOf(true) }
    var facingRight by remember { mutableStateOf(true) }
    var isPausedPatrol by remember { mutableStateOf(false) }
    var isUserDragging by remember { mutableStateOf(false) }

    val effectiveMood = when {
        isStandby && !isMicActive -> AssistantMood.SLEEPING
        !isMicActive && !isStandby -> AssistantMood.WAITING
        else -> mood
    }

    val infinite = rememberInfiniteTransition(label = "overlay_fullbody")
    val floatY by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatY"
    )
    val tiltY by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(2900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tiltY"
    )
    val ripplePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = LinearEasing)
        ),
        label = "ripple"
    )

    val audioLevel = when (effectiveMood) {
        AssistantMood.SPEAKING -> assistantLevel
        AssistantMood.LISTENING -> userLevel
        else -> 0.04f
    }
    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 430f),
        label = "overlay_audio"
    )

    val ringColor = when (effectiveMood) {
        AssistantMood.SPEAKING -> NeonMagenta
        AssistantMood.LISTENING -> NeonCyan
        AssistantMood.THINKING, AssistantMood.CONNECTING -> WarmGold
        AssistantMood.SLEEPING -> ElectricBlue
        AssistantMood.WAITING -> CrimsonError.copy(alpha = 0.75f)
    }

    val density = LocalDensity.current.density
    val stageWidth = if (extraLargeMode) 182.dp else 140.dp
    val stageHeight = if (extraLargeMode) 374.dp else 284.dp
    val charWidth = if (extraLargeMode) 168.dp else 128.dp
    val charHeight = if (extraLargeMode) 354.dp else 266.dp

    val canRoamNow = walkEnabled &&
        !isUserDragging &&
        !showControls &&
        callGuardianStatus.phase == CallGuardianPhase.IDLE &&
        (effectiveMood == AssistantMood.LISTENING || effectiveMood == AssistantMood.WAITING)
    val isWalkingNow = canRoamNow && !isPausedPatrol

    // Natural patrol rhythm: walk across screen ~5.5s, pause briefly to look around/wave ~2.2s
    LaunchedEffect(canRoamNow) {
        if (!canRoamNow) {
            isPausedPatrol = false
            return@LaunchedEffect
        }
        while (true) {
            isPausedPatrol = false
            delay(5400L)
            isPausedPatrol = true
            delay(2100L)
        }
    }

    // Move floating WindowManager overlay horizontally across the home screen / launcher
    LaunchedEffect(isWalkingNow, extraLargeMode) {
        if (!isWalkingNow) return@LaunchedEffect
        val fallbackW = stageWidth.value * density
        while (true) {
            val stepPx = (1.35f * density).coerceAtLeast(2f)
            val hitEdge = onWalkStep(if (facingRight) stepPx else -stepPx, fallbackW)
            if (hitEdge) {
                facingRight = !facingRight
            }
            delay(28L)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isUserDragging = true },
                    onDragEnd = { isUserDragging = false },
                    onDragCancel = { isUserDragging = false }
                ) { change, dragAmount ->
                    change.consume()
                    if (abs(dragAmount.x) > 2.5f) {
                        facingRight = dragAmount.x >= 0f
                    }
                    onDragDelta(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        // Live Floating Countdown Timer Chip (if active)
        AnimatedVisibility(visible = timerState.totalSeconds > 0 && (timerState.remainingSeconds > 0 || timerState.isFinished)) {
            val mins = timerState.remainingSeconds / 60
            val secs = timerState.remainingSeconds % 60
            val formatted = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
            Surface(
                color = ObsidianDeep.copy(alpha = 0.94f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.2.dp, if (timerState.isFinished) CrimsonError else NeonCyan),
                modifier = Modifier.padding(bottom = 5.dp)
            ) {
                Text(
                    text = if (timerState.isFinished) "⏰ ${timerState.label} শেষ!" else "⏱ ${timerState.label}: $formatted",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (timerState.isFinished) CrimsonError else NeonCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Floating Incoming Call Choice & AI Call Guardian Card over ANY calling/messaging app
        AnimatedVisibility(visible = callGuardianStatus.phase != CallGuardianPhase.IDLE) {
            val isChoice = callGuardianStatus.phase == CallGuardianPhase.INCOMING_CHOICE
            val isTalking = callGuardianStatus.phase == CallGuardianPhase.OWNER_TALKING
            val accentColor = when (callGuardianStatus.phase) {
                CallGuardianPhase.INCOMING_CHOICE -> NeonMagenta
                CallGuardianPhase.FORWARDED_TO_OWNER -> Color(0xFF10B981)
                CallGuardianPhase.OWNER_TALKING -> NeonCyan
                else -> WarmGold
            }
            Surface(
                color = ObsidianDeep.copy(alpha = 0.97f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.6.dp, accentColor.copy(alpha = 0.92f)),
                tonalElevation = 12.dp,
                modifier = Modifier
                    .widthIn(min = 224.dp, max = 264.dp)
                    .padding(bottom = 6.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // AI Call Status Indicator Pill + Pulsing Dot
                    Surface(
                        color = accentColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = when (callGuardianStatus.phase) {
                                    CallGuardianPhase.INCOMING_CHOICE ->
                                        "ইনকামিং কল • অটো ${callGuardianStatus.autoHandleSecondsLeft}সেঃ"
                                    CallGuardianPhase.BRSTI_ANSWERING ->
                                        "AI সক্রিয় • বৃষ্টি কথা বলছে"
                                    CallGuardianPhase.FORWARDED_TO_OWNER ->
                                        "কল ফরওয়ার্ড • আপনার অপেক্ষায়"
                                    CallGuardianPhase.OWNER_TALKING ->
                                        "লাইভ কল • আপনি বলছেন"
                                    CallGuardianPhase.IDLE -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${callGuardianStatus.appLabel.ifBlank { "কল" }} • ${callGuardianStatus.callerLabel.ifBlank { "কলার" }}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = when (callGuardianStatus.phase) {
                            CallGuardianPhase.INCOMING_CHOICE ->
                                "বৃষ্টি ধরবে নাকি আপনি নিজে ধরবেন? (আপনার মাইক মিউট)"
                            CallGuardianPhase.BRSTI_ANSWERING ->
                                "বৃষ্টি কলারের সাথে কথা বলছে • আপনার মাইক মিউট"
                            CallGuardianPhase.FORWARDED_TO_OWNER ->
                                "বৃষ্টি কথা বলেছে — এখন কথা বলবেন নাকি কাটবেন?"
                            CallGuardianPhase.OWNER_TALKING ->
                                "মাইক আনমিউট আছে • যেকোনো সময় কল কাটুন"
                            CallGuardianPhase.IDLE -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(7.dp))

                    if (isChoice) {
                        Button(
                            onClick = onLetBrstiHandleCall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonMagenta,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("বৃষ্টি ধরুক (Let Brsti Handle)", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Button(
                            onClick = onAnswerCallManually,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = ObsidianDeep
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("নিজে ধরব (Answer Manually)", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                    } else if (!isTalking) {
                        Button(
                            onClick = onAcceptForwardedCall,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = ObsidianDeep
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("আমি কথা বলব", style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                    }

                    OutlinedButton(
                        onClick = onHangUpScreenedCall,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                        border = BorderStroke(1.2.dp, CrimsonError.copy(alpha = 0.85f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = null,
                            tint = CrimsonError,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("কল কেটে দিন", style = MaterialTheme.typography.labelMedium, color = CrimsonError)
                    }
                }
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(stageWidth)
                .height(stageHeight)
                .clickable { showControls = !showControls }
        ) {
            // Articulated Walking/Talking/Sleeping Full-Body Transparent Character (Zero Background Box)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(charWidth)
                    .height(charHeight)
                    .semantics { contentDescription = "Brsti AI ভাসমান ফুল-বডি ক্যারেক্টার" }
                    .graphicsLayer {
                        val bounce = if (effectiveMood == AssistantMood.SPEAKING) -smoothAudio * 7f else 0f
                        translationY = ((if (isWalkingNow) 0f else floatY * 0.45f) + bounce) * density
                        rotationY = if (isWalkingNow) 0f else tiltY * 0.45f
                        cameraDistance = 14f * density
                        scaleX = 1f + smoothAudio * 0.04f
                        scaleY = 1f + smoothAudio * 0.04f
                    }
            ) {
                BrstiAnimeCharacter(
                    mood = effectiveMood,
                    audioLevel = smoothAudio,
                    isWalking = isWalkingNow,
                    facingRight = facingRight,
                    customCharacterUri = settings.customCharacterImageUri,
                    transparentOverlayMode = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(if (effectiveMood == AssistantMood.WAITING && !isWalkingNow) 0.90f else 1f)
                )
            }

            // Compact bottom badge (বৃষ্টি • status)
            Surface(
                color = ObsidianDeep.copy(alpha = 0.86f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, ringColor.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = if (isWalkingNow) {
                            Icons.AutoMirrored.Rounded.DirectionsWalk
                        } else if (isMicActive || isStandby) {
                            Icons.Rounded.Mic
                        } else {
                            Icons.Rounded.MicOff
                        },
                        contentDescription = null,
                        tint = if (isMicActive || isStandby || isWalkingNow) ringColor else CrimsonError,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isScreenSharing -> "${effectiveMood.label} • স্ক্রিন"
                            isWalkingNow -> "বৃষ্টি • হাঁটছে"
                            else -> effectiveMood.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isScreenSharing) NeonCyan else Color.White
                    )
                }
            }
        }

        AnimatedVisibility(visible = showControls) {
            Surface(
                color = ObsidianCard.copy(alpha = 0.96f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, ringColor.copy(alpha = 0.75f)),
                tonalElevation = 8.dp,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onPasteLatestText,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "লেটেস্ট টেক্সট সরাসরি পেস্ট ও সেন্ড করুন",
                                tint = NeonCyan,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onSendVoiceNote,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RecordVoiceOver,
                                contentDescription = "বৃষ্টির কণ্ঠে সরাসরি ভয়েস মেসেজ পাঠান",
                                tint = WarmGold,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onGoHomeScreen,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = "সব অ্যাপ থেকে হোম স্ক্রিনে ফিরুন",
                                tint = NeonMagenta,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { onOpenApp(false) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = "Open Brsti Ai",
                                tint = NeonCyan,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isMicActive || isStandby) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Mute toggle",
                                tint = if (isMicActive || isStandby) CrimsonError else NeonCyan,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { onToggleScreenShare(isScreenSharing) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (isScreenSharing) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                                contentDescription = "Screen Share toggle",
                                tint = if (isScreenSharing) NeonCyan else WarmGold,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { onOpenApp(true) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "Video call Brsti",
                                tint = NeonMagenta,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { walkEnabled = !walkEnabled },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = if (walkEnabled) Icons.AutoMirrored.Rounded.DirectionsWalk else Icons.Rounded.Pause,
                                contentDescription = "হোমস্ক্রিনে হাঁটা চালু বা বন্ধ করুন",
                                tint = if (walkEnabled) NeonCyan else WarmGold,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                showControls = false
                                onAutoEditVideo()
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "যেকোনো ভিডিও এডিটিং অ্যাপে অটো ইফেক্ট ও অ্যানিমেশন দিন",
                                tint = NeonMagenta,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { extraLargeMode = !extraLargeMode },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AspectRatio,
                                contentDescription = "Resize character",
                                tint = NeonViolet,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onHideOverlay,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hide floating Brsti",
                                tint = Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
