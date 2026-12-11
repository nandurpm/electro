package com.electrokit.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.electrokit.app.R

/**
 * First-party online sections exposed by the native CircuitScope home.
 * @property path Canonical path on the official website.
 * @property title Visible section title.
 * @property summary Short description of what opens in the app.
 */
internal enum class CircuitSection(val path: String, val title: Int, val summary: Int) {
    COMPONENTS("/components/", R.string.circuit_components_title, R.string.circuit_components_intro),
    LAB("/electro/", R.string.circuit_lab_title, R.string.circuit_lab_intro),
    ASK("/ask/", R.string.circuit_ask_title, R.string.circuit_ask_intro),
    SITE("/", R.string.circuit_site_title, R.string.circuit_site_intro);

    /** Absolute fixed HTTPS URL for the embedded initial document. */
    val url: String get() = "https://circuitscope.pages.dev$path"
}

@Composable
internal fun CircuitScopeHome(
    modifier: Modifier,
    onOpen: (CircuitSection) -> Unit,
    onElectro: () -> Unit,
    onLearn: () -> Unit,
) {
    LazyColumn(
        modifier.testTag("circuitscope_home"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.circuit_home_title),
                        Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.circuit_home_intro))
                    Button({ onOpen(CircuitSection.COMPONENTS) }) {
                        Text(stringResource(R.string.circuit_components_title))
                    }
                }
            }
        }
        item {
            Text(stringResource(R.string.circuit_online_section),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        CircuitSection.entries.filter { it != CircuitSection.COMPONENTS }.forEach { section ->
            item {
                CircuitHomeCard(stringResource(section.title), stringResource(section.summary)) { onOpen(section) }
            }
        }
        item {
            Text(stringResource(R.string.circuit_offline_section),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        item { CircuitHomeCard(stringResource(R.string.circuit_offline_tools), stringResource(R.string.circuit_offline_tools_intro), onElectro) }
        item { CircuitHomeCard(stringResource(R.string.circuit_offline_lessons), stringResource(R.string.circuit_offline_lessons_intro), onLearn) }
    }
}

@Composable
private fun CircuitHomeCard(title: String, summary: String, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(summary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// The trusted first-party simulations and Ask need scripts, without file access or a bridge.
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun CircuitScopeEmbeddedPage(section: CircuitSection, close: () -> Unit, modifier: Modifier) {
    var view by remember(section) { mutableStateOf<WebView?>(null) }
    var busy by remember(section) { mutableStateOf(true) }
    var unavailable by remember(section) { mutableStateOf(false) }
    var attempt by remember(section) { mutableIntStateOf(0) }
    var pendingReference by remember(section, attempt) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    fun goBack() {
        if (pendingReference != null) { pendingReference = null; return }
        val browser = view
        if (!unavailable && browser?.canGoBack() == true) browser.goBack() else close()
    }
    fun isCurrentReference(reference: String): Boolean =
        !unavailable && pendingReference == reference && view?.url?.let(::isCircuitScopeUrl) == true
    BackHandler { goBack() }
    if (!unavailable) pendingReference?.let { reference ->
        CircuitScopeReferenceDialog(
            reference = reference,
            onOpen = {
                if (isCurrentReference(reference) && openCircuitScopeReference(context, reference)) pendingReference = null
            },
            onCopy = {
                if (isCurrentReference(reference) && copyCircuitScopeReference(context, reference)) pendingReference = null
            },
            onCancel = { if (pendingReference == reference) pendingReference = null },
        )
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ close() }) { Text(stringResource(R.string.circuit_back_home)) }
        }
        Text(stringResource(section.title), Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        if (busy && !unavailable) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (unavailable) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.circuit_offline_message))
                Button({ unavailable = false; busy = true; attempt++ }) {
                    Text(stringResource(R.string.ui_retry))
                }
            }
        } else key(section, attempt) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("circuitscope_embedded"),
                factory = { context ->
                    WebView(context).apply {
                        // The first-party site needs JavaScript/local storage for simulations and Ask.
                        // No JS bridge, WebView intent dispatch or local file access.
                        // External references are handed off only by explicit native dialog actions.
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setSupportMultipleWindows(false)
                        settings.setGeolocationEnabled(false)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                        webViewClient = object : CircuitScopeNavigationClient({ sourceView, reference ->
                            if (view === sourceView && !unavailable && pendingReference == null) {
                                pendingReference = reference
                            }
                        }) {
                            // Blocks non-first-party main-frame requests, including ordinary navigations
                            // that do not enter shouldOverrideUrlLoading (e.g. HTML form posts).
                            override fun shouldInterceptRequest(webView: WebView, request: WebResourceRequest): WebResourceResponse? =
                                if (request.isForMainFrame && !isCircuitScopeUrl(request.url.toString()))
                                    WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), null)
                                else null
                            override fun onPageStarted(webView: WebView, url: String, favicon: Bitmap?) {
                                pendingReference = null
                                if (!isCircuitScopeUrl(url)) {
                                    webView.stopLoading()
                                    unavailable = true
                                } else busy = true
                            }
                            override fun onPageFinished(webView: WebView, url: String) { busy = false }
                            override fun onReceivedError(webView: WebView, request: WebResourceRequest, error: WebResourceError) {
                                if (request.isForMainFrame) { busy = false; unavailable = true }
                            }
                            override fun onReceivedHttpError(webView: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                if (request.isForMainFrame) { busy = false; unavailable = true }
                            }
                        }
                        view = this
                        loadUrl(section.url)
                    }
                },
                onReset = null,
                onRelease = { webView ->
                    if (view === webView) {
                        pendingReference = null
                        view = null
                    }
                    webView.stopLoading()
                    webView.webViewClient = WebViewClient()
                    webView.destroy()
                },
            )
        }
    }
}
