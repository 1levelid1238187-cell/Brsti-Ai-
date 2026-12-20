package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.R
import com.example.ai.GeminiImageStudio
import com.example.ui.state.AssistantMood
import com.example.ui.state.EmotionTone
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure deterministic rig math for Brsti's animated realistic full-body character:
 * - Speech-synchronized lip opening & jaw bounce
 * - Natural periodic eye blinking & sleeping closure
 * - Expressive subtle conversational gesture & walk motion
 */
object NairaCharacterRigMath {
    data class ArmGestureState(
        val leftAngleDeg: Float,
        val rightAngleDeg: Float,
        val leftLiftFrac: Float,
        val rightLiftFrac: Float
    )

    fun computeLipOpenAmount(
        mood: AssistantMood,
        audioLevel: Float,
        syllablePhaseRad: Float
    ): Float {
        if (mood != AssistantMood.SPEAKING) return 0f
        val lvl = audioLevel.coerceIn(0f, 1f)
        if (lvl < 0.03f) return 0f
        // Fast vocal syllable modulation tightly gated by real audio RMS so pauses close lips naturally
        val syllableGate = 0.55f + 0.45f * abs(sin(syllablePhaseRad.toDouble())).toFloat()
        return (lvl * syllableGate).coerceIn(0f, 1f)
    }

    fun computeBlinkAmount(
        mood: AssistantMood,
        blinkCycleProgress: Float
    ): Float {
        if (mood == AssistantMood.SLEEPING) return 1f
        val p = blinkCycleProgress.coerceIn(0f, 1f)
        // Quick natural blink near end of ~3.8s cycle (0.89..0.95) plus occasional soft micro-blink
        return when {
            p in 0.89f..0.92f -> ((p - 0.89f) / 0.03f).coerceIn(0f, 1f)
            p in 0.92f..0.955f -> (1f - (p - 0.92f) / 0.035f).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    fun computeArmGestureAngles(
        mood: AssistantMood,
        emotionTone: EmotionTone,
        audioLevel: Float,
        gesturePhaseRad: Float,
        breathPhaseRad: Float,
        walkPhaseRad: Float,
        isWalking: Boolean
    ): ArmGestureState {
        val lvl = audioLevel.coerceIn(0f, 1f)
        val breath = sin(gesturePhaseRad.toDouble() * 0.25 + breathPhaseRad).toFloat()

        if (mood == AssistantMood.SLEEPING) {
            return ArmGestureState(
                leftAngleDeg = 1.2f * sin(breathPhaseRad.toDouble()).toFloat(),
                rightAngleDeg = -1.2f * sin(breathPhaseRad.toDouble()).toFloat(),
                leftLiftFrac = 0f,
                rightLiftFrac = 0f
            )
        }

        if (isWalking && mood != AssistantMood.SPEAKING) {
            val swing = sin(walkPhaseRad.toDouble()).toFloat() * 11f
            return ArmGestureState(
                leftAngleDeg = swing,
                rightAngleDeg = -swing,
                leftLiftFrac = abs(swing) * 0.0012f,
                rightLiftFrac = abs(swing) * 0.0012f
            )
        }

        if (mood == AssistantMood.SPEAKING) {
            val energy = (0.35f + lvl * 0.65f)
            val toneBoost = if (emotionTone == EmotionTone.EXCITED || emotionTone == EmotionTone.PLAYFUL) 1.24f else 1.0f
            val g1 = sin(gesturePhaseRad.toDouble()).toFloat()
            val g2 = sin(gesturePhaseRad.toDouble() * 1.35 + 1.15).toFloat()
            // Left and right forearms lift slightly outward and converse asynchronously
            val leftDeg = (6f + g1 * 9.5f) * energy * toneBoost
            val rightDeg = (-6.5f - g2 * 10.5f) * energy * toneBoost
            val liftL = (0.010f + abs(g1) * 0.016f) * energy
            val liftR = (0.012f + abs(g2) * 0.018f) * energy
            return ArmGestureState(
                leftAngleDeg = leftDeg.coerceIn(-18f, 18f),
                rightAngleDeg = rightDeg.coerceIn(-18f, 18f),
                leftLiftFrac = liftL,
                rightLiftFrac = liftR
            )
        }

        if (mood == AssistantMood.THINKING || mood == AssistantMood.CONNECTING) {
            return ArmGestureState(
                leftAngleDeg = 3.5f + breath * 1.8f,
                rightAngleDeg = -7.5f + breath * 2.2f,
                leftLiftFrac = 0.004f,
                rightLiftFrac = 0.010f
            )
        }

        // Gentle idle breathing arm sway
        val idleSway = sin(breathPhaseRad.toDouble()).toFloat()
        return ArmGestureState(
            leftAngleDeg = 1.8f + idleSway * 2.2f,
            rightAngleDeg = -1.8f - idleSway * 2.2f,
            leftLiftFrac = (idleSway * 0.003f).coerceAtLeast(0f),
            rightLiftFrac = (-idleSway * 0.003f).coerceAtLeast(0f)
        )
    }
}

private val StudioBackdropNavy = Color(0xFF0A1124)

/**
 * Realistic full-body animated Brsti character ("বৃষ্টি") featuring:
 * - Full-body transparent studio cutout in purple embroidered Bangladeshi three-piece
 * - Speech-synchronized subtle Lip Sync driven by live assistant vocal RMS
 * - Periodic Eye Blinking, Eye Gaze Catchlights & Emotion-reactive Expressions
 * - Optional runtime custom outfit/style image rendering
 */
@Composable
fun BrstiAnimeCharacter(
    mood: AssistantMood,
    emotionTone: EmotionTone = EmotionTone.WARM,
    audioLevel: Float = 0f,
    isWalking: Boolean = false,
    facingRight: Boolean = true,
    customCharacterUri: String? = null,
    lightStageFade: Boolean = false,
    transparentOverlayMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val defaultImageBitmap = remember(context) {
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.img_naira_fullbody_real)?.asImageBitmap()
        }.getOrNull()
    }

