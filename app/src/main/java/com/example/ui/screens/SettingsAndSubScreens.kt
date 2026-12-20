package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Message
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.SharedGeminiRuntime
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuCardContainer
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.NeuPillInput
import com.example.ui.components.NeuToggleSwitch
import com.example.ui.components.neuRaised
import com.example.ui.state.BrstiUiState
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.runtime.mutableIntStateOf
import com.example.ui.theme.LocalBrstiPalette
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import kotlinx.coroutines.launch

enum class SettingsSubPage(val title: String) {
    HUB("Settings"),
    PERSONAL("Personal"),
    ASSISTANT("Brsti Ai"),
    VOICE_ENGINE("Voice engine"),
    SECRET_SETTINGS("Secret settings"),
    SKILLS("Skills"),
    SUB_AGENTS("Sub-agents"),
    EMAIL("Email"),
    MESSAGES_WHATSAPP("Messages aur WhatsApp"),
    SOCIAL_MEDIA("Social media"),
    CONNECTORS("Connectors"),
    APP_LOCK("App Lock & Privacy"),
    BACKUP("Backup"),
    ADVANCED("Advanced"),
    OPTIONAL("Optional"),
    BATTERY_SAVER("Battery saver")
}

@Composable
fun BrstiSettingsHubScreen(
    uiState: BrstiUiState,
    initialSubPage: SettingsSubPage = SettingsSubPage.HUB,
    initialSubPageKey: Int = 0,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onUpdatePersonalAccount: (ownerName: String, geminiKey: String, youtubeKey: String) -> Unit,
    onOpenAppearanceStudio: () -> Unit,
    onSetVoicePreset: (String) -> Unit,
    onToggleReadAloud: (Boolean) -> Unit,
    onSetSecretMood: (String) -> Unit,
    onOpenSmartHub: () -> Unit,
    onOpenCodeStudio: () -> Unit,
    onOpenControlCenter: () -> Unit,
    onSaveWorkComms: (email: String, waAnnounce: Boolean, waAutoReply: Boolean, socialHandle: String, socialTone: String) -> Unit,
    onToggleConnector: (String) -> Unit,
    onSaveSixDigitPin: (String) -> Boolean,
    onTogglePinLock: (Boolean) -> Unit,
    onClearPinLock: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleVoiceLock: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onSaveSystemOptions: (mapsEnabled: Boolean, batterySaverAi: Boolean, backendBaseUrl: String) -> Unit,
    onOpenPermissions: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    onSecretAdminTap: () -> Unit = {}
) {
    var currentPage by remember { mutableStateOf(initialSubPage) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(initialSubPage, initialSubPageKey) {
        currentPage = initialSubPage
    }

    BackHandler(enabled = currentPage != SettingsSubPage.HUB) {
        currentPage = SettingsSubPage.HUB
    }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BrstiTopBar(
                title = currentPage.title,
                isBack = true,
                onLeftClick = {
                    if (currentPage == SettingsSubPage.HUB) onBack() else currentPage = SettingsSubPage.HUB
                },
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            when (currentPage) {
                SettingsSubPage.HUB -> {
                    SettingsHubList(
                        uiState = uiState,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onNavigate = { currentPage = it },
                        onToggleDarkTheme = onToggleDarkTheme,
                        onSecretAdminTap = onSecretAdminTap
                    )
                }

                SettingsSubPage.PERSONAL -> {
                    PersonalAccountSubScreen(
                        uiState = uiState,
                        onSave = { name, gemKey, ytKey ->
                            onUpdatePersonalAccount(name, gemKey, ytKey)
                        }
                    )
                }

                SettingsSubPage.ASSISTANT -> {
                    AssistantConfigSubScreen(
                        uiState = uiState,
                        onOpenAppearanceStudio = onOpenAppearanceStudio,
                        onOpenSmartHub = onOpenSmartHub,
                        onToggleDarkTheme = onToggleDarkTheme
                    )
                }

                SettingsSubPage.VOICE_ENGINE -> {
                    VoiceEngineSubScreen(
                        uiState = uiState,
                        onSelectPreset = onSetVoicePreset,
                        onToggleReadAloud = onToggleReadAloud
                    )
                }

                SettingsSubPage.SECRET_SETTINGS -> {
                    SecretMoodSubScreen(
                        currentMood = uiState.securitySnapshot.secretMoodMode,
                        onSelectMood = onSetSecretMood
                    )
                }

                SettingsSubPage.SKILLS -> {
                    QuickActionRedirectSubScreen(
                        heading = "Brsti Ai Skills",
                        description = "Notes, timers, reminders, currency converter, aur daily smart briefing yahan se chalao.",
                        buttonText = "Smart Hub Kholo",
                        onClick = onOpenSmartHub
                    )
                }

                SettingsSubPage.SUB_AGENTS -> {
                    QuickActionRedirectSubScreen(
                        heading = "Website / Code Sub-Agents",
                        description = "Live HTML websites aur coding agents chalane ke liye Code Studio kholo.",
                        buttonText = "Code Studio Kholo",
                        onClick = onOpenCodeStudio
                    )
                }

                SettingsSubPage.EMAIL,
                SettingsSubPage.MESSAGES_WHATSAPP,
                SettingsSubPage.SOCIAL_MEDIA -> {
                    WorkCommsSubScreen(
                        uiState = uiState,
                        focusSection = currentPage,
                        onSave = onSaveWorkComms
                    )
                }

                SettingsSubPage.CONNECTORS -> {
                    ConnectorsSubScreen(
                        connected = uiState.securitySnapshot.connectedServices,
                        onToggle = onToggleConnector
                    )
                }

                SettingsSubPage.APP_LOCK -> {
                    AppLockPrivacySubScreen(
                        uiState = uiState,
                        onSaveSixDigitPin = onSaveSixDigitPin,
                        onTogglePinLock = onTogglePinLock,
                        onClearPinLock = onClearPinLock,
                        onToggleBiometricLock = onToggleBiometricLock,
                        onToggleVoiceLock = onToggleVoiceLock
                    )
                }

                SettingsSubPage.BACKUP -> {
                    BackupDataSubScreen(
                        memoryCount = uiState.memories.size,
                        chatCount = uiState.chatMessages.size,
                        rulesCount = uiState.securitySnapshot.brstiRules.size,
                        onExportBackup = onExportBackup
                    )
                }

                SettingsSubPage.ADVANCED -> {
                    AdvancedOptionsSubScreen(
                        uiState = uiState,
                        onSaveSystemOptions = onSaveSystemOptions,
                        onOpenPermissions = onOpenPermissions,
                        onOpenControlCenter = onOpenControlCenter
                    )
                }

                SettingsSubPage.OPTIONAL -> {
                    OptionalIntegrationsSubScreen(
                        uiState = uiState,
                        onSaveSystemOptions = onSaveSystemOptions
                    )
                }

                SettingsSubPage.BATTERY_SAVER -> {
                    BatterySaverSubScreen(
                        uiState = uiState,
                        onSaveSystemOptions = onSaveSystemOptions
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsHubList(
    uiState: BrstiUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onNavigate: (SettingsSubPage) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSecretAdminTap: () -> Unit
) {
    val palette = LocalBrstiPalette.current
    var secretTapCount by remember { mutableIntStateOf(0) }
    val q = searchQuery.trim().lowercase()
    fun matches(title: String, sub: String): Boolean =
        q.isEmpty() || title.lowercase().contains(q) || sub.lowercase().contains(q)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuPillInput(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = "Search settings...",
            modifier = Modifier.testTag("settings_search_input")
        )

        if (matches("Personal", "Naam, Gemini aur YouTube API keys")) {
            SettingsGroupHeader("ACCOUNT")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                SettingsRowItem(
                    icon = Icons.Rounded.Person,
                    title = "Personal",
                    subtitle = if (uiState.securitySnapshot.hasGeminiApiKey) {
                        "Naam (${uiState.settings.ownerName}) • Gemini Key saved"
                    } else {
                        "⚠️ Gemini API Key নেই — এখান থেকে Key বসান"
                    },
                    onClick = { onNavigate(SettingsSubPage.PERSONAL) }
                )
            }
        }

        val assistantRows = listOf(
            Triple(SettingsSubPage.ASSISTANT, Icons.Rounded.Favorite, "Brsti Ai" to "Character, avatar aur smart look"),
            Triple(SettingsSubPage.VOICE_ENGINE, Icons.Rounded.GraphicEq, "Voice engine" to "Awaz aur bolne ka andaaz"),
            Triple(SettingsSubPage.SECRET_SETTINGS, Icons.Rounded.Lock, "Secret settings" to "Companion style aur tone"),
            Triple(SettingsSubPage.SKILLS, Icons.Rounded.AutoAwesome, "Skills" to "Smart hub, timers aur routines"),
            Triple(SettingsSubPage.SUB_AGENTS, Icons.Rounded.SmartToy, "Sub-agents" to "Website / coding agents")
        ).filter { matches(it.third.first, it.third.second) }

        if (assistantRows.isNotEmpty()) {
            SettingsGroupHeader("ASSISTANT")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                assistantRows.forEachIndexed { idx, (page, icon, textPair) ->
                    SettingsRowItem(
                        icon = icon,
                        title = textPair.first,
                        subtitle = textPair.second,
                        onClick = { onNavigate(page) }
                    )
                    if (idx < assistantRows.lastIndex) {
                        HorizontalDivider(color = IndigoOutline.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }

        val commsRows = listOf(
            Triple(SettingsSubPage.EMAIL, Icons.Rounded.Email, "Email" to "Brsti tumhare address se mail bhej sake"),
            Triple(SettingsSubPage.MESSAGES_WHATSAPP, Icons.AutoMirrored.Rounded.Message, "Messages aur WhatsApp" to "Message alerts aur auto-reply settings"),
            Triple(SettingsSubPage.SOCIAL_MEDIA, Icons.Rounded.Share, "Social media" to "Handle, caption ka andaaz aur posts")
        ).filter { matches(it.third.first, it.third.second) }

        if (commsRows.isNotEmpty()) {
            SettingsGroupHeader("KAAM AUR MESSAGES")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                commsRows.forEachIndexed { idx, (page, icon, textPair) ->
                    SettingsRowItem(
                        icon = icon,
                        title = textPair.first,
                        subtitle = textPair.second,
                        onClick = { onNavigate(page) }
                    )
                    if (idx < commsRows.lastIndex) {
                        HorizontalDivider(color = IndigoOutline.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }

        if (matches("Connectors", "GitHub, Notion, Telegram aur bhi")) {
            SettingsGroupHeader("JUDE HUE ACCOUNTS")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                SettingsRowItem(
                    icon = Icons.Rounded.Hub,
                    title = "Connectors",
                    subtitle = "GitHub, Notion, Telegram aur bhi",
                    onClick = { onNavigate(SettingsSubPage.CONNECTORS) }
                )
            }
        }

        if (matches("App Lock & Privacy", "PIN fingerprint awaaz lock")) {
            SettingsGroupHeader("PRIVACY")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                SettingsRowItem(
                    icon = Icons.Rounded.Lock,
                    title = "App Lock & Privacy",
                    subtitle = "Brsti ko 6-digit PIN, fingerprint ya awaaz se lock karo",
                    onClick = { onNavigate(SettingsSubPage.APP_LOCK) }
                )
            }
        }

        if (matches("Backup", "yaadein chats export restore")) {
            SettingsGroupHeader("YAADEIN AUR DATA")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                SettingsRowItem(
                    icon = Icons.Rounded.CloudUpload,
                    title = "Backup",
                    subtitle = "Apni yaadein aur chats export aur restore karo",
                    onClick = { onNavigate(SettingsSubPage.BACKUP) }
                )
            }
        }

        val sysRows = listOf(
            Triple(SettingsSubPage.ADVANCED, Icons.Rounded.Tune, "Advanced" to "Behaviour, safety, permissions"),
            Triple(SettingsSubPage.OPTIONAL, Icons.Rounded.Extension, "Optional" to "Extra integrations — Maps / Places"),
            Triple(SettingsSubPage.BATTERY_SAVER, Icons.Rounded.BatteryChargingFull, "Battery saver" to "Brsti chalte waqt battery kam kharch ho")
        ).filter { matches(it.third.first, it.third.second) }

        if (sysRows.isNotEmpty()) {
            SettingsGroupHeader("SYSTEM")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                sysRows.forEachIndexed { idx, (page, icon, textPair) ->
                    SettingsRowItem(
                        icon = icon,
                        title = textPair.first,
                        subtitle = textPair.second,
                        onClick = { onNavigate(page) }
                    )
                    if (idx < sysRows.lastIndex) {
                        HorizontalDivider(color = IndigoOutline.copy(alpha = 0.65f), modifier = Modifier.padding(vertical = 8.dp))
                    }
                }
            }
        }

        if (matches("Dark Mode", "Light aur Dark Theme switch")) {
            SettingsGroupHeader("APPEARANCE")
            NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrstiSkyBlue.copy(alpha = 0.14f))
                    ) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = "Dark Theme", tint = BrstiRoyalBlue, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dark Theme",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Text(
                            text = if (uiState.securitySnapshot.darkThemeEnabled) "Dark Slate mode active" else "Light Ice-Blue mode active",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    NeuToggleSwitch(
                        checked = uiState.securitySnapshot.darkThemeEnabled,
                        onCheckedChange = onToggleDarkTheme,
                        modifier = Modifier.testTag("settings_dark_theme_switch")
                    )
                }
            }
        }

        Text(
            text = "Brsti Ai v2.0",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                    secretTapCount += 1
                    if (secretTapCount >= 5) {
                        secretTapCount = 0
                        onSecretAdminTap()
                    }
                }
                .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 18.dp)
                .testTag("hidden_admin_tap_target")
        )
    }
}

