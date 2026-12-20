package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.cloud.BroadcastLinkUtils
import com.example.service.BrstiAccessibilityService
import com.example.service.BrstiNotificationListenerService
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuCardContainer
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.NeuPillInput
import com.example.ui.components.PcPairingQrCode
import com.example.ui.components.neuRaised
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.LocalBrstiPalette
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import kotlinx.coroutines.launch

@Composable
fun LicenseScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onActivateLicense: suspend (String) -> Pair<Boolean, String>,
    onSubmitBkashRequest: suspend (com.example.data.local.SubscriptionPlanItem, String, String) -> Pair<Boolean, String> = { _, _, _ -> false to "" },
    onSyncStatus: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    val scope = rememberCoroutineScope()
    val sub = uiState.securitySnapshot.subscription
    val plans = remember(sub.subscriptionPlans) {
        sub.subscriptionPlans.ifEmpty { com.example.data.local.UserSecurityStore.DEFAULT_PLANS }
    }
    var selectedPlan by remember(plans) { mutableStateOf(plans.first()) }
    var senderNumber by remember { mutableStateOf("") }
    var trxId by remember { mutableStateOf("") }
    var isSubmittingBkash by remember { mutableStateOf(false) }
    var bkashFeedback by remember { mutableStateOf<String?>(null) }
    var bkashFeedbackOk by remember { mutableStateOf(false) }

    var showLicenseBox by remember { mutableStateOf(false) }
    var licenseInput by remember { mutableStateOf("") }
    var isActivating by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackOk by remember { mutableStateOf(false) }

    val normalizedSiteUrl = BroadcastLinkUtils.normalizeWebsiteUrl(sub.websiteUrl)
    val effectiveBuyUrl = normalizedSiteUrl.ifBlank {
        sub.customLinks.firstNotNullOfOrNull {
            BroadcastLinkUtils.normalizeWebsiteUrl(it.url).takeIf { u -> u.isNotBlank() }
        }.orEmpty()
    }
    val cleanHost = effectiveBuyUrl
        .removePrefix("https://")
        .removePrefix("http://")
        .trimEnd('/')
    val isProActive = sub.effectiveIsPro
    val expiryText = remember(sub.subscriptionExpiresAtMs) {
        if (sub.subscriptionExpiresAtMs > 0L) {
            java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault())
                .format(java.util.Date(sub.subscriptionExpiresAtMs))
        } else ""
    }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BrstiTopBar(
                title = "Subscription",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = if (isProActive) Icons.Rounded.Verified else Icons.Rounded.Favorite,
                    contentDescription = "Brsti Ai Pro",
                    tint = if (isProActive) EmeraldStatus else BrstiRoyalBlue,
                    modifier = Modifier.size(50.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isProActive) "Brsti Ai Pro Active!" else "Brsti Ai Pro আনলক করুন",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isProActive) {
                        val exp = if (expiryText.isNotBlank()) "\nমেয়াদ: $expiryText" else ""
                        "Active Plan: ${sub.planName}$exp\nসব প্রিমিয়াম ফিচার ও আনলিমিটেড কথা চালু আছে!"
                    } else {
                        "ফ্রি মোডে প্রতিদিন ${sub.freeDailyMinutes} মিনিট কথা বলা যায়। আজ বাকি: ${sub.remainingSecondsToday / 60} মিনিট ${sub.remainingSecondsToday % 60} সেকেন্ড।"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )

                // Pending bKash Verification Banner
                sub.pendingBkashRequest?.takeIf { !isProActive && it.status == "PENDING" }?.let { pending ->
                    Spacer(Modifier.height(16.dp))
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "⏳ পেমেন্ট যাচাইয়ের অপেক্ষায় (PENDING)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color(0xFFD97706)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "প্ল্যান: ${pending.planName} • ৳${pending.amountBdt}\nনম্বর: ${pending.senderNumber} • TrxID: ${pending.trxId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "অ্যাডমিন যাচাই করে Approve করলেই স্বয়ংক্রিয়ভাবে Pro চালু হয়ে যাবে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        NeuGradientButton(
                            text = "স্ট্যাটাস রিফ্রেশ করুন",
                            onClick = onSyncStatus,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                if (!isProActive) {
                    // Subscription Plan Cards
                    Text(
                        text = "১. একটি প্ল্যান বেছে নিন",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = palette.textPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        plans.forEach { plan ->
                            val isSelected = selectedPlan.id == plan.id && selectedPlan.name == plan.name
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .neuRaised(
                                        cornerRadius = 18.dp,
                                        elevation = if (isSelected) 9.dp else 4.dp,
                                        backgroundColor = if (isSelected) BrstiRoyalBlue.copy(alpha = 0.14f) else NeuSurfaceElevated
                                    )
                                    .clickable { selectedPlan = plan }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("plan_card_${plan.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column {
                                        Text(
                                            text = plan.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = if (isSelected) BrstiRoyalBlue else palette.textPrimary
                                        )
                                        Text(
                                            text = "মেয়াদ: ${plan.durationDays} দিন",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.textSecondary
                                        )
                                    }
                                    Text(
                                        text = "৳${plan.priceBdt}",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (isSelected) BrstiRoyalBlue else EmeraldStatus
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // bKash Payment Instructions & Copy Number Card
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "২. bKash পেমেন্ট করুন (${sub.bkashAccountType})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color(0xFFE2136E)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = sub.bkashInstructions.ifBlank { com.example.data.local.UserSecurityStore.DEFAULT_BKASH_INSTRUCTIONS },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .neuRaised(cornerRadius = 14.dp, elevation = 3.dp, backgroundColor = Color(0xFFFFF0F6))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "bKash ${sub.bkashAccountType} নম্বর",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF9D174D)
                                )
                                Text(
                                    text = sub.bkashNumber.ifBlank { "অ্যাডমিন এখনও নম্বর সেট করেননি" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color(0xFF831843)
                                )
                            }
                            if (sub.bkashNumber.isNotBlank()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(40.dp)
                                        .neuRaised(cornerRadius = 12.dp, elevation = 2.dp, backgroundColor = Color(0xFFE2136E))
                                        .clickable {
                                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("bKash Number", sub.bkashNumber))
                                            android.widget.Toast.makeText(context, "bKash নম্বর কপি হয়েছে!", android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Text("Copy", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        NeuPillInput(
                            value = senderNumber,
                            onValueChange = {
                                senderNumber = it.filter { c -> c.isDigit() || c == '+' }.take(15)
                                bkashFeedback = null
                            },
                            placeholder = "আপনার যে নম্বর থেকে টাকা পাঠিয়েছেন (01XXXXXXXXX)",
                            modifier = Modifier.testTag("bkash_sender_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        NeuPillInput(
                            value = trxId,
                            onValueChange = {
                                trxId = it.uppercase().take(24)
                                bkashFeedback = null
                            },
                            placeholder = "bKash Transaction ID (TrxID)",
                            modifier = Modifier.testTag("bkash_trx_input")
                        )

                        if (!bkashFeedback.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = bkashFeedback.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (bkashFeedbackOk) EmeraldStatus else CrimsonError,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Spacer(Modifier.height(12.dp))
                        NeuGradientButton(
                            text = if (isSubmittingBkash) "জমা হচ্ছে..." else "পেমেন্ট রিকোয়েস্ট জমা দিন (৳${selectedPlan.priceBdt})",
                            enabled = !isSubmittingBkash,
                            onClick = {
                                scope.launch {
                                    isSubmittingBkash = true
                                    val (ok, msg) = onSubmitBkashRequest(selectedPlan, senderNumber, trxId)
                                    bkashFeedbackOk = ok
                                    bkashFeedback = msg
                                    if (ok) {
                                        senderNumber = ""
                                        trxId = ""
                                    }
                                    isSubmittingBkash = false
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bkash_submit_btn")
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Optional License Key toggle (kept secondary)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .neuRaised(cornerRadius = 24.dp, elevation = 4.dp, backgroundColor = NeuSurfaceElevated)
                            .clickable { showLicenseBox = !showLicenseBox }
                    ) {
                        Text(
                            text = if (showLicenseBox) "লাইসেন্স কী বক্স লুকান" else "লাইসেন্স কী আছে? এখানে অ্যাক্টিভ করুন",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                    }

                    if (showLicenseBox) {
                        Spacer(Modifier.height(10.dp))
                        NeuPillInput(
                            value = licenseInput,
                            onValueChange = {
                                licenseInput = it.uppercase()
                                feedback = null
                            },
                            placeholder = "BRSTI-XXXX-XXXX-XXXX",
                            modifier = Modifier.testTag("license_key_input")
                        )
                        if (!feedback.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = feedback.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (feedbackOk) EmeraldStatus else CrimsonError,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        NeuGradientButton(
                            text = if (isActivating) "Activating..." else "Activate License Key",
                            enabled = !isActivating,
                            onClick = {
                                scope.launch {
                                    isActivating = true
                                    val (ok, msg) = onActivateLicense(licenseInput)
                                    feedbackOk = ok
                                    feedback = msg
                                    isActivating = false
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("license_activate_btn")
                        )
                    }
                } else {
                    NeuGradientButton(
                        text = "স্ট্যাটাস সিঙ্ক করুন",
                        onClick = onSyncStatus,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (effectiveBuyUrl.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .height(52.dp)
                                .neuRaised(cornerRadius = 26.dp, elevation = 6.dp, backgroundColor = NeuSurfaceElevated)
                                .clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effectiveBuyUrl))) }
                                }
                        ) {
                            Text(
                                text = "Manage on Website ($cleanHost)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                        }
                    }
                }

                if (sub.customLinks.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        sub.customLinks.forEach { link ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .height(48.dp)
                                    .neuRaised(cornerRadius = 24.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                                    .clickable {
                                        val safe = BroadcastLinkUtils.normalizeWebsiteUrl(link.url)
                                        if (safe.isNotEmpty()) {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe))) }
                                        }
                                    }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = BrstiSkyBlue, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = link.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))
                Text(
                    text = "পেমেন্ট অ্যাপ্রুভ হলে আপনার এই ডিভাইসে স্বয়ংক্রিয়ভাবে Pro চালু হবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun PcPhoneLinkScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenLicense: () -> Unit,
    onOpenControlCenter: () -> Unit,
    onRefreshPcLink: (rotate: Boolean) -> Unit = {},
    onSendPcNote: (text: String, url: String) -> Unit = { _, _ -> },
    onDisconnectPcLink: () -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    val sub = uiState.securitySnapshot.subscription
    val locked = !uiState.isAdmin && sub.isFeatureLocked("pc_link")
    val pcState = uiState.pcLinkState
    var noteDraft by remember { mutableStateOf("") }

    LaunchedEffect(locked) {
        if (!locked) {
            onRefreshPcLink(false)
        }
    }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BrstiTopBar(
                title = "PC ⇄ Phone",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (locked) Arrangement.Center else Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = BrstiRoyalBlue,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "PC ⇄ Phone link — locked hai 🔒",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = palette.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Ye feature license se khulta hai. Free mode me roz ${sub.freeDailyMinutes} minute voice chat milti hai.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    NeuGradientButton(
                        text = "License activate karo",
                        onClick = onOpenLicense,
                        modifier = Modifier.testTag("pc_link_activate_btn")
                    )
                } else {
                    val code = pcState?.pairingCode.orEmpty().ifBlank {
                        uiState.currentDeviceId.takeLast(6).uppercase().ifBlank { "BRSTI1" }
                    }
                    val pairingUrl = "${sub.websiteUrl.trimEnd('/')}/?code=$code"

                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Unlocked",
                                    tint = EmeraldStatus,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (!pcState?.connectedPcLabel.isNullOrBlank()) {
                                        "Connected: ${pcState?.connectedPcLabel}"
                                    } else {
                                        "Ready to Pair with PC Browser"
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = EmeraldStatus
                                )
                            }
                            Spacer(Modifier.height(14.dp))

                            PcPairingQrCode(
                                payload = pairingUrl,
                                size = 168.dp
                            )

                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Pairing Code",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary
                            )
                            Text(
                                text = code,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 4.sp
                                ),
                                color = BrstiSkyBlue,
                                modifier = Modifier.testTag("pc_pairing_code_text")
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .neuRaised(cornerRadius = 22.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                                        .clickable {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("Brsti PC Code", code))
                                            Toast.makeText(context, "Code $code copied!", Toast.LENGTH_SHORT).show()
                                        }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = BrstiRoyalBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy Code", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .neuRaised(cornerRadius = 22.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                                        .clickable(enabled = !uiState.isPcLinkBusy) { onRefreshPcLink(true) }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = BrstiRoyalBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("New Code", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    }
                                }
                            }
                        }
                    }

                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Send Text / Link to PC",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = palette.textPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        NeuPillInput(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            placeholder = "Note ba https:// link likho..."
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NeuGradientButton(
                                text = if (uiState.isPcLinkBusy) "Sending..." else "Send to PC",
                                enabled = !uiState.isPcLinkBusy && noteDraft.isNotBlank(),
                                onClick = {
                                    val clean = noteDraft.trim()
                                    val isUrl = clean.startsWith("http://", true) ||
                                        clean.startsWith("https://", true) ||
                                        (!clean.contains(" ") && clean.contains("."))
                                    onSendPcNote(if (isUrl) "" else clean, if (isUrl) clean else "")
                                    noteDraft = ""
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(54.dp)
                                    .neuRaised(cornerRadius = 26.dp, elevation = 5.dp, backgroundColor = NeuSurfaceElevated)
                                    .clickable(enabled = !uiState.isPcLinkBusy) { onRefreshPcLink(false) }
                                    .padding(horizontal = 16.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh PC Link", tint = BrstiSkyBlue)
                            }
                        }
                        if (!uiState.pcLinkMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(uiState.pcLinkMessage.orEmpty(), style = MaterialTheme.typography.bodySmall, color = BrstiSkyBlue)
                        }
                    }

                    val notes = pcState?.notes.orEmpty()
                    if (notes.isNotEmpty()) {
                        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Live Shared Clipboard (${notes.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            notes.take(8).forEach { note ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text(
                                        text = note.sender,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (note.sender == "PC") EmeraldStatus else BrstiSkyBlue
                                    )
                                    if (note.text.isNotBlank()) {
                                        Text(note.text, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                    }
                                    if (note.url.isNotBlank()) {
                                        Text(
                                            text = note.url,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = BrstiRoyalBlue,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    val safe = BroadcastLinkUtils.normalizeWebsiteUrl(note.url)
                                                    if (safe.isNotEmpty()) {
                                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe))) }
                                                    }
                                                }
                                        )
                                    }
                                }
                                HorizontalDivider(color = palette.outline.copy(alpha = 0.5f))
                            }
                        }
                    }

                    NeuGradientButton(
                        text = "Open Control Center",
                        onClick = onOpenControlCenter,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(52.dp)
                            .neuRaised(cornerRadius = 26.dp, elevation = 6.dp, backgroundColor = NeuSurfaceElevated)
                            .clickable {
                                val safe = BroadcastLinkUtils.normalizeWebsiteUrl(pairingUrl)
                                if (safe.isNotEmpty()) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe))) }
                                }
                            }
                    ) {
                        Text("Open Web Companion Portal", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(48.dp)
                            .neuRaised(cornerRadius = 24.dp, elevation = 4.dp, backgroundColor = NeuSurfaceElevated)
                            .clickable(enabled = !uiState.isPcLinkBusy) { onDisconnectPcLink() }
                    ) {
                        Text("Disconnect & Reset Pairing Code", style = MaterialTheme.typography.labelLarge, color = CrimsonError)
                    }
                }
            }
        }
    }
}

