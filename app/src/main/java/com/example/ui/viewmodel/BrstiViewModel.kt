package com.example.ui.viewmodel

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BrstiApplication
import com.example.ai.AbuseDetector
import com.example.ai.AppCheckTokenHelper
import com.example.ai.ElevenLabsVoiceItem
import com.example.ai.GeminiApiTelemetry
import com.example.ai.GeminiCodeStudioEngine
import com.example.ai.GeminiConnectionTestResult
import com.example.ai.GeminiImageStudio
import com.example.ai.GroqElevenLabsRuntime
import com.example.ai.LiveAiMonitoringSnapshot
import com.example.ai.ProviderConnectionTestResult
import com.example.ai.SharedGeminiRuntime
import com.example.ai.SpeechSanitizer
import com.example.data.cloud.AccessControlCloudConfig
import com.example.data.cloud.AdminAiSettingsRecord
import com.example.data.cloud.AdminProfilePayload
import com.example.data.cloud.AdminPublishedSiteRecord
import com.example.data.cloud.AdminSecretCloudConfig
import com.example.data.cloud.AdminSubscriptionConfigRecord
import com.example.data.cloud.AdminWebDashboardData
import com.example.data.cloud.AppUserCloudAccount
import com.example.data.cloud.BroadcastLinkUtils
import com.example.data.cloud.PcLinkStateSnapshot
import com.example.data.cloud.TempCodeUtils
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.CustomLinkItem
import com.example.data.local.SmartNoteEntity
import com.example.device.AssistantActionHost
import com.example.device.ControlCenterSnapshot
import com.example.device.DeviceHealthSnapshot
import com.example.device.LauncherAppShortcut
import com.example.device.MobileControlManager
import com.example.device.PendingActionConfirmation
import com.example.device.RingerProfile
import com.example.device.SmartSceneMode
import com.example.device.SmartSystemsManager
import com.example.device.SmartTimerState
import com.example.device.SmartUtilityEngine
import com.example.device.VideoEditorAutomationEngine
import com.example.permissions.PermissionManager
import com.example.service.BrstiAccessibilityService
import com.example.service.BrstiVoiceService
import com.example.service.CallGuardianCoordinator
import com.example.service.CallGuardianStatus
import com.example.service.ScreenShareService
import com.example.ui.state.AssistantMood
import com.example.ui.state.BrstiUiState
import com.example.ui.state.ConnectionStatus
import com.example.voice.CustomVoiceManager
import com.example.voice.OwnerVoiceVerifier
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

sealed interface BrstiNavigationEvent {
    data object OpenMediaVision : BrstiNavigationEvent
    data object OpenLiveVideoCall : BrstiNavigationEvent
    data object RequestScreenShare : BrstiNavigationEvent
    data object RequestMicPermission : BrstiNavigationEvent
    data class RequestPermissionHint(val permissionName: String) : BrstiNavigationEvent
    data object LaunchCameraCapture : BrstiNavigationEvent
    data object OpenOverlaySettings : BrstiNavigationEvent
    data object OpenAppSettings : BrstiNavigationEvent
    data object OpenPersonalSettings : BrstiNavigationEvent
    data object OpenChatStudio : BrstiNavigationEvent
    data object OpenSmartHub : BrstiNavigationEvent
    data object OpenControlCenter : BrstiNavigationEvent
    data object MoveToBackgroundForPaste : BrstiNavigationEvent
    data object OpenLicense : BrstiNavigationEvent
    data object OpenNotifications : BrstiNavigationEvent
}

class BrstiViewModel(application: Application) : AndroidViewModel(application), AssistantActionHost {

    private val container = (application as BrstiApplication).container
    private val liveManager = container.geminiLiveManager
    private val chatEngine = container.geminiChatEngine
    private val settingsRepo = container.settingsRepository
    private val memoryRepo = container.memoryRepository
    private val visionAnalyzer = container.geminiVisionAnalyzer
    private val actionExecutor = container.deviceActionExecutor
    private val adminCloudRepo = container.adminCloudRepository
    private val securityStore = container.userSecurityStore
    private val subscriptionClient = container.subscriptionCloudClient
    private val onlineToolsClient = container.onlineToolsClient

    private val _events = MutableSharedFlow<BrstiNavigationEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BrstiNavigationEvent> = _events.asSharedFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingActionConfirmation?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _permissions = MutableStateFlow(PermissionManager.captureSnapshot(application))
    private val _selectedBitmap = MutableStateFlow<Bitmap?>(null)
    private val _visionResult = MutableStateFlow<String?>(null)
    private val _isAnalyzingVision = MutableStateFlow(false)
    private val _visionError = MutableStateFlow<String?>(null)

    private val _isRecordingVoiceprint = MutableStateFlow(false)
    private val _voiceprintProgress = MutableStateFlow(0f)
    private val _voiceprintLevel = MutableStateFlow(0f)
    private val _voiceVerifyMessage = MutableStateFlow<String?>(null)
    private val _voiceChallengePhrase = MutableStateFlow(OwnerVoiceVerifier.pickChallengePhrase())
    private val _customVoiceMessage = MutableStateFlow<String?>(null)

    private val _savedDebugTokenUuid = MutableStateFlow(AppCheckTokenHelper.getSavedDebugUuid(application))
    private val _localSdkDebugUuid = MutableStateFlow(AppCheckTokenHelper.getActiveSdkDebugUuid(application))
    private val _isVerifyingAppCheckToken = MutableStateFlow(false)
    private val _appCheckStatusMessage = MutableStateFlow<String?>(null)

    private val _isSendingChat = MutableStateFlow(false)
    private val _chatWorkingLabel = MutableStateFlow<String?>(null)
    private val _chatErrorMessage = MutableStateFlow<String?>(null)
    private val _chatActionStatus = MutableStateFlow<String?>(null)
    private val _isOnline = MutableStateFlow(isNetworkAvailableNow(application))
    private val _isSyncingOffline = MutableStateFlow(false)
    private val offlineSyncMutex = Mutex()

    // Cloud Role, Admin Panel & Access Gate states
    private val _currentUserUid = MutableStateFlow(adminCloudRepo.getStableDeviceId())
    private val _currentUserDisplayName = MutableStateFlow("")
    private val _homeWeatherSummary = MutableStateFlow("29°C • Sunny")
    private val _unreadNotificationsCount = MutableStateFlow(
        com.example.service.BrstiNotificationListenerService.latestNotifications(12).size
    )
    private val _isRoleResolved = MutableStateFlow(true)
    private val _isAdmin = MutableStateFlow(false)
    private val _registeredUsers = MutableStateFlow<List<AppUserCloudAccount>>(emptyList())
    private val _isLoadingUsers = MutableStateFlow(false)
    private val _usersListError = MutableStateFlow<String?>(null)
    private val _bannedDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isDeviceBanned = MutableStateFlow(adminCloudRepo.isLocallyCachedDeviceBanned())
    private val _deviceBanActionMessage = MutableStateFlow<String?>(null)
    private val _accessConfig = MutableStateFlow(adminCloudRepo.loadCachedAccessConfig())
    private val _adminSecrets = MutableStateFlow<AdminSecretCloudConfig?>(null)
    private val _selfUserAccount = MutableStateFlow<AppUserCloudAccount?>(null)
    private val _localVerifiedTempHash = MutableStateFlow(adminCloudRepo.getLocallyVerifiedTempHash())
    private val _tempCodeMessage = MutableStateFlow<String?>(null)
    private val _isSavingAdminConfig = MutableStateFlow(false)
    private val _adminConfigMessage = MutableStateFlow<String?>(null)
    private val _isSavingBroadcast = MutableStateFlow(false)
    private val _broadcastStatusMessage = MutableStateFlow<String?>(null)

    // New Smart Systems Hub states
    private val _isLoadingBriefing = MutableStateFlow(false)
    private val _deviceHealth = MutableStateFlow(SmartUtilityEngine.captureDeviceHealth(application))
    private val _converterResultText = MutableStateFlow<String?>(null)
    private val _converterErrorText = MutableStateFlow<String?>(null)
    private val _isConverting = MutableStateFlow(false)
    private val _smartActionMessage = MutableStateFlow<String?>(null)

    // Modern Mobile Control Center & Video Editor Studio states
    private val _controlCenter = MutableStateFlow(MobileControlManager.captureSnapshot(application))
    private val _quickLauncherApps = MutableStateFlow(MobileControlManager.loadQuickApps(application))
    private val _installedVideoEditors = MutableStateFlow(VideoEditorAutomationEngine.findInstalledVideoEditors(application))
    private val _controlCenterMessage = MutableStateFlow<String?>(null)

    // Shared API Key, Connection Test, Auto-Ban, Inline Chat & Code Studio states
    private val _autoBannedDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isSavingApiKey = MutableStateFlow(false)
    private val _apiKeyStatusMessage = MutableStateFlow<String?>(null)
    private val _isTestingApiConnection = MutableStateFlow(false)
    private val _apiConnectionTestResult = MutableStateFlow<GeminiConnectionTestResult?>(null)
    private val _inlineReplyText = MutableStateFlow<String?>(null)
    private val _inlineReplyImageUri = MutableStateFlow<String?>(null)
    private val _isInlineSending = MutableStateFlow(false)
    private val _inlineError = MutableStateFlow<String?>(null)
    private val _inlineStatus = MutableStateFlow<String?>(null)
    private val _codeStudioHtml = MutableStateFlow("")
    private val _codeStudioExplanation = MutableStateFlow("")
    private val _isGeneratingCode = MutableStateFlow(false)
    private val _codeStudioStatus = MutableStateFlow<String?>(null)
    private val _codeStudioError = MutableStateFlow<String?>(null)
    private val _isCustomizingCharacter = MutableStateFlow(false)
    private val _characterCustomizeStatus = MutableStateFlow<String?>(null)
    private val _characterCustomizeError = MutableStateFlow<String?>(null)

    // Groq + ElevenLabs Voice Library & Live Admin Monitoring states
    private val _elevenLabsVoices = MutableStateFlow<List<ElevenLabsVoiceItem>>(emptyList())
    private val _isLoadingElevenLabsVoices = MutableStateFlow(false)
    private val _elevenLabsVoicesError = MutableStateFlow<String?>(null)
    private val _previewingElevenLabsVoiceId = MutableStateFlow<String?>(null)
    private val _isSavingGroqSettings = MutableStateFlow(false)
    private val _groqStatusMessage = MutableStateFlow<String?>(null)
    private val _isTestingGroq = MutableStateFlow(false)
    private val _groqTestResult = MutableStateFlow<ProviderConnectionTestResult?>(null)
    private val _isSavingElevenLabsSettings = MutableStateFlow(false)
    private val _elevenLabsStatusMessage = MutableStateFlow<String?>(null)
    private val _isTestingElevenLabs = MutableStateFlow(false)
    private val _elevenLabsTestResult = MutableStateFlow<ProviderConnectionTestResult?>(null)
    private val _isSavingVoiceSelection = MutableStateFlow(false)
    private val _voiceSelectionStatusMessage = MutableStateFlow<String?>(null)
    private val _isSavingProxyUrl = MutableStateFlow(false)
    private val _proxyUrlStatusMessage = MutableStateFlow<String?>(null)
    private val _isRefreshingMonitoring = MutableStateFlow(false)

    // Multi-conversation chat, Hidden Admin Panel & PC <-> Phone Relay states
    private val _activeChatSessionId = MutableStateFlow("default")
    private val _showAdminUnlockDialog = MutableStateFlow(false)
    private val _isVerifyingAdminPasscode = MutableStateFlow(false)
    private val _adminUnlockError = MutableStateFlow<String?>(null)
    private val _adminToken = MutableStateFlow("")
    private val _adminWebDashboard = MutableStateFlow<AdminWebDashboardData?>(null)
    private val _adminWebAiSettings = MutableStateFlow<AdminAiSettingsRecord?>(null)
    private val _isLoadingAdminWeb = MutableStateFlow(false)
    private val _adminWebStatusMessage = MutableStateFlow<String?>(null)
    private val _generatedLicenseKeys = MutableStateFlow<List<String>>(emptyList())
    private val _pcLinkState = MutableStateFlow<PcLinkStateSnapshot?>(null)
    private val _isPcLinkBusy = MutableStateFlow(false)
    private val _pcLinkMessage = MutableStateFlow<String?>(null)
    private val _showQuotaExpiredDialog = MutableStateFlow(false)
    private val _quotaExpiredMessage = MutableStateFlow<String?>(null)
    private val _publishedWebsites = MutableStateFlow<List<AdminPublishedSiteRecord>>(emptyList())
    private val _isPublishingWebsite = MutableStateFlow(false)
    private val _publishedWebsiteResult = MutableStateFlow<AdminPublishedSiteRecord?>(null)
    private val _websitePublishMessage = MutableStateFlow<String?>(null)

