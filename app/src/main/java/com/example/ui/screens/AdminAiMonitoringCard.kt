package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.ProviderHealthStatus
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.WarmGold
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ObsidianDeep = Color(0xFF0A1020)
private val ObsidianCard = Color(0xFF131D36)
private val LavenderMuted = Color(0xFFA8B8D8)
private val IndigoOutline = Color(0xFF2E3E66)

/**
 * Admin-only Live API & Usage Monitoring card rendered strictly inside Tab 1 of existing AdminPanelScreen.
 * All rate limits, remaining credits, reset dates, daily/monthly counters, and error reasons come directly
 * from real HTTP response headers/bodies (no fake or simulated metrics).
 */
@Composable
fun AdminLiveMonitoringCard(
    uiState: BrstiUiState,
    onRefreshMonitoring: () -> Unit
) {
    val snap = uiState.aiMonitoringSnapshot
    val rl = snap.groqRateLimits
    val sub = snap.elevenLabsSubscription

    val dateFormatter = remember {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    }

    val groqStatusColor = statusAccentColor(snap.groqStatus)
    val elevenStatusColor = statusAccentColor(snap.elevenLabsStatus)

    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_live_monitoring_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = NeonCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "৩. লাইভ API ও ব্যবহার মনিটরিং",
                        style = MaterialTheme.typography.titleLarge,
                        color = NeonCyan
                    )
                    val updatedLabel = if (snap.lastUpdatedEpochMs > 0L) {
                        "সর্বশেষ আপডেট: ${dateFormatter.format(Date(snap.lastUpdatedEpochMs))}"
                    } else {
                        "রিয়েল HTTP রেসপন্স ও হেডার অনুযায়ী ডেটা"
                    }
                    Text(updatedLabel, style = MaterialTheme.typography.labelSmall, color = LavenderMuted)
                }
                OutlinedButton(
                    onClick = onRefreshMonitoring,
                    enabled = !uiState.isRefreshingMonitoring,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("admin_refresh_monitoring_button")
                ) {
                    if (uiState.isRefreshingMonitoring) {
                        CircularProgressIndicator(color = NeonCyan, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "মনিটরিং রিফ্রেশ", tint = NeonCyan, modifier = Modifier.size(16.dp))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("রিফ্রেশ", color = NeonCyan, maxLines = 1)
                }
            }

            // Real Billing / Auth Alert Banners
            if (snap.groqAuthOrBillingAlert.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                MonitoringAlertBanner(text = snap.groqAuthOrBillingAlert)
            }
            if (snap.elevenLabsAuthOrBillingAlert.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                MonitoringAlertBanner(text = snap.elevenLabsAuthOrBillingAlert)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Groq Live Telemetry Sub-Card
            Surface(
                color = ObsidianDeep.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, groqStatusColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Groq AI লাইভ স্ট্যাটাস",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPillBadge(label = statusLabelBn(snap.groqStatus), accent = groqStatusColor)
                    }

                    Text(
                        text = "অ্যাক্টিভ মডেল: ${snap.groqModel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan
                    )

                    val reqText = if (rl.limitRequests != null && rl.remainingRequests != null) {
                        "রিকোয়েস্ট: ব্যবহৃত ${rl.usedRequestsEstimated ?: 0} | বাকি ${rl.remainingRequests} / ${rl.limitRequests}"
                    } else {
                        "রিকোয়েস্ট কোটা: রিফ্রেশ বা API কলের পরে HTTP হেডার থেকে দেখাবে"
                    }
                    Text(reqText, style = MaterialTheme.typography.bodySmall, color = Color.White)

                    val tokText = if (rl.limitTokens != null && rl.remainingTokens != null) {
                        "টোকেন: ব্যবহৃত ${rl.usedTokensEstimated ?: 0} | বাকি ${rl.remainingTokens} / ${rl.limitTokens}"
                    } else {
                        "টোকেন কোটা: API রেসপন্স পেলে স্বয়ংক্রিয়ভাবে আপডেট হবে"
                    }
                    Text(tokText, style = MaterialTheme.typography.bodySmall, color = Color.White)

                    val resetParts = buildList {
                        if (rl.resetRequestsRaw.isNotBlank()) add("Req রিসেট: ${rl.resetRequestsRaw}")
                        if (rl.resetTokensRaw.isNotBlank()) add("Token রিসেট: ${rl.resetTokensRaw}")
                        if (rl.retryAfterSeconds != null) add("Retry-After: ${rl.retryAfterSeconds}s")
                        rl.estimatedResetAtEpochMs?.let { epoch ->
                            add("সম্ভাব্য চালু: ${dateFormatter.format(Date(epoch))}")
                        }
                    }
                    if (resetParts.isNotEmpty()) {
                        Text(
                            text = resetParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmGold
                        )
                    }

                    Text(
                        text = "দৈনিক ব্যবহার: ${snap.groqDailyRequests} রিকোয়েস্ট (${snap.groqDailyTokens} টোকেন) | মাসিক: ${snap.groqMonthlyRequests} রিকোয়েস্ট (${snap.groqMonthlyTokens} টোকেন)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted
                    )

                    if (snap.groqErrorReason.isNotBlank()) {
                        Text(
                            text = "ত্রুটির কারণ: ${snap.groqErrorReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonError
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ElevenLabs Live Telemetry Sub-Card
            Surface(
                color = ObsidianDeep.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, elevenStatusColor.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ElevenLabs ভয়েস ক্রেডিট",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPillBadge(label = statusLabelBn(snap.elevenLabsStatus), accent = elevenStatusColor)
                    }

                    val activeVoiceLabel = if (snap.selectedVoiceName.isNotBlank() || snap.selectedVoiceId.isNotBlank()) {
                        "সক্রিয় ভয়েস: ${snap.selectedVoiceName.ifBlank { "-" }} (${snap.selectedVoiceId}) • ${snap.selectedVoiceLanguage}"
                    } else {
                        "সক্রিয় ভয়েস: এখনো নির্বাচিত নয়"
                    }
                    Text(activeVoiceLabel, style = MaterialTheme.typography.bodySmall, color = NeonMagenta)

                    if (sub != null) {
                        Text(
                            text = "ব্যবহৃত ক্রেডিট: ${sub.characterCount} / ${sub.characterLimit} অক্ষর | বাকি: ${sub.remainingCharacters} (${sub.tier.ifBlank { "tier" }})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        val progress = if (sub.characterLimit > 0) {
                            (sub.characterCount.toFloat() / sub.characterLimit.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (progress > 0.9f) CrimsonError else NeonMagenta,
                            trackColor = IndigoOutline,
                            modifier = Modifier.fillMaxWidth()
                        )
                        sub.nextResetUnixSeconds?.let { unixSec ->
                            if (unixSec > 0L) {
                                val resetDate = dateFormatter.format(Date(unixSec * 1000L))
                                Text(
                                    text = "পরবর্তী ক্রেডিট রিসেট তারিখ: $resetDate",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmGold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "সাবস্ক্রিপশন ক্রেডিট জানতে রিফ্রেশ বা টেস্ট বাটনে চাপুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = LavenderMuted
                        )
                    }

                    Text(
                        text = "দৈনিক ব্যবহৃত অক্ষর: ${snap.elevenLabsDailyChars} | মাসিক অক্ষর: ${snap.elevenLabsMonthlyChars}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LavenderMuted
                    )

                    if (snap.elevenLabsErrorReason.isNotBlank()) {
                        Text(
                            text = "ত্রুটির কারণ: ${snap.elevenLabsErrorReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonError
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitoringAlertBanner(text: String) {
    Surface(
        color = CrimsonError.copy(alpha = 0.16f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        }
    }
}

private fun statusAccentColor(status: ProviderHealthStatus): Color = when (status) {
    ProviderHealthStatus.CONNECTED -> EmeraldStatus
    ProviderHealthStatus.RATE_LIMITED -> WarmGold
    ProviderHealthStatus.QUOTA_EXCEEDED, ProviderHealthStatus.ERROR -> CrimsonError
    ProviderHealthStatus.INACTIVE -> LavenderMuted
}

private fun statusLabelBn(status: ProviderHealthStatus): String = when (status) {
    ProviderHealthStatus.CONNECTED -> "CONNECTED"
    ProviderHealthStatus.RATE_LIMITED -> "RATE LIMITED"
    ProviderHealthStatus.QUOTA_EXCEEDED -> "QUOTA END"
    ProviderHealthStatus.ERROR -> "ERROR"
    ProviderHealthStatus.INACTIVE -> "INACTIVE"
}