@Composable
private fun SettingsGroupHeader(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        ),
        color = LocalBrstiPalette.current.textSecondary,
        modifier = Modifier.padding(start = 6.dp)
    )
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalBrstiPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BrstiSkyBlue.copy(alpha = 0.14f))
        ) {
            Icon(icon, contentDescription = title, tint = BrstiRoyalBlue, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textMuted
        )
    }
}

@Composable
private fun PersonalAccountSubScreen(
    uiState: BrstiUiState,
    onSave: (String, String, String) -> Unit
) {
    var name by remember(uiState.settings.ownerName) { mutableStateOf(uiState.settings.ownerName) }
    var geminiKey by remember { mutableStateOf("") }
    var youtubeKey by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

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

    fun pasteGeminiKeyFromClipboard() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val pasted = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (pasted.isNotEmpty()) {
            geminiKey = pasted
            Toast.makeText(context, "Clipboard থেকে Gemini Key পেস্ট হয়েছে!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Clipboard খালি—আগে Key কপি করুন।", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Display Name", style = MaterialTheme.typography.labelMedium, color = TextSlate)
            Spacer(Modifier.height(6.dp))
            NeuPillInput(value = name, onValueChange = { name = it }, placeholder = "Your name")

            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Gemini API Key (${if (uiState.securitySnapshot.hasGeminiApiKey) "Saved: ${uiState.securitySnapshot.geminiApiKeyMasked}" else "Not set"})",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (uiState.securitySnapshot.hasGeminiApiKey) TextSlate else CrimsonError,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(BrstiRoyalBlue.copy(alpha = 0.12f))
                        .clickable(onClick = ::pasteGeminiKeyFromClipboard)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("settings_paste_gemini_key_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = "Paste Gemini API Key",
                        tint = BrstiRoyalBlue,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Paste",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrstiRoyalBlue
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            NeuPillInput(
                value = geminiKey,
                onValueChange = { geminiKey = it },
                placeholder = "Paste AIza... Gemini key",
                modifier = Modifier.testTag("settings_gemini_key_input")
            )

            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(46.dp)
                    .neuRaised(cornerRadius = 22.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                    .clickable(onClick = ::openGoogleAiStudioKeyPage)
                    .padding(horizontal = 14.dp)
                    .testTag("settings_get_gemini_key_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Get Gemini API Key",
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Get Gemini API Key (Google AI Studio)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = BrstiRoyalBlue
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "YouTube API Key (${if (uiState.securitySnapshot.hasYoutubeApiKey) "Saved" else "Optional"})",
                style = MaterialTheme.typography.labelMedium,
                color = TextSlate
            )
            Spacer(Modifier.height(6.dp))
            NeuPillInput(
                value = youtubeKey,
                onValueChange = { youtubeKey = it },
                placeholder = "Optional YouTube Data API key"
            )

            if (!testResult.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(testResult.orEmpty(), style = MaterialTheme.typography.bodySmall, color = BrstiRoyalBlue)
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
                        scope.launch {
                            isTesting = true
                            val res = SharedGeminiRuntime.testApiConnection(candidateKey = geminiKey.trim())
                            testResult = res.message
                            isTesting = false
                        }
                    }
            ) {
                if (isTesting) {
                    CircularProgressIndicator(color = BrstiRoyalBlue, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Text("Test Gemini Connection", style = MaterialTheme.typography.labelLarge, color = BrstiRoyalBlue)
                }
            }

            Spacer(Modifier.height(12.dp))
            NeuGradientButton(
                text = "Save Personal Settings",
                onClick = {
                    onSave(name.trim(), geminiKey.trim(), youtubeKey.trim())
                    geminiKey = ""
                    youtubeKey = ""
                    Toast.makeText(context, "Saved securely!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_save_personal_btn")
            )
        }
    }
}

@Composable
private fun AssistantConfigSubScreen(
    uiState: BrstiUiState,
    onOpenAppearanceStudio: () -> Unit,
    onOpenSmartHub: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    val palette = LocalBrstiPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Brsti Ai Character & Outfit",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = uiState.settings.characterStyleSummary.ifBlank { "3D Bengali three-piece companion avatar active." },
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Spacer(Modifier.height(14.dp))
            NeuGradientButton(
                text = "Look & Outfit Studio Kholo",
                onClick = onOpenAppearanceStudio,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .height(48.dp)
                    .neuRaised(cornerRadius = 22.dp, elevation = 5.dp)
                    .clickable(onClick = onOpenSmartHub)
            ) {
                Text("Smart Hub Tools Kholo", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
            }
            HorizontalDivider(color = palette.outline.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dark Mode Theme", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                    Text("Neumorphic Dark Slate appearance", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                NeuToggleSwitch(
                    checked = uiState.securitySnapshot.darkThemeEnabled,
                    onCheckedChange = onToggleDarkTheme
                )
            }
        }
    }
}

@Composable
private fun VoiceEngineSubScreen(
    uiState: BrstiUiState,
    onSelectPreset: (String) -> Unit,
    onToggleReadAloud: (Boolean) -> Unit
) {
    val presets = listOf(
        "POOJA" to "Pooja • Sweet Anime Companion",
        "LEDA" to "Leda • Natural Soft Female Voice"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Cute Girl Voice (Female Only)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(4.dp))
            Text("Only sweet & expressive female voices are active across Brsti Ai.", style = MaterialTheme.typography.bodySmall, color = TextSlate)
            Spacer(Modifier.height(10.dp))
            presets.forEach { (key, title) ->
                val selected = uiState.settings.voiceProfilePreset == key
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) BrstiRoyalBlue.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSelectPreset(key) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                        color = if (selected) BrstiRoyalBlue else TextNavy,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) Text("Active", style = MaterialTheme.typography.labelSmall, color = BrstiRoyalBlue)
                }
            }
            HorizontalDivider(color = IndigoOutline, modifier = Modifier.padding(vertical = 10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Read Chat Replies Aloud", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Text("Chat me jawab bol ke sunaye", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                }
                NeuToggleSwitch(checked = uiState.settings.readChatRepliesAloud, onCheckedChange = onToggleReadAloud)
            }
        }
    }
}

