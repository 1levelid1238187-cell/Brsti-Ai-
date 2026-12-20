package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.GeminiImageStudio
import com.example.ai.SharedGeminiRuntime
import com.example.data.local.ChatMessageEntity
import com.example.ui.components.BrstiBottomNavBar
import com.example.ui.components.BrstiBottomTab
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuPillInput
import com.example.ui.components.neuRaised
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.LocalBrstiPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ChatScreen(
    uiState: BrstiUiState,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenGeminiKeySettings: () -> Unit = {},
    onTabSelected: (BrstiBottomTab) -> Unit,
    onToggleMic: () -> Unit,
    onSendChatMessage: (String, Uri?, String?, Uri?, Boolean) -> Unit,
    onSaveChatImage: (String) -> Unit,
    onShareChatImage: (String) -> Unit,
    onToggleReadAloud: (Boolean) -> Unit,
    onClearChat: () -> Unit,
    onNewConversation: () -> Unit = {},
    onSelectConversation: (String) -> Unit = {},
    onDeleteConversation: (String) -> Unit = {},
    onDismissError: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    var messageDraft by remember { mutableStateOf("") }
    var attachedUri by remember { mutableStateOf<Uri?>(null) }
    var attachedMediaType by remember { mutableStateOf<String?>(null) }
    var secondaryPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var isPhotoEditMode by remember { mutableStateOf(false) }
    var previewFullImageUri by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            attachedMediaType = if (mime.startsWith("video/")) "VIDEO" else "IMAGE"
            attachedUri = uri
        }
    }

    val secondaryPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            secondaryPhotoUri = uri
            isPhotoEditMode = true
        }
    }

    LaunchedEffect(uiState.chatMessages.size, uiState.isSendingChat) {
        if (uiState.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.chatMessages.size - 1)
        }
    }

    BrstiScreenBackground(rainbowActiveBorder = uiState.isMicActive) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            BrstiTopBar(
                title = "Chat",
                isBack = false,
                onLeftClick = onOpenDrawer,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            // Subheader row matching screenshot: "Brsti Ai" + New + Read Aloud + Clear
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Brsti Ai",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = palette.textPrimary
                    )
                    val hasGeminiKey = uiState.securitySnapshot.hasGeminiApiKey ||
                        uiState.accessConfig.sharedGeminiKeyEnabled ||
                        uiState.isAdmin
                    Text(
                        text = if (!hasGeminiKey) {
                            "Gemini Key নেই • Settings থেকে Key দিন"
                        } else if (uiState.isSendingChat) {
                            uiState.chatWorkingLabel ?: "Brsti likhche..."
                        } else if (!uiState.isOnline) {
                            "Offline mode"
                        } else {
                            "Online • Direct AI"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (!hasGeminiKey) CrimsonError else palette.textSecondary
                    )
                }

                // + New Conversation pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(44.dp)
                        .neuRaised(cornerRadius = 22.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                        .clickable(onClick = onNewConversation)
                        .padding(horizontal = 12.dp)
                        .testTag("chat_new_session_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New conversation",
                        tint = BrstiRoyalBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BrstiRoyalBlue
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Read aloud icon button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .neuRaised(cornerRadius = 24.dp, elevation = 5.dp, backgroundColor = palette.surfaceElevated)
                        .clickable { onToggleReadAloud(!uiState.settings.readChatRepliesAloud) }
                        .testTag("chat_read_aloud_btn")
                ) {
                    Icon(
                        imageVector = if (uiState.settings.readChatRepliesAloud) {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeOff
                        },
                        contentDescription = "Read replies aloud",
                        tint = if (uiState.settings.readChatRepliesAloud) BrstiRoyalBlue else palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(8.dp))

                // Clear pill button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(44.dp)
                        .neuRaised(cornerRadius = 22.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                        .clickable(onClick = onClearChat)
                        .padding(horizontal = 12.dp)
                        .testTag("chat_clear_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = CrimsonError,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = CrimsonError
                    )
                }
            }

            if (uiState.chatSessions.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    uiState.chatSessions.forEach { session ->
                        val isSelected = session.id == uiState.activeChatSessionId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (isSelected) {
                                        Modifier.background(BrstiRoyalBlue)
                                    } else {
                                        Modifier.neuRaised(
                                            cornerRadius = 18.dp,
                                            elevation = 4.dp,
                                            backgroundColor = palette.surfaceElevated
                                        )
                                    }
                                )
                                .clickable { onSelectConversation(session.id) }
                                .padding(start = 12.dp, top = 6.dp, end = if (uiState.chatSessions.size > 1) 4.dp else 12.dp, bottom = 6.dp)
                                .testTag("chat_session_chip_${session.id}")
                        ) {
                            Text(
                                text = session.title.ifBlank { "New Chat" },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isSelected) Color.White else palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (uiState.chatSessions.size > 1) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteConversation(session.id) }
                                        .testTag("chat_delete_session_btn_${session.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Delete conversation ${session.title}",
                                        tint = if (isSelected) Color.White.copy(alpha = 0.85f) else CrimsonError,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val missingGeminiKey = !uiState.securitySnapshot.hasGeminiApiKey &&
                !uiState.accessConfig.sharedGeminiKeyEnabled &&
                !uiState.isAdmin
            if (missingGeminiKey) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .neuRaised(cornerRadius = 16.dp, elevation = 4.dp, backgroundColor = Color(0xFFFFF1F2))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("chat_missing_gemini_key_banner")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = CrimsonError,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "কথা বলতে আগে Settings থেকে Gemini API Key বসান",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF1A2540),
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
                            .testTag("chat_add_gemini_key_btn")
                    ) {
                        Text(
                            text = "Set Key",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = BrstiRoyalBlue
                        )
                    }
                }
            }

            if (!uiState.chatErrorMessage.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .neuRaised(cornerRadius = 16.dp, elevation = 4.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = uiState.chatErrorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonError,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textSecondary)
                    }
                }
            }

            if (!uiState.chatActionStatus.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .neuRaised(cornerRadius = 16.dp, elevation = 4.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = uiState.chatActionStatus.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldStatus,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissStatus) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = palette.textSecondary)
                    }
                }
            }

            // Messages List
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (uiState.chatMessages.isEmpty()) {
                    item {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 48.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .neuRaised(cornerRadius = 26.dp, elevation = 8.dp, backgroundColor = palette.surfaceElevated)
                                    .padding(24.dp)
                            ) {
                                Text(
                                    text = "Assalamu Alaikum / Hey ${uiState.settings.ownerName}!",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = palette.textPrimary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Brsti Ai se kuch bhi poochho ya photo attach karke edit karao!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }

                items(uiState.chatMessages, key = { it.id }) { msg ->
                    BrstiChatBubble(
                        message = msg,
                        onCopyText = { txt ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Brsti Ai", txt))
                            Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                        },
                        onSaveImage = onSaveChatImage,
                        onShareImage = onShareChatImage,
                        onOpenImageFullscreen = { uriStr -> previewFullImageUri = uriStr }
                    )
                }

                if (uiState.isSendingChat) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .neuRaised(cornerRadius = 20.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = BrstiRoyalBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = uiState.chatWorkingLabel ?: "Brsti jawab likhche...",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            // Optional photo attachment / edit mode strip
            if (attachedUri != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttachmentChip(
                        label = if (attachedMediaType == "VIDEO") "Video attached" else "Photo attached",
                        onClear = {
                            attachedUri = null
                            attachedMediaType = null
                            secondaryPhotoUri = null
                            isPhotoEditMode = false
                        }
                    )
                    if (attachedMediaType != "VIDEO") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (isPhotoEditMode) BrstiRoyalBlue else palette.surfaceElevated
                                )
                                .clickable { isPhotoEditMode = !isPhotoEditMode }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Photo edit mode",
                                tint = if (isPhotoEditMode) Color.White else BrstiRoyalBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPhotoEditMode) "Photo Edit ON" else "Edit Photo",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (isPhotoEditMode) Color.White else palette.textPrimary
                            )
                        }
                        if (isPhotoEditMode) {
                            AttachmentChip(
                                label = if (secondaryPhotoUri != null) "2nd Photo Added" else "+ 2nd Photo",
                                onClick = {
                                    secondaryPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onClear = if (secondaryPhotoUri != null) {
                                    { secondaryPhotoUri = null }
                                } else null
                            )
                        }
                    }
                }
            }

            // Bottom Input Pill Row matching screenshot
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .neuRaised(cornerRadius = 24.dp, elevation = 6.dp, backgroundColor = palette.surfaceElevated)
                        .clickable {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        .testTag("chat_attach_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Attach photo or video",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                NeuPillInput(
                    value = messageDraft,
                    onValueChange = { messageDraft = it },
                    placeholder = if (isPhotoEditMode) "Photo me kya edit karna hai?" else "Message Brsti Ai...",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Spacer(Modifier.width(10.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue)))
                        .clickable(enabled = !uiState.isSendingChat) {
                            val clean = messageDraft.trim()
                            if (clean.isNotEmpty() || attachedUri != null) {
                                onSendChatMessage(
                                    clean.ifBlank { "এই ছবিটি দেখো এবং সুন্দরভাবে বলো বা এডিট করো।" },
                                    attachedUri,
                                    attachedMediaType,
                                    secondaryPhotoUri,
                                    isPhotoEditMode
                                )
                                messageDraft = ""
                                attachedUri = null
                                attachedMediaType = null
                                secondaryPhotoUri = null
                                isPhotoEditMode = false
                            }
                        }
                        .testTag("chat_send_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            BrstiBottomNavBar(
                activeTab = BrstiBottomTab.CHAT,
                isMicActive = uiState.isMicActive,
                onSelectHome = { onTabSelected(BrstiBottomTab.HOME) },
                onSelectScan = { onTabSelected(BrstiBottomTab.SCAN) },
                onToggleMic = onToggleMic,
                onSelectYaadein = { onTabSelected(BrstiBottomTab.YAADEIN) },
                onSelectChat = { onTabSelected(BrstiBottomTab.CHAT) }
            )
        }
    }

    if (!previewFullImageUri.isNullOrBlank()) {
        FullScreenChatPhotoDialog(
            uriString = previewFullImageUri.orEmpty(),
            onDismiss = { previewFullImageUri = null },
            onSave = { onSaveChatImage(previewFullImageUri.orEmpty()) },
            onShare = { onShareChatImage(previewFullImageUri.orEmpty()) }
        )
    }
}

