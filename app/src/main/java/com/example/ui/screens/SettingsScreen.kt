package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.permissions.PermissionManager
import com.example.ui.components.AppearanceStudioDialog
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.LavenderMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSecretAdminTap: () -> Unit = {},
    onUpdateOwnerName: (String) -> Unit,
    onUpdateAlwaysOnListening: (Boolean) -> Unit,
    onUpdateWakeWord: (Boolean) -> Unit,
    onUpdateFloatingOverlay: (Boolean) -> Unit,
    onEnrollOwnerVoice: () -> Unit,
    onTestOwnerVoice: () -> Unit,
    onClearOwnerVoice: () -> Unit,
    onUpdateOwnerVoiceVerify: (Boolean) -> Unit,
    onUpdateMemoryConsent: (Boolean) -> Unit,
    onUpdateLiveSubtitles: (Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearMemories: () -> Unit,
    onToggleReminder: (Long, Boolean) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onUploadCharacterFacePhoto: (Uri) -> Unit = {},
    onCustomizeCharacterAppearance: (String) -> Unit = {},
    onResetCharacterAppearance: (Boolean) -> Unit = {},
    onClearAppearanceMessages: () -> Unit = {}
) {
    val context = LocalContext.current
    var ownerDraft by remember(uiState.settings.ownerName) { mutableStateOf(uiState.settings.ownerName) }
    var adminTapCount by remember { mutableStateOf(0) }
    var lastAdminTapMs by remember { mutableStateOf(0L) }
    val voiceProfile = uiState.settings.ownerVoiceProfile

    Scaffold(
        containerColor = ObsidianDeep,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            adminTapCount = if (now - lastAdminTapMs <= 1600L) adminTapCount + 1 else 1
                            lastAdminTapMs = now
                            if (adminTapCount >= 7) {
                                adminTapCount = 0
                                onSecretAdminTap()
                            }
                        }
                    ) {
                        Surface(
                            shape = CircleShape,
                            border = BorderStroke(1.5.dp, NeonCyan),
                            color = Color(0xFF060E13),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_naira_same_face_icon),
                                contentDescription = "Brsti Ai",
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        }
                        Text("Brsti Ai সেটিংস")
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianDeep,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Admin-ONLY Entry Card (STRICTLY hidden from non-admin "USER" accounts)
            if (uiState.isAdmin) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = EmeraldStatus.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.5.dp, EmeraldStatus.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = EmeraldStatus,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "এডমিন প্যানেল (মালিক)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmeraldStatus
                                )
                                Text(
                                    text = "ইউজার তালিকা (${uiState.registeredUsers.size}), ভয়েস লক, টেম্পোরারি কোড ও কল গার্ডিয়ান।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onOpenAdminPanel,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldStatus,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("open_admin_panel_button")
                            ) {
                                Text("খুলুন")
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                SettingsSectionCard(title = "মালিকের নাম ও পরিচিতি") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = ownerDraft,
                            onValueChange = { ownerDraft = it },
                            label = { Text("আপনার নাম") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("owner_name_input")
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { onUpdateOwnerName(ownerDraft) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF06162B)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("সেভ")
                        }
                    }
                }
            }

            // Character is managed strictly by Admin Panel (not editable by regular users)

            // Owner Voice Verify Section
            item {
                SettingsSectionCard(title = "ওনার ভয়েস ভেরিফাই (Owner Voice Verify)") {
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
                                    "মালিকের কণ্ঠস্বর সংরক্ষিত (পিচ ~${voiceProfile.pitchMeanHz.toInt()} Hz)"
                                } else {
                                    "এখনও মালিকের কণ্ঠস্বর সেভ করা হয়নি"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = if (voiceProfile?.isEnrolled == true) EmeraldStatus else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "আপনার ডিভাইস (${uiState.currentUserDisplayName.ifBlank { "Brsti User" }}) অনুযায়ী আলাদা ভয়েস প্রোফাইল সংরক্ষিত থাকে ও স্পুফিং প্রতিরোধ করে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                    }

                    if (!uiState.accessConfig.globalVoiceVerifyEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            color = CrimsonError.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "এডমিন গ্লোবাল ভয়েস ভেরিফিকেশন বর্তমানে বন্ধ রেখেছেন।",
                                style = MaterialTheme.typography.labelMedium,
                                color = CrimsonError,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = ObsidianDeep.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voice_challenge_phrase_card")
                    ) {
                        Text(
                            text = "চ্যালেঞ্জ বাক্য: \"${uiState.voiceChallengePhrase}\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    if (uiState.isRecordingVoiceprint) {
                        Spacer(modifier = Modifier.height(10.dp))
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
                        Surface(
                            color = ObsidianDeep.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.voiceVerifyMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeonCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = onEnrollOwnerVoice,
                            enabled = !uiState.isRecordingVoiceprint,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color(0xFF06162B)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("enroll_owner_voice_button")
                        ) {
                            Text(if (voiceProfile?.isEnrolled == true) "ভয়েস আপডেট" else "ভয়েস সেট করুন")
                        }
                        OutlinedButton(
                            onClick = onTestOwnerVoice,
                            enabled = !uiState.isRecordingVoiceprint && voiceProfile?.isEnrolled == true,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("test_owner_voice_button")
                        ) {
                            Text("ভয়েস টেস্ট")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("শুধু মালিকের ভয়েসে ওয়েক-ওয়ার্ড খুলবে", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "অন থাকলে \"বৃষ্টি\" ডাকের সময় কেবল আপনার কণ্ঠ মিললেই জেগে উঠবে এবং পাশের মানুষের কথা উপেক্ষা করবে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.ownerVoiceVerifyEnabled,
                            enabled = voiceProfile?.isEnrolled == true,
                            onCheckedChange = onUpdateOwnerVoiceVerify,
                            modifier = Modifier.testTag("owner_voice_verify_switch")
                        )
                    }

                    if (voiceProfile?.isEnrolled == true && !uiState.isAdmin) {
                        TextButton(onClick = onClearOwnerVoice) {
                            Text("ভয়েস প্রোফাইল মুছুন")
                        }
                    }
                }
            }

            // 24/7 Hands-Free & Home Screen Launcher Brsti Character
            item {
                SettingsSectionCard(title = "২৪/৭ ভয়েস ও হোমস্ক্রিন লাইভ বৃষ্টি ক্যারেক্টার") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("অ্যাপে ঢুকলেই অটো কথা শুনবে", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "পারমিশন থাকলে কোনো বাটন না চাপলেও বৃষ্টি ২৪/৭ শুনতে থাকবে (মিউট বাটন দিয়ে বন্ধ করা যাবে)।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.alwaysOnListeningEnabled,
                            onCheckedChange = onUpdateAlwaysOnListening,
                            modifier = Modifier.testTag("always_on_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightsStay,
                            contentDescription = null,
                            tint = NeonCyan
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("হোমস্ক্রিন লাঞ্চারের উপর ফুল-বডি বৃষ্টি", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (uiState.permissions.overlayPermissionGranted) {
                                    "রিয়েলিস্টিক বৃষ্টি সব অ্যাপ ও লাঞ্চারের উপরে ভেসে থাকবে ও হাঁটাচলা করবে।"
                                } else {
                                    "চালু করতে 'Display over other apps' পারমিশন দিন।"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.floatingOverlayEnabled && uiState.permissions.overlayPermissionGranted,
                            onCheckedChange = onUpdateFloatingOverlay,
                            modifier = Modifier.testTag("floating_overlay_switch")
                        )
                    }

                    if (!uiState.permissions.overlayPermissionGranted) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(PermissionManager.openOverlayPermissionIntent(context))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("হোমস্ক্রিন ওভারলে পারমিশন দিন")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("\"বৃষ্টি\" ওয়েক-ওয়ার্ড স্ট্যান্ডবাই", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Android-এর Foreground Microphone Service নোটিফিকেশনসহ স্ট্যান্ডবাই চালু রাখে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.wakeWordEnabled,
                            onCheckedChange = onUpdateWakeWord,
                            modifier = Modifier.testTag("wake_word_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("হোমস্ক্রিনে কথা লেখায় দেখান", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "বন্ধ রাখলে বৃষ্টি কথা বলার সময় হোমস্ক্রিনে কোনো লেখা উঠবে না (ডিফল্ট বন্ধ)।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.liveSubtitlesEnabled,
                            onCheckedChange = onUpdateLiveSubtitles
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = ObsidianDeep.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, IndigoOutline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = NeonCyan)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("২৪ ঘন্টা চালানোর জন্য ব্যাটারি সেটিং", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ফোন যেন ব্যাকগ্রাউন্ডে বৃষ্টিকে বন্ধ না করে, সেজন্য Battery Optimization-এ গিয়ে Brsti Ai-কে Unrestricted করে দিন।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(PermissionManager.openBatteryOptimizationSettingsIntent())
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("ব্যাটারি অপটিমাইজেশন খুলুন")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(PermissionManager.openNotificationListenerSettingsIntent())
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (uiState.permissions.notificationListenerEnabled) {
                                "নোটিফিকেশন অ্যাক্সেস চালু আছে"
                            } else {
                                "নোটিফিকেশন পড়ার অনুমতি দিন (ঐচ্ছিক)"
                            }
                        )
                    }
                }
            }

            item {
                SettingsSectionCard(title = "বৃষ্টির স্মৃতি (পছন্দ মনে রাখা)") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("পছন্দ মনে রাখুন", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "আপনার বলা পছন্দগুলো ফোনের ভেতর নিরাপদে সেভ রাখবে।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LavenderMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.memoryConsentGranted,
                            onCheckedChange = onUpdateMemoryConsent
                        )
                    }
                    if (uiState.memories.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        uiState.memories.forEach { mem ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mem.key, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                                    Text(mem.value, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(
                                    onClick = { onDeleteMemory(mem.key) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete memory", tint = LavenderMuted)
                                }
                            }
                        }
                        TextButton(onClick = onClearMemories) {
                            Text("সব মনে রাখা তথ্য মুছুন")
                        }
                    } else {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "এখনও কোনো তথ্য সেভ নেই। বৃষ্টিকে কিছু মনে রাখতে বললেই সেভ হবে!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LavenderMuted
                        )
                    }
                }
            }

            item {
                SettingsSectionCard(title = "রিমাইন্ডার (${uiState.reminders.size})") {
                    if (uiState.reminders.isEmpty()) {
                        Text(
                            text = "কোনো রিমাইন্ডার নেই। বলুন \"বৃষ্টি, আমার জন্য একটা রিমাইন্ডার সেট করো\"।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LavenderMuted
                        )
                    } else {
                        uiState.reminders.forEach { reminder ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                IconButton(
                                    onClick = { onToggleReminder(reminder.id, !reminder.isCompleted) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (reminder.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = "Toggle reminder",
                                        tint = if (reminder.isCompleted) NeonCyan else LavenderMuted
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(reminder.title, style = MaterialTheme.typography.bodyLarge)
                                    Text(reminder.scheduleText, style = MaterialTheme.typography.labelSmall, color = LavenderMuted)
                                }
                                IconButton(
                                    onClick = { onDeleteReminder(reminder.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete reminder", tint = LavenderMuted)
                                }
                            }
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

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = NeonViolet
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