    private var accessObserverJob: Job? = null
    private var selfObserverJob: Job? = null
    private var adminDirectoryJob: Job? = null
    private var adminSecretsJob: Job? = null
    private var adminTelemetryJob: Job? = null
    private var telemetrySyncJob: Job? = null
    private var policySyncJob: Job? = null
    private var deviceBanObserverJob: Job? = null
    private var bannedDevicesJob: Job? = null
    private var bannedRecordsJob: Job? = null
    private var voicePreviewJob: Job? = null
    private var usageTickerJob: Job? = null
    private var hasAutoStartedThisLaunch = false
    private var userManuallyMutedThisSession = false
    private var registeredNetworkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        actionExecutor.actionHost = this
        SharedGeminiRuntime.init(application)
        val savedLocalKey = securityStore.getGeminiApiKey()
        if (savedLocalKey.isNotBlank()) {
            SharedGeminiRuntime.updateConfig(application, enabled = true, apiKey = savedLocalKey)
        }
        GroqElevenLabsRuntime.initPrefs(application)
        val initialAccess = _accessConfig.value
        GroqElevenLabsRuntime.updateGlobalNonSecretConfig(
            groqEnabled = initialAccess.groqEnabled,
            groqModel = initialAccess.selectedGroqModel,
            elevenLabsEnabled = initialAccess.elevenLabsEnabled,
            voiceId = initialAccess.selectedElevenLabsVoiceId,
            voiceName = initialAccess.selectedElevenLabsVoiceName,
            voicePreviewUrl = initialAccess.selectedElevenLabsVoicePreviewUrl,
            voiceLanguage = initialAccess.selectedVoiceLanguage,
            proxyUrl = initialAccess.aiBackendProxyUrl
        )
        GroqElevenLabsRuntime.setAdminTelemetrySyncCallback { snap ->
            if (!_isAdmin.value) return@setAdminTelemetrySyncCallback
            telemetrySyncJob?.cancel()
            telemetrySyncJob = viewModelScope.launch {
                delay(1500L)
                if (_isAdmin.value) {
                    adminCloudRepo.saveAdminTelemetrySnapshot(snap)
                }
            }
        }
        container.isAppCheckVerified.value = AppCheckTokenHelper.isAppCheckReadyForVoice(application)
        registerNetworkMonitor(application)
        viewModelScope.launch {
            val savedQuick = settingsRepo.getSnapshot().latestQuickText
            if (savedQuick.isNotBlank() && container.latestQuickText.value.isBlank()) {
                container.latestQuickText.value = savedQuick
            }
        }
        viewModelScope.launch {
            liveManager.abuseEvents.collect { reason ->
                triggerAutoAbuseBan(reason)
            }
        }
        viewModelScope.launch {
            liveManager.inputTranscript.collect { spokenText ->
                if (!_isAdmin.value && spokenText.isNotBlank()) {
                    AbuseDetector.detectAbuseReason(spokenText)?.let { reason ->
                        triggerAutoAbuseBan(reason)
                    }
                }
            }
        }
        startCloudSessionAndObservers()
        viewModelScope.launch {
            memoryRepo.ensureDefaultChatSession()
        }
        viewModelScope.launch {
            subscriptionClient.latestBroadcast.collectLatest { snap ->
                if (snap != null) {
                    _accessConfig.value = _accessConfig.value.copy(
                        serverShutdownEnabled = snap.serverShutdownEnabled,
                        updatePopupEnabled = snap.updatePopupEnabled,
                        broadcastPopupTitle = snap.broadcastPopupTitle.ifBlank { _accessConfig.value.broadcastPopupTitle },
                        broadcastPopupMessage = snap.broadcastPopupMessage,
                        updateDownloadUrl = snap.updateDownloadUrl
                    )
                }
            }
        }
        viewModelScope.launch {
            onlineToolsClient.fetchWeather("Dhaka").onSuccess { w ->
                _homeWeatherSummary.value = "${w.temperatureCelsius.toInt()}°C • ${w.conditionSummary}"
            }
        }
        viewModelScope.launch {
            com.example.service.BrstiNotificationListenerService.recentNotifications.collect { list ->
                _unreadNotificationsCount.value = list.size
            }
        }
        if (_isOnline.value) {
            syncPendingOfflineMessages()
        }
    }

    override fun onCleared() {
        super.onCleared()
        registeredNetworkCallback?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        registeredNetworkCallback = null
    }

    private fun isNetworkAvailableNow(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun registerNetworkMonitor(app: Application) {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isOnline.value = true
                syncPendingOfflineMessages()
            }

            override fun onLost(network: Network) {
                _isOnline.value = isNetworkAvailableNow(app)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val wasOffline = !_isOnline.value
                _isOnline.value = online
                if (online && wasOffline) {
                    syncPendingOfflineMessages()
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            registeredNetworkCallback = callback
        }
    }

    private fun startCloudSessionAndObservers() {
        val stableDeviceId = adminCloudRepo.getStableDeviceId()
        val authUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        val effectiveUid = authUid.ifBlank { stableDeviceId }
        _currentUserUid.value = effectiveUid
        viewModelScope.launch {
            val snap = settingsRepo.getSnapshot()
            _currentUserDisplayName.value = snap.ownerName
            settingsRepo.setActiveUserUid(effectiveUid)
        }

        accessObserverJob?.cancel()
        accessObserverJob = viewModelScope.launch {
            adminCloudRepo.observeAccessConfig().collectLatest { cfg ->
                _accessConfig.value = cfg
                val wasActive = SharedGeminiRuntime.isActive()
                val wasGroqOrElevenActive = GroqElevenLabsRuntime.isVoiceOrChatActive()
                val previousModel = SharedGeminiRuntime.getSelectedModel()
                val localUserKey = securityStore.getGeminiApiKey()
                val mergedKey = localUserKey.ifBlank { cfg.sharedGeminiApiKey }
                val mergedEnabled = localUserKey.isNotBlank() || cfg.sharedGeminiKeyEnabled
                SharedGeminiRuntime.updateConfig(
                    context = getApplication(),
                    enabled = mergedEnabled,
                    apiKey = mergedKey,
                    modelName = cfg.selectedGeminiModel,
                    rpmLimit = cfg.rateLimitRpm,
                    dailyQuota = cfg.dailyQuotaLimit
                )
                GroqElevenLabsRuntime.updateGlobalNonSecretConfig(
                    groqEnabled = cfg.groqEnabled,
                    groqModel = cfg.selectedGroqModel,
                    elevenLabsEnabled = cfg.elevenLabsEnabled,
                    voiceId = cfg.selectedElevenLabsVoiceId,
                    voiceName = cfg.selectedElevenLabsVoiceName,
                    voicePreviewUrl = cfg.selectedElevenLabsVoicePreviewUrl,
                    voiceLanguage = cfg.selectedVoiceLanguage,
                    proxyUrl = cfg.aiBackendProxyUrl
                )
                if (SharedGeminiRuntime.getSelectedModel() != previousModel) {
                    chatEngine.resetModelCache()
                }
                if ((SharedGeminiRuntime.isActive() && !wasActive) ||
                    (GroqElevenLabsRuntime.isVoiceOrChatActive() && !wasGroqOrElevenActive)
                ) {
                    container.isAppCheckVerified.value = true
                    chatEngine.resetModelCache()
                    liveManager.onAppCheckTokenVerified()
                }
            }
        }

        policySyncJob?.cancel()
        policySyncJob = viewModelScope.launch {
            combine(
                _accessConfig,
                settingsRepo.settingsFlow,
                _isAdmin,
                _isRoleResolved
            ) { cfg, settings, isAdmin, roleResolved ->
                arrayOf<Any>(cfg, settings, isAdmin, roleResolved)
            }.collectLatest { arr ->
                val cfg = arr[0] as AccessControlCloudConfig
                val settings = arr[1] as com.example.data.local.BrstiSettings
                val isAdmin = arr[2] as Boolean
                val roleResolved = arr[3] as Boolean

                CallGuardianCoordinator.syncPolicy(
                    config = cfg,
                    owner = settings.ownerName,
                    activePitch = settings.effectiveVoicePitch(),
                    activeSpeed = settings.effectiveVoiceSpeed()
                )

                if (!isAdmin && (cfg.serverShutdownEnabled || _isDeviceBanned.value)) {
                    stopAllAssistantServicesForRestriction()
                }

                if (settings.globalVoiceVerifyEnabled != cfg.globalVoiceVerifyEnabled) {
                    settingsRepo.setGlobalVoiceVerifyEnabled(cfg.globalVoiceVerifyEnabled)
                }

                if (roleResolved || cfg.adminName.isNotBlank() || cfg.adminEmail.isNotBlank() ||
                    cfg.creatorName.isNotBlank() || cfg.creatorBio.isNotBlank()
                ) {
                    val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    val devModel = listOf(android.os.Build.MANUFACTURER.orEmpty(), android.os.Build.MODEL.orEmpty())
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                        .joinToString(" ")
                    val resolvedAdminName = cfg.adminName.ifBlank {
                        if (isAdmin) user?.displayName?.trim().orEmpty().ifBlank { settings.ownerName }
                        else settings.cachedAdminName.ifBlank { settings.ownerName }
                    }
                    val resolvedAdminEmail = cfg.adminEmail.ifBlank {
                        if (isAdmin) user?.email?.trim().orEmpty() else settings.cachedAdminEmail
                    }
                    val resolvedAdminDevice = cfg.adminDevice.ifBlank {
                        if (isAdmin) devModel else settings.cachedAdminDevice
                    }
                    val resolvedAdminBio = cfg.adminBio.ifBlank { settings.cachedAdminBio }
                    val resolvedCreatorName = cfg.creatorName.ifBlank { resolvedAdminName }
                    val resolvedCreatorBio = cfg.creatorBio.ifBlank { resolvedAdminBio }

                    if (settings.cachedAdminName != resolvedAdminName ||
                        settings.cachedAdminEmail != resolvedAdminEmail ||
                        settings.cachedAdminDevice != resolvedAdminDevice ||
                        settings.cachedAdminBio != resolvedAdminBio ||
                        settings.cachedCreatorName != resolvedCreatorName ||
                        settings.cachedCreatorBio != resolvedCreatorBio ||
                        settings.currentSpeakerIsAdmin != isAdmin
                    ) {
                        settingsRepo.updateAdminIdentitySnapshot(
                            adminName = resolvedAdminName,
                            adminEmail = resolvedAdminEmail,
                            adminDevice = resolvedAdminDevice,
                            adminBio = resolvedAdminBio,
                            isCurrentSpeakerAdmin = isAdmin,
                            creatorName = resolvedCreatorName,
                            creatorBio = resolvedCreatorBio
                        )
                        chatEngine.resetModelCache()
                        val freshSettings = settingsRepo.getSnapshot()
                        liveManager.updateSettingsSnapshot(freshSettings, memoryRepo.getMemoriesSnapshot())
                    }
                }
            }
        }

        selfObserverJob?.cancel()
        deviceBanObserverJob?.cancel()
        if (authUid.isBlank()) {
            _isRoleResolved.value = true
            _isAdmin.value = false
            _isDeviceBanned.value = adminCloudRepo.isLocallyCachedDeviceBanned()
            startAdminObserversIfAuthorized(false)
            return
        }

        selfObserverJob = viewModelScope.launch {
            adminCloudRepo.observeSelfUser(authUid).collectLatest { acc ->
                _selfUserAccount.value = acc
            }
        }

        if (!adminCloudRepo.isCachedAdminRole()) {
            deviceBanObserverJob = viewModelScope.launch {
                adminCloudRepo.observeCurrentDeviceBan(false, authUid).collectLatest { banned ->
                    if (!_isAdmin.value) {
                        _isDeviceBanned.value = banned
                        if (banned || _accessConfig.value.serverShutdownEnabled) {
                            stopAllAssistantServicesForRestriction()
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            val localSnap = settingsRepo.getSnapshot()
            val bootRes = adminCloudRepo.syncSessionAndResolveRole(
                localProfile = localSnap.ownerVoiceProfile,
                localVoiceVerifyEnabled = localSnap.ownerVoiceVerifyEnabled
            )
            bootRes.fold(
                onSuccess = { boot ->
                    _isRoleResolved.value = boot.roleResolved
                    _isAdmin.value = boot.isAdmin
                    _isDeviceBanned.value = if (boot.isAdmin) false else boot.isDeviceBanned
                    if (!boot.isAdmin && (boot.isDeviceBanned || _accessConfig.value.serverShutdownEnabled)) {
                        stopAllAssistantServicesForRestriction()
                    }
                    if (boot.isAdmin) {
                        deviceBanObserverJob?.cancel()
                        val restored = boot.restoredOwnerProfile
                        if (restored != null && restored.isEnrolled) {
                            settingsRepo.saveOwnerVoiceProfile(restored, targetUid = authUid)
                            settingsRepo.setOwnerVoiceVerifyEnabled(boot.ownerVoiceVerifyEnabled)
                        } else if (localSnap.ownerVoiceProfile?.isEnrolled == true) {
                            adminCloudRepo.syncAdminVoiceprintToCloud(
                                profile = localSnap.ownerVoiceProfile!!,
                                verifyEnabled = localSnap.ownerVoiceVerifyEnabled
                            )
                        }
                    } else if (deviceBanObserverJob == null) {
                        deviceBanObserverJob = viewModelScope.launch {
                            adminCloudRepo.observeCurrentDeviceBan(false, authUid).collectLatest { banned ->
                                _isDeviceBanned.value = banned
                                if (banned || _accessConfig.value.serverShutdownEnabled) {
                                    stopAllAssistantServicesForRestriction()
                                }
                            }
                        }
                    }
                    startAdminObserversIfAuthorized(boot.isAdmin)
                },
                onFailure = {
                    val wasAdmin = adminCloudRepo.isCachedAdminRole()
                    _isRoleResolved.value = true
                    _isAdmin.value = wasAdmin
                }
            )
        }
    }

    private fun startAdminObserversIfAuthorized(isAdmin: Boolean) {
        adminDirectoryJob?.cancel()
        adminSecretsJob?.cancel()
        adminTelemetryJob?.cancel()
        bannedDevicesJob?.cancel()
        bannedRecordsJob?.cancel()
        if (!isAdmin) {
            _registeredUsers.value = emptyList()
            _bannedDeviceIds.value = emptySet()
            _autoBannedDeviceIds.value = emptySet()
            _isLoadingUsers.value = false
            _usersListError.value = null
            _adminSecrets.value = null
            _elevenLabsVoices.value = emptyList()
            _groqTestResult.value = null
            _elevenLabsTestResult.value = null
            GroqElevenLabsRuntime.clearAllAdminSecrets()
            return
        }
        _isLoadingUsers.value = true
        _usersListError.value = null
        adminDirectoryJob = viewModelScope.launch {
            adminCloudRepo.observeRegisteredUsers(true).collectLatest { update ->
                _isLoadingUsers.value = false
                if (update.errorMessage != null) {
                    _usersListError.value = update.errorMessage
                } else {
                    _usersListError.value = null
                    _registeredUsers.value = update.users
                }
            }
        }
        adminSecretsJob = viewModelScope.launch {
            adminCloudRepo.observeAdminSecrets(true).collectLatest { secrets ->
                _adminSecrets.value = secrets
                GroqElevenLabsRuntime.updateAdminSecrets(
                    isAdmin = _isAdmin.value,
                    groqKey = secrets?.groqApiKey.orEmpty(),
                    elevenLabsKey = secrets?.elevenLabsApiKey.orEmpty()
                )
            }
        }
        adminTelemetryJob = viewModelScope.launch {
            adminCloudRepo.observeAdminTelemetry(true).collectLatest { cloudSnap ->
                if (cloudSnap != null) {
                    GroqElevenLabsRuntime.mergeCloudTelemetrySnapshot(
                        dayKey = cloudSnap.dayKey,
                        monthKey = cloudSnap.monthKey,
                        groqDailyReq = cloudSnap.groqDailyRequests,
                        groqDailyTok = cloudSnap.groqDailyTokens,
                        groqMonthlyReq = cloudSnap.groqMonthlyRequests,
                        groqMonthlyTok = cloudSnap.groqMonthlyTokens,
                        elDailyChars = cloudSnap.elevenLabsDailyChars,
                        elMonthlyChars = cloudSnap.elevenLabsMonthlyChars
                    )
                }
            }
        }
        bannedDevicesJob = viewModelScope.launch {
            adminCloudRepo.observeBannedDevices(true).collectLatest { ids ->
                _bannedDeviceIds.value = ids
            }
        }
        bannedRecordsJob = viewModelScope.launch {
            adminCloudRepo.observeBannedDeviceRecords(true).collectLatest { records ->
                _autoBannedDeviceIds.value = records.filterValues { it.autoAbuseBan }.keys
            }
        }
    }

    fun refreshRegisteredUsers() {
        if (!_isAdmin.value) return
        if (_adminToken.value.isNotBlank()) {
            refreshAdminWebDashboard()
            return
        }
        viewModelScope.launch {
            _isLoadingUsers.value = true
            _usersListError.value = null
            adminCloudRepo.fetchRegisteredUsersOnce(true).fold(
                onSuccess = { users ->
                    _registeredUsers.value = users
                    _usersListError.value = null
                },
                onFailure = { err ->
                    _usersListError.value = err.localizedMessage ?: "ইউজার লিস্ট লোড করা যায়নি।"
                }
            )
            _isLoadingUsers.value = false
        }
    }

    private data class CoreLiveSlice(
        val mood: AssistantMood,
        val status: ConnectionStatus,
        val isMic: Boolean,
        val isStandby: Boolean,
        val isScreenSharing: Boolean,
        val userLevel: Float,
        val assistantLevel: Float,
        val standbyLevel: Float
    )

    private data class VoiceVerifySlice(
        val isRecording: Boolean,
        val progress: Float,
        val level: Float,
        val message: String?,
        val challengePhrase: String,
        val customVoiceMsg: String?,
        val serviceNotice: String?
    )

    private data class AppCheckAndChatSlice(
        val savedUuid: String,
        val localUuid: String,
        val isVerified: Boolean,
        val isVerifying: Boolean,
        val statusMsg: String?,
        val chatMessages: List<ChatMessageEntity>,
        val isSendingChat: Boolean,
        val chatWorkingLabel: String?,
        val chatError: String?,
        val chatActionStatus: String?,
        val latestQuickText: String,
        val isOnline: Boolean,
        val pendingSyncCount: Int,
        val isSyncingOffline: Boolean
    )

    private data class CloudAndGuardianSlice(
        val uid: String,
        val displayName: String,
        val isRoleResolved: Boolean,
        val isAdmin: Boolean,
        val registeredUsers: List<AppUserCloudAccount>,
        val isLoadingUsers: Boolean,
        val usersListError: String?,
        val bannedDeviceIds: Set<String>,
        val isDeviceBanned: Boolean,
        val deviceBanActionMessage: String?,
        val accessConfig: AccessControlCloudConfig,
        val adminSecrets: AdminSecretCloudConfig?,
        val selfAccount: AppUserCloudAccount?,
        val localVerifiedTempHash: String,
        val tempCodeMessage: String?,
        val isSavingAdminConfig: Boolean,
        val adminConfigMessage: String?,
        val isSavingBroadcast: Boolean,
        val broadcastStatusMessage: String?,
        val callGuardianStatus: CallGuardianStatus
    )

    private data class SmartSystemsSlice(
        val smartNotes: List<SmartNoteEntity>,
        val timerState: SmartTimerState,
        val activeScene: SmartSceneMode,
        val briefingText: String?,
        val isLoadingBriefing: Boolean,
        val deviceHealth: DeviceHealthSnapshot,
        val converterResult: String?,
        val converterError: String?,
        val isConverting: Boolean,
        val smartActionMessage: String?
    )

    private data class ControlCenterSlice(
        val snapshot: ControlCenterSnapshot,
        val quickApps: List<LauncherAppShortcut>,
        val videoEditors: List<LauncherAppShortcut>,
        val message: String?
    )

    private data class StudioAndKeySlice(
        val autoBannedDeviceIds: Set<String>,
        val isSavingApiKey: Boolean,
        val apiKeyStatusMessage: String?,
        val apiTelemetry: GeminiApiTelemetry,
        val isTestingApiConnection: Boolean,
        val apiConnectionTestResult: GeminiConnectionTestResult?,
        val inlineReplyText: String?,
        val inlineReplyImageUri: String?,
        val isInlineSending: Boolean,
        val inlineError: String?,
        val inlineStatus: String?,
        val codeStudioHtml: String,
        val codeStudioExplanation: String,
        val isGeneratingCode: Boolean,
        val codeStudioStatus: String?,
        val codeStudioError: String?,
        val isCustomizingCharacter: Boolean,
        val characterCustomizeStatus: String?,
        val characterCustomizeError: String?
    )

    private data class GroqElevenSlice(
        val voices: List<ElevenLabsVoiceItem>,
        val isLoadingVoices: Boolean,
        val voicesError: String?,
        val previewingVoiceId: String?,
        val isSavingGroq: Boolean,
        val groqStatusMessage: String?,
        val isTestingGroq: Boolean,
        val groqTestResult: ProviderConnectionTestResult?,
        val isSavingElevenLabs: Boolean,
        val elevenLabsStatusMessage: String?,
        val isTestingElevenLabs: Boolean,
        val elevenLabsTestResult: ProviderConnectionTestResult?,
        val isSavingVoiceSelection: Boolean,
        val voiceSelectionStatusMessage: String?,
        val isSavingProxyUrl: Boolean,
        val proxyUrlStatusMessage: String?,
        val isRefreshingMonitoring: Boolean,
        val monitoring: LiveAiMonitoringSnapshot
    )

    private val coreLiveFlow = combine<Any?, CoreLiveSlice>(
        liveManager.mood,
        liveManager.connectionStatus,
        container.isMicActive,
        container.isWakeStandbyActive,
        container.isScreenSharing,
        liveManager.userAudioLevel,
        liveManager.assistantAudioLevel,
        container.standbyEnergyLevel
    ) { values ->
        CoreLiveSlice(
            mood = values[0] as AssistantMood,
            status = values[1] as ConnectionStatus,
            isMic = values[2] as Boolean,
            isStandby = values[3] as Boolean,
            isScreenSharing = values[4] as Boolean,
            userLevel = values[5] as Float,
            assistantLevel = values[6] as Float,
            standbyLevel = values[7] as Float
        )
    }

    private val transcriptAndMetaFlow = combine<Any?, Array<Any?>>(
        liveManager.emotionTone,
        liveManager.inputTranscript,
        liveManager.outputTranscript,
        liveManager.activeToolLabel,
        liveManager.errorMessage
    ) { values -> values }

    private val localDataFlow = combine(
        _pendingConfirmation,
        _statusBanner,
        settingsRepo.settingsFlow,
        _permissions,
        memoryRepo.memories,
        memoryRepo.reminders,
        securityStore.fullState,
        _homeWeatherSummary,
        _unreadNotificationsCount
    ) { values -> values }

    private val visionFlow = combine(
        _selectedBitmap,
        _visionResult,
        _isAnalyzingVision,
        _visionError
    ) { bitmap, result, analyzing, err ->
        arrayOf<Any?>(bitmap, result, analyzing, err)
    }

    private val voiceVerifyFlow = combine<Any?, VoiceVerifySlice>(
        _isRecordingVoiceprint,
        _voiceprintProgress,
        _voiceprintLevel,
        _voiceVerifyMessage,
        _voiceChallengePhrase,
        _customVoiceMessage,
        container.voiceVerificationNotice
    ) { values ->
        VoiceVerifySlice(
            isRecording = values[0] as Boolean,
            progress = values[1] as Float,
            level = values[2] as Float,
            message = values[3] as String?,
            challengePhrase = values[4] as String,
            customVoiceMsg = values[5] as String?,
            serviceNotice = values[6] as String?
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeChatMessagesFlow = _activeChatSessionId.flatMapLatest { sessionId ->
        memoryRepo.observeChatMessagesForSession(sessionId)
    }

    @Suppress("UNCHECKED_CAST")
    private val appCheckAndChatFlow = combine(
        combine(
            _savedDebugTokenUuid,
            _localSdkDebugUuid,
            container.isAppCheckVerified,
            _isVerifyingAppCheckToken,
            _appCheckStatusMessage,
            activeChatMessagesFlow,
            _isSendingChat
        ) { arr -> arr },
        combine<Any?, Array<Any?>>(
            _chatWorkingLabel,
            _chatErrorMessage,
            _chatActionStatus,
            container.latestQuickText,
            _isOnline,
            memoryRepo.pendingChatCount,
            _isSyncingOffline
        ) { arr -> arr }
    ) { a, b ->
        AppCheckAndChatSlice(
            savedUuid = a[0] as String,
            localUuid = a[1] as String,
            isVerified = a[2] as Boolean,
            isVerifying = a[3] as Boolean,
            statusMsg = a[4] as String?,
            chatMessages = a[5] as List<ChatMessageEntity>,
            isSendingChat = a[6] as Boolean,
            chatWorkingLabel = b[0] as String?,
            chatError = b[1] as String?,
            chatActionStatus = b[2] as String?,
            latestQuickText = b[3] as String,
            isOnline = b[4] as Boolean,
            pendingSyncCount = b[5] as Int,
            isSyncingOffline = b[6] as Boolean
        )
    }

    @Suppress("UNCHECKED_CAST")
    private val cloudAndGuardianFlow = combine(
        combine(
            _currentUserUid,
            _currentUserDisplayName,
            _isRoleResolved,
            _isAdmin,
            _registeredUsers,
            _isLoadingUsers,
            _usersListError,
            _bannedDeviceIds,
            _isDeviceBanned,
            _deviceBanActionMessage
        ) { arr -> arr },
        combine(
            _accessConfig,
            _adminSecrets,
            _selfUserAccount,
            _localVerifiedTempHash,
            _tempCodeMessage,
            _isSavingAdminConfig,
            _adminConfigMessage,
            _isSavingBroadcast,
            _broadcastStatusMessage,
            CallGuardianCoordinator.status
        ) { arr -> arr }
    ) { partA, partB ->
        CloudAndGuardianSlice(
            uid = partA[0] as String,
            displayName = partA[1] as String,
            isRoleResolved = partA[2] as Boolean,
            isAdmin = partA[3] as Boolean,
            registeredUsers = partA[4] as List<AppUserCloudAccount>,
            isLoadingUsers = partA[5] as Boolean,
            usersListError = partA[6] as String?,
            bannedDeviceIds = partA[7] as Set<String>,
            isDeviceBanned = partA[8] as Boolean,
            deviceBanActionMessage = partA[9] as String?,
            accessConfig = partB[0] as AccessControlCloudConfig,
            adminSecrets = partB[1] as AdminSecretCloudConfig?,
            selfAccount = partB[2] as AppUserCloudAccount?,
            localVerifiedTempHash = partB[3] as String,
            tempCodeMessage = partB[4] as String?,
            isSavingAdminConfig = partB[5] as Boolean,
            adminConfigMessage = partB[6] as String?,
            isSavingBroadcast = partB[7] as Boolean,
            broadcastStatusMessage = partB[8] as String?,
            callGuardianStatus = partB[9] as CallGuardianStatus
        )
    }

    @Suppress("UNCHECKED_CAST")
    private val smartSystemsFlow = combine(
        memoryRepo.smartNotes,
        SmartSystemsManager.timerState,
        SmartSystemsManager.activeScene,
        SmartSystemsManager.lastBriefing,
        _isLoadingBriefing,
        _deviceHealth,
        _converterResultText,
        _converterErrorText,
        _isConverting,
        _smartActionMessage
    ) { values ->
        SmartSystemsSlice(
            smartNotes = values[0] as List<SmartNoteEntity>,
            timerState = values[1] as SmartTimerState,
            activeScene = values[2] as SmartSceneMode,
            briefingText = values[3] as String?,
            isLoadingBriefing = values[4] as Boolean,
            deviceHealth = values[5] as DeviceHealthSnapshot,
            converterResult = values[6] as String?,
            converterError = values[7] as String?,
            isConverting = values[8] as Boolean,
            smartActionMessage = values[9] as String?
        )
    }

    private val controlCenterFlow = combine(
        _controlCenter,
        _quickLauncherApps,
        _installedVideoEditors,
        _controlCenterMessage
    ) { snap, apps, editors, msg ->
        ControlCenterSlice(snapshot = snap, quickApps = apps, videoEditors = editors, message = msg)
    }

    @Suppress("UNCHECKED_CAST")
    private val studioAndKeyFlow = combine(
        combine(
            _autoBannedDeviceIds,
            _isSavingApiKey,
            _apiKeyStatusMessage,
            SharedGeminiRuntime.telemetry,
            _isTestingApiConnection,
            _apiConnectionTestResult,
            _inlineReplyText,
            _inlineReplyImageUri,
            _isInlineSending,
            _inlineError
        ) { arr -> arr },
        combine<Any?, Array<Any?>>(
            _inlineStatus,
            _codeStudioHtml,
            _codeStudioExplanation,
            _isGeneratingCode,
            _codeStudioStatus,
            _codeStudioError
        ) { arr -> arr },
        combine<Any?, Array<Any?>>(
            _isCustomizingCharacter,
            _characterCustomizeStatus,
            _characterCustomizeError
        ) { arr -> arr }
    ) { a, b, c ->
        StudioAndKeySlice(
            autoBannedDeviceIds = a[0] as Set<String>,
            isSavingApiKey = a[1] as Boolean,
            apiKeyStatusMessage = a[2] as String?,
            apiTelemetry = a[3] as GeminiApiTelemetry,
            isTestingApiConnection = a[4] as Boolean,
            apiConnectionTestResult = a[5] as GeminiConnectionTestResult?,
            inlineReplyText = a[6] as String?,
            inlineReplyImageUri = a[7] as String?,
            isInlineSending = a[8] as Boolean,
            inlineError = a[9] as String?,
            inlineStatus = b[0] as String?,
            codeStudioHtml = b[1] as String,
            codeStudioExplanation = b[2] as String,
            isGeneratingCode = b[3] as Boolean,
            codeStudioStatus = b[4] as String?,
            codeStudioError = b[5] as String?,
            isCustomizingCharacter = c[0] as Boolean,
            characterCustomizeStatus = c[1] as String?,
            characterCustomizeError = c[2] as String?
        )
    }

    @Suppress("UNCHECKED_CAST")
    private val groqElevenFlow = combine(
        combine(
            _elevenLabsVoices,
            _isLoadingElevenLabsVoices,
            _elevenLabsVoicesError,
            _previewingElevenLabsVoiceId,
            _isSavingGroqSettings,
            _groqStatusMessage,
            _isTestingGroq,
            _groqTestResult,
            _isSavingElevenLabsSettings
        ) { arr -> arr },
        combine(
            _elevenLabsStatusMessage,
            _isTestingElevenLabs,
            _elevenLabsTestResult,
            _isSavingVoiceSelection,
            _voiceSelectionStatusMessage,
            _isSavingProxyUrl,
            _proxyUrlStatusMessage,
            _isRefreshingMonitoring,
            GroqElevenLabsRuntime.monitoring
        ) { arr -> arr }
    ) { a, b ->
        GroqElevenSlice(
            voices = a[0] as List<ElevenLabsVoiceItem>,
            isLoadingVoices = a[1] as Boolean,
            voicesError = a[2] as String?,
            previewingVoiceId = a[3] as String?,
            isSavingGroq = a[4] as Boolean,
            groqStatusMessage = a[5] as String?,
            isTestingGroq = a[6] as Boolean,
            groqTestResult = a[7] as ProviderConnectionTestResult?,
            isSavingElevenLabs = a[8] as Boolean,
            elevenLabsStatusMessage = b[0] as String?,
            isTestingElevenLabs = b[1] as Boolean,
            elevenLabsTestResult = b[2] as ProviderConnectionTestResult?,
            isSavingVoiceSelection = b[3] as Boolean,
            voiceSelectionStatusMessage = b[4] as String?,
            isSavingProxyUrl = b[5] as Boolean,
            proxyUrlStatusMessage = b[6] as String?,
            isRefreshingMonitoring = b[7] as Boolean,
            monitoring = b[8] as LiveAiMonitoringSnapshot
        )
    }

    private data class WebsiteHostingSlice(
        val publishedWebsites: List<AdminPublishedSiteRecord>,
        val isPublishingWebsite: Boolean,
        val publishedWebsiteResult: AdminPublishedSiteRecord?,
        val websitePublishMessage: String?
    )

    private val websiteHostingSliceFlow = combine(
        _publishedWebsites,
        _isPublishingWebsite,
        _publishedWebsiteResult,
        _websitePublishMessage
    ) { sites, isPub, result, msg ->
        WebsiteHostingSlice(
            publishedWebsites = sites,
            isPublishingWebsite = isPub,
            publishedWebsiteResult = result,
            websitePublishMessage = msg
        )
    }

    private data class HiddenAdminAndPcSlice(
        val chatSessions: List<ChatSessionEntity>,
        val activeChatSessionId: String,
        val showAdminUnlockDialog: Boolean,
        val isVerifyingAdminPasscode: Boolean,
        val adminUnlockError: String?,
        val adminToken: String,
        val adminWebDashboard: AdminWebDashboardData?,
        val adminWebAiSettings: AdminAiSettingsRecord?,
        val isLoadingAdminWeb: Boolean,
        val adminWebStatusMessage: String?,
        val generatedLicenseKeys: List<String>,
        val pcLinkState: PcLinkStateSnapshot?,
        val isPcLinkBusy: Boolean,
        val pcLinkMessage: String?,
        val showQuotaExpiredDialog: Boolean,
        val quotaExpiredMessage: String?,
        val websiteHosting: WebsiteHostingSlice
    )

    private val quotaExpiredPairFlow = combine(
        _showQuotaExpiredDialog,
        _quotaExpiredMessage
    ) { show, msg -> show to msg }

    @Suppress("UNCHECKED_CAST")
    private val hiddenAdminAndPcFlow = combine(
        combine(
            memoryRepo.chatSessions,
            _activeChatSessionId,
            _showAdminUnlockDialog,
            _isVerifyingAdminPasscode,
            _adminUnlockError,
            _adminToken,
            _adminWebDashboard,
            websiteHostingSliceFlow
        ) { arr -> arr },
        combine(
            _adminWebAiSettings,
            _isLoadingAdminWeb,
            _adminWebStatusMessage,
            _generatedLicenseKeys,
            _pcLinkState,
            _isPcLinkBusy,
            _pcLinkMessage,
            quotaExpiredPairFlow
        ) { arr -> arr }
    ) { a, b ->
        val quotaPair = b[7] as Pair<Boolean, String?>
        HiddenAdminAndPcSlice(
            chatSessions = a[0] as List<ChatSessionEntity>,
            activeChatSessionId = a[1] as String,
            showAdminUnlockDialog = a[2] as Boolean,
            isVerifyingAdminPasscode = a[3] as Boolean,
            adminUnlockError = a[4] as String?,
            adminToken = a[5] as String,
            adminWebDashboard = a[6] as AdminWebDashboardData?,
            adminWebAiSettings = b[0] as AdminAiSettingsRecord?,
            isLoadingAdminWeb = b[1] as Boolean,
            adminWebStatusMessage = b[2] as String?,
            generatedLicenseKeys = b[3] as List<String>,
            pcLinkState = b[4] as PcLinkStateSnapshot?,
            isPcLinkBusy = b[5] as Boolean,
            pcLinkMessage = b[6] as String?,
            showQuotaExpiredDialog = quotaPair.first,
            quotaExpiredMessage = quotaPair.second,
            websiteHosting = a[7] as WebsiteHostingSlice
        )
    }

    private val combinedStudioAndAiFlow = combine(
        studioAndKeyFlow,
        groqElevenFlow,
        hiddenAdminAndPcFlow
    ) { studio, ai, hidden ->
        Triple(studio, ai, hidden)
    }

    val uiState: StateFlow<BrstiUiState> = combine(
        coreLiveFlow,
        transcriptAndMetaFlow,
        localDataFlow,
        visionFlow,
        voiceVerifyFlow,
        appCheckAndChatFlow,
        cloudAndGuardianFlow,
        smartSystemsFlow,
        controlCenterFlow,
        combinedStudioAndAiFlow
    ) { values ->
        val live = values[0] as CoreLiveSlice
        @Suppress("UNCHECKED_CAST")
        val meta = values[1] as Array<Any?>
        @Suppress("UNCHECKED_CAST")
        val local = values[2] as Array<Any?>
        @Suppress("UNCHECKED_CAST")
        val vision = values[3] as Array<Any?>
        val verify = values[4] as VoiceVerifySlice
        val extra = values[5] as AppCheckAndChatSlice
        val cloud = values[6] as CloudAndGuardianSlice
        val smart = values[7] as SmartSystemsSlice
        val ccSlice = values[8] as ControlCenterSlice
        @Suppress("UNCHECKED_CAST")
        val studioTriple = values[9] as Triple<StudioAndKeySlice, GroqElevenSlice, HiddenAdminAndPcSlice>
        val studioSlice = studioTriple.first
        val aiSlice = studioTriple.second
        val hiddenSlice = studioTriple.third

        val settings = local[2] as com.example.data.local.BrstiSettings
        val effectiveUserLevel = if (live.isStandby) live.standbyLevel else live.userLevel
        val effectiveMood = when {
            live.isStandby && !live.isMic -> AssistantMood.SLEEPING
            settings.isMicMuted && !live.isMic -> AssistantMood.WAITING
            live.mood == AssistantMood.WAITING && (live.isMic || live.status == ConnectionStatus.CONNECTING || live.status == ConnectionStatus.RECONNECTING) ->
                AssistantMood.CONNECTING
            else -> live.mood
        }
        val effectiveStatus = when {
            live.isStandby && !live.isMic -> ConnectionStatus.STANDBY
            settings.isMicMuted && !live.isMic -> ConnectionStatus.DISCONNECTED
            else -> live.status
        }

        val secSnap = local[6] as com.example.data.local.SecurityAndPrefsSnapshot
        val effectiveAdmin = cloud.isAdmin || secSnap.subscription.isAdminAccount
        val effectiveBanned = !effectiveAdmin && (cloud.isDeviceBanned || secSnap.subscription.isDeviceBanned)

        val resolvedQuickText = extra.latestQuickText.ifBlank { settings.latestQuickText }
        val isUnlocked = TempCodeUtils.isUserUnlocked(
            isAdmin = effectiveAdmin,
            config = cloud.accessConfig,
            userAccount = cloud.selfAccount,
            locallyVerifiedHash = cloud.localVerifiedTempHash
        )
        val canTalk = TempCodeUtils.canCurrentUserTalk(
            isAdmin = effectiveAdmin,
            config = cloud.accessConfig,
            userAccount = cloud.selfAccount,
            locallyVerifiedHash = cloud.localVerifiedTempHash
        )
        val canPaste = TempCodeUtils.canCurrentUserAutoPaste(
            isAdmin = effectiveAdmin,
            config = cloud.accessConfig,
            userAccount = cloud.selfAccount,
            locallyVerifiedHash = cloud.localVerifiedTempHash
        )
        val needsTempUnlock = !effectiveAdmin &&
            cloud.accessConfig.allowUserVoiceTalk &&
            cloud.accessConfig.tempCodeEnabled &&
            !isUnlocked

        @Suppress("UNCHECKED_CAST")
        BrstiUiState(
            mood = effectiveMood,
            connectionStatus = effectiveStatus,
            emotionTone = meta[0] as com.example.ui.state.EmotionTone,
            isMicActive = live.isMic,
            isWakeWordStandby = live.isStandby,
            isScreenSharing = live.isScreenSharing,
            userAudioLevel = effectiveUserLevel,
            assistantAudioLevel = live.assistantLevel,
            latestUserText = "",
            latestBrstiText = "",
            activeToolLabel = meta[3] as String?,
            errorMessage = if (effectiveAdmin) meta[4] as String? else null,
            pendingConfirmation = local[0] as? PendingActionConfirmation,
            statusBanner = (local[1] as String?) ?: verify.serviceNotice,
            settings = settings,
            permissions = local[3] as com.example.permissions.PermissionSnapshot,
            memories = local[4] as List<com.example.data.local.MemoryPreferenceEntity>,
            reminders = local[5] as List<com.example.data.local.ReminderEntity>,
            selectedVisionBitmap = vision[0] as Bitmap?,
            visionAnalysisResult = vision[1] as String?,
            isAnalyzingVision = vision[2] as Boolean,
            visionError = vision[3] as String?,
            isRecordingVoiceprint = verify.isRecording,
            voiceprintProgress = verify.progress,
            voiceprintAudioLevel = verify.level,
            voiceVerifyMessage = verify.message,
            voiceChallengePhrase = verify.challengePhrase,
            customVoiceMessage = verify.customVoiceMsg,
            savedDebugTokenUuid = extra.savedUuid,
            localSdkDebugUuid = extra.localUuid,
            isAppCheckVerified = extra.isVerified,
            isVerifyingAppCheckToken = extra.isVerifying,
            appCheckStatusMessage = extra.statusMsg,
            chatMessages = extra.chatMessages,
            isSendingChat = extra.isSendingChat,
            chatWorkingLabel = extra.chatWorkingLabel,
            chatErrorMessage = extra.chatError,
            chatActionStatus = extra.chatActionStatus,
            latestQuickText = resolvedQuickText,
            isOnline = extra.isOnline,
            pendingSyncCount = extra.pendingSyncCount,
            isSyncingOffline = extra.isSyncingOffline,
            currentUserUid = cloud.uid,
            currentUserDisplayName = cloud.displayName,
            isRoleResolved = cloud.isRoleResolved,
            isAdmin = effectiveAdmin,
            registeredUsers = cloud.registeredUsers,
            isLoadingUsers = cloud.isLoadingUsers,
            usersListError = cloud.usersListError,
            bannedDeviceIds = cloud.bannedDeviceIds,
            isDeviceBanned = effectiveBanned,
            currentDeviceId = adminCloudRepo.getStableDeviceId(),
            deviceBanActionMessage = cloud.deviceBanActionMessage,
            accessConfig = cloud.accessConfig,
            adminSecrets = cloud.adminSecrets,
            needsTempCodeUnlock = needsTempUnlock,
            canCurrentUserTalk = canTalk,
            canCurrentUserAutoPaste = canPaste,
            tempCodeMessage = cloud.tempCodeMessage,
            isSavingAdminConfig = cloud.isSavingAdminConfig,
            adminConfigMessage = cloud.adminConfigMessage,
            isSavingBroadcast = cloud.isSavingBroadcast,
            broadcastStatusMessage = cloud.broadcastStatusMessage,
            callGuardianStatus = cloud.callGuardianStatus,
            smartNotes = smart.smartNotes,
            smartTimer = smart.timerState,
            activeSceneMode = smart.activeScene,
            dailyBriefingText = smart.briefingText,
            isLoadingBriefing = smart.isLoadingBriefing,
            deviceHealth = smart.deviceHealth,
            converterResultText = smart.converterResult,
            converterErrorText = smart.converterError,
            isConverting = smart.isConverting,
            smartActionMessage = smart.smartActionMessage,
            controlCenter = ccSlice.snapshot,
            quickLauncherApps = ccSlice.quickApps,
            installedVideoEditors = ccSlice.videoEditors,
            controlCenterMessage = ccSlice.message,
            autoBannedDeviceIds = studioSlice.autoBannedDeviceIds,
            isSavingApiKey = studioSlice.isSavingApiKey,
            apiKeyStatusMessage = studioSlice.apiKeyStatusMessage,
            apiTelemetry = studioSlice.apiTelemetry,
            isTestingApiConnection = studioSlice.isTestingApiConnection,
            apiConnectionTestResult = studioSlice.apiConnectionTestResult,
            inlineReplyText = studioSlice.inlineReplyText,
            inlineReplyImageUri = studioSlice.inlineReplyImageUri,
            isInlineSending = studioSlice.isInlineSending,
            inlineError = studioSlice.inlineError,
            inlineStatus = studioSlice.inlineStatus,
            codeStudioHtml = studioSlice.codeStudioHtml,
            codeStudioExplanation = studioSlice.codeStudioExplanation,
            isGeneratingCode = studioSlice.isGeneratingCode,
            codeStudioStatus = studioSlice.codeStudioStatus,
            codeStudioError = studioSlice.codeStudioError,
            isCustomizingCharacter = studioSlice.isCustomizingCharacter,
            characterCustomizeStatus = studioSlice.characterCustomizeStatus,
            characterCustomizeError = studioSlice.characterCustomizeError,
            elevenLabsVoices = aiSlice.voices,
            isLoadingElevenLabsVoices = aiSlice.isLoadingVoices,
            elevenLabsVoicesError = aiSlice.voicesError,
            previewingElevenLabsVoiceId = aiSlice.previewingVoiceId,
            isSavingGroqSettings = aiSlice.isSavingGroq,
            groqStatusMessage = aiSlice.groqStatusMessage,
            isTestingGroq = aiSlice.isTestingGroq,
            groqTestResult = aiSlice.groqTestResult,
            isSavingElevenLabsSettings = aiSlice.isSavingElevenLabs,
            elevenLabsStatusMessage = aiSlice.elevenLabsStatusMessage,
            isTestingElevenLabs = aiSlice.isTestingElevenLabs,
            elevenLabsTestResult = aiSlice.elevenLabsTestResult,
            isSavingVoiceSelection = aiSlice.isSavingVoiceSelection,
            voiceSelectionStatusMessage = aiSlice.voiceSelectionStatusMessage,
            isSavingProxyUrl = aiSlice.isSavingProxyUrl,
            proxyUrlStatusMessage = aiSlice.proxyUrlStatusMessage,
            isRefreshingMonitoring = aiSlice.isRefreshingMonitoring,
            aiMonitoringSnapshot = aiSlice.monitoring,
            securitySnapshot = secSnap,
            homeWeatherSummary = local[7] as String,
            unreadNotificationsCount = local[8] as Int,
            chatSessions = hiddenSlice.chatSessions,
            activeChatSessionId = hiddenSlice.activeChatSessionId,
            showAdminUnlockDialog = hiddenSlice.showAdminUnlockDialog,
            isVerifyingAdminPasscode = hiddenSlice.isVerifyingAdminPasscode,
            adminUnlockError = hiddenSlice.adminUnlockError,
            adminToken = hiddenSlice.adminToken,
            adminWebDashboard = hiddenSlice.adminWebDashboard,
            adminWebAiSettings = hiddenSlice.adminWebAiSettings,
            isLoadingAdminWeb = hiddenSlice.isLoadingAdminWeb,
            adminWebStatusMessage = hiddenSlice.adminWebStatusMessage,
            generatedLicenseKeys = hiddenSlice.generatedLicenseKeys,
            pcLinkState = hiddenSlice.pcLinkState,
            isPcLinkBusy = hiddenSlice.isPcLinkBusy,
            pcLinkMessage = hiddenSlice.pcLinkMessage,
            showQuotaExpiredDialog = hiddenSlice.showQuotaExpiredDialog && !effectiveAdmin,
            quotaExpiredMessage = hiddenSlice.quotaExpiredMessage,
            publishedWebsites = hiddenSlice.websiteHosting.publishedWebsites,
            isPublishingWebsite = hiddenSlice.websiteHosting.isPublishingWebsite,
            publishedWebsiteResult = hiddenSlice.websiteHosting.publishedWebsiteResult,
            websitePublishMessage = hiddenSlice.websiteHosting.websitePublishMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BrstiUiState()
    )

    fun isEffectiveAdmin(): Boolean =
        _isAdmin.value || securityStore.fullState.value.subscription.isAdminAccount

    fun dismissQuotaExpiredDialog() {
        _showQuotaExpiredDialog.value = false
    }

    private fun triggerQuotaExpiredPrompt(message: String) {
        _statusBanner.value = message
        _quotaExpiredMessage.value = message
        _showQuotaExpiredDialog.value = true
        viewModelScope.launch {
            val s = settingsRepo.getSnapshot()
            CustomVoiceManager.speakTextWithVoiceSettings(
                context = getApplication(),
                text = "আজকের ফ্রি কথা বলার সময় শেষ হয়ে গেছে। আনলিমিটেড কথা বলতে ওয়েবসাইট থেকে লাইসেন্স কিনে পেস্ট করো।",
                pitchMultiplier = s.effectiveVoicePitch(),
                speedMultiplier = s.effectiveVoiceSpeed(),
                useModulationTrack = s.shouldUseModulatedVoice()
            )
        }
    }

    fun refreshCloudPolicyOnResume() {
        refreshNotificationCount()
        registerDeviceOnCloud()
        val authUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        if (authUid.isBlank()) return
        viewModelScope.launch {
            if (!_isRoleResolved.value) {
                startCloudSessionAndObservers()
                return@launch
            }
            if (!isEffectiveAdmin()) {
                val banned = adminCloudRepo.checkCurrentDeviceBanned(isAdmin = false, uid = authUid)
                _isDeviceBanned.value = banned
                if (banned || _accessConfig.value.serverShutdownEnabled) {
                    stopAllAssistantServicesForRestriction()
                }
            }
        }
    }

    fun stopAllAssistantServicesForRestriction() {
        val app = getApplication<Application>()
        runCatching { CustomVoiceManager.stopPreview() }
        runCatching { ScreenShareService.stop(app) }
        runCatching { BrstiVoiceService.forceStopForRestriction(app) }
        container.isScreenSharing.value = false
    }

    private fun isCurrentNonAdminRestricted(): Boolean {
        val subBanned = securityStore.fullState.value.subscription.isDeviceBanned
        return !isEffectiveAdmin() && (_isDeviceBanned.value || subBanned || _accessConfig.value.serverShutdownEnabled)
    }

    private fun checkVoiceTalkAllowed(): Boolean {
        val admin = isEffectiveAdmin()
        val sub = securityStore.fullState.value.subscription
        if (!admin && (_isDeviceBanned.value || sub.isDeviceBanned)) {
            _statusBanner.value = "এই ডিভাইসটি এডমিন কর্তৃক ব্যান করা হয়েছে।"
            return false
        }
        if (!admin && _accessConfig.value.serverShutdownEnabled) {
            _statusBanner.value = _accessConfig.value.broadcastPopupTitle.ifBlank { "Brsti Server Shutdown" }
            return false
        }
        if (!admin && !sub.effectiveIsPro && (!sub.freeModeEnabled || sub.remainingSecondsToday <= 0)) {
            triggerQuotaExpiredPrompt("আজকের ফ্রি ভয়েস সময় শেষ! আনলিমিটেড ব্যবহার করতে bKash দিয়ে Subscription নিন।")
            return false
        }
        val canTalk = TempCodeUtils.canCurrentUserTalk(
            isAdmin = admin,
            config = _accessConfig.value,
            userAccount = _selfUserAccount.value,
            locallyVerifiedHash = _localVerifiedTempHash.value
        )
        if (!canTalk) {
            if (!admin && !_accessConfig.value.allowUserVoiceTalk) {
                _statusBanner.value = "এডমিন বর্তমানে অন্য ইউজারদের ভয়েস ও কথা বলা বন্ধ রেখেছেন।"
            } else {
                _tempCodeMessage.value = "কথা বলার জন্য এডমিনের টেম্পোরারি ভেরিফাই কোড দিন।"
            }
            return false
        }
        return true
    }

    fun hasUsableGeminiKey(): Boolean {
        val hasPersonal = securityStore.fullState.value.hasGeminiApiKey
        return hasPersonal || SharedGeminiRuntime.isActive() || GroqElevenLabsRuntime.isVoiceOrChatActive()
    }

    fun openGeminiKeySettings() {
        _events.tryEmit(BrstiNavigationEvent.OpenPersonalSettings)
    }

    fun refreshPermissions() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        _localSdkDebugUuid.value = AppCheckTokenHelper.getActiveSdkDebugUuid(app)
        container.isAppCheckVerified.value = AppCheckTokenHelper.isAppCheckReadyForVoice(app)
        if (isCurrentNonAdminRestricted()) {
            stopAllAssistantServicesForRestriction()
            return
        }
        if (snap.overlayPermissionGranted && uiState.value.settings.floatingOverlayEnabled) {
            BrstiVoiceService.syncOverlay(app)
        }
    }

    /**
     * Automatically starts 24/7 hands-free listening once microphone permission is granted
     * AND the user is permitted by Admin / Temporary Verify Code AND has a Gemini API key.
     */
    fun autoStartHandsFreeIfPermitted(forceAutoTalkOnLaunch: Boolean = false) {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        if (isCurrentNonAdminRestricted()) {
            stopAllAssistantServicesForRestriction()
            return
        }
        if (!snap.recordAudioGranted) return

        val appCheckReady = AppCheckTokenHelper.isAppCheckReadyForVoice(app)
        container.isAppCheckVerified.value = appCheckReady
        if (!appCheckReady) {
            if (snap.overlayPermissionGranted && uiState.value.settings.floatingOverlayEnabled) {
                BrstiVoiceService.syncOverlay(app)
            }
            return
        }

        val admin = isEffectiveAdmin()
        val sub = securityStore.fullState.value.subscription
        val allowed = TempCodeUtils.canCurrentUserTalk(
            isAdmin = admin,
            config = _accessConfig.value,
            userAccount = _selfUserAccount.value,
            locallyVerifiedHash = _localVerifiedTempHash.value
        ) && hasUsableGeminiKey()
        if (!allowed) {
            if (container.isMicActive.value || liveManager.isRunning() || container.isWakeStandbyActive.value) {
                BrstiVoiceService.muteKeepingOverlay(app)
            }
            return
        }
        if (!admin && !sub.effectiveIsPro && (!sub.freeModeEnabled || sub.remainingSecondsToday <= 0)) {
            if (container.isMicActive.value || liveManager.isRunning() || container.isWakeStandbyActive.value) {
                BrstiVoiceService.muteKeepingOverlay(app)
            }
            if (forceAutoTalkOnLaunch && !hasAutoStartedThisLaunch) {
                hasAutoStartedThisLaunch = true
                triggerQuotaExpiredPrompt("আজকের ফ্রি ভয়েস সময় শেষ! আনলিমিটেড ব্যবহার করতে bKash দিয়ে Subscription নিন।")
            }
            return
        }

        // Always auto-start hands-free talking when app opens/resumes unless user tapped Mute in THIS session.
        if (userManuallyMutedThisSession && !forceAutoTalkOnLaunch) return
        val shouldGreet = !hasAutoStartedThisLaunch
        if (shouldGreet) {
            hasAutoStartedThisLaunch = true
            userManuallyMutedThisSession = false
        }

        viewModelScope.launch {
            if (isCurrentNonAdminRestricted()) {
                stopAllAssistantServicesForRestriction()
                return@launch
            }
            settingsRepo.setMicMuted(false)
            settingsRepo.setAlwaysOnListening(true)
            val settings = settingsRepo.getSnapshot()
            val owner = settings.ownerName.ifBlank { "বস" }
            val greeting = if (shouldGreet) {
                "হেই $owner! আমি বৃষ্টি, আমি এখন শুনছি—মিষ্টি বাংলায় ছোট করে স্বাগত জানিয়ে কথা শুরু করো।"
            } else {
                null
            }

            if (!liveManager.isRunning() || !container.isMicActive.value) {
                BrstiVoiceService.startLive(app, autoGreeting = greeting)
            } else if (settings.floatingOverlayEnabled && snap.overlayPermissionGranted) {
                BrstiVoiceService.syncOverlay(app)
            }
        }
    }

    fun verifyTempCode(enteredCode: String) {
        val clean = enteredCode.trim()
        if (clean.isEmpty()) {
            _tempCodeMessage.value = "আগে ভেরিফাই কোড লিখুন।"
            return
        }
        viewModelScope.launch {
            _tempCodeMessage.value = "কোড যাচাই হচ্ছে…"
            val config = _accessConfig.value
            val res = adminCloudRepo.verifyTempCodeForUser(clean, config)
            res.fold(
                onSuccess = { matched ->
                    if (matched) {
                        _localVerifiedTempHash.value = config.tempVerifyCodeHash
                        _tempCodeMessage.value = null
                        _statusBanner.value = "ভেরিফাই কোড সফল! এখন বৃষ্টির সাথে কথা বলতে পারবেন।"
                        autoStartHandsFreeIfPermitted()
                    } else {
                        _tempCodeMessage.value = "ভুল বা মেয়াদোত্তীর্ণ ভেরিফাই কোড। এডমিনের কাছ থেকে সঠিক কোড নিন।"
                    }
                },
                onFailure = { err ->
                    _tempCodeMessage.value = err.localizedMessage ?: "কোড যাচাই করা যায়নি।"
                }
            )
        }
    }

    fun saveAdminConfig(
        tempCode: String,
        tempCodeEnabled: Boolean,
        tempCodeExpiresAtMs: Long,
        allowUserVoiceTalk: Boolean,
        allowUserAutoPaste: Boolean,
        callGuardianEnabled: Boolean,
        callAutoRejectEnabled: Boolean,
        callEscalatePhrase: String,
        adminName: String = "",
        adminBio: String = "",
        offlineModeEnabled: Boolean = _accessConfig.value.offlineModeEnabled,
        globalVoiceVerifyEnabled: Boolean = _accessConfig.value.globalVoiceVerifyEnabled,
        creatorName: String = _accessConfig.value.creatorName,
        creatorBio: String = _accessConfig.value.creatorBio
    ) {
        if (!_isAdmin.value) {
            _adminConfigMessage.value = "শুধুমাত্র স্থায়ী এডমিন এই সেটিংস পরিবর্তন করতে পারবেন।"
            return
        }
        if (tempCodeEnabled && tempCode.trim().isEmpty()) {
            _adminConfigMessage.value = "টেম্পোরারি কোড চালু রাখতে হলে আগে একটি কোড লিখুন।"
            return
        }
        viewModelScope.launch {
            _isSavingAdminConfig.value = true
            _adminConfigMessage.value = null
            val res = adminCloudRepo.saveAdminAccessAndSecrets(
                plaintextTempCode = tempCode,
                tempCodeEnabled = tempCodeEnabled,
                tempCodeExpiresAtMs = tempCodeExpiresAtMs,
                allowUserVoiceTalk = allowUserVoiceTalk,
                allowUserAutoPaste = allowUserAutoPaste,
                callGuardianEnabled = callGuardianEnabled,
                callAutoRejectEnabled = callAutoRejectEnabled,
                callEscalatePhrase = callEscalatePhrase,
                adminName = adminName,
                adminBio = adminBio,
                offlineModeEnabled = offlineModeEnabled,
                globalVoiceVerifyEnabled = globalVoiceVerifyEnabled,
                creatorName = creatorName,
                creatorBio = creatorBio
            )
            _isSavingAdminConfig.value = false
            res.fold(
                onSuccess = {
                    val user = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
                    val devModel = listOf(android.os.Build.MANUFACTURER.orEmpty(), android.os.Build.MODEL.orEmpty())
                        .filter { it.isNotBlank() }
                        .distinctBy { it.lowercase() }
                        .joinToString(" ")
                    val cleanName = adminName.trim().ifBlank { user?.displayName?.trim().orEmpty().ifBlank { settingsRepo.getSnapshot().ownerName } }
                    val cleanCreatorName = creatorName.trim().ifBlank { cleanName }
                    val cleanCreatorBio = creatorBio.trim().ifBlank { adminBio.trim() }
                    settingsRepo.setGlobalVoiceVerifyEnabled(globalVoiceVerifyEnabled)
                    settingsRepo.updateAdminIdentitySnapshot(
                        adminName = cleanName,
                        adminEmail = user?.email?.trim().orEmpty(),
                        adminDevice = devModel,
                        adminBio = adminBio.trim(),
                        isCurrentSpeakerAdmin = true,
                        creatorName = cleanCreatorName,
                        creatorBio = cleanCreatorBio
                    )
                    adminCloudRepo.updateCurrentUserDisplayName(cleanName)
                    chatEngine.resetModelCache()
                    liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
                    _adminConfigMessage.value = "এডমিন সেটিংস ও নির্মাতার তথ্য ক্লাউডে সফলভাবে সেভ হয়েছে!"
                },
                onFailure = { err ->
                    _adminConfigMessage.value = err.localizedMessage ?: "ক্লাউডে সেভ করতে সমস্যা হয়েছে।"
                }
            )
        }
    }

    fun saveBroadcastConfig(
        serverShutdownEnabled: Boolean,
        updatePopupEnabled: Boolean,
        broadcastPopupTitle: String,
        broadcastPopupMessage: String,
        updateDownloadUrl: String
    ) {
        if (!_isAdmin.value) {
            _broadcastStatusMessage.value = "শুধুমাত্র স্থায়ী এডমিন ব্রডকাস্ট সেটিংস পরিবর্তন করতে পারবেন।"
            return
        }
        viewModelScope.launch {
            _isSavingBroadcast.value = true
            _broadcastStatusMessage.value = null
            val token = _adminToken.value
            val res = if (token.isNotBlank()) {
                val baseCfg = _adminWebDashboard.value?.subscriptionConfig ?: AdminSubscriptionConfigRecord(
                    freeDailyMinutes = securityStore.fullState.value.subscription.freeDailyMinutes.coerceIn(1, 1440),
                    freeModeEnabled = securityStore.fullState.value.subscription.freeModeEnabled,
                    websiteUrl = securityStore.fullState.value.subscription.websiteUrl,
                    pcLinkRequiresPro = securityStore.fullState.value.subscription.pcLinkRequiresPro,
                    customLinks = securityStore.fullState.value.subscription.customLinks
                )
                subscriptionClient.saveWebAdminConfig(
                    token = token,
                    config = baseCfg.copy(
                        serverShutdownEnabled = serverShutdownEnabled,
                        updatePopupEnabled = updatePopupEnabled,
                        broadcastPopupTitle = broadcastPopupTitle,
                        broadcastPopupMessage = broadcastPopupMessage,
                        updateDownloadUrl = updateDownloadUrl
                    )
                ).map { saved ->
                    _accessConfig.value = _accessConfig.value.copy(
                        serverShutdownEnabled = saved.serverShutdownEnabled,
                        updatePopupEnabled = saved.updatePopupEnabled,
                        broadcastPopupTitle = saved.broadcastPopupTitle,
                        broadcastPopupMessage = saved.broadcastPopupMessage,
                        updateDownloadUrl = saved.updateDownloadUrl
                    )
                    Unit
                }
            } else {
                adminCloudRepo.saveBroadcastConfig(
                    serverShutdownEnabled = serverShutdownEnabled,
                    updatePopupEnabled = updatePopupEnabled,
                    broadcastPopupTitle = broadcastPopupTitle,
                    broadcastPopupMessage = broadcastPopupMessage,
                    updateDownloadUrl = updateDownloadUrl
                )
            }
            _isSavingBroadcast.value = false
            res.fold(
                onSuccess = {
                    _broadcastStatusMessage.value = when {
                        serverShutdownEnabled ->
                            "সার্ভার শাটডাউন চালু হয়েছে! সব ইউজারের ফোনে শাটডাউন পপ-আপ যাবে, কিন্তু আপনি (এডমিন) চালু থাকবেন।"
                        updatePopupEnabled ->
                            "আপডেট পপ-আপ ও Download New লিংক সব ইউজারের ফোনে পাঠানো হয়েছে!"
                        else -> "ব্রডকাস্ট ও শাটডাউন সেটিংস সেভ হয়েছে।"
                    }
                    if (token.isNotBlank()) refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _broadcastStatusMessage.value = err.localizedMessage ?: "ব্রডকাস্ট সেভ করতে সমস্যা হয়েছে।"
                }
            )
        }
    }

    fun banUserDevice(account: AppUserCloudAccount) {
        if (!_isAdmin.value) {
            _deviceBanActionMessage.value = "শুধুমাত্র এডমিন ডিভাইস ব্যান করতে পারবেন।"
            return
        }
        viewModelScope.launch {
            _deviceBanActionMessage.value = null
            val token = _adminToken.value
            val result = if (token.isNotBlank()) {
                subscriptionClient.toggleDeviceBan(
                    token = token,
                    deviceId = account.effectiveBanDeviceId(),
                    deviceModel = account.deviceModel,
                    ban = true
                ).map { Unit }
            } else {
                adminCloudRepo.banUserDevice(account)
            }
            result.fold(
                onSuccess = {
                    val label = account.deviceModel.ifBlank { account.displayName }
                    _deviceBanActionMessage.value =
                        "$label ডিভাইস ব্যান করা হয়েছে! ওই ফোনে অ্যাপ চালানো যাবে না।"
                    if (token.isNotBlank()) {
                        _bannedDeviceIds.value = _bannedDeviceIds.value + account.effectiveBanDeviceId()
                        refreshAdminWebDashboard()
                    }
                },
                onFailure = { err ->
                    _deviceBanActionMessage.value = err.localizedMessage ?: "ডিভাইস ব্যান করা যায়নি।"
                }
            )
        }
    }

    fun unbanUserDevice(account: AppUserCloudAccount) {
        if (!_isAdmin.value) {
            _deviceBanActionMessage.value = "শুধুমাত্র এডমিন ডিভাইস আনব্যান করতে পারবেন।"
            return
        }
        viewModelScope.launch {
            _deviceBanActionMessage.value = null
            val token = _adminToken.value
            val result = if (token.isNotBlank()) {
                subscriptionClient.toggleDeviceBan(
                    token = token,
                    deviceId = account.effectiveBanDeviceId(),
                    deviceModel = account.deviceModel,
                    ban = false
                ).map { Unit }
            } else {
                adminCloudRepo.unbanUserDevice(account)
            }
            result.fold(
                onSuccess = {
                    val label = account.deviceModel.ifBlank { account.displayName }
                    _deviceBanActionMessage.value = "$label ডিভাইস আনব্যান করা হয়েছে! ইউজার এখন অ্যাপ চালাতে পারবেন।"
                    if (token.isNotBlank()) {
                        _bannedDeviceIds.value = _bannedDeviceIds.value - account.effectiveBanDeviceId()
                        refreshAdminWebDashboard()
                    }
                },
                onFailure = { err ->
                    _deviceBanActionMessage.value = err.localizedMessage ?: "ডিভাইস আনব্যান করা যায়নি।"
                }
            )
        }
    }

    fun triggerAutoAbuseBan(reason: String) {
        if (_isAdmin.value) return
        _isDeviceBanned.value = true
        stopAllAssistantServicesForRestriction()
        viewModelScope.launch {
            adminCloudRepo.autoBanCurrentDeviceForAbuse(reason)
        }
    }

    fun saveSharedGeminiApiKey(
        apiKey: String,
        enabled: Boolean,
        selectedModel: String = _accessConfig.value.selectedGeminiModel,
        rateLimitRpm: Int = _accessConfig.value.rateLimitRpm,
        dailyQuotaLimit: Int = _accessConfig.value.dailyQuotaLimit
    ) {
        if (!_isAdmin.value) {
            _apiKeyStatusMessage.value = "শুধুমাত্র স্থায়ী এডমিন Shared Gemini API Key পরিবর্তন করতে পারবেন।"
            return
        }
        val normalizedModel = SharedGeminiRuntime.normalizeChatModel(selectedModel)
        val safeRpm = rateLimitRpm.coerceIn(1, 120)
        val safeDaily = dailyQuotaLimit.coerceIn(10, 50_000)
        viewModelScope.launch {
            _isSavingApiKey.value = true
            _apiKeyStatusMessage.value = null
            val token = _adminToken.value
            val saveRes = if (token.isNotBlank()) {
                val payload = JSONObject()
                    .put("sharedGeminiApiKey", apiKey.trim())
                    .put("sharedGeminiKeyEnabled", enabled)
                    .put("selectedGeminiModel", normalizedModel)
                    .put("rateLimitRpm", safeRpm)
                    .put("dailyQuotaLimit", safeDaily)
                subscriptionClient.saveAdminAiSettings(token, payload)
            } else {
                adminCloudRepo.saveSharedGeminiApiKey(
                    apiKey = apiKey,
                    enabled = enabled,
                    selectedGeminiModel = normalizedModel,
                    rateLimitRpm = safeRpm,
                    dailyQuotaLimit = safeDaily
                )
            }
            saveRes.fold(
                onSuccess = {
                    val app = getApplication<Application>()
                    SharedGeminiRuntime.updateConfig(
                        context = app,
                        enabled = enabled,
                        apiKey = apiKey,
                        modelName = normalizedModel,
                        rpmLimit = safeRpm,
                        dailyQuota = safeDaily
                    )
                    if (SharedGeminiRuntime.isActive()) {
                        container.isAppCheckVerified.value = true
                        chatEngine.resetModelCache()
                        liveManager.onAppCheckTokenVerified()
                    }
                    _apiKeyStatusMessage.value = if (enabled) {
                        "সফল! মডেল $normalizedModel (${safeRpm} RPM) সহ সব ইউজারের ফোনে API চালু হয়েছে।"
                    } else {
                        "Shared Gemini API Key ও মডেল সেটিংস সংরক্ষিত হয়েছে (বর্তমানে বন্ধ রাখা আছে)।"
                    }
                },
                onFailure = { err ->
                    _apiKeyStatusMessage.value = err.localizedMessage ?: "API Key সেভ করা যায়নি।"
                }
            )
            _isSavingApiKey.value = false
        }
    }

    fun testAdminGeminiConnection(candidateKey: String, modelName: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isTestingApiConnection.value = true
            _apiConnectionTestResult.value = null
            val res = SharedGeminiRuntime.testApiConnection(candidateKey, modelName)
            _apiConnectionTestResult.value = res
            _isTestingApiConnection.value = false
        }
    }

    fun saveGroqAdminSettings(apiKey: String, enabled: Boolean, selectedModel: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isSavingGroqSettings.value = true
            _groqStatusMessage.value = null
            val normModel = GroqElevenLabsRuntime.normalizeGroqModel(selectedModel)
            val token = _adminToken.value
            val saveRes = if (token.isNotBlank()) {
                val payload = JSONObject()
                    .put("groqApiKey", apiKey.trim())
                    .put("groqEnabled", enabled)
                    .put("selectedGroqModel", normModel)
                subscriptionClient.saveAdminAiSettings(token, payload)
            } else {
                adminCloudRepo.saveGroqAdminSettings(apiKey, enabled, normModel)
            }
            saveRes.fold(
                onSuccess = {
                    GroqElevenLabsRuntime.updateAdminSecrets(
                        isAdmin = true,
                        groqKey = apiKey,
                        elevenLabsKey = _adminSecrets.value?.elevenLabsApiKey.orEmpty()
                    )
                    if (GroqElevenLabsRuntime.isVoiceOrChatActive()) {
                        container.isAppCheckVerified.value = true
                        chatEngine.resetModelCache()
                        liveManager.onAppCheckTokenVerified()
                    }
                    _groqStatusMessage.value = if (enabled) {
                        "Groq API Key সেভ হয়েছে ও সব ফোনে ($normModel) চালু হয়েছে।"
                    } else {
                        "Groq API Key সেভ হয়েছে (বন্ধ অবস্থায়)।"
                    }
                },
                onFailure = { err ->
                    _groqStatusMessage.value = GroqElevenLabsRuntime.sanitizeErrorMessage(
                        err.localizedMessage ?: "Groq সেটিংস সেভ করা যায়নি।"
                    )
                }
            )
            _isSavingGroqSettings.value = false
        }
    }

    fun testGroqConnection(candidateKey: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isTestingGroq.value = true
            _groqTestResult.value = null
            val clean = candidateKey.trim().takeIf { it.isNotBlank() }
            val res = GroqElevenLabsRuntime.testGroqConnection(clean)
            _groqTestResult.value = res
            _isTestingGroq.value = false
        }
    }

    fun saveElevenLabsAdminSettings(apiKey: String, enabled: Boolean) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isSavingElevenLabsSettings.value = true
            _elevenLabsStatusMessage.value = null
            val token = _adminToken.value
            val saveRes = if (token.isNotBlank()) {
                val payload = JSONObject()
                    .put("elevenLabsApiKey", apiKey.trim())
                    .put("elevenLabsEnabled", enabled)
                subscriptionClient.saveAdminAiSettings(token, payload)
            } else {
                adminCloudRepo.saveElevenLabsAdminSettings(apiKey, enabled)
            }
            saveRes.fold(
                onSuccess = {
                    GroqElevenLabsRuntime.updateAdminSecrets(
                        isAdmin = true,
                        groqKey = _adminSecrets.value?.groqApiKey.orEmpty(),
                        elevenLabsKey = apiKey
                    )
                    if (GroqElevenLabsRuntime.isVoiceOrChatActive()) {
                        container.isAppCheckVerified.value = true
                        chatEngine.resetModelCache()
                        liveManager.onAppCheckTokenVerified()
                    }
                    _elevenLabsStatusMessage.value = if (enabled) {
                        "ElevenLabs API Key সেভ ও চালু হয়েছে!"
                    } else {
                        "ElevenLabs API Key সেভ হয়েছে (বন্ধ অবস্থায়)।"
                    }
                },
                onFailure = { err ->
                    _elevenLabsStatusMessage.value = GroqElevenLabsRuntime.sanitizeErrorMessage(
                        err.localizedMessage ?: "ElevenLabs সেটিংস সেভ করা যায়নি।"
                    )
                }
            )
            _isSavingElevenLabsSettings.value = false
        }
    }

    fun testElevenLabsConnection(candidateKey: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isTestingElevenLabs.value = true
            _elevenLabsTestResult.value = null
            val clean = candidateKey.trim().takeIf { it.isNotBlank() }
            val res = GroqElevenLabsRuntime.testElevenLabsConnection(clean)
            _elevenLabsTestResult.value = res
            _isTestingElevenLabs.value = false
        }
    }

    fun loadElevenLabsVoices(candidateKey: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isLoadingElevenLabsVoices.value = true
            _elevenLabsVoicesError.value = null
            val clean = candidateKey.trim().takeIf { it.isNotBlank() }
            GroqElevenLabsRuntime.fetchVoices(clean).fold(
                onSuccess = { voices ->
                    _elevenLabsVoices.value = voices
                    if (voices.isEmpty()) {
                        _elevenLabsVoicesError.value = "কোনো ভয়েস পাওয়া যায়নি।"
                    }
                },
                onFailure = { err ->
                    _elevenLabsVoicesError.value = GroqElevenLabsRuntime.sanitizeErrorMessage(
                        err.localizedMessage ?: "ভয়েস লাইব্রেরি লোড করা যায়নি।"
                    )
                }
            )
            _isLoadingElevenLabsVoices.value = false
        }
    }

    fun previewElevenLabsVoice(voice: ElevenLabsVoiceItem, candidateKey: String) {
        if (!_isAdmin.value) return
        voicePreviewJob?.cancel()
        _previewingElevenLabsVoiceId.value = voice.voiceId
        _elevenLabsVoicesError.value = null
        val clean = candidateKey.trim().takeIf { it.isNotBlank() }
        voicePreviewJob = viewModelScope.launch {
            GroqElevenLabsRuntime.playVoicePreview(
                context = getApplication(),
                voice = voice,
                overrideKey = clean,
                onComplete = {
                    _previewingElevenLabsVoiceId.value = null
                },
                onError = { errMsg ->
                    _previewingElevenLabsVoiceId.value = null
                    _elevenLabsVoicesError.value = errMsg
                }
            )
        }
    }

    fun stopElevenLabsPreview() {
        voicePreviewJob?.cancel()
        GroqElevenLabsRuntime.stopPlayback()
        _previewingElevenLabsVoiceId.value = null
    }

    fun selectGlobalElevenLabsVoice(voice: ElevenLabsVoiceItem, languageCode: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isSavingVoiceSelection.value = true
            _voiceSelectionStatusMessage.value = null
            val token = _adminToken.value
            val saveRes = if (token.isNotBlank()) {
                val payload = JSONObject()
                    .put("selectedElevenLabsVoiceId", voice.voiceId)
                    .put("selectedElevenLabsVoiceName", voice.name)
                    .put("selectedVoiceLanguage", languageCode)
                    .put("elevenLabsEnabled", true)
                subscriptionClient.saveAdminAiSettings(token, payload)
            } else {
                adminCloudRepo.saveSelectedGlobalVoice(
                    voiceId = voice.voiceId,
                    voiceName = voice.name,
                    previewUrl = voice.previewUrl,
                    languageCode = languageCode,
                    elevenLabsEnabled = true
                )
            }
            saveRes.fold(
                onSuccess = {
                    _voiceSelectionStatusMessage.value =
                        "সফল! এখন থেকে সব ইউজারের ফোনে \"${voice.name}\" ভয়েসে কথা বলবে।"
                },
                onFailure = { err ->
                    _voiceSelectionStatusMessage.value = GroqElevenLabsRuntime.sanitizeErrorMessage(
                        err.localizedMessage ?: "ভয়েস সেভ করা যায়নি।"
                    )
                }
            )
            _isSavingVoiceSelection.value = false
        }
    }

    fun saveAiBackendProxyUrl(proxyUrl: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isSavingProxyUrl.value = true
            _proxyUrlStatusMessage.value = null
            adminCloudRepo.saveAiBackendProxyUrl(proxyUrl).fold(
                onSuccess = {
                    _proxyUrlStatusMessage.value = if (proxyUrl.trim().isNotBlank()) {
                        "Backend Proxy URL সেভ হয়েছে! এখন সব ফোনে Secret Manager দিয়ে AI চলবে।"
                    } else {
                        "Backend Proxy URL মুছে ফেলা হয়েছে।"
                    }
                },
                onFailure = { err ->
                    _proxyUrlStatusMessage.value = GroqElevenLabsRuntime.sanitizeErrorMessage(
                        err.localizedMessage ?: "Proxy URL সেভ করা যায়নি।"
                    )
                }
            )
            _isSavingProxyUrl.value = false
        }
    }

    fun refreshAiMonitoring() {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _isRefreshingMonitoring.value = true
            GroqElevenLabsRuntime.refreshAllMonitoring()
            _isRefreshingMonitoring.value = false
        }
    }

    fun clearDeviceBanMessage() {
        _deviceBanActionMessage.value = null
    }

    fun clearBroadcastMessage() {
        _broadcastStatusMessage.value = null
    }

    fun letBrstiHandleCall() {
        CallGuardianCoordinator.letBrstiHandleCall(getApplication())
    }

    fun answerCallManually() {
        CallGuardianCoordinator.answerCallManually(getApplication())
    }

    fun acceptForwardedCall() {
        CallGuardianCoordinator.acceptForwardedCall(getApplication())
    }

    fun hangUpScreenedCall() {
        CallGuardianCoordinator.hangUpOrDeclineActiveCall(getApplication())
    }

    fun dismissCallGuardianBanner() {
        CallGuardianCoordinator.dismissGuardianBanner(getApplication())
    }

    // Smart Systems Hub Actions
    fun activateSmartScene(mode: SmartSceneMode) {
        viewModelScope.launch {
            val res = actionExecutor.applySceneProfile(mode.id)
            _smartActionMessage.value = res["message"]?.toString()?.trim('"') ?: "${mode.bengaliTitle} চালু হয়েছে!"
            _deviceHealth.value = SmartUtilityEngine.captureDeviceHealth(getApplication())
        }
    }

    fun generateMorningBriefing(city: String = "Dhaka") {
        viewModelScope.launch {
            _isLoadingBriefing.value = true
            val settings = settingsRepo.getSnapshot()
            val summary = SmartSystemsManager.buildMorningBriefing(
                context = getApplication(),
                ownerName = settings.ownerName,
                city = city.ifBlank { "Dhaka" },
                onlineToolsClient = container.onlineToolsClient,
                memoryRepo = memoryRepo
            )
            _isLoadingBriefing.value = false
            _deviceHealth.value = SmartUtilityEngine.captureDeviceHealth(getApplication())
            _smartActionMessage.value = "আজকের ডেইলি ব্রিফিং আপডেট হয়েছে!"
            if (liveManager.isRunning()) {
                liveManager.injectContextNote("System note: Owner requested their Daily Briefing. Read this naturally in cute Bengali: $summary")
            }
        }
    }

    fun startSmartTimer(minutes: Int, seconds: Int = 0, label: String = "ফোকাস টাইমার") {
        val total = (minutes * 60) + seconds
        if (total <= 0) return
        SmartSystemsManager.startTimer(getApplication(), total, label)
        _smartActionMessage.value = "$label টাইমার চালু হয়েছে!"
    }

    fun pauseOrResumeSmartTimer() {
        SmartSystemsManager.pauseOrResumeTimer(getApplication())
    }

    fun resetSmartTimer() {
        SmartSystemsManager.stopAndResetTimer(getApplication())
    }

    fun addSmartNote(title: String, content: String, category: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            memoryRepo.addSmartNote(title, content, category)
            _smartActionMessage.value = "\"$title\" সেভ করা হয়েছে!"
        }
    }

    fun toggleSmartNoteChecked(id: Long, checked: Boolean) = viewModelScope.launch {
        memoryRepo.toggleSmartNoteChecked(id, checked)
    }

    fun toggleSmartNotePinned(id: Long, pinned: Boolean) = viewModelScope.launch {
        memoryRepo.toggleSmartNotePinned(id, pinned)
    }

    fun deleteSmartNote(id: Long) = viewModelScope.launch {
        memoryRepo.deleteSmartNote(id)
    }

    fun clearCheckedSmartNotes() = viewModelScope.launch {
        memoryRepo.clearCheckedSmartNotes()
    }

    fun refreshDeviceHealth() {
        _deviceHealth.value = SmartUtilityEngine.captureDeviceHealth(getApplication())
    }

    fun runSmartConversion(amountStr: String, fromUnit: String, toUnit: String) {
        val amount = amountStr.trim().replace(",", "").toDoubleOrNull()
        if (amount == null) {
            _converterErrorText.value = "সঠিক সংখ্যা লিখুন (যেমন 100)।"
            _converterResultText.value = null
            return
        }
        viewModelScope.launch {
            _isConverting.value = true
            _converterErrorText.value = null
            val fromCur = SmartUtilityEngine.normalizeCurrencyCode(fromUnit)
            val toCur = SmartUtilityEngine.normalizeCurrencyCode(toUnit)
            if (fromCur != null && toCur != null) {
                container.onlineToolsClient.fetchExchangeRate(fromCur, toCur, amount).fold(
                    onSuccess = { fx ->
                        _converterResultText.value =
                            "${SmartUtilityEngine.formatNum(fx.amount)} ${fx.fromCode} = ${String.format(java.util.Locale.US, "%.2f", fx.convertedAmount)} ${fx.toCode} (১ ${fx.fromCode} = ${String.format(java.util.Locale.US, "%.2f", fx.unitRate)} ${fx.toCode})"
                    },
                    onFailure = { err ->
                        _converterErrorText.value = err.localizedMessage ?: "লাইভ রেট লোড করা যায়নি।"
                        _converterResultText.value = null
                    }
                )
            } else {
                SmartUtilityEngine.convertUnitOrLand(amount, fromUnit, toUnit).fold(
                    onSuccess = { res -> _converterResultText.value = res.summaryText },
                    onFailure = { err ->
                        _converterErrorText.value = err.localizedMessage ?: "রূপান্তর করা যায়নি।"
                        _converterResultText.value = null
                    }
                )
            }
            _isConverting.value = false
        }
    }

    fun clearSmartActionMessage() {
        _smartActionMessage.value = null
    }

    // Modern Mobile Control Center actions
    fun refreshControlCenter() {
        val app = getApplication<Application>()
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
        if (_quickLauncherApps.value.isEmpty()) {
            _quickLauncherApps.value = MobileControlManager.loadQuickApps(app)
        }
        _installedVideoEditors.value = VideoEditorAutomationEngine.findInstalledVideoEditors(app)
    }

    fun setControlBrightness(percent: Int, auto: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val res = if (auto) {
                actionExecutor.executePhoneControl("brightness", "auto")
            } else {
                actionExecutor.executePhoneControl("brightness", percent.toString())
            }
            _controlCenter.value = MobileControlManager.captureSnapshot(app)
            val msg = res["message"]?.toString()?.trim('"') ?: res["error"]?.toString()?.trim('"')
            if (!msg.isNullOrBlank()) _controlCenterMessage.value = msg
        }
    }

    fun setControlVolume(stream: Int, percent: Int) {
        val app = getApplication<Application>()
        MobileControlManager.setExactVolumePercent(app, stream, percent).fold(
            onSuccess = { msg -> _controlCenterMessage.value = msg },
            onFailure = { err -> _controlCenterMessage.value = err.localizedMessage }
        )
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
    }

    fun setControlRinger(profile: RingerProfile) {
        val app = getApplication<Application>()
        MobileControlManager.setRingerProfile(app, profile).fold(
            onSuccess = { msg -> _controlCenterMessage.value = msg },
            onFailure = { err -> _controlCenterMessage.value = err.localizedMessage }
        )
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
    }

    fun setControlAutoRotate(enabled: Boolean) {
        val app = getApplication<Application>()
        MobileControlManager.setAutoRotate(app, enabled).fold(
            onSuccess = { msg -> _controlCenterMessage.value = msg },
            onFailure = { err -> _controlCenterMessage.value = err.localizedMessage }
        )
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
    }

    fun setControlTimeout(seconds: Int) {
        val app = getApplication<Application>()
        MobileControlManager.setScreenTimeoutSeconds(app, seconds).fold(
            onSuccess = { msg -> _controlCenterMessage.value = msg },
            onFailure = { err -> _controlCenterMessage.value = err.localizedMessage }
        )
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
    }

    fun toggleControlFlashlight() {
        val app = getApplication<Application>()
        val target = !_controlCenter.value.flashlightOn
        MobileControlManager.setFlashlight(app, target).fold(
            onSuccess = { on ->
                _controlCenterMessage.value = if (on) "ফ্ল্যাশলাইট চালু হয়েছে।" else "ফ্ল্যাশলাইট বন্ধ হয়েছে।"
            },
            onFailure = { err ->
                _controlCenterMessage.value = err.localizedMessage ?: "টর্চ পরিবর্তন করা যায়নি।"
            }
        )
        _controlCenter.value = MobileControlManager.captureSnapshot(app)
    }

    fun openSystemControlPanel(panelType: String) {
        val app = getApplication<Application>()
        MobileControlManager.openSystemControlPanel(app, panelType).onFailure { err ->
            _controlCenterMessage.value = err.localizedMessage ?: "প্যানেল খোলা যায়নি।"
        }
    }

    fun runAccessibilityControlAction(action: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val res = actionExecutor.executePhoneControl(action)
            val msg = res["message"]?.toString()?.trim('"') ?: res["error"]?.toString()?.trim('"')
            if (!msg.isNullOrBlank()) _controlCenterMessage.value = msg
            _controlCenter.value = MobileControlManager.captureSnapshot(app)
        }
    }

    fun runAccessibilityScroll(direction: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val service = BrstiAccessibilityService.instance
            if (service == null) {
                openAccessibilitySettingsScreen()
                _controlCenterMessage.value = "রিমোট স্ক্রল চালাতে একবার Accessibility থেকে Brsti Ai চালু করুন।"
            } else {
                service.scrollScreen(direction).fold(
                    onSuccess = { _controlCenterMessage.value = it },
                    onFailure = { _controlCenterMessage.value = it.localizedMessage }
                )
            }
            _controlCenter.value = MobileControlManager.captureSnapshot(app)
        }
    }

    fun runControlMediaCommand(command: String) {
        viewModelScope.launch {
            val res = actionExecutor.execute(
                "controlMediaPlayback",
                mapOf("command" to kotlinx.serialization.json.JsonPrimitive(command))
            )
            val msg = res["message"]?.toString()?.trim('"') ?: res["error"]?.toString()?.trim('"')
            if (!msg.isNullOrBlank()) _controlCenterMessage.value = msg
        }
    }

    fun launchQuickApp(packageName: String) {
        val app = getApplication<Application>()
        val launchIntent = app.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(launchIntent) }
                .onFailure { _controlCenterMessage.value = "অ্যাপ খোলা যায়নি।" }
        } else {
            _controlCenterMessage.value = "এই অ্যাপটির লঞ্চ স্ক্রিন পাওয়া যায়নি।"
        }
    }

    fun openVideoEditorApp(editorNameOrPkg: String) {
        val app = getApplication<Application>()
        VideoEditorAutomationEngine.openVideoEditor(app, editorNameOrPkg).fold(
            onSuccess = { _controlCenterMessage.value = it },
            onFailure = { _controlCenterMessage.value = it.localizedMessage ?: "ভিডিও এডিটর খোলা যায়নি।" }
        )
    }

    fun runVideoEditorAction(action: String, effectOrText: String = "") {
        val app = getApplication<Application>()
        viewModelScope.launch {
            VideoEditorAutomationEngine.executeVideoEditAction(app, action, effectOrText).fold(
                onSuccess = { _controlCenterMessage.value = it },
                onFailure = { _controlCenterMessage.value = it.localizedMessage ?: "ভিডিও এডিট অ্যাকশন চালানো যায়নি।" }
            )
        }
    }

    fun openWriteSettingsScreen() {
        val app = getApplication<Application>()
        runCatching { app.startActivity(PermissionManager.openWriteSettingsPermissionIntent(app)) }
    }

    fun openAccessibilitySettingsScreen() {
        val app = getApplication<Application>()
        runCatching { app.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
    }

    fun openDndSettingsScreen() {
        MobileControlManager.openNotificationPolicyAccess(getApplication())
    }

    fun clearControlCenterMessage() {
        _controlCenterMessage.value = null
    }

    fun saveAndVerifyDebugToken(rawUuid: String) {
        val app = getApplication<Application>()
        if (_isVerifyingAppCheckToken.value) return
        viewModelScope.launch {
            _isVerifyingAppCheckToken.value = true
            _appCheckStatusMessage.value = "Firebase App Check টোকেন ভেরিফাই হচ্ছে…"
            val res = AppCheckTokenHelper.saveAndVerifyDebugToken(app, rawUuid)
            _isVerifyingAppCheckToken.value = false
            _savedDebugTokenUuid.value = AppCheckTokenHelper.getSavedDebugUuid(app)
            _localSdkDebugUuid.value = AppCheckTokenHelper.getActiveSdkDebugUuid(app)

            res.fold(
                onSuccess = { okMsg ->
                    container.isAppCheckVerified.value = true
                    _appCheckStatusMessage.value = okMsg
                    _statusBanner.value = null
                    liveManager.onAppCheckTokenVerified()
                    chatEngine.resetModelCache()
                    val snap = PermissionManager.captureSnapshot(app)
                    _permissions.value = snap
                    if (snap.recordAudioGranted) {
                        if (checkVoiceTalkAllowed()) {
                            settingsRepo.setMicMuted(false)
                            BrstiVoiceService.startLive(app)
                        }
                    } else {
                        _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
                    }
                },
                onFailure = { err ->
                    container.isAppCheckVerified.value = AppCheckTokenHelper.isAppCheckReadyForVoice(app)
                    _appCheckStatusMessage.value = err.localizedMessage ?: "Debug Token ভেরিফাই করা যায়নি।"
                }
            )
        }
    }

    fun clearSavedDebugToken() {
        val app = getApplication<Application>()
        AppCheckTokenHelper.clearSavedDebugToken(app)
        _savedDebugTokenUuid.value = ""
        _localSdkDebugUuid.value = AppCheckTokenHelper.getActiveSdkDebugUuid(app)
        val ready = AppCheckTokenHelper.isAppCheckReadyForVoice(app)
        container.isAppCheckVerified.value = ready
        _appCheckStatusMessage.value = "Debug Token UUID মুছে ফেলা হয়েছে।"
        if (!ready) {
            BrstiVoiceService.muteKeepingOverlay(app)
        }
    }

    fun toggleMicrophone() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        if (!snap.recordAudioGranted) {
            _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            return
        }
        viewModelScope.launch {
            if (container.isMicActive.value || liveManager.isRunning() || container.isWakeStandbyActive.value) {
                userManuallyMutedThisSession = true
                settingsRepo.setMicMuted(true)
                BrstiVoiceService.muteKeepingOverlay(app)
            } else {
                if (!hasUsableGeminiKey()) {
                    val msg = "কথা বলতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
                    _statusBanner.value = msg
                    _inlineError.value = msg
                    _chatErrorMessage.value = msg
                    _events.tryEmit(BrstiNavigationEvent.OpenPersonalSettings)
                    return@launch
                }
                if (!checkVoiceTalkAllowed()) return@launch
                if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                    container.isAppCheckVerified.value = false
                    _appCheckStatusMessage.value = "সার্ভারের সাথে সংযোগ যাচাই করা হচ্ছে, কিছুক্ষণ পর চেষ্টা করুন।"
                    return@launch
                }
                userManuallyMutedThisSession = false
                settingsRepo.setMicMuted(false)
                _statusBanner.value = null
                BrstiVoiceService.startLive(app)
            }
        }
    }

    fun toggleWakeWordStandby() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        if (!snap.recordAudioGranted) {
            _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            return
        }
        if (!checkVoiceTalkAllowed()) return
        if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
            container.isAppCheckVerified.value = false
            _appCheckStatusMessage.value = "সার্ভারের সাথে সংযোগ যাচাই করা হচ্ছে।"
            return
        }
        viewModelScope.launch {
            if (container.isWakeStandbyActive.value) {
                settingsRepo.setMicMuted(false)
                BrstiVoiceService.startLive(app)
            } else {
                settingsRepo.setMicMuted(false)
                settingsRepo.setWakeWordEnabled(true)
                BrstiVoiceService.startWakeStandby(app)
            }
        }
    }

    fun triggerWakeWordManually() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        if (!snap.recordAudioGranted) {
            _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            return
        }
        if (!checkVoiceTalkAllowed()) return
        if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
            container.isAppCheckVerified.value = false
            _events.tryEmit(BrstiNavigationEvent.OpenAppSettings)
            return
        }
        viewModelScope.launch {
            settingsRepo.setMicMuted(false)
            BrstiVoiceService.triggerWakeNow(app)
        }
    }

    fun toggleFloatingLauncherCharacter() {
        val app = getApplication<Application>()
        if (!Settings.canDrawOverlays(app)) {
            _events.tryEmit(BrstiNavigationEvent.OpenOverlaySettings)
            return
        }
        viewModelScope.launch {
            val next = !settingsRepo.getSnapshot().floatingOverlayEnabled
            settingsRepo.setFloatingOverlayEnabled(next)
            BrstiVoiceService.syncOverlay(app)
        }
    }

    fun updateFloatingOverlayEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        if (enabled && !Settings.canDrawOverlays(app)) {
            _events.tryEmit(BrstiNavigationEvent.OpenOverlaySettings)
            return
        }
        viewModelScope.launch {
            settingsRepo.setFloatingOverlayEnabled(enabled)
            BrstiVoiceService.syncOverlay(app)
        }
    }

    fun syncPendingOfflineMessages() {
        val app = getApplication<Application>()
        if (!isNetworkAvailableNow(app) || isCurrentNonAdminRestricted()) return
        viewModelScope.launch {
            offlineSyncMutex.withLock {
                if (!isNetworkAvailableNow(app) || isCurrentNonAdminRestricted()) return@withLock
                val pending = memoryRepo.getPendingUserMessages()
                if (pending.isEmpty()) return@withLock
                _isSyncingOffline.value = true
                val settings = settingsRepo.getSnapshot()
                val memories = memoryRepo.getMemoriesSnapshot()

                for (msg in pending) {
                    if (!isNetworkAvailableNow(app)) break
                    val msgMediaUri = msg.mediaUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    val msgSecUri = msg.secondaryMediaUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    val isPhotoEditFlow = msg.mediaType != "VIDEO" &&
                        (msg.forcePhotoEdit || GeminiImageStudio.isPhotoEditOrGenRequest(
                            prompt = msg.text,
                            hasAttachedImage = (msg.mediaType == "IMAGE" && msgMediaUri != null) || msgSecUri != null,
                            explicitEditMode = msg.forcePhotoEdit
                        ))

                    if (isPhotoEditFlow) {
                        val editResult = GeminiImageStudio.generateOrEditPhoto(
                            context = app,
                            userInstruction = msg.text,
                            primaryImageUri = msgMediaUri,
                            secondaryImageUri = msgSecUri
                        )
                        editResult.fold(
                            onSuccess = { editedUri ->
                                memoryRepo.updateChatSyncStatus(msg.id, "SENT")
                                val owner = settings.ownerName.ifBlank { "বস" }
                                val caption = "এই নাও $owner! অফলাইন পেন্ডিং ছবির এডিট তৈরি হয়ে গেছে!"
                                val sessionForMsg = msg.sessionId
                                memoryRepo.addChatMessage(
                                    text = caption,
                                    isFromUser = false,
                                    mediaType = "IMAGE",
                                    mediaUri = editedUri.toString(),
                                    syncStatus = "SENT",
                                    sessionId = sessionForMsg
                                )
                            },
                            onFailure = {
                                // Keep PENDING if still offline/transient, otherwise leave for retry
                                if (!isNetworkAvailableNow(app)) break
                                memoryRepo.updateChatSyncStatus(msg.id, "FAILED")
                            }
                        )
                    } else {
                        val recent = memoryRepo.getRecentChatHistory(msg.sessionId).filter { it.id < msg.id }
                        val result = chatEngine.sendChatMessage(
                            userText = msg.text,
                            settings = settings,
                            memories = memories,
                            recentHistory = recent,
                            mediaUri = msgMediaUri,
                            mediaType = msg.mediaType
                        )
                        result.fold(
                            onSuccess = { reply ->
                                memoryRepo.updateChatSyncStatus(msg.id, "SENT")
                                val sanitized = SpeechSanitizer.sanitizeReply(reply, settings.ownerName)
                                memoryRepo.addChatMessage(text = sanitized, isFromUser = false, syncStatus = "SENT", sessionId = msg.sessionId)
                                _inlineReplyText.value = sanitized
                            },
                            onFailure = {
                                if (!isNetworkAvailableNow(app)) break
                            }
                        )
                    }
                }
                _isSyncingOffline.value = false
            }
        }
    }

    // Text + Media Chat + AI Photo Edit Operations
    fun sendChatMessage(
        text: String,
        mediaUri: Uri? = null,
        mediaType: String? = null,
        secondaryMediaUri: Uri? = null,
        forcePhotoEdit: Boolean = false
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() && mediaUri == null) return
        if (_isSendingChat.value) return
        if (!_isAdmin.value) {
            AbuseDetector.detectAbuseReason(cleanText)?.let { reason ->
                triggerAutoAbuseBan(reason)
                return
            }
        }
        if (!hasUsableGeminiKey()) {
            _chatErrorMessage.value = "কথা বলতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            _statusBanner.value = "কথা বলতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        if (!checkVoiceTalkAllowed()) {
            _chatErrorMessage.value = "কথা বলতে আগে এডমিনের ভেরিফাই কোড বা অনুমতি লাগবে।"
            return
        }

        val app = getApplication<Application>()
        if (cleanText.isNotEmpty()) {
            updateLatestQuickText(cleanText)
        }

        val onlineNow = isNetworkAvailableNow(app)
        _isOnline.value = onlineNow

        viewModelScope.launch {
            val activeSessionId = _activeChatSessionId.value
            val recentBefore = memoryRepo.getRecentChatHistory(activeSessionId)
            val primaryImageUri = when {
                mediaType == "IMAGE" && mediaUri != null -> mediaUri
                mediaUri == null && (forcePhotoEdit || GeminiImageStudio.isPhotoEditOrGenRequest(cleanText, hasAttachedImage = true, explicitEditMode = false)) -> {
                    val latestImageInHistory = recentBefore.lastOrNull { it.mediaType == "IMAGE" && !it.mediaUri.isNullOrBlank() }?.mediaUri
                    val refersPrevious = listOf("এই ছবি", "ওই ছবি", "আগের ছবি", "এটা", "এটায়", "ওটা", "ওটায়", "this photo", "edit this", "ছবিতে")
                        .any { cleanText.lowercase().contains(it) } || forcePhotoEdit
                    if (latestImageInHistory != null && refersPrevious) Uri.parse(latestImageInHistory) else null
                }
                else -> null
            }

            val isPhotoEditFlow = mediaType != "VIDEO" && GeminiImageStudio.isPhotoEditOrGenRequest(
                prompt = cleanText,
                hasAttachedImage = (mediaType == "IMAGE" && mediaUri != null) || secondaryMediaUri != null,
                explicitEditMode = forcePhotoEdit
            )

            val displayText = when {
                cleanText.isNotEmpty() -> cleanText
                mediaType == "VIDEO" -> "[ভিডিও পাঠানো হয়েছে]"
                else -> "[ছবি পাঠানো হয়েছে]"
            }

            if (!onlineNow) {
                if (mediaUri == null && secondaryMediaUri == null && cleanText.isNotEmpty()) {
                    val settingsSnap = settingsRepo.getSnapshot()
                    val offlineReply = com.example.device.OfflineCommandRouter.tryExecute(
                        rawText = cleanText,
                        ownerName = settingsSnap.ownerName,
                        executor = actionExecutor
                    )
                    if (offlineReply != null) {
                        memoryRepo.addChatMessage(
                            text = displayText,
                            isFromUser = true,
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                        memoryRepo.renameChatSessionIfDefault(activeSessionId, displayText)
                        memoryRepo.addChatMessage(
                            text = offlineReply,
                            isFromUser = false,
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                        _chatErrorMessage.value = null
                        _chatActionStatus.value = "অফলাইন কমান্ড সম্পন্ন হয়েছে!"
                        if (settingsSnap.readChatRepliesAloud) {
                            CustomVoiceManager.speakTextWithVoiceSettings(
                                context = app,
                                text = offlineReply,
                                pitchMultiplier = settingsSnap.effectiveVoicePitch(),
                                speedMultiplier = settingsSnap.effectiveVoiceSpeed(),
                                useModulationTrack = settingsSnap.shouldUseModulatedVoice()
                            )
                        }
                        return@launch
                    }
                }
                if (!_accessConfig.value.offlineModeEnabled) {
                    _chatErrorMessage.value = "এডমিন বর্তমানে অফলাইন মোড বন্ধ রেখেছেন। ইন্টারনেট সংযোগ চালু করে আবার চেষ্টা করুন।"
                    return@launch
                }
                memoryRepo.addChatMessage(
                    text = displayText,
                    isFromUser = true,
                    mediaType = mediaType,
                    mediaUri = (primaryImageUri ?: mediaUri)?.toString(),
                    syncStatus = "PENDING",
                    secondaryMediaUri = secondaryMediaUri?.toString(),
                    forcePhotoEdit = isPhotoEditFlow,
                    sessionId = activeSessionId
                )
                memoryRepo.renameChatSessionIfDefault(activeSessionId, displayText)
                _chatErrorMessage.value = null
                _chatActionStatus.value = "অফলাইন পেন্ডিং: মেসেজটি সেভ হয়েছে—ইন্টারনেট এলেই বৃষ্টি অটোমেটিক উত্তর দেবে!"
                return@launch
            }

            val parsedVoiceCmd = if (!isPhotoEditFlow && mediaUri == null && secondaryMediaUri == null) {
                com.example.voice.VoiceMessageSender.parseVoiceMessageCommand(cleanText)
            } else null

            val isCharacterStyleCmd = mediaUri == null &&
                secondaryMediaUri == null &&
                !forcePhotoEdit &&
                parsedVoiceCmd == null &&
                GeminiImageStudio.isCharacterAppearanceRequest(cleanText)

            _isSendingChat.value = true
            _chatErrorMessage.value = null
            _chatActionStatus.value = null
            _chatWorkingLabel.value = when {
                isCharacterStyleCmd -> "বৃষ্টির নতুন পোশাক ও সাজ তৈরি হচ্ছে… (৩০-৬০ সেকেন্ড)"
                isPhotoEditFlow -> "বৃষ্টি সুন্দর করে ফটো এডিট করছে… (৩০-৬০ সেকেন্ড লাগতে পারে)"
                parsedVoiceCmd != null -> "বৃষ্টির মিষ্টি কণ্ঠে ভয়েস মেসেজ তৈরি ও পাঠানো হচ্ছে…"
                else -> "বৃষ্টি দ্রুত উত্তর লিখছে…"
            }

            memoryRepo.addChatMessage(
                text = displayText,
                isFromUser = true,
                mediaType = mediaType,
                mediaUri = mediaUri?.toString(),
                syncStatus = "SENT",
                secondaryMediaUri = secondaryMediaUri?.toString(),
                forcePhotoEdit = isPhotoEditFlow,
                sessionId = activeSessionId
            )
            memoryRepo.renameChatSessionIfDefault(activeSessionId, displayText)

            val settings = settingsRepo.getSnapshot()
            if (parsedVoiceCmd != null) {
                val isCurrentApp = parsedVoiceCmd.appName.isBlank() && parsedVoiceCmd.recipientName.isBlank()
                if (isCurrentApp && BrstiAccessibilityService.isConnected()) {
                    _events.tryEmit(BrstiNavigationEvent.MoveToBackgroundForPaste)
                    delay(560L)
                }
                val resultJson = actionExecutor.sendVoiceMessage(
                    spokenText = parsedVoiceCmd.spokenText,
                    appName = parsedVoiceCmd.appName,
                    recipientName = parsedVoiceCmd.recipientName
                )
                _isSendingChat.value = false
                _chatWorkingLabel.value = null
                val ok = resultJson["success"]?.toString() == "true"
                val msg = resultJson["message"]?.toString()?.trim('"')
                val err = resultJson["error"]?.toString()?.trim('"')
                if (ok) {
                    val reply = "আমার মিষ্টি কণ্ঠে ভয়েস মেসেজ (${parsedVoiceCmd.spokenText}) পাঠানো হয়েছে! ${msg.orEmpty()}".trim()
                    memoryRepo.addChatMessage(text = reply, isFromUser = false, syncStatus = "SENT", sessionId = activeSessionId)
                    _chatActionStatus.value = msg ?: "ভয়েস মেসেজ পাঠানো হয়েছে!"
                } else {
                    _chatErrorMessage.value = err ?: "ভয়েস মেসেজ পাঠানো যায়নি।"
                }
                return@launch
            }
            if (isCharacterStyleCmd) {
                _isCustomizingCharacter.value = true
                val styleRes = GeminiImageStudio.generateCustomNairaCharacter(
                    context = app,
                    styleInstruction = cleanText,
                    customFaceUri = settings.customFacePhotoUri
                )
                _isCustomizingCharacter.value = false
                _isSendingChat.value = false
                _chatWorkingLabel.value = null
                styleRes.fold(
                    onSuccess = { newCharUri ->
                        settingsRepo.saveCustomCharacterAppearance(newCharUri.toString(), cleanText)
                        val owner = settings.ownerName.ifBlank { "বস" }
                        val caption = "দেখো তো $owner! তোমার কথা মতো আমার পোশাক ও সাজ বদলে ফেলেছি—মুখ কিন্তু হুবহু একই আছে!"
                        _characterCustomizeStatus.value = "নতুন সাজ হোম ও ওভারলে ক্যারেক্টারে সেট হয়েছে!"
                        memoryRepo.addChatMessage(
                            text = caption,
                            isFromUser = false,
                            mediaType = "IMAGE",
                            mediaUri = newCharUri.toString(),
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                        if (settings.readChatRepliesAloud) {
                            CustomVoiceManager.speakTextWithVoiceSettings(
                                context = app,
                                text = caption,
                                pitchMultiplier = settings.effectiveVoicePitch(),
                                speedMultiplier = settings.effectiveVoiceSpeed(),
                                useModulationTrack = settings.shouldUseModulatedVoice()
                            )
                        }
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "পোশাক পরিবর্তন করা যায়নি।"
                        _characterCustomizeError.value = msg
                        _chatErrorMessage.value = msg
                    }
                )
            } else if (isPhotoEditFlow) {
                val editResult = GeminiImageStudio.generateOrEditPhoto(
                    context = app,
                    userInstruction = cleanText,
                    primaryImageUri = primaryImageUri,
                    secondaryImageUri = secondaryMediaUri
                )
                _isSendingChat.value = false
                _chatWorkingLabel.value = null
                editResult.fold(
                    onSuccess = { editedUri ->
                        val owner = settings.ownerName.ifBlank { "বস" }
                        val caption = "এই নাও $owner! তোমার কথামতো সুন্দর করে ফটোটা এডিট করে দিয়েছি—চাইলে গ্যালারিতে সেভ, শেয়ার বা আরও বদলাতে পারো!"
                        memoryRepo.addChatMessage(
                            text = caption,
                            isFromUser = false,
                            mediaType = "IMAGE",
                            mediaUri = editedUri.toString(),
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                        if (settings.readChatRepliesAloud) {
                            CustomVoiceManager.speakTextWithVoiceSettings(
                                context = app,
                                text = caption,
                                pitchMultiplier = settings.effectiveVoicePitch(),
                                speedMultiplier = settings.effectiveVoiceSpeed(),
                                useModulationTrack = settings.shouldUseModulatedVoice()
                            )
                        }
                    },
                    onFailure = { err ->
                        SharedGeminiRuntime.recordApiError(err.localizedMessage ?: "Photo edit failed", "PhotoEdit")
                        _chatErrorMessage.value = null
                        if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                            container.isAppCheckVerified.value = false
                        }
                    }
                )
            } else {
                val memories = memoryRepo.getMemoriesSnapshot()
                val result = chatEngine.sendChatMessage(
                    userText = cleanText,
                    settings = settings,
                    memories = memories,
                    recentHistory = recentBefore,
                    mediaUri = mediaUri,
                    mediaType = mediaType
                )

                _isSendingChat.value = false
                _chatWorkingLabel.value = null
                result.fold(
                    onSuccess = { reply ->
                        val sanitized = SpeechSanitizer.sanitizeReply(reply, settings.ownerName)
                        memoryRepo.addChatMessage(text = sanitized, isFromUser = false, syncStatus = "SENT", sessionId = activeSessionId)
                        if (settings.readChatRepliesAloud && sanitized.isNotBlank()) {
                            CustomVoiceManager.speakTextWithVoiceSettings(
                                context = app,
                                text = sanitized,
                                pitchMultiplier = settings.effectiveVoicePitch(),
                                speedMultiplier = settings.effectiveVoiceSpeed(),
                                useModulationTrack = settings.shouldUseModulatedVoice()
                            )
                        }
                    },
                    onFailure = { err ->
                        SharedGeminiRuntime.recordApiError(err.localizedMessage ?: "Chat response failed", "Chat")
                        _chatErrorMessage.value = null
                        if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                            container.isAppCheckVerified.value = false
                        }
                    }
                )
            }
        }
    }

    fun saveChatImageToGallery(uriString: String) {
        viewModelScope.launch {
            _chatErrorMessage.value = null
            GeminiImageStudio.saveImageUriToGallery(getApplication(), uriString).fold(
                onSuccess = { msg -> _chatActionStatus.value = msg },
                onFailure = { err -> _chatErrorMessage.value = err.localizedMessage ?: "ছবি গ্যালারিতে সেভ করা যায়নি।" }
            )
        }
    }

    fun shareChatImage(uriString: String) {
        GeminiImageStudio.shareImageUri(getApplication(), uriString).onFailure { err ->
            _chatErrorMessage.value = err.localizedMessage ?: "ছবি শেয়ার করা যায়নি।"
        }
    }

    fun clearChatActionStatus() {
        _chatActionStatus.value = null
    }

    fun sendVoiceMessageToApp(
        spokenText: String,
        targetAppName: String = "",
        recipientName: String = ""
    ) {
        if (isCurrentNonAdminRestricted()) {
            _chatErrorMessage.value = "সার্ভার শাটডাউন বা ডিভাইস ব্যান থাকায় ভয়েস মেসেজ পাঠানো বন্ধ রয়েছে।"
            return
        }
        val canAutoPaste = TempCodeUtils.canCurrentUserAutoPaste(
            isAdmin = _isAdmin.value,
            config = _accessConfig.value,
            userAccount = _selfUserAccount.value,
            locallyVerifiedHash = _localVerifiedTempHash.value
        )
        if (!canAutoPaste && !checkVoiceTalkAllowed()) {
            _chatErrorMessage.value = "ভয়েস মেসেজ পাঠাতে আগে এডমিনের অনুমতি বা ভেরিফাই কোড লাগবে।"
            return
        }

        val clean = spokenText.trim().ifBlank { uiState.value.latestQuickText.trim() }
        if (clean.isEmpty()) {
            _chatErrorMessage.value = "ভয়েস মেসেজ হিসেবে বৃষ্টি কী বলবে তা আগে লিখুন।"
            return
        }

        updateLatestQuickText(clean)
        _chatErrorMessage.value = null
        _chatActionStatus.value = null
        val isCurrentActiveApp = targetAppName.isBlank() ||
            targetAppName.equals("current", ignoreCase = true) ||
            targetAppName.contains("বর্তমান")

        if (isCurrentActiveApp && BrstiAccessibilityService.isConnected()) {
            // Put BRSTI in background briefly so target app's Mic record button is foreground
            _events.tryEmit(BrstiNavigationEvent.MoveToBackgroundForPaste)
        }

        viewModelScope.launch {
            _isSendingChat.value = true
            _chatWorkingLabel.value = "বৃষ্টির মিষ্টি কণ্ঠে ভয়েস মেসেজ তৈরি ও পাঠানো হচ্ছে…"
            if (isCurrentActiveApp && BrstiAccessibilityService.isConnected()) {
                delay(560L)
            }
            val resultJson = actionExecutor.sendVoiceMessage(
                spokenText = clean,
                appName = targetAppName,
                recipientName = recipientName
            )
            _isSendingChat.value = false
            _chatWorkingLabel.value = null

            val ok = resultJson["success"]?.toString() == "true"
            val msg = resultJson["message"]?.toString()?.trim('"')
            val err = resultJson["error"]?.toString()?.trim('"')
            if (ok) {
                _chatActionStatus.value = msg ?: "ভয়েস মেসেজ পাঠানো হয়েছে!"
            } else {
                _chatErrorMessage.value = err ?: "ভয়েস মেসেজ পাঠানো যায়নি।"
            }
        }
    }

    fun toggleReadChatRepliesAloud(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setReadChatRepliesAloud(enabled)
            if (!enabled) {
                CustomVoiceManager.stopPreview()
            }
        }
    }

    fun updateLatestQuickText(text: String) {
        val clean = text.trim()
        container.latestQuickText.value = clean
        viewModelScope.launch {
            settingsRepo.setLatestQuickText(clean)
        }
    }

    fun pasteAndSendTextToPreviousApp(text: String) {
        val app = getApplication<Application>()
        if (isCurrentNonAdminRestricted()) {
            _chatErrorMessage.value = "সার্ভার শাটডাউন বা ডিভাইস ব্যান থাকায় অটো-পেস্ট বন্ধ রয়েছে।"
            return
        }
        val canPaste = TempCodeUtils.canCurrentUserAutoPaste(
            isAdmin = _isAdmin.value,
            config = _accessConfig.value,
            userAccount = _selfUserAccount.value,
            locallyVerifiedHash = _localVerifiedTempHash.value
        )
        if (!canPaste) {
            _chatErrorMessage.value = "এডমিন বর্তমানে অন্য ইউজারদের অটো-পেস্ট অনুমতি বন্ধ রেখেছেন।"
            return
        }

        val clean = text.trim().ifBlank { uiState.value.latestQuickText.trim() }
        if (clean.isEmpty()) {
            _chatErrorMessage.value = "অন্য অ্যাপে পাঠানোর জন্য আগে কোনো টেক্সট লিখুন।"
            return
        }

        updateLatestQuickText(clean)
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Brsti Ai", clean))
        }

        val service = BrstiAccessibilityService.instance
        if (service == null) {
            _chatErrorMessage.value = "টেক্সট ক্লিপবোর্ডে কপি হয়েছে! অটো-পেস্ট ও সেন্ড করতে একবার Accessibility থেকে Brsti Ai চালু করুন।"
            runCatching { app.startActivity(PermissionManager.openAccessibilitySettingsIntent()) }
            return
        }

        _chatErrorMessage.value = null
        _events.tryEmit(BrstiNavigationEvent.MoveToBackgroundForPaste)
        viewModelScope.launch {
            delay(560L)
            service.pasteOrTypeText(clean, autoSubmit = true)
                .onFailure { err ->
                    _chatErrorMessage.value = err.localizedMessage ?: "অন্য অ্যাপে টেক্সট পেস্ট করা যায়নি।"
                }
        }
    }

    fun goToPhoneHomeScreen() {
        viewModelScope.launch {
            actionExecutor.execute("goToHomeScreen", emptyMap())
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            memoryRepo.clearChatHistory(_activeChatSessionId.value)
            _chatErrorMessage.value = null
        }
    }

    fun startNewConversation() {
        viewModelScope.launch {
            val created = memoryRepo.createChatSession("New Chat")
            _activeChatSessionId.value = created.id
            _chatErrorMessage.value = null
            _chatActionStatus.value = "নতুন চ্যাট শুরু হয়েছে"
        }
    }

    fun selectConversation(sessionId: String) {
        if (sessionId.isBlank()) return
        _activeChatSessionId.value = sessionId
        _chatErrorMessage.value = null
    }

    fun deleteConversation(sessionId: String) {
        viewModelScope.launch {
            memoryRepo.deleteChatSession(sessionId)
            memoryRepo.ensureDefaultChatSession()
            if (_activeChatSessionId.value == sessionId) {
                val remaining = uiState.value.chatSessions.firstOrNull { it.id != sessionId }?.id ?: "default"
                _activeChatSessionId.value = remaining
            }
            _chatErrorMessage.value = null
        }
    }

    fun clearChatError() {
        _chatErrorMessage.value = null
    }

    fun enrollOwnerVoice() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        if (!snap.recordAudioGranted) {
            _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            return
        }
        if (_isRecordingVoiceprint.value) return

        val challenge = OwnerVoiceVerifier.pickChallengePhrase((System.nanoTime() and 0x7FFFFFFFL).toInt())
        _voiceChallengePhrase.value = challenge

        viewModelScope.launch {
            val wasActive = container.isMicActive.value || container.isWakeStandbyActive.value
            val wasStandby = container.isWakeStandbyActive.value
            if (wasActive) {
                BrstiVoiceService.pauseForEnrollment(app)
                delay(350L)
            }

            _isRecordingVoiceprint.value = true
            _voiceprintProgress.value = 0f
            _voiceVerifyMessage.value = "শুনছি… স্পষ্ট করে বলুন: \"$challenge\""

            val sampleRes = OwnerVoiceVerifier.recordSample(
                durationMs = 3500L,
                onLevel = { _voiceprintLevel.value = it },
                onProgress = { _voiceprintProgress.value = it }
            )

            sampleRes.fold(
                onSuccess = { pcm ->
                    OwnerVoiceVerifier.buildProfile(pcm).fold(
                        onSuccess = { profile ->
                            val uid = adminCloudRepo.getStableDeviceId()
                            settingsRepo.saveOwnerVoiceProfile(profile, targetUid = uid)
                            settingsRepo.setOwnerVoiceVerifyEnabled(true)
                            var cloudNote = ""
                            if (_isAdmin.value) {
                                adminCloudRepo.syncAdminVoiceprintToCloud(profile, true)
                                    .onSuccess { cloudNote = " (ক্লাউডে স্থায়ীভাবে সংরক্ষিত)" }
                            }
                            _voiceVerifyMessage.value =
                                "লাইভ ভয়েস সেভ হয়েছে! গড় পিচ ${profile.pitchMeanHz.toInt()} Hz — এখন বৃষ্টি আপনার কণ্ঠ চিনতে পারবে$cloudNote।"
                        },
                        onFailure = { err ->
                            _voiceVerifyMessage.value = err.message ?: "ভয়েস রেকর্ড স্পষ্ট হয়নি, আবার চেষ্টা করুন।"
                        }
                    )
                },
                onFailure = { err ->
                    _voiceVerifyMessage.value = err.message ?: "ভয়েস রেকর্ড ব্যর্থ হয়েছে।"
                }
            )

            _isRecordingVoiceprint.value = false
            _voiceprintProgress.value = 0f
            _voiceprintLevel.value = 0f

            if (wasActive && !settingsRepo.getSnapshot().isMicMuted && AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                if (wasStandby) BrstiVoiceService.startWakeStandby(app)
                else BrstiVoiceService.startLive(app)
            }
        }
    }

    fun testOwnerVoice() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        if (!snap.recordAudioGranted) {
            _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            return
        }
        val profile = uiState.value.settings.ownerVoiceProfile
        if (profile == null || !profile.isEnrolled) {
            _voiceVerifyMessage.value = "আগে \"ভয়েস সেট করুন\" বাটনে আপনার কণ্ঠস্বর সেভ করুন।"
            return
        }
        if (_isRecordingVoiceprint.value) return

        val challenge = OwnerVoiceVerifier.pickChallengePhrase(((System.nanoTime() shr 4) and 0x7FFFFFFFL).toInt())
        _voiceChallengePhrase.value = challenge

        viewModelScope.launch {
            val wasActive = container.isMicActive.value || container.isWakeStandbyActive.value
            val wasStandby = container.isWakeStandbyActive.value
            if (wasActive) {
                BrstiVoiceService.pauseForEnrollment(app)
                delay(350L)
            }

            _isRecordingVoiceprint.value = true
            _voiceprintProgress.value = 0f
            _voiceVerifyMessage.value = "লাইভ ভয়েস যাচাই… বলুন: \"$challenge\""

            val sampleRes = OwnerVoiceVerifier.recordSample(
                durationMs = 2500L,
                onLevel = { _voiceprintLevel.value = it },
                onProgress = { _voiceprintProgress.value = it }
            )

            sampleRes.fold(
                onSuccess = { pcm ->
                    val result = OwnerVoiceVerifier.verifyAudioBuffer(pcm, profile)
                    _voiceVerifyMessage.value = result.reason
                },
                onFailure = { err ->
                    _voiceVerifyMessage.value = err.message ?: "ভয়েস টেস্ট ব্যর্থ হয়েছে।"
                }
            )

            _isRecordingVoiceprint.value = false
            _voiceprintProgress.value = 0f
            _voiceprintLevel.value = 0f

            if (wasActive && !settingsRepo.getSnapshot().isMicMuted && AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                if (wasStandby) BrstiVoiceService.startWakeStandby(app)
                else BrstiVoiceService.startLive(app)
            }
        }
    }

    fun clearOwnerVoiceProfile() {
        if (_isAdmin.value) {
            _voiceVerifyMessage.value = "এডমিনের ভয়েস প্রোফাইল স্থায়ী—এটি মুছে ফেলা যাবে না, শুধু আপডেট করতে পারবেন।"
            return
        }
        viewModelScope.launch {
            val uid = adminCloudRepo.getStableDeviceId()
            settingsRepo.saveOwnerVoiceProfile(null, targetUid = uid)
            _voiceVerifyMessage.value = "মালিকের ভয়েস প্রোফাইল মুছে ফেলা হয়েছে।"
        }
    }

    fun updateOwnerVoiceVerifyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setOwnerVoiceVerifyEnabled(enabled)
            val profile = settingsRepo.getSnapshot().ownerVoiceProfile
            if (_isAdmin.value && profile != null && profile.isEnrolled) {
                adminCloudRepo.syncAdminVoiceprintToCloud(profile, enabled)
            }
        }
    }

    fun updateAlwaysOnListening(enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            settingsRepo.setAlwaysOnListening(enabled)
            if (enabled && PermissionManager.hasPermission(app, Manifest.permission.RECORD_AUDIO) &&
                AppCheckTokenHelper.isAppCheckReadyForVoice(app) &&
                checkVoiceTalkAllowed()
            ) {
                settingsRepo.setMicMuted(false)
                BrstiVoiceService.startLive(app)
            }
        }
    }

    fun sendFallbackPrompt(prompt: String) {
        if (prompt.isBlank()) return
        if (!_isAdmin.value) {
            AbuseDetector.detectAbuseReason(prompt)?.let { reason ->
                triggerAutoAbuseBan(reason)
                return
            }
        }
        if (!hasUsableGeminiKey()) {
            _inlineError.value = "কথা বলতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        if (!checkVoiceTalkAllowed()) return
        val app = getApplication<Application>()
        if (!isNetworkAvailableNow(app)) {
            viewModelScope.launch {
                val settingsSnap = settingsRepo.getSnapshot()
                val offlineReply = com.example.device.OfflineCommandRouter.tryExecute(
                    rawText = prompt,
                    ownerName = settingsSnap.ownerName,
                    executor = actionExecutor
                )
                if (offlineReply != null) {
                    _inlineReplyText.value = offlineReply
                    _inlineStatus.value = "অফলাইন কমান্ড সম্পন্ন হয়েছে"
                }
            }
            return
        }
        if (!AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
            container.isAppCheckVerified.value = false
            _events.tryEmit(BrstiNavigationEvent.OpenAppSettings)
            return
        }
        val snap = PermissionManager.captureSnapshot(app)
        viewModelScope.launch {
            settingsRepo.setMicMuted(false)
            if (snap.recordAudioGranted && !liveManager.isRunning()) {
                container.isMicActive.value = true
                BrstiVoiceService.startLive(app)
            }
            liveManager.sendTextPrompt(prompt)
        }
    }

    fun sendInlineMessage(text: String, imageUri: Uri? = null) {
        val cleanText = text.trim()
        if (cleanText.isEmpty() && imageUri == null) return
        if (_isInlineSending.value) return
        if (!_isAdmin.value) {
            AbuseDetector.detectAbuseReason(cleanText)?.let { reason ->
                triggerAutoAbuseBan(reason)
                return
            }
        }
        if (!hasUsableGeminiKey()) {
            _inlineError.value = "কথা বলতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        if (!checkVoiceTalkAllowed()) {
            _inlineError.value = "কথা বলতে আগে এডমিনের অনুমতি বা ভেরিফাই কোড লাগবে।"
            return
        }

        val app = getApplication<Application>()
        val onlineNow = isNetworkAvailableNow(app)
        _isOnline.value = onlineNow

        viewModelScope.launch {
            val activeSessionId = _activeChatSessionId.value
            val recentBefore = memoryRepo.getRecentChatHistory(activeSessionId)
            val mediaType = if (imageUri != null) "IMAGE" else null
            val displayText = cleanText.ifBlank { "[ছবি পাঠানো হয়েছে]" }
            val isPhotoEditFlow = GeminiImageStudio.isPhotoEditOrGenRequest(
                prompt = cleanText,
                hasAttachedImage = imageUri != null,
                explicitEditMode = false
            )

            if (!onlineNow) {
                if (imageUri == null && cleanText.isNotEmpty()) {
                    val settingsSnap = settingsRepo.getSnapshot()
                    val offlineReply = com.example.device.OfflineCommandRouter.tryExecute(
                        rawText = cleanText,
                        ownerName = settingsSnap.ownerName,
                        executor = actionExecutor
                    )
                    if (offlineReply != null) {
                        memoryRepo.addChatMessage(text = displayText, isFromUser = true, syncStatus = "SENT", sessionId = activeSessionId)
                        memoryRepo.addChatMessage(text = offlineReply, isFromUser = false, syncStatus = "SENT", sessionId = activeSessionId)
                        _inlineError.value = null
                        _inlineReplyImageUri.value = null
                        _inlineReplyText.value = offlineReply
                        _inlineStatus.value = "অফলাইন কমান্ড সম্পন্ন হয়েছে"
                        return@launch
                    }
                }
                if (!_accessConfig.value.offlineModeEnabled) {
                    _inlineError.value = "এডমিন বর্তমানে অফলাইন মোড বন্ধ রেখেছেন। ইন্টারনেট সংযোগ চালু করে আবার চেষ্টা করুন।"
                    return@launch
                }
                memoryRepo.addChatMessage(
                    text = displayText,
                    isFromUser = true,
                    mediaType = mediaType,
                    mediaUri = imageUri?.toString(),
                    syncStatus = "PENDING",
                    forcePhotoEdit = isPhotoEditFlow,
                    sessionId = activeSessionId
                )
                _inlineError.value = null
                _inlineReplyImageUri.value = null
                _inlineReplyText.value = "আপনি এখন অফলাইনে আছেন — মেসেজটি সেভ হয়েছে, ইন্টারনেট এলেই অটোমেটিক উত্তর চলে আসবে।"
                _inlineStatus.value = "অফলাইন পেন্ডিং তালিকায় যুক্ত হয়েছে"
                return@launch
            }

            _isInlineSending.value = true
            _inlineError.value = null
            _inlineStatus.value = null

            memoryRepo.addChatMessage(
                text = displayText,
                isFromUser = true,
                mediaType = mediaType,
                mediaUri = imageUri?.toString(),
                syncStatus = "SENT",
                forcePhotoEdit = isPhotoEditFlow,
                sessionId = activeSessionId
            )

            val settings = settingsRepo.getSnapshot()
            val isCharacterStyleCmd = imageUri == null && GeminiImageStudio.isCharacterAppearanceRequest(cleanText)

            if (isCharacterStyleCmd) {
                _isCustomizingCharacter.value = true
                GeminiImageStudio.generateCustomNairaCharacter(
                    context = app,
                    styleInstruction = cleanText,
                    customFaceUri = settings.customFacePhotoUri
                ).fold(
                    onSuccess = { newCharUri ->
                        settingsRepo.saveCustomCharacterAppearance(newCharUri.toString(), cleanText)
                        val owner = settings.ownerName.ifBlank { "বস" }
                        val caption = "দেখো তো $owner! আমার নতুন পোশাক ও সাজ সেট হয়ে গেছে (মুখ ও বডি ঠিক রেখে)!"
                        _inlineReplyText.value = caption
                        _inlineReplyImageUri.value = newCharUri.toString()
                        _characterCustomizeStatus.value = "নতুন সাজ প্রয়োগ হয়েছে!"
                        memoryRepo.addChatMessage(
                            text = caption,
                            isFromUser = false,
                            mediaType = "IMAGE",
                            mediaUri = newCharUri.toString(),
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                    },
                    onFailure = { err ->
                        val msg = err.localizedMessage ?: "পোশাক পরিবর্তন করা যায়নি।"
                        _inlineError.value = msg
                        _characterCustomizeError.value = msg
                    }
                )
                _isCustomizingCharacter.value = false
            } else if (isPhotoEditFlow) {
                val primaryImageUri = imageUri ?: recentBefore
                    .lastOrNull { it.mediaType == "IMAGE" && !it.mediaUri.isNullOrBlank() }
                    ?.mediaUri
                    ?.let { Uri.parse(it) }
                GeminiImageStudio.generateOrEditPhoto(
                    context = app,
                    userInstruction = cleanText,
                    primaryImageUri = primaryImageUri,
                    secondaryImageUri = null
                ).fold(
                    onSuccess = { editedUri ->
                        val owner = settings.ownerName.ifBlank { "বস" }
                        val caption = "এই নাও $owner! ফটোটা এডিট করে দিয়েছি—গ্যালারিতে সেভ করতে পারো।"
                        _inlineReplyText.value = caption
                        _inlineReplyImageUri.value = editedUri.toString()
                        memoryRepo.addChatMessage(
                            text = caption,
                            isFromUser = false,
                            mediaType = "IMAGE",
                            mediaUri = editedUri.toString(),
                            syncStatus = "SENT",
                            sessionId = activeSessionId
                        )
                    },
                    onFailure = { err ->
                        SharedGeminiRuntime.recordApiError(err.localizedMessage ?: "Inline photo edit failed", "InlinePhotoEdit")
                        _inlineError.value = null
                    }
                )
            } else {
                val memories = memoryRepo.getMemoriesSnapshot()
                chatEngine.sendChatMessage(
                    userText = cleanText,
                    settings = settings,
                    memories = memories,
                    recentHistory = recentBefore,
                    mediaUri = imageUri,
                    mediaType = mediaType
                ).fold(
                    onSuccess = { reply ->
                        val sanitized = SpeechSanitizer.sanitizeReply(reply, settings.ownerName)
                        _inlineReplyText.value = sanitized
                        _inlineReplyImageUri.value = null
                        memoryRepo.addChatMessage(text = sanitized, isFromUser = false, syncStatus = "SENT", sessionId = activeSessionId)
                    },
                    onFailure = { err ->
                        SharedGeminiRuntime.recordApiError(err.localizedMessage ?: "Inline chat failed", "InlineChat")
                        _inlineError.value = null
                    }
                )
            }
            _isInlineSending.value = false
        }
    }

    fun saveInlineImageToGallery(uriString: String) {
        viewModelScope.launch {
            _inlineError.value = null
            GeminiImageStudio.saveImageUriToGallery(getApplication(), uriString).fold(
                onSuccess = { msg -> _inlineStatus.value = msg },
                onFailure = { err -> _inlineError.value = err.localizedMessage ?: "ছবি সেভ করা যায়নি।" }
            )
        }
    }

    fun clearInlineReply() {
        _inlineReplyText.value = null
        _inlineReplyImageUri.value = null
        _inlineError.value = null
        _inlineStatus.value = null
    }

    fun generateCodeEffect(prompt: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _isGeneratingCode.value) return
        if (!_isAdmin.value) {
            AbuseDetector.detectAbuseReason(cleanPrompt)?.let { reason ->
                triggerAutoAbuseBan(reason)
                return
            }
        }
        if (!hasUsableGeminiKey()) {
            _codeStudioError.value = "কোড তৈরি করতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        if (!checkVoiceTalkAllowed()) {
            _codeStudioError.value = "ব্যবহার করতে আগে এডমিনের অনুমতি বা ভেরিফাই কোড দিন।"
            return
        }

        viewModelScope.launch {
            _isGeneratingCode.value = true
            _codeStudioError.value = null
            _codeStudioStatus.value = null
            val ownerName = settingsRepo.getSnapshot().ownerName.ifBlank { "বস" }
            GeminiCodeStudioEngine.generateEffectCode(
                prompt = cleanPrompt,
                existingHtml = _codeStudioHtml.value,
                ownerName = ownerName
            ).fold(
                onSuccess = { res ->
                    _codeStudioHtml.value = res.htmlCode
                    _codeStudioExplanation.value = res.bengaliSummary
                    _codeStudioStatus.value = "লাইভ প্রিভিউ তৈরি হয়েছে!"
                },
                onFailure = { err ->
                    SharedGeminiRuntime.recordApiError(err.localizedMessage ?: "Code studio generation failed", "CodeStudio")
                    _codeStudioError.value = null
                }
            )
            _isGeneratingCode.value = false
        }
    }

    fun saveCodePreviewBitmapToGallery(bitmap: Bitmap) {
        viewModelScope.launch {
            _codeStudioError.value = null
            GeminiImageStudio.saveBitmapToGallery(
                context = getApplication(),
                bitmap = bitmap,
                folderName = "Brsti Studio",
                prefix = "Brsti_Studio_"
            ).fold(
                onSuccess = { msg -> _codeStudioStatus.value = msg },
                onFailure = { err -> _codeStudioError.value = err.localizedMessage ?: "প্রিভিউ সেভ করা যায়নি।" }
            )
        }
    }

    fun resetCodeStudio() {
        _codeStudioHtml.value = ""
        _codeStudioExplanation.value = ""
        _codeStudioStatus.value = null
        _codeStudioError.value = null
    }

    fun clearCodeStudioMessages() {
        _codeStudioStatus.value = null
        _codeStudioError.value = null
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
        container.voiceVerificationNotice.value = null
    }

    fun confirmPendingAction() {
        _pendingConfirmation.value = null
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
    }

    fun setSelectedVisionBitmap(bitmap: Bitmap?, autoQuestion: String? = null) {
        _selectedBitmap.value = bitmap
        _visionResult.value = null
        _visionError.value = null
        if (bitmap != null && !autoQuestion.isNullOrBlank()) {
            analyzeSelectedVision(autoQuestion)
        }
    }

    fun analyzeSelectedVision(question: String) {
        val bitmap = _selectedBitmap.value ?: return
        if (!hasUsableGeminiKey()) {
            _visionError.value = "ছবি বিশ্লেষণ করতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        viewModelScope.launch {
            _isAnalyzingVision.value = true
            _visionError.value = null
            val ownerName = uiState.value.settings.ownerName
            val result = visionAnalyzer.analyzeImage(bitmap, question, ownerName)
            _isAnalyzingVision.value = false
            result.fold(
                onSuccess = { text ->
                    _visionResult.value = text
                    if (liveManager.isRunning()) {
                        liveManager.injectContextNote("System visual analysis of owner's photo: $text. Briefly summarize it naturally in cute Bengali.")
                    }
                },
                onFailure = { e ->
                    SharedGeminiRuntime.recordApiError(e.localizedMessage ?: "Vision analysis failed", "Vision")
                    _visionError.value = null
                }
            )
        }
    }

    fun requestCameraWithApproval(@Suppress("UNUSED_PARAMETER") reason: String = "") {
        _events.tryEmit(BrstiNavigationEvent.LaunchCameraCapture)
    }

    fun onVideoCallStarted() {
        val app = getApplication<Application>()
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        viewModelScope.launch {
            settingsRepo.setMicMuted(false)
            _statusBanner.value = null
            if (snap.recordAudioGranted && AppCheckTokenHelper.isAppCheckReadyForVoice(app) &&
                checkVoiceTalkAllowed() &&
                !container.isMicActive.value && !liveManager.isRunning()
            ) {
                BrstiVoiceService.startLive(app)
            }
            if (AppCheckTokenHelper.isAppCheckReadyForVoice(app)) {
                liveManager.injectContextNote(
                    "System note: The owner has started a LIVE VIDEO CALL with you right now! You can see their live camera feed. Greet them excitedly in cute Bengali and comment naturally on what you see."
                )
            }
        }
    }

    fun sendLiveVideoFrame(jpegBytes: ByteArray) {
        liveManager.sendLiveVideoFrame(jpegBytes)
    }

    fun onVideoCallEnded() {
        liveManager.clearLiveVideoState()
        liveManager.injectContextNote(
            "System note: The owner ended the video call camera feed and returned to voice-only mode."
        )
    }

    fun toggleScreenShare() {
        if (container.isScreenSharing.value) {
            stopScreenShare()
        } else {
            _events.tryEmit(BrstiNavigationEvent.RequestScreenShare)
        }
    }

    fun stopScreenShare() {
        ScreenShareService.stop(getApplication())
        container.isScreenSharing.value = false
        liveManager.onScreenShareEnded()
    }

    fun onScreenSharePermissionResult(resultCode: Int, data: Intent?) {
        val app = getApplication<Application>()
        if (resultCode != Activity.RESULT_OK || data == null) {
            return
        }
        ScreenShareService.start(app, resultCode, data)
        val snap = PermissionManager.captureSnapshot(app)
        _permissions.value = snap
        viewModelScope.launch {
            settingsRepo.setMicMuted(false)
            if (snap.recordAudioGranted && AppCheckTokenHelper.isAppCheckReadyForVoice(app) && checkVoiceTalkAllowed()) {
                if (!container.isMicActive.value && !liveManager.isRunning()) {
                    BrstiVoiceService.startLive(app)
                }
            } else if (!snap.recordAudioGranted) {
                _events.tryEmit(BrstiNavigationEvent.RequestMicPermission)
            }
        }
    }

    // AssistantActionHost callbacks (direct execution, no confirmation cards)
    override fun stageConfirmation(confirmation: PendingActionConfirmation) {
        if (confirmation is PendingActionConfirmation.PhotoCapture) {
            _events.tryEmit(BrstiNavigationEvent.LaunchCameraCapture)
            return
        }
        actionExecutor.executeConfirmedAction(confirmation)
    }

    override fun openMediaVisionPicker() {
        _events.tryEmit(BrstiNavigationEvent.OpenMediaVision)
    }

    override fun launchDirectCameraCapture() {
        _events.tryEmit(BrstiNavigationEvent.LaunchCameraCapture)
    }

    override fun openLiveVideoCall() {
        _events.tryEmit(BrstiNavigationEvent.OpenLiveVideoCall)
    }

    override fun openScreenShareConsent() {
        if (!container.isScreenSharing.value) {
            _events.tryEmit(BrstiNavigationEvent.RequestScreenShare)
        }
    }

    override fun stopScreenShareFromAssistant() {
        stopScreenShare()
    }

    override fun openBrstiAppSettings() {
        _events.tryEmit(BrstiNavigationEvent.OpenAppSettings)
    }

    override fun openPhotoEditor() {
        _events.tryEmit(BrstiNavigationEvent.OpenChatStudio)
    }

    override fun openSmartHub() {
        _events.tryEmit(BrstiNavigationEvent.OpenSmartHub)
    }

    override fun openControlCenter() {
        _events.tryEmit(BrstiNavigationEvent.OpenControlCenter)
    }

    override fun requestSleepMode() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val settings = settingsRepo.getSnapshot()
            if (settings.wakeWordEnabled &&
                PermissionManager.hasPermission(app, Manifest.permission.RECORD_AUDIO) &&
                AppCheckTokenHelper.isAppCheckReadyForVoice(app) &&
                checkVoiceTalkAllowed()
            ) {
                BrstiVoiceService.startWakeStandby(app)
            } else {
                settingsRepo.setMicMuted(true)
                BrstiVoiceService.stop(app)
            }
        }
    }

    override fun requestRuntimePermissionHint(permissionName: String) {
        _events.tryEmit(BrstiNavigationEvent.RequestPermissionHint(permissionName))
    }

    override fun customizeNairaAppearance(instruction: String) {
        customizeCharacterAppearance(instruction)
    }

    fun uploadCharacterFacePhoto(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _isCustomizingCharacter.value = true
            _characterCustomizeError.value = null
            _characterCustomizeStatus.value = "মুখের ছবি সংরক্ষণ করা হচ্ছে…"
            val savedRes = GeminiImageStudio.savePickedFacePhotoInternally(app, uri)
            savedRes.fold(
                onSuccess = { faceUri ->
                    val faceStr = faceUri.toString()
                    settingsRepo.saveCustomFacePhotoUri(faceStr)
                    if (!isNetworkAvailableNow(app)) {
                        _isCustomizingCharacter.value = false
                        _characterCustomizeStatus.value =
                            "মুখের ছবি সেভ হয়েছে! ইন্টারনেট এলে আপনার এই মুখের সাথে রেফারেন্স বডি ও নতুন সাজ প্রয়োগ করতে পারবেন।"
                        return@fold
                    }
                    _characterCustomizeStatus.value = "আপনার মুখ রেফারেন্স বডিতে হুবহু বসিয়ে 3D সাজ তৈরি হচ্ছে…"
                    val currentStyle = settingsRepo.getSnapshot().characterStyleSummary
                    val genRes = GeminiImageStudio.generateCustomNairaCharacter(
                        context = app,
                        styleInstruction = currentStyle,
                        customFaceUri = faceStr
                    )
                    _isCustomizingCharacter.value = false
                    genRes.fold(
                        onSuccess = { charUri ->
                            settingsRepo.saveCustomCharacterAppearance(
                                characterUri = charUri.toString(),
                                styleSummary = currentStyle.ifBlank { "কাস্টম মুখ ও বাংলাদেশি থ্রি-পিস" }
                            )
                            _characterCustomizeStatus.value = "আপনার মুখ হুবহু রেখে নতুন 3D ক্যারেক্টার প্রস্তুত হয়েছে!"
                        },
                        onFailure = { err ->
                            _characterCustomizeError.value = err.localizedMessage ?: "মুখ বসাতে সমস্যা হয়েছে—আবার 'প্রয়োগ করুন' চাপুন।"
                        }
                    )
                },
                onFailure = { err ->
                    _isCustomizingCharacter.value = false
                    _characterCustomizeError.value = err.localizedMessage ?: "মুখের ছবি সেভ করা যায়নি।"
                }
            )
        }
    }

    fun customizeCharacterAppearance(instruction: String) {
        val clean = instruction.trim()
        if (clean.equals("reset", ignoreCase = true) ||
            clean.equals("default", ignoreCase = true) ||
            clean.contains("রিসেট") ||
            clean.contains("আগের মতো")
        ) {
            resetCharacterAppearance(clearFaceToo = false)
            return
        }
        val app = getApplication<Application>()
        if (_isCustomizingCharacter.value) return
        if (!hasUsableGeminiKey()) {
            _characterCustomizeError.value = "সাজ পরিবর্তন করতে আগে Settings -> Personal থেকে Gemini API Key বসাও।"
            return
        }
        if (!checkVoiceTalkAllowed()) {
            _characterCustomizeError.value = "ব্যবহার করতে আগে এডমিনের অনুমতি বা ভেরিফাই কোড দিন।"
            return
        }
        if (!isNetworkAvailableNow(app)) {
            _characterCustomizeError.value = "নতুন পোশাক ও সাজ তৈরি করতে ইন্টারনেট সংযোগ প্রয়োজন।"
            return
        }
        viewModelScope.launch {
            val snap = settingsRepo.getSnapshot()
            if (clean.isEmpty() && snap.customFacePhotoUri.isBlank()) {
                _characterCustomizeError.value = "আগে একটি মুখের ছবি দিন অথবা কী পোশাক/ডিজাইন চান লিখুন।"
                return@launch
            }
            _isCustomizingCharacter.value = true
            _characterCustomizeError.value = null
            _characterCustomizeStatus.value = "মুখ ও বডি ঠিক রেখে বৃষ্টির নতুন সাজ তৈরি হচ্ছে… (৩০-৬০ সেকেন্ড)"
            GeminiImageStudio.generateCustomNairaCharacter(
                context = app,
                styleInstruction = clean,
                customFaceUri = snap.customFacePhotoUri
            ).fold(
                onSuccess = { charUri ->
                    settingsRepo.saveCustomCharacterAppearance(
                        characterUri = charUri.toString(),
                        styleSummary = clean.ifBlank { snap.characterStyleSummary }
                    )
                    _characterCustomizeStatus.value = "বৃষ্টির নতুন পোশাক ও সাজ সেট হয়ে গেছে!"
                    _statusBanner.value = "বৃষ্টির নতুন পোশাক ও সাজ আপডেট হয়েছে!"
                },
                onFailure = { err ->
                    _characterCustomizeError.value = err.localizedMessage ?: "নতুন সাজ তৈরি করা যায়নি।"
                }
            )
            _isCustomizingCharacter.value = false
        }
    }

    fun resetCharacterAppearance(clearFaceToo: Boolean = false) {
        viewModelScope.launch {
            settingsRepo.resetCharacterAppearance(clearFaceToo = clearFaceToo)
            _characterCustomizeError.value = null
            _characterCustomizeStatus.value = if (clearFaceToo) {
                "বৃষ্টির আসল মুখ ও বাংলাদেশি থ্রি-পিস লুক রিসেট হয়েছে।"
            } else {
                "পোশাক ও ডিজাইন বাংলাদেশি থ্রি-পিস লুকে ফিরে এসেছে।"
            }
        }
    }

    fun clearCharacterCustomizeMessages() {
        _characterCustomizeStatus.value = null
        _characterCustomizeError.value = null
    }

    // Settings & Memory actions
    fun updateOwnerName(name: String) = viewModelScope.launch {
        settingsRepo.setOwnerName(name)
        adminCloudRepo.updateCurrentUserDisplayName(name)
    }
    fun updateVoice(voice: String) = viewModelScope.launch { settingsRepo.setAssistantVoice(voice) }
    fun updateLanguage(mode: String) = viewModelScope.launch { settingsRepo.setLanguageMode(mode) }
    fun updateWakeWordEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        viewModelScope.launch { settingsRepo.setWakeWordEnabled(enabled) }
        if (enabled &&
            PermissionManager.hasPermission(app, Manifest.permission.RECORD_AUDIO) &&
            AppCheckTokenHelper.isAppCheckReadyForVoice(app) &&
            checkVoiceTalkAllowed()
        ) {
            if (!container.isMicActive.value && !uiState.value.settings.isMicMuted) {
                BrstiVoiceService.startWakeStandby(app)
            }
        } else if (!enabled && container.isWakeStandbyActive.value) {
            BrstiVoiceService.stop(app)
        }
    }
    fun updateMemoryConsent(granted: Boolean) = viewModelScope.launch { settingsRepo.setMemoryConsent(granted) }
    fun updateLiveSubtitles(enabled: Boolean) = viewModelScope.launch { settingsRepo.setLiveSubtitles(enabled) }
    fun deleteMemory(key: String) = viewModelScope.launch { memoryRepo.deleteMemory(key) }
    fun clearMemories() = viewModelScope.launch { memoryRepo.clearMemories() }
    fun toggleReminder(id: Long, completed: Boolean) = viewModelScope.launch { memoryRepo.toggleReminder(id, completed) }
    fun deleteReminder(id: Long) = viewModelScope.launch { memoryRepo.deleteReminder(id) }

    fun uploadCustomVoiceAudio(uri: Uri) {
        viewModelScope.launch {
            _customVoiceMessage.value = "ভয়েস অডিও বিশ্লেষণ হচ্ছে…"
            val res = CustomVoiceManager.importAndAnalyzeAudio(getApplication(), uri)
            res.fold(
                onSuccess = { analysis ->
                    settingsRepo.saveCustomVoiceUpload(
                        audioPath = analysis.storedFilePath,
                        displayName = analysis.displayName,
                        detectedHz = analysis.detectedPitchHz,
                        pitchMultiplier = analysis.recommendedTtsPitch,
                        speedMultiplier = analysis.recommendedSpeechRate
                    )
                    val updated = settingsRepo.getSnapshot()
                    val memories = memoryRepo.getMemoriesSnapshot()
                    liveManager.updateSettingsSnapshot(updated, memories)
                    _customVoiceMessage.value =
                        "\"${analysis.displayName}\" আপলোড সম্পন্ন! পিচ ${String.format("%.2fx", updated.customVoicePitchMultiplier)} ও গতি ${String.format("%.2fx", updated.customVoiceSpeedMultiplier)} — \"কণ্ঠ টেস্ট\" চেপে শুনুন।"
                },
                onFailure = { err ->
                    _customVoiceMessage.value = err.localizedMessage ?: "ভয়েস আপলোড ব্যর্থ হয়েছে।"
                }
            )
        }
    }

    fun updateCustomVoiceTuning(pitchMultiplier: Float, speedMultiplier: Float) {
        viewModelScope.launch {
            settingsRepo.updateCustomVoiceTuning(pitchMultiplier, speedMultiplier)
            val updated = settingsRepo.getSnapshot()
            liveManager.updateSettingsSnapshot(updated, memoryRepo.getMemoriesSnapshot())
            _customVoiceMessage.value =
                "ভয়েস টিউন আপডেট হয়েছে (পিচ ${String.format("%.2fx", updated.customVoicePitchMultiplier)}, গতি ${String.format("%.2fx", updated.customVoiceSpeedMultiplier)})।"
        }
    }

    fun selectVoicePreset(preset: String) {
        viewModelScope.launch {
            settingsRepo.setVoiceProfilePreset(preset)
            val updated = settingsRepo.getSnapshot()
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(updated, memoryRepo.getMemoriesSnapshot())
            _customVoiceMessage.value = when (updated.voiceProfilePreset) {
                com.example.data.local.SettingsRepository.VOICE_PRESET_POOJA ->
                    "\"Pooja • মিষ্টি এনিমি মেয়ে\" কণ্ঠ চালু হয়েছে! 'কণ্ঠ টেস্ট' চেপে শুনুন।"
                com.example.data.local.SettingsRepository.VOICE_PRESET_CUSTOM ->
                    "আপলোড করা কাস্টম ভয়েস প্রোফাইল চালু হয়েছে।"
                else -> "স্বাভাবিক বাংলা মেয়ে কণ্ঠ (Leda) চালু হয়েছে।"
            }
        }
    }

    fun toggleCustomVoiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setCustomVoiceEnabled(enabled)
            val updated = settingsRepo.getSnapshot()
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(updated, memoryRepo.getMemoriesSnapshot())
            _customVoiceMessage.value = if (enabled) {
                "কাস্টম আপলোড করা ভয়েস প্রোফাইল চালু হয়েছে।"
            } else {
                "\"Pooja • মিষ্টি এনিমি মেয়ে\" কণ্ঠ চালু করা হয়েছে।"
            }
        }
    }

    fun testBrstiCustomVoiceSpeech() {
        val currentSettings = uiState.value.settings
        val isPooja = currentSettings.voiceProfilePreset == com.example.data.local.SettingsRepository.VOICE_PRESET_POOJA
        _customVoiceMessage.value = if (isPooja) {
            "Pooja মিষ্টি কণ্ঠে বৃষ্টি কথা বলছে…"
        } else {
            "নতুন কণ্ঠে বৃষ্টি কথা বলছে…"
        }
        CustomVoiceManager.speakBrstiSynthesizedSample(
            context = getApplication(),
            ownerName = currentSettings.ownerName,
            pitchMultiplier = currentSettings.effectiveVoicePitch(),
            speedMultiplier = currentSettings.effectiveVoiceSpeed(),
            isPoojaPreset = isPooja,
            onComplete = { _customVoiceMessage.value = "কণ্ঠ টেস্ট সম্পন্ন! পিচ/গতি পরিবর্তন করে আবার টেস্ট করতে পারেন।" },
            onError = { msg -> _customVoiceMessage.value = msg }
        )
    }

    fun previewCustomVoiceAudio() {
        val path = uiState.value.settings.customVoiceAudioPath
        if (path.isBlank()) {
            _customVoiceMessage.value = "আগে একটি ভয়েস অডিও আপলোড করুন।"
            return
        }
        _customVoiceMessage.value = "আপলোড করা মূল অডিও ফাইল শোনানো হচ্ছে…"
        CustomVoiceManager.playPreview(
            filePath = path,
            onComplete = { _customVoiceMessage.value = "মূল অডিও প্রিভিউ সম্পন্ন।" },
            onError = { msg -> _customVoiceMessage.value = msg }
        )
    }

    fun clearCustomVoiceAudio() {
        viewModelScope.launch {
            val path = settingsRepo.getSnapshot().customVoiceAudioPath
            CustomVoiceManager.deleteStoredVoice(path)
            settingsRepo.clearCustomVoiceUpload()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            _customVoiceMessage.value = "আপলোড করা কণ্ঠ মুছে ফেলা হয়েছে।"
        }
    }

    // -------------------------------------------------------------------------
    // Brsti Ai Onboarding, Security PIN, Subscription Quota & Companion Controls
    // -------------------------------------------------------------------------

    private fun startVoiceQuotaTicker() {
        usageTickerJob?.cancel()
        usageTickerJob = viewModelScope.launch {
            var pendingReportSeconds = 0
            combine(container.isMicActive, container.isScreenSharing) { mic, ss -> mic || ss }
                .collectLatest { active ->
                    val app = getApplication<Application>()
                    val deviceId = adminCloudRepo.getStableDeviceId()
                    if (!active) {
                        if (pendingReportSeconds > 0) {
                            val flushSec = pendingReportSeconds
                            pendingReportSeconds = 0
                            subscriptionClient.reportUsageSeconds(
                                deviceId = deviceId,
                                userName = settingsRepo.getSnapshot().ownerName,
                                addSeconds = flushSec
                            )
                        }
                        return@collectLatest
                    }
                    while (true) {
                        val sub = securityStore.fullState.value.subscription
                        if (sub.effectiveIsPro || sub.isAdminAccount || isEffectiveAdmin()) {
                            delay(5_000L)
                            continue
                        }
                        if (!sub.canUseVoiceSession) {
                            if (pendingReportSeconds > 0) {
                                val flushSec = pendingReportSeconds
                                pendingReportSeconds = 0
                                subscriptionClient.reportUsageSeconds(
                                    deviceId = deviceId,
                                    userName = settingsRepo.getSnapshot().ownerName,
                                    addSeconds = flushSec
                                )
                            }
                            BrstiVoiceService.muteKeepingOverlay(app)
                            stopScreenShare()
                            triggerQuotaExpiredPrompt("আজকের ফ্রি ভয়েস সময় শেষ! আনলিমিটেড ব্যবহার করতে bKash দিয়ে Subscription নিন।")
                            break
                        }
                        delay(1_000L)
                        securityStore.incrementLocalUsedSeconds(1)
                        pendingReportSeconds += 1
                        if (pendingReportSeconds >= 15 || !securityStore.fullState.value.subscription.canUseVoiceSession) {
                            val toSend = pendingReportSeconds
                            pendingReportSeconds = 0
                            subscriptionClient.reportUsageSeconds(
                                deviceId = deviceId,
                                userName = settingsRepo.getSnapshot().ownerName,
                                addSeconds = toSend
                            )
                        }
                    }
                }
        }
    }

    fun syncSubscriptionWithServer() {
        viewModelScope.launch {
            val deviceId = adminCloudRepo.getStableDeviceId()
            val owner = settingsRepo.getSnapshot().ownerName
            val hasKey = securityStore.fullState.value.hasGeminiApiKey
            subscriptionClient.syncSubscriptionStatus(
                deviceId = deviceId,
                userName = owner,
                hasGeminiKey = hasKey
            )
            if (isCurrentNonAdminRestricted()) {
                stopAllAssistantServicesForRestriction()
            }
        }
    }

    fun registerDeviceOnCloud() {
        viewModelScope.launch {
            val deviceId = adminCloudRepo.getStableDeviceId()
            val owner = settingsRepo.getSnapshot().ownerName
            val hasKey = securityStore.fullState.value.hasGeminiApiKey
            subscriptionClient.registerUserOnServer(
                deviceId = deviceId,
                userName = owner,
                hasGeminiKey = hasKey
            )
            if (isCurrentNonAdminRestricted()) {
                stopAllAssistantServicesForRestriction()
            }
        }
    }

    suspend fun activateProLicense(licenseKey: String): Pair<Boolean, String> {
        val deviceId = adminCloudRepo.getStableDeviceId()
        val owner = settingsRepo.getSnapshot().ownerName
        val outcome = subscriptionClient.activateLicense(
            licenseKey = licenseKey,
            deviceId = deviceId,
            userName = owner
        )
        if (outcome.success) {
            _statusBanner.value = outcome.message
            _showQuotaExpiredDialog.value = false
        }
        return outcome.success to outcome.message
    }

    suspend fun submitBkashPaymentRequest(
        plan: com.example.data.local.SubscriptionPlanItem,
        senderNumber: String,
        trxId: String
    ): Pair<Boolean, String> {
        val deviceId = adminCloudRepo.getStableDeviceId()
        val owner = settingsRepo.getSnapshot().ownerName.ifBlank { "Brsti User" }
        val result = subscriptionClient.submitBkashRequest(
            deviceId = deviceId,
            userName = owner,
            plan = plan,
            senderNumber = senderNumber,
            trxId = trxId
        )
        return result.fold(
            onSuccess = { msg ->
                _statusBanner.value = msg
                true to msg
            },
            onFailure = { err ->
                false to (err.localizedMessage ?: "bKash রিকোয়েস্ট পাঠানো যায়নি।")
            }
        )
    }

    fun onAdminSubscriptionRequestAction(requestId: String, action: String) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.subscriptionRequestAction(token, requestId, action).fold(
                onSuccess = { status ->
                    _adminWebStatusMessage.value = when (status) {
                        "APPROVED" -> "পেমেন্ট অ্যাপ্রুভ হয়েছে! ইউজারের Pro চালু হয়ে গেছে।"
                        "REVOKED" -> "সাবস্ক্রিপশন বাতিল (Revoked) করা হয়েছে।"
                        else -> "পেমেন্ট রিকোয়েস্ট রিজেক্ট করা হয়েছে।"
                    }
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "আপডেট করা যায়নি।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun onAdminGiftSubscription(
        deviceId: String,
        userName: String,
        action: String,
        durationDays: Int,
        planName: String
    ) {
        val token = _adminToken.value
        if (token.isBlank() || deviceId.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.giftOrRevokeSubscription(
                token = token,
                deviceId = deviceId,
                action = action,
                durationDays = durationDays,
                planName = planName,
                userName = userName
            ).fold(
                onSuccess = { resultAction ->
                    _adminWebStatusMessage.value = if (resultAction == "GIFT") {
                        val daysLabel = if (durationDays <= 0) "লাইফটাইম" else "$durationDays দিন"
                        "$userName-কে $daysLabel PRO সাবস্ক্রিপশন গিফট করা হয়েছে!"
                    } else {
                        "$userName-এর PRO সাবস্ক্রিপশন তুলে নেওয়া হয়েছে (Free Mode)।"
                    }
                    refreshAdminWebDashboard()
                    syncSubscriptionWithServer()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "সাবস্ক্রিপশন আপডেট ব্যর্থ।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun toggleAdminNotificationAnnounce(enabled: Boolean) {
        if (!isEffectiveAdmin()) return
        securityStore.setAdminNotificationAnnounceEnabled(enabled)
    }

    fun toggleAdminBatteryAnnounce(enabled: Boolean) {
        if (!isEffectiveAdmin()) return
        securityStore.setAdminBatteryAnnounceEnabled(enabled)
        if (enabled) {
            com.example.service.AdminAnnouncer.speakCurrentBatteryPercent(getApplication())
        }
    }

    fun toggleAdminCallGuardian(enabled: Boolean) {
        if (!isEffectiveAdmin()) return
        securityStore.setAdminCallGuardianEnabled(enabled)
    }

    fun announceBatteryNowForAdmin() {
        if (!isEffectiveAdmin()) return
        val pct = com.example.service.AdminAnnouncer.speakCurrentBatteryPercent(getApplication())
        if (pct >= 0) {
            _statusBanner.value = "ব্যাটারি এখন $pct% — অ্যাডমিন ভয়েসে জানানো হয়েছে।"
        }
    }

    fun saveOnboardingGeminiKey(rawKey: String) {
        val clean = rawKey.trim()
        securityStore.saveGeminiApiKey(clean)
        SharedGeminiRuntime.updateConfig(
            context = getApplication(),
            enabled = clean.isNotBlank(),
            apiKey = clean
        )
        chatEngine.resetModelCache()
        container.isAppCheckVerified.value = true
        liveManager.onAppCheckTokenVerified()
        registerDeviceOnCloud()
    }

    fun skipOnboardingGeminiKey() {
        securityStore.saveGeminiApiKey("")
        SharedGeminiRuntime.updateConfig(
            context = getApplication(),
            enabled = false,
            apiKey = ""
        )
        _statusBanner.value = "Key ছাড়া প্রবেশ করেছেন—কথা বলতে Settings -> Personal থেকে Gemini Key বসান।"
        registerDeviceOnCloud()
    }

    fun completeOnboarding(ownerName: String) {
        val cleanName = ownerName.trim().ifBlank { "Friend" }
        viewModelScope.launch {
            settingsRepo.setOwnerName(cleanName)
            _currentUserDisplayName.value = cleanName
            securityStore.setOnboardingCompleted(true)
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            registerDeviceOnCloud()
            userManuallyMutedThisSession = false
            hasAutoStartedThisLaunch = false
            autoStartHandsFreeIfPermitted(forceAutoTalkOnLaunch = true)
        }
    }

    fun updatePersonalAccount(ownerName: String, geminiKey: String, youtubeKey: String) {
        viewModelScope.launch {
            val cleanName = ownerName.trim().ifBlank { "Friend" }
            settingsRepo.setOwnerName(cleanName)
            _currentUserDisplayName.value = cleanName
            val cleanGemini = geminiKey.trim()
            if (cleanGemini.isNotBlank()) {
                securityStore.saveGeminiApiKey(cleanGemini)
                SharedGeminiRuntime.updateConfig(
                    context = getApplication(),
                    enabled = true,
                    apiKey = cleanGemini
                )
                container.isAppCheckVerified.value = true
                liveManager.onAppCheckTokenVerified()
                _chatErrorMessage.value = null
                _inlineError.value = null
                _visionError.value = null
                _codeStudioError.value = null
            }
            if (youtubeKey.isNotBlank()) {
                securityStore.saveYoutubeApiKey(youtubeKey.trim())
            }
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            registerDeviceOnCloud()
            _statusBanner.value = "Account aur API keys surakshit save ho gaye!"
            if (cleanGemini.isNotBlank()) {
                autoStartHandsFreeIfPermitted()
            }
        }
    }

    fun verifySixDigitPin(pin: String): Boolean = securityStore.verifySixDigitPin(pin)

    fun saveSixDigitPin(pin: String): Boolean = securityStore.saveSixDigitPin(pin)

    fun togglePinLock(enabled: Boolean) = securityStore.setPinLockEnabled(enabled)

    fun clearPinLock() = securityStore.clearPinLock()

    fun toggleBiometricLock(enabled: Boolean) = securityStore.setBiometricLockEnabled(enabled)

    fun toggleVoiceLock(enabled: Boolean) {
        securityStore.setVoiceLockEnabled(enabled)
        updateOwnerVoiceVerifyEnabled(enabled)
    }

    fun addBrstiRule(rule: String) {
        securityStore.addBrstiRule(rule)
        viewModelScope.launch {
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            _statusBanner.value = "Brsti ka naya rule save ho gaya!"
        }
    }

    fun removeBrstiRule(rule: String) {
        securityStore.removeBrstiRule(rule)
        viewModelScope.launch {
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
        }
    }

    fun setSecretMoodMode(mode: String) {
        securityStore.setSecretMoodMode(mode)
        viewModelScope.launch {
            chatEngine.resetModelCache()
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            _statusBanner.value = "Companion mood '$mode' active hai"
        }
    }

    fun cycleUserMoodTag() {
        val moods = listOf("Badhiya", "Mast", "Khush", "Calm", "Thaka hua", "Excited")
        val current = securityStore.fullState.value.userMoodTag
        val next = moods[(moods.indexOf(current) + 1) % moods.size]
        securityStore.setUserMoodTag(next)
    }

    fun boostEnergy() {
        securityStore.incrementEnergy()
    }

    fun addMemoryEntry(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        viewModelScope.launch {
            memoryRepo.saveMemory(key.trim(), value.trim())
            liveManager.updateSettingsSnapshot(settingsRepo.getSnapshot(), memoryRepo.getMemoriesSnapshot())
            _statusBanner.value = "Yaad save ho gayi!"
        }
    }

    fun toggleAutoMemoryAfterChat(enabled: Boolean) {
        securityStore.setAutoMemoryAfterChat(enabled)
        viewModelScope.launch { settingsRepo.setMemoryConsent(enabled) }
    }

    fun saveWorkCommsSettings(
        email: String,
        waAnnounce: Boolean,
        waAutoReply: Boolean,
        socialHandle: String,
        socialTone: String
    ) {
        securityStore.saveWorkCommsSettings(email, waAnnounce, waAutoReply, socialHandle, socialTone)
        _statusBanner.value = "Work & comms settings save ho gayi!"
    }

    fun toggleConnector(name: String) {
        securityStore.toggleConnector(name)
    }

    fun saveSystemOptions(mapsEnabled: Boolean, batterySaverAi: Boolean, backendBaseUrl: String) {
        securityStore.setSystemOptions(mapsEnabled, batterySaverAi, backendBaseUrl)
        _statusBanner.value = "System settings update ho gayi!"
        syncSubscriptionWithServer()
    }

    fun setAppLanguageDisplay(label: String) {
        securityStore.setAppLanguageDisplay(label)
        _statusBanner.value = "Bhasha '$label' set ki gayi"
    }

    fun replayOnboardingIntro() {
        securityStore.setOnboardingCompleted(false)
    }

    fun refreshNotificationCount() {
        _unreadNotificationsCount.value =
            com.example.service.BrstiNotificationListenerService.latestNotifications(12).size
    }

    fun clearNotificationsFeed() {
        com.example.service.BrstiNotificationListenerService.clearRecent()
        _unreadNotificationsCount.value = 0
    }

    fun openNotificationsScreen() {
        _events.tryEmit(BrstiNavigationEvent.OpenNotifications)
    }

    fun analyzeCapturedBitmap(bitmap: Bitmap, question: String) {
        setSelectedVisionBitmap(bitmap, autoQuestion = question)
    }

    fun exportBackupJson() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val res = runCatching {
                val memories = memoryRepo.getMemoriesSnapshot()
                val notes = smartNotesSnapshotSafe()
                val snap = securityStore.fullState.value
                val jsonObj = org.json.JSONObject().apply {
                    put("app", "Brsti Ai")
                    put("exportedAt", System.currentTimeMillis())
                    put("ownerName", settingsRepo.getSnapshot().ownerName)
                    put("rules", org.json.JSONArray(snap.brstiRules))
                    put("memories", org.json.JSONArray().apply {
                        memories.forEach { m ->
                            put(org.json.JSONObject().apply {
                                put("key", m.key)
                                put("value", m.value)
                            })
                        }
                    })
                    put("notesCount", notes.size)
                }
                val backupDir = java.io.File(app.cacheDir, "brsti_backups").apply { mkdirs() }
                val outFile = java.io.File(backupDir, "brsti_backup_${System.currentTimeMillis()}.json")
                outFile.writeText(jsonObj.toString(2), Charsets.UTF_8)
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    app,
                    "${app.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(
                    Intent.createChooser(shareIntent, "Brsti Backup Export").apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                outFile.name
            }
            res.fold(
                onSuccess = { name -> _statusBanner.value = "Backup ready: $name" },
                onFailure = { _statusBanner.value = "Backup export failed" }
            )
        }
    }

    private suspend fun smartNotesSnapshotSafe(): List<SmartNoteEntity> =
        runCatching { uiState.value.smartNotes }.getOrDefault(emptyList())

    // ---- Dark Theme Toggle ----
    fun toggleDarkTheme(enabled: Boolean) {
        securityStore.setDarkThemeEnabled(enabled)
    }

    // ---- Hidden Password-Protected Admin Panel & Portal Sync ----
    fun requestHiddenAdminUnlock() {
        _adminUnlockError.value = null
        _showAdminUnlockDialog.value = true
    }

    fun dismissHiddenAdminUnlock() {
        _showAdminUnlockDialog.value = false
        _adminUnlockError.value = null
    }

    fun verifyHiddenAdminPasscode(passcode: String, onSuccessNavigate: () -> Unit = {}) {
        val clean = passcode.trim()
        if (clean.isEmpty()) {
            _adminUnlockError.value = "আগে এডমিন পাসওয়ার্ড লিখুন।"
            return
        }
        viewModelScope.launch {
            _isVerifyingAdminPasscode.value = true
            _adminUnlockError.value = null
            subscriptionClient.loginAdminWithPasscode(clean).fold(
                onSuccess = { token ->
                    _adminToken.value = token
                    _isAdmin.value = true
                    _showAdminUnlockDialog.value = false
                    _adminUnlockError.value = null
                    refreshAdminWebDashboard()
                    refreshAdminWebsites()
                    onSuccessNavigate()
                },
                onFailure = { err ->
                    _adminUnlockError.value = err.localizedMessage ?: "ভুল পাসওয়ার্ড।"
                }
            )
            _isVerifyingAdminPasscode.value = false
        }
    }

    fun lockHiddenAdmin() {
        _adminToken.value = ""
        _isAdmin.value = false
        _adminWebDashboard.value = null
        _adminWebAiSettings.value = null
        _generatedLicenseKeys.value = emptyList()
        _adminWebStatusMessage.value = null
        _publishedWebsites.value = emptyList()
        _publishedWebsiteResult.value = null
        _websitePublishMessage.value = null
        securityStore.clearAdminToken()
    }

    fun refreshAdminWebDashboard() {
        val token = _adminToken.value
        if (token.isBlank()) return
        refreshAdminWebsites()
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.fetchAdminDashboard(token).fold(
                onSuccess = { dash ->
                    _adminWebDashboard.value = dash
                    val mappedUsers = dash.deviceQuotas.map { q ->
                        AppUserCloudAccount(
                            userId = q.deviceId,
                            displayName = q.userName.ifBlank { "Brsti User" },
                            deviceId = q.deviceId,
                            isOnline = q.isCurrentlyOnline(),
                            role = if (q.isAdminAccount) "ADMIN" else "USER",
                            deviceModel = listOf(q.deviceModel.ifBlank { "Android Device" }, q.androidVersion)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            lastActiveAt = if (q.lastSeenMs > 0L) com.google.firebase.Timestamp(java.util.Date(q.lastSeenMs)) else null
                        )
                    }
                    _registeredUsers.value = mappedUsers
                    _usersListError.value = null
                    _bannedDeviceIds.value = dash.deviceQuotas
                        .filter { it.isBanned && !it.isAdminAccount }
                        .map { it.deviceId }
                        .toSet()

                    val cfg = dash.subscriptionConfig
                    val prof = dash.adminProfile
                    _accessConfig.value = _accessConfig.value.copy(
                        adminName = prof.adminName.ifBlank { _accessConfig.value.adminName },
                        adminEmail = prof.adminEmail.ifBlank { _accessConfig.value.adminEmail },
                        adminDevice = prof.adminDevice.ifBlank { _accessConfig.value.adminDevice },
                        adminBio = prof.adminBio.ifBlank { _accessConfig.value.adminBio },
                        creatorName = prof.creatorName.ifBlank { _accessConfig.value.creatorName },
                        creatorBio = prof.creatorBio.ifBlank { _accessConfig.value.creatorBio },
                        serverShutdownEnabled = cfg.serverShutdownEnabled,
                        updatePopupEnabled = cfg.updatePopupEnabled,
                        broadcastPopupTitle = cfg.broadcastPopupTitle.ifBlank { _accessConfig.value.broadcastPopupTitle },
                        broadcastPopupMessage = cfg.broadcastPopupMessage,
                        updateDownloadUrl = cfg.updateDownloadUrl
                    )
                    val curSub = securityStore.fullState.value.subscription
                    securityStore.updateSubscriptionFromServer(
                        isPro = curSub.isPro,
                        planName = curSub.planName,
                        licenseMasked = curSub.licenseMasked,
                        rawLicenseKey = securityStore.getLicenseKey().takeIf { it.isNotBlank() },
                        subscriptionExpiresAtMs = curSub.subscriptionExpiresAtMs,
                        freeModeEnabled = cfg.freeModeEnabled,
                        freeDailyMinutes = cfg.freeDailyMinutes,
                        usedSecondsToday = curSub.usedSecondsToday,
                        dateKey = curSub.dateKey,
                        licensePriceText = cfg.licensePriceText,
                        websiteUrl = cfg.websiteUrl,
                        bkashNumber = cfg.bkashNumber,
                        bkashAccountType = cfg.bkashAccountType,
                        bkashInstructions = cfg.bkashInstructions,
                        subscriptionPlans = cfg.subscriptionPlans,
                        pcLinkRequiresPro = cfg.pcLinkRequiresPro,
                        customLinks = cfg.customLinks,
                        isAdminAccount = curSub.isAdminAccount,
                        isDeviceBanned = curSub.isDeviceBanned,
                        premiumLockedFeatures = cfg.premiumLockedFeatures.toSet()
                    )
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "Dashboard লোড হয়নি।"
                }
            )
            subscriptionClient.fetchAdminAiSettings(token).onSuccess { ai ->
                _adminWebAiSettings.value = ai
                _accessConfig.value = _accessConfig.value.copy(
                    sharedGeminiKeyEnabled = ai.sharedGeminiKeyEnabled,
                    selectedGeminiModel = ai.selectedGeminiModel,
                    rateLimitRpm = ai.rateLimitRpm,
                    dailyQuotaLimit = ai.dailyQuotaLimit,
                    groqEnabled = ai.groqEnabled,
                    selectedGroqModel = ai.selectedGroqModel,
                    elevenLabsEnabled = ai.elevenLabsEnabled,
                    selectedElevenLabsVoiceId = ai.selectedElevenLabsVoiceId,
                    selectedElevenLabsVoiceName = ai.selectedElevenLabsVoiceName,
                    selectedVoiceLanguage = ai.selectedVoiceLanguage
                )
            }
            _isLoadingAdminWeb.value = false
        }
    }

    fun toggleUserAdminRole(account: AppUserCloudAccount, makeAdmin: Boolean) {
        val token = _adminToken.value
        if (token.isBlank() || !isEffectiveAdmin()) {
            _deviceBanActionMessage.value = "শুধুমাত্র স্থায়ী এডমিন অন্যকে এডমিন রোল দিতে বা সরাতে পারবেন।"
            return
        }
        val targetDevice = account.effectiveBanDeviceId().ifBlank { account.deviceId }
        if (targetDevice.isBlank()) return
        viewModelScope.launch {
            _deviceBanActionMessage.value = null
            subscriptionClient.toggleDeviceAdminRole(token, targetDevice, makeAdmin).fold(
                onSuccess = {
                    val label = account.displayName.ifBlank { account.deviceModel }
                    _deviceBanActionMessage.value = if (makeAdmin) {
                        "$label এখন থেকে এডমিন অ্যাকাউন্ট (আনলিমিটেড অ্যাক্সেস)!"
                    } else {
                        "$label-এর এডমিন অ্যাক্সেস সরানো হয়েছে।"
                    }
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _deviceBanActionMessage.value = err.localizedMessage ?: "এডমিন রোল পরিবর্তন করা যায়নি।"
                }
            )
        }
    }

    fun saveAdminPortalAndLinks(
        freeDailyMinutes: Int,
        freeModeEnabled: Boolean,
        pcLinkRequiresPro: Boolean,
        websiteUrl: String,
        licensePriceText: String,
        customLinks: List<CustomLinkItem>,
        premiumLockedFeatures: List<String>? = null,
        bkashNumber: String? = null,
        bkashAccountType: String? = null,
        bkashInstructions: String? = null,
        subscriptionPlans: List<com.example.data.local.SubscriptionPlanItem>? = null
    ) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            _adminWebStatusMessage.value = null
            val existing = _adminWebDashboard.value?.subscriptionConfig ?: AdminSubscriptionConfigRecord()
            val resolvedLocks = (premiumLockedFeatures ?: existing.premiumLockedFeatures).let { raw ->
                if (pcLinkRequiresPro && !raw.contains("pc_link")) raw + "pc_link"
                else if (!pcLinkRequiresPro) raw.filterNot { it == "pc_link" }
                else raw
            }
            val updated = existing.copy(
                freeDailyMinutes = freeDailyMinutes.coerceIn(1, 1440),
                freeModeEnabled = freeModeEnabled,
                pcLinkRequiresPro = pcLinkRequiresPro,
                premiumLockedFeatures = resolvedLocks,
                websiteUrl = BroadcastLinkUtils.normalizeWebsiteUrl(websiteUrl),
                licensePriceText = licensePriceText.trim().ifBlank { "৳299 Monthly Pro" },
                bkashNumber = bkashNumber?.trim() ?: existing.bkashNumber,
                bkashAccountType = bkashAccountType?.trim()?.ifBlank { "Personal" } ?: existing.bkashAccountType,
                bkashInstructions = bkashInstructions?.trim()?.ifBlank { com.example.data.local.UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS } ?: existing.bkashInstructions,
                subscriptionPlans = subscriptionPlans?.ifEmpty { com.example.data.local.UserSecurityStore.DEFAULT_PLANS } ?: existing.subscriptionPlans,
                customLinks = customLinks.take(8)
            )
            subscriptionClient.saveWebAdminConfig(token, updated).fold(
                onSuccess = { saved ->
                    _adminWebStatusMessage.value = "bKash সেটিংস, প্ল্যান, কোটা ও প্রিমিয়াম লক সব ফোনে সেভ হয়েছে!"
                    val curSub = securityStore.fullState.value.subscription
                    securityStore.updateSubscriptionFromServer(
                        isPro = curSub.isPro,
                        planName = curSub.planName,
                        licenseMasked = curSub.licenseMasked,
                        rawLicenseKey = securityStore.getLicenseKey().takeIf { it.isNotBlank() },
                        freeModeEnabled = saved.freeModeEnabled,
                        freeDailyMinutes = saved.freeDailyMinutes,
                        usedSecondsToday = curSub.usedSecondsToday,
                        dateKey = curSub.dateKey,
                        licensePriceText = saved.licensePriceText,
                        websiteUrl = saved.websiteUrl,
                        bkashNumber = saved.bkashNumber,
                        bkashAccountType = saved.bkashAccountType,
                        bkashInstructions = saved.bkashInstructions,
                        subscriptionPlans = saved.subscriptionPlans,
                        pcLinkRequiresPro = saved.pcLinkRequiresPro,
                        customLinks = saved.customLinks,
                        isAdminAccount = curSub.isAdminAccount,
                        isDeviceBanned = curSub.isDeviceBanned,
                        premiumLockedFeatures = saved.premiumLockedFeatures.toSet()
                    )
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "সেভ করা যায়নি।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun saveAdminProfileFromPanel(
        adminName: String,
        adminEmail: String,
        adminDevice: String,
        adminBio: String,
        creatorName: String,
        creatorBio: String
    ) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            _adminWebStatusMessage.value = null
            val payload = AdminProfilePayload(
                adminName = adminName.trim(),
                adminEmail = adminEmail.trim(),
                adminDevice = adminDevice.trim(),
                adminBio = adminBio.trim(),
                creatorName = creatorName.trim(),
                creatorBio = creatorBio.trim()
            )
            subscriptionClient.saveWebAdminProfile(token, payload).fold(
                onSuccess = { saved ->
                    settingsRepo.updateAdminIdentitySnapshot(
                        adminName = saved.adminName,
                        adminEmail = saved.adminEmail,
                        adminDevice = saved.adminDevice,
                        adminBio = saved.adminBio,
                        isCurrentSpeakerAdmin = true,
                        creatorName = saved.creatorName.ifBlank { saved.adminName },
                        creatorBio = saved.creatorBio.ifBlank { saved.adminBio }
                    )
                    _accessConfig.value = _accessConfig.value.copy(
                        adminName = saved.adminName,
                        adminEmail = saved.adminEmail,
                        adminDevice = saved.adminDevice,
                        adminBio = saved.adminBio,
                        creatorName = saved.creatorName,
                        creatorBio = saved.creatorBio
                    )
                    _adminWebStatusMessage.value = "গোপন এডমিন প্রোফাইল ও নির্মাতার তথ্য ক্লাউডে সেভ হয়েছে!"
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "প্রোফাইল সেভ করা যায়নি।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun generateProLicenses(count: Int, planName: String) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.generateLicenses(token, count, planName).fold(
                onSuccess = { keys ->
                    _generatedLicenseKeys.value = keys
                    _adminWebStatusMessage.value = "${keys.size}টি নতুন Pro লাইসেন্স তৈরি হয়েছে!"
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "লাইসেন্স তৈরি ব্যর্থ।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun performLicenseAction(licenseKey: String, action: String) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.licenseAction(token, licenseKey, action).fold(
                onSuccess = {
                    _adminWebStatusMessage.value = "License $licenseKey ($action) সম্পন্ন!"
                    refreshAdminWebDashboard()
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "License আপডেট ব্যর্থ।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    fun changeAdminPasscode(currentPasscode: String, newPasscode: String) {
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            _isLoadingAdminWeb.value = true
            subscriptionClient.changeAdminPasscode(token, currentPasscode, newPasscode).fold(
                onSuccess = { nextToken ->
                    _adminToken.value = nextToken
                    _adminWebStatusMessage.value = "এডমিন পাসওয়ার্ড সফলভাবে পরিবর্তন হয়েছে!"
                },
                onFailure = { err ->
                    _adminWebStatusMessage.value = err.localizedMessage ?: "পাসওয়ার্ড পরিবর্তন ব্যর্থ।"
                }
            )
            _isLoadingAdminWeb.value = false
        }
    }

    // ---- Live PC <-> Phone Pairing & Relay ----
    fun refreshPcLink(rotate: Boolean = false) {
        val deviceId = adminCloudRepo.getStableDeviceId()
        viewModelScope.launch {
            _isPcLinkBusy.value = true
            _pcLinkMessage.value = null
            val ownerName = settingsRepo.getSnapshot().ownerName
            val res = if (rotate) {
                subscriptionClient.pairPcLink(deviceId, ownerName, rotate = true)
            } else {
                val stateRes = subscriptionClient.fetchPcLinkState(deviceId)
                if (stateRes.getOrNull()?.pairingCode.isNullOrBlank()) {
                    subscriptionClient.pairPcLink(deviceId, ownerName, rotate = false)
                } else {
                    stateRes
                }
            }
            res.fold(
                onSuccess = { snap -> _pcLinkState.value = snap },
                onFailure = { err -> _pcLinkMessage.value = err.localizedMessage ?: "PC কানেকশন লোড হয়নি।" }
            )
            _isPcLinkBusy.value = false
        }
    }

    fun sendPcLinkNote(text: String, url: String) {
        if (text.isBlank() && url.isBlank()) return
        val deviceId = adminCloudRepo.getStableDeviceId()
        viewModelScope.launch {
            _isPcLinkBusy.value = true
            _pcLinkMessage.value = null
            subscriptionClient.sendPcLinkNote(deviceId, text, url).fold(
                onSuccess = { snap ->
                    _pcLinkState.value = snap
                    _pcLinkMessage.value = "PC-তে পাঠানো হয়েছে!"
                },
                onFailure = { err ->
                    _pcLinkMessage.value = err.localizedMessage ?: "পাঠানো যায়নি।"
                }
            )
            _isPcLinkBusy.value = false
        }
    }

    fun disconnectPcLink() {
        val deviceId = adminCloudRepo.getStableDeviceId()
        viewModelScope.launch {
            _isPcLinkBusy.value = true
            subscriptionClient.disconnectPcLink(deviceId).fold(
                onSuccess = { snap ->
                    _pcLinkState.value = snap
                    _pcLinkMessage.value = "PC ডিসকানেক্ট করা হয়েছে"
                },
                onFailure = { err ->
                    _pcLinkMessage.value = err.localizedMessage ?: "ডিসকানেক্ট ব্যর্থ।"
                }
            )
            _isPcLinkBusy.value = false
        }
    }

    // ---- Admin-Only Live Google / Firebase Website Hosting ----

    fun clearWebsitePublishMessage() {
        _websitePublishMessage.value = null
    }

    fun refreshAdminWebsites() {
        if (!isEffectiveAdmin()) return
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            subscriptionClient.fetchAdminWebsites(token).onSuccess { list ->
                _publishedWebsites.value = list
            }
        }
    }

    fun publishAdminWebsite(title: String, slug: String, html: String) {
        if (!isEffectiveAdmin()) {
            _websitePublishMessage.value = "শুধুমাত্র অ্যাডমিন লাইভ ওয়েবসাইট হোস্ট করতে পারবেন।"
            return
        }
        val cleanHtml = html.trim()
        if (cleanHtml.isBlank()) {
            _websitePublishMessage.value = "পাবলিশ করার আগে অ্যাপ বা ওয়েবসাইট জেনারেট করুন।"
            return
        }
        val cleanTitle = title.trim().ifBlank { "Brsti Ai Web Site" }
        val cleanSlug = slug.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .take(40)

        viewModelScope.launch {
            _isPublishingWebsite.value = true
            _websitePublishMessage.value = null
            val token = _adminToken.value
            if (token.isNotBlank()) {
                subscriptionClient.publishAdminWebsite(token, cleanTitle, cleanSlug, cleanHtml).fold(
                    onSuccess = { site ->
                        _publishedWebsiteResult.value = site
                        _publishedWebsites.value = listOf(site) + _publishedWebsites.value.filterNot { it.siteId == site.siteId }
                        _websitePublishMessage.value = "গুগল ফায়ারবেস সার্ভারে লাইভ হয়েছে: ${site.liveUrl}"
                    },
                    onFailure = { err ->
                        _websitePublishMessage.value = err.localizedMessage ?: "লাইভ হোস্টিং ব্যর্থ হয়েছে।"
                    }
                )
            } else {
                adminCloudRepo.publishWebsiteHtml(cleanTitle, cleanHtml).fold(
                    onSuccess = { res ->
                        val fallbackLiveUrl = res.liveUrl.ifBlank {
                            "https://gen-lang-client-0627018852.web.app/site/${res.siteId}"
                        }
                        val record = AdminPublishedSiteRecord(
                            siteId = res.siteId,
                            title = cleanTitle,
                            liveUrl = fallbackLiveUrl,
                            proxyUrl = res.liveUrl,
                            sizeBytes = cleanHtml.toByteArray(Charsets.UTF_8).size.toLong(),
                            updatedAtMs = System.currentTimeMillis()
                        )
                        _publishedWebsiteResult.value = record
                        _publishedWebsites.value = listOf(record) + _publishedWebsites.value.filterNot { it.siteId == record.siteId }
                        _websitePublishMessage.value = "ওয়েবসাইট পাবলিশ হয়েছে: $fallbackLiveUrl"
                    },
                    onFailure = { err ->
                        _websitePublishMessage.value = err.localizedMessage ?: "লাইভ হোস্টিং ব্যর্থ হয়েছে।"
                    }
                )
            }
            _isPublishingWebsite.value = false
        }
    }

    fun deleteAdminWebsite(siteId: String) {
        if (!isEffectiveAdmin() || siteId.isBlank()) return
        val token = _adminToken.value
        if (token.isBlank()) return
        viewModelScope.launch {
            subscriptionClient.deleteAdminWebsite(token, siteId).fold(
                onSuccess = {
                    _publishedWebsites.value = _publishedWebsites.value.filterNot { it.siteId == siteId }
                    if (_publishedWebsiteResult.value?.siteId == siteId) {
                        _publishedWebsiteResult.value = null
                    }
                    _websitePublishMessage.value = "সাইট ($siteId) ডিলিট করা হয়েছে।"
                },
                onFailure = { err ->
                    _websitePublishMessage.value = err.localizedMessage ?: "সাইট ডিলিট করা যায়নি।"
                }
            )
        }
    }
}