@Composable
private fun AttachmentChip(
    label: String,
    onClick: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null
) {
    val palette = LocalBrstiPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .neuRaised(cornerRadius = 18.dp, elevation = 4.dp, backgroundColor = palette.surfaceElevated)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = palette.textPrimary
        )
        if (onClear != null) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove attachment",
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onClear)
            )
        }
    }
}

@Composable
private fun BrstiChatBubble(
    message: ChatMessageEntity,
    onCopyText: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onShareImage: (String) -> Unit,
    onOpenImageFullscreen: (String) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalBrstiPalette.current
    val isUser = message.isFromUser

    val bubbleBitmap by produceState<Bitmap?>(initialValue = null, message.mediaUri, message.mediaType) {
        val uriStr = message.mediaUri.orEmpty()
        value = if (uriStr.isNotBlank() && message.mediaType != "VIDEO") {
            withContext(Dispatchers.IO) {
                GeminiImageStudio.loadScaledBitmap(context, Uri.parse(uriStr), maxDim = 900)
            }
        } else {
            null
        }
    }

    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .then(
                    if (isUser) {
                        Modifier
                            .clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp))
                            .background(Brush.linearGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue)))
                    } else {
                        Modifier.neuRaised(
                            cornerRadius = 22.dp,
                            elevation = 7.dp,
                            backgroundColor = palette.surfaceElevated
                        )
                    }
                )
                .padding(14.dp)
        ) {
            if (bubbleBitmap != null) {
                Image(
                    bitmap = bubbleBitmap!!.asImageBitmap(),
                    contentDescription = "Chat attachment",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            message.mediaUri?.let(onOpenImageFullscreen)
                        }
                )
                Spacer(Modifier.height(8.dp))
            }

            if (message.text.isNotBlank()) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = if (isUser) Color.White else palette.textPrimary
                )
            }

            if (!isUser) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (!message.mediaUri.isNullOrBlank() && message.mediaType != "VIDEO") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onSaveImage(message.mediaUri) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Save image", tint = BrstiRoyalBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", style = MaterialTheme.typography.labelSmall, color = BrstiRoyalBlue)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onShareImage(message.mediaUri) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share image", tint = BrstiRoyalBlue, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", style = MaterialTheme.typography.labelSmall, color = BrstiRoyalBlue)
                        }
                    }

                    if (message.text.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onCopyText(message.text) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy text",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Copy",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenChatPhotoDialog(
    uriString: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(initialValue = null, uriString) {
        value = withContext(Dispatchers.IO) {
            GeminiImageStudio.loadScaledBitmap(context, Uri.parse(uriString), maxDim = 1800)
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .padding(16.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = "Full image preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                )
            }
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
                Row {
                    IconButton(onClick = onSave) {
                        Icon(Icons.Rounded.Download, contentDescription = "Save", tint = Color.White)
                    }
                    IconButton(onClick = onShare) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color.White)
                    }
                }
            }
        }
    }
}
