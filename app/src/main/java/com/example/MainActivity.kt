package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.cloud.BroadcastLinkUtils
import com.example.permissions.PermissionManager
import com.example.service.EXTRA_OPEN_VIDEO_CALL
import com.example.service.EXTRA_START_SCREEN_SHARE
import com.example.ui.components.BrstiBottomTab
import com.example.ui.components.BrstiDrawerContent
import com.example.ui.components.BrstiDrawerDestination
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AccessibilityScreen
import com.example.ui.screens.AdminAppBuilderScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AiToolsHubScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.BrstiRulesScreen
import com.example.ui.screens.BrstiSettingsHubScreen
import com.example.ui.screens.BrstiSplashScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CodeStudioScreen
import com.example.ui.screens.KidsStudyScreen
import com.example.ui.screens.LicenseScreen
import com.example.ui.screens.MediaVisionScreen
import com.example.ui.screens.MobileControlCenterScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingGeminiKeyScreen
import com.example.ui.screens.OnboardingNameScreen
import com.example.ui.screens.OnboardingPermissionsScreen
import com.example.ui.screens.PcPhoneLinkScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PrivacyPolicyScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsSubPage
import com.example.ui.screens.SmartHubScreen
import com.example.ui.screens.VideoCallScreen
import com.example.ui.screens.VoiceStageScreen
import com.example.ui.screens.WorkspaceBriefingScreen
import com.example.ui.screens.YaadeinScreen
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import com.example.ui.viewmodel.BrstiNavigationEvent
import com.example.ui.viewmodel.BrstiViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private const val ROUTE_VOICE_STAGE = "voice_stage"
private const val ROUTE_SCANNER = "scanner_vision"
private const val ROUTE_YAADEIN = "yaadein_memory"
private const val ROUTE_CHAT = "brsti_chat"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_LICENSE = "license_pro"
private const val ROUTE_PC_PHONE = "pc_phone_link"
private const val ROUTE_ACCESSIBILITY = "accessibility_guide"
private const val ROUTE_BRSTI_RULES = "brsti_rules"
private const val ROUTE_PRIVACY_POLICY = "privacy_policy"
private const val ROUTE_ABOUT = "about_brsti"
private const val ROUTE_NOTIFICATIONS = "notifications_center"
private const val ROUTE_MARKETS = "workspace_markets"
private const val ROUTE_MARKETING = "workspace_marketing"
private const val ROUTE_CODE_STUDIO = "code_studio"
private const val ROUTE_SMART_HUB = "smart_hub"
private const val ROUTE_CONTROL_CENTER = "mobile_control_center"
private const val ROUTE_ADMIN_PANEL = "admin_panel"
private const val ROUTE_ADMIN_APP_BUILDER = "admin_app_builder"
private const val ROUTE_PERMISSIONS = "permissions"
private const val ROUTE_VISION = "media_vision"
private const val ROUTE_VIDEO_CALL = "video_call"
private const val ROUTE_BROWSER = "browser"
private const val ROUTE_TOOLS_HUB = "tools_hub"
private const val ROUTE_KIDS_STUDY = "kids_study"

class MainActivity : ComponentActivity() {
    private var openVideoCallSignal by mutableIntStateOf(0)
    private var startScreenShareSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        if (intent?.getBooleanExtra(EXTRA_OPEN_VIDEO_CALL, false) == true) {
            openVideoCallSignal++
        }
        if (intent?.getBooleanExtra(EXTRA_START_SCREEN_SHARE, false) == true) {
            startScreenShareSignal++
        }

        enableEdgeToEdge()
        setContent {
            val vm: BrstiViewModel = viewModel()
            val rootUiState by vm.uiState.collectAsStateWithLifecycle()
            BrstiTheme(darkTheme = rootUiState.securitySnapshot.darkThemeEnabled) {
                BrstiRootGate(
                    openVideoCallSignal = openVideoCallSignal,
                    startScreenShareSignal = startScreenShareSignal,
                    viewModel = vm
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_VIDEO_CALL, false)) {
            openVideoCallSignal++
        }
        if (intent.getBooleanExtra(EXTRA_START_SCREEN_SHARE, false)) {
            startScreenShareSignal++
        }
    }
}

