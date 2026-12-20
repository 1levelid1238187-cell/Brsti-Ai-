package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.RestartAlt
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ai.GeminiImageStudio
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
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppearanceStudioDialog(
    uiState: BrstiUiState,
    onDismiss: () -> Unit,
    onUploadFacePhoto: (Uri) -> Unit,
    onApplyStyle: (String) -> Unit,
    onResetOutfitOnly: () -> Unit,
    onResetAllAppearance: () -> Unit,
    onClearMessages: () -> Unit
) {
    val context = LocalContext.current
    var styleDraft by remember(uiState.settings.characterStyleSummary) {
        mutableStateOf(uiState.settings.characterStyleSummary)
    }

    val facePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadFacePhoto(uri)
        }
    }

    val customFaceUriStr = uiState.settings.customFacePhotoUri
    val customFaceBitmap by produceState<Bitmap?>(initialValue = null, customFaceUriStr) {
        value = if (customFaceUriStr.isNotBlank()) {
            withContext(Dispatchers.IO) {
                GeminiImageStudio.loadScaledBitmap(context, Uri.parse(customFaceUriStr), maxDim = 256)
            }
        } else {
            null
        }
    }

    Dialog(
        onDismissRequest = {
            onClearMessages()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.82f))
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp)
        ) {
            Surface(
                color = ObsidianCard,
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(
                    1.5.dp,
                    Brush.linearGradient(listOf(NeonCyan, NeonMagenta, NeonViolet))
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .testTag("appearance_studio_dialog")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FaceRetouchingNatural,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.cd_appearance_studio),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "আপনার আপলোড মুখ ও রেফারেন্স বডি রেখে শুধু পোশাক ও সাজ বদলান",
                                style = MaterialTheme.typography.labelSmall,
                                color = LavenderMuted
                            )
                        }
                        IconButton(
                            onClick = {
                                onClearMessages()
                                onDismiss()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("appearance_studio_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_close),
                                tint = LavenderMuted
                            )
                        }
                    }

                    // Live 3D Animated Character Preview Stage
                    Surface(
                        color = Color(0xFF0A1124),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.2.dp, IndigoOutline.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(226.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            BrstiAnimeCharacter(
                                mood = uiState.mood,
                                emotionTone = uiState.emotionTone,
                                audioLevel = uiState.assistantAudioLevel,
                                customCharacterUri = uiState.settings.customCharacterImageUri.ifBlank { null },
                                modifier = Modifier
                                    .size(210.dp)
                                    .testTag("appearance_preview_character")
                            )

                            Surface(
                                color = ObsidianDeep.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = if (uiState.settings.customCharacterImageUri.isNotBlank()) {
                                        "কাস্টম 3D লুক সক্রিয়"
                                    } else {
                                        "ডিফল্ট 3D লুক"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            if (uiState.isCustomizingCharacter) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(ObsidianDeep.copy(alpha = 0.68f))
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = NeonCyan)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "মুখ ও বডি ঠিক রেখে সাজ তৈরি হচ্ছে…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Face Identity Upload Row (zero-permission Android Photo Picker)
                    Surface(
                        color = ObsidianDeep.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, NeonMagenta.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                border = BorderStroke(1.5.dp, NeonCyan),
                                color = Color(0xFF0A1124),
                                modifier = Modifier.size(52.dp)
                            ) {
                                val loadedFace = customFaceBitmap
                                if (loadedFace != null) {
                                    Image(
                                        bitmap = loadedFace.asImageBitmap(),
                                        contentDescription = "আপলোড করা মুখের ছবি",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_naira_same_face_icon),
                                        contentDescription = "বৃষ্টির মূল মুখ",
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (customFaceUriStr.isNotBlank()) "কাস্টম মুখের ছবি লক করা আছে" else "মুখের ছবি আপলোড (ঐচ্ছিক)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (customFaceUriStr.isNotBlank()) EmeraldStatus else Color.White
                                )
                                Text(
                                    text = "আপলোড করলে এই মুখটি হুবহু রেখে রেফারেন্স বডিতে বসানো হবে।",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LavenderMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    facePhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !uiState.isCustomizingCharacter,
                                border = BorderStroke(1.dp, NeonCyan),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("appearance_upload_face_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("মুখ দিন", color = NeonCyan, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    // Preset Outfit & Design Chips
                    Text(
                        text = "পোশাক ও ডিজাইনের দ্রুত আইডিয়া",
                        style = MaterialTheme.typography.labelLarge,
                        color = WarmGold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        val presets = listOf(
                            "বাংলাদেশি থ্রি-পিস" to "হালকা পেস্টাল নীল ও ক্রিম রঙের সুন্দর বাংলাদেশি ফ্লোরাল থ্রি-পিস সালোয়ার কামিজ ও ওড়না",
                            "লাল শাড়ি" to "লাল ও সোনালি সুন্দর শাড়ি এবং খোলা ঢেউখেলানো চুল",
                            "গোলাপি ড্রেস" to "হালকা গোলাপি কিউট ড্রেস ও ম্যাচিং হেয়ার বো",
                            "কালো জ্যাকেট" to "কালো ও সোনালি স্টাইলিশ জ্যাকেট এবং সাদা টি-শার্ট",
                            "নীল গাউন" to "আকাশি নীল গাউন ও চুলে ছোট সাদা ফুলের সাজ",
                            "সাদা কুর্তি" to "সাদা ও নীল নকশার সুন্দর কুর্তি এবং সিল্কি খোলা চুল"
                        )
                        presets.forEach { (label, promptText) ->
                            FilterChip(
                                selected = styleDraft.trim() == promptText,
                                onClick = { styleDraft = promptText },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonViolet.copy(alpha = 0.28f),
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    // Custom Design Text Prompt
                    OutlinedTextField(
                        value = styleDraft,
                        onValueChange = { styleDraft = it.take(350) },
                        label = { Text("পোশাক, রঙ বা চুলের সাজ লিখুন") },
                        placeholder = { Text("যেমন: লাল ও সোনালি শাড়ি পরো, খোলা চুল রাখো…") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("appearance_style_input")
                    )

                    // Status & Error Feedback
                    if (!uiState.characterCustomizeStatus.isNullOrBlank()) {
                        Surface(
                            color = EmeraldStatus.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldStatus.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.characterCustomizeStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldStatus,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (!uiState.characterCustomizeError.isNullOrBlank()) {
                        Surface(
                            color = CrimsonError.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.characterCustomizeError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonError,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    // Primary Apply & Reset Actions
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { onApplyStyle(styleDraft) },
                            enabled = !uiState.isCustomizingCharacter &&
                                (styleDraft.isNotBlank() || customFaceUriStr.isNotBlank()),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = ObsidianDeep
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .minimumInteractiveComponentSize()
                                .testTag("appearance_apply_button")
                        ) {
                            if (uiState.isCustomizingCharacter) {
                                CircularProgressIndicator(
                                    color = ObsidianDeep,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("তৈরি হচ্ছে…", maxLines = 1)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("সাজ প্রয়োগ করুন", maxLines = 1)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                styleDraft = ""
                                onResetOutfitOnly()
                            },
                            enabled = !uiState.isCustomizingCharacter,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("appearance_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                tint = LavenderMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("রিসেট", maxLines = 1)
                        }
                    }

                    if (customFaceUriStr.isNotBlank() || uiState.settings.customCharacterImageUri.isNotBlank()) {
                        TextButton(
                            onClick = {
                                styleDraft = ""
                                onResetAllAppearance()
                            },
                            enabled = !uiState.isCustomizingCharacter,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .minimumInteractiveComponentSize()
                                .testTag("appearance_reset_all_button")
                        ) {
                            Text(
                                text = "মূল মুখ ও বাংলাদেশি থ্রি-পিস লুকে ফিরুন",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonMagenta
                            )
                        }
                    }
                }
            }
        }
    }
}
