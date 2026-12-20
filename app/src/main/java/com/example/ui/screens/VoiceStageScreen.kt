package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.GeminiImageStudio
import com.example.ai.SharedGeminiRuntime
import com.example.device.PendingActionConfirmation
import com.example.ui.components.AppearanceStudioDialog
import com.example.ui.components.BrstiAnimeCharacter
import com.example.ui.components.BrstiBottomNavBar
import com.example.ui.components.BrstiBottomTab
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.NeuPillInput
import com.example.ui.components.neuRaised
import com.example.ui.state.AssistantMood
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiHeartPink
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.LocalBrstiPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun VoiceStageScreen(
    uiState: BrstiUiState,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenGeminiKeySettings: () -> Unit = {},
    onOpenToolsHub: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onOpenKidsStudy: () -> Unit = {},
    onTabSelected: (BrstiBottomTab) -> Unit,
    onToggleMic: () -> Unit,
    onSendInlinePrompt: (String, Uri?) -> Unit,
    onDismissInlineReply: () -> Unit,
    onCycleMoodTag: () -> Unit,
    onEnergyTap: () -> Unit,
    onOpenVideoCall: () -> Unit,
    onToggleScreenShare: () -> Unit,
    onSaveCustomFacePhoto: (Uri) -> Unit,
    onCustomizeCharacterAppearance: (String) -> Unit,
    onResetCharacterAppearance: () -> Unit,
    onConfirmPendingAction: () -> Unit,
    onCancelPendingAction: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    var promptDraft by remember { mutableStateOf("") }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }

    // Live clock for Aaj card & greeting
    var currentMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentMillis = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) attachedUri = uri
    }

    val greetingLabel = remember(currentMillis) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val timeText = remember(currentMillis) {
        SimpleDateFormat("HH:mm", Locale.US).format(Date(currentMillis))
    }
    val dateText = remember(currentMillis) {
        SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(currentMillis))
    }

    val sub = uiState.securitySnapshot.subscription
    val remainingSec = sub.remainingSecondsToday
    val remMin = remainingSec / 60
    val remSecPart = remainingSec % 60
    val countdownFormatted = String.format(Locale.US, "%d:%02d", remMin, remSecPart)

    val hasGeminiKey = uiState.securitySnapshot.hasGeminiApiKey ||
        uiState.accessConfig.sharedGeminiKeyEnabled ||
        uiState.isAdmin
    val statusText = when {
        !hasGeminiKey -> "Gemini Key নেই — Settings থেকে Key দিন"
        uiState.mood == AssistantMood.SPEAKING -> "Brsti bol rahi hai..."
        uiState.mood == AssistantMood.THINKING || uiState.mood == AssistantMood.CONNECTING -> "Brsti soch rahi hai..."
        uiState.isMicActive -> "Live • Brsti sun rahi hai"
        uiState.isWakeWordStandby -> "Standby • \"Brsti\" bolo"
        else -> "Mic mute hai — unmute ke liye tap karo"
    }

    BrstiScreenBackground(rainbowActiveBorder = uiState.isMicActive) {
        // Softly integrated 3D Brsti Character behind lower stage matching screenshot
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 150.dp, bottom = 140.dp),
            contentAlignment = Alignment.Center
        ) {
            // Subtle technical ring arcs behind character like screenshot
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.45f)
                drawCircle(
                    color = BrstiRoyalBlue.copy(alpha = 0.08f),
                    radius = size.minDimension * 0.44f,
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = BrstiSkyBlue.copy(alpha = 0.06f),
                    radius = size.minDimension * 0.60f,
                    center = c,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                )
            }

            BrstiAnimeCharacter(
                mood = uiState.mood,
                emotionTone = uiState.emotionTone,
                audioLevel = uiState.assistantAudioLevel.coerceAtLeast(uiState.userAudioLevel),
                customCharacterUri = uiState.settings.customCharacterImageUri.takeIf { it.isNotBlank() },
                lightStageFade = false,
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .height(370.dp)
                    .alpha(1f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            BrstiTopBar(
                title = "Brsti Ai",
                isBack = false,
                onLeftClick = onOpenDrawer,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                // Prominent floating Daily Free Limit / Pro / Pending banner
                val sub = uiState.securitySnapshot.subscription
                val isAdminUser = uiState.isAdmin || sub.isAdminAccount
                val isProActive = !isAdminUser && sub.effectiveIsPro
                val isQuotaExhausted = !isAdminUser && !isProActive && (!sub.freeModeEnabled || sub.remainingSecondsToday <= 0)
                val pendingBkash = sub.pendingBkashRequest?.takeIf { it.status.equals("PENDING", ignoreCase = true) }
                val remainingDays = sub.remainingProDays()

                val bannerBg = when {
                    isAdminUser || isProActive -> Color(0xFFE6F6F0)
                    isQuotaExhausted -> Color(0xFFFFEAEA)
                    else -> Color(0xFFEEF3FF)
                }
                val bannerAccent = when {
                    isAdminUser || isProActive -> EmeraldStatus
                    isQuotaExhausted -> CrimsonError
                    else -> BrstiRoyalBlue
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuRaised(
                            cornerRadius = 22.dp,
                            elevation = 7.dp,
                            backgroundColor = bannerBg
                        )
                        .clickable(enabled = !isAdminUser) { onOpenLicense() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("home_subscription_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(bannerAccent.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = when {
                                    isAdminUser -> Icons.Rounded.Verified
                                    isProActive -> Icons.Rounded.WorkspacePremium
                                    isQuotaExhausted -> Icons.Rounded.Lock
                                    else -> Icons.Rounded.Timer
                                },
                                contentDescription = null,
                                tint = bannerAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isAdminUser -> "Brsti Ai Admin • Unlimited active"
                                    isProActive -> sub.planName.ifBlank { "Brsti Ai PRO" }
                                    isQuotaExhausted -> "ডেইলি ফ্রি লিমিট শেষ!"
                                    else -> "ডেইলি ফ্রি লিমিট"
                                },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp
                                ),
                                color = if (isQuotaExhausted) CrimsonError else Color(0xFF1A2540),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isAdminUser -> "সব ফিচার আনলিমিটেড চালু আছে"
                                    isProActive -> if (remainingDays == null) {
                                        "PRO সক্রিয় • লাইফটাইম"
                                    } else {
                                        "PRO সক্রিয় • $remainingDays দিন বাকি"
                                    }
                                    isQuotaExhausted -> "সাবস্ক্রিপশন কিনলে আনলিমিটেড কথা বলবে"
                                    else -> "প্রতিদিন ${sub.freeDailyMinutes} মিনিট ফ্রি • বাকি ${sub.formatRemainingTime()}"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.5.sp
                                ),
                                color = Color(0xFF475569),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isAdminUser) {
                            Spacer(Modifier.width(8.dp))
                            if (!isProActive) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isQuotaExhausted) "00:00" else sub.formatRemainingTime(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp
                                        ),
                                        color = if (isQuotaExhausted) CrimsonError else BrstiRoyalBlue,
                                        modifier = Modifier.testTag("home_daily_limit_timer")
                                    )
                                    Text(
                                        text = if (isQuotaExhausted) "সাবস্ক্রিপশন নিন" else "Upgrade Pro",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        ),
                                        color = if (isQuotaExhausted) CrimsonError else BrstiRoyalBlue
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(EmeraldStatus.copy(alpha = 0.16f))
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "PRO",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = EmeraldStatus
                                    )
                                }
                            }
                        }
                    }

                    if (!isAdminUser && !isProActive) {
                        Spacer(Modifier.height(7.dp))
                        LinearProgressIndicator(
                            progress = { sub.remainingFraction() },
                            color = if (isQuotaExhausted) CrimsonError else BrstiRoyalBlue,
                            trackColor = bannerAccent.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    if (pendingBkash != null && !isProActive && !isAdminUser) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFFEF3C7))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("home_pending_bkash_banner")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HourglassTop,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "bKash পেমেন্ট যাচাই হচ্ছে (Pending) • TrxID: ${pendingBkash.trxId}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = Color(0xFF92400E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!hasGeminiKey) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .neuRaised(
                                cornerRadius = 18.dp,
                                elevation = 5.dp,
                                backgroundColor = Color(0xFFFFF1F2)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("home_missing_gemini_key_banner")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = CrimsonError,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "কথা বলতে Gemini Key সেট করুন",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF1A2540),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BrstiRoyalBlue.copy(alpha = 0.14f))
                                .clickable(onClick = onOpenGeminiKeySettings)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("home_add_gemini_key_btn")
                        ) {
                            Text(
                                text = "Add Key",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = BrstiRoyalBlue
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Greeting + Floating Energy Pill
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$greetingLabel,\n${uiState.settings.ownerName}",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 27.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .neuRaised(cornerRadius = 22.dp, elevation = 7.dp, backgroundColor = palette.surfaceElevated)
                            .clickable(onClick = onEnergyTap)
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("home_energy_pill")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Energy",
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${uiState.securitySnapshot.energyCount} Energy",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                    }
                }

                // Inline Quick Tools (Kids Study Book, 15 Tools, Browser, Video Call, Screen Share)
                Spacer(Modifier.height(8.dp))
                val kidsLocked = !uiState.isAdmin && sub.isFeatureLocked("kids_study")
                val toolsLocked = !uiState.isAdmin && sub.isFeatureLocked("ai_tools")
                val browserLocked = !uiState.isAdmin && sub.isFeatureLocked("browser")
                val videoLocked = !uiState.isAdmin && sub.isFeatureLocked("video_call")
                val screenShareLocked = !uiState.isAdmin && sub.isFeatureLocked("screen_share")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    CompactStageChip(
                        icon = if (kidsLocked) Icons.Rounded.Lock else Icons.Rounded.MenuBook,
                        label = "ছোটদের বই",
                        locked = kidsLocked,
                        onClick = if (kidsLocked) onOpenLicense else onOpenKidsStudy,
                        testTag = "home_chip_kids_study"
                    )
                    CompactStageChip(
                        icon = if (toolsLocked) Icons.Rounded.Lock else Icons.Rounded.AutoAwesome,
                        label = "15 Tools",
                        locked = toolsLocked,
                        onClick = if (toolsLocked) onOpenLicense else onOpenToolsHub,
                        testTag = "home_chip_tools"
                    )
                    CompactStageChip(
                        icon = if (browserLocked) Icons.Rounded.Lock else Icons.Rounded.Language,
                        label = "Browser",
                        locked = browserLocked,
                        onClick = if (browserLocked) onOpenLicense else onOpenBrowser,
                        testTag = "home_chip_browser"
                    )
                    CompactStageChip(
                        icon = if (videoLocked) Icons.Rounded.Lock else Icons.Rounded.Videocam,
                        label = "Video Call",
                        locked = videoLocked,
                        onClick = if (videoLocked) onOpenLicense else onOpenVideoCall
                    )
                    CompactStageChip(
                        icon = when {
                            screenShareLocked -> Icons.Rounded.Lock
                            uiState.isScreenSharing -> Icons.Rounded.StopScreenShare
                            else -> Icons.Rounded.ScreenShare
                        },
                        label = if (uiState.isScreenSharing) "Stop Share" else "Screen Share",
                        locked = screenShareLocked,
                        onClick = if (screenShareLocked) onOpenLicense else onToggleScreenShare
                    )
                }

                // Inline response card if user asked something on Home
                if (!uiState.inlineReplyText.isNullOrBlank() || uiState.isInlineSending || !uiState.inlineError.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    InlineReplyCard(
                        text = uiState.inlineReplyText,
                        imageUri = uiState.inlineReplyImageUri,
                        isLoading = uiState.isInlineSending,
                        error = uiState.inlineError,
                        onDismiss = onDismissInlineReply
                    )
                }

                // Pending confirmation card
                if (uiState.pendingConfirmation != null) {
                    Spacer(Modifier.height(10.dp))
                    PendingActionCard(
                        pending = uiState.pendingConfirmation,
                        onConfirm = onConfirmPendingAction,
                        onCancel = onCancelPendingAction
                    )
                }

                Spacer(Modifier.weight(1f))

                // Quick action pills matching screenshot: Gaane, Padhai, Journal
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    QuickActionPill(
                        emoji = "🎵",
                        label = "Gaane",
                        onClick = { onSendInlinePrompt("YouTube par ek accha sa gaana chalao", null) },
                        testTag = "home_chip_gaane"
                    )
                    QuickActionPill(
                        emoji = "📖",
                        label = "Padhai",
                        onClick = { onSendInlinePrompt("Aaj padhai me ek interesting topic samjhao", null) },
                        testTag = "home_chip_padhai"
                    )
                    QuickActionPill(
                        emoji = "✏️",
                        label = "Journal",
                        onClick = { onSendInlinePrompt("Mera aaj ka chhota journal note likh do", null) },
                        testTag = "home_chip_journal"
                    )
                }

                Spacer(Modifier.height(12.dp))

                // 3 Bento Cards Row matching screenshot: Mausam, Aaj, Mood
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Mausam card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .neuRaised(cornerRadius = 22.dp, elevation = 8.dp, backgroundColor = palette.surfaceElevated)
                            .clickable { onSendInlinePrompt("Aaj ka mausam kaisa hai?", null) }
                            .padding(12.dp)
                            .testTag("home_bento_mausam")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WbSunny,
                                contentDescription = "Weather",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Mausam",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textSecondary
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = uiState.homeWeatherSummary.substringBefore("•").trim(),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = uiState.homeWeatherSummary.substringAfter("•", "Clear").trim(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Aaj card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .neuRaised(cornerRadius = 22.dp, elevation = 8.dp, backgroundColor = palette.surfaceElevated)
                            .clickable { onSendInlinePrompt("Aaj ke important tasks aur reminders batao", null) }
                            .padding(12.dp)
                            .testTag("home_bento_aaj")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Today",
                                tint = BrstiRoyalBlue,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Aaj",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textSecondary
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary
                        )
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1
                        )
                    }

                    // Mood card with pink heart watermark
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(112.dp)
                            .neuRaised(cornerRadius = 22.dp, elevation = 8.dp, backgroundColor = palette.surfaceElevated)
                            .clickable(onClick = onCycleMoodTag)
                            .padding(12.dp)
                            .testTag("home_bento_mood")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = BrstiHeartPink.copy(alpha = 0.45f),
                            modifier = Modifier
                                .size(54.dp)
                                .align(Alignment.Center)
                                .offset(y = 6.dp)
                        )
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = "Mood",
                                    tint = Color(0xFFEC4899),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Mood",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = palette.textSecondary
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                text = uiState.securitySnapshot.userMoodTag,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = palette.textPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = "Tap to change",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Bottom Input Pill Row matching screenshot
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .neuRaised(cornerRadius = 24.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                            .clickable {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .testTag("home_attach_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AttachFile,
                            contentDescription = "Attach photo",
                            tint = if (attachedUri != null) BrstiRoyalBlue else palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    NeuPillInput(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        placeholder = if (attachedUri != null) "Photo ke baare me poochho..." else "Brsti Ai se kuch bhi poochho...",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_prompt_input")
                    )

                    Spacer(Modifier.width(10.dp))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .neuRaised(cornerRadius = 24.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                            .clickable {
                                val text = promptDraft.trim()
                                if (text.isNotEmpty() || attachedUri != null) {
                                    onSendInlinePrompt(
                                        text.ifBlank { "Ei chobi ta dekho ar bolo" },
                                        attachedUri
                                    )
                                    promptDraft = ""
                                    attachedUri = null
                                }
                            }
                            .testTag("home_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send prompt",
                            tint = BrstiRoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            BrstiBottomNavBar(
                activeTab = BrstiBottomTab.HOME,
                isMicActive = uiState.isMicActive,
                onSelectHome = { onTabSelected(BrstiBottomTab.HOME) },
                onSelectScan = { onTabSelected(BrstiBottomTab.SCAN) },
                onToggleMic = onToggleMic,
                onSelectYaadein = { onTabSelected(BrstiBottomTab.YAADEIN) },
                onSelectChat = { onTabSelected(BrstiBottomTab.CHAT) }
            )
        }
    }

}

@Composable
private fun CompactStageChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    locked: Boolean = false,
    onClick: () -> Unit,
    testTag: String? = null
) {
    val palette = LocalBrstiPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .neuRaised(cornerRadius = 18.dp, elevation = 4.dp, backgroundColor = palette.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (locked) Color(0xFFF59E0B) else BrstiRoyalBlue,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary
        )
    }
}

