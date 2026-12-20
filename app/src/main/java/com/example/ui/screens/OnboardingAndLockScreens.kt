package com.example.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.SharedGeminiRuntime
import com.example.permissions.PermissionSnapshot
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.NeuCardContainer
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.neuInset
import com.example.ui.components.neuRaised
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeuRecessedBg
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import kotlinx.coroutines.launch

import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.LinearProgressIndicator
import com.example.permissions.PermissionManager

@Composable
fun BrstiSplashScreen() {
    BrstiScreenBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_naira_same_face_icon),
                contentDescription = "Brsti Ai",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(126.dp)
                    .neuRaised(cornerRadius = 38.dp, elevation = 12.dp)
                    .clip(RoundedCornerShape(38.dp))
                    .border(3.dp, Color.White, RoundedCornerShape(38.dp))
            )
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Brsti Ai",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = TextNavy
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your Personal AI Companion",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSlate
            )
            Spacer(Modifier.height(26.dp))
            LinearProgressIndicator(
                color = BrstiRoyalBlue,
                trackColor = BrstiSkyBlue.copy(alpha = 0.22f),
                modifier = Modifier
                    .width(180.dp)
                    .height(6.dp)
                    .clip(CircleShape)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Connecting to Brsti Cloud...",
                style = MaterialTheme.typography.labelMedium,
                color = BrstiRoyalBlue
            )
        }
    }
}

@Composable
fun OnboardingPermissionsScreen(
    permissions: PermissionSnapshot,
    onRefreshPermissions: () -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val requiredList = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.CALL_PHONE)
        }
    }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onRefreshPermissions()
    }

    val allCoreGranted = permissions.recordAudioGranted &&
        permissions.cameraGranted &&
        permissions.overlayPermissionGranted

    BrstiScreenBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 560.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            StepProgressHeader(step = 1, total = 3, label = "Permissions Setup")
            Spacer(Modifier.height(18.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .neuRaised(cornerRadius = 26.dp, elevation = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Brsti Ai Permissions Allow Koro",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = TextNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Awaaz, Camera scan aur quick phone actions ke liye zaroori permissions allow karo.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSlate,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                PermissionRowItem(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (Background Voice)",
                    subtitle = "Ekbar allow dile sobsomoy background-e kotha bolbe",
                    granted = permissions.recordAudioGranted
                )
                Spacer(Modifier.height(12.dp))
                PermissionRowItem(
                    icon = Icons.Rounded.Layers,
                    title = "Floating Full-Body Character",
                    subtitle = "Launcher & home screen-er upore Brsti character anar jonno",
                    granted = permissions.overlayPermissionGranted,
                    onTapPending = {
                        overlayLauncher.launch(PermissionManager.openOverlayPermissionIntent(context))
                    }
                )
                Spacer(Modifier.height(12.dp))
                PermissionRowItem(
                    icon = Icons.Rounded.CameraAlt,
                    title = "Camera (Scan & Vision)",
                    subtitle = "Cheezein aur photos dekhne ke liye",
                    granted = permissions.cameraGranted
                )
                Spacer(Modifier.height(12.dp))
                PermissionRowItem(
                    icon = Icons.Rounded.Notifications,
                    title = "Notifications",
                    subtitle = "Background voice & alerts active rakhne ke liye",
                    granted = permissions.postNotificationsGranted
                )
                Spacer(Modifier.height(12.dp))
                PermissionRowItem(
                    icon = Icons.Rounded.Contacts,
                    title = "Contacts & Calls",
                    subtitle = "Bol kar call ya message karne ke liye",
                    granted = permissions.readContactsGranted && permissions.callPhoneGranted
                )
            }

            Spacer(Modifier.height(20.dp))
            NeuGradientButton(
                text = if (!permissions.recordAudioGranted || !permissions.cameraGranted) {
                    "Allow Voice & Camera Permissions"
                } else if (!permissions.overlayPermissionGranted) {
                    "Allow Launcher Character (Overlay)"
                } else {
                    "All Core Permissions Granted"
                },
                onClick = {
                    if (!permissions.recordAudioGranted || !permissions.cameraGranted) {
                        multiLauncher.launch(requiredList.toTypedArray())
                    } else if (!permissions.overlayPermissionGranted) {
                        overlayLauncher.launch(PermissionManager.openOverlayPermissionIntent(context))
                    } else {
                        multiLauncher.launch(requiredList.toTypedArray())
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_allow_permissions_btn")
            )
            Spacer(Modifier.height(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(52.dp)
                    .neuRaised(cornerRadius = 26.dp, elevation = 6.dp, backgroundColor = NeuSurfaceElevated)
                    .clickable(onClick = onContinue)
                    .testTag("onboarding_permissions_continue_btn")
            ) {
                Text(
                    text = if (allCoreGranted) "Continue" else "Continue Anyway",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextNavy
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PermissionRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onTapPending: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (!granted && onTapPending != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onTapPending)
                } else Modifier
            )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (granted) EmeraldStatus.copy(alpha = 0.14f) else BrstiSkyBlue.copy(alpha = 0.14f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (granted) EmeraldStatus else BrstiRoyalBlue,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = TextNavy
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSlate
            )
        }
        if (granted) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Allowed",
                tint = EmeraldStatus,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = if (onTapPending != null) "Tap to Allow" else "Pending",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = BrstiRoyalBlue
            )
        }
    }
}

