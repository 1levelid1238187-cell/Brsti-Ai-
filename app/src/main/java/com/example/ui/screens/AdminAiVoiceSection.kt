package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.ElevenLabsVoiceItem
import com.example.ai.GroqElevenLabsRuntime
import com.example.ai.ProviderConnectionTestResult
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.WarmGold

private val ObsidianDeep = Color(0xFF0A1020)
private val ObsidianCard = Color(0xFF131D36)
private val LavenderMuted = Color(0xFFA8B8D8)
private val IndigoOutline = Color(0xFF2E3E66)

@Composable
fun AdminGroqSettingsCard(
    uiState: BrstiUiState,
    onSaveGroqSettings: (apiKey: String, enabled: Boolean, selectedModel: String) -> Unit,
    onTestGroqConnection: (candidateKey: String) -> Unit
) {
    val access = uiState.accessConfig
    val savedGroqKey = uiState.adminSecrets?.groqApiKey.orEmpty()
    var groqKeyDraft by remember(savedGroqKey) { mutableStateOf(savedGroqKey) }
    var groqEnabledDraft by remember(access.groqEnabled) { mutableStateOf(access.groqEnabled) }
    var selectedGroqModelDraft by remember(access.selectedGroqModel) {
        mutableStateOf(GroqElevenLabsRuntime.normalizeGroqModel(access.selectedGroqModel))
    }
    var showGroqKey by remember { mutableStateOf(false) }

    val groqActive = groqEnabledDraft && (groqKeyDraft.isNotBlank() || access.aiBackendProxyUrl.isNotBlank())

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.3.dp,
            if (groqActive) EmeraldStatus.copy(alpha = 0.78f) else NeonCyan.copy(alpha = 0.55f)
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
                    tint = if (groqActive) EmeraldStatus else NeonCyan
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "১. Groq AI API সেটিংস",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (groqActive) EmeraldStatus else NeonCyan,
                    modifier = Modifier.weight(1f)
                )
                StatusPillBadge(
                    label = if (groqActive) "চালু" else "বন্ধ",
                    accent = if (groqActive) EmeraldStatus else WarmGold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Groq API Key শুধু নিরাপদ এডমিন Secret স্টোরেজ ও Backend Secret Manager-এ থাকে; সাধারণ ইউজারের ফোনে কখনোই Key পাঠানো হয় না।",
                style = MaterialTheme.typography.bodySmall,
                color = LavenderMuted
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = groqKeyDraft,
                onValueChange = { groqKeyDraft = it.trim().take(240) },
                label = { Text("Groq API Key (gsk_...)") },
                placeholder = { Text("gsk_...") },
                singleLine = true,
                visualTransformation = if (showGroqKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGroqKey = !showGroqKey }) {
                        Icon(
                            imageVector = if (showGroqKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showGroqKey) "Groq Key লুকান" else "Groq Key দেখুন",
                            tint = NeonCyan
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_groq_api_key_input")
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "সব ফোনে Groq AI চালু করুন",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "ভয়েস Whisper STT, দ্রুত বাংলা চ্যাট ও টুলস চালাবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted
                    )
                }
                Switch(
                    checked = groqEnabledDraft,
                    onCheckedChange = { groqEnabledDraft = it },
                    modifier = Modifier.testTag("admin_groq_enabled_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Groq মডেল নির্বাচন:",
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
                GroqElevenLabsRuntime.SUPPORTED_GROQ_MODELS.forEach { modelId ->
                    FilterChip(
                        selected = selectedGroqModelDraft == modelId,
                        onClick = { selectedGroqModelDraft = modelId },
                        label = { Text(modelId, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                            selectedLabelColor = NeonCyan
                        ),
                        modifier = Modifier.testTag("admin_groq_model_chip_$modelId")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onTestGroqConnection(groqKeyDraft) },
                    enabled = !uiState.isTestingGroq && (groqKeyDraft.isNotBlank() || access.aiBackendProxyUrl.isNotBlank()),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_test_groq_button")
                ) {
                    if (uiState.isTestingGroq) {
                        CircularProgressIndicator(color = NeonCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("টেস্ট হচ্ছে…")
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("টেস্ট", color = NeonCyan, maxLines = 1)
                    }
                }

                Button(
                    onClick = { onSaveGroqSettings(groqKeyDraft, groqEnabledDraft, selectedGroqModelDraft) },
                    enabled = !uiState.isSavingGroqSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (groqEnabledDraft) EmeraldStatus else NeonCyan,
                        contentColor = ObsidianDeep
                    ),
                    modifier = Modifier
                        .weight(1.35f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_save_groq_button")
                ) {
                    if (uiState.isSavingGroqSettings) {
                        CircularProgressIndicator(color = ObsidianDeep, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("সেভ হচ্ছে…")
                    } else {
                        Text("Groq সেভ করুন", maxLines = 1)
                    }
                }
            }

            ConnectionTestResultBanner(
                result = uiState.groqTestResult,
                testTag = "admin_groq_test_result"
            )

            if (!uiState.groqStatusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiState.groqStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.groqStatusMessage.contains("সমস্যা") || uiState.groqStatusMessage.contains("বসান")) {
                        CrimsonError
                    } else {
                        EmeraldStatus
                    }
                )
            }
        }
    }
}

