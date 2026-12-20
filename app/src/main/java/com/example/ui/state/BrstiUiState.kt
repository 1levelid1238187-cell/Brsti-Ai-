package com.example.ui.state

import android.graphics.Bitmap
import com.example.ai.ElevenLabsVoiceItem
import com.example.ai.GeminiApiTelemetry
import com.example.ai.GeminiConnectionTestResult
import com.example.ai.GroqElevenLabsRuntime
import com.example.ai.LiveAiMonitoringSnapshot
import com.example.ai.ProviderConnectionTestResult
import com.example.ai.SharedGeminiRuntime
import com.example.data.cloud.AccessControlCloudConfig
import com.example.data.cloud.AdminAiSettingsRecord
import com.example.data.cloud.AdminPublishedSiteRecord
import com.example.data.cloud.AdminSecretCloudConfig
import com.example.data.cloud.AdminWebDashboardData
import com.example.data.cloud.AppUserCloudAccount
import com.example.data.cloud.PcLinkStateSnapshot
import com.example.data.local.BrstiSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.MemoryPreferenceEntity
import com.example.data.local.ReminderEntity
import com.example.data.local.SmartNoteEntity
import com.example.device.AssistantActionHost
import com.example.device.ControlCenterSnapshot
import com.example.device.DeviceHealthSnapshot
import com.example.device.LauncherAppShortcut
import com.example.device.PendingActionConfirmation
import com.example.device.SmartSceneMode
import com.example.device.SmartTimerState
import com.example.permissions.PermissionSnapshot
import com.example.service.CallGuardianStatus
import com.example.voice.OwnerVoiceVerifier

enum class AssistantMood(val label: String) {
    LISTENING("শুনছি"),
    THINKING("ভাবছি"),
    SPEAKING("কথা বলছি"),
    CONNECTING("যুক্ত হচ্ছে…"),
    SLEEPING("ঘুমাচ্ছে"),
    WAITING("মিউট")
}

enum class ConnectionStatus(val label: String) {
    DISCONNECTED("মাইক বন্ধ"),
    CONNECTING("যুক্ত হচ্ছে…"),
    CONNECTED("২৪/৭ লাইভ • বাংলা"),
    RECONNECTING("আবার যুক্ত হচ্ছে…"),
    STANDBY("\"বৃষ্টি\" ডাকে জাগবে"),
    ERROR("সংযোগ সমস্যা")
}

enum class EmotionTone(val label: String) {
    PLAYFUL("দুষ্টু ও মিষ্টি"),
    WARM("আদুরে ও যত্নশীল"),
    WITTY("মজার"),
    EMPATHETIC("সহানুভূতিশীল"),
    EXCITED("উচ্ছ্বসিত")
}

data class TranscriptLine(
    val id: Long = System.nanoTime(),
    val speaker: String,
    val text: String,
    val isUser: Boolean
)