@Composable
private fun SecretMoodSubScreen(
    currentMood: String,
    onSelectMood: (String) -> Unit
) {
    val options = listOf(
        "Sweet & Caring",
        "Playful Best Friend",
        "Calm & Supportive",
        "Study & Productivity Coach"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Companion Style Preset", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(4.dp))
            Text("Brsti ki baatcheet ka andaaz select koro:", style = MaterialTheme.typography.bodySmall, color = TextSlate)
            Spacer(Modifier.height(10.dp))
            options.forEach { mode ->
                val selected = currentMood == mode
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) BrstiRoyalBlue.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable { onSelectMood(mode) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = mode,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                        color = if (selected) BrstiRoyalBlue else TextNavy,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) Text("Selected", style = MaterialTheme.typography.labelSmall, color = BrstiRoyalBlue)
                }
            }
        }
    }
}

@Composable
private fun AppLockPrivacySubScreen(
    uiState: BrstiUiState,
    onSaveSixDigitPin: (String) -> Boolean,
    onTogglePinLock: (Boolean) -> Unit,
    onClearPinLock: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleVoiceLock: (Boolean) -> Unit
) {
    var pinDraft by remember { mutableStateOf("") }
    var confirmPinDraft by remember { mutableStateOf("") }
    var pinFeedback by remember { mutableStateOf<String?>(null) }
    val sec = uiState.securitySnapshot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "6-Digit Security Code",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = TextNavy
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (sec.hasPinConfigured) "PIN configured • App open hone par 6-digit code mangega" else "6-digit security PIN set koro",
                style = MaterialTheme.typography.bodySmall,
                color = TextSlate
            )
            Spacer(Modifier.height(10.dp))

            if (sec.hasPinConfigured) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Require 6-Digit PIN on Launch", style = MaterialTheme.typography.titleSmall, color = TextNavy, modifier = Modifier.weight(1f))
                    NeuToggleSwitch(
                        checked = sec.pinLockEnabled,
                        onCheckedChange = onTogglePinLock,
                        modifier = Modifier.testTag("app_lock_pin_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
            }

            NeuPillInput(
                value = pinDraft,
                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) pinDraft = it },
                placeholder = "Naya 6-digit PIN (e.g., 123456)"
            )
            Spacer(Modifier.height(8.dp))
            NeuPillInput(
                value = confirmPinDraft,
                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) confirmPinDraft = it },
                placeholder = "Confirm 6-digit PIN"
            )
            if (!pinFeedback.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = pinFeedback.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (pinFeedback!!.contains("saved", ignoreCase = true)) EmeraldStatus else CrimsonError
                )
            }
            Spacer(Modifier.height(12.dp))
            NeuGradientButton(
                text = if (sec.hasPinConfigured) "Update 6-Digit PIN" else "Save 6-Digit PIN",
                onClick = {
                    if (pinDraft.length != 6) {
                        pinFeedback = "Pure 6 digits daalo."
                    } else if (pinDraft != confirmPinDraft) {
                        pinFeedback = "Dono PIN match nahi kar rahe."
                    } else if (onSaveSixDigitPin(pinDraft)) {
                        pinDraft = ""
                        confirmPinDraft = ""
                        pinFeedback = "6-Digit PIN saved & enabled!"
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_lock_save_pin_btn")
            )
            if (sec.hasPinConfigured) {
                Spacer(Modifier.height(10.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(46.dp)
                        .neuRaised(cornerRadius = 22.dp, elevation = 4.dp)
                        .clickable {
                            onClearPinLock()
                            pinFeedback = "PIN removed."
                        }
                ) {
                    Text("Remove PIN Lock", style = MaterialTheme.typography.labelLarge, color = CrimsonError)
                }
            }
        }

        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fingerprint Unlock", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Text("Quick device unlock preference", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                }
                NeuToggleSwitch(checked = sec.biometricLockEnabled, onCheckedChange = onToggleBiometricLock)
            }
            HorizontalDivider(color = IndigoOutline, modifier = Modifier.padding(vertical = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Owner Voice Lock", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Text("Sirf tumhari awaaz se commands chale", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                }
                NeuToggleSwitch(checked = sec.voiceLockEnabled, onCheckedChange = onToggleVoiceLock)
            }
        }
    }
}

