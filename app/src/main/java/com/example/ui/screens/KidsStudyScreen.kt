package com.example.ui.screens

import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate
import java.util.Locale

private enum class KidsBookTab(val label: String) {
    SWOROBORNO("স্বরবর্ণ (অ–ঔ)"),
    BYANJONBORNO("ব্যঞ্জনবর্ণ (ক–ঁ)"),
    ENGLISH_ABC("English A–Z"),
    NUMBERS("সংখ্যা ১–১০০"),
    BN_POEMS("বাংলা ছড়া"),
    EN_POEMS("English Rhymes"),
    STORIES("গল্প (Stories)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KidsStudyScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableStateOf(KidsBookTab.SWOROBORNO) }
    var activeLetter by remember { mutableStateOf<KidsLetterItem?>(KidsStudyContent.sworoborno.first()) }
    var useEnglishLanguage by rememberSaveable { mutableStateOf(false) }
    var speakingId by remember { mutableStateOf<String?>(null) }

    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val engine = com.example.ai.FallbackVoicePipeline.createPreferredFemaleTts(context) { readyEngine ->
            if (readyEngine != null) {
                ttsHolder[0] = readyEngine
                com.example.ai.FallbackVoicePipeline.applyBestFemaleVoice(
                    engine = readyEngine,
                    languageCode = "bn",
                    desiredPitch = 1.30f,
                    fallbackPitchWhenUnconfirmed = 1.44f,
                    speechRate = 0.92f
                )
                ttsReady = true
            }
        }
        ttsHolder[0] = engine
        onDispose {
            runCatching { ttsHolder[0]?.stop() }
            runCatching { ttsHolder[0]?.shutdown() }
            ttsHolder[0] = null
        }
    }

    fun stopSpeaking() {
        runCatching { ttsHolder[0]?.stop() }
        speakingId = null
    }

