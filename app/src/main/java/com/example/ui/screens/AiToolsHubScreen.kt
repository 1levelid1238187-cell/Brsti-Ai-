package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuCardContainer
import com.example.ui.components.NeuPillInput
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.LocalBrstiPalette
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonMagenta
import com.example.ui.theme.WarmGold

enum class AiToolAction {
    OPEN_CHAT,
    OPEN_VOICE,
    OPEN_BROWSER,
    OPEN_PHOTO_VISION,
    OPEN_DOCUMENTS,
    OPEN_CODE_STUDIO,
    PROMPT_IN_CHAT
}

data class BrstiAiToolSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val action: AiToolAction,
    val promptTemplate: String = ""
)

@Composable
fun AiToolsHubScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenPhotoAssistant: () -> Unit,
    onOpenDocuments: () -> Unit,
    onOpenCodeStudio: () -> Unit,
    onRunToolPrompt: (String) -> Unit,
    onOpenLicense: () -> Unit = {}
) {
    BackHandler { onBack() }
    val palette = LocalBrstiPalette.current
    var searchQuery by remember { mutableStateOf("") }

    val allTools = remember {
        listOf(
            BrstiAiToolSpec(
                id = "ai_chat",
                title = "AI Chat",
                subtitle = "Multi-session Bengali & English smart chat",
                icon = Icons.AutoMirrored.Rounded.Chat,
                accent = BrstiRoyalBlue,
                action = AiToolAction.OPEN_CHAT
            ),
            BrstiAiToolSpec(
                id = "ai_voice",
                title = "AI Voice",
                subtitle = "Live hands-free voice assistant",
                icon = Icons.Rounded.Mic,
                accent = EmeraldStatus,
                action = AiToolAction.OPEN_VOICE
            ),
            BrstiAiToolSpec(
                id = "ai_search",
                title = "AI Search",
                subtitle = "Fast web-style answers & facts",
                icon = Icons.Rounded.Search,
                accent = NeonCyan,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Amar ekta subject search kore clear bullet-point facts dao:"
            ),
            BrstiAiToolSpec(
                id = "ai_browser",
                title = "AI Browser",
                subtitle = "Browse web & summarize any page",
                icon = Icons.Rounded.Language,
                accent = BrstiSkyBlue,
                action = AiToolAction.OPEN_BROWSER
            ),
            BrstiAiToolSpec(
                id = "ai_image_gen",
                title = "AI Image Generation",
                subtitle = "Create & edit stunning artwork",
                icon = Icons.Rounded.Brush,
                accent = NeonMagenta,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Ekta sundor artistic image prompt ba photo concept toiri koro:"
            ),
            BrstiAiToolSpec(
                id = "ai_writing",
                title = "AI Writing",
                subtitle = "Emails, captions, essays & stories",
                icon = Icons.Rounded.EditNote,
                accent = BrstiRoyalBlue,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Ekta professional Bengali + English article ba email likhe dao:"
            ),
            BrstiAiToolSpec(
                id = "ai_coding",
                title = "AI Coding",
                subtitle = "Live UI preview, Kotlin, Python & HTML",
                icon = Icons.Rounded.Code,
                accent = EmeraldStatus,
                action = AiToolAction.OPEN_CODE_STUDIO
            ),
            BrstiAiToolSpec(
                id = "ai_research",
                title = "AI Research",
                subtitle = "Deep topic breakdown & comparisons",
                icon = Icons.Rounded.Psychology,
                accent = NeonCyan,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Ei topic-er upor deep research report ar pros/cons banao:"
            ),
            BrstiAiToolSpec(
                id = "ai_documents",
                title = "AI Documents",
                subtitle = "Smart notes, timers & quick docs",
                icon = Icons.Rounded.Description,
                accent = WarmGold,
                action = AiToolAction.OPEN_DOCUMENTS
            ),
            BrstiAiToolSpec(
                id = "ai_photo_assistant",
                title = "AI Photo Assistant",
                subtitle = "Analyze & edit photos with face lock",
                icon = Icons.Rounded.AutoFixHigh,
                accent = NeonMagenta,
                action = AiToolAction.OPEN_PHOTO_VISION
            ),
            BrstiAiToolSpec(
                id = "ai_study",
                title = "AI Study Assistant",
                subtitle = "Step-by-step tutor, quizzes & notes",
                icon = Icons.Rounded.School,
                accent = BrstiRoyalBlue,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Aaj amake ekta tough study topic sohoj bhabe example diye bujhao:"
            ),
            BrstiAiToolSpec(
                id = "ai_music",
                title = "AI Music Assistant",
                subtitle = "Lyrics, chords & playlist ideas",
                icon = Icons.Rounded.MusicNote,
                accent = NeonMagenta,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Amar mood-er jonno ganer playlist ba notun song lyrics likhe dao:"
            ),
            BrstiAiToolSpec(
                id = "ai_journal",
                title = "AI Journal",
                subtitle = "Reflect on your day & mood log",
                icon = Icons.Rounded.AutoAwesome,
                accent = EmeraldStatus,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Amar aajker chhoto ekta positive daily journal entry toiri koro."
            ),
            BrstiAiToolSpec(
                id = "ai_weather",
                title = "AI Weather",
                subtitle = "Today's forecast & outfit tips",
                icon = Icons.Rounded.WbSunny,
                accent = WarmGold,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Aajker mausam (weather) ar ki dress pora bhalo hobe bolo."
            ),
            BrstiAiToolSpec(
                id = "ai_daily_planner",
                title = "AI Daily Planner",
                subtitle = "Time-blocked schedule & goals",
                icon = Icons.Rounded.CalendarMonth,
                accent = BrstiSkyBlue,
                action = AiToolAction.PROMPT_IN_CHAT,
                promptTemplate = "Aajker jonno amar sokal theke raat porjonto smart daily routine baniye dao."
            )
        )
    }

    val filteredTools = remember(allTools, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) allTools
        else allTools.filter {
            it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
        }
    }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "15 AI Tools",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Brsti Ai Power Suite • 15 Intelligent Tools",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(10.dp))
                NeuPillInput(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "Search 15 AI tools...",
                    modifier = Modifier.testTag("tools_hub_search_input")
                )
            }

            Spacer(Modifier.height(10.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(filteredTools, key = { it.id }) { tool ->
                    val sub = uiState.securitySnapshot.subscription
                    val featureKey = when {
                        tool.action == AiToolAction.OPEN_BROWSER -> "browser"
                        tool.action == AiToolAction.OPEN_PHOTO_VISION || tool.id == "ai_image_gen" -> "photo_edit"
                        else -> "ai_tools"
                    }
                    val isLocked = !uiState.isAdmin && (sub.isFeatureLocked("ai_tools") || sub.isFeatureLocked(featureKey))
                    NeuCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable {
                                if (isLocked) {
                                    onOpenLicense()
                                } else {
                                    when (tool.action) {
                                        AiToolAction.OPEN_CHAT -> onOpenChat()
                                        AiToolAction.OPEN_VOICE -> onOpenVoice()
                                        AiToolAction.OPEN_BROWSER -> onOpenBrowser()
                                        AiToolAction.OPEN_PHOTO_VISION -> onOpenPhotoAssistant()
                                        AiToolAction.OPEN_DOCUMENTS -> onOpenDocuments()
                                        AiToolAction.OPEN_CODE_STUDIO -> onOpenCodeStudio()
                                        AiToolAction.PROMPT_IN_CHAT -> onRunToolPrompt(tool.promptTemplate)
                                    }
                                }
                            }
                            .testTag("tool_card_${tool.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tool.accent.copy(alpha = 0.16f))
                            ) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = tool.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (isLocked) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Premium Locked",
                                    tint = WarmGold,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isLocked) "Premium • Tap to activate" else tool.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLocked) WarmGold else palette.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