    val customImageBitmap by produceState<ImageBitmap?>(initialValue = null, customCharacterUri) {
        val uriStr = customCharacterUri?.trim().orEmpty()
        value = if (uriStr.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                GeminiImageStudio.loadScaledBitmap(context, Uri.parse(uriStr), maxDim = 1440)?.asImageBitmap()
            }
        } else {
            null
        }
    }

    val activeBitmap = customImageBitmap ?: defaultImageBitmap
    val isDefaultRiggedPose = customImageBitmap == null

    val infinite = rememberInfiniteTransition(label = "naira_3d_rig")

    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == AssistantMood.SLEEPING) 3800 else 2500,
                easing = LinearEasing
            )
        ),
        label = "breath_phase"
    )

    val walkPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600, easing = LinearEasing)
        ),
        label = "walk_phase"
    )

    val gesturePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1950, easing = LinearEasing)
        ),
        label = "gesture_phase"
    )

    val syllablePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 280, easing = LinearEasing)
        ),
        label = "syllable_phase"
    )

    val blinkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing)
        ),
        label = "blink_cycle"
    )

    val gazePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6400, easing = LinearEasing)
        ),
        label = "gaze_phase"
    )

    val sparkleCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing)
        ),
        label = "sparkle_cycle"
    )

    val zzzCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing)
        ),
        label = "zzz_cycle"
    )

    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.56f, stiffness = 560f),
        label = "smooth_audio"
    )

    val isSleeping = mood == AssistantMood.SLEEPING
    val isSpeaking = mood == AssistantMood.SPEAKING
    val isThinking = mood == AssistantMood.THINKING || mood == AssistantMood.CONNECTING
    val activeWalk = isWalking && !isSleeping && !isSpeaking && !isThinking
    val density = LocalDensity.current.density

    val sleepColorFilter = remember(isSleeping) {
        if (isSleeping) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.64f) })
        } else {
            null
        }
    }

    val auraColor = when (mood) {
        AssistantMood.SPEAKING -> NeonMagenta
        AssistantMood.LISTENING -> NeonCyan
        AssistantMood.THINKING, AssistantMood.CONNECTING -> WarmGold
        AssistantMood.SLEEPING -> Color(0xFF4C6FFF)
        AssistantMood.WAITING -> NeonCyan.copy(alpha = 0.55f)
    }
    val secondaryAura = when (mood) {
        AssistantMood.SPEAKING -> NeonCyan
        AssistantMood.LISTENING -> NeonViolet
        AssistantMood.THINKING, AssistantMood.CONNECTING -> NeonMagenta
        AssistantMood.SLEEPING -> NeonViolet.copy(alpha = 0.45f)
        AssistantMood.WAITING -> NeonViolet.copy(alpha = 0.4f)
    }

    val lipOpen = NairaCharacterRigMath.computeLipOpenAmount(mood, smoothAudio, syllablePhase)
    val blinkAmount = NairaCharacterRigMath.computeBlinkAmount(mood, blinkCycle)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.semantics { contentDescription = "বৃষ্টি AI রিয়েলিস্টিক ক্যারেক্টার" }
    ) {
        // Studio Aura & Sparkle Particles behind character (omitted in pure transparent launcher mode)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lift = if (activeWalk) abs(sin(walkPhase)) else 0f
            val shadowW = size.width * (if (transparentOverlayMode) 0.56f else (0.46f - lift * 0.08f))
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (transparentOverlayMode) Color.Black.copy(alpha = 0.24f) else auraColor.copy(alpha = if (activeWalk) 0.42f else 0.28f),
                        if (transparentOverlayMode) Color.Black.copy(alpha = 0.08f) else NeonViolet.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.955f),
                    radius = shadowW * 0.60f
                ),
                topLeft = Offset((size.width - shadowW) * 0.5f, size.height * 0.935f),
                size = Size(shadowW, size.height * 0.045f)
            )

            if (!transparentOverlayMode) {
                val center = Offset(size.width * 0.5f, size.height * 0.48f)
                val outerRadius = size.minDimension * 0.62f
                val innerRimRadius = size.minDimension * 0.44f
                val boost = when {
                    isSpeaking -> 0.54f + smoothAudio * 0.36f
                    isThinking -> 0.44f
                    isSleeping -> 0.18f
                    else -> 0.36f
                }

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondaryAura.copy(alpha = boost * 0.46f),
                            auraColor.copy(alpha = boost * 0.24f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = outerRadius
                    ),
                    radius = outerRadius,
                    center = center
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            auraColor.copy(alpha = boost),
                            NeonCyan.copy(alpha = boost * 0.40f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.30f),
                        radius = innerRimRadius
                    ),
                    radius = innerRimRadius,
                    center = Offset(size.width * 0.5f, size.height * 0.30f)
                )

                if (!isSleeping) {
                    val moteCount = 12
                    for (i in 0 until moteCount) {
                        val phase = sparkleCycle + i * 0.56f
                        val orbitRx = size.width * (0.31f + (i % 3) * 0.06f)
                        val orbitRy = size.height * (0.34f + (i % 2) * 0.08f)
                        val mx = center.x + cos(phase.toDouble()).toFloat() * orbitRx
                        val my = center.y + sin((phase * 0.85f + i * 0.3f).toDouble()).toFloat() * orbitRy
                        val shimmer = (0.35f + 0.65f * abs(sin(phase.toDouble()).toFloat())) *
                            (if (isSpeaking) 0.78f + smoothAudio * 0.22f else 0.54f)
                        val moteColor = when (i % 3) {
                            0 -> auraColor
                            1 -> NeonCyan
                            else -> WarmGold
                        }
                        val dotR = (2.2f + (i % 3) * 1.1f + smoothAudio * 1.5f) * (size.minDimension / 260f)
                        drawCircle(
                            color = moteColor.copy(alpha = shimmer * 0.58f),
                            radius = dotR * 2.1f,
                            center = Offset(mx, my)
                        )
                        if (i % 3 == 0) {
                            val arm = dotR * 3.1f
                            drawLine(
                                color = Color.White.copy(alpha = shimmer * 0.9f),
                                start = Offset(mx - arm, my),
                                end = Offset(mx + arm, my),
                                strokeWidth = 1.4f * (size.minDimension / 260f),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color.White.copy(alpha = shimmer * 0.9f),
                                start = Offset(mx, my - arm),
                                end = Offset(mx, my + arm),
                                strokeWidth = 1.4f * (size.minDimension / 260f),
                                cap = StrokeCap.Round
                            )
                        } else {
                            drawCircle(
                                color = Color.White.copy(alpha = shimmer * 0.88f),
                                radius = dotR * 0.65f,
                                center = Offset(mx, my)
                            )
                        }
                    }
                }
            }
        }

        // Articulated 3D Character Rig Canvas
        if (activeBitmap != null) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (isSleeping) 0.84f else if (mood == AssistantMood.WAITING && !activeWalk) 0.94f else 1f)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        val breath = sin(breathPhase)
                        val stride = if (activeWalk) sin(walkPhase) else 0f
                        val stepBob = if (activeWalk) -abs(sin(walkPhase)) * 7.5f else 0f
                        val talkPulse = if (isSpeaking) -smoothAudio * 4.5f else 0f

                        translationY = (breath * 2.5f + stepBob + talkPulse) * density
                        rotationZ = when {
                            activeWalk -> stride * 3.0f
                            isThinking -> -2.8f + breath * 1.1f
                            isSpeaking -> breath * (1.2f + smoothAudio * 2.2f)
                            isSleeping -> 2.0f + breath * 0.9f
                            else -> breath * 0.9f
                        }
                        rotationY = when {
                            activeWalk -> stride * 5.0f
                            isSpeaking -> sin(gesturePhase.toDouble() * 0.7).toFloat() * (3.2f + smoothAudio * 3.2f)
                            else -> breath * 3.2f
                        }
                        cameraDistance = 16f * density
                        val baseScale = 1f + (if (isSpeaking) smoothAudio * 0.036f else breath * 0.011f)
                        scaleX = (if (facingRight || isSleeping) 1f else -1f) * baseScale
                        scaleY = baseScale
                    }
                    .then(
                        if (transparentOverlayMode) {
                            Modifier
                        } else {
                            Modifier.drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Transparent,
                                            0.02f to Color.Black,
                                            0.93f to Color.Black,
                                            1.0f to Color.Transparent
                                        )
                                    ),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                    )
            ) {
                val bmpW = activeBitmap.width.toFloat().coerceAtLeast(1f)
                val bmpH = activeBitmap.height.toFloat().coerceAtLeast(1f)
                val imgAspect = bmpW / bmpH
                val boxAspect = size.width / size.height.coerceAtLeast(1f)

                val drawW: Float
                val drawH: Float
                if (boxAspect > imgAspect) {
                    drawH = size.height
                    drawW = drawH * imgAspect
                } else {
                    drawW = size.width
                    drawH = drawW / imgAspect
                }
                val imgLeft = (size.width - drawW) * 0.5f
                val imgTop = (size.height - drawH) * 0.5f
                val imgRect = Rect(imgLeft, imgTop, imgLeft + drawW, imgTop + drawH)

                val dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt())
                val dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))
                val srcSize = IntSize(activeBitmap.width, activeBitmap.height)

                // 1) Intact realistic full-body human portrait (no synthetic rectangular cutouts)
                drawImage(
                    image = activeBitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = srcSize,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    colorFilter = sleepColorFilter
                )

                if (isDefaultRiggedPose) {
                    // 2) Subtle Head Micro-Nod + Eye Blinking + Emotion Blush + Calibrated Lip Sync
                    val nodY = if (isSpeaking) {
                        sin(gesturePhase.toDouble() * 1.6).toFloat() * drawH * (0.0022f + smoothAudio * 0.0020f)
                    } else {
                        sin(breathPhase.toDouble()).toFloat() * drawH * 0.0011f
                    }
                    val headTiltDeg = if (isSpeaking) {
                        sin(gesturePhase.toDouble() * 0.9).toFloat() * (1.0f + smoothAudio * 1.2f)
                    } else if (isThinking) {
                        -1.8f
                    } else {
                        0f
                    }
                    val headPivot = Offset(imgLeft + drawW * 0.496f, imgTop + drawH * 0.115f)

                    withTransform({
                        translate(left = 0f, top = nodY)
                        rotate(degrees = headTiltDeg, pivot = headPivot)
                    }) {
                        // Subtle cheek warmth matched to natural skin
                        drawEmotionCheekWarmth(imgRect = imgRect, emotionTone = emotionTone, isSleeping = isSleeping)

                        // Natural Eye Blinking & Micro-Gaze Catchlights (calibrated to real eye coordinates)
                        val gazeOffsetX = sin(gazePhase.toDouble()).toFloat() * drawW * 0.0016f
                        val gazeOffsetY = cos(gazePhase.toDouble() * 0.7).toFloat() * drawH * 0.0008f
                        drawAnimatedEye(
                            center = Offset(imgLeft + drawW * 0.436f, imgTop + drawH * 0.080f),
                            eyeW = drawW * 0.068f,
                            eyeH = drawH * 0.015f,
                            tiltDeg = 4f,
                            blinkAmount = blinkAmount,
                            gazeShift = Offset(gazeOffsetX, gazeOffsetY),
                            isSleeping = isSleeping
                        )
                        drawAnimatedEye(
                            center = Offset(imgLeft + drawW * 0.568f, imgTop + drawH * 0.085f),
                            eyeW = drawW * 0.068f,
                            eyeH = drawH * 0.015f,
                            tiltDeg = 4f,
                            blinkAmount = blinkAmount,
                            gazeShift = Offset(gazeOffsetX, gazeOffsetY),
                            isSleeping = isSleeping
                        )

                        // Speech-Synchronized subtle Lip Sync calibrated to real mouth coordinates
                        if (lipOpen > 0.04f) {
                            drawLipSyncMouth(
                                mouthCenter = Offset(imgLeft + drawW * 0.492f, imgTop + drawH * 0.129f),
                                mouthW = drawW * 0.086f,
                                mouthBaseH = drawH * 0.011f,
                                tiltDeg = 2f,
                                lipOpen = lipOpen,
                                emotionTone = emotionTone
                            )
                        }
                    }
                }
            }
        }

        // Subtle floating Zzz indicator beside shoulder when Sleeping (Standby)
        if (isSleeping) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val u = size.minDimension / 240f
                val baseX = size.width * 0.68f
                val baseY = size.height * 0.20f
                listOf(0f, 0.34f, 0.68f).forEachIndexed { idx, offset ->
                    val t = (zzzCycle + offset) % 1f
                    val alpha = sin(t * PI).toFloat().coerceIn(0f, 1f)
                    val zSize = (9f + idx * 3f) * u
                    val x = baseX + t * 14f * u + idx * 5f * u
                    val y = baseY - t * 34f * u - idx * 8f * u
                    val zPath = Path().apply {
                        moveTo(x, y)
                        lineTo(x + zSize, y)
                        lineTo(x, y + zSize)
                        lineTo(x + zSize, y + zSize)
                    }
                    drawPath(
                        path = zPath,
                        color = NeonCyan.copy(alpha = alpha * 0.9f),
                        style = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawEmotionCheekWarmth(
    imgRect: Rect,
    emotionTone: EmotionTone,
    isSleeping: Boolean
) {
    if (isSleeping) return
    val blushAlpha = when (emotionTone) {
        EmotionTone.EXCITED, EmotionTone.PLAYFUL -> 0.16f
        EmotionTone.WARM, EmotionTone.WITTY -> 0.11f
        EmotionTone.EMPATHETIC -> 0.06f
    }
    val blushColor = Color(0xFFFF7A93)
    val r = imgRect.width * 0.044f
    val leftCheek = Offset(imgRect.left + imgRect.width * 0.420f, imgRect.top + imgRect.height * 0.105f)
    val rightCheek = Offset(imgRect.left + imgRect.width * 0.578f, imgRect.top + imgRect.height * 0.108f)
    listOf(leftCheek, rightCheek).forEach { c ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(blushColor.copy(alpha = blushAlpha), Color.Transparent),
                center = c,
                radius = r
            ),
            radius = r,
            center = c
        )
    }
}