@Composable
private fun BrstiRootGate(
    openVideoCallSignal: Int,
    startScreenShareSignal: Int,
    viewModel: BrstiViewModel
) {
    val rootUiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var onboardingStep by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        delay(650L)
        showSplash = false
    }

    LaunchedEffect(rootUiState.securitySnapshot.onboardingCompleted) {
        if (!rootUiState.securitySnapshot.onboardingCompleted && onboardingStep > 2) {
            onboardingStep = 0
        }
    }

    when {
        showSplash -> {
            BrstiSplashScreen()
        }
        !rootUiState.securitySnapshot.onboardingCompleted -> {
            when (onboardingStep) {
                0 -> OnboardingPermissionsScreen(
                    permissions = rootUiState.permissions,
                    onRefreshPermissions = viewModel::refreshPermissions,
                    onContinue = { onboardingStep = 1 }
                )
                1 -> OnboardingGeminiKeyScreen(
                    initialKey = "",
                    onSaveAndContinue = { key ->
                        viewModel.saveOnboardingGeminiKey(key)
                        onboardingStep = 2
                    },
                    onSkipAndContinue = {
                        viewModel.skipOnboardingGeminiKey()
                        onboardingStep = 2
                    }
                )
                else -> OnboardingNameScreen(
                    initialName = rootUiState.settings.ownerName,
                    onFinishSetup = { ownerName ->
                        viewModel.completeOnboarding(ownerName)
                    }
                )
            }
        }
        else -> {
            BrstiAppNavigation(
                openVideoCallSignal = openVideoCallSignal,
                startScreenShareSignal = startScreenShareSignal,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun BrstiAppNavigation(
    openVideoCallSignal: Int,
    startScreenShareSignal: Int,
    viewModel: BrstiViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_VOICE_STAGE

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var askedStartupMicPermission by rememberSaveable { mutableStateOf(false) }
    var settingsInitialPage by remember { mutableStateOf(SettingsSubPage.HUB) }
    var settingsOpenSeq by rememberSaveable { mutableIntStateOf(0) }

    val singlePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissions()
        viewModel.autoStartHandsFreeIfPermitted()
    }

    val micAndNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshPermissions()
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.autoStartHandsFreeIfPermitted()
        }
    }

    val callScreeningRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        viewModel.refreshPermissions()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bitmap = decodeUriToBitmap(context, uri)
            viewModel.setSelectedVisionBitmap(bitmap, autoQuestion = "Is photo mein kya hai easy Hinglish/Bengali mein batao.")
            if (navController.currentDestination?.route != ROUTE_VISION) {
                navController.navigate(ROUTE_VISION)
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            val bitmap = decodeUriToBitmap(context, uri)
            viewModel.setSelectedVisionBitmap(bitmap, autoQuestion = "Is photo mein kya dikh raha hai short mein batao.")
            if (navController.currentDestination?.route != ROUTE_VISION) {
                navController.navigate(ROUTE_VISION)
            }
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onScreenSharePermissionResult(result.resultCode, result.data)
    }

    fun launchScreenShareConsent() {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager != null) {
            screenShareLauncher.launch(manager.createScreenCaptureIntent())
        }
    }

    fun launchMicAndNotifRequest() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        micAndNotifLauncher.launch(perms)
    }

    fun requestPermissionOrGroup(perm: String) {
        if (perm == Manifest.permission.ANSWER_PHONE_CALLS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            micAndNotifLauncher.launch(
                arrayOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE)
            )
        } else {
            singlePermissionLauncher.launch(perm)
        }
    }

    fun requestCallScreeningRole() {
        val intent = PermissionManager.createCallScreeningRoleIntent(context)
        if (intent != null) {
            callScreeningRoleLauncher.launch(intent)
        } else {
            runCatching { context.startActivity(PermissionManager.openAppSettingsIntent(context)) }
        }
    }

    fun navigateToSingleTop(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    fun navigateTopTab(tab: BrstiBottomTab) {
        val sub = uiState.securitySnapshot.subscription
        if (tab == BrstiBottomTab.CHAT && !uiState.isAdmin && sub.isFeatureLocked("chat")) {
            navigateToSingleTop(ROUTE_LICENSE)
            return
        }
        val targetRoute = when (tab) {
            BrstiBottomTab.HOME -> ROUTE_VOICE_STAGE
            BrstiBottomTab.SCAN -> ROUTE_SCANNER
            BrstiBottomTab.YAADEIN -> ROUTE_YAADEIN
            BrstiBottomTab.CHAT -> ROUTE_CHAT
        }
        if (currentRoute == targetRoute) return
        navController.navigate(targetRoute) {
            popUpTo(ROUTE_VOICE_STAGE) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun runPromptInChat(prompt: String) {
        viewModel.sendChatMessage(
            text = prompt,
            mediaUri = null,
            mediaType = null,
            secondaryMediaUri = null,
            forcePhotoEdit = false
        )
        navigateTopTab(BrstiBottomTab.CHAT)
    }

    val currentDrawerDestination = remember(currentRoute) {
        when (currentRoute) {
            ROUTE_VOICE_STAGE -> BrstiDrawerDestination.HOME
            ROUTE_KIDS_STUDY -> BrstiDrawerDestination.KIDS_STUDY
            ROUTE_TOOLS_HUB -> BrstiDrawerDestination.AI_TOOLS
            ROUTE_BROWSER -> BrstiDrawerDestination.BROWSER
            ROUTE_MARKETS -> BrstiDrawerDestination.MARKETS
            ROUTE_MARKETING -> BrstiDrawerDestination.MARKETING
            ROUTE_SMART_HUB -> BrstiDrawerDestination.DOCUMENTS
            ROUTE_VISION -> BrstiDrawerDestination.PHOTOS
            ROUTE_CODE_STUDIO -> BrstiDrawerDestination.CODING
            ROUTE_CONTROL_CENTER -> BrstiDrawerDestination.TERMINAL
            ROUTE_ACCESSIBILITY -> BrstiDrawerDestination.ACCESSIBILITY
            ROUTE_SETTINGS -> BrstiDrawerDestination.SETTINGS
            ROUTE_BRSTI_RULES -> BrstiDrawerDestination.RULES
            ROUTE_PC_PHONE -> BrstiDrawerDestination.PC_PHONE
            ROUTE_PRIVACY_POLICY -> BrstiDrawerDestination.PRIVACY
            ROUTE_ABOUT -> BrstiDrawerDestination.ABOUT
            ROUTE_LICENSE -> BrstiDrawerDestination.UPGRADE
            ROUTE_NOTIFICATIONS -> BrstiDrawerDestination.NOTIFICATIONS
            ROUTE_ADMIN_APP_BUILDER -> BrstiDrawerDestination.ADMIN_APP_BUILDER
            else -> BrstiDrawerDestination.HOME
        }
    }

    fun openGatedRoute(route: String, featureKey: String?) {
        val sub = uiState.securitySnapshot.subscription
        if (featureKey != null && !uiState.isAdmin && sub.isFeatureLocked(featureKey)) {
            navigateToSingleTop(ROUTE_LICENSE)
            return
        }
        navigateToSingleTop(route)
    }

    LaunchedEffect(uiState.permissions.recordAudioGranted) {
        if (uiState.permissions.recordAudioGranted) {
            viewModel.autoStartHandsFreeIfPermitted(forceAutoTalkOnLaunch = true)
        } else if (!askedStartupMicPermission) {
            askedStartupMicPermission = true
            launchMicAndNotifRequest()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                viewModel.refreshCloudPolicyOnResume()
                viewModel.autoStartHandsFreeIfPermitted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(openVideoCallSignal) {
        if (openVideoCallSignal > 0 && currentRoute != ROUTE_VIDEO_CALL) {
            openGatedRoute(ROUTE_VIDEO_CALL, "video_call")
        }
    }

    LaunchedEffect(startScreenShareSignal) {
        if (startScreenShareSignal > 0) {
            launchScreenShareConsent()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                BrstiNavigationEvent.OpenMediaVision -> navigateToSingleTop(ROUTE_VISION)
                BrstiNavigationEvent.OpenLiveVideoCall -> openGatedRoute(ROUTE_VIDEO_CALL, "video_call")
                BrstiNavigationEvent.RequestScreenShare -> {
                    launchScreenShareConsent()
                }
                BrstiNavigationEvent.OpenAppSettings -> {
                    settingsInitialPage = SettingsSubPage.HUB
                    settingsOpenSeq++
                    navigateToSingleTop(ROUTE_SETTINGS)
                }
                BrstiNavigationEvent.OpenPersonalSettings -> {
                    settingsInitialPage = SettingsSubPage.PERSONAL
                    settingsOpenSeq++
                    navigateToSingleTop(ROUTE_SETTINGS)
                }
                BrstiNavigationEvent.OpenChatStudio -> navigateTopTab(BrstiBottomTab.CHAT)
                BrstiNavigationEvent.OpenSmartHub -> navigateToSingleTop(ROUTE_SMART_HUB)
                BrstiNavigationEvent.OpenControlCenter -> navigateToSingleTop(ROUTE_CONTROL_CENTER)
                BrstiNavigationEvent.OpenLicense -> navigateToSingleTop(ROUTE_LICENSE)
                BrstiNavigationEvent.OpenNotifications -> navigateToSingleTop(ROUTE_NOTIFICATIONS)
                BrstiNavigationEvent.RequestMicPermission -> launchMicAndNotifRequest()
                BrstiNavigationEvent.OpenOverlaySettings -> {
                    runCatching {
                        context.startActivity(PermissionManager.openOverlayPermissionIntent(context))
                    }
                }
                is BrstiNavigationEvent.RequestPermissionHint -> {
                    val perm = when (event.permissionName) {
                        "READ_CONTACTS" -> Manifest.permission.READ_CONTACTS
                        "CALL_PHONE" -> Manifest.permission.CALL_PHONE
                        "CAMERA" -> Manifest.permission.CAMERA
                        "ANSWER_PHONE_CALLS" -> Manifest.permission.ANSWER_PHONE_CALLS
                        else -> Manifest.permission.RECORD_AUDIO
                    }
                    requestPermissionOrGroup(perm)
                }
                BrstiNavigationEvent.LaunchCameraCapture -> {
                    val photoDir = File(context.cacheDir, "brsti_photos").apply { mkdirs() }
                    val file = File(photoDir, "capture_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    pendingCameraUri = uri
                    takePictureLauncher.launch(uri)
                }
                BrstiNavigationEvent.MoveToBackgroundForPaste -> {
                    (context as? Activity)?.moveTaskToBack(true)
                }
            }
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    var dismissedUpdatePopup by rememberSaveable(
        uiState.accessConfig.broadcastPopupTitle,
        uiState.accessConfig.broadcastPopupMessage,
        uiState.accessConfig.updateDownloadUrl,
        uiState.accessConfig.updatePopupEnabled
    ) { mutableStateOf(false) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = currentRoute in setOf(ROUTE_VOICE_STAGE, ROUTE_SCANNER, ROUTE_YAADEIN, ROUTE_CHAT),
        drawerContent = {
            BrstiDrawerContent(
                selectedDestination = currentDrawerDestination,
                isAdmin = uiState.isAdmin,
                onSelect = { dest ->
                    scope.launch { drawerState.close() }
                    when (dest) {
                        BrstiDrawerDestination.HOME,
                        BrstiDrawerDestination.BRSTI_HOME -> navigateTopTab(BrstiBottomTab.HOME)
                        BrstiDrawerDestination.KIDS_STUDY -> openGatedRoute(ROUTE_KIDS_STUDY, "kids_study")
                        BrstiDrawerDestination.AI_TOOLS -> openGatedRoute(ROUTE_TOOLS_HUB, "ai_tools")
                        BrstiDrawerDestination.BROWSER -> openGatedRoute(ROUTE_BROWSER, "browser")
                        BrstiDrawerDestination.MARKETS -> navigateToSingleTop(ROUTE_MARKETS)
                        BrstiDrawerDestination.MARKETING -> navigateToSingleTop(ROUTE_MARKETING)
                        BrstiDrawerDestination.DOCUMENTS -> navigateToSingleTop(ROUTE_SMART_HUB)
                        BrstiDrawerDestination.PHOTOS -> openGatedRoute(ROUTE_VISION, "photo_edit")
                        BrstiDrawerDestination.CODING -> navigateToSingleTop(ROUTE_CODE_STUDIO)
                        BrstiDrawerDestination.TERMINAL -> navigateToSingleTop(ROUTE_CONTROL_CENTER)
                        BrstiDrawerDestination.ACCESSIBILITY -> navigateToSingleTop(ROUTE_ACCESSIBILITY)
                        BrstiDrawerDestination.SETTINGS -> {
                            settingsInitialPage = SettingsSubPage.HUB
                            settingsOpenSeq++
                            navigateToSingleTop(ROUTE_SETTINGS)
                        }
                        BrstiDrawerDestination.RULES -> navigateToSingleTop(ROUTE_BRSTI_RULES)
                        BrstiDrawerDestination.PC_PHONE -> navigateToSingleTop(ROUTE_PC_PHONE)
                        BrstiDrawerDestination.PRIVACY -> navigateToSingleTop(ROUTE_PRIVACY_POLICY)
                        BrstiDrawerDestination.ABOUT -> navigateToSingleTop(ROUTE_ABOUT)
                        BrstiDrawerDestination.UPGRADE -> navigateToSingleTop(ROUTE_LICENSE)
                        BrstiDrawerDestination.NOTIFICATIONS -> navigateToSingleTop(ROUTE_NOTIFICATIONS)
                        BrstiDrawerDestination.ADMIN_APP_BUILDER -> {
                            if (uiState.isAdmin) navigateToSingleTop(ROUTE_ADMIN_APP_BUILDER)
                        }
                    }
                }
            )
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = ROUTE_VOICE_STAGE
            ) {
                composable(ROUTE_VOICE_STAGE) {
                    VoiceStageScreen(
                        uiState = uiState,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onOpenLicense = { navigateToSingleTop(ROUTE_LICENSE) },
                        onOpenGeminiKeySettings = viewModel::openGeminiKeySettings,
                        onOpenToolsHub = { openGatedRoute(ROUTE_TOOLS_HUB, "ai_tools") },
                        onOpenBrowser = { openGatedRoute(ROUTE_BROWSER, "browser") },
                        onOpenKidsStudy = { openGatedRoute(ROUTE_KIDS_STUDY, "kids_study") },
                        onTabSelected = ::navigateTopTab,
                        onToggleMic = viewModel::toggleMicrophone,
                        onSendInlinePrompt = { text, imgUri -> viewModel.sendInlineMessage(text, imgUri) },
                        onDismissInlineReply = viewModel::clearInlineReply,
                        onCycleMoodTag = viewModel::cycleUserMoodTag,
                        onEnergyTap = viewModel::boostEnergy,
                        onOpenVideoCall = { openGatedRoute(ROUTE_VIDEO_CALL, "video_call") },
                        onToggleScreenShare = {
                            viewModel.toggleScreenShare()
                        },
                        onSaveCustomFacePhoto = viewModel::uploadCharacterFacePhoto,
                        onCustomizeCharacterAppearance = viewModel::customizeCharacterAppearance,
                        onResetCharacterAppearance = { viewModel.resetCharacterAppearance(clearFaceToo = false) },
                        onConfirmPendingAction = viewModel::confirmPendingAction,
                        onCancelPendingAction = viewModel::dismissPendingAction
                    )
                }

                composable(ROUTE_SCANNER) {
                    ScannerScreen(
                        uiState = uiState,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onTabSelected = ::navigateTopTab,
                        onToggleMic = viewModel::toggleMicrophone,
                        onRefreshPermissions = viewModel::refreshPermissions,
                        onAnalyzeCapturedBitmap = viewModel::analyzeCapturedBitmap,
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }

                composable(ROUTE_YAADEIN) {
                    YaadeinScreen(
                        uiState = uiState,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onTabSelected = ::navigateTopTab,
                        onToggleMic = viewModel::toggleMicrophone,
                        onAddMemory = viewModel::addMemoryEntry,
                        onDeleteMemory = viewModel::deleteMemory,
                        onRunTaskPrompt = ::runPromptInChat,
                        onToggleAutoMemory = viewModel::toggleAutoMemoryAfterChat
                    )
                }

                composable(ROUTE_CHAT) {
                    ChatScreen(
                        uiState = uiState,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onOpenGeminiKeySettings = viewModel::openGeminiKeySettings,
                        onTabSelected = ::navigateTopTab,
                        onToggleMic = viewModel::toggleMicrophone,
                        onSendChatMessage = viewModel::sendChatMessage,
                        onSaveChatImage = viewModel::saveChatImageToGallery,
                        onShareChatImage = viewModel::shareChatImage,
                        onToggleReadAloud = viewModel::toggleReadChatRepliesAloud,
                        onClearChat = viewModel::clearChatHistory,
                        onNewConversation = viewModel::startNewConversation,
                        onSelectConversation = viewModel::selectConversation,
                        onDeleteConversation = viewModel::deleteConversation,
                        onDismissError = viewModel::clearChatError,
                        onDismissStatus = viewModel::clearChatActionStatus
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenAdminPanel = { navigateToSingleTop(ROUTE_ADMIN_PANEL) },
                        onSecretAdminTap = viewModel::requestHiddenAdminUnlock,
                        onUpdateOwnerName = viewModel::updateOwnerName,
                        onUpdateAlwaysOnListening = viewModel::updateAlwaysOnListening,
                        onUpdateWakeWord = viewModel::updateWakeWordEnabled,
                        onUpdateFloatingOverlay = viewModel::updateFloatingOverlayEnabled,
                        onEnrollOwnerVoice = viewModel::enrollOwnerVoice,
                        onTestOwnerVoice = viewModel::testOwnerVoice,
                        onClearOwnerVoice = viewModel::clearOwnerVoiceProfile,
                        onUpdateOwnerVoiceVerify = viewModel::updateOwnerVoiceVerifyEnabled,
                        onUpdateMemoryConsent = viewModel::updateMemoryConsent,
                        onUpdateLiveSubtitles = viewModel::updateLiveSubtitles,
                        onDeleteMemory = viewModel::deleteMemory,
                        onClearMemories = viewModel::clearMemories,
                        onToggleReminder = viewModel::toggleReminder,
                        onDeleteReminder = viewModel::deleteReminder,
                        onUploadCharacterFacePhoto = viewModel::uploadCharacterFacePhoto,
                        onCustomizeCharacterAppearance = viewModel::customizeCharacterAppearance,
                        onResetCharacterAppearance = viewModel::resetCharacterAppearance,
                        onClearAppearanceMessages = viewModel::clearCharacterCustomizeMessages
                    )
                }

                composable(ROUTE_LICENSE) {
                    LicenseScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onActivateLicense = viewModel::activateProLicense,
                        onSyncStatus = viewModel::syncSubscriptionWithServer,
                        onSubmitBkashRequest = viewModel::submitBkashPaymentRequest
                    )
                }

                composable(ROUTE_KIDS_STUDY) {
                    KidsStudyScreen(
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_PC_PHONE) {
                    PcPhoneLinkScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onOpenLicense = { navigateToSingleTop(ROUTE_LICENSE) },
                        onOpenControlCenter = { navigateToSingleTop(ROUTE_CONTROL_CENTER) },
                        onRefreshPcLink = viewModel::refreshPcLink,
                        onSendPcNote = viewModel::sendPcLinkNote,
                        onDisconnectPcLink = viewModel::disconnectPcLink
                    )
                }

                composable(ROUTE_ACCESSIBILITY) {
                    AccessibilityScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) }
                    )
                }

                composable(ROUTE_BRSTI_RULES) {
                    BrstiRulesScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onAddRule = viewModel::addBrstiRule,
                        onRemoveRule = viewModel::removeBrstiRule
                    )
                }

                composable(ROUTE_PRIVACY_POLICY) {
                    PrivacyPolicyScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) }
                    )
                }

                composable(ROUTE_ABOUT) {
                    AboutScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onChangeLanguageLabel = viewModel::setAppLanguageDisplay,
                        onReplayIntro = viewModel::replayOnboardingIntro,
                        onSecretAdminTap = viewModel::requestHiddenAdminUnlock
                    )
                }

                composable(ROUTE_BROWSER) {
                    BrowserScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onSummarizePageInChat = { title, url ->
                            runPromptInChat("Please summarize this webpage cleanly in Bengali + English bullet points:\nTitle: $title\nURL: $url")
                        }
                    )
                }

                composable(ROUTE_TOOLS_HUB) {
                    AiToolsHubScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onOpenChat = { navigateTopTab(BrstiBottomTab.CHAT) },
                        onOpenVoice = { navigateTopTab(BrstiBottomTab.HOME) },
                        onOpenBrowser = { openGatedRoute(ROUTE_BROWSER, "browser") },
                        onOpenPhotoAssistant = { openGatedRoute(ROUTE_VISION, "photo_edit") },
                        onOpenDocuments = { navigateToSingleTop(ROUTE_SMART_HUB) },
                        onOpenCodeStudio = { navigateToSingleTop(ROUTE_CODE_STUDIO) },
                        onRunToolPrompt = ::runPromptInChat,
                        onOpenLicense = { navigateToSingleTop(ROUTE_LICENSE) }
                    )
                }

                composable(ROUTE_NOTIFICATIONS) {
                    NotificationsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onClearAll = viewModel::clearNotificationsFeed
                    )
                }

                composable(ROUTE_MARKETS) {
                    WorkspaceBriefingScreen(
                        title = "Markets & Research",
                        subtitle = "Live market trends, crypto, forex aur stock analysis pao",
                        presets = listOf(
                            "Aaj ka USD to BDT / INR rate" to "Aaj ka USD to BDT aur INR live rate batao",
                            "Tech Stock Watch" to "Aaj ke top global tech & AI market trends short mein batao",
                            "Gold & Commodities" to "Aaj gold market ka trend kaisa hai short summary do"
                        ),
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onRunPrompt = ::runPromptInChat
                    )
                }

                composable(ROUTE_MARKETING) {
                    WorkspaceBriefingScreen(
                        title = "Marketing Studio",
                        subtitle = "Viral reels hooks, ad copy, captions aur campaign ideas",
                        presets = listOf(
                            "Viral Reel Script" to "Ek catchy Bengali + Hinglish Instagram reel hook aur script likho",
                            "Product Launch Ad Copy" to "Meri online shop ke liye high-converting Facebook ad copy banao",
                            "Content Calendar" to "Is hafte ke liye 5 smart social media post ideas do"
                        ),
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenNotifications = { navigateToSingleTop(ROUTE_NOTIFICATIONS) },
                        onRunPrompt = ::runPromptInChat
                    )
                }

                composable(ROUTE_CONTROL_CENTER) {
                    MobileControlCenterScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onRefresh = viewModel::refreshControlCenter,
                        onSetBrightness = viewModel::setControlBrightness,
                        onSetVolume = viewModel::setControlVolume,
                        onSetRingerProfile = viewModel::setControlRinger,
                        onSetAutoRotate = viewModel::setControlAutoRotate,
                        onSetTimeoutSeconds = viewModel::setControlTimeout,
                        onToggleFlashlight = viewModel::toggleControlFlashlight,
                        onOpenSystemPanel = viewModel::openSystemControlPanel,
                        onRunAccessibilityAction = viewModel::runAccessibilityControlAction,
                        onRunAccessibilityScroll = viewModel::runAccessibilityScroll,
                        onMediaCommand = viewModel::runControlMediaCommand,
                        onLaunchQuickApp = viewModel::launchQuickApp,
                        onOpenVideoEditor = viewModel::openVideoEditorApp,
                        onRunVideoEditorAction = { action -> viewModel.runVideoEditorAction(action) },
                        onOpenWriteSettings = viewModel::openWriteSettingsScreen,
                        onOpenAccessibilitySettings = viewModel::openAccessibilitySettingsScreen,
                        onOpenDndSettings = viewModel::openDndSettingsScreen,
                        onDismissStatus = viewModel::clearControlCenterMessage
                    )
                }

                composable(ROUTE_SMART_HUB) {
                    SmartHubScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onActivateScene = viewModel::activateSmartScene,
                        onRefreshBriefing = viewModel::generateMorningBriefing,
                        onStartTimer = viewModel::startSmartTimer,
                        onPauseResumeTimer = viewModel::pauseOrResumeSmartTimer,
                        onResetTimer = viewModel::resetSmartTimer,
                        onAddSmartNote = viewModel::addSmartNote,
                        onToggleNoteChecked = viewModel::toggleSmartNoteChecked,
                        onToggleNotePinned = viewModel::toggleSmartNotePinned,
                        onDeleteNote = viewModel::deleteSmartNote,
                        onClearCheckedNotes = viewModel::clearCheckedSmartNotes,
                        onRefreshDeviceHealth = viewModel::refreshDeviceHealth,
                        onRunConversion = viewModel::runSmartConversion,
                        onDismissSmartStatus = viewModel::clearSmartActionMessage
                    )
                }

                composable(ROUTE_CODE_STUDIO) {
                    CodeStudioScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onGenerateCodeEffect = viewModel::generateCodeEffect,
                        onSavePreviewBitmap = viewModel::saveCodePreviewBitmapToGallery,
                        onResetStudio = viewModel::resetCodeStudio,
                        onClearMessages = viewModel::clearCodeStudioMessages
                    )
                }

                composable(ROUTE_PERMISSIONS) {
                    PermissionsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onRequestPermission = ::requestPermissionOrGroup,
                        onRequestCallScreeningRole = ::requestCallScreeningRole
                    )
                }

                composable(ROUTE_VISION) {
                    MediaVisionScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onRequestCameraCapture = { viewModel.requestCameraWithApproval() },
                        onConfirmAction = viewModel::confirmPendingAction,
                        onDismissAction = viewModel::dismissPendingAction,
                        onAnalyzePhoto = viewModel::analyzeSelectedVision
                    )
                }

                composable(ROUTE_VIDEO_CALL) {
                    VideoCallScreen(
                        uiState = uiState,
                        onCallStarted = viewModel::onVideoCallStarted,
                        onCallEnded = viewModel::onVideoCallEnded,
                        onSendVideoFrame = viewModel::sendLiveVideoFrame,
                        onToggleMic = viewModel::toggleMicrophone,
                        onPermissionsUpdated = viewModel::refreshPermissions,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(ROUTE_ADMIN_PANEL) {
                    if (uiState.isAdmin) {
                        AdminPanelScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onRefreshUsers = viewModel::refreshRegisteredUsers,
                            onEnrollAdminVoice = viewModel::enrollOwnerVoice,
                            onTestAdminVoice = viewModel::testOwnerVoice,
                            onUpdateAdminVoiceVerify = viewModel::updateOwnerVoiceVerifyEnabled,
                            onSaveAdminConfig = viewModel::saveAdminConfig,
                            onSaveBroadcastConfig = viewModel::saveBroadcastConfig,
                            onSaveSharedApiKey = viewModel::saveSharedGeminiApiKey,
                            onTestApiConnection = viewModel::testAdminGeminiConnection,
                            onSaveGroqSettings = viewModel::saveGroqAdminSettings,
                            onTestGroqConnection = viewModel::testGroqConnection,
                            onSaveElevenLabsSettings = viewModel::saveElevenLabsAdminSettings,
                            onTestElevenLabsConnection = viewModel::testElevenLabsConnection,
                            onLoadElevenLabsVoices = viewModel::loadElevenLabsVoices,
                            onPreviewElevenLabsVoice = viewModel::previewElevenLabsVoice,
                            onStopElevenLabsPreview = viewModel::stopElevenLabsPreview,
                            onSelectGlobalElevenLabsVoice = viewModel::selectGlobalElevenLabsVoice,
                            onSaveAiBackendProxyUrl = viewModel::saveAiBackendProxyUrl,
                            onRefreshAiMonitoring = viewModel::refreshAiMonitoring,
                            onBanDevice = viewModel::banUserDevice,
                            onUnbanDevice = viewModel::unbanUserDevice,
                            onToggleUserAdminRole = viewModel::toggleUserAdminRole,
                            onOpenAppBuilderStudio = {
                                if (uiState.isAdmin) navigateToSingleTop(ROUTE_ADMIN_APP_BUILDER)
                            },
                            onRequestCallScreeningRole = ::requestCallScreeningRole,
                            onRequestCallPermission = ::requestPermissionOrGroup,
                            onLockAdmin = {
                                viewModel.lockHiddenAdmin()
                                navController.popBackStack()
                            },
                            onRefreshWebDashboard = viewModel::refreshAdminWebDashboard,
                            onSavePortalAndLinks = { freeDailyMinutes, freeModeEnabled, pcLinkRequiresPro, websiteUrl, licensePriceText, customLinks, premiumLockedFeatures, bkashNumber, bkashAccountType, bkashInstructions, subscriptionPlans ->
                                viewModel.saveAdminPortalAndLinks(
                                    freeDailyMinutes = freeDailyMinutes,
                                    freeModeEnabled = freeModeEnabled,
                                    pcLinkRequiresPro = pcLinkRequiresPro,
                                    websiteUrl = websiteUrl,
                                    licensePriceText = licensePriceText,
                                    customLinks = customLinks,
                                    premiumLockedFeatures = premiumLockedFeatures,
                                    bkashNumber = bkashNumber,
                                    bkashAccountType = bkashAccountType,
                                    bkashInstructions = bkashInstructions,
                                    subscriptionPlans = subscriptionPlans
                                )
                            },
                            onSaveAdminProfile = viewModel::saveAdminProfileFromPanel,
                            onGenerateProLicenses = viewModel::generateProLicenses,
                            onLicenseAction = viewModel::performLicenseAction,
                            onChangeAdminPasscode = viewModel::changeAdminPasscode,
                            onUploadCharacterFacePhoto = viewModel::uploadCharacterFacePhoto,
                            onCustomizeCharacterAppearance = viewModel::customizeCharacterAppearance,
                            onResetCharacterAppearance = viewModel::resetCharacterAppearance,
                            onClearAppearanceMessages = viewModel::clearCharacterCustomizeMessages,
                            onSubscriptionRequestAction = viewModel::onAdminSubscriptionRequestAction,
                            onGiftSubscription = viewModel::onAdminGiftSubscription,
                            onToggleAdminNotifAnnounce = viewModel::toggleAdminNotificationAnnounce,
                            onToggleAdminBatteryAnnounce = viewModel::toggleAdminBatteryAnnounce,
                            onToggleAdminCallGuardian = viewModel::toggleAdminCallGuardian,
                            onSpeakBatteryNow = viewModel::announceBatteryNowForAdmin
                        )
                    } else {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    }
                }

                composable(ROUTE_ADMIN_APP_BUILDER) {
                    if (uiState.isAdmin) {
                        AdminAppBuilderScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onGenerateApp = viewModel::generateCodeEffect,
                            onResetApp = viewModel::resetCodeStudio,
                            onPublishLiveWebsite = viewModel::publishAdminWebsite,
                            onRefreshHostedSites = viewModel::refreshAdminWebsites,
                            onDeleteHostedSite = viewModel::deleteAdminWebsite,
                            onDismissPublishMessage = viewModel::clearWebsitePublishMessage
                        )
                    } else {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    }
                }
            }

            if (uiState.showAdminUnlockDialog) {
                HiddenAdminPasswordDialog(
                    isVerifying = uiState.isVerifyingAdminPasscode,
                    errorMessage = uiState.adminUnlockError,
                    onDismiss = viewModel::dismissHiddenAdminUnlock,
                    onSubmitPasscode = { passcode ->
                        viewModel.verifyHiddenAdminPasscode(passcode) {
                            navigateToSingleTop(ROUTE_ADMIN_PANEL)
                        }
                    }
                )
            }

            if (uiState.showQuotaExpiredDialog && !uiState.isAdmin) {
                val buyUrl = BroadcastLinkUtils.normalizeWebsiteUrl(
                    uiState.securitySnapshot.subscription.websiteUrl
                ).ifBlank {
                    uiState.securitySnapshot.subscription.customLinks
                        .firstNotNullOfOrNull { BroadcastLinkUtils.normalizeWebsiteUrl(it.url).takeIf { u -> u.isNotBlank() } }
                        .orEmpty()
                }
                AlertDialog(
                    onDismissRequest = viewModel::dismissQuotaExpiredDialog,
                    title = {
                        Text(
                            text = "ফ্রি সময় শেষ — Pro আনলক করুন",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    text = {
                        Text(
                            text = uiState.quotaExpiredMessage
                                ?: "আজকের ফ্রি কথা বলার সময় শেষ হয়ে গেছে। আনলিমিটেড ব্যবহার করতে ওয়েবসাইট থেকে লাইসেন্স কিনে পেস্ট করুন।",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.dismissQuotaExpiredDialog()
                                navigateToSingleTop(ROUTE_LICENSE)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quota_dialog_paste_license_btn")
                        ) {
                            Text("Paste License Key")
                        }
                    },
                    dismissButton = {
                        if (buyUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.dismissQuotaExpiredDialog()
                                    openExternalWebsite(context, buyUrl)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quota_dialog_buy_website_btn")
                            ) {
                                Text("Buy")
                            }
                        }
                    }
                )
            }

            if (uiState.isDeviceBanned && !uiState.isAdmin) {
                LaunchedEffect(Unit) {
                    viewModel.stopAllAssistantServicesForRestriction()
                }
                NonAdminFullScreenModal(
                    icon = Icons.Rounded.Block,
                    accentColor = CrimsonError,
                    title = "Device Banned",
                    message = "Is device ko admin ne restrict kiya hai. Support ke liye admin se contact koro.",
                    downloadUrl = "",
                    dismissLabel = null,
                    onOpenDownload = {},
                    onDismiss = null,
                    allowBackDismiss = false,
                    modalTestTag = "device_banned_overlay"
                )
            } else if (uiState.accessConfig.serverShutdownEnabled && !uiState.isAdmin) {
                LaunchedEffect(Unit) {
                    viewModel.stopAllAssistantServicesForRestriction()
                }
                val safeUrl = BroadcastLinkUtils.normalizeWebsiteUrl(uiState.accessConfig.updateDownloadUrl)
                NonAdminFullScreenModal(
                    icon = Icons.Rounded.CloudOff,
                    accentColor = CrimsonError,
                    title = uiState.accessConfig.broadcastPopupTitle.ifBlank { "Brsti Server Maintenance" },
                    message = uiState.accessConfig.broadcastPopupMessage.ifBlank {
                        "Brsti Ai server abhi maintenance mein hai. Kuch der baad dobara check koro."
                    },
                    downloadUrl = safeUrl,
                    dismissLabel = null,
                    onOpenDownload = { url -> openExternalWebsite(context, url) },
                    onDismiss = null,
                    allowBackDismiss = false,
                    modalTestTag = "server_shutdown_overlay"
                )
            } else if (uiState.accessConfig.updatePopupEnabled && !uiState.isAdmin && !dismissedUpdatePopup) {
                val safeUrl = BroadcastLinkUtils.normalizeWebsiteUrl(uiState.accessConfig.updateDownloadUrl)
                NonAdminFullScreenModal(
                    icon = Icons.Rounded.SystemUpdate,
                    accentColor = BrstiRoyalBlue,
                    title = uiState.accessConfig.broadcastPopupTitle.ifBlank { "Brsti Ai Update Available" },
                    message = uiState.accessConfig.broadcastPopupMessage.ifBlank {
                        "Brsti Ai ka naya update aaya hai! Download New pe tap koro."
                    },
                    downloadUrl = safeUrl,
                    dismissLabel = "Baad mein",
                    onOpenDownload = { url -> openExternalWebsite(context, url) },
                    onDismiss = { dismissedUpdatePopup = true },
                    allowBackDismiss = true,
                    modalTestTag = "update_popup_overlay"
                )
            }
        }
    }
}

