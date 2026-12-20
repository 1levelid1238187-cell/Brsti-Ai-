package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * Configures hardened WebSettings and renderer priority to minimize Chromium renderer crashes
 * and properly handle [WebViewClient.onRenderProcessGone] without terminating the host app.
 */
@SuppressLint("SetJavaScriptEnabled")
fun WebView.configureSafeWebView(
    javaScriptEnabled: Boolean = true,
    domStorageEnabled: Boolean = true,
    useSoftwareLayer: Boolean = false
) {
    settings.javaScriptEnabled = javaScriptEnabled
    settings.domStorageEnabled = domStorageEnabled
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.setGeolocationEnabled(false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
    }
    if (useSoftwareLayer) {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
    }
}

/**
 * Safely detaches the WebView from its parent ViewGroup and destroys it cleanly.
 */
fun WebView.safeDetachAndDestroy() {
    runCatching {
        stopLoading()
        webChromeClient = null
        webViewClient = WebViewClient()
        (parent as? ViewGroup)?.removeView(this)
        clearHistory()
        removeAllViews()
        destroy()
    }
}

/**
 * Handles Chromium renderer process termination gracefully so the host process never crashes.
 */
fun handleWebViewRenderProcessGone(
    view: WebView?,
    @Suppress("UNUSED_PARAMETER") detail: RenderProcessGoneDetail?,
    onRecovered: (crashedView: WebView?) -> Unit
): Boolean {
    view?.safeDetachAndDestroy()
    onRecovered(view)
    return true
}
