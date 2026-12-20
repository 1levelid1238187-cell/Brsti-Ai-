package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.BrstiBottomNavBar
import com.example.ui.components.BrstiBottomTab
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuCardContainer
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.NeuPillInput
import com.example.ui.components.NeuToggleSwitch
import com.example.ui.components.neuRaised
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import java.nio.ByteBuffer

@Composable
fun ScannerScreen(
    uiState: BrstiUiState,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onTabSelected: (BrstiBottomTab) -> Unit,
    onToggleMic: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onAnalyzeCapturedBitmap: (Bitmap, String) -> Unit,
    onPickPhoto: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var useBackCamera by remember { mutableStateOf(true) }
    var isRecordingHud by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { onRefreshPermissions() }

    val infinite = rememberInfiniteTransition(label = "scanner_reticle")
    val reticleAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart),
        label = "reticle_spin"
    )

    BrstiScreenBackground(rainbowActiveBorder = uiState.isMicActive) {
        Column(modifier = Modifier.fillMaxSize()) {
            BrstiTopBar(
                title = "Scanner",
                isBack = false,
                onLeftClick = onOpenDrawer,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            // Dark Vision Camera HUD Container matching screenshot
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF0A1326))
                    .border(2.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(30.dp))
            ) {
                if (uiState.permissions.cameraGranted) {
                    val previewView = remember { PreviewView(context) }
                    DisposableEffect(useBackCamera, lifecycleOwner) {
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                        val executor = ContextCompat.getMainExecutor(context)
                        cameraProviderFuture.addListener({
                            runCatching {
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder().build()
                                imageCapture = capture
                                val selector = if (useBackCamera) {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                }
                                provider.unbindAll()
                                provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                            }
                        }, executor)
                        onDispose {
                            runCatching {
                                cameraProviderFuture.get().unbindAll()
                            }
                        }
                    }

                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = "Camera permission needed",
                            tint = Color(0xFF64B5FF),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Camera Vision ke liye permission allow koro",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Spacer(Modifier.height(14.dp))
                        NeuGradientButton(
                            text = "Allow Camera",
                            onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
                        )
                    }
                }

                // HUD Overlay: top chips + rotating targeting reticle + bottom ticker
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (isRecordingHud) "● REC • BRSTI VISION" else "● BRSTI VISION",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isRecordingHud) Color(0xFFFF6B81) else Color(0xFF56E39F)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { useBackCamera = !useBackCamera }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = if (useBackCamera) "BACK CAM" else "FRONT CAM",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }

                // Rotating Reticle
                Canvas(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(168.dp)
                ) {
                    val r = size.minDimension / 2f
                    rotate(reticleAngle) {
                        drawCircle(
                            color = Color(0xFF4BA8FF).copy(alpha = 0.55f),
                            radius = r,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.45f),
                            radius = r * 0.72f,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawLine(
                        color = Color(0xFF4BA8FF),
                        start = Offset(cx - 18.dp.toPx(), cy),
                        end = Offset(cx + 18.dp.toPx(), cy),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = Color(0xFF4BA8FF),
                        start = Offset(cx, cy - 18.dp.toPx()),
                        end = Offset(cx, cy + 18.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Bottom Vision Result or Status Ticker
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(14.dp)
                ) {
                    val displayText = when {
                        uiState.isAnalyzingVision -> "Brsti dekhche aur analyze korche..."
                        !uiState.visionError.isNullOrBlank() -> uiState.visionError.orEmpty()
                        !uiState.visionAnalysisResult.isNullOrBlank() -> uiState.visionAnalysisResult.orEmpty()
                        else -> "Looking for objects... Tap shutter to scan"
                    }
                    Text(
                        text = displayText,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Camera Action Row (FLIP, Shutter Orb, REC/Gallery)
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                ScannerCircleAction(
                    icon = Icons.Rounded.FlipCameraAndroid,
                    label = "FLIP",
                    onClick = { useBackCamera = !useBackCamera },
                    testTag = "scanner_flip_btn"
                )

                // Center Capture & Analyze Orb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(72.dp)
                        .neuRaised(cornerRadius = 36.dp, elevation = 10.dp, backgroundColor = NeuSurfaceElevated)
                        .clickable(enabled = !uiState.isAnalyzingVision) {
                            val cap = imageCapture
                            if (cap != null && uiState.permissions.cameraGranted) {
                                cap.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val bmp = imageProxyToBitmap(image)
                                            image.close()
                                            if (bmp != null) {
                                                onAnalyzeCapturedBitmap(
                                                    bmp,
                                                    "Ei camera scene-e ki ache ta sohoj banglay ba hinglish-e explain koro."
                                                )
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            onPickPhoto()
                                        }
                                    }
                                )
                            } else {
                                onPickPhoto()
                            }
                        }
                        .testTag("scanner_capture_btn")
                ) {
                    if (uiState.isAnalyzingVision) {
                        CircularProgressIndicator(
                            color = BrstiRoyalBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue)))
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScannerCircleAction(
                        icon = Icons.Rounded.PhotoLibrary,
                        label = "PHOTO",
                        onClick = onPickPhoto,
                        testTag = "scanner_gallery_btn"
                    )
                    ScannerCircleAction(
                        icon = Icons.Rounded.FiberManualRecord,
                        label = "REC",
                        tint = if (isRecordingHud) CrimsonError else TextNavy,
                        onClick = { isRecordingHud = !isRecordingHud },
                        testTag = "scanner_rec_btn"
                    )
                }
            }

            BrstiBottomNavBar(
                activeTab = BrstiBottomTab.SCAN,
                isMicActive = uiState.isMicActive,
                onSelectHome = { onTabSelected(BrstiBottomTab.HOME) },
                onSelectScan = { onTabSelected(BrstiBottomTab.SCAN) },
                onToggleMic = onToggleMic,
                onSelectYaadein = { onTabSelected(BrstiBottomTab.YAADEIN) },
                onSelectChat = { onTabSelected(BrstiBottomTab.CHAT) }
            )
        }
    }
}

