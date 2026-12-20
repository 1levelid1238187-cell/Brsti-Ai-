package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.device.SmartSceneMode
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
import java.util.Locale

@Composable
fun SmartHubScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onActivateScene: (SmartSceneMode) -> Unit,
    onRefreshBriefing: (String) -> Unit,
    onStartTimer: (Int, Int, String) -> Unit,
    onPauseResumeTimer: () -> Unit,
    onResetTimer: () -> Unit,
    onAddSmartNote: (String, String, String) -> Unit,
    onToggleNoteChecked: (Long, Boolean) -> Unit,
    onToggleNotePinned: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onClearCheckedNotes: () -> Unit,
    onRefreshDeviceHealth: () -> Unit,
    onRunConversion: (String, String, String) -> Unit,
    onDismissSmartStatus: () -> Unit
) {
    var cityInput by remember { mutableStateOf("Dhaka") }
    var customTimerMinutes by remember { mutableStateOf("10") }
    var customTimerLabel by remember { mutableStateOf("পড়া ও ফোকাস") }

    var noteFilter by remember { mutableStateOf("ALL") }
    var newNoteCategory by remember { mutableStateOf("SHOPPING") }
    var newNoteTitle by remember { mutableStateOf("") }
    var newNoteDetail by remember { mutableStateOf("") }

    var convertAmount by remember { mutableStateOf("100") }
    var convertFrom by remember { mutableStateOf("USD") }
    var convertTo by remember { mutableStateOf("BDT") }

    Scaffold(
        containerColor = ObsidianDeep,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianDeep, Color(0xFF0E0B2A), Color(0xFF070C20), ObsidianDeep)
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
                    .padding(horizontal = 16.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("smart_hub_back_button")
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
                            text = "বৃষ্টির স্মার্ট সিস্টেম",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "রুটিন • টাইমার • নোট • হেলথ • কনভার্টার",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NeonMagenta,
                        modifier = Modifier.size(24.dp)
                    )
                }

                // Action Status Banner
                AnimatedVisibility(visible = !uiState.smartActionMessage.isNullOrBlank()) {
                    Surface(
                        color = NeonCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = uiState.smartActionMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissSmartStatus, modifier = Modifier.size(28.dp)) {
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
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp)
                ) {
                    // 1. Morning Briefing & Smart Scene Modes
                    HubCard(title = "১. ডেইলি ব্রিফিং ও স্মার্ট মোড", accent = NeonCyan) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = cityInput,
                                onValueChange = { cityInput = it.take(32) },
                                label = { Text("শহর") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { onRefreshBriefing(cityInput) },
                                enabled = !uiState.isLoadingBriefing,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonCyan,
                                    contentColor = ObsidianDeep
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("briefing_refresh_button")
                            ) {
                                if (uiState.isLoadingBriefing) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ব্রিফিং")
                                }
                            }
                        }
                        if (!uiState.dailyBriefingText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = ObsidianDeep.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, IndigoOutline)
                            ) {
                                Text(
                                    text = uiState.dailyBriefingText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "এক ট্যাপেই ফোন মোড পরিবর্তন করুন:",
                            style = MaterialTheme.typography.labelMedium,
                            color = LavenderMuted
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            SceneModePill(
                                mode = SmartSceneMode.FOCUS,
                                selected = uiState.activeSceneMode == SmartSceneMode.FOCUS,
                                icon = Icons.Rounded.Timer,
                                onClick = { onActivateScene(SmartSceneMode.FOCUS) }
                            )
                            SceneModePill(
                                mode = SmartSceneMode.NIGHT,
                                selected = uiState.activeSceneMode == SmartSceneMode.NIGHT,
                                icon = Icons.Rounded.NightsStay,
                                onClick = { onActivateScene(SmartSceneMode.NIGHT) }
                            )
                            SceneModePill(
                                mode = SmartSceneMode.OUTDOOR,
                                selected = uiState.activeSceneMode == SmartSceneMode.OUTDOOR,
                                icon = Icons.Rounded.WbSunny,
                                onClick = { onActivateScene(SmartSceneMode.OUTDOOR) }
                            )
                            SceneModePill(
                                mode = SmartSceneMode.DRIVING,
                                selected = uiState.activeSceneMode == SmartSceneMode.DRIVING,
                                icon = Icons.Rounded.DirectionsCar,
                                onClick = { onActivateScene(SmartSceneMode.DRIVING) }
                            )
                            SceneModePill(
                                mode = SmartSceneMode.NORMAL,
                                selected = uiState.activeSceneMode == SmartSceneMode.NORMAL,
                                icon = Icons.Rounded.Refresh,
                                onClick = { onActivateScene(SmartSceneMode.NORMAL) }
                            )
                        }
                    }

                    // 2. Live Countdown Timer
                    HubCard(title = "২. লাইভ ফোকাস ও কুকিং টাইমার", accent = NeonMagenta) {
                        val timer = uiState.smartTimer
                        val progress = if (timer.totalSeconds > 0) {
                            (timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val mm = timer.remainingSeconds / 60
                        val ss = timer.remainingSeconds % 60
                        val timeText = String.format(Locale.US, "%02d:%02d", mm, ss)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(92.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawArc(
                                        color = IndigoOutline.copy(alpha = 0.55f),
                                        startAngle = -90f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                    drawArc(
                                        brush = Brush.sweepGradient(listOf(NeonMagenta, NeonCyan, NeonMagenta)),
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = timeText,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (timer.isFinished) CrimsonError else Color.White
                                    )
                                    Text(
                                        text = if (timer.isFinished) "শেষ!" else if (timer.isRunning) "চলছে" else "রেডি",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (timer.isFinished) CrimsonError else NeonCyan
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = timer.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(3 to "৩মি", 5 to "৫মি", 15 to "১৫মি", 25 to "২৫মি").forEach { (m, txt) ->
                                        Surface(
                                            onClick = { onStartTimer(m, 0, "$m মিনিট টাইমার") },
                                            color = NeonMagenta.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = txt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                                if (timer.totalSeconds > 0) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = onPauseResumeTimer,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (timer.isRunning) "বিরতি" else "চালু", style = MaterialTheme.typography.labelSmall)
                                        }
                                        OutlinedButton(
                                            onClick = onResetTimer,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("রিসেট", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customTimerMinutes,
                                onValueChange = { customTimerMinutes = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("মিনিট") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.width(86.dp)
                            )
                            OutlinedTextField(
                                value = customTimerLabel,
                                onValueChange = { customTimerLabel = it.take(30) },
                                label = { Text("কাজের নাম") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val mins = customTimerMinutes.toIntOrNull() ?: 5
                                    onStartTimer(mins.coerceAtLeast(1), 0, customTimerLabel)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = Color.White),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("timer_start_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "টাইমার শুরু")
                            }
                        }
                    }

                    // 3. Smart Notes, Shopping List & To-Do Tasks
                    HubCard(title = "৩. স্মার্ট নোট, বাজার ও টু-ডু তালিকা", accent = WarmGold) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            listOf("ALL" to "সব", "SHOPPING" to "বাজার", "TASK" to "কাজ", "NOTE" to "নোট").forEach { (key, lbl) ->
                                FilterChip(
                                    selected = noteFilter == key,
                                    onClick = { noteFilter = key },
                                    label = { Text(lbl) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = WarmGold.copy(alpha = 0.25f),
                                        selectedLabelColor = WarmGold
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf("SHOPPING" to "বাজার", "TASK" to "কাজ", "NOTE" to "নোট").forEach { (cat, lbl) ->
                                val active = newNoteCategory == cat
                                Surface(
                                    onClick = { newNoteCategory = cat },
                                    color = if (active) NeonCyan.copy(alpha = 0.22f) else ObsidianDeep.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, if (active) NeonCyan else IndigoOutline)
                                ) {
                                    Text(
                                        text = "+ $lbl",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) NeonCyan else LavenderMuted,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newNoteTitle,
                                onValueChange = { newNoteTitle = it.take(80) },
                                placeholder = { Text("আইটেম বা নোট লিখুন (যেমন: দুধ ২ লিটার)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (newNoteTitle.isNotBlank()) {
                                        onAddSmartNote(newNoteTitle, newNoteDetail, newNoteCategory)
                                        newNoteTitle = ""
                                        newNoteDetail = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = WarmGold, contentColor = ObsidianDeep),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("add_smart_note_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "যোগ করুন")
                            }
                        }

                        val displayedNotes = uiState.smartNotes.filter {
                            noteFilter == "ALL" || it.category.equals(noteFilter, ignoreCase = true)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (displayedNotes.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = LavenderMuted, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "এখনো কোনো নোট বা বাজার তালিকা নেই। মুখে বলুন \"বাজার তালিকায় চাল ডাল যোগ করো\" বা এখানে লিখুন!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                displayedNotes.forEach { item ->
                                    Surface(
                                        color = ObsidianDeep.copy(alpha = 0.72f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (item.isPinned) WarmGold.copy(alpha = 0.65f) else IndigoOutline.copy(alpha = 0.6f)
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onToggleNoteChecked(item.id, !item.isChecked) }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            IconButton(
                                                onClick = { onToggleNoteChecked(item.id, !item.isChecked) },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (item.isChecked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                                    contentDescription = null,
                                                    tint = if (item.isChecked) EmeraldStatus else WarmGold,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else null,
                                                    color = if (item.isChecked) LavenderMuted else Color.White
                                                )
                                                Text(
                                                    text = when (item.category) {
                                                        "SHOPPING" -> "বাজার তালিকা"
                                                        "TASK" -> "টু-ডু কাজ"
                                                        else -> "নোট"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NeonCyan
                                                )
                                            }
                                            IconButton(
                                                onClick = { onToggleNotePinned(item.id, !item.isPinned) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PushPin,
                                                    contentDescription = "পিন",
                                                    tint = if (item.isPinned) WarmGold else LavenderMuted.copy(alpha = 0.55f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteNote(item.id) },
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "মুছুন",
                                                    tint = CrimsonError.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (displayedNotes.any { it.isChecked }) {
                                    OutlinedButton(
                                        onClick = onClearCheckedNotes,
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("সম্পন্ন আইটেম মুছুন", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    // 4. Device Health & Telemetry
                    HubCard(title = "৪. লাইভ ডিভাইস হেলথ ও মেমোরি", accent = EmeraldStatus) {
                        val health = uiState.deviceHealth
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                Text(
                                    text = "${health.deviceName} • ${health.androidVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "নেটওয়ার্ক: ${health.networkLabel} • ব্রাইটনেস: ${health.brightnessPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan
                                )
                            }
                            IconButton(
                                onClick = onRefreshDeviceHealth,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_health_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "রিফ্রেশ", tint = EmeraldStatus)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HealthMetricBar(
                            icon = Icons.Rounded.Memory,
                            label = "RAM ব্যবহার (${health.ramAvailableMb} MB ফ্রি / ${health.ramTotalMb} MB)",
                            percent = health.ramUsedPercent,
                            color = NeonCyan
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HealthMetricBar(
                            icon = Icons.Rounded.Storage,
                            label = "স্টোরেজ (${String.format(Locale.US, "%.1f", health.storageFreeGb)} GB ফ্রি / ${String.format(Locale.US, "%.1f", health.storageTotalGb)} GB)",
                            percent = health.storageUsedPercent,
                            color = NeonViolet
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        HealthMetricBar(
                            icon = Icons.Rounded.BatteryChargingFull,
                            label = "ব্যাটারি ${health.batteryPercent}% • ${String.format(Locale.US, "%.1f", health.batteryTempC)}°C (${health.batteryHealthLabel})",
                            percent = health.batteryPercent,
                            color = if (health.batteryPercent < 20) CrimsonError else EmeraldStatus
                        )
                    }

                    // 5. Currency & Unit / Land Area Converter
                    HubCard(title = "৫. লাইভ কারেন্সি ও জমি/ইউনিট কনভার্টার", accent = ElectricBlue) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            val presets = listOf(
                                Triple("USD", "BDT", "ডলার→টাকা"),
                                Triple("SAR", "BDT", "রিয়াল→টাকা"),
                                Triple("INR", "BDT", "রুপি→টাকা"),
                                Triple("bigha", "katha", "বিঘা→কাঠা"),
                                Triple("katha", "sqft", "কাঠা→বর্গফুট"),
                                Triple("km", "mile", "কিমি→মাইল"),
                                Triple("c", "f", "°C→°F")
                            )
                            presets.forEach { (f, t, lbl) ->
                                Surface(
                                    onClick = {
                                        convertFrom = f
                                        convertTo = t
                                        onRunConversion(convertAmount, f, t)
                                    },
                                    color = ElectricBlue.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = convertAmount,
                                onValueChange = { convertAmount = it.take(12) },
                                label = { Text("পরিমাণ") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = convertFrom,
                                onValueChange = { convertFrom = it.take(18) },
                                label = { Text("থেকে") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = convertTo,
                                onValueChange = { convertTo = it.take(18) },
                                label = { Text("পরিণত") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { onRunConversion(convertAmount, convertFrom, convertTo) },
                            enabled = !uiState.isConverting,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("run_convert_button")
                        ) {
                            if (uiState.isConverting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("কনভার্ট করুন")
                            }
                        }

                        val resText = uiState.converterResultText
                        val errText = uiState.converterErrorText
                        if (!resText.isNullOrBlank() || !errText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = if (errText != null) CrimsonError.copy(alpha = 0.16f) else EmeraldStatus.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (errText != null) CrimsonError else EmeraldStatus),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errText ?: resText.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubCard(
    title: String,
    accent: Color,
    content: @Composable () -> Unit
) {
    Surface(
        color = ObsidianCard.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SceneModePill(
    mode: SmartSceneMode,
    selected: Boolean,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) NeonCyan.copy(alpha = 0.24f) else ObsidianDeep.copy(alpha = 0.72f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, if (selected) NeonCyan else IndigoOutline),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) NeonCyan else LavenderMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = mode.bengaliTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) NeonCyan else Color.White
                )
                Text(
                    text = mode.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = LavenderMuted
                )
            }
        }
    }
}

@Composable
private fun HealthMetricBar(
    icon: ImageVector,
    label: String,
    percent: Int,
    color: Color
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (percent / 100f).coerceIn(0f, 1f) },
            color = color,
            trackColor = IndigoOutline.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}
