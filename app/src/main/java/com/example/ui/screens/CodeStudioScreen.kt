package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.speech.RecognizerIntent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.configureSafeWebView
import com.example.ui.components.handleWebViewRenderProcessGone
import com.example.ui.components.safeDetachAndDestroy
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeStudioScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onGenerateCodeEffect: (String) -> Unit,
    onSavePreviewBitmap: (Bitmap) -> Unit,
    onResetStudio: () -> Unit,
    onClearMessages: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var promptDraft by remember { mutableStateOf("") }
    var localFeedback by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewEpoch by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var useSoftwareLayerFallback by remember { mutableStateOf(false) }

    val starterPrompts = remember {
        listOf(
            "নিয়ন হার্ট অ্যানিমেশন",
            "রঙিন ফায়ারওয়ার্কস শো",
            "গ্লোয়িং তারা ও চাঁদের আকাশ",
            "সাইবার ডিজিটাল রেইন"
        )
    }

    val voicePromptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                promptDraft = spoken
                localFeedback = null
                onGenerateCodeEffect(spoken)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.safeDetachAndDestroy()
            webViewRef = null
        }
    }

    fun submitPrompt(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty() || uiState.isGeneratingCode) return
        localFeedback = null
        onGenerateCodeEffect(clean)
        promptDraft = ""
    }

    Scaffold(
        containerColor = ObsidianDeep,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "কোড ও প্রিভিউ স্টুডিও",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "লিখে বা ভয়েসে বলুন, লাইভ ইফেক্ট দেখুন ও সেভ করুন",
                            style = MaterialTheme.typography.labelSmall,
                            color = LavenderMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("code_studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            localFeedback = null
                            onResetStudio()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("code_studio_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "রিসেট",
                            tint = NeonCyan
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianDeep,
                    titleContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Explanation / Status / Error Banner
            val bannerError = uiState.codeStudioError
            val bannerStatus = localFeedback ?: uiState.codeStudioStatus
            val bannerNote = uiState.codeStudioExplanation
            AnimatedVisibility(
                visible = !bannerError.isNullOrBlank() || !bannerStatus.isNullOrBlank() || bannerNote.isNotBlank()
            ) {
                val accent = when {
                    !bannerError.isNullOrBlank() -> CrimsonError
                    !bannerStatus.isNullOrBlank() -> EmeraldStatus
                    else -> NeonCyan
                }
                val textToShow = bannerError ?: bannerStatus ?: bannerNote
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = textToShow,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!bannerError.isNullOrBlank() || !bannerStatus.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    localFeedback = null
                                    onClearMessages()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_close),
                                    tint = LavenderMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Side-by-Side Split Workspace: Left = Code, Right = Live Preview
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // LEFT PANE: Live Generated Code
                Surface(
                    color = Color(0xFF0A0817),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianCard.copy(alpha = 0.9f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                tint = NeonViolet,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "কোড",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    if (uiState.codeStudioHtml.isNotBlank()) {
                                        clipboard.setText(AnnotatedString(uiState.codeStudioHtml))
                                        localFeedback = "কোড ক্লিপবোর্ডে কপি হয়েছে!"
                                    }
                                },
                                enabled = uiState.codeStudioHtml.isNotBlank(),
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("code_studio_copy_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "কোড কপি করুন",
                                    tint = if (uiState.codeStudioHtml.isNotBlank()) NeonCyan else LavenderMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        ) {
                            if (uiState.codeStudioHtml.isBlank()) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = "এখানে বৃষ্টির লেখা HTML/CSS/Canvas কোড লাইভ উঠবে…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LavenderMuted,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                SelectionContainer {
                                    Text(
                                        text = uiState.codeStudioHtml,
                                        color = Color(0xFFB7F3FF),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(rememberScrollState())
                                            .horizontalScroll(rememberScrollState())
                                            .testTag("code_studio_code_text")
                                    )
                                }
                            }
                        }
                    }
                }

                // RIGHT PANE: Live Interactive WebView Preview + Save to Gallery
                Surface(
                    color = Color(0xFF080514),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianCard.copy(alpha = 0.9f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "প্রিভিউ",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val wv = webViewRef ?: return@Button
                                    val w = wv.width
                                    val h = wv.height
                                    if (w > 0 && h > 0) {
                                        runCatching {
                                            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                            val canvas = Canvas(bitmap)
                                            wv.draw(canvas)
                                            onSavePreviewBitmap(bitmap)
                                        }.onFailure {
                                            localFeedback = "প্রিভিউ ক্যাপচার করা যায়নি।"
                                        }
                                    }
                                },
                                enabled = uiState.codeStudioHtml.isNotBlank() && webViewRef != null && !uiState.isGeneratingCode,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldStatus,
                                    contentColor = ObsidianDeep
                                ),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 8.dp,
                                    vertical = 4.dp
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("code_studio_save_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "গ্যালারিতে সেভ",
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "সেভ",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            if (uiState.codeStudioHtml.isBlank()) {
                                Text(
                                    text = "নিচে লিখে বা ভয়েসে বলুন:\n\"নিয়ন হার্ট অ্যানিমেশন বানাও\"\n\"রঙিন ফায়ারওয়ার্কস দাও\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(12.dp)
                                )
                            } else if (rendererCrashCount >= 3) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Text(
                                        text = "প্রিভিউ রেন্ডারার রিকভার হয়েছে",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LavenderMuted,
                                        textAlign = TextAlign.Center
                                    )
                                    Button(
                                        onClick = {
                                            rendererCrashCount = 0
                                            useSoftwareLayerFallback = true
                                            webViewEpoch += 1
                                        }
                                    ) {
                                        Text("পুনরায় লোড")
                                    }
                                }
                            } else {
                                key(webViewEpoch) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                configureSafeWebView(
                                                    javaScriptEnabled = true,
                                                    domStorageEnabled = true,
                                                    useSoftwareLayer = useSoftwareLayerFallback
                                                )
                                                setBackgroundColor(android.graphics.Color.parseColor("#080514"))
                                                webViewClient = object : WebViewClient() {
                                                    override fun shouldOverrideUrlLoading(
                                                        view: WebView?,
                                                        request: WebResourceRequest?
                                                    ): Boolean = true

                                                    override fun onRenderProcessGone(
                                                        view: WebView?,
                                                        detail: RenderProcessGoneDetail?
                                                    ): Boolean = handleWebViewRenderProcessGone(view, detail) { crashed ->
                                                        if (webViewRef === crashed) webViewRef = null
                                                        useSoftwareLayerFallback = true
                                                        rendererCrashCount += 1
                                                        webViewEpoch += 1
                                                    }
                                                }
                                                webViewRef = this
                                            }
                                        },
                                        update = { view ->
                                            webViewRef = view
                                            if (view.tag != uiState.codeStudioHtml) {
                                                view.tag = uiState.codeStudioHtml
                                                view.loadDataWithBaseURL(
                                                    "https://localhost/",
                                                    uiState.codeStudioHtml,
                                                    "text/html",
                                                    "utf-8",
                                                    null
                                                )
                                            }
                                        },
                                        onRelease = { view ->
                                            if (webViewRef === view) webViewRef = null
                                            view.safeDetachAndDestroy()
                                        },
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("code_studio_webview")
                                    )
                                }
                            }

                            if (uiState.isGeneratingCode) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(ObsidianDeep.copy(alpha = 0.72f))
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(
                                            color = NeonCyan,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "বৃষ্টি কোড লিখছে…",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = NeonCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick Starter Effect Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                starterPrompts.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { submitPrompt(preset) },
                        label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ObsidianCard,
                            labelColor = WarmGold
                        )
                    )
                }
            }

            // Bottom Dual Prompt Bar (Typing + Voice)
            Surface(
                color = ObsidianCard.copy(alpha = 0.96f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, IndigoOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "বৃষ্টিকে বলুন কী ইফেক্ট বানাতে হবে")
                            }
                            try {
                                voicePromptLauncher.launch(intent)
                            } catch (_: ActivityNotFoundException) {
                                localFeedback = "এই ফোনে স্পিচ-টু-টেক্সট পাওয়া যায়নি—লিখে পাঠান।"
                            }
                        },
                        enabled = !uiState.isGeneratingCode,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("code_studio_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "ভয়েসে ইফেক্ট বলুন",
                            tint = NeonMagenta
                        )
                    }

                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it.take(600) },
                        placeholder = {
                            Text(
                                text = "ইফেক্টের কথা লিখুন বা মাইকে বলুন…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 2,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitPrompt(promptDraft) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("code_studio_prompt_input")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = { submitPrompt(promptDraft) },
                        enabled = !uiState.isGeneratingCode && promptDraft.isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("code_studio_send_button")
                    ) {
                        if (uiState.isGeneratingCode) {
                            CircularProgressIndicator(
                                color = NeonCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "কোড ও প্রিভিউ তৈরি করুন",
                                tint = if (promptDraft.isNotBlank()) NeonCyan else LavenderMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