    fun speak(text: String, english: Boolean, itemId: String? = null) {
        val engine = ttsHolder[0] ?: return
        if (!ttsReady) return
        runCatching {
            com.example.ai.FallbackVoicePipeline.applyBestFemaleVoice(
                engine = engine,
                languageCode = if (english) "en" else "bn",
                desiredPitch = if (english) 1.26f else 1.30f,
                fallbackPitchWhenUnconfirmed = 1.44f,
                speechRate = if (english) 0.88f else 0.92f
            )
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, itemId ?: "kids_tts_${System.currentTimeMillis()}")
            speakingId = itemId
        }
    }

    Scaffold(
        containerColor = Color(0xFFFFF8EE),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "ছোটদের ডিজিটাল বই",
                            fontWeight = FontWeight.Bold,
                            color = TextNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ট্যাপ করলেই বৃষ্টি পড়ে শোনাবে",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSlate
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            stopSpeaking()
                            onBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("kids_study_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextNavy
                        )
                    }
                },
                actions = {
                    if (speakingId != null) {
                        IconButton(
                            onClick = ::stopSpeaking,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("kids_study_stop_tts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "পড়া থামান",
                                tint = Color(0xFFE53935)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFFFF0D9))
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            // Scrollable Category Tabs
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                KidsBookTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            stopSpeaking()
                            selectedTab = tab
                            activeLetter = when (tab) {
                                KidsBookTab.SWOROBORNO -> KidsStudyContent.sworoborno.first()
                                KidsBookTab.BYANJONBORNO -> KidsStudyContent.byanjonborno.first()
                                KidsBookTab.ENGLISH_ABC -> KidsStudyContent.englishAlphabet.first()
                                else -> null
                            }
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFFF7043),
                            selectedLabelColor = Color.White,
                            containerColor = Color.White,
                            labelColor = TextNavy
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("kids_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Optional language toggle for English Alphabet & Numbers
            if (selectedTab == KidsBookTab.ENGLISH_ABC || selectedTab == KidsBookTab.NUMBERS) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "উচ্চারণ ভাষা:",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextNavy
                    )
                    FilterChip(
                        selected = !useEnglishLanguage,
                        onClick = { useEnglishLanguage = false },
                        label = { Text("বাংলা") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                    FilterChip(
                        selected = useEnglishLanguage,
                        onClick = { useEnglishLanguage = true },
                        label = { Text("English") },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }

            when (selectedTab) {
                KidsBookTab.SWOROBORNO -> LetterGridSection(
                    items = KidsStudyContent.sworoborno,
                    accent = Color(0xFFE91E63),
                    activeItem = activeLetter,
                    showBanglaMeaning = false,
                    onSelect = { item ->
                        activeLetter = item
                        speak(item.speakText, english = false, itemId = item.symbol)
                    }
                )

                KidsBookTab.BYANJONBORNO -> LetterGridSection(
                    items = KidsStudyContent.byanjonborno,
                    accent = Color(0xFF00897B),
                    activeItem = activeLetter,
                    showBanglaMeaning = false,
                    onSelect = { item ->
                        activeLetter = item
                        speak(item.speakText, english = false, itemId = item.symbol)
                    }
                )

                KidsBookTab.ENGLISH_ABC -> LetterGridSection(
                    items = KidsStudyContent.englishAlphabet,
                    accent = Color(0xFF3949AB),
                    activeItem = activeLetter,
                    showBanglaMeaning = true,
                    onSelect = { item ->
                        activeLetter = item
                        val text = if (useEnglishLanguage || item.banglaMeaning.isBlank()) {
                            item.speakText
                        } else {
                            "${item.symbol} for ${item.word}, মানে ${item.banglaMeaning}"
                        }
                        speak(text, english = useEnglishLanguage, itemId = item.symbol)
                    }
                )

                KidsBookTab.NUMBERS -> NumbersGridSection(
                    englishMode = useEnglishLanguage,
                    onTapNumber = { item ->
                        val text = if (useEnglishLanguage) {
                            "${item.value}, ${item.englishWord}"
                        } else {
                            "${item.bengaliDigit}, ${item.bengaliWord}"
                        }
                        speak(text, english = useEnglishLanguage, itemId = "num_${item.value}")
                    }
                )

                KidsBookTab.BN_POEMS -> PoemStoryListSection(
                    entries = KidsStudyContent.bengaliPoems,
                    accent = Color(0xFF8E24AA),
                    speakingId = speakingId,
                    onPlayToggle = { entry ->
                        if (speakingId == entry.id) {
                            stopSpeaking()
                        } else {
                            speak("${entry.title}। ${entry.body}", english = false, itemId = entry.id)
                        }
                    }
                )

                KidsBookTab.EN_POEMS -> PoemStoryListSection(
                    entries = KidsStudyContent.englishPoems,
                    accent = Color(0xFF1E88E5),
                    speakingId = speakingId,
                    onPlayToggle = { entry ->
                        if (speakingId == entry.id) {
                            stopSpeaking()
                        } else {
                            speak("${entry.title}. ${entry.body}", english = true, itemId = entry.id)
                        }
                    }
                )

                KidsBookTab.STORIES -> PoemStoryListSection(
                    entries = KidsStudyContent.stories,
                    accent = Color(0xFF2E7D32),
                    speakingId = speakingId,
                    onPlayToggle = { entry ->
                        if (speakingId == entry.id) {
                            stopSpeaking()
                        } else {
                            val moralSuffix = if (entry.moral.isNotBlank()) {
                                if (entry.isEnglish) " Moral of the story: ${entry.moral}"
                                else " গল্পের শিক্ষা: ${entry.moral}"
                            } else ""
                            speak("${entry.title}। ${entry.body}$moralSuffix", english = entry.isEnglish, itemId = entry.id)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun LetterGridSection(
    items: List<KidsLetterItem>,
    accent: Color,
    activeItem: KidsLetterItem?,
    showBanglaMeaning: Boolean,
    onSelect: (KidsLetterItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (activeItem != null) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.55f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clickable { onSelect(activeItem) }
                    .testTag("kids_featured_letter_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = activeItem.symbol,
                        fontSize = 52.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${activeItem.emoji}  ${activeItem.word}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextNavy
                        )
                        if (showBanglaMeaning && activeItem.banglaMeaning.isNotBlank()) {
                            Text(
                                text = "বাংলা অর্থ: ${activeItem.banglaMeaning}",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = activeItem.line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSlate
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "পড়ে শোনাও",
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(items, key = { it.symbol }) { item ->
                val isSelected = activeItem?.symbol == item.symbol
                Surface(
                    color = if (isSelected) accent.copy(alpha = 0.14f) else Color.White,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) accent else Color(0xFFE7DEC9)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { onSelect(item) }
                        .testTag("kids_letter_${item.symbol}")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = item.symbol,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = accent
                        )
                        Text(
                            text = item.emoji,
                            fontSize = 20.sp
                        )
                        Text(
                            text = item.word,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TextNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumbersGridSection(
    englishMode: Boolean,
    onTapNumber: (KidsNumberItem) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 78.dp),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(KidsStudyContent.numbers1To100, key = { it.value }) { item ->
            val accent = if (item.value % 2 == 0) BrstiRoyalBlue else Color(0xFFEF6C00)
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable { onTapNumber(item) }
                    .testTag("kids_number_${item.value}")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                ) {
                    Text(
                        text = if (englishMode) item.value.toString() else item.bengaliDigit,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                    Text(
                        text = if (englishMode) item.englishWord else item.bengaliWord,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun PoemStoryListSection(
    entries: List<KidsPoemOrStory>,
    accent: Color,
    speakingId: String?,
    onPlayToggle: (KidsPoemOrStory) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(entries, key = { it.id }) { entry ->
            val isPlaying = speakingId == entry.id
            Surface(
                color = if (isPlaying) accent.copy(alpha = 0.08f) else NeuSurfaceElevated,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(if (isPlaying) 2.dp else 1.dp, accent.copy(alpha = if (isPlaying) 0.85f else 0.35f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("kids_story_card_${entry.id}")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = entry.emoji, fontSize = 28.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextNavy
                            )
                            Text(
                                text = entry.authorOrTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                        Icon(
                            imageVector = if (entry.moral.isBlank()) Icons.Rounded.MenuBook else Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = accent.copy(alpha = 0.65f)
                        )
                    }

                    Text(
                        text = entry.body,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                        color = TextNavy
                    )

                    if (entry.moral.isNotBlank()) {
                        Surface(
                            color = EmeraldStatus.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (entry.isEnglish) "Moral: ${entry.moral}" else "শিক্ষা: ${entry.moral}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF1B5E20),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onPlayToggle(entry) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPlaying) Color(0xFFE53935) else accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("kids_play_${entry.id}")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isPlaying) "পড়া থামান (Stop)" else "বৃষ্টি পড়ে শোনাও (Play)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
