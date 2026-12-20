package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.ui.text.input.KeyboardType
import com.example.ai.SharedGeminiRuntime
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.ElevenLabsVoiceItem
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import com.example.data.cloud.AdminDeviceQuotaRecord
import com.example.data.cloud.AppUserCloudAccount
import com.example.data.cloud.TempCodeUtils
import com.example.data.local.CustomLinkItem
import com.example.data.local.SubscriptionPlanItem
import com.example.data.local.UserSecurityStore
import com.example.permissions.PermissionManager
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.WarmGold
import java.text.SimpleDateFormat
import java.util.Locale

private val ObsidianDeep = Color(0xFF0A1020)
private val ObsidianCard = Color(0xFF131D36)
private val LavenderMuted = Color(0xFFA8B8D8)
private val IndigoOutline = Color(0xFF2E3E66)

private enum class UserRoleFilter { ALL, USER, ADMIN, BANNED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onRefreshUsers: () -> Unit,
    onEnrollAdminVoice: () -> Unit,
    onTestAdminVoice: () -> Unit,
    onUpdateAdminVoiceVerify: (Boolean) -> Unit,
    onSaveAdminConfig: (
        tempCode: String,
        tempCodeEnabled: Boolean,
        tempCodeExpiresAtMs: Long,
        allowUserVoiceTalk: Boolean,
        allowUserAutoPaste: Boolean,
        callGuardianEnabled: Boolean,
        callAutoRejectEnabled: Boolean,
        callEscalatePhrase: String,
        adminName: String,
        adminBio: String,
        offlineModeEnabled: Boolean,
        globalVoiceVerifyEnabled: Boolean,
        creatorName: String,
        creatorBio: String
    ) -> Unit,
    onSaveBroadcastConfig: (
        serverShutdownEnabled: Boolean,
        updatePopupEnabled: Boolean,
        broadcastPopupTitle: String,
        broadcastPopupMessage: String,
        updateDownloadUrl: String
    ) -> Unit,
    onSaveSharedApiKey: (
        apiKey: String,
        enabled: Boolean,
        selectedModel: String,
        rateLimitRpm: Int,
        dailyQuotaLimit: Int
    ) -> Unit,
    onTestApiConnection: (candidateKey: String, modelName: String) -> Unit,
    onSaveGroqSettings: (apiKey: String, enabled: Boolean, selectedModel: String) -> Unit = { _, _, _ -> },
    onTestGroqConnection: (candidateKey: String) -> Unit = {},
    onSaveElevenLabsSettings: (apiKey: String, enabled: Boolean) -> Unit = { _, _ -> },
    onTestElevenLabsConnection: (candidateKey: String) -> Unit = {},
    onLoadElevenLabsVoices: (candidateKey: String) -> Unit = {},
    onPreviewElevenLabsVoice: (voice: ElevenLabsVoiceItem, candidateKey: String) -> Unit = { _, _ -> },
    onStopElevenLabsPreview: () -> Unit = {},
    onSelectGlobalElevenLabsVoice: (voice: ElevenLabsVoiceItem, languageCode: String) -> Unit = { _, _ -> },
    onSaveAiBackendProxyUrl: (url: String) -> Unit = {},
    onRefreshAiMonitoring: () -> Unit = {},
    onBanDevice: (AppUserCloudAccount) -> Unit,
    onUnbanDevice: (AppUserCloudAccount) -> Unit,
    onToggleUserAdminRole: (AppUserCloudAccount, Boolean) -> Unit = { _, _ -> },
    onOpenAppBuilderStudio: () -> Unit = {},
    onRequestCallScreeningRole: () -> Unit,
    onRequestCallPermission: (String) -> Unit,
    onLockAdmin: () -> Unit = {},
    onRefreshWebDashboard: () -> Unit = {},
    onSavePortalAndLinks: (
        freeDailyMinutes: Int,
        freeModeEnabled: Boolean,
        pcLinkRequiresPro: Boolean,
        websiteUrl: String,
        licensePriceText: String,
        customLinks: List<CustomLinkItem>,
        premiumLockedFeatures: List<String>,
        bkashNumber: String,
        bkashAccountType: String,
        bkashInstructions: String,
        subscriptionPlans: List<SubscriptionPlanItem>
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onSaveAdminProfile: (
        adminName: String,
        adminEmail: String,
        adminDevice: String,
        adminBio: String,
        creatorName: String,
        creatorBio: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onGenerateProLicenses: (count: Int, planName: String) -> Unit = { _, _ -> },
    onLicenseAction: (licenseKey: String, action: String) -> Unit = { _, _ -> },
    onChangeAdminPasscode: (currentPasscode: String, newPasscode: String) -> Unit = { _, _ -> },
    onUploadCharacterFacePhoto: (Uri) -> Unit = {},
    onCustomizeCharacterAppearance: (String) -> Unit = {},
    onResetCharacterAppearance: (Boolean) -> Unit = {},
    onClearAppearanceMessages: () -> Unit = {},
    onSubscriptionRequestAction: (requestId: String, action: String) -> Unit = { _, _ -> },
    onGiftSubscription: (deviceId: String, userName: String, action: String, durationDays: Int, planName: String) -> Unit = { _, _, _, _, _ -> },
    onToggleAdminNotifAnnounce: (Boolean) -> Unit = {},
    onToggleAdminBatteryAnnounce: (Boolean) -> Unit = {},
    onToggleAdminCallGuardian: (Boolean) -> Unit = {},
    onSpeakBatteryNow: () -> Unit = {}
) {
    BackHandler { onBack() }

    BrstiTheme(darkTheme = true) {
        val context = LocalContext.current
        val access = uiState.accessConfig
        val secretCode = uiState.adminSecrets?.tempVerifyCode.orEmpty()
        val webDash = uiState.adminWebDashboard
        val webCfg = webDash?.subscriptionConfig
        val webProf = webDash?.adminProfile

        LaunchedEffect(Unit) {
            onRefreshUsers()
            onRefreshWebDashboard()
        }

        var selectedTab by remember { mutableIntStateOf(0) } // 0 = User List, 1 = Admin Settings
        var userSearchQuery by remember { mutableStateOf("") }
        var roleFilter by remember { mutableStateOf(UserRoleFilter.ALL) }
        var giftTargetUser by remember { mutableStateOf<AppUserCloudAccount?>(null) }
        val quotaByDeviceId = remember(webDash?.deviceQuotas) {
            webDash?.deviceQuotas?.associateBy { it.deviceId }.orEmpty()
        }

        var serverShutdownDraft by remember(access.serverShutdownEnabled) { mutableStateOf(access.serverShutdownEnabled) }
        var updatePopupDraft by remember(access.updatePopupEnabled) { mutableStateOf(access.updatePopupEnabled) }
        var broadcastTitleDraft by remember(access.broadcastPopupTitle) {
            mutableStateOf(access.broadcastPopupTitle.ifBlank { "Brsti Server Notice" })
        }
        var broadcastMessageDraft by remember(access.broadcastPopupMessage) { mutableStateOf(access.broadcastPopupMessage) }
        var updateUrlDraft by remember(access.updateDownloadUrl) { mutableStateOf(access.updateDownloadUrl) }

        var sharedKeyDraft by remember(access.sharedGeminiApiKey) { mutableStateOf(access.sharedGeminiApiKey) }
        var sharedKeyEnabledDraft by remember(access.sharedGeminiKeyEnabled) { mutableStateOf(access.sharedGeminiKeyEnabled) }
        var selectedModelDraft by remember(access.selectedGeminiModel) {
            mutableStateOf(SharedGeminiRuntime.normalizeChatModel(access.selectedGeminiModel))
        }
        var rateLimitRpmDraft by remember(access.rateLimitRpm) { mutableStateOf(access.rateLimitRpm.toString()) }
        var dailyQuotaDraft by remember(access.dailyQuotaLimit) { mutableStateOf(access.dailyQuotaLimit.toString()) }
        var showApiKey by remember { mutableStateOf(false) }

        var adminNameDraft by remember(access.adminName, webProf?.adminName, uiState.currentUserDisplayName) {
            mutableStateOf(
                webProf?.adminName?.ifBlank { null }
                    ?: access.adminName.ifBlank {
                        uiState.currentUserDisplayName.ifBlank { uiState.settings.ownerName }
                    }
            )
        }
        var adminEmailDraft by remember(access.adminEmail, webProf?.adminEmail) {
            mutableStateOf(webProf?.adminEmail?.ifBlank { null } ?: access.adminEmail)
        }
        var adminDeviceDraft by remember(access.adminDevice, webProf?.adminDevice) {
            mutableStateOf(webProf?.adminDevice?.ifBlank { null } ?: access.adminDevice)
        }
        var adminBioDraft by remember(access.adminBio, webProf?.adminBio) {
            mutableStateOf(webProf?.adminBio?.ifBlank { null } ?: access.adminBio)
        }
        var creatorNameDraft by remember(access.creatorName, webProf?.creatorName) {
            mutableStateOf(webProf?.creatorName?.ifBlank { null } ?: access.creatorName)
        }
        var creatorBioDraft by remember(access.creatorBio, webProf?.creatorBio) {
            mutableStateOf(webProf?.creatorBio?.ifBlank { null } ?: access.creatorBio)
        }
        var offlineModeEnabledDraft by remember(access.offlineModeEnabled) { mutableStateOf(access.offlineModeEnabled) }
        var globalVoiceVerifyDraft by remember(access.globalVoiceVerifyEnabled) { mutableStateOf(access.globalVoiceVerifyEnabled) }
        var tempCodeDraft by remember(secretCode) { mutableStateOf(secretCode) }
        var tempCodeEnabled by remember(access.tempCodeEnabled) { mutableStateOf(access.tempCodeEnabled) }
        var tempCodeExpiresAtMs by remember(access.tempCodeExpiresAtMs) { mutableLongStateOf(access.tempCodeExpiresAtMs) }
        var allowUserVoiceTalk by remember(access.allowUserVoiceTalk) { mutableStateOf(access.allowUserVoiceTalk) }
        var allowUserAutoPaste by remember(access.allowUserAutoPaste) { mutableStateOf(access.allowUserAutoPaste) }
        var callGuardianEnabled by remember(access.callGuardianEnabled) { mutableStateOf(access.callGuardianEnabled) }
        var callAutoRejectEnabled by remember(access.callAutoRejectEnabled) { mutableStateOf(access.callAutoRejectEnabled) }
        var callEscalatePhrase by remember(access.callEscalatePhrase) { mutableStateOf(access.callEscalatePhrase) }
        var copiedCode by remember { mutableStateOf(false) }

        val voiceProfile = uiState.settings.ownerVoiceProfile
        val allUsers = uiState.registeredUsers
        val bannedIds = uiState.bannedDeviceIds
        val adminCount = remember(allUsers) { allUsers.count { it.role.equals("ADMIN", ignoreCase = true) } }
        val regularUserCount = remember(allUsers) { allUsers.size - adminCount }
        val bannedCount = remember(allUsers, bannedIds) {
            allUsers.count { user ->
                !user.role.equals("ADMIN", ignoreCase = true) &&
                    (bannedIds.contains(user.effectiveBanDeviceId()) || bannedIds.contains("uid_${user.userId.take(56)}"))
            }
        }

        val filteredUsers = remember(allUsers, userSearchQuery, roleFilter, bannedIds) {
            val query = userSearchQuery.trim().lowercase()
            allUsers.filter { user ->
                val isBannedUser = !user.role.equals("ADMIN", ignoreCase = true) &&
                    (bannedIds.contains(user.effectiveBanDeviceId()) || bannedIds.contains("uid_${user.userId.take(56)}"))
                val matchesRole = when (roleFilter) {
                    UserRoleFilter.ALL -> true
                    UserRoleFilter.ADMIN -> user.role.equals("ADMIN", ignoreCase = true)
                    UserRoleFilter.USER -> !user.role.equals("ADMIN", ignoreCase = true)
                    UserRoleFilter.BANNED -> isBannedUser
                }
                val matchesQuery = query.isEmpty() ||
                    user.displayName.lowercase().contains(query) ||
                    user.deviceModel.lowercase().contains(query)
                matchesRole && matchesQuery
            }
        }

        Scaffold(
            containerColor = ObsidianDeep,
            topBar = {
                TopAppBar(
                    title = { Text("Hidden Admin Panel") },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_panel_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                onRefreshUsers()
                                onRefreshWebDashboard()
                            },
                            enabled = !uiState.isLoadingUsers && !uiState.isLoadingAdminWeb,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_topbar_refresh_users_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh Admin",
                                tint = NeonCyan
                            )
                        }
                        OutlinedButton(
                            onClick = onLockAdmin,
                            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("admin_lock_exit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Lock")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianDeep,
                        titleContentColor = Color.White
                    )
                )
            }
        ) { innerPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top 2-Tab Switcher: User List & Admin Settings
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                val usersTabSelected = selectedTab == 0
                Surface(
                    onClick = { selectedTab = 0 },
                    color = if (usersTabSelected) NeonCyan.copy(alpha = 0.18f) else ObsidianCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (usersTabSelected) NeonCyan else IndigoOutline.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_tab_users")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Group,
                            contentDescription = null,
                            tint = if (usersTabSelected) NeonCyan else LavenderMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ইউজার লিস্ট (${allUsers.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (usersTabSelected) NeonCyan else LavenderMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val settingsTabSelected = selectedTab == 1
                Surface(
                    onClick = { selectedTab = 1 },
                    color = if (settingsTabSelected) EmeraldStatus.copy(alpha = 0.18f) else ObsidianCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (settingsTabSelected) EmeraldStatus else IndigoOutline.copy(alpha = 0.65f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_tab_settings")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = if (settingsTabSelected) EmeraldStatus else LavenderMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "এডমিন সেটিংস",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (settingsTabSelected) EmeraldStatus else LavenderMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // TAB 0: Dedicated User Directory List showing everyone who opened an account in Naira
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Brsti Ai নিবন্ধিত ইউজার (${allUsers.size})",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "এখান থেকে সব ইউজারের নাম, অনলাইন/অফলাইন স্ট্যাটাস, ডিভাইসের নাম দেখা যাবে এবং ডিভাইস ব্যান বা এডমিন রোল নিয়ন্ত্রণ করা যাবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = onRefreshUsers,
                                        enabled = !uiState.isLoadingUsers,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_refresh_users_button")
                                    ) {
                                        if (uiState.isLoadingUsers) {
                                            CircularProgressIndicator(
                                                color = NeonCyan,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("রিফ্রেশ")
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    DirectoryStatPill(
                                        label = "মোট অ্যাকাউন্ট",
                                        count = allUsers.size,
                                        accent = NeonCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DirectoryStatPill(
                                        label = "ইউজার",
                                        count = regularUserCount,
                                        accent = WarmGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    DirectoryStatPill(
                                        label = "ব্যানড",
                                        count = bannedCount,
                                        accent = CrimsonError,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = userSearchQuery,
                                    onValueChange = { userSearchQuery = it },
                                    placeholder = { Text("নাম বা ডিভাইস দিয়ে খুঁজুন…") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = NeonCyan
                                        )
                                    },
                                    trailingIcon = {
                                        if (userSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { userSearchQuery = "" }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "খোঁজা মুছুন",
                                                    tint = LavenderMuted
                                                )
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_user_search_input")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    FilterChip(
                                        selected = roleFilter == UserRoleFilter.ALL,
                                        onClick = { roleFilter = UserRoleFilter.ALL },
                                        label = { Text("সব (${allUsers.size})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = NeonCyan
                                        )
                                    )
                                    FilterChip(
                                        selected = roleFilter == UserRoleFilter.USER,
                                        onClick = { roleFilter = UserRoleFilter.USER },
                                        label = { Text("ইউজার ($regularUserCount)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = WarmGold.copy(alpha = 0.22f),
                                            selectedLabelColor = WarmGold
                                        )
                                    )
                                    FilterChip(
                                        selected = roleFilter == UserRoleFilter.ADMIN,
                                        onClick = { roleFilter = UserRoleFilter.ADMIN },
                                        label = { Text("এডমিন ($adminCount)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldStatus.copy(alpha = 0.22f),
                                            selectedLabelColor = EmeraldStatus
                                        )
                                    )
                                    FilterChip(
                                        selected = roleFilter == UserRoleFilter.BANNED,
                                        onClick = { roleFilter = UserRoleFilter.BANNED },
                                        label = { Text("ব্যানড ($bannedCount)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonError.copy(alpha = 0.22f),
                                            selectedLabelColor = CrimsonError
                                        )
                                    )
                                }
                            }
                        }
                    }

                    if (!uiState.deviceBanActionMessage.isNullOrBlank()) {
                        item {
                            Surface(
                                color = NeonCyan.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                            ) {
                                Text(
                                    text = uiState.deviceBanActionMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    if (!uiState.usersListError.isNullOrBlank()) {
                        item {
                            Surface(
                                color = CrimsonError.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Text(
                                        text = uiState.usersListError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(onClick = onRefreshUsers) {
                                        Text("আবার দেখুন")
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.isLoadingUsers && allUsers.isEmpty()) {
                        item {
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    CircularProgressIndicator(color = NeonCyan)
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "ইউজার লিস্ট লোড হচ্ছে…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LavenderMuted
                                    )
                                }
                            }
                        }
                    } else if (filteredUsers.isEmpty()) {
                        item {
                            Surface(
                                color = ObsidianCard,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 600.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Group,
                                        contentDescription = null,
                                        tint = LavenderMuted,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = if (userSearchQuery.isNotBlank() || roleFilter != UserRoleFilter.ALL) {
                                            "এই ফিল্টারে কোনো ইউজার পাওয়া যায়নি।"
                                        } else {
                                            "এখনও কোনো ইউজার অ্যাকাউন্ট পাওয়া যায়নি। নতুন কোনো ডিভাইস Brsti Ai অ্যাপে যুক্ত হলে এখানে তার নাম ও স্ট্যাটাস দেখাবে।"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = LavenderMuted
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredUsers, key = { it.userId }) { user ->
                            val isOwner = user.role.equals("ADMIN", ignoreCase = true)
                            val devId = user.effectiveBanDeviceId()
                            val uidKey = "uid_${user.userId.take(56)}"
                            val isBanned = !isOwner &&
                                (bannedIds.contains(devId) || bannedIds.contains(uidKey))
                            val isAutoAbuseBanned = isBanned &&
                                (uiState.autoBannedDeviceIds.contains(devId) || uiState.autoBannedDeviceIds.contains(uidKey))
                            val isSelfOrAdmin = isOwner ||
                                user.userId == uiState.currentUserUid ||
                                (user.deviceId.isNotBlank() && user.deviceId == uiState.currentDeviceId)
                            val quotaRecord = quotaByDeviceId[user.deviceId] ?: quotaByDeviceId[devId]
                            UserDirectoryRow(
                                account = user,
                                quotaRecord = quotaRecord,
                                isBanned = isBanned,
                                isAutoAbuseBanned = isAutoAbuseBanned,
                                isSelfOrAdmin = isSelfOrAdmin,
                                isSelfDevice = user.userId == uiState.currentUserUid ||
                                    (user.deviceId.isNotBlank() && user.deviceId == uiState.currentDeviceId),
                                onBanDevice = { onBanDevice(user) },
                                onUnbanDevice = { onUnbanDevice(user) },
                                onToggleAdminRole = { makeAdmin -> onToggleUserAdminRole(user, makeAdmin) },
                                onGiftPro = { giftTargetUser = user },
                                onRevokePro = {
                                    val targetId = devId.ifBlank { user.deviceId }
                                    onGiftSubscription(
                                        targetId,
                                        user.displayName.ifBlank { user.deviceModel },
                                        "REVOKE",
                                        0,
                                        "Free Mode"
                                    )
                                }
                            )
                        }
                    }

                    item {
                        Spacer(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .height(24.dp)
                        )
                    }
                }
            } else {
                // TAB 1: Groq + ElevenLabs + Monitoring + Broadcast + Admin Settings, Voiceprint, Temp Code & Call Guardian
                LazyColumn(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Spacer(modifier = Modifier.height(4.dp))
                        AdminExclusiveControlsCard(
                            uiState = uiState,
                            onToggleNotifAnnounce = onToggleAdminNotifAnnounce,
                            onToggleBatteryAnnounce = onToggleAdminBatteryAnnounce,
                            onToggleCallGuardian = onToggleAdminCallGuardian,
                            onSpeakBatteryNow = onSpeakBatteryNow
                        )
                    }

                    item {
                        AdminCharacterStudioCard(
                            uiState = uiState,
                            onUploadCharacterFacePhoto = onUploadCharacterFacePhoto,
                            onCustomizeCharacterAppearance = onCustomizeCharacterAppearance,
                            onResetCharacterAppearance = onResetCharacterAppearance,
                            onClearAppearanceMessages = onClearAppearanceMessages
                        )
                    }

                    item {
                        AdminBkashRequestsCard(
                            uiState = uiState,
                            onRequestAction = onSubscriptionRequestAction
                        )
                    }

                    item {
                        AdminPortalAndLinksCard(
                            uiState = uiState,
                            onSavePortalAndLinks = onSavePortalAndLinks,
                            onOpenAppBuilderStudio = onOpenAppBuilderStudio
                        )
                    }

                    item {
                        AdminLicenseManagerCard(
                            uiState = uiState,
                            onGenerateLicenses = onGenerateProLicenses,
                            onLicenseAction = onLicenseAction
                        )
                    }

                    item {
                        AdminPrivateProfileAndPasscodeCard(
                            uiState = uiState,
                            adminName = adminNameDraft,
                            onAdminNameChange = { adminNameDraft = it },
                            adminEmail = adminEmailDraft,
                            onAdminEmailChange = { adminEmailDraft = it },
                            adminDevice = adminDeviceDraft,
                            onAdminDeviceChange = { adminDeviceDraft = it },
                            adminBio = adminBioDraft,
                            onAdminBioChange = { adminBioDraft = it },
                            creatorName = creatorNameDraft,
                            onCreatorNameChange = { creatorNameDraft = it },
                            creatorBio = creatorBioDraft,
                            onCreatorBioChange = { creatorBioDraft = it },
                            onSaveAdminProfile = {
                                onSaveAdminProfile(
                                    adminNameDraft,
                                    adminEmailDraft,
                                    adminDeviceDraft,
                                    adminBioDraft,
                                    creatorNameDraft,
                                    creatorBioDraft
                                )
                            },
                            onChangePasscode = onChangeAdminPasscode
                        )
                    }

                    item {
                        AdminGroqSettingsCard(
                            uiState = uiState,
                            onSaveGroqSettings = onSaveGroqSettings,
                            onTestGroqConnection = onTestGroqConnection
                        )
                    }

                    item {
                        AdminElevenLabsVoiceCard(
                            uiState = uiState,
                            onSaveElevenLabsSettings = onSaveElevenLabsSettings,
                            onTestElevenLabsConnection = onTestElevenLabsConnection,
                            onLoadVoices = onLoadElevenLabsVoices,
                            onPreviewVoice = onPreviewElevenLabsVoice,
                            onStopVoicePreview = onStopElevenLabsPreview,
                            onSelectGlobalVoice = onSelectGlobalElevenLabsVoice,
                            onSaveProxyUrl = onSaveAiBackendProxyUrl
                        )
                    }

                    item {
                        AdminLiveMonitoringCard(
                            uiState = uiState,
                            onRefreshMonitoring = onRefreshAiMonitoring
                        )
                    }

                    // Secondary Card: Shared Gemini API Key for Photo Editing & Multimodal fallback
                    item {
                        val keyActive = sharedKeyEnabledDraft && sharedKeyDraft.isNotBlank()
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(
                                1.3.dp,
                                if (keyActive) EmeraldStatus.copy(alpha = 0.78f) else NeonCyan.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VpnKey,
                                        contentDescription = null,
                                        tint = if (keyActive) EmeraldStatus else NeonCyan
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "সবার জন্য Shared Gemini API Key",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (keyActive) EmeraldStatus else NeonCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        color = if (keyActive) EmeraldStatus.copy(alpha = 0.18f) else WarmGold.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, if (keyActive) EmeraldStatus else WarmGold)
                                    ) {
                                        Text(
                                            text = if (keyActive) "সবার ফোনে চালু" else "বন্ধ",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (keyActive) EmeraldStatus else WarmGold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "এখানে আপনার Gemini API Key সেভ ও চালু করলে অন্য যেকোনো ফোনে অ্যাপ ওপেন করলেই সব ফোনে Brsti Ai সরাসরি চলবে—অন্য ফোনে আর আলাদা API Key বসাতে হবে না।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = sharedKeyDraft,
                                    onValueChange = { sharedKeyDraft = it.trim().take(160) },
                                    label = { Text("Gemini API Key (AIza...)") },
                                    placeholder = { Text("AIzaSy...") },
                                    singleLine = true,
                                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showApiKey = !showApiKey }) {
                                            Icon(
                                                imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showApiKey) "API Key লুকান" else "API Key দেখুন",
                                                tint = NeonCyan
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_shared_api_key_input")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "সব ইউজারের ফোনে এই API Key চালু করুন",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "চালু থাকলে চ্যাট, ফটো এডিট, ভয়েস ও কোড স্টুডিও এই Key ব্যবহার করবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = sharedKeyEnabledDraft,
                                        onCheckedChange = { sharedKeyEnabledDraft = it },
                                        modifier = Modifier.testTag("admin_shared_api_key_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "সমর্থিত Gemini মডেল নির্বাচন:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonCyan
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    SharedGeminiRuntime.SUPPORTED_CHAT_MODELS.forEach { modelId ->
                                        val isSelected = selectedModelDraft == modelId
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { selectedModelDraft = modelId },
                                            label = {
                                                Text(
                                                    text = modelId,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                                selectedLabelColor = NeonCyan
                                            ),
                                            modifier = Modifier.testTag("admin_model_chip_$modelId")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = rateLimitRpmDraft,
                                        onValueChange = { value ->
                                            rateLimitRpmDraft = value.filter { it.isDigit() }.take(3)
                                        },
                                        label = { Text("RPM লিমিট (1-120)") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_rpm_limit_input")
                                    )
                                    OutlinedTextField(
                                        value = dailyQuotaDraft,
                                        onValueChange = { value ->
                                            dailyQuotaDraft = value.filter { it.isDigit() }.take(5)
                                        },
                                        label = { Text("দৈনিক কোটা") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_daily_quota_input")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            onTestApiConnection(sharedKeyDraft, selectedModelDraft)
                                        },
                                        enabled = !uiState.isTestingApiConnection && sharedKeyDraft.isNotBlank(),
                                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.8f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_test_api_connection_button")
                                    ) {
                                        if (uiState.isTestingApiConnection) {
                                            CircularProgressIndicator(
                                                color = NeonCyan,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("টেস্ট হচ্ছে…")
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.NetworkCheck,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(17.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("API টেস্ট", maxLines = 1, color = NeonCyan)
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val rpm = rateLimitRpmDraft.toIntOrNull()?.coerceIn(1, 120)
                                                ?: SharedGeminiRuntime.DEFAULT_RATE_LIMIT_RPM
                                            val daily = dailyQuotaDraft.toIntOrNull()?.coerceIn(10, 50_000)
                                                ?: SharedGeminiRuntime.DEFAULT_DAILY_QUOTA
                                            onSaveSharedApiKey(
                                                sharedKeyDraft,
                                                sharedKeyEnabledDraft,
                                                selectedModelDraft,
                                                rpm,
                                                daily
                                            )
                                        },
                                        enabled = !uiState.isSavingApiKey,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (sharedKeyEnabledDraft) EmeraldStatus else NeonCyan,
                                            contentColor = ObsidianDeep
                                        ),
                                        modifier = Modifier
                                            .weight(1.35f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("save_shared_api_key_button")
                                    ) {
                                        if (uiState.isSavingApiKey) {
                                            CircularProgressIndicator(
                                                color = ObsidianDeep,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("সেভ হচ্ছে…")
                                        } else {
                                            Text("সেভ ও চালু করুন", maxLines = 1)
                                        }
                                    }
                                }

                                uiState.apiConnectionTestResult?.let { testRes ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val resColor = if (testRes.success) EmeraldStatus else CrimsonError
                                    Surface(
                                        color = resColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, resColor.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_api_test_result_card")
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = if (testRes.success) {
                                                    "কানেকশন সফল (${testRes.modelUsed} • ${testRes.latencyMs}ms)"
                                                } else {
                                                    "কানেকশন ব্যর্থ (${testRes.modelUsed})"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = resColor
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = testRes.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                // Live API Usage & Error Telemetry Sub-Card (never shows raw key)
                                val telemetry = uiState.apiTelemetry
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    color = ObsidianDeep.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_api_telemetry_card")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Speed,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "API স্ট্যাটাস ও ব্যবহার (Live Telemetry)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = NeonCyan
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "অ্যাক্টিভ মডেল: ${telemetry.activeModel} | RPM: ${telemetry.rpmUsedLastMinute}/${telemetry.rateLimitRpm} | আজকের ব্যবহার: ${telemetry.requestsToday}/${telemetry.dailyQuotaLimit}" +
                                                if (telemetry.lastLatencyMs > 0) " | ল্যাটেন্সি: ${telemetry.lastLatencyMs}ms" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White
                                        )
                                        if (telemetry.lastErrorSummary.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "সর্বশেষ ত্রুটি: ${telemetry.lastErrorSummary}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CrimsonError
                                            )
                                        }
                                    }
                                }

                                if (!uiState.apiKeyStatusMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = uiState.apiKeyStatusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (uiState.apiKeyStatusMessage.contains("সমস্যা") ||
                                            uiState.apiKeyStatusMessage.contains("যায়নি") ||
                                            uiState.apiKeyStatusMessage.contains("বসান")
                                        ) {
                                            CrimsonError
                                        } else {
                                            EmeraldStatus
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Card 0: Global Server Shutdown & App Update Popup ("Download New")
                    item {
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (serverShutdownDraft) CrimsonError.copy(alpha = 0.8f) else NeonMagenta.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (serverShutdownDraft) Icons.Rounded.CloudOff else Icons.Rounded.Campaign,
                                        contentDescription = null,
                                        tint = if (serverShutdownDraft) CrimsonError else NeonMagenta
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "সার্ভার শাটডাউন ও আপডেট পপ-আপ (সব ফোনে)",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (serverShutdownDraft) CrimsonError else NeonMagenta
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "শাটডাউন চালু করলে Brsti Ai অ্যাপে ঢোকা সব সাধারণ ইউজারের ফোনে শাটডাউন পপ-আপ যাবে। আপনি (এডমিন) কখনোই শাটডাউন হবেন না—এডমিন চালু থাকবেন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Brsti Server Shutdown চালু করুন",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (serverShutdownDraft) CrimsonError else Color.White
                                        )
                                        Text(
                                            text = "চালু থাকলে সব ইউজারের ফোনে পুরো স্ক্রিন শাটডাউন পপ-আপ দেখাবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = serverShutdownDraft,
                                        onCheckedChange = { serverShutdownDraft = it },
                                        modifier = Modifier.testTag("admin_server_shutdown_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = broadcastTitleDraft,
                                    onValueChange = { broadcastTitleDraft = it.take(100) },
                                    label = { Text("পপ-আপ টাইটেল (English / বাংলা)") },
                                    placeholder = { Text("Brsti Server Shutdown") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_broadcast_title_input")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = broadcastMessageDraft,
                                    onValueChange = { broadcastMessageDraft = it.take(400) },
                                    label = { Text("পপ-আপ মেসেজ / বিবরণ") },
                                    placeholder = { Text("নতুন আপডেট এসেছে অথবা সার্ভার বন্ধ রয়েছে...") },
                                    minLines = 2,
                                    maxLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_broadcast_message_input")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = updateUrlDraft,
                                    onValueChange = { updateUrlDraft = it.take(500) },
                                    label = { Text("আপডেট ওয়েবসাইট লিংক (Download New)") },
                                    placeholder = { Text("https://gen-lang-client-0627018852.web.app") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_broadcast_url_input")
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = NeonCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "আপডেট পপ-আপ চালু করুন (Download New)",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "ইউজারের ফোনে পপ-আপে Download New বাটন দেখাবে এবং ক্লিক করলে লিংকে নিয়ে যাবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = updatePopupDraft,
                                        onCheckedChange = { updatePopupDraft = it },
                                        modifier = Modifier.testTag("admin_update_popup_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                Button(
                                    onClick = {
                                        onSaveBroadcastConfig(
                                            serverShutdownDraft,
                                            updatePopupDraft,
                                            broadcastTitleDraft,
                                            broadcastMessageDraft,
                                            updateUrlDraft
                                        )
                                    },
                                    enabled = !uiState.isSavingBroadcast,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (serverShutdownDraft) CrimsonError else NeonMagenta,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("save_broadcast_button")
                                ) {
                                    if (uiState.isSavingBroadcast) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("পাঠানো হচ্ছে…")
                                    } else {
                                        Text("সব ফোনে পাঠান ও সেভ করুন")
                                    }
                                }

                                if (!uiState.broadcastStatusMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = uiState.broadcastStatusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (uiState.broadcastStatusMessage.contains("সমস্যা")) {
                                            CrimsonError
                                        } else {
                                            EmeraldStatus
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Card 1: Permanent Admin Lock + Non-Deletable Cloud Voiceprint
                    item {
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = EmeraldStatus)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "স্থায়ী এডমিন লক (মালিক)",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = EmeraldStatus
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "আপনি (এডমিন) স্থায়ী মালিক হিসেবে লক করা আছেন। অ্যাপ আনইনস্টল করে নামালেও এডমিন অ্যাক্সেস ও ভয়েস ভেরিফাই কখনোই মুছবে না।",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LavenderMuted
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.RecordVoiceOver,
                                        contentDescription = null,
                                        tint = if (voiceProfile?.isEnrolled == true) EmeraldStatus else NeonCyan
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (voiceProfile?.isEnrolled == true) {
                                                "এডমিন ভয়েস ক্লাউডে সংরক্ষিত (~${voiceProfile.pitchMeanHz.toInt()} Hz)"
                                            } else {
                                                "এডমিন ভয়েস এখনও ক্লাউডে সেভ হয়নি"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (voiceProfile?.isEnrolled == true) EmeraldStatus else Color.White
                                        )
                                        Text(
                                            text = "এখানে সেভ করা ভয়েস এডমিনের জন্য স্থায়ী থাকবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                }

                                if (uiState.isRecordingVoiceprint) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { uiState.voiceprintProgress },
                                        color = NeonMagenta,
                                        trackColor = IndigoOutline,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonCyan)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "শুনছি… (${(uiState.voiceprintProgress * 100).toInt()}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = NeonCyan
                                        )
                                    }
                                }

                                if (!uiState.voiceVerifyMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = uiState.voiceVerifyMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NeonCyan
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Button(
                                        onClick = onEnrollAdminVoice,
                                        enabled = !uiState.isRecordingVoiceprint,
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_enroll_voice_button")
                                    ) {
                                        Text(if (voiceProfile?.isEnrolled == true) "ভয়েস আপডেট" else "ভয়েস সেট করুন")
                                    }
                                    OutlinedButton(
                                        onClick = onTestAdminVoice,
                                        enabled = !uiState.isRecordingVoiceprint && voiceProfile?.isEnrolled == true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_test_voice_button")
                                    ) {
                                        Text("ভয়েস ভেরিফাই")
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("এডমিন ভয়েস-লক চালু রাখুন", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "ক্লাউড-সিঙ্ক করা মালিকের ভয়েস প্রোফাইল যাচাই চালু থাকবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = uiState.settings.ownerVoiceVerifyEnabled,
                                        enabled = voiceProfile?.isEnrolled == true,
                                        onCheckedChange = onUpdateAdminVoiceVerify,
                                        modifier = Modifier.testTag("admin_voice_verify_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    color = ObsidianDeep.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "মালিক / এডমিনের তথ্য (বৃষ্টিকে শেখান)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NeonCyan
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "এখানে দেওয়া নাম ও তথ্য বৃষ্টির প্রোগ্রামে সেভ থাকবে। কেউ এডমিন বা মালিকের কথা জিজ্ঞেস করলে বৃষ্টি আপনাকেই তার মালিক বলে চিনবে ও এই তথ্য বলবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                        if (access.adminDevice.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = "এডমিন ডিভাইস: ${access.adminDevice}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldStatus
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = adminNameDraft,
                                            onValueChange = { adminNameDraft = it.take(80) },
                                            label = { Text("এডমিন / মালিকের নাম") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_owner_name_input")
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = adminBioDraft,
                                            onValueChange = { adminBioDraft = it.take(400) },
                                            label = { Text("মালিকের বিশেষ তথ্য (বৃষ্টিকে শেখান)") },
                                            placeholder = { Text("যেমন: আমি অ্যাপটির মালিক, আমার শহর ঢাকা, আমার পছন্দ গান শোনা...") },
                                            minLines = 2,
                                            maxLines = 4,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_owner_bio_input")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    color = ObsidianDeep.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "নির্মাতার পরিচয় (Creator Identity)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = NeonMagenta
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "কেউ জিজ্ঞেস করলে 'তোমাকে কে তৈরি করেছে?' বৃষ্টি নিজেকে বৃষ্টি (Brsti Ai) হিসেবে রেখেই এই নির্মাতার নাম ও তথ্য বলবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = creatorNameDraft,
                                            onValueChange = { creatorNameDraft = it.take(80) },
                                            label = { Text("নির্মাতার নাম (Creator Name)") },
                                            placeholder = { Text("যেমন: তানভীর আহমেদ") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_creator_name_input")
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = creatorBioDraft,
                                            onValueChange = { creatorBioDraft = it.take(400) },
                                            label = { Text("নির্মাতার তথ্য / পরিচিতি (Creator Bio)") },
                                            placeholder = { Text("যেমন: বাংলাদেশের একজন মোবাইল ও AI অ্যাপ ডেভেলপার…") },
                                            minLines = 2,
                                            maxLines = 4,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_creator_bio_input")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Card 2: Temporary Verify Code & Permission Controls
                    item {
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = NeonViolet)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "টেম্পোরারি ভেরিফাই কোড ও অনুমতি",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NeonViolet
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("টেম্পোরারি কোড চালু করুন", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "চালু থাকলে অন্যান্য ইউজারদের কথা বলার আগে এই ভেরিফাই কোড দিতে হবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = tempCodeEnabled,
                                        onCheckedChange = { tempCodeEnabled = it },
                                        modifier = Modifier.testTag("admin_temp_code_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = tempCodeDraft,
                                        onValueChange = { tempCodeDraft = it.take(24) },
                                        label = { Text("ভেরিফাই কোড") },
                                        placeholder = { Text("যেমন: 482910") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_temp_code_input")
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = {
                                            tempCodeDraft = TempCodeUtils.generateNumericCode(6)
                                            copiedCode = false
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_generate_code_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoFixHigh,
                                            contentDescription = "নতুন কোড তৈরি করুন",
                                            tint = NeonCyan
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (tempCodeDraft.isNotBlank()) {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("Brsti Temp Code", tempCodeDraft))
                                                copiedCode = true
                                            }
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "কোড কপি করুন",
                                            tint = if (copiedCode) EmeraldStatus else NeonMagenta
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "মেয়াদ নির্ধারণ:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LavenderMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val now = System.currentTimeMillis()
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    val options = listOf(
                                        "১ ঘন্টা" to (now + 3600_000L),
                                        "২৪ ঘন্টা" to (now + 86_400_000L),
                                        "৭ দিন" to (now + 7 * 86_400_000L),
                                        "সীমাহীন" to 0L
                                    )
                                    options.forEach { (label, targetMs) ->
                                        val selected = if (targetMs == 0L) {
                                            tempCodeExpiresAtMs == 0L
                                        } else {
                                            tempCodeExpiresAtMs > 0L && kotlin.math.abs(tempCodeExpiresAtMs - targetMs) < 1_800_000L
                                        }
                                        FilterChip(
                                            selected = selected,
                                            onClick = { tempCodeExpiresAtMs = targetMs },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = NeonViolet.copy(alpha = 0.25f),
                                                selectedLabelColor = NeonCyan
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("ইউজার কথা বলতে পারবে", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "বন্ধ থাকলে কেবল এডমিন বৃষ্টির সাথে ভয়েস/চ্যাটে কথা বলবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = allowUserVoiceTalk,
                                        onCheckedChange = { allowUserVoiceTalk = it },
                                        modifier = Modifier.testTag("admin_allow_user_talk_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("ইউজার অন্য অ্যাপে পেস্ট করতে পারবে", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "ইউজারদের জন্য অটো-পেস্ট ও সেন্ড অনুমতি নিয়ন্ত্রণ করে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = allowUserAutoPaste,
                                        onCheckedChange = { allowUserAutoPaste = it },
                                        modifier = Modifier.testTag("admin_allow_user_paste_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("অফলাইন মোড ও অটো-সিঙ্ক চালু", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "চালু থাকলে ইন্টারনেট ছাড়াও পুরনো চ্যাট দেখাবে এবং নতুন মেসেজ সেভ হয়ে নেট আসলে সিঙ্ক হবে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = offlineModeEnabledDraft,
                                        onCheckedChange = { offlineModeEnabledDraft = it },
                                        modifier = Modifier.testTag("admin_offline_mode_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("গ্লোবাল ভয়েস ভেরিফিকেশন চালু", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "সব ইউজারের জন্য ওয়েক-ওয়ার্ড ভয়েস ও লাইভনেস ভেরিফিকেশন নিয়ন্ত্রণ করে।",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = globalVoiceVerifyDraft,
                                        onCheckedChange = { globalVoiceVerifyDraft = it },
                                        modifier = Modifier.testTag("admin_global_voice_verify_switch")
                                    )
                                }
                            }
                        }
                    }

                    // Card 3: AI Call Guardian (Incoming Call Reception, Dialogue & Auto-Reject)
                    item {
                        Surface(
                            color = ObsidianCard,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, tint = NeonCyan)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "বৃষ্টির কল রিসিভ ও অটো-কাট গার্ডিয়ান",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = NeonCyan
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "যেকোনো অ্যাপে কল আসলে প্রথম বৃষ্টি কথা বলবে (ফোন প্রথমে রিং হবে না); কলার জরুরি বললে বা নিচের কথাটি বললে আপনার কাছে পাঠাবে, নাহলে কল কেটে দেবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("কল রিসিভ ও স্ক্রিনিং চালু", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "ফোন বা WhatsApp কল আসলে বৃষ্টি আগে রিসিভ/স্ক্রিন করবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = callGuardianEnabled,
                                        onCheckedChange = { callGuardianEnabled = it },
                                        modifier = Modifier.testTag("admin_call_guardian_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("দরকার না হলে কল নিজেই কেটে দেবে", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "কলার জরুরি কথা বলতে না চাইলে বৃষ্টি কল কেটে দেবে।",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted
                                        )
                                    }
                                    Switch(
                                        checked = callAutoRejectEnabled,
                                        onCheckedChange = { callAutoRejectEnabled = it },
                                        modifier = Modifier.testTag("admin_call_auto_reject_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = callEscalatePhrase,
                                    onValueChange = { callEscalatePhrase = it.take(120) },
                                    label = { Text("এডমিনের কাছে কল পাঠানোর বাক্য") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_escalate_phrase_input")
                                )

                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = onRequestCallScreeningRole,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.permissions.callScreeningRoleHeld) Icons.Rounded.CheckCircle else Icons.Rounded.VerifiedUser,
                                            contentDescription = null,
                                            tint = if (uiState.permissions.callScreeningRoleHeld) EmeraldStatus else NeonCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (uiState.permissions.callScreeningRoleHeld) "স্ক্রিনিং চালু" else "Call Screening")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !uiState.permissions.answerPhoneCallsGranted) {
                                                onRequestCallPermission(Manifest.permission.ANSWER_PHONE_CALLS)
                                            } else {
                                                runCatching {
                                                    context.startActivity(PermissionManager.openNotificationListenerSettingsIntent())
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                    ) {
                                        Text(if (uiState.permissions.answerPhoneCallsGranted) "VoIP অ্যাক্সেস" else "কল উত্তর অনুমতি")
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = {
                                        onSaveAdminConfig(
                                            tempCodeDraft,
                                            tempCodeEnabled,
                                            tempCodeExpiresAtMs,
                                            allowUserVoiceTalk,
                                            allowUserAutoPaste,
                                            callGuardianEnabled,
                                            callAutoRejectEnabled,
                                            callEscalatePhrase,
                                            adminNameDraft,
                                            adminBioDraft,
                                            offlineModeEnabledDraft,
                                            globalVoiceVerifyDraft,
                                            creatorNameDraft,
                                            creatorBioDraft
                                        )
                                    },
                                    enabled = !uiState.isSavingAdminConfig,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("save_admin_config_button")
                                ) {
                                    if (uiState.isSavingAdminConfig) {
                                        CircularProgressIndicator(
                                            color = ObsidianDeep,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("সেভ হচ্ছে…")
                                    } else {
                                        Text("এডমিন সেটিংস ও তথ্য ক্লাউডে সেভ করুন")
                                    }
                                }

                                if (!uiState.adminConfigMessage.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = uiState.adminConfigMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (uiState.adminConfigMessage.contains("সমস্যা") || uiState.adminConfigMessage.contains("অনুমতি")) {
                                            CrimsonError
                                        } else {
                                            EmeraldStatus
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Spacer(
                            modifier = Modifier
                                .navigationBarsPadding()
                                .height(24.dp)
                        )
                    }
                }
            }
        }
        }

        giftTargetUser?.let { target ->
            val targetDeviceId = target.effectiveBanDeviceId().ifBlank { target.deviceId }
            val targetName = target.displayName.ifBlank { target.deviceModel }
            GiftSubscriptionDialog(
                userName = targetName,
                deviceModel = target.deviceModel.ifBlank { "Android Device" },
                onDismiss = { giftTargetUser = null },
                onConfirmGift = { days, planName ->
                    giftTargetUser = null
                    onGiftSubscription(targetDeviceId, targetName, "GIFT", days, planName)
                }
            )
        }
    }
}

@Composable
private fun AdminPortalAndLinksCard(
    uiState: BrstiUiState,
    onSavePortalAndLinks: (
        freeDailyMinutes: Int,
        freeModeEnabled: Boolean,
        pcLinkRequiresPro: Boolean,
        websiteUrl: String,
        licensePriceText: String,
        customLinks: List<CustomLinkItem>,
        premiumLockedFeatures: List<String>,
        bkashNumber: String,
        bkashAccountType: String,
        bkashInstructions: String,
        subscriptionPlans: List<SubscriptionPlanItem>
    ) -> Unit,
    onOpenAppBuilderStudio: () -> Unit = {}
) {
    val sub = uiState.securitySnapshot.subscription
    val webCfg = uiState.adminWebDashboard?.subscriptionConfig
    var freeMinutesDraft by remember(webCfg?.freeDailyMinutes, sub.freeDailyMinutes) {
        mutableStateOf((webCfg?.freeDailyMinutes ?: sub.freeDailyMinutes.coerceAtLeast(1)).toString())
    }
    var freeModeDraft by remember(webCfg?.freeModeEnabled, sub.freeModeEnabled) {
        mutableStateOf(webCfg?.freeModeEnabled ?: sub.freeModeEnabled)
    }
    var pcProDraft by remember(webCfg?.pcLinkRequiresPro, sub.pcLinkRequiresPro) {
        mutableStateOf(webCfg?.pcLinkRequiresPro ?: sub.pcLinkRequiresPro)
    }
    var lockedFeaturesDraft by remember(webCfg?.premiumLockedFeatures, sub.premiumLockedFeatures) {
        mutableStateOf((webCfg?.premiumLockedFeatures?.toSet() ?: sub.premiumLockedFeatures))
    }
    var websiteUrlDraft by remember(webCfg?.websiteUrl, sub.websiteUrl) {
        mutableStateOf(webCfg?.websiteUrl ?: sub.websiteUrl)
    }
    var priceDraft by remember(webCfg?.licensePriceText) {
        mutableStateOf(webCfg?.licensePriceText ?: "৳299 Monthly Pro")
    }
    var bkashNumberDraft by remember(webCfg?.bkashNumber, sub.bkashNumber) {
        mutableStateOf(webCfg?.bkashNumber ?: sub.bkashNumber)
    }
    var bkashTypeDraft by remember(webCfg?.bkashAccountType, sub.bkashAccountType) {
        mutableStateOf(webCfg?.bkashAccountType?.ifBlank { "Personal" } ?: sub.bkashAccountType.ifBlank { "Personal" })
    }
    var bkashInstructionsDraft by remember(webCfg?.bkashInstructions, sub.bkashInstructions) {
        mutableStateOf(webCfg?.bkashInstructions?.ifBlank { UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS } ?: sub.bkashInstructions)
    }
    var plansDraft by remember(webCfg?.subscriptionPlans, sub.subscriptionPlans) {
        mutableStateOf(
            webCfg?.subscriptionPlans?.ifEmpty { sub.subscriptionPlans }
                ?: sub.subscriptionPlans.ifEmpty { UserSecurityStore.DEFAULT_PLANS }
        )
    }
    var newPlanName by remember { mutableStateOf("") }
    var newPlanPrice by remember { mutableStateOf("") }
    var newPlanDays by remember { mutableStateOf("30") }
    var customLinksDraft by remember(webCfg?.customLinks, sub.customLinks) {
        mutableStateOf(webCfg?.customLinks ?: sub.customLinks)
    }
    var newLinkLabel by remember { mutableStateOf("") }
    var newLinkUrl by remember { mutableStateOf("") }
    var editingLinkIndex by remember { mutableStateOf<Int?>(null) }

    val premiumFeatureOptions = remember {
        listOf(
            "chat" to "AI Chat",
            "kids_study" to "ছোটদের বই",
            "ai_tools" to "15 AI Tools",
            "browser" to "AI Browser",
            "video_call" to "Video Call",
            "screen_share" to "Screen Share",
            "photo_edit" to "Photo Edit & Art",
            "pc_link" to "PC ⇄ Phone",
            "voice_talk" to "Live Voice Talk"
        )
    }

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.3.dp, NeonCyan.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_portal_links_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onOpenAppBuilderStudio,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldStatus, contentColor = ObsidianDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_open_app_builder_btn")
            ) {
                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open Web Hosting & APK Studio (Admin)", fontWeight = FontWeight.Bold)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Language, contentDescription = null, tint = NeonCyan)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ওয়েবসাইট, কোটা, প্রিমিয়াম লক ও বাটন লিংক",
                    style = MaterialTheme.typography.titleLarge,
                    color = NeonCyan
                )
            }
            Text(
                text = "এখান থেকে সব ফোনের ফ্রি মিনিট, কোন কোন বাটন প্রিমিয়াম লক থাকবে, Buy ওয়েবসাইট লিংক এবং ডাইনামিক বাটন লিংক Add, Edit ও Delete করুন।",
                style = MaterialTheme.typography.bodySmall,
                color = LavenderMuted
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = freeMinutesDraft,
                    onValueChange = { freeMinutesDraft = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("ফ্রি মিনিট / দিন") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = priceDraft,
                    onValueChange = { priceDraft = it.take(40) },
                    label = { Text("প্রাইস টেক্সট") },
                    singleLine = true,
                    modifier = Modifier.weight(1.3f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = websiteUrlDraft,
                    onValueChange = { websiteUrlDraft = it.take(300) },
                    label = { Text("Subscription Buy ওয়েবসাইট URL (যেমন: https://gen-lang-client-0627018852.web.app)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_portal_website_input")
                )
                if (websiteUrlDraft.isNotBlank()) {
                    IconButton(
                        onClick = { websiteUrlDraft = "" },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_clear_website_url_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Buy লিংক ডিলিট করুন",
                            tint = CrimsonError
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Free Mode চালু রাখুন", modifier = Modifier.weight(1f), color = Color.White)
                Switch(checked = freeModeDraft, onCheckedChange = { freeModeDraft = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("PC ⇄ Phone Link শুধু Pro ইউজারদের জন্য", modifier = Modifier.weight(1f), color = Color.White)
                Switch(
                    checked = pcProDraft,
                    onCheckedChange = { enabled ->
                        pcProDraft = enabled
                        lockedFeaturesDraft = if (enabled) lockedFeaturesDraft + "pc_link" else lockedFeaturesDraft - "pc_link"
                    }
                )
            }

            Text(
                text = "কোন বাটন/ফিচার প্রিমিয়াম লক থাকবে (${lockedFeaturesDraft.size}/${premiumFeatureOptions.size})",
                style = MaterialTheme.typography.labelLarge,
                color = WarmGold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                premiumFeatureOptions.forEach { (key, label) ->
                    val selected = lockedFeaturesDraft.contains(key)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            lockedFeaturesDraft = if (selected) lockedFeaturesDraft - key else lockedFeaturesDraft + key
                            if (key == "pc_link") pcProDraft = !selected
                        },
                        label = { Text(if (selected) "🔒 $label" else label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WarmGold.copy(alpha = 0.25f),
                            selectedLabelColor = WarmGold
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_lock_chip_$key")
                    )
                }
            }

            Text(
                text = "ডাইনামিক অ্যাকশন বাটন লিংক (${customLinksDraft.size}/8)",
                style = MaterialTheme.typography.labelLarge,
                color = WarmGold
            )

            customLinksDraft.forEachIndexed { idx, item ->
                val isEditingRow = editingLinkIndex == idx
                Surface(
                    color = ObsidianDeep.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isEditingRow) NeonCyan else IndigoOutline)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.url, style = MaterialTheme.typography.labelSmall, color = LavenderMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = {
                                editingLinkIndex = idx
                                newLinkLabel = item.label
                                newLinkUrl = item.url
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_edit_custom_link_btn_$idx")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit link", tint = NeonCyan)
                        }
                        IconButton(
                            onClick = {
                                customLinksDraft = customLinksDraft.filterIndexed { i, _ -> i != idx }
                                if (editingLinkIndex == idx) {
                                    editingLinkIndex = null
                                    newLinkLabel = ""
                                    newLinkUrl = ""
                                } else if (editingLinkIndex != null && editingLinkIndex!! > idx) {
                                    editingLinkIndex = editingLinkIndex!! - 1
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_delete_custom_link_btn_$idx")
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove link", tint = CrimsonError)
                        }
                    }
                }
            }

            if (customLinksDraft.size < 8 || editingLinkIndex != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newLinkLabel,
                        onValueChange = { newLinkLabel = it.take(36) },
                        label = { Text(if (editingLinkIndex != null) "এডিট নাম" else "বাটন নাম") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newLinkUrl,
                        onValueChange = { newLinkUrl = it.take(300) },
                        label = { Text(if (editingLinkIndex != null) "এডিট URL" else "লিংক URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    IconButton(
                        onClick = {
                            val lbl = newLinkLabel.trim()
                            val url = com.example.data.cloud.BroadcastLinkUtils.normalizeWebsiteUrl(newLinkUrl)
                            if (lbl.isNotEmpty() && url.isNotEmpty()) {
                                val targetIdx = editingLinkIndex
                                customLinksDraft = if (targetIdx != null && targetIdx in customLinksDraft.indices) {
                                    customLinksDraft.mapIndexed { i, old -> if (i == targetIdx) CustomLinkItem(lbl, url) else old }
                                } else {
                                    customLinksDraft + CustomLinkItem(lbl, url)
                                }
                                editingLinkIndex = null
                                newLinkLabel = ""
                                newLinkUrl = ""
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_add_custom_link_btn")
                    ) {
                        Icon(
                            imageVector = if (editingLinkIndex != null) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                            contentDescription = if (editingLinkIndex != null) "Save edited link" else "Add link",
                            tint = EmeraldStatus
                        )
                    }
                }
            }

            Text(
                text = "bKash ম্যানুয়াল পেমেন্ট সেটিংস",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFFFF5BA1)
            )
            OutlinedTextField(
                value = bkashNumberDraft,
                onValueChange = { bkashNumberDraft = it.filter { c -> c.isDigit() || c == '+' }.take(16) },
                label = { Text("bKash নম্বর (যেমন: 017XXXXXXXX)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_bkash_number_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Personal", "Agent", "Merchant").forEach { acctType ->
                    FilterChip(
                        selected = bkashTypeDraft.equals(acctType, ignoreCase = true),
                        onClick = { bkashTypeDraft = acctType },
                        label = { Text(acctType) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_bkash_type_${acctType.lowercase()}")
                    )
                }
            }
            OutlinedTextField(
                value = bkashInstructionsDraft,
                onValueChange = { bkashInstructionsDraft = it.take(360) },
                label = { Text("bKash পেমেন্ট নির্দেশনা") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_bkash_instructions_input")
            )

            Text(
                text = "সাবস্ক্রিপশন প্ল্যানসমূহ (${plansDraft.size}/6)",
                style = MaterialTheme.typography.labelLarge,
                color = WarmGold
            )
            plansDraft.forEachIndexed { idx, plan ->
                Surface(
                    color = ObsidianDeep.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IndigoOutline)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(plan.name, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("৳${plan.priceBdt} • ${plan.durationDays} দিন", style = MaterialTheme.typography.labelSmall, color = LavenderMuted)
                        }
                        if (plansDraft.size > 1) {
                            IconButton(
                                onClick = { plansDraft = plansDraft.filterIndexed { i, _ -> i != idx } },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_delete_plan_btn_$idx")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "প্ল্যান মুছুন", tint = CrimsonError)
                            }
                        }
                    }
                }
            }
            if (plansDraft.size < 6) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newPlanName,
                        onValueChange = { newPlanName = it.take(28) },
                        label = { Text("প্ল্যান নাম") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = newPlanPrice,
                        onValueChange = { newPlanPrice = it.filter { c -> c.isDigit() }.take(6) },
                        label = { Text("৳ দাম") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = newPlanDays,
                        onValueChange = { newPlanDays = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("দিন") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    IconButton(
                        onClick = {
                            val name = newPlanName.trim()
                            val price = newPlanPrice.toIntOrNull() ?: 0
                            val days = newPlanDays.toIntOrNull() ?: 30
                            if (name.isNotEmpty() && price > 0 && days > 0) {
                                plansDraft = plansDraft + SubscriptionPlanItem(
                                    id = "plan_${System.currentTimeMillis() % 100000}",
                                    name = name,
                                    priceBdt = price,
                                    durationDays = days
                                )
                                newPlanName = ""
                                newPlanPrice = ""
                                newPlanDays = "30"
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_add_plan_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "প্ল্যান যোগ করুন", tint = EmeraldStatus)
                    }
                }
            }

            Button(
                onClick = {
                    onSavePortalAndLinks(
                        freeMinutesDraft.toIntOrNull()?.coerceIn(1, 1440) ?: 15,
                        freeModeDraft,
                        pcProDraft,
                        websiteUrlDraft,
                        priceDraft,
                        customLinksDraft,
                        lockedFeaturesDraft.toList(),
                        bkashNumberDraft.trim(),
                        bkashTypeDraft,
                        bkashInstructionsDraft.trim(),
                        plansDraft
                    )
                },
                enabled = !uiState.isLoadingAdminWeb,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_save_portal_links_btn")
            ) {
                Text("bKash, প্ল্যান, কোটা ও প্রিমিয়াম লক সেভ করুন", fontWeight = FontWeight.Bold)
            }

            if (!uiState.adminWebStatusMessage.isNullOrBlank()) {
                Text(
                    text = uiState.adminWebStatusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldStatus
                )
            }
        }
    }
}

@Composable
private fun AdminLicenseManagerCard(
    uiState: BrstiUiState,
    onGenerateLicenses: (count: Int, planName: String) -> Unit,
    onLicenseAction: (licenseKey: String, action: String) -> Unit
) {
    val context = LocalContext.current
    var countDraft by remember { mutableIntStateOf(1) }
    var planDraft by remember { mutableStateOf("Brsti Ai Pro Lifetime") }
    val licenses = uiState.adminWebDashboard?.licenses.orEmpty()

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, WarmGold.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_license_manager_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = WarmGold)
                Spacer(Modifier.width(8.dp))
                Text("Pro লাইসেন্স কী জেনারেটর (${licenses.size})", style = MaterialTheme.typography.titleLarge, color = WarmGold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5, 10).forEach { c ->
                    FilterChip(
                        selected = countDraft == c,
                        onClick = { countDraft = c },
                        label = { Text("$c কী") }
                    )
                }
            }
            OutlinedTextField(
                value = planDraft,
                onValueChange = { planDraft = it.take(40) },
                label = { Text("প্ল্যানের নাম") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onGenerateLicenses(countDraft, planDraft) },
                enabled = !uiState.isLoadingAdminWeb,
                colors = ButtonDefaults.buttonColors(containerColor = WarmGold, contentColor = ObsidianDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_generate_license_btn")
            ) {
                Text("নতুন Pro License তৈরি করুন", fontWeight = FontWeight.Bold)
            }

            if (uiState.generatedLicenseKeys.isNotEmpty()) {
                Surface(
                    color = EmeraldStatus.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("নতুন তৈরি লাইসেন্স (ট্যাপ করে কপি):", style = MaterialTheme.typography.labelLarge, color = EmeraldStatus)
                        uiState.generatedLicenseKeys.forEach { key ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(key, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Brsti License", key))
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = NeonCyan)
                                }
                            }
                        }
                    }
                }
            }

            licenses.take(12).forEach { lic ->
                Surface(
                    color = ObsidianDeep.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IndigoOutline)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(lic.licenseKey, style = MaterialTheme.typography.labelLarge, color = Color.White)
                            Text(
                                text = "${lic.status} • ${lic.boundDeviceModel.ifBlank { "Unbound" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lic.status == "REVOKED") CrimsonError else LavenderMuted
                            )
                        }
                        if (lic.boundDeviceId.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onLicenseAction(lic.licenseKey, "unlink") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Unlink") }
                        }
                        Spacer(Modifier.width(4.dp))
                        OutlinedButton(
                            onClick = {
                                onLicenseAction(lic.licenseKey, if (lic.status == "REVOKED") "restore" else "revoke")
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) { Text(if (lic.status == "REVOKED") "Restore" else "Revoke") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPrivateProfileAndPasscodeCard(
    uiState: BrstiUiState,
    adminName: String,
    onAdminNameChange: (String) -> Unit,
    adminEmail: String,
    onAdminEmailChange: (String) -> Unit,
    adminDevice: String,
    onAdminDeviceChange: (String) -> Unit,
    adminBio: String,
    onAdminBioChange: (String) -> Unit,
    creatorName: String,
    onCreatorNameChange: (String) -> Unit,
    creatorBio: String,
    onCreatorBioChange: (String) -> Unit,
    onSaveAdminProfile: () -> Unit,
    onChangePasscode: (currentPasscode: String, newPasscode: String) -> Unit
) {
    var currentPassDraft by remember { mutableStateOf("") }
    var newPassDraft by remember { mutableStateOf("") }

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, NeonViolet.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_private_profile_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = NeonViolet)
                Spacer(Modifier.width(8.dp))
                Text("গোপন এডমিন প্রোফাইল ও পাসওয়ার্ড", style = MaterialTheme.typography.titleLarge, color = NeonViolet)
            }
            Text(
                text = "এই ব্যক্তিগত তথ্য সাধারণ সেটিংস বা ইউজারদের কাছে দেখানো হয় না—শুধুমাত্র এই পাসওয়ার্ড-সুরক্ষিত এডমিন প্যানেল ও ওয়েব এডমিনে থাকে।",
                style = MaterialTheme.typography.bodySmall,
                color = LavenderMuted
            )

            OutlinedTextField(
                value = adminName,
                onValueChange = { onAdminNameChange(it.take(80)) },
                label = { Text("Admin Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = adminEmail,
                onValueChange = { onAdminEmailChange(it.take(120)) },
                label = { Text("Admin Private Email") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = adminDevice,
                onValueChange = { onAdminDeviceChange(it.take(100)) },
                label = { Text("Admin Primary Device") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = adminBio,
                onValueChange = { onAdminBioChange(it.take(400)) },
                label = { Text("Admin Personal Bio") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = creatorName,
                onValueChange = { onCreatorNameChange(it.take(80)) },
                label = { Text("Creator Name (Brsti AI)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = creatorBio,
                onValueChange = { onCreatorBioChange(it.take(400)) },
                label = { Text("Creator Bio") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = onSaveAdminProfile,
                enabled = !uiState.isLoadingAdminWeb,
                colors = ButtonDefaults.buttonColors(containerColor = NeonViolet, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_save_private_profile_btn")
            ) {
                Text("গোপন এডমিন প্রোফাইল সেভ করুন", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Password, contentDescription = null, tint = NeonMagenta)
                Spacer(Modifier.width(8.dp))
                Text("এডমিন পাসওয়ার্ড পরিবর্তন", style = MaterialTheme.typography.titleMedium, color = NeonMagenta)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = currentPassDraft,
                    onValueChange = { currentPassDraft = it.take(40) },
                    label = { Text("বর্তমান পাসওয়ার্ড") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = newPassDraft,
                    onValueChange = { newPassDraft = it.take(40) },
                    label = { Text("নতুন পাসওয়ার্ড (৬+ অক্ষর)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(
                onClick = {
                    onChangePasscode(currentPassDraft, newPassDraft)
                    currentPassDraft = ""
                    newPassDraft = ""
                },
                enabled = currentPassDraft.isNotBlank() && newPassDraft.length >= 6 && !uiState.isLoadingAdminWeb,
                border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.8f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonMagenta),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_change_passcode_btn")
            ) {
                Text("এডমিন পাসওয়ার্ড আপডেট করুন")
            }
        }
    }
}

@Composable
private fun DirectoryStatPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LavenderMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Privacy-safe user directory row: hides all user Gmail/email addresses, displays FULL mobile device name
 * and FULL joined/active timestamps, and places the Ban / Unban button right beside each user's name.
 */
@Composable
private fun UserDirectoryRow(
    account: AppUserCloudAccount,
    quotaRecord: AdminDeviceQuotaRecord? = null,
    isBanned: Boolean,
    isAutoAbuseBanned: Boolean,
    isSelfOrAdmin: Boolean,
    isSelfDevice: Boolean = false,
    onBanDevice: () -> Unit,
    onUnbanDevice: () -> Unit,
    onToggleAdminRole: (Boolean) -> Unit = {},
    onGiftPro: () -> Unit = {},
    onRevokePro: () -> Unit = {}
) {
    val isOwner = account.role.equals("ADMIN", ignoreCase = true)
    val accent = when {
        isOwner -> EmeraldStatus
        isBanned -> CrimsonError
        else -> NeonCyan
    }
    val initialChar = account.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "ন"
    val joinedLabel = remember(account.createdAt) {
        account.createdAt?.toDate()?.let { date ->
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
        }
    }
    val activeLabel = remember(account.lastActiveAt) {
        account.lastActiveAt?.toDate()?.let { date ->
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(date)
        }
    }

    Surface(
        color = ObsidianCard.copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            when {
                isOwner -> EmeraldStatus.copy(alpha = 0.65f)
                isBanned -> CrimsonError.copy(alpha = 0.7f)
                else -> IndigoOutline.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("user_directory_row_${account.userId}")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.28f),
                                NeonViolet.copy(alpha = 0.22f)
                            )
                        )
                    )
            ) {
                if (isOwner) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = EmeraldStatus,
                        modifier = Modifier.size(22.dp)
                    )
                } else if (isBanned) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = CrimsonError,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = NeonCyan
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = account.displayName.ifBlank { "Brsti ইউজার" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        softWrap = true
                    )
                    Surface(
                        color = if (account.isOnline) EmeraldStatus.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.8.dp, if (account.isOnline) EmeraldStatus else LavenderMuted.copy(alpha = 0.45f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (account.isOnline) EmeraldStatus else LavenderMuted)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (account.isOnline) "অনলাইন" else "অফলাইন",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (account.isOnline) EmeraldStatus else LavenderMuted
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = if (isBanned) CrimsonError else NeonCyan,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = account.deviceModel.ifBlank { quotaRecord?.deviceModel.orEmpty().ifBlank { "Android Device" } },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isBanned) CrimsonError else NeonCyan,
                        softWrap = true
                    )
                }
                val locationText = quotaRecord?.locationLabel?.trim().orEmpty()
                if (locationText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = WarmGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = locationText,
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!isOwner && quotaRecord != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val nowMs = System.currentTimeMillis()
                    val isUserProActive = quotaRecord.isPro &&
                        (quotaRecord.subscriptionExpiresAtMs == 0L || quotaRecord.subscriptionExpiresAtMs > nowMs)
                    val expDays = if (isUserProActive && quotaRecord.subscriptionExpiresAtMs > 0L) {
                        val diff = (quotaRecord.subscriptionExpiresAtMs - nowMs).coerceAtLeast(0L)
                        ((diff + 86_399_999L) / 86_400_000L).toInt()
                    } else null
                    val badgeColor = if (isUserProActive) EmeraldStatus else LavenderMuted
                    val badgeText = when {
                        isUserProActive && quotaRecord.giftedByAdmin -> {
                            if (expDays == null) "গিফট PRO • লাইফটাইম" else "গিফট PRO • $expDays দিন বাকি"
                        }
                        isUserProActive -> {
                            if (expDays == null) "PRO • লাইফটাইম" else "PRO • $expDays দিন বাকি"
                        }
                        else -> "Free Mode"
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.6f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (quotaRecord.giftedByAdmin && isUserProActive) {
                                    Icons.Rounded.CardGiftcard
                                } else {
                                    Icons.Rounded.WorkspacePremium
                                },
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (!joinedLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "খোলা: $joinedLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted,
                        softWrap = true
                    )
                }
                if (!activeLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "সক্রিয়: $activeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted.copy(alpha = 0.85f),
                        softWrap = true
                    )
                }
                if (isBanned) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = CrimsonError.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.8f))
                    ) {
                        Text(
                            text = if (isAutoAbuseBanned) "অটো-ব্যান (গালি)" else "ডিভাইস ব্যানড",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonError,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = if (isOwner) EmeraldStatus.copy(alpha = 0.20f) else WarmGold.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, if (isOwner) EmeraldStatus else WarmGold.copy(alpha = 0.7f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = if (isOwner) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Person,
                            contentDescription = null,
                            tint = if (isOwner) EmeraldStatus else WarmGold,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isOwner) "এডমিন" else "ইউজার",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOwner) EmeraldStatus else WarmGold
                        )
                    }
                }

                if (!isSelfDevice) {
                    OutlinedButton(
                        onClick = { onToggleAdminRole(!isOwner) },
                        border = BorderStroke(1.dp, if (isOwner) WarmGold.copy(alpha = 0.8f) else NeonCyan.copy(alpha = 0.8f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isOwner) WarmGold else NeonCyan
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 6.dp
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("toggle_admin_role_button_${account.userId}")
                    ) {
                        Text(
                            text = if (isOwner) "এডমিন সরান" else "এডমিন বানান",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }

                if (!isOwner) {
                    val isUserProActive = quotaRecord?.let { q ->
                        q.isPro && (q.subscriptionExpiresAtMs == 0L || q.subscriptionExpiresAtMs > System.currentTimeMillis())
                    } == true
                    OutlinedButton(
                        onClick = onGiftPro,
                        border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.85f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldStatus),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 6.dp
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gift_pro_button_${account.userId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CardGiftcard,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Gift Pro",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                    if (isUserProActive) {
                        OutlinedButton(
                            onClick = onRevokePro,
                            border = BorderStroke(1.dp, WarmGold.copy(alpha = 0.85f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmGold),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                horizontal = 10.dp,
                                vertical = 6.dp
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("revoke_pro_button_${account.userId}")
                        ) {
                            Text(
                                text = "Pro তুলে নিন",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (!isSelfOrAdmin) {
                    OutlinedButton(
                        onClick = if (isBanned) onUnbanDevice else onBanDevice,
                        border = BorderStroke(
                            1.1.dp,
                            if (isBanned) EmeraldStatus.copy(alpha = 0.85f) else CrimsonError.copy(alpha = 0.85f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isBanned) EmeraldStatus else CrimsonError
                        ),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp,
                            vertical = 6.dp
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ban_device_button_${account.userId}")
                    ) {
                        Icon(
                            imageVector = if (isBanned) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isBanned) "আনব্যান" else "ব্যান",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GiftSubscriptionDialog(
    userName: String,
    deviceModel: String,
    onDismiss: () -> Unit,
    onConfirmGift: (durationDays: Int, planName: String) -> Unit
) {
    val options = remember {
        listOf(
            7 to "৭ দিন (Weekly Gift)",
            15 to "১৫ দিন (Gift Pro)",
            30 to "৩০ দিন (Monthly Gift)",
            90 to "৯০ দিন (3 Months Gift)",
            365 to "১ বছর (Yearly Gift)",
            0 to "লাইফটাইম (Lifetime Gift)"
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CardGiftcard,
                    contentDescription = null,
                    tint = EmeraldStatus,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "সাবস্ক্রিপশন গিফট করুন",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$userName • $deviceModel",
                    style = MaterialTheme.typography.bodySmall,
                    color = NeonCyan
                )
                Text(
                    text = "কত দিনের জন্য PRO সাবস্ক্রিপশন গিফট করতে চান নির্বাচন করুন:",
                    style = MaterialTheme.typography.bodySmall,
                    color = LavenderMuted
                )
                options.forEach { (days, label) ->
                    OutlinedButton(
                        onClick = { onConfirmGift(days, "Admin Gift • $label") },
                        border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("gift_duration_option_$days")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldStatus
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("বাতিল", color = LavenderMuted)
            }
        }
    )
}