@Composable
private fun QuickActionPill(
    emoji: String,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val palette = LocalBrstiPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(44.dp)
            .neuRaised(cornerRadius = 22.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .testTag(testTag)
    ) {
        Text(text = emoji, fontSize = 15.sp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary
        )
    }
}

@Composable
private fun InlineReplyCard(
    text: String?,
    imageUri: String?,
    isLoading: Boolean,
    error: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    val bmp by produceState<android.graphics.Bitmap?>(initialValue = null, imageUri) {
        value = if (!imageUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                GeminiImageStudio.loadScaledBitmap(context, Uri.parse(imageUri), maxDim = 600)
            }
        } else null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaised(cornerRadius = 20.dp, elevation = 7.dp, backgroundColor = palette.surfaceElevated)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Brsti Ai",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = BrstiRoyalBlue,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
        if (isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = BrstiRoyalBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Soch rahi hu...", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        }
        if (!error.isNullOrBlank()) {
            Text(error, style = MaterialTheme.typography.bodySmall, color = CrimsonError)
        }
        if (bmp != null) {
            Spacer(Modifier.height(6.dp))
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = "Edited photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        }
        if (!text.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PendingActionCard(
    pending: PendingActionConfirmation,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalBrstiPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaised(cornerRadius = 20.dp, elevation = 8.dp, backgroundColor = palette.surfaceElevated)
            .padding(14.dp)
    ) {
        Text(
            text = pending.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = pending.summary,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeuGradientButton(
                text = "Confirm",
                onClick = onConfirm,
                modifier = Modifier.weight(1f)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .height(54.dp)
                    .neuRaised(cornerRadius = 27.dp, elevation = 5.dp)
                    .clickable(onClick = onCancel)
            ) {
                Text("Cancel", style = MaterialTheme.typography.titleMedium, color = palette.textSecondary)
            }
        }
    }
}
