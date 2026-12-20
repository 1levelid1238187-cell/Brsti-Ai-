package com.example.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.cloud.BroadcastLinkUtils
import com.example.device.ApkProjectExporter
import com.example.ui.components.configureSafeWebView
import com.example.ui.components.handleWebViewRenderProcessGone
import com.example.ui.components.safeDetachAndDestroy
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiTheme
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldStatus
import com.example.ui.theme.IndigoOutline
import com.example.ui.theme.LavenderMuted
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianDeep
import com.example.ui.theme.WarmGold
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAppBuilderScreen(
    uiState: BrstiUiState,
    onBack: () -> Unit,
    onGenerateApp: (String) -> Unit,
    onResetApp: () -> Unit,
    onPublishLiveWebsite: (title: String, slug: String, html: String) -> Unit = { _, _, _ -> },
    onRefreshHostedSites: () -> Unit = {},
    onDeleteHostedSite: (siteId: String) -> Unit = {},
    onDismissPublishMessage: () -> Unit = {}
) {
    BackHandler { onBack() }

    BrstiTheme(darkTheme = true) {
        val context = LocalContext.current
        val clipboard = LocalClipboardManager.current
        val scope = rememberCoroutineScope()

        var appNameDraft by remember { mutableStateOf("Brsti Web App") }
        var siteSlugDraft by remember { mutableStateOf("") }
        var promptDraft by remember { mutableStateOf("") }
        var statusFeedback by remember { mutableStateOf<String?>(null) }
        var isExportingZip by remember { mutableStateOf(false) }
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var webViewEpoch by remember { mutableIntStateOf(0) }
        var rendererCrashCount by remember { mutableIntStateOf(0) }
        var useSoftwareLayerFallback by remember { mutableStateOf(false) }

        LaunchedEffect(uiState.isAdmin) {
            if (uiState.isAdmin) {
                onRefreshHostedSites()
            }
        }

        val templates = remember {
            listOf(
                "একটি আধুনিক AI Landing Page ও Portfolio ওয়েবসাইট বানাও দারুণ animation সহ",
                "একটি সুন্দর Bangla & English Daily Expense Tracker মোবাইল ওয়েব অ্যাপ বানাও চার্টসহ",
                "একটি আধুনিক E-Commerce ও Product Showcase ওয়েবসাইট বানাও",
                "একটি Interactive Quiz & Study Flashcards ওয়েবসাইট তৈরি করো"
            )
        }

        val voiceLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken = result.data
                    ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    ?.firstOrNull()
                    ?.trim()
                if (!spoken.isNullOrBlank()) {
                    promptDraft = spoken
                    statusFeedback = null
                    onGenerateApp("Create a complete mobile app UI & responsive website inside single HTML5/JS/CSS: $spoken")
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
            statusFeedback = null
            onDismissPublishMessage()
            onGenerateApp("Create a complete mobile app UI & responsive website inside single HTML5/JS/CSS: $clean")
            promptDraft = ""
        }

        fun openUrlExternally(url: String) {
            val safe = BroadcastLinkUtils.normalizeWebsiteUrl(url)
            if (safe.isBlank()) return
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }

        fun shareUrlExternally(title: String, url: String) {
            val safe = BroadcastLinkUtils.normalizeWebsiteUrl(url)
            if (safe.isBlank()) return
            runCatching {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, "$title\n$safe")
                }
                context.startActivity(Intent.createChooser(sendIntent, "Live Website লিংক শেয়ার করুন"))
            }
        }

        Scaffold(
            containerColor = ObsidianDeep,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Admin Web & App Studio",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Admin Only • Google Firebase Live Hosting & APK Export",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldStatus,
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
                                .testTag("admin_app_builder_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                    },
                    actions = {
                        if (uiState.isAdmin) {
                            IconButton(
                                onClick = {
                                    statusFeedback = null
                                    onDismissPublishMessage()
                                    onResetApp()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_app_builder_reset_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Reset Studio",
                                    tint = NeonCyan
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianDeep,
                        titleContentColor = Color.White
                    )
                )
            }
        ) { innerPadding ->
            if (!uiState.isAdmin) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .padding(24.dp)
                ) {
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = CrimsonError, modifier = Modifier.size(44.dp))
                            Text(
                                text = "শুধুমাত্র অ্যাডমিনের জন্য",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "লাইভ ওয়েবসাইট বানানো ও গুগল সার্ভারে পাবলিশ করার সুবিধা কেবল অ্যাডমিনের জন্য সংরক্ষিত।",
                                style = MaterialTheme.typography.bodySmall,
                                color = LavenderMuted
                            )
                            Button(
                                onClick = onBack,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("ফিরে যান")
                            }
                        }
                    }
                }
                return@Scaffold
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = appNameDraft,
                            onValueChange = { appNameDraft = it.take(40) },
                            label = { Text("সাইট / অ্যাপের নাম") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Android, contentDescription = null, tint = EmeraldStatus)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("admin_app_name_input")
                        )
                        OutlinedTextField(
                            value = siteSlugDraft,
                            onValueChange = { raw ->
                                siteSlugDraft = raw.lowercase().replace(Regex("[^a-z0-9-]"), "-").take(40)
                            },
                            label = { Text("Custom URL Slug") },
                            placeholder = { Text("my-site") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Language, contentDescription = null, tint = NeonCyan)
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_site_slug_input")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        templates.forEachIndexed { idx, tpl ->
                            FilterChip(
                                selected = false,
                                onClick = { submitPrompt(tpl) },
                                label = { Text(tpl.take(28) + "…") },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ObsidianCard,
                                    labelColor = NeonCyan
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("admin_app_template_chip_$idx")
                            )
                        }
                    }

                    val bannerErr = uiState.codeStudioError
                    val bannerMsg = uiState.websitePublishMessage ?: statusFeedback ?: uiState.codeStudioStatus
                    if (!bannerErr.isNullOrBlank() || !bannerMsg.isNullOrBlank()) {
                        val isError = !bannerErr.isNullOrBlank() || (bannerMsg?.contains("ব্যর্থ") == true || bannerMsg?.contains("শুধুমাত্র") == true)
                        val accent = if (isError) CrimsonError else EmeraldStatus
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = bannerErr ?: bannerMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Live Published URL Banner
                    val latestSite = uiState.publishedWebsiteResult
                    if (latestSite != null && latestSite.liveUrl.isNotBlank()) {
                        Surface(
                            color = EmeraldStatus.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, EmeraldStatus.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_live_site_banner")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Public, contentDescription = null, tint = EmeraldStatus, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "লাইভ ওয়েবসাইট: ${latestSite.title}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldStatus,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = latestSite.liveUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { openUrlExternally(latestSite.liveUrl) },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldStatus, contentColor = ObsidianDeep),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_live_site_open_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Open", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(latestSite.liveUrl))
                                            statusFeedback = "লাইভ ওয়েবসাইট URL কপি হয়েছে!"
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_live_site_copy_btn")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { shareUrlExternally(latestSite.title, latestSite.liveUrl) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("admin_live_site_share_btn")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    // Live Interactive Preview Stage
                    Surface(
                        color = Color(0xFF060A14),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.2.dp, NeonViolet.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (uiState.codeStudioHtml.isBlank()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Build,
                                        contentDescription = null,
                                        tint = NeonCyan,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        text = "Admin Web & APK Studio",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "ভয়েস বা টেক্সটে বলুন কী ওয়েবসাইট বা অ্যাপ বানাতে চান — তারপর এক ক্লিকে Google Firebase সার্ভারে Live Host করুন অথবা APK প্রজেক্ট এক্সপোর্ট করুন।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LavenderMuted
                                    )
                                }
                            } else if (rendererCrashCount >= 3) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                ) {
                                    Text(
                                        text = "প্রিভিউ রেন্ডারার রিস্টার্ট হয়েছে।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LavenderMuted
                                    )
                                    Spacer(Modifier.height(8.dp))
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
                                                setBackgroundColor(android.graphics.Color.parseColor("#060A14"))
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
                                        update = { wv ->
                                            webViewRef = wv
                                            val tag = uiState.codeStudioHtml.hashCode()
                                            if (wv.tag != tag) {
                                                wv.tag = tag
                                                wv.loadDataWithBaseURL(
                                                    "https://localhost/",
                                                    uiState.codeStudioHtml,
                                                    "text/html",
                                                    "UTF-8",
                                                    null
                                                )
                                            }
                                        },
                                        onRelease = { view ->
                                            if (webViewRef === view) webViewRef = null
                                            view.safeDetachAndDestroy()
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            if (uiState.isGeneratingCode) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.65f))
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(color = NeonCyan)
                                        Spacer(Modifier.height(8.dp))
                                        Text("ওয়েবসাইট ও UI তৈরি হচ্ছে…", color = Color.White)
                                    }
                                }
                            }
                        }
                    }

                    // Primary Admin Host Live Website on Google Firebase Button
                    Button(
                        onClick = {
                            if (uiState.codeStudioHtml.isNotBlank() && !uiState.isPublishingWebsite) {
                                onPublishLiveWebsite(appNameDraft, siteSlugDraft, uiState.codeStudioHtml)
                            }
                        },
                        enabled = uiState.codeStudioHtml.isNotBlank() && !uiState.isPublishingWebsite,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_publish_live_website_btn")
                    ) {
                        if (uiState.isPublishingWebsite) {
                            CircularProgressIndicator(color = ObsidianDeep, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Google সার্ভারে লাইভ হচ্ছে…", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Host Live Website (Google)", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Export APK / Copy Code Row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                if (uiState.codeStudioHtml.isBlank() || isExportingZip) return@Button
                                scope.launch {
                                    isExportingZip = true
                                    ApkProjectExporter.exportAndShareProjectZip(
                                        context = context,
                                        appTitle = appNameDraft,
                                        htmlContent = uiState.codeStudioHtml
                                    ).fold(
                                        onSuccess = { name ->
                                            statusFeedback = "Android APK প্রজেক্ট তৈরি হয়েছে: $name"
                                        },
                                        onFailure = { err ->
                                            statusFeedback = err.localizedMessage ?: "প্রজেক্ট এক্সপোর্ট ব্যর্থ।"
                                        }
                                    )
                                    isExportingZip = false
                                }
                            },
                            enabled = uiState.codeStudioHtml.isNotBlank() && !isExportingZip,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldStatus, contentColor = ObsidianDeep),
                            modifier = Modifier
                                .weight(1.3f)
                                .minimumInteractiveComponentSize()
                                .testTag("admin_export_apk_project_btn")
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isExportingZip) "Exporting…" else "Export APK (.zip)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (uiState.codeStudioHtml.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(uiState.codeStudioHtml))
                                    statusFeedback = "অ্যাপের সম্পূর্ণ সোর্স কোড কপি হয়েছে!"
                                }
                            },
                            enabled = uiState.codeStudioHtml.isNotBlank(),
                            modifier = Modifier
                                .weight(0.9f)
                                .minimumInteractiveComponentSize()
                                .testTag("admin_copy_app_code_btn")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Code", tint = WarmGold, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Code", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (uiState.codeStudioHtml.isBlank()) return@OutlinedButton
                            scope.launch {
                                val safeSlug = appNameDraft.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "brsti_app" }
                                ApkProjectExporter.exportAndShareSingleFile(
                                    context = context,
                                    fileName = "${safeSlug}_index.html",
                                    content = uiState.codeStudioHtml,
                                    mimeType = "text/html"
                                ).fold(
                                    onSuccess = { name ->
                                        statusFeedback = "আলাদা ফাইল এক্সপোর্ট হয়েছে: $name"
                                    },
                                    onFailure = { err ->
                                        statusFeedback = err.localizedMessage ?: "ফাইল এক্সপোর্ট ব্যর্থ।"
                                    }
                                )
                            }
                        },
                        enabled = uiState.codeStudioHtml.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("admin_export_single_html_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Single File (index.html)", maxLines = 1)
                    }

                    // Hosted Live Sites Directory (Admin-Only)
                    Surface(
                        color = ObsidianCard,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, IndigoOutline.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_hosted_sites_card")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "আপনার লাইভ হোস্টেড সাইট (${uiState.publishedWebsites.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onRefreshHostedSites,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("admin_refresh_hosted_sites_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "রিফ্রেশ", tint = NeonCyan)
                                }
                            }

                            if (uiState.publishedWebsites.isEmpty()) {
                                Text(
                                    text = "এখনও কোনো লাইভ সাইট পাবলিশ হয়নি। কোড তৈরি করে 'Host Live Website (Google)' বাটনে চাপ দিন।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LavenderMuted
                                )
                            } else {
                                uiState.publishedWebsites.forEach { site ->
                                    Surface(
                                        color = ObsidianDeep.copy(alpha = 0.75f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, IndigoOutline)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = site.title.ifBlank { site.siteId },
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = site.liveUrl,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldStatus,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = { openUrlExternally(site.liveUrl) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open website", tint = NeonCyan)
                                            }
                                            IconButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(site.liveUrl))
                                                    statusFeedback = "URL কপি হয়েছে: ${site.liveUrl}"
                                                },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy URL", tint = WarmGold)
                                            }
                                            IconButton(
                                                onClick = { onDeleteHostedSite(site.siteId) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete website", tint = CrimsonError)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Voice + Prompt Input Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "কী ওয়েবসাইট বা অ্যাপ বানাতে চান বলুন…")
                            }
                            try {
                                voiceLauncher.launch(intent)
                            } catch (_: ActivityNotFoundException) {
                                statusFeedback = "ফোনে ভয়েস টাইপিং সাপোর্ট করছে না, লিখে পাঠান।"
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(ObsidianCard, RoundedCornerShape(14.dp))
                            .testTag("admin_app_builder_voice_btn")
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Speak app idea", tint = NeonCyan)
                    }

                    OutlinedTextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        placeholder = { Text("কেমন ওয়েবসাইট/অ্যাপ বানাতে চান লিখুন…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitPrompt(promptDraft) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_app_builder_prompt_input")
                    )

                    Button(
                        onClick = { submitPrompt(promptDraft) },
                        enabled = promptDraft.isNotBlank() && !uiState.isGeneratingCode,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = ObsidianDeep),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("admin_app_builder_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Generate App")
                    }
                }
            }
        }
    }
}
