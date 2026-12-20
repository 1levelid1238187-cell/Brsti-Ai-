package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.AppearanceStudioDialog
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.WarmGold

private val AdminCardBg = Color(0xFF131D36)
private val AdminDeepBg = Color(0xFF0A1020)
private val AdminMuted = Color(0xFFA8B8D8)
private val AdminBorder = Color(0xFF2E3E66)

@Composable
fun AdminCharacterStudioCard(
    uiState: BrstiUiState,
    onUploadCharacterFacePhoto: (Uri) -> Unit,
    onCustomizeCharacterAppearance: (String) -> Unit,
    onResetCharacterAppearance: (Boolean) -> Unit,
    onClearAppearanceMessages: () -> Unit
) {
    var showStudio by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = AdminCardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, NeonMagenta.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_character_studio_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null, tint = NeonMagenta)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ক্যারেক্টার স্টুডিও (শুধু Admin)",
                    style = MaterialTheme.typography.titleLarge,
                    color = NeonMagenta
                )
            }
            Text(
                text = "সাধারণ ইউজাররা বৃষ্টির ক্যারেক্টার বা পোশাক বদলাতে পারবে না। শুধু এখান থেকে অ্যাডমিন চেহারা, পোশাক ও স্টাইল পরিবর্তন করতে পারবেন।",
                style = MaterialTheme.typography.bodySmall,
                color = AdminMuted
            )
            Button(
                onClick = { showStudio = true },
                colors = ButtonDefaults.buttonColors(containerColor = NeonMagenta, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_open_character_studio_btn")
            ) {
                Icon(Icons.Rounded.FaceRetouchingNatural, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("চেহারা ও পোশাক স্টুডিও খুলুন", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showStudio) {
        AppearanceStudioDialog(
            uiState = uiState,
            onDismiss = { showStudio = false },
            onUploadFacePhoto = onUploadCharacterFacePhoto,
            onApplyStyle = onCustomizeCharacterAppearance,
            onResetOutfitOnly = { onResetCharacterAppearance(false) },
            onResetAllAppearance = { onResetCharacterAppearance(true) },
            onClearMessages = onClearAppearanceMessages
        )
    }
}

@Composable
fun AdminExclusiveControlsCard(
    uiState: BrstiUiState,
    onToggleNotifAnnounce: (Boolean) -> Unit,
    onToggleBatteryAnnounce: (Boolean) -> Unit,
    onToggleCallGuardian: (Boolean) -> Unit,
    onSpeakBatteryNow: () -> Unit
) {
    val sec = uiState.securitySnapshot
    Surface(
        color = AdminCardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, EmeraldStatus.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_exclusive_controls_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = EmeraldStatus)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Admin এক্সক্লুসিভ ফিচার (ON/OFF)",
                    style = MaterialTheme.typography.titleLarge,
                    color = EmeraldStatus
                )
            }
            Text(
                text = "এই ফিচারগুলো সাধারণ ইউজারদের ফোনে কখনোই চলবে না — শুধুমাত্র অ্যাডমিন ফোনের জন্য।",
                style = MaterialTheme.typography.bodySmall,
                color = AdminMuted
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("নোটিফিকেশন ভয়েস অ্যানাউন্সার", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        text = "মেসেজ এলে অ্যাপের নাম + প্রেরকের নাম + মেসেজ পড়ে শোনাবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminMuted
                    )
                }
                Switch(
                    checked = sec.adminNotificationAnnounceEnabled,
                    onCheckedChange = onToggleNotifAnnounce,
                    modifier = Modifier.testTag("admin_notif_announce_switch")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ব্যাটারি % ভয়েস অ্যানাউন্সার", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        text = "চার্জার লাগানো/খোলা ও নির্ধারিত % হলে বলবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminMuted
                    )
                }
                Switch(
                    checked = sec.adminBatteryAnnounceEnabled,
                    onCheckedChange = onToggleBatteryAnnounce,
                    modifier = Modifier.testTag("admin_battery_announce_switch")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Admin Call Guardian", style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(
                        text = "কল এলে বৃষ্টি আগে ধরে জরুরি হলে ফরওয়ার্ড করবে, নাহলে কাটবে।",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdminMuted
                    )
                }
                Switch(
                    checked = sec.adminCallGuardianEnabled,
                    onCheckedChange = onToggleCallGuardian,
                    modifier = Modifier.testTag("admin_only_call_guardian_switch")
                )
            }

            OutlinedButton(
                onClick = onSpeakBatteryNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("admin_speak_battery_now_btn")
            ) {
                Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = EmeraldStatus, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("এখনই ব্যাটারি % ভয়েসে বলো", color = EmeraldStatus, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AdminBkashRequestsCard(
    uiState: BrstiUiState,
    onRequestAction: (requestId: String, action: String) -> Unit
) {
    val requests = uiState.adminWebDashboard?.subscriptionRequests.orEmpty()
    val pendingCount = requests.count { it.status == "PENDING" }

    Surface(
        color = AdminCardBg,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, Color(0xFFE2136E).copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("admin_bkash_requests_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Payments, contentDescription = null, tint = Color(0xFFFF5BA1))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "bKash পেমেন্ট রিকোয়েস্ট ($pendingCount Pending)",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFFF5BA1)
                )
            }
            if (requests.isEmpty()) {
                Text(
                    text = "এখনও কোনো bKash পেমেন্ট রিকোয়েস্ট আসেনি।",
                    style = MaterialTheme.typography.bodySmall,
                    color = AdminMuted
                )
            } else {
                requests.take(25).forEach { req ->
                    val statusColor = when (req.status) {
                        "APPROVED" -> EmeraldStatus
                        "REJECTED", "REVOKED" -> CrimsonError
                        else -> WarmGold
                    }
                    Surface(
                        color = AdminDeepBg.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${req.userName} • ৳${req.amountBdt}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = req.status,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = statusColor
                                )
                            }
                            Text(
                                text = "প্ল্যান: ${req.planName} (${req.durationDays} দিন)\nফোন: ${req.senderNumber} • TrxID: ${req.trxId}\nডিভাইস: ${req.deviceModel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AdminMuted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                if (req.status == "PENDING" || req.status == "REJECTED") {
                                    Button(
                                        onClick = { onRequestAction(req.requestId, "APPROVE") },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldStatus, contentColor = AdminDeepBg),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_bkash_approve_${req.requestId}")
                                    ) {
                                        Text("Approve", fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (req.status == "PENDING") {
                                    OutlinedButton(
                                        onClick = { onRequestAction(req.requestId, "REJECT") },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_bkash_reject_${req.requestId}")
                                    ) {
                                        Text("Reject", color = CrimsonError, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (req.status == "APPROVED") {
                                    OutlinedButton(
                                        onClick = { onRequestAction(req.requestId, "REVOKE") },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_bkash_revoke_${req.requestId}")
                                    ) {
                                        Text("Revoke Pro (বন্ধ করুন)", color = CrimsonError, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}