data class BrstiUiState(
    val mood: AssistantMood = AssistantMood.WAITING,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val emotionTone: EmotionTone = EmotionTone.PLAYFUL,
    val isMicActive: Boolean = false,
    val isWakeWordStandby: Boolean = false,
    val isScreenSharing: Boolean = false,
    val userAudioLevel: Float = 0f,
    val assistantAudioLevel: Float = 0f,
    val latestUserText: String = "",
    val latestBrstiText: String = "",
    val activeToolLabel: String? = null,
    val statusBanner: String? = null,
    val errorMessage: String? = null,
    val pendingConfirmation: PendingActionConfirmation? = null,
    val settings: BrstiSettings = BrstiSettings(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val memories: List<MemoryPreferenceEntity> = emptyList(),
    val reminders: List<ReminderEntity> = emptyList(),
    val selectedVisionBitmap: Bitmap? = null,
    val visionAnalysisResult: String? = null,
    val isAnalyzingVision: Boolean = false,
    val visionError: String? = null,
    val isRecordingVoiceprint: Boolean = false,
    val voiceprintProgress: Float = 0f,
    val voiceprintAudioLevel: Float = 0f,
    val voiceVerifyMessage: String? = null,
    val voiceChallengePhrase: String = OwnerVoiceVerifier.CHALLENGE_PHRASES.first(),
    val customVoiceMessage: String? = null,
    val savedDebugTokenUuid: String = "",
    val localSdkDebugUuid: String = "",
    val isAppCheckVerified: Boolean = true,
    val isVerifyingAppCheckToken: Boolean = false,
    val appCheckStatusMessage: String? = null,
    val chatMessages: List<ChatMessageEntity> = emptyList(),
    val isSendingChat: Boolean = false,
    val chatWorkingLabel: String? = null,
    val chatErrorMessage: String? = null,
    val chatActionStatus: String? = null,
    val latestQuickText: String = "",
    val isOnline: Boolean = true,
    val pendingSyncCount: Int = 0,
    val isSyncingOffline: Boolean = false,
    // Cloud Role, Permanent Admin Lock, Temp Verify Code & Call Guardian state
    val currentUserUid: String = "",
    val currentUserDisplayName: String = "",
    val isRoleResolved: Boolean = false,
    val isAdmin: Boolean = false,
    val registeredUsers: List<AppUserCloudAccount> = emptyList(),
    val isLoadingUsers: Boolean = false,
    val usersListError: String? = null,
    val bannedDeviceIds: Set<String> = emptySet(),
    val isDeviceBanned: Boolean = false,
    val currentDeviceId: String = "",
    val deviceBanActionMessage: String? = null,
    val accessConfig: AccessControlCloudConfig = AccessControlCloudConfig(),
    val adminSecrets: AdminSecretCloudConfig? = null,
    val needsTempCodeUnlock: Boolean = false,
    val canCurrentUserTalk: Boolean = true,
    val canCurrentUserAutoPaste: Boolean = true,
    val tempCodeMessage: String? = null,
    val isSavingAdminConfig: Boolean = false,
    val adminConfigMessage: String? = null,
    val isSavingBroadcast: Boolean = false,
    val broadcastStatusMessage: String? = null,
    val callGuardianStatus: CallGuardianStatus = CallGuardianStatus(),
    // New Smart Systems Hub states
    val smartNotes: List<SmartNoteEntity> = emptyList(),
    val smartTimer: SmartTimerState = SmartTimerState(),
    val activeSceneMode: SmartSceneMode = SmartSceneMode.NORMAL,
    val dailyBriefingText: String? = null,
    val isLoadingBriefing: Boolean = false,
    val deviceHealth: DeviceHealthSnapshot = DeviceHealthSnapshot(),
    val converterResultText: String? = null,
    val converterErrorText: String? = null,
    val isConverting: Boolean = false,
    val smartActionMessage: String? = null,
    // Modern Mobile Control Center & Video Editor Studio state
    val controlCenter: ControlCenterSnapshot = ControlCenterSnapshot(),
    val quickLauncherApps: List<LauncherAppShortcut> = emptyList(),
    val installedVideoEditors: List<LauncherAppShortcut> = emptyList(),
    val controlCenterMessage: String? = null,
    // Admin Shared Gemini API Key, Telemetry, Connection Test & Auto-Ban tracking
    val autoBannedDeviceIds: Set<String> = emptySet(),
    val isSavingApiKey: Boolean = false,
    val apiKeyStatusMessage: String? = null,
    val apiTelemetry: GeminiApiTelemetry = SharedGeminiRuntime.telemetry.value,
    val isTestingApiConnection: Boolean = false,
    val apiConnectionTestResult: GeminiConnectionTestResult? = null,
    // Home Inline Message & Photo Edit state
    val inlineReplyText: String? = null,
    val inlineReplyImageUri: String? = null,
    val isInlineSending: Boolean = false,
    val inlineError: String? = null,
    val inlineStatus: String? = null,
    // Code + Live Preview Studio state
    val codeStudioHtml: String = "",
    val codeStudioExplanation: String = "",
    val isGeneratingCode: Boolean = false,
    val codeStudioStatus: String? = null,
    val codeStudioError: String? = null,
    // 3D Character Face Upload & Outfit/Style Customization state
    val isCustomizingCharacter: Boolean = false,
    val characterCustomizeStatus: String? = null,
    val characterCustomizeError: String? = null,
    // Groq + ElevenLabs API Settings, Voice Library & Admin Live Monitoring state
    val elevenLabsVoices: List<ElevenLabsVoiceItem> = emptyList(),
    val isLoadingElevenLabsVoices: Boolean = false,
    val elevenLabsVoicesError: String? = null,
    val previewingElevenLabsVoiceId: String? = null,
    val isSavingGroqSettings: Boolean = false,
    val groqStatusMessage: String? = null,
    val isTestingGroq: Boolean = false,
    val groqTestResult: ProviderConnectionTestResult? = null,
    val isSavingElevenLabsSettings: Boolean = false,
    val elevenLabsStatusMessage: String? = null,
    val isTestingElevenLabs: Boolean = false,
    val elevenLabsTestResult: ProviderConnectionTestResult? = null,
    val isSavingVoiceSelection: Boolean = false,
    val voiceSelectionStatusMessage: String? = null,
    val isSavingProxyUrl: Boolean = false,
    val proxyUrlStatusMessage: String? = null,
    val isRefreshingMonitoring: Boolean = false,
    val aiMonitoringSnapshot: LiveAiMonitoringSnapshot = GroqElevenLabsRuntime.monitoring.value,
    val securitySnapshot: com.example.data.local.SecurityAndPrefsSnapshot = com.example.data.local.SecurityAndPrefsSnapshot(),
    val homeWeatherSummary: String = "29°C • Sunny",
    val unreadNotificationsCount: Int = 0,
    // Multi-conversation chat state
    val chatSessions: List<ChatSessionEntity> = emptyList(),
    val activeChatSessionId: String = "default",
    // Hidden password-protected Admin Portal state
    val showAdminUnlockDialog: Boolean = false,
    val isVerifyingAdminPasscode: Boolean = false,
    val adminUnlockError: String? = null,
    val adminToken: String = "",
    val adminWebDashboard: AdminWebDashboardData? = null,
    val adminWebAiSettings: AdminAiSettingsRecord? = null,
    val isLoadingAdminWeb: Boolean = false,
    val adminWebStatusMessage: String? = null,
    val generatedLicenseKeys: List<String> = emptyList(),
    // Live PC <-> Phone pairing & relay state
    val pcLinkState: PcLinkStateSnapshot? = null,
    val isPcLinkBusy: Boolean = false,
    val pcLinkMessage: String? = null,
    // Subscription quota expired popup dialog state
    val showQuotaExpiredDialog: Boolean = false,
    val quotaExpiredMessage: String? = null,
    // Admin-Only Live Google / Firebase Website Hosting state
    val publishedWebsites: List<AdminPublishedSiteRecord> = emptyList(),
    val isPublishingWebsite: Boolean = false,
    val publishedWebsiteResult: AdminPublishedSiteRecord? = null,
    val websitePublishMessage: String? = null
)