@Composable
private fun ScannerCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = TextNavy,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .neuRaised(cornerRadius = 24.dp, elevation = 6.dp, backgroundColor = NeuSurfaceElevated)
                .clickable(onClick = onClick)
                .testTag(testTag)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = TextSlate
        )
    }
}

private fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    val buffer: ByteBuffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    val rot = image.imageInfo.rotationDegrees
    if (rot == 0) return raw
    val m = Matrix().apply { postRotate(rot.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
}

@Composable
fun YaadeinScreen(
    uiState: BrstiUiState,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onTabSelected: (BrstiBottomTab) -> Unit,
    onToggleMic: () -> Unit,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onRunTaskPrompt: (String) -> Unit,
    onToggleAutoMemory: (Boolean) -> Unit
) {
    var showAddMemory by remember { mutableStateOf(false) }
    var newMemTitle by remember { mutableStateOf("") }
    var newMemDetail by remember { mutableStateOf("") }

    val learnedTasks = remember {
        listOf(
            "gemini se poochho" to "Ajker ekta interesting tech fact bolo",
            "youtube open karo" to "YouTube kholo",
            "smart briefing" to "Ajker morning briefing ar weather bolo",
            "photo studio" to "Photo edit korte chai"
        )
    }

    BrstiScreenBackground(rainbowActiveBorder = uiState.isMicActive) {
        Column(modifier = Modifier.fillMaxSize()) {
            BrstiTopBar(
                title = "Yaadein",
                isBack = false,
                onLeftClick = onOpenDrawer,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Mere baare me
                NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Mere baare me",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextNavy
                        )
                        IconButton(onClick = { showAddMemory = !showAddMemory }) {
                            Icon(
                                imageVector = if (showAddMemory) Icons.Rounded.Close else Icons.Rounded.Add,
                                contentDescription = "Add memory",
                                tint = BrstiRoyalBlue
                            )
                        }
                    }
                    if (showAddMemory) {
                        Spacer(Modifier.height(8.dp))
                        NeuPillInput(
                            value = newMemTitle,
                            onValueChange = { newMemTitle = it },
                            placeholder = "Topic (e.g., Favourite Song)"
                        )
                        Spacer(Modifier.height(8.dp))
                        NeuPillInput(
                            value = newMemDetail,
                            onValueChange = { newMemDetail = it },
                            placeholder = "Detail (e.g., Arijit Singh songs)"
                        )
                        Spacer(Modifier.height(10.dp))
                        NeuGradientButton(
                            text = "Memory Save Karo",
                            onClick = {
                                if (newMemTitle.isNotBlank() && newMemDetail.isNotBlank()) {
                                    onAddMemory(newMemTitle.trim(), newMemDetail.trim())
                                    newMemTitle = ""
                                    newMemDetail = ""
                                    showAddMemory = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                    }

                    if (uiState.memories.isEmpty()) {
                        Text(
                            text = "Abhi koi personal yaad save nahi hai — Brsti se baat karke kuch yaad rakhne bolo ya '+' tap koro.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSlate
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        uiState.memories.forEach { mem ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mem.key,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = BrstiRoyalBlue
                                    )
                                    Text(
                                        text = mem.value,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextNavy
                                    )
                                }
                                IconButton(onClick = { onDeleteMemory(mem.key) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Delete memory",
                                        tint = TextSlate
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "SIKHE HUE TASKS",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextSlate,
                    modifier = Modifier.padding(start = 4.dp)
                )

                learnedTasks.forEach { (title, prompt) ->
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextNavy
                                )
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Brush.horizontalGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue)))
                                    .clickable { onRunTaskPrompt(prompt) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("yaadein_run_${title.replace(" ", "_")}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Run task",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Chalao",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Auto memory toggle card
                NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Baat ke baad khud yaad rakhe",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextNavy
                            )
                            Text(
                                text = "Important preferences aur naam automatically yaad rahenge",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSlate
                            )
                        }
                        NeuToggleSwitch(
                            checked = uiState.securitySnapshot.autoMemoryAfterChat,
                            onCheckedChange = onToggleAutoMemory,
                            modifier = Modifier.testTag("yaadein_auto_memory_switch")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
            }

            BrstiBottomNavBar(
                activeTab = BrstiBottomTab.YAADEIN,
                isMicActive = uiState.isMicActive,
                onSelectHome = { onTabSelected(BrstiBottomTab.HOME) },
                onSelectScan = { onTabSelected(BrstiBottomTab.SCAN) },
                onToggleMic = onToggleMic,
                onSelectYaadein = { onTabSelected(BrstiBottomTab.YAADEIN) },
                onSelectChat = { onTabSelected(BrstiBottomTab.CHAT) }
            )
        }
    }
}
