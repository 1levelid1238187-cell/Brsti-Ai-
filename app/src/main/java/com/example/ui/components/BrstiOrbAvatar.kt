package com.example.ui.components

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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.state.AssistantMood
import com.example.ui.state.EmotionTone
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.WarmGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun BrstiOrbAvatar(
    mood: AssistantMood,
    emotionTone: EmotionTone,
    userAudioLevel: Float,
    assistantAudioLevel: Float,
    onAvatarTap: () -> Unit,
    customCharacterImageUri: String = "",
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "brsti_anime_fullbody")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mood) {
                    AssistantMood.THINKING, AssistantMood.CONNECTING -> 2200
                    AssistantMood.SPEAKING -> 3400
                    AssistantMood.LISTENING -> 6000
                    AssistantMood.SLEEPING -> 14000
                    AssistantMood.WAITING -> 11000
                },
                easing = LinearEasing
            )
        ),
        label = "orbit"
    )
    val floatBob by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == AssistantMood.SLEEPING) 3000 else 1750,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_bob"
    )
    val tilt3D by infiniteTransition.animateFloat(
        initialValue = -7f,
        targetValue = 7f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mood == AssistantMood.THINKING) 1300 else 2800,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tilt_3d"
    )
    val ripplePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing)
        ),
        label = "voice_ripple"
    )
    val mouthFlutter by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(190, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mouth_flutter"
    )

    val reactiveLevel = when (mood) {
        AssistantMood.SPEAKING -> assistantAudioLevel
        AssistantMood.LISTENING -> userAudioLevel
        else -> 0.05f
    }
    val smoothAudio by animateFloatAsState(
        targetValue = reactiveLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 460f),
        label = "audio_smooth"
    )

    val primaryGlow = when (mood) {
        AssistantMood.LISTENING -> NeonCyan
        AssistantMood.SPEAKING -> NeonMagenta
        AssistantMood.THINKING, AssistantMood.CONNECTING -> WarmGold
        AssistantMood.SLEEPING -> ElectricBlue.copy(alpha = 0.7f)
        AssistantMood.WAITING -> CrimsonError.copy(alpha = 0.75f)
    }
    val secondaryGlow = when (mood) {
        AssistantMood.LISTENING -> ElectricBlue
        AssistantMood.SPEAKING -> NeonCyan
        AssistantMood.THINKING, AssistantMood.CONNECTING -> NeonViolet
        AssistantMood.SLEEPING -> NeonViolet.copy(alpha = 0.5f)
        AssistantMood.WAITING -> NeonViolet
    }

    val cdText = stringResource(R.string.cd_brsti_avatar)
    val density = LocalDensity.current.density

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            val stageW = maxWidth.coerceIn(290.dp, 386.dp)
            val stageH = (stageW * 1.18f).coerceIn(350.dp, 452.dp)
            val charW = stageW * 0.90f
            val charH = stageH * 0.92f

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(stageW)
                    .height(stageH)
                    .semantics { contentDescription = cdText }
                    .testTag("brsti_avatar_orb")
                    .clickable(onClick = onAvatarTap)
            ) {
                // Expanding Voice Ripple Aura + Sound Equalizer Halo behind Full-Body Character
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height * 0.50f)
                    val baseRadius = size.minDimension * 0.37f

                    // Cosmic Radial Glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = if (mood == AssistantMood.SLEEPING) 0.22f else 0.44f + smoothAudio * 0.26f),
                                secondaryGlow.copy(alpha = 0.2f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.55f
                        ),
                        radius = size.minDimension * 0.55f,
                        center = center
                    )

                    // Expanding voice ripples when speaking or listening
                    val rippleCount = 3
                    val activityBoost = if (mood == AssistantMood.SPEAKING || mood == AssistantMood.LISTENING) {
                        0.4f + smoothAudio * 0.6f
                    } else {
                        0.18f
                    }
                    for (rIdx in 0 until rippleCount) {
                        val t = (ripplePhase + rIdx.toFloat() / rippleCount) % 1f
                        val radius = baseRadius * (0.85f + t * (0.48f + smoothAudio * 0.24f))
                        val alpha = ((1f - t) * 0.55f * activityBoost).coerceIn(0f, 0.7f)
                        drawCircle(
                            color = if (rIdx % 2 == 0) primaryGlow.copy(alpha = alpha) else secondaryGlow.copy(alpha = alpha),
                            radius = radius,
                            center = center,
                            style = Stroke(width = (2.4f + smoothAudio * 2.5f).dp.toPx())
                        )
                    }

                    // 48-bar Sound Spectrum Petals
                    val ringPoints = 48
                    val ringR = baseRadius + 16.dp.toPx() + smoothAudio * 12.dp.toPx()
                    for (i in 0 until ringPoints) {
                        val angleRad = (2.0 * PI * i / ringPoints) + Math.toRadians(orbitAngle.toDouble())
                        val waveAmp = when (mood) {
                            AssistantMood.SPEAKING -> abs(sin(angleRad * 5.0 + ripplePhase * 6.0)) * (8.dp.toPx() + smoothAudio * 26.dp.toPx())
                            AssistantMood.LISTENING -> abs(cos(angleRad * 4.0 - ripplePhase * 4.0)) * (4.dp.toPx() + smoothAudio * 18.dp.toPx())
                            AssistantMood.THINKING, AssistantMood.CONNECTING -> abs(sin(angleRad * 3.0)) * 7.dp.toPx()
                            else -> 2.dp.toPx()
                        }
                        val startPos = Offset(
                            x = center.x + cos(angleRad).toFloat() * ringR,
                            y = center.y + sin(angleRad).toFloat() * ringR
                        )
                        val endPos = Offset(
                            x = center.x + cos(angleRad).toFloat() * (ringR + waveAmp.toFloat()),
                            y = center.y + sin(angleRad).toFloat() * (ringR + waveAmp.toFloat())
                        )
                        drawLine(
                            color = if (i % 2 == 0) primaryGlow.copy(alpha = 0.85f) else secondaryGlow.copy(alpha = 0.8f),
                            start = startPos,
                            end = endPos,
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Dual Counter-Rotating High-Graphics Energy Arcs + Orbital Spark
                    rotate(degrees = orbitAngle, pivot = center) {
                        val arcRadius = baseRadius + 24.dp.toPx() + smoothAudio * 10.dp.toPx()
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, primaryGlow, secondaryGlow, Color.Transparent)),
                            startAngle = 0f,
                            sweepAngle = 155f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                            size = Size(arcRadius * 2f, arcRadius * 2f),
                            style = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    rotate(degrees = -orbitAngle * 1.35f, pivot = center) {
                        val innerArcR = baseRadius + 10.dp.toPx() + smoothAudio * 6.dp.toPx()
                        drawArc(
                            brush = Brush.sweepGradient(listOf(Color.Transparent, secondaryGlow, primaryGlow.copy(alpha = 0.7f), Color.Transparent)),
                            startAngle = 180f,
                            sweepAngle = 115f,
                            useCenter = false,
                            topLeft = Offset(center.x - innerArcR, center.y - innerArcR),
                            size = Size(innerArcR * 2f, innerArcR * 2f),
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // High-Graphics Photorealistic Human Naira ("নায়রা")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(charW)
                        .height(charH)
                        .graphicsLayer {
                            val bounceY = if (mood == AssistantMood.SPEAKING) -smoothAudio * 8f else 0f
                            translationY = bounceY * density
                            rotationY = tilt3D * 0.55f
                            cameraDistance = 16f * density
                            val talkScale = 1f + smoothAudio * 0.045f
                            scaleX = talkScale
                            scaleY = talkScale
                        }
                ) {
                    BrstiAnimeCharacter(
                        mood = mood,
                        emotionTone = emotionTone,
                        audioLevel = smoothAudio,
                        isWalking = mood == AssistantMood.LISTENING,
                        facingRight = true,
                        customCharacterUri = customCharacterImageUri,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 18.dp)
                            .alpha(if (mood == AssistantMood.WAITING) 0.72f else 1f)
                    )
                }

                // Compact Floating Status Pill at bottom of character
                Surface(
                    color = ObsidianDeep.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, primaryGlow.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = when (mood) {
                                AssistantMood.LISTENING -> Icons.Rounded.Hearing
                                AssistantMood.SPEAKING -> Icons.Rounded.GraphicEq
                                AssistantMood.THINKING -> Icons.Rounded.Psychology
                                AssistantMood.CONNECTING -> Icons.Rounded.Sync
                                AssistantMood.SLEEPING -> Icons.Rounded.Bedtime
                                AssistantMood.WAITING -> Icons.Rounded.MicOff
                            },
                            contentDescription = null,
                            tint = primaryGlow,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "বৃষ্টি • ${mood.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = ObsidianCard.copy(alpha = 0.85f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, primaryGlow.copy(alpha = 0.6f))
            ) {
                Text(
                    text = mood.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryGlow,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            Surface(
                color = ObsidianCard.copy(alpha = 0.75f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, secondaryGlow.copy(alpha = 0.45f))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = secondaryGlow,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = emotionTone.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