@Composable
private fun WorkCommsSubScreen(
    uiState: BrstiUiState,
    focusSection: SettingsSubPage,
    onSave: (String, Boolean, Boolean, String, String) -> Unit
) {
    val sec = uiState.securitySnapshot
    var email by remember(sec.workEmailAddress) { mutableStateOf(sec.workEmailAddress) }
    var waAnnounce by remember(sec.whatsappAnnounceEnabled) { mutableStateOf(sec.whatsappAnnounceEnabled) }
    var waAutoReply by remember(sec.whatsappAutoReplyEnabled) { mutableStateOf(sec.whatsappAutoReplyEnabled) }
    var socialHandle by remember(sec.socialHandle) { mutableStateOf(sec.socialHandle) }
    var socialTone by remember(sec.socialTone) { mutableStateOf(sec.socialTone) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text(focusSection.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(10.dp))
            Text("Default Email Address", style = MaterialTheme.typography.labelMedium, color = TextSlate)
            Spacer(Modifier.height(6.dp))
            NeuPillInput(value = email, onValueChange = { email = it }, placeholder = "you@example.com")

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Announce New Messages", style = MaterialTheme.typography.bodyMedium, color = TextNavy, modifier = Modifier.weight(1f))
                NeuToggleSwitch(checked = waAnnounce, onCheckedChange = { waAnnounce = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("WhatsApp Smart Drafts", style = MaterialTheme.typography.bodyMedium, color = TextNavy, modifier = Modifier.weight(1f))
                NeuToggleSwitch(checked = waAutoReply, onCheckedChange = { waAutoReply = it })
            }

            Spacer(Modifier.height(12.dp))
            Text("Social Handle & Caption Style", style = MaterialTheme.typography.labelMedium, color = TextSlate)
            Spacer(Modifier.height(6.dp))
            NeuPillInput(value = socialHandle, onValueChange = { socialHandle = it }, placeholder = "@username")
            Spacer(Modifier.height(8.dp))
            NeuPillInput(value = socialTone, onValueChange = { socialTone = it }, placeholder = "Friendly & Creative")

            Spacer(Modifier.height(14.dp))
            NeuGradientButton(
                text = "Save Settings",
                onClick = {
                    onSave(email, waAnnounce, waAutoReply, socialHandle, socialTone)
                    Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ConnectorsSubScreen(
    connected: Set<String>,
    onToggle: (String) -> Unit
) {
    val items = listOf("GitHub", "Notion", "Telegram", "Google Calendar", "Spotify")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Connected Services", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(8.dp))
            items.forEachIndexed { idx, name ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = TextNavy, modifier = Modifier.weight(1f))
                    NeuToggleSwitch(checked = connected.contains(name), onCheckedChange = { onToggle(name) })
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(color = IndigoOutline, modifier = Modifier.padding(vertical = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun BackupDataSubScreen(
    memoryCount: Int,
    chatCount: Int,
    rulesCount: Int,
    onExportBackup: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Apni Yaadein aur Chats", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Memories: $memoryCount • Chat messages: $chatCount • Custom rules: $rulesCount",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSlate
            )
            Spacer(Modifier.height(14.dp))
            NeuGradientButton(
                text = "Export Backup JSON",
                onClick = onExportBackup,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AdvancedOptionsSubScreen(
    uiState: BrstiUiState,
    onSaveSystemOptions: (Boolean, Boolean, String) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenControlCenter: () -> Unit
) {
    val sec = uiState.securitySnapshot
    var backendUrl by remember(sec.backendBaseUrl) { mutableStateOf(sec.backendBaseUrl) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text("Backend & Subscription Server URL", style = MaterialTheme.typography.labelMedium, color = TextSlate)
            Spacer(Modifier.height(6.dp))
            NeuPillInput(value = backendUrl, onValueChange = { backendUrl = it }, placeholder = "https://...")
            Spacer(Modifier.height(12.dp))
            NeuGradientButton(
                text = "Save Server URL",
                onClick = {
                    onSaveSystemOptions(sec.optionalMapsEnabled, sec.batterySaverAiEnabled, backendUrl)
                    Toast.makeText(context, "Updated!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            SettingsRowItem(
                icon = Icons.Rounded.Lock,
                title = "All App Permissions",
                subtitle = "Mic, Camera, Notification & Overlay status",
                onClick = onOpenPermissions
            )
            HorizontalDivider(color = IndigoOutline, modifier = Modifier.padding(vertical = 8.dp))
            SettingsRowItem(
                icon = Icons.Rounded.Tune,
                title = "Mobile Control Center",
                subtitle = "Quick toggles & system hardware controls",
                onClick = onOpenControlCenter
            )
        }
    }
}

@Composable
private fun OptionalIntegrationsSubScreen(
    uiState: BrstiUiState,
    onSaveSystemOptions: (Boolean, Boolean, String) -> Unit
) {
    val sec = uiState.securitySnapshot
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Maps & Places Navigation", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Text("Bol kar rasta ya nearby jagah kholne ke liye", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                }
                NeuToggleSwitch(
                    checked = sec.optionalMapsEnabled,
                    onCheckedChange = { onSaveSystemOptions(it, sec.batterySaverAiEnabled, sec.backendBaseUrl) }
                )
            }
        }
    }
}

@Composable
private fun BatterySaverSubScreen(
    uiState: BrstiUiState,
    onSaveSystemOptions: (Boolean, Boolean, String) -> Unit
) {
    val context = LocalContext.current
    val sec = uiState.securitySnapshot
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Low-Power Standby Mode", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Text("Standby me CPU & audio sampling kam rakhega", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                }
                NeuToggleSwitch(
                    checked = sec.batterySaverAiEnabled,
                    onCheckedChange = { onSaveSystemOptions(sec.optionalMapsEnabled, it, sec.backendBaseUrl) }
                )
            }
            Spacer(Modifier.height(14.dp))
            NeuGradientButton(
                text = "Open Android Battery Settings",
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun QuickActionRedirectSubScreen(
    heading: String,
    description: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
            Text(heading, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = TextNavy)
            Spacer(Modifier.height(8.dp))
            Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSlate)
            Spacer(Modifier.height(16.dp))
            NeuGradientButton(text = buttonText, onClick = onClick, modifier = Modifier.fillMaxWidth())
        }
    }
}
