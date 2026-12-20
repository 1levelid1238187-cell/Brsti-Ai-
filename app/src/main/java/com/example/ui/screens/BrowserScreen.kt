package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.cloud.BroadcastLinkUtils
import com.example.ui.components.BrstiScreenBackground
import com.example.ui.components.BrstiTopBar
import com.example.ui.components.NeuGradientButton
import com.example.ui.components.configureSafeWebView
import com.example.ui.components.handleWebViewRenderProcessGone
import com.example.ui.components.neuRaised
import com.example.ui.components.safeDetachAndDestroy
import com.example.ui.state.BrstiUiState
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.LocalBrstiPalette

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    uiState: BrstiUiState,
    initialUrl: String? = null,
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSummarizePageInChat: (title: String, url: String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val palette = LocalBrstiPalette.current

    val sub = uiState.securitySnapshot.subscription
    val defaultUrl = remember(initialUrl, sub.websiteUrl) {
        val candidate = initialUrl?.takeIf { it.isNotBlank() } ?: sub.websiteUrl.ifBlank { "https://www.google.com" }
        normalizeBrowserInput(candidate)
    }

    var addressInput by remember { mutableStateOf(defaultUrl) }
    var currentUrl by remember { mutableStateOf(defaultUrl) }
    var pageTitle by remember { mutableStateOf("Brsti Ai Browser") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewEpoch by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var useSoftwareLayerFallback by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.safeDetachAndDestroy()
            webViewRef = null
        }
    }

    fun navigateToInput(raw: String) {
        val target = normalizeBrowserInput(raw)
        if (target.isNotBlank()) {
            focusManager.clearFocus()
            addressInput = target
            currentUrl = target
            rendererCrashCount = 0
            webViewRef?.loadUrl(target) ?: run { webViewEpoch += 1 }
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    val quickLinks = remember(sub.websiteUrl, sub.customLinks) {
        buildList {
            if (sub.websiteUrl.isNotBlank()) {
                add("Brsti Portal" to BroadcastLinkUtils.normalizeWebsiteUrl(sub.websiteUrl))
            }
            sub.customLinks.forEach { item ->
                val norm = BroadcastLinkUtils.normalizeWebsiteUrl(item.url)
                if (norm.isNotBlank()) add(item.label.ifBlank { "Link" } to norm)
            }
            add("Google" to "https://www.google.com")
            add("Wikipedia" to "https://en.wikipedia.org")
        }.distinctBy { it.second }
    }

    BrstiScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            BrstiTopBar(
                title = "AI Browser",
                isBack = true,
                onLeftClick = onBack,
                onBellClick = onOpenNotifications,
                unreadNotifCount = uiState.unreadNotificationsCount
            )

            // Address + Navigation bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { webViewRef?.let { if (it.canGoBack()) it.goBack() } },
                        enabled = canGoBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browser_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = if (canGoBack) palette.textPrimary else palette.textMuted
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.let { if (it.canGoForward()) it.goForward() } },
                        enabled = canGoForward,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browser_forward_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (canGoForward) palette.textPrimary else palette.textMuted
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .neuRaised(cornerRadius = 22.dp, elevation = 5.dp)
                    ) {
                        TextField(
                            value = addressInput,
                            onValueChange = { addressInput = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "Search or enter URL...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textMuted
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = BrstiRoyalBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (addressInput.isNotBlank()) {
                                    IconButton(onClick = { addressInput = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear URL",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { navigateToInput(addressInput) }),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("browser_url_input")
                        )
                    }

                    IconButton(
                        onClick = {
                            if (rendererCrashCount >= 3) {
                                rendererCrashCount = 0
                                webViewEpoch += 1
                            } else {
                                webViewRef?.let { if (it.isAttachedToWindow && isLoading) it.stopLoading() else it.reload() }
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("browser_reload_btn")
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                            contentDescription = if (isLoading) "Stop" else "Reload",
                            tint = BrstiRoyalBlue
                        )
                    }
                }

                // Bookmarks & Dynamic Admin Links strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    quickLinks.forEach { (label, linkUrl) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .neuRaised(cornerRadius = 18.dp, elevation = 4.dp)
                                .clickable { navigateToInput(linkUrl) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = BrstiRoyalBlue,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = BrstiRoyalBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            // WebView viewport
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
            ) {
                if (rendererCrashCount >= 3) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = "Browser view paused after renderer recovery.",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary
                        )
                        Button(
                            onClick = {
                                rendererCrashCount = 0
                                useSoftwareLayerFallback = true
                                webViewEpoch += 1
                            },
                            modifier = Modifier.testTag("browser_recover_btn")
                        ) {
                            Text("Reload Browser")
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
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }

                                        override fun onReceivedTitle(view: WebView?, title: String?) {
                                            if (!title.isNullOrBlank()) pageTitle = title
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            val safe = BroadcastLinkUtils.normalizeWebsiteUrl(target)
                                            return safe.isBlank()
                                        }

                                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                            isLoading = true
                                            if (!url.isNullOrBlank()) {
                                                currentUrl = url
                                                addressInput = url
                                            }
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoading = false
                                            if (!url.isNullOrBlank()) {
                                                currentUrl = url
                                                addressInput = url
                                            }
                                            canGoBack = view?.canGoBack() == true
                                            canGoForward = view?.canGoForward() == true
                                        }

                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?
                                        ): Boolean = handleWebViewRenderProcessGone(view, detail) { crashed ->
                                            if (webViewRef === crashed) webViewRef = null
                                            isLoading = false
                                            useSoftwareLayerFallback = true
                                            rendererCrashCount += 1
                                            webViewEpoch += 1
                                        }
                                    }
                                    webViewRef = this
                                    loadUrl(currentUrl)
                                }
                            },
                            update = { view ->
                                webViewRef = view
                            },
                            onRelease = { view ->
                                if (webViewRef === view) webViewRef = null
                                view.safeDetachAndDestroy()
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("browser_webview")
                        )
                    }
                }
            }

            // Bottom AI Summarize Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                NeuGradientButton(
                    text = "Summarize Page with Brsti Ai",
                    onClick = { onSummarizePageInChat(pageTitle, currentUrl) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_summarize_btn")
                )
            }
        }
    }
}

internal fun normalizeBrowserInput(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "https://www.google.com"
    val lower = trimmed.lowercase()
    if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("file:") || lower.startsWith("content:")) {
        return "https://www.google.com"
    }
    if (lower.startsWith("http://") || lower.startsWith("https://")) {
        return BroadcastLinkUtils.normalizeWebsiteUrl(trimmed).ifBlank { "https://www.google.com" }
    }
    if (!trimmed.contains(" ") && trimmed.contains(".")) {
        return BroadcastLinkUtils.normalizeWebsiteUrl("https://$trimmed").ifBlank { "https://www.google.com" }
    }
    return "https://www.google.com/search?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
}