private fun DrawScope.drawAnimatedEye(
    center: Offset,
    eyeW: Float,
    eyeH: Float,
    tiltDeg: Float,
    blinkAmount: Float,
    gazeShift: Offset,
    isSleeping: Boolean
) {
    rotate(degrees = tiltDeg, pivot = center) {
        // Subtle iris catchlight sparkle when eyes are open
        if (blinkAmount < 0.45f && !isSleeping) {
            val glintAlpha = (1f - blinkAmount * 2f).coerceIn(0f, 1f) * 0.72f
            drawCircle(
                color = Color.White.copy(alpha = glintAlpha),
                radius = (eyeW * 0.085f).coerceAtLeast(1.2f),
                center = Offset(
                    center.x - eyeW * 0.11f + gazeShift.x,
                    center.y - eyeH * 0.18f + gazeShift.y
                )
            )
        }

        // Upper eyelid close sweep for natural blink or peaceful sleep
        if (blinkAmount > 0.04f) {
            val lidDrop = eyeH * (0.35f + blinkAmount * 0.92f)
            val skinLidTop = Color(0xFFE7BAAD).copy(alpha = (0.86f * blinkAmount).coerceIn(0f, 0.96f))
            val skinLidBottom = Color(0xFFD9A698).copy(alpha = (0.94f * blinkAmount).coerceIn(0f, 0.98f))
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(skinLidTop, skinLidBottom),
                    startY = center.y - eyeH * 0.85f,
                    endY = center.y - eyeH * 0.65f + lidDrop
                ),
                topLeft = Offset(center.x - eyeW * 0.58f, center.y - eyeH * 0.72f),
                size = Size(eyeW * 1.16f, lidDrop)
            )

            // Eyelash arc descending smoothly with the eyelid
            val lashY = center.y - eyeH * 0.52f + lidDrop * 0.85f
            val lashPath = Path().apply {
                moveTo(center.x - eyeW * 0.52f, lashY - eyeH * 0.08f)
                quadraticTo(center.x, lashY + eyeH * 0.28f * blinkAmount, center.x + eyeW * 0.52f, lashY - eyeH * 0.08f)
            }
            drawPath(
                path = lashPath,
                color = Color(0xFF281918).copy(alpha = (0.4f + blinkAmount * 0.6f).coerceIn(0f, 0.95f)),
                style = Stroke(width = (eyeH * 0.24f).coerceAtLeast(1.6f), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

private fun DrawScope.drawLipSyncMouth(
    mouthCenter: Offset,
    mouthW: Float,
    mouthBaseH: Float,
    tiltDeg: Float,
    lipOpen: Float,
    emotionTone: EmotionTone
) {
    val smileBoost = if (emotionTone == EmotionTone.EXCITED || emotionTone == EmotionTone.PLAYFUL) 1.15f else 1.0f
    val openW = mouthW * (0.82f + lipOpen * 0.16f)
    val openH = mouthBaseH * (0.28f + lipOpen * 1.48f * smileBoost)

    rotate(degrees = tiltDeg, pivot = mouthCenter) {
        // Soft natural skin/chin drop shadow beneath lower lip proportional to jaw opening
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF9E6860).copy(alpha = 0.22f * lipOpen),
                    Color.Transparent
                ),
                center = Offset(mouthCenter.x, mouthCenter.y + openH * 0.85f),
                radius = openW * 0.62f
            ),
            topLeft = Offset(mouthCenter.x - openW * 0.58f, mouthCenter.y + openH * 0.25f),
            size = Size(openW * 1.16f, openH * 0.95f)
        )

        // Outer rosy lip contour
        drawOval(
            color = Color(0xFFC96873).copy(alpha = (0.45f + lipOpen * 0.45f).coerceIn(0f, 0.92f)),
            topLeft = Offset(mouthCenter.x - openW * 0.54f, mouthCenter.y - openH * 0.56f),
            size = Size(openW * 1.08f, openH * 1.16f)
        )

        // Deep 3D-shaded inner oral cavity
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF3A0F18), Color(0xFF1B060B)),
                startY = mouthCenter.y - openH * 0.45f,
                endY = mouthCenter.y + openH * 0.45f
            ),
            topLeft = Offset(mouthCenter.x - openW * 0.44f, mouthCenter.y - openH * 0.40f),
            size = Size(openW * 0.88f, openH * 0.82f)
        )

        // Upper teeth edge when speaking open vowels
        if (lipOpen > 0.28f) {
            val teethAlpha = ((lipOpen - 0.28f) / 0.72f).coerceIn(0f, 1f) * 0.88f
            drawOval(
                color = Color(0xFFFDF8F6).copy(alpha = teethAlpha),
                topLeft = Offset(mouthCenter.x - openW * 0.30f, mouthCenter.y - openH * 0.36f),
                size = Size(openW * 0.60f, openH * 0.26f)
            )
        }

        // Glossy lower lip highlight
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFE78E99).copy(alpha = 0.78f),
                    Color(0xFFFFB5BE).copy(alpha = 0.85f),
                    Color(0xFFE78E99).copy(alpha = 0.78f),
                    Color.Transparent
                )
            ),
            topLeft = Offset(mouthCenter.x - openW * 0.42f, mouthCenter.y + openH * 0.30f),
            size = Size(openW * 0.84f, openH * 0.32f)
        )
    }
}