@Composable
fun AccessibilityScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val context = LocalContext.current
    val isConnected = BrstiAccessibilityService.isConnected()

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "Accessibility",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isConnected) EmeraldStatus.copy(alpha = 0.14f)
                                    else CrimsonError.copy(alpha = 0.14f)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = null,
                                tint = if (isConnected) EmeraldStatus else CrimsonError,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Brsti Ai Accessibility",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextNavy
                            )
                            Text(
                                text = if (isConnected) "● ON hai — phone control ready" else "● Abhi OFF hai",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isConnected) EmeraldStatus else CrimsonError
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(BrstiRoyalBlue)
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = if (isConnected) "Settings" else "ON karo",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Phone tap karne, scroll karne aur video editors / apps me automatic kaam karne ke liye ye service zaroori hai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSlate
                    )
                }

                Text(
                    text = "KYUN OFF HOTA HAI?",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextSlate,
                    modifier = Modifier.padding(start = 6.dp)
                )

                NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }
                            }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = BrstiRoyalBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Battery optimisation band karo", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                            Text("MIUI, ColorOS aur OneUI background services rok dete hain", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                    HorizontalDivider(color = IndigoOutline, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable {
                                runCatching {
                                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    i.data = Uri.parse("package:${context.packageName}")
                                    context.startActivity(i)
                                }
                            }
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = BrstiRoyalBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Restricted settings allow karo", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                            Text("App Info -> 3 dots -> Allow restricted settings (Android 13+)", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun BrstiRulesScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onAddRule: (String) -> Unit,
    onRemoveRule: (String) -> Unit
) {
    var ruleDraft by remember { mutableStateOf("") }
    var showAddField by remember { mutableStateOf(false) }
    val rules = uiState.securitySnapshot.brstiRules

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BrstiTopBar(
                title = "Brsti ke rules",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "Ye rules tum Brsti ke liye set karte ho. Wo inhe apne style se upar rakhti hai — \"keep answers short\", \"always reply in Bengali\", \"never open WhatsApp without asking\".",
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = TextNavy
                )

                if (showAddField) {
                    NeuPillInput(
                        value = ruleDraft,
                        onValueChange = { ruleDraft = it },
                        placeholder = "Naya rule likho..."
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeuGradientButton(
                            text = "Save Rule",
                            onClick = {
                                if (ruleDraft.isNotBlank()) {
                                    onAddRule(ruleDraft.trim())
                                    ruleDraft = ""
                                    showAddField = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(0.6f)
                                .height(54.dp)
                                .neuRaised(cornerRadius = 27.dp, elevation = 5.dp)
                                .clickable { showAddField = false }
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.titleSmall, color = TextSlate)
                        }
                    }
                } else {
                    NeuGradientButton(
                        text = "+ Rule jodo",
                        onClick = { showAddField = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (rules.isEmpty()) {
                    Text(
                        text = "Abhi koi rule nahi — Brsti apne default pe chal rahi hai.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSlate
                    )
                } else {
                    rules.forEach { rule ->
                        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = rule,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextNavy,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRemoveRule(rule) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Delete rule", tint = CrimsonError)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Rules hamesha permissions ya safety checks ke upar nahi jaate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSlate
                )
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "Privacy Policy",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PolicyCard(
                    title = "Seedha tumhare phone par",
                    body = "Tumhara Gemini API key aur personal PIN Android Keystore me encrypted rehta hai. Chats, yaadein, custom rules aur settings phone me locally stored rehte hain."
                )
                PolicyCard(
                    title = "Awaaz aur Live Camera",
                    body = "Mic aur camera tabhi kaam karte hain jab tum unhe explicitly allow aur start karte ho. Screen share aur Vision images sirf tumhari active request ke dauran analyze ki jaati hain."
                )
                PolicyCard(
                    title = "Pro License & Free Quota",
                    body = "Subscription check ke liye sirf ek anonymized device ID, daily free usage seconds, aur license binding status server par sync hota hai — tumhari personal chats kabhi upload nahi hotin."
                )
            }
        }
    }
}

@Composable
private fun PolicyCard(title: String, body: String) {
    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextNavy)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp), color = TextSlate)
    }
}