@Composable
fun OnboardingGeminiKeyScreen(
    initialKey: String = "",
    onSaveAndContinue: (String) -> Unit,
    onSkipAndContinue: () -> Unit = {}
) {
    val context = LocalContext.current
    var apiKey by remember { mutableStateOf(initialKey) }
    var showKey by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun openGoogleAiStudioKeyPage() {
        runCatching {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://aistudio.google.com/apikey")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Browser open করা যায়নি।", Toast.LENGTH_SHORT).show()
        }
    }

    fun pasteKeyFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val pasted = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (pasted.isNotEmpty()) {
            apiKey = pasted
            testSuccess = true
            statusMessage = "Clipboard থেকে Key পেস্ট হয়েছে!"
        } else {
            testSuccess = false
            statusMessage = "Clipboard খালি—আগে Google AI Studio থেকে Key কপি করুন।"
        }
    }

    BrstiScreenBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 560.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            StepProgressHeader(step = 2, total = 3, label = "Gemini API Key")
            Spacer(Modifier.height(18.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(72.dp)
                    .neuRaised(cornerRadius = 26.dp, elevation = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Apna Gemini API Key Daalo",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = TextNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "নিচের বাটনে ক্লিক করে Google AI Studio থেকে আপনার Gemini API Key কপি করে এখানে পেস্ট করুন। অথবা Key ছাড়াও অ্যাপে ঢুকতে পারেন (কথা বলতে পরে Settings থেকে Key বসাতে হবে)।",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSlate,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(18.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(50.dp)
                    .neuRaised(cornerRadius = 25.dp, elevation = 7.dp, backgroundColor = NeuSurfaceElevated)
                    .clickable(onClick = ::openGoogleAiStudioKeyPage)
                    .padding(horizontal = 16.dp)
                    .testTag("onboarding_get_gemini_key_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Get Gemini API Key",
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Get Gemini API Key (Google AI Studio)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = BrstiRoyalBlue
                )
            }

            Spacer(Modifier.height(16.dp))
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "GEMINI API KEY",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextSlate
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BrstiRoyalBlue.copy(alpha = 0.12f))
                            .clickable(onClick = ::pasteKeyFromClipboard)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("onboarding_paste_key_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste API Key",
                            tint = BrstiRoyalBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Paste",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = BrstiRoyalBlue
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 22.dp, backgroundColor = NeuRecessedBg)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (apiKey.isEmpty()) {
                            Text(
                                text = "AIzaSy...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSlate.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = apiKey,
                            onValueChange = {
                                apiKey = it
                                statusMessage = null
                            },
                            singleLine = true,
                            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                            textStyle = TextStyle(
                                color = TextNavy,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(BrstiRoyalBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_gemini_key_input")
                        )
                    }
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle API key visibility",
                            tint = TextSlate
                        )
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (testSuccess) EmeraldStatus else CrimsonError
                    )
                }

                Spacer(Modifier.height(14.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .neuRaised(cornerRadius = 22.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                        .clickable(enabled = !isTesting) {
                            val clean = apiKey.trim()
                            if (clean.length < 15) {
                                testSuccess = false
                                statusMessage = "Sothik Gemini API Key paste koro."
                                return@clickable
                            }
                            scope.launch {
                                isTesting = true
                                statusMessage = null
                                val res = SharedGeminiRuntime.testApiConnection(candidateKey = clean)
                                testSuccess = res.success
                                statusMessage = res.message
                                isTesting = false
                            }
                        }
                        .testTag("onboarding_test_key_btn")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            color = BrstiRoyalBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            text = "Test API Connection",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = BrstiRoyalBlue
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            NeuGradientButton(
                text = "Save Key & Continue",
                onClick = {
                    val clean = apiKey.trim()
                    if (clean.length < 12) {
                        testSuccess = false
                        statusMessage = "Age ekta valid Gemini API Key daalo athoba Skip koro."
                    } else {
                        onSaveAndContinue(clean)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_save_key_btn")
            )
            Spacer(Modifier.height(12.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(50.dp)
                    .neuRaised(cornerRadius = 25.dp, elevation = 6.dp, backgroundColor = NeuSurfaceElevated)
                    .clickable(onClick = onSkipAndContinue)
                    .testTag("onboarding_skip_key_btn")
            ) {
                Text(
                    text = "Skip for now (Key ছাড়া ঢুকুন)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextNavy
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Key ছাড়া ঢুকলে কথা বলা বন্ধ থাকবে—পরে Settings থেকে বসাতে পারবেন।",
                style = MaterialTheme.typography.bodySmall,
                color = TextSlate,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun OnboardingNameScreen(
    initialName: String = "",
    onFinishSetup: (String) -> Unit
) {
    var name by remember { mutableStateOf(if (initialName == "Friend" || initialName == "বস") "" else initialName) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    BrstiScreenBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 560.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            StepProgressHeader(step = 3, total = 3, label = "Your Profile")
            Spacer(Modifier.height(18.dp))

            Image(
                painter = painterResource(id = R.drawable.img_naira_same_face_icon),
                contentDescription = "Brsti Ai",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(92.dp)
                    .neuRaised(cornerRadius = 30.dp, elevation = 10.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(30.dp))
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Tumar Naam Ki?",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = TextNavy,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Brsti tumake ei naame dakbe. Pore Settings -> Personal theke change korte parbe.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSlate,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(22.dp))
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuInset(cornerRadius = 22.dp, backgroundColor = NeuRecessedBg)
                        .padding(horizontal = 16.dp, vertical = 15.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = BrstiRoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (name.isEmpty()) {
                            Text(
                                text = "Tumar naam likho...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSlate.copy(alpha = 0.7f)
                            )
                        }
                        BasicTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                errorMsg = null
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextNavy,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(BrstiRoyalBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input")
                        )
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonError
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            NeuGradientButton(
                text = "Start Brsti Ai",
                onClick = {
                    val clean = name.trim()
                    if (clean.isEmpty()) {
                        errorMsg = "Age tumar naam likho."
                    } else {
                        onFinishSetup(clean)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_finish_btn")
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun StepProgressHeader(step: Int, total: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "STEP $step OF $total • ${label.uppercase()}",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = BrstiRoyalBlue
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 1..total) {
                Box(
                    modifier = Modifier
                        .width(if (i == step) 38.dp else 22.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(
                            if (i <= step) Brush.horizontalGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue))
                            else SolidColor(NeuRecessedBg)
                        )
                )
            }
        }
    }
}

@Composable
fun PinLockScreen(
    title: String = "Brsti Ai Locked",
    subtitle: String = "Unlock korte 6-digit security PIN daalo",
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit
) {
    var digits by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun pushDigit(d: String) {
        if (digits.length >= 6) return
        val next = digits + d
        digits = next
        errorMsg = null
        if (next.length == 6) {
            if (onVerifyPin(next)) {
                onUnlocked()
            } else {
                digits = ""
                errorMsg = "Bhul 6-digit code! Abar try koro."
            }
        }
    }

    BrstiScreenBackground {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(18.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(66.dp)
                        .neuRaised(cornerRadius = 24.dp, elevation = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "App lock",
                        tint = BrstiRoyalBlue,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = TextNavy
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSlate,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(22.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (i in 0 until 6) {
                        val filled = i < digits.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) BrstiRoyalBlue else NeuRecessedBg
                                )
                                .border(
                                    1.5.dp,
                                    if (filled) Color.White else Color.White.copy(alpha = 0.7f),
                                    CircleShape
                                )
                        )
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CrimsonError
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CLR", "0", "DEL")
                )
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { key ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(72.dp)
                                    .neuRaised(cornerRadius = 36.dp, elevation = 7.dp, backgroundColor = NeuSurfaceElevated)
                                    .clickable {
                                        when (key) {
                                            "CLR" -> {
                                                digits = ""
                                                errorMsg = null
                                            }
                                            "DEL" -> {
                                                if (digits.isNotEmpty()) digits = digits.dropLast(1)
                                            }
                                            else -> pushDigit(key)
                                        }
                                    }
                                    .testTag("pin_key_$key")
                            ) {
                                when (key) {
                                    "DEL" -> Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                        contentDescription = "Backspace",
                                        tint = TextNavy,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    "CLR" -> Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextSlate
                                    )
                                    else -> Text(
                                        text = key,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TextNavy
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Brsti Ai Security",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSlate
                )
            }
        }
    }
}