@Composable
private fun HiddenAdminPasswordDialog(
    isVerifying: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmitPasscode: (String) -> Unit
) {
    var passcodeDraft by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Rounded.AdminPanelSettings,
                contentDescription = null,
                tint = BrstiRoyalBlue
            )
        },
        title = {
            Text(
                text = "Restricted Access",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "অ্যাডমিন প্যানেল আনলক করতে পাসওয়ার্ড দিন।",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = passcodeDraft,
                    onValueChange = { passcodeDraft = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("Admin Password") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hidden_admin_passcode_input")
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = CrimsonError
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPasscode(passcodeDraft) },
                enabled = !isVerifying && passcodeDraft.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("hidden_admin_unlock_btn")
            ) {
                if (isVerifying) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking...")
                    }
                } else {
                    Text("Unlock")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isVerifying,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

private fun openExternalWebsite(context: Context, url: String) {
    val clean = BroadcastLinkUtils.normalizeWebsiteUrl(url)
    if (clean.isBlank()) return
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

@Composable
private fun NonAdminFullScreenModal(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    message: String,
    downloadUrl: String,
    dismissLabel: String?,
    onOpenDownload: (String) -> Unit,
    onDismiss: (() -> Unit)?,
    allowBackDismiss: Boolean,
    modalTestTag: String
) {
    val context = LocalContext.current
    BackHandler {
        if (allowBackDismiss && onDismiss != null) {
            onDismiss()
        } else {
            (context as? Activity)?.moveTaskToBack(true)
        }
    }

    val backdropInteraction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(TextNavy.copy(alpha = 0.72f))
            .clickable(interactionSource = backdropInteraction, indication = null) {}
            .padding(24.dp)
            .testTag(modalTestTag)
    ) {
        Surface(
            color = NeuSurfaceElevated,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextNavy,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSlate,
                    textAlign = TextAlign.Center
                )

                if (downloadUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { onOpenDownload(downloadUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrstiRoyalBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("broadcast_download_new_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Download New",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!dismissLabel.isNullOrBlank() && onDismiss != null) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("broadcast_dismiss_button")
                    ) {
                        Text(dismissLabel)
                    }
                }
            }
        }
    }
}

private fun decodeUriToBitmap(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.isMutableRequired = true
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }.getOrNull()
}