@Composable
fun AboutScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onChangeLanguageLabel: (String) -> Unit,
    onReplayIntro: () -> Unit,
    onSecretAdminTap: () -> Unit = {}
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    val langs = listOf("Hinglish / Bengali", "Bengali (বাংলা)", "English")
    var showLicencesDialog by remember { mutableStateOf(false) }
    var secretTapCount by remember { mutableIntStateOf(0) }
    val sub = uiState.securitySnapshot.subscription

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "About",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Brsti Ai",
                    tint = BrstiRoyalBlue,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Brsti Ai",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold),
                    color = palette.textPrimary
                )
                Text(
                    text = "Your Personal AI Assistant",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Brsti tumse baat karti hai, tumhara khayal rakhti hai — aur tumhara poora phone chalati hai.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                NeuCardContainer(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val nextIdx = (langs.indexOf(uiState.securitySnapshot.appLanguageDisplay) + 1) % langs.size
                        onChangeLanguageLabel(langs[nextIdx])
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = BrstiRoyalBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App ki bhasha", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                            Text("Active: ${uiState.securitySnapshot.appLanguageDisplay}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
                    }
                }

                NeuCardContainer(modifier = Modifier.fillMaxWidth(), onClick = onReplayIntro) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Movie, contentDescription = null, tint = BrstiRoyalBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Setup guide dobara dekho", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                            Text("Permissions aur API setup review koro", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
                    }
                }

                if (sub.customLinks.isNotEmpty()) {
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Text("Official Links", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                        Spacer(Modifier.height(8.dp))
                        sub.customLinks.forEachIndexed { index, link ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clickable {
                                        val safe = BroadcastLinkUtils.normalizeWebsiteUrl(link.url)
                                        if (safe.isNotEmpty()) {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe))) }
                                        }
                                    }
                                    .padding(vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = BrstiSkyBlue, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(link.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = palette.textPrimary, modifier = Modifier.weight(1f))
                            }
                            if (index < sub.customLinks.lastIndex) {
                                HorizontalDivider(color = palette.outline.copy(alpha = 0.5f))
                            }
                        }
                    }
                }

                NeuCardContainer(modifier = Modifier.fillMaxWidth(), onClick = { showLicencesDialog = !showLicencesDialog }) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = BrstiRoyalBlue)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Open-source licences", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = palette.textPrimary)
                            Text("AndroidX, Jetpack Compose, CameraX, OkHttp, Room", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
                    }
                    if (showLicencesDialog) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Built with Apache 2.0 licensed libraries: Android Jetpack Compose, CameraX, Navigation Compose, Room, DataStore, OkHttp, Kotlinx Serialization, and Firebase Android SDK.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Text(
                    text = "Brsti Ai v2.0 • Personal Edition",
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
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("about_hidden_admin_tap")
                )
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onClearAll: () -> Unit
) {
    val context = LocalContext.current
    val listenerConnected = BrstiNotificationListenerService.isConnected(context)
    val items = BrstiNotificationListenerService.latestNotifications(12)

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "Notifications",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = {}
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (listenerConnected) "Live notification reader ON" else "Notification reader OFF",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSlate
                    )
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .neuRaised(cornerRadius = 18.dp, elevation = 4.dp)
                            .clickable(onClick = onClearAll)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Sab hatao", style = MaterialTheme.typography.labelMedium, color = CrimsonError)
                    }
                }

                if (!listenerConnected) {
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Text("Notification Access Allow Koro", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                        Spacer(Modifier.height(6.dp))
                        Text("Phone ke alerts aur WhatsApp messages yahan dekhne aur sunne ke liye access allow koro.", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                        Spacer(Modifier.height(10.dp))
                        NeuGradientButton(
                            text = "Allow Notification Access",
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (items.isEmpty()) {
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        ) {
                            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = TextMuted, modifier = Modifier.size(40.dp))
                            Spacer(Modifier.height(10.dp))
                            Text("Abhi koi notification nahi hai", style = MaterialTheme.typography.titleSmall, color = TextSlate)
                        }
                    }
                } else {
                    items.forEach { n ->
                        NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                            Text(n.appName, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = BrstiRoyalBlue)
                            Text(n.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                            if (n.text.isNotBlank()) {
                                Text(n.text, style = MaterialTheme.typography.bodySmall, color = TextSlate)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceBriefingScreen(
    title: String,
    subtitle: String,
    presets: List<Pair<String, String>>,
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onRunPrompt: (String) -> Unit
) {
    var customInput by remember { mutableStateOf("") }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            BrstiTopBar(
                title = title,
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSlate)

                presets.forEach { (label, prompt) ->
                    NeuCardContainer(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onRunPrompt(prompt) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                                Text(prompt, style = MaterialTheme.typography.bodySmall, color = TextSlate)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = BrstiRoyalBlue)
                        }
                    }
                }

                NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                    Text("Custom Request", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextNavy)
                    Spacer(Modifier.height(8.dp))
                    NeuPillInput(
                        value = customInput,
                        onValueChange = { customInput = it },
                        placeholder = "$title ke baare me poochho..."
                    )
                    Spacer(Modifier.height(10.dp))
                    NeuGradientButton(
                        text = "Brsti Se Poochho",
                        onClick = {
                            if (customInput.isNotBlank()) {
                                onRunPrompt(customInput.trim())
                                customInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (uiState.isInlineSending || !uiState.inlineReplyText.isNullOrBlank()) {
                    NeuCardContainer(modifier = Modifier.fillMaxWidth()) {
                        if (uiState.isInlineSending) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = BrstiRoyalBlue, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Brsti taiyar kar rahi hai...", style = MaterialTheme.typography.bodySmall, color = TextSlate)
                            }
                        } else {
                            Text(uiState.inlineReplyText.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = TextNavy)
                        }
                    }
                }
            }
        }
    }
}