@Composable
fun AdminElevenLabsVoiceCard(
    uiState: BrstiUiState,
    onSaveElevenLabsSettings: (apiKey: String, enabled: Boolean) -> Unit,
    onTestElevenLabsConnection: (candidateKey: String) -> Unit,
    onLoadVoices: (candidateKey: String) -> Unit,
    onPreviewVoice: (voice: ElevenLabsVoiceItem, candidateKey: String) -> Unit,
    onStopVoicePreview: () -> Unit,
    onSelectGlobalVoice: (voice: ElevenLabsVoiceItem, languageCode: String) -> Unit,
    onSaveProxyUrl: (url: String) -> Unit
) {
    val context = LocalContext.current
    val access = uiState.accessConfig
    val savedElevenKey = uiState.adminSecrets?.elevenLabsApiKey.orEmpty()
    var elevenKeyDraft by remember(savedElevenKey) { mutableStateOf(savedElevenKey) }
    var elevenEnabledDraft by remember(access.elevenLabsEnabled) { mutableStateOf(access.elevenLabsEnabled) }
    var selectedLangDraft by remember(access.selectedVoiceLanguage) {
        mutableStateOf(access.selectedVoiceLanguage.ifBlank { "bn" })
    }
    var proxyUrlDraft by remember(access.aiBackendProxyUrl) { mutableStateOf(access.aiBackendProxyUrl) }
    var showElevenKey by remember { mutableStateOf(false) }
    var copiedAppCheck by remember { mutableStateOf(false) }

    val elevenActive = elevenEnabledDraft && (elevenKeyDraft.isNotBlank() || access.aiBackendProxyUrl.isNotBlank())

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            1.3.dp,
            if (elevenActive) NeonMagenta.copy(alpha = 0.78f) else NeonViolet.copy(alpha = 0.6f)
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
                    imageVector = Icons.Rounded.RecordVoiceOver,
                    contentDescription = null,
                    tint = if (elevenActive) NeonMagenta else NeonViolet
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "২. ElevenLabs কণ্ঠ ও ভয়েস সিলেকশন",
                    style = MaterialTheme.typography.titleLarge,
                    color = if (elevenActive) NeonMagenta else NeonViolet,
                    modifier = Modifier.weight(1f)
                )
                StatusPillBadge(
                    label = if (elevenActive) "চালু" else "বন্ধ",
                    accent = if (elevenActive) EmeraldStatus else WarmGold
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "এখান থেকে ElevenLabs Voice প্রিভিউ শুনে যে ভয়েস সিলেক্ট ও সেভ করবেন, সব ইউজারের ফোনে সাথে সাথে সেই একই ভয়েস চলবে। সাধারণ ইউজাররা ভয়েস বদলাতে বা API Key দেখতে পারবে না।",
                style = MaterialTheme.typography.bodySmall,
                color = LavenderMuted
            )

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = elevenKeyDraft,
                onValueChange = { elevenKeyDraft = it.trim().take(240) },
                label = { Text("ElevenLabs API Key (sk_...)") },
                placeholder = { Text("sk_...") },
                singleLine = true,
                visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showElevenKey = !showElevenKey }) {
                        Icon(
                            imageVector = if (showElevenKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showElevenKey) "ElevenLabs Key লুকান" else "ElevenLabs Key দেখুন",
                            tint = NeonMagenta
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_elevenlabs_api_key_input")
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("সব ফোনে ElevenLabs ভয়েস চালু করুন", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("রিয়েল-টাইম বাংলা ও বহুমাত্রিক প্রাকৃতিক কণ্ঠ।", style = MaterialTheme.typography.labelSmall, color = LavenderMuted)
                }
                Switch(
                    checked = elevenEnabledDraft,
                    onCheckedChange = { elevenEnabledDraft = it },
                    modifier = Modifier.testTag("admin_elevenlabs_enabled_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = { onTestElevenLabsConnection(elevenKeyDraft) },
                    enabled = !uiState.isTestingElevenLabs && (elevenKeyDraft.isNotBlank() || access.aiBackendProxyUrl.isNotBlank()),
                    border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_test_elevenlabs_button")
                ) {
                    if (uiState.isTestingElevenLabs) {
                        CircularProgressIndicator(color = NeonMagenta, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("টেস্ট হচ্ছে…")
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = NeonMagenta, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("টেস্ট", color = NeonMagenta, maxLines = 1)
                    }
                }

                Button(
                    onClick = { onSaveElevenLabsSettings(elevenKeyDraft, elevenEnabledDraft) },
                    enabled = !uiState.isSavingElevenLabsSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1.35f)
                        .minimumInteractiveComponentSize()
                        .testTag("admin_save_elevenlabs_button")
                ) {
                    if (uiState.isSavingElevenLabsSettings) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("সেভ হচ্ছে…")
                    } else {
                        Text("ElevenLabs সেভ", maxLines = 1)
                    }
                }
            }

            ConnectionTestResultBanner(
                result = uiState.elevenLabsTestResult,
                testTag = "admin_elevenlabs_test_result"
            )

            if (!uiState.elevenLabsStatusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.elevenLabsStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.elevenLabsStatusMessage.contains("সমস্যা") || uiState.elevenLabsStatusMessage.contains("বসান")) {
                        CrimsonError
                    } else {
                        EmeraldStatus
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Active Global Voice Banner
            Surface(
                color = ObsidianDeep.copy(alpha = 0.72f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = EmeraldStatus, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (access.selectedElevenLabsVoiceId.isNotBlank()) {
                                "সব ফোনে সক্রিয় ভয়েস: ${access.selectedElevenLabsVoiceName.ifBlank { access.selectedElevenLabsVoiceId }}"
                            } else {
                                "এখনও গ্লোবাল ElevenLabs ভয়েস নির্বাচন করা হয়নি"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (access.selectedElevenLabsVoiceId.isNotBlank()) EmeraldStatus else WarmGold
                        )
                        if (access.selectedElevenLabsVoiceId.isNotBlank()) {
                            Text(
                                text = "ID: ${access.selectedElevenLabsVoiceId} | ভাষা: ${access.selectedVoiceLanguage}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LavenderMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("ভয়েসের ভাষা:", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                GroqElevenLabsRuntime.SUPPORTED_VOICE_LANGUAGES.forEach { (code, label) ->
                    FilterChip(
                        selected = selectedLangDraft == code,
                        onClick = { selectedLangDraft = code },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonMagenta.copy(alpha = 0.25f),
                            selectedLabelColor = NeonCyan
                        ),
                        modifier = Modifier.testTag("admin_voice_lang_$code")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onLoadVoices(elevenKeyDraft) },
                enabled = !uiState.isLoadingElevenLabsVoices && (elevenKeyDraft.isNotBlank() || access.aiBackendProxyUrl.isNotBlank()),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_load_voices_button")
            ) {
                if (uiState.isLoadingElevenLabsVoices) {
                    CircularProgressIndicator(color = NeonCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voice Library লোড হচ্ছে…")
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ElevenLabs Voice Library লোড করুন (${uiState.elevenLabsVoices.size})", color = NeonCyan)
                }
            }

            if (!uiState.elevenLabsVoicesError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(uiState.elevenLabsVoicesError, style = MaterialTheme.typography.bodySmall, color = CrimsonError)
            }

            if (!uiState.voiceSelectionStatusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = uiState.voiceSelectionStatusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.voiceSelectionStatusMessage.contains("সমস্যা")) CrimsonError else EmeraldStatus
                )
            }

            if (uiState.elevenLabsVoices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.elevenLabsVoices.take(25).forEach { voice ->
                        val isSelected = access.selectedElevenLabsVoiceId == voice.voiceId
                        val isPreviewing = uiState.previewingElevenLabsVoiceId == voice.voiceId
                        Surface(
                            color = ObsidianDeep.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) EmeraldStatus else IndigoOutline.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_voice_row_${voice.voiceId}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) EmeraldStatus else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = listOf(voice.gender, voice.accent, voice.category)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LavenderMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        if (isPreviewing) {
                                            onStopVoicePreview()
                                        } else {
                                            onPreviewVoice(voice, elevenKeyDraft)
                                        }
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_preview_voice_${voice.voiceId}")
                                ) {
                                    Icon(
                                        imageVector = if (isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPreviewing) "প্রিভিউ থামান" else "ভয়েস প্রিভিউ শুনুন",
                                        tint = if (isPreviewing) NeonMagenta else NeonCyan
                                    )
                                }

                                Button(
                                    onClick = { onSelectGlobalVoice(voice, selectedLangDraft) },
                                    enabled = !uiState.isSavingVoiceSelection,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) EmeraldStatus else NeonViolet,
                                        contentColor = if (isSelected) ObsidianDeep else Color.White
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_select_voice_${voice.voiceId}")
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("সক্রিয়", style = MaterialTheme.typography.labelSmall)
                                    } else {
                                        Text("সিলেক্ট", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            // Secure Cloud Function Proxy URL (Backend Secret Manager) & Firebase App Check Token
            Surface(
                color = ObsidianDeep.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Backend Secret Manager Proxy URL",
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "অন্যান্য ইউজারের ফোনে নিরাপদভাবে AI ও ভয়েস চালাতে আপনার Firebase Cloud Function URL দিন (Key কখনোই APK বা ইউজার ফোনে যাবে না)।",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = proxyUrlDraft,
                            onValueChange = { proxyUrlDraft = it.trim().take(400) },
                            label = { Text("Cloud Function Proxy URL") },
                            placeholder = { Text("https://us-central1-...cloudfunctions.net/nairaAiProxy") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_proxy_url_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onSaveProxyUrl(proxyUrlDraft) },
                            enabled = !uiState.isSavingProxyUrl,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("admin_save_proxy_url_button")
                        ) {
                            Text("সেভ")
                        }
                    }
                    if (!uiState.proxyUrlStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.proxyUrlStatusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.proxyUrlStatusMessage.contains("সমস্যা")) CrimsonError else EmeraldStatus
                        )
                    }

                    val appCheckToken = uiState.localSdkDebugUuid.ifBlank { uiState.savedDebugTokenUuid }
                    if (appCheckToken.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = EmeraldStatus, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Firebase App Check Debug Token: ${appCheckToken.take(18)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = LavenderMuted,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", appCheckToken))
                                    copiedAppCheck = true
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "App Check Token কপি করুন",
                                    tint = if (copiedAppCheck) EmeraldStatus else NeonCyan,
                                    modifier = Modifier.size(16.dp)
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
private fun ConnectionTestResultBanner(
    result: ProviderConnectionTestResult?,
    testTag: String
) {
    if (result == null) return
    Spacer(modifier = Modifier.height(8.dp))
    val resColor = if (result.success) EmeraldStatus else CrimsonError
    Surface(
        color = resColor.copy(alpha = 0.14f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, resColor.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = result.message,
                style = MaterialTheme.typography.labelLarge,
                color = resColor
            )
            if (result.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = result.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun StatusPillBadge(
    label: String,
    accent: Color
) {
    Surface(
        color = accent.copy(alpha = 0.18f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.85f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
