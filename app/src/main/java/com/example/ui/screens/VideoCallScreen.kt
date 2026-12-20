package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.permissions.PermissionManager
import com.example.ui.state.AssistantMood
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.LavenderMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.WarmGold
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "VideoCallScreen"

@Composable
fun VideoCallScreen(
    uiState: BrstiUiState,
    onCallStarted: () -> Unit,
    onCallEnded: () -> Unit,
    onSendVideoFrame: (ByteArray) -> Unit,
    onToggleMic: () -> Unit,
    onPermissionsUpdated: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPerm by remember {
        mutableStateOf(PermissionManager.hasPermission(context, Manifest.permission.CAMERA))
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
        onPermissionsUpdated()
    }

    LaunchedEffect(Unit) {
        onCallStarted()
        if (!hasCameraPerm) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onCallEnded()
        }
    }

    BackHandler {
        onBack()
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastFrameSentMs = remember { AtomicLong(0L) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdownNow()
        }
    }

    DisposableEffect(hasCameraPerm, lensFacing, lifecycleOwner) {
        if (!hasCameraPerm) {
            return@DisposableEffect onDispose {}
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            runCatching {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()

                imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    try {
                        val now = System.currentTimeMillis()
                        if (now - lastFrameSentMs.get() >= 950L) {
                            lastFrameSentMs.set(now)
                            val rawBitmap = imageProxy.toBitmap()
                            val prepared = rotateAndScaleBitmap(
                                source = rawBitmap,
                                rotationDegrees = imageProxy.imageInfo.rotationDegrees,
                                maxDim = 720
                            )
                            val out = ByteArrayOutputStream()
                            prepared.compress(Bitmap.CompressFormat.JPEG, 72, out)
                            if (prepared !== rawBitmap) prepared.recycle()
                            rawBitmap.recycle()
                            onSendVideoFrame(out.toByteArray())
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Video frame capture error: ${e.localizedMessage}")
                    } finally {
                        imageProxy.close()
                    }
                }

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            }.onFailure { err ->
                Log.e(TAG, "CameraX bind failed", err)
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
        }
    }

    Scaffold(
        containerColor = ObsidianDeep,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (hasCameraPerm) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(ObsidianDeep, Color(0xFF140D2D), ObsidianDeep)
                            )
                        )
                        .padding(24.dp)
                ) {
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.55f)),
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = NeonMagenta,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "ভিডিও কলের জন্য ক্যামেরা পারমিশন দিন",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "ক্যামেরা চালু করলে বৃষ্টি সরাসরি দেখতে পারবে এবং আপনার সাথে লাইভ বাংলায় কথা বলবে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("grant_camera_call_button")
                            ) {
                                Text("ক্যামেরা চালু করুন")
                            }
                        }
                    }
                }
            }

            // Subtle dark gradient scrims for crisp readability over live camera
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianDeep.copy(alpha = 0.78f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, ObsidianDeep.copy(alpha = 0.88f))
                        )
                    )
            )

            // Top Call Header + Animated PiP Full-Body Brsti
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = ObsidianDeep.copy(alpha = 0.82f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.7f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (hasCameraPerm) EmeraldStatus else CrimsonError)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ভিডিও কল • বৃষ্টি দেখছে",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.activeToolLabel != null) {
                        Surface(
                            color = ElectricBlue.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = uiState.activeToolLabel.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Floating Top-Right Animated Full-Body Brsti in Video Call
                BrstiVideoCallPipAvatar(
                    mood = uiState.mood,
                    audioLevel = if (uiState.mood == AssistantMood.SPEAKING) uiState.assistantAudioLevel else uiState.userAudioLevel
                )
            }

            // Bottom Live Subtitles + Call Controls
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.82f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (uiState.latestUserText.isNotBlank()) {
                            Text(
                                text = "${uiState.settings.ownerName}: ${uiState.latestUserText}",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeonCyan,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        val line = when {
                            uiState.latestBrstiText.isNotBlank() -> uiState.latestBrstiText
                            hasCameraPerm -> "আমি ক্যামেরায় দেখছি ${uiState.settings.ownerName}—কী দেখাচ্ছ বলো তো!"
                            else -> "ক্যামেরা পারমিশন দিলে আমি দেখতে পাবো!"
                        }
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    color = ObsidianCard.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(40.dp),
                    border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.45f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        // Flip Front/Back Camera
                        IconButton(
                            onClick = {
                                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                    CameraSelector.LENS_FACING_FRONT
                                } else {
                                    CameraSelector.LENS_FACING_BACK
                                }
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(ObsidianSurface)
                                .border(1.dp, NeonCyan.copy(alpha = 0.5f), CircleShape)
                                .testTag("flip_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = stringResource(R.string.cd_flip_camera),
                                tint = NeonCyan
                            )
                        }

                        // Mute / Unmute Mic during video call
                        IconButton(
                            onClick = onToggleMic,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.isMicActive) ObsidianSurface else CrimsonError.copy(alpha = 0.35f)
                                )
                                .border(
                                    1.dp,
                                    if (uiState.isMicActive) NeonViolet.copy(alpha = 0.6f) else CrimsonError,
                                    CircleShape
                                )
                                .testTag("video_call_mic_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isMicActive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = stringResource(R.string.cd_mic_toggle),
                                tint = if (uiState.isMicActive) Color.White else CrimsonError
                            )
                        }

                        // End Video Call Button
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(CrimsonError)
                                .testTag("end_video_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = stringResource(R.string.cd_end_video_call),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrstiVideoCallPipAvatar(
    mood: AssistantMood,
    audioLevel: Float
) {
    val infinite = rememberInfiniteTransition(label = "pip_brsti")
    val floatY by infinite.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pip_float"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(1200, easing = LinearEasing)),
        label = "pip_ripple"
    )
    val mouthPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(180, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pip_mouth"
    )
    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "pip_audio"
    )
    val ringColor = when (mood) {
        AssistantMood.SPEAKING -> NeonMagenta
        AssistantMood.LISTENING -> NeonCyan
        AssistantMood.THINKING, AssistantMood.CONNECTING -> WarmGold
        else -> NeonViolet
    }
    val density = LocalDensity.current.density

    Surface(
        color = ObsidianDeep.copy(alpha = 0.72f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, ringColor.copy(alpha = 0.75f))
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(126.dp)
                .height(176.dp)
                .padding(4.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height * 0.48f)
                val base = size.minDimension * 0.34f
                for (i in 0 until 2) {
                    val p = (ripple + i * 0.5f) % 1f
                    drawCircle(
                        color = ringColor.copy(alpha = (1f - p) * (0.45f + smoothAudio * 0.45f)),
                        radius = base * (0.85f + p * 0.45f),
                        center = c,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = (floatY - smoothAudio * 6f) * density
                        scaleX = 1f + smoothAudio * 0.04f
                        scaleY = 1f + smoothAudio * 0.04f
                    }
            ) {
                com.example.ui.components.BrstiAnimeCharacter(
                    mood = mood,
                    audioLevel = smoothAudio,
                    isWalking = false,
                    facingRight = true,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Surface(
                color = ObsidianDeep.copy(alpha = 0.85f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            ) {
                Text(
                    text = mood.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = ringColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private fun rotateAndScaleBitmap(source: Bitmap, rotationDegrees: Int, maxDim: Int): Bitmap {
    val maxCurrent = maxOf(source.width, source.height)
    val scale = if (maxCurrent > maxDim) maxDim.toFloat() / maxCurrent.toFloat() else 1f
    if (rotationDegrees == 0 && scale == 1f) return source

    val matrix = Matrix().apply {
        if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
        if (scale < 1f) postScale(scale, scale)
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
}
