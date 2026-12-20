package com.example.ui.screens

import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SettingsApplications
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.device.MobileControlManager
import com.example.device.RingerProfile
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.LavenderMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.WarmGold

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MobileControlCenterScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSetBrightness: (Int, Boolean) -> Unit,
    onSetVolume: (Int, Int) -> Unit,
    onSetRingerProfile: (RingerProfile) -> Unit,
    onSetAutoRotate: (Boolean) -> Unit,
    onSetTimeoutSeconds: (Int) -> Unit,
    onToggleFlashlight: () -> Unit,
    onOpenSystemPanel: (String) -> Unit,
    onRunAccessibilityAction: (String) -> Unit,
    onRunAccessibilityScroll: (String) -> Unit,
    onMediaCommand: (String) -> Unit,
    onLaunchQuickApp: (String) -> Unit,
    onOpenVideoEditor: (String) -> Unit,
    onRunVideoEditorAction: (String) -> Unit,
    onOpenWriteSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onDismissStatus: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefresh()
    }

    val cc = uiState.controlCenter
    var brightnessDraft by remember(cc.brightnessPercent) { mutableFloatStateOf(cc.brightnessPercent.toFloat()) }
    var mediaVolDraft by remember(cc.mediaVolumePercent) { mutableFloatStateOf(cc.mediaVolumePercent.toFloat()) }
    var ringVolDraft by remember(cc.ringVolumePercent) { mutableFloatStateOf(cc.ringVolumePercent.toFloat()) }
    var alarmVolDraft by remember(cc.alarmVolumePercent) { mutableFloatStateOf(cc.alarmVolumePercent.toFloat()) }

    Scaffold(
        containerColor = ObsidianDeep,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianDeep, Color(0xFF0A1229), Color(0xFF120A27), ObsidianDeep)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .align(Alignment.Center)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("control_center_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "মোবাইল কন্ট্রোল সেন্টার",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Brsti Ai লাইভ হার্ডওয়্যার ও সিস্টেম রিমোট",
                            style = MaterialTheme.typography.labelSmall,
                            color = LavenderMuted
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("control_center_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "রিফ্রেশ করুন",
                            tint = WarmGold
                        )
                    }
                }

                // Live Feedback Banner
                AnimatedVisibility(visible = !uiState.controlCenterMessage.isNullOrBlank()) {
                    Surface(
                        color = NeonCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = uiState.controlCenterMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissStatus,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = LavenderMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 6.dp, bottom = 16.dp)
                ) {
                    // System Capability Status Bar
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        StatusChipBadge(
                            label = if (cc.wifiConnected) "Wi-Fi সংযুক্ত" else if (cc.mobileDataActive) "মোবাইল ডাটা" else "নেট নেই",
                            active = cc.wifiConnected || cc.mobileDataActive,
                            icon = Icons.Rounded.Wifi,
                            onClick = { onOpenSystemPanel("internet") }
                        )
                        StatusChipBadge(
                            label = if (cc.accessibilityEnabled) "অ্যাক্সেসিবিলিটি চালু" else "অ্যাক্সেসিবিলিটি চালু করুন",
                            active = cc.accessibilityEnabled,
                            icon = Icons.Rounded.AccessibilityNew,
                            onClick = onOpenAccessibilitySettings
                        )
                        StatusChipBadge(
                            label = if (cc.canWriteSettings) "সিস্টেম রাইট চালু" else "সিস্টেম অনুমতি দিন",
                            active = cc.canWriteSettings,
                            icon = Icons.Rounded.SettingsApplications,
                            onClick = onOpenWriteSettings
                        )
                        StatusChipBadge(
                            label = if (cc.dndPolicyAccessGranted) "DND অনুমোদিত" else "সাইলেন্ট অনুমতি দিন",
                            active = cc.dndPolicyAccessGranted,
                            icon = Icons.Rounded.NotificationsOff,
                            onClick = onOpenDndSettings
                        )
                    }

                    // Card 1: Display, Torch, Auto-Rotate, Timeout
                    ControlSectionCard(
                        title = "ডিসপ্লে, আলো ও স্ক্রিন কন্ট্রোল",
                        icon = Icons.Rounded.Brightness6,
                        accent = WarmGold
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "স্ক্রিন ব্রাইটনেস: ${brightnessDraft.toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            FilterChip(
                                selected = cc.autoBrightness,
                                onClick = { onSetBrightness(brightnessDraft.toInt(), !cc.autoBrightness) },
                                label = { Text("অটো আলো") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = WarmGold.copy(alpha = 0.25f),
                                    selectedLabelColor = WarmGold
                                )
                            )
                        }
                        Slider(
                            value = brightnessDraft,
                            onValueChange = { brightnessDraft = it },
                            onValueChangeFinished = { onSetBrightness(brightnessDraft.toInt(), false) },
                            valueRange = 5f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = WarmGold,
                                activeTrackColor = WarmGold,
                                inactiveTrackColor = IndigoOutline
                            ),
                            modifier = Modifier.testTag("control_brightness_slider")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ControlTileButton(
                                title = if (cc.flashlightOn) "টর্চ: চালু" else "টর্চ লাইট",
                                icon = if (cc.flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                accent = if (cc.flashlightOn) WarmGold else LavenderMuted,
                                highlighted = cc.flashlightOn,
                                onClick = onToggleFlashlight,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("control_torch_button")
                            )
                            ControlTileButton(
                                title = if (cc.autoRotateEnabled) "রোটেট: চালু" else "রোটেট: বন্ধ",
                                icon = Icons.Rounded.ScreenRotation,
                                accent = if (cc.autoRotateEnabled) NeonCyan else LavenderMuted,
                                highlighted = cc.autoRotateEnabled,
                                onClick = { onSetAutoRotate(!cc.autoRotateEnabled) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("control_rotate_button")
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "স্ক্রিন টাইমআউট (${MobileControlManager.formatTimeoutLabel(cc.screenTimeoutSeconds)}):",
                                style = MaterialTheme.typography.labelMedium,
                                color = LavenderMuted
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(30 to "৩০সেঃ", 60 to "১মিঃ", 120 to "২মিঃ", 300 to "৫মিঃ").forEach { (secs, label) ->
                                FilterChip(
                                    selected = cc.screenTimeoutSeconds == secs,
                                    onClick = { onSetTimeoutSeconds(secs) },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                        selectedLabelColor = NeonCyan
                                    )
                                )
                            }
                        }
                    }

                    // Card 2: Ringer Profile & Multi-Stream Volume Mixer
                    ControlSectionCard(
                        title = "সাউন্ড প্রোফাইল ও ভলিউম মিক্সার",
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        accent = NeonMagenta
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                Triple(RingerProfile.NORMAL, Icons.Rounded.NotificationsActive, NeonCyan),
                                Triple(RingerProfile.VIBRATE, Icons.Rounded.Vibration, WarmGold),
                                Triple(RingerProfile.SILENT, Icons.Rounded.NotificationsOff, NeonMagenta)
                            ).forEach { (profile, icon, color) ->
                                val selected = cc.ringerProfile == profile
                                ControlTileButton(
                                    title = profile.bengaliLabel,
                                    icon = icon,
                                    accent = if (selected) color else LavenderMuted,
                                    highlighted = selected,
                                    onClick = { onSetRingerProfile(profile) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ringer_profile_${profile.id}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        VolumeSliderRow(
                            label = "মিডিয়া ও মিউজিক",
                            percent = mediaVolDraft,
                            icon = Icons.Rounded.MusicNote,
                            accent = NeonCyan,
                            onValueChange = { mediaVolDraft = it },
                            onValueChangeFinished = {
                                onSetVolume(AudioManager.STREAM_MUSIC, mediaVolDraft.toInt())
                            },
                            testTag = "media_volume_slider"
                        )
                        VolumeSliderRow(
                            label = "কল ও রিংটোন",
                            percent = ringVolDraft,
                            icon = Icons.Rounded.PhoneAndroid,
                            accent = NeonMagenta,
                            onValueChange = { ringVolDraft = it },
                            onValueChangeFinished = {
                                onSetVolume(AudioManager.STREAM_RING, ringVolDraft.toInt())
                            },
                            testTag = "ring_volume_slider"
                        )
                        VolumeSliderRow(
                            label = "অ্যালার্ম",
                            percent = alarmVolDraft,
                            icon = Icons.Rounded.Alarm,
                            accent = WarmGold,
                            onValueChange = { alarmVolDraft = it },
                            onValueChangeFinished = {
                                onSetVolume(AudioManager.STREAM_ALARM, alarmVolDraft.toInt())
                            },
                            testTag = "alarm_volume_slider"
                        )
                    }

                    // Card 3: Hands-Free OS & Accessibility Remote Pad
                    ControlSectionCard(
                        title = "টাচলেস ওএস ও স্ক্রিন রিমোট (Accessibility)",
                        icon = Icons.Rounded.Tune,
                        accent = NeonCyan
                    ) {
                        val remoteActions = listOf(
                            Triple("screenshot", "স্ক্রিনশট", Icons.Rounded.CameraAlt),
                            Triple("lock_screen", "স্ক্রিন লক", Icons.Rounded.Lock),
                            Triple("quick_settings", "কুইক শেড", Icons.Rounded.Tune),
                            Triple("split_screen", "স্প্লিট স্ক্রিন", Icons.Rounded.Splitscreen),
                            Triple("notifications", "নোটিফিকেশন", Icons.Rounded.Notifications),
                            Triple("recents", "রিসেন্ট অ্যাপস", Icons.Rounded.ViewCarousel),
                            Triple("power_dialog", "পাওয়ার মেনু", Icons.Rounded.PowerSettingsNew),
                            Triple("home", "হোম স্ক্রিন", Icons.Rounded.Home)
                        )
                        remoteActions.chunked(2).forEach { pair ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                pair.forEach { (cmd, title, icon) ->
                                    ControlTileButton(
                                        title = title,
                                        icon = icon,
                                        accent = NeonCyan,
                                        highlighted = false,
                                        onClick = { onRunAccessibilityAction(cmd) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("remote_action_$cmd")
                                    )
                                }
                            }
                        }

                        // 4-Way Scroll Pad + Media Transport
                        Text(
                            text = "রিমোট স্ক্রল ও মিডিয়া প্লেব্যাক:",
                            style = MaterialTheme.typography.labelMedium,
                            color = LavenderMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(
                                Triple("up", Icons.Rounded.KeyboardArrowUp, "উপরে স্ক্রল"),
                                Triple("down", Icons.Rounded.KeyboardArrowDown, "নিচে স্ক্রল"),
                                Triple("left", Icons.Rounded.KeyboardArrowLeft, "বামে স্ক্রল"),
                                Triple("right", Icons.Rounded.KeyboardArrowRight, "ডানে স্ক্রল")
                            ).forEach { (dir, icon, cd) ->
                                Surface(
                                    onClick = { onRunAccessibilityScroll(dir) },
                                    color = ObsidianDeep.copy(alpha = 0.8f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, IndigoOutline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("scroll_pad_$dir")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = cd,
                                            tint = NeonCyan
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ControlTileButton(
                                title = "আগেরটি",
                                icon = Icons.Rounded.SkipPrevious,
                                accent = NeonViolet,
                                highlighted = false,
                                onClick = { onMediaCommand("previous") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTileButton(
                                title = "প্লে/পজ",
                                icon = Icons.Rounded.Pause,
                                accent = NeonMagenta,
                                highlighted = true,
                                onClick = { onMediaCommand("play_pause") },
                                modifier = Modifier.weight(1f)
                            )
                            ControlTileButton(
                                title = "পরেরটি",
                                icon = Icons.Rounded.SkipNext,
                                accent = NeonViolet,
                                highlighted = false,
                                onClick = { onMediaCommand("next") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Card 4: Android System Quick Panels
                    ControlSectionCard(
                        title = "সিস্টেম কন্ট্রোল প্যানেল শর্টকাট",
                        icon = Icons.Rounded.SignalCellularAlt,
                        accent = EmeraldStatus
                    ) {
                        val panels = listOf(
                            Triple("internet", "ইন্টারনেট প্যানেল", Icons.Rounded.SignalCellularAlt),
                            Triple("wifi", "ওয়াই-ফাই প্যানেল", Icons.Rounded.Wifi),
                            Triple("volume", "ভলিউম প্যানেল", Icons.AutoMirrored.Rounded.VolumeUp),
                            Triple("bluetooth", "ব্লুটুথ", Icons.Rounded.Bluetooth),
                            Triple("hotspot", "হটস্পট ও নেট", Icons.Rounded.WifiTethering),
                            Triple("battery", "ব্যাটারি সেভার", Icons.Rounded.BatterySaver),
                            Triple("location", "লোকেশন GPS", Icons.Rounded.LocationOn),
                            Triple("display", "ডিসপ্লে সেটিংস", Icons.Rounded.Brightness6)
                        )
                        panels.chunked(2).forEach { pair ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                pair.forEach { (key, title, icon) ->
                                    ControlTileButton(
                                        title = title,
                                        icon = icon,
                                        accent = EmeraldStatus,
                                        highlighted = false,
                                        onClick = { onOpenSystemPanel(key) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("system_panel_$key")
                                    )
                                }
                            }
                        }
                    }

                    // Card 4B: Universal Cross-App Video Editor Automation Studio
                    ControlSectionCard(
                        title = "অটো ভিডিও এডিটর স্টুডিও (যেকোনো এডিটিং অ্যাপ)",
                        icon = Icons.Rounded.MovieCreation,
                        accent = NeonMagenta
                    ) {
                        Text(
                            text = "CapCut, InShot, VN, KineMaster, YouCut বা যেকোনো এডিটিং অ্যাপ খুলে বৃষ্টিকে বললেই সে নিজে স্পেশাল ইফেক্ট, অ্যানিমেশন, কালার ও এক্সপোর্ট করবে:",
                            style = MaterialTheme.typography.bodySmall,
                            color = LavenderMuted
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (uiState.installedVideoEditors.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.installedVideoEditors.forEach { editor ->
                                    FilterChip(
                                        selected = false,
                                        onClick = { onOpenVideoEditor(editor.packageName) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.MovieCreation,
                                                contentDescription = null,
                                                tint = NeonCyan,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text("${editor.label} খোলো") }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        } else {
                            ControlTileButton(
                                title = "ইনস্টল থাকা ভিডিও এডিটর খুঁজুন",
                                icon = Icons.Rounded.MovieCreation,
                                accent = WarmGold,
                                highlighted = false,
                                onClick = { onOpenVideoEditor("") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            )
                        }

                        ControlTileButton(
                            title = "১-ক্লিকে অটো এডিট (ইফেক্ট + অ্যানিমেশন + কালার)",
                            icon = Icons.Rounded.AutoFixHigh,
                            accent = NeonMagenta,
                            highlighted = true,
                            onClick = { onRunVideoEditorAction("auto_full_edit") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .testTag("video_auto_full_edit_btn")
                        )

                        val editMacros = listOf(
                            Triple("add_effect", "স্পেশাল ইফেক্ট (FX)", Icons.Rounded.AutoFixHigh),
                            Triple("add_animation", "ভিডিও অ্যানিমেশন", Icons.Rounded.Animation),
                            Triple("apply_filter_color", "কালার ও ফিল্টার", Icons.Rounded.Palette),
                            Triple("split_clip", "ক্লিপ কাট/স্প্লিট", Icons.Rounded.ContentCut),
                            Triple("inspect_tools", "স্ক্রিন বাটন দেখো", Icons.Rounded.Visibility),
                            Triple("export_video", "ভিডিও এক্সপোর্ট", Icons.Rounded.FileDownload)
                        )
                        editMacros.chunked(2).forEach { pair ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                pair.forEach { (actionKey, title, icon) ->
                                    ControlTileButton(
                                        title = title,
                                        icon = icon,
                                        accent = NeonCyan,
                                        highlighted = false,
                                        onClick = { onRunVideoEditorAction(actionKey) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("video_macro_$actionKey")
                                    )
                                }
                            }
                        }
                    }

                    // Card 5: Real Installed Quick App Launcher
                    if (uiState.quickLauncherApps.isNotEmpty()) {
                        ControlSectionCard(
                            title = "কুইক অ্যাপ লঞ্চার (${uiState.quickLauncherApps.size})",
                            icon = Icons.Rounded.Apps,
                            accent = ElectricBlue
                        ) {
                            uiState.quickLauncherApps.chunked(2).forEach { rowApps ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                ) {
                                    rowApps.forEach { app ->
                                        Surface(
                                            onClick = { onLaunchQuickApp(app.packageName) },
                                            color = ObsidianDeep.copy(alpha = 0.78f),
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.85f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Apps,
                                                    contentDescription = null,
                                                    tint = NeonCyan,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = app.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    if (rowApps.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        color = ObsidianCard.copy(alpha = 0.92f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ControlTileButton(
    title: String,
    icon: ImageVector,
    accent: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (highlighted) accent.copy(alpha = 0.18f) else ObsidianDeep.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (highlighted) 1.4.dp else 1.dp,
            color = if (highlighted) accent.copy(alpha = 0.85f) else IndigoOutline.copy(alpha = 0.85f)
        ),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    percent: Float,
    icon: ImageVector,
    accent: Color,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
            Text(
                text = "${percent.toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = accent
            )
        }
        Slider(
            value = percent,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = IndigoOutline
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun StatusChipBadge(
    label: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val color = if (active) EmeraldStatus else CrimsonError
    Surface(
        onClick = onClick,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.65f)),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1
            )
        }
    }
}
