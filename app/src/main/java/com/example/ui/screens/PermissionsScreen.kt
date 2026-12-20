package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.permissions.PermissionManager
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.LavenderMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onRequestPermission: (String) -> Unit,
    onRequestCallScreeningRole: () -> Unit
) {
    val context = LocalContext.current
    val perms = uiState.permissions

    Scaffold(
        containerColor = ObsidianDeep,
        topBar = {
            TopAppBar(
                title = { Text("পারমিশন ও প্রাইভেসি") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("permissions_back_button")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = NeonViolet.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Brsti Ai আপনার গোপনীয়তা রক্ষা করে: মাইক্রোফোন চালু থাকলে স্পষ্ট নোটিফিকেশন দেখাবে। Accessibility একবার অন করলে আর আলাদা পপআপ ছাড়াই অ্যাপ খোলা, হোমে ফেরা, মেসেজ ও টেক্সট পেস্ট করতে পারবে।",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Mic,
                    title = "মাইক্রোফোন (RECORD_AUDIO)",
                    description = "অ্যাপ খুললেই কোনো বাটন ছাড়া ২৪/৭ বৃষ্টির সাথে কথা বলা ও 'বৃষ্টি' ডাক শোনার জন্য জরুরি।",
                    granted = perms.recordAudioGranted,
                    actionLabel = if (perms.recordAudioGranted) "চালু আছে" else "অনুমতি দিন",
                    onAction = { onRequestPermission(Manifest.permission.RECORD_AUDIO) }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Videocam,
                    title = "লাইভ ভিডিও কল ক্যামেরা (CAMERA)",
                    description = "বৃষ্টির সাথে সরাসরি লাইভ ভিডিও কলে কথা বলা ও ক্যামেরায় জিনিস দেখানোর জন্য।",
                    granted = perms.cameraGranted,
                    actionLabel = if (perms.cameraGranted) "চালু আছে" else "অনুমতি দিন",
                    onAction = { onRequestPermission(Manifest.permission.CAMERA) }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.NightsStay,
                    title = "হোমস্ক্রিন লাইভ বৃষ্টি ক্যারেক্টার (Overlay)",
                    description = "মোবাইলের হোমস্ক্রিন ও লাঞ্চারের উপরে বৃষ্টির হাই-গ্রাফিক্স ক্যারেক্টার দেখানোর ও হাঁটাচলার জন্য।",
                    granted = perms.overlayPermissionGranted,
                    actionLabel = if (perms.overlayPermissionGranted) "চালু আছে (Manage)" else "অনুমতি দিন",
                    onAction = {
                        runCatching {
                            context.startActivity(PermissionManager.openOverlayPermissionIntent(context))
                        }
                    }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Shield,
                    title = "সব অ্যাপ কন্ট্রোল, হোমে ফেরা ও টেক্সট পেস্ট (Accessibility)",
                    description = "যেকোনো অ্যাপ থেকে হোম স্ক্রিনে আনা, স্ক্রল করা, ক্লিক করা, যেকোনো অ্যাপের সার্চ বক্সে নিজে লিখে সার্চ করা এবং টেক্সট পেস্ট করতে Accessibility থেকে Brsti Ai চালু করুন।",
                    granted = perms.accessibilityEnabled,
                    actionLabel = if (perms.accessibilityEnabled) "চালু আছে (Settings)" else "অনুমতি দিন",
                    onAction = {
                        runCatching {
                            context.startActivity(PermissionManager.openAccessibilitySettingsIntent())
                        }
                    }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.BrightnessHigh,
                    title = "ফোনের স্ক্রিনের আলো ও ব্রাইটনেস (WRITE_SETTINGS)",
                    description = "কথা বললেই বৃষ্টি যেন ফোনের স্ক্রিন/ডিসপ্লের আলো চালু করতে, ব্রাইটনেস বাড়াতে-কমাতে ও অটো ব্রাইটনেস সেট করতে পারে।",
                    granted = perms.writeSettingsGranted,
                    actionLabel = if (perms.writeSettingsGranted) "চালু আছে (Settings)" else "অনুমতি দিন",
                    onAction = {
                        runCatching {
                            context.startActivity(PermissionManager.openWriteSettingsPermissionIntent(context))
                        }
                    }
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    PermissionCard(
                        icon = Icons.Rounded.Notifications,
                        title = "নোটিফিকেশন (POST_NOTIFICATIONS)",
                        description = "২৪ ঘন্টা মাইক্রোফোন সার্ভিস চালু রাখতে এবং মিউট কন্ট্রোল দেখাতে প্রয়োজন।",
                        granted = perms.postNotificationsGranted,
                        actionLabel = if (perms.postNotificationsGranted) "চালু আছে" else "অনুমতি দিন",
                        onAction = { onRequestPermission(Manifest.permission.POST_NOTIFICATIONS) }
                    )
                }
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Contacts,
                    title = "কন্টাক্টস (READ_CONTACTS)",
                    description = "আপনি কাকে কল বা WhatsApp/SMS করতে বললে ফোনের নম্বর খুঁজে বের করার জন্য।",
                    granted = perms.readContactsGranted,
                    actionLabel = if (perms.readContactsGranted) "চালু আছে" else "অনুমতি দিন",
                    onAction = { onRequestPermission(Manifest.permission.READ_CONTACTS) }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Call,
                    title = "ফোন কল (CALL_PHONE)",
                    description = "আপনি Confirm চাপার পর সরাসরি কল লাগানোর জন্য (নাহলে ডায়ালার খুলবে)।",
                    granted = perms.callPhoneGranted,
                    actionLabel = if (perms.callPhoneGranted) "চালু আছে" else "অনুমতি দিন",
                    onAction = { onRequestPermission(Manifest.permission.CALL_PHONE) }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.Call,
                    title = "ইনকামিং কল রিসিভ ও স্ক্রিনিং (Call Screening)",
                    description = "যেকোনো কল আসলে প্রথমে বৃষ্টি কথা বলে কলারকে যাচাই করবে এবং দরকার হলে আপনাকে জানাবে বা কল কেটে দেবে।",
                    granted = perms.callScreeningRoleHeld,
                    actionLabel = if (perms.callScreeningRoleHeld) "চালু আছে" else "সেট করুন",
                    onAction = onRequestCallScreeningRole
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                item {
                    PermissionCard(
                        icon = Icons.Rounded.Call,
                        title = "কল রিসিভ ও কল কাটার অনুমতি (ANSWER_PHONE_CALLS)",
                        description = "এডমিনের নির্দেশে বৃষ্টি নিজে কল রিসিভ করতে ও অপ্রয়োজনীয় কল কেটে দিতে প্রয়োজন।",
                        granted = perms.answerPhoneCallsGranted,
                        actionLabel = if (perms.answerPhoneCallsGranted) "চালু আছে" else "অনুমতি দিন",
                        onAction = { onRequestPermission(Manifest.permission.ANSWER_PHONE_CALLS) }
                    )
                }
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "নোটিফিকেশন পড়া (WhatsApp/VoIP কল ও মেসেজ)",
                    description = "WhatsApp/Messenger কল স্ক্রিন করতে এবং ফোনের নোটিফিকেশন পড়ে শোনাতে পারবে।",
                    granted = perms.notificationListenerEnabled,
                    actionLabel = if (perms.notificationListenerEnabled) "চালু আছে (Settings)" else "সেটিংস খুলুন",
                    onAction = {
                        runCatching {
                            context.startActivity(PermissionManager.openNotificationListenerSettingsIntent())
                        }
                    }
                )
            }

            item {
                PermissionCard(
                    icon = Icons.Rounded.BatterySaver,
                    title = "২৪ ঘন্টা চলার ব্যাটারি সেটিং",
                    description = "ব্যাকগ্রাউন্ডে ২৪/৭ চলার জন্য Battery settings-এ গিয়ে Unrestricted সিলেক্ট করুন।",
                    granted = perms.batteryOptimizationIgnored,
                    actionLabel = if (perms.batteryOptimizationIgnored) "Unrestricted" else "ব্যাটারি সেটিংস",
                    onAction = {
                        runCatching {
                            context.startActivity(PermissionManager.openBatteryOptimizationSettingsIntent())
                        }
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            item {
                OutlinedButton(
                    onClick = {
                        runCatching { context.startActivity(PermissionManager.openAppSettingsIntent(context)) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Text("অ্যাপের সব পারমিশন পেজ খুলুন")
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        color = ObsidianCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (granted) EmeraldStatus.copy(alpha = 0.45f) else IndigoOutline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) EmeraldStatus else NeonViolet
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (granted) "ACTIVE" else "OFF",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (granted) EmeraldStatus else CrimsonError
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = LavenderMuted
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (granted) ObsidianDeep else NeonCyan,
                    contentColor = if (granted) NeonCyan else ObsidianDeep
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(actionLabel)
            }
        }
    }
}
