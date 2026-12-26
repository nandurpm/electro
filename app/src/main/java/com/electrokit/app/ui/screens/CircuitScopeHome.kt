package com.electrokit.app.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.draw.clip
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
    LAB("/electro/#tools/simulations", R.string.circuit_lab_title, R.string.circuit_lab_intro),
    ASK("/ask/", R.string.circuit_ask_title, R.string.circuit_ask_intro),
    SITE("/", R.string.circuit_site_title, R.string.circuit_site_intro);

    /** Absolute fixed HTTPS URL for the embedded initial document. */
    val url: String get() = "https://circuitscope.pages.dev$path"
}

/**
 * Keep remote media available in the trusted first-party CircuitScope WebView.
 *
 * Instagram's embed player refuses to load for the default WebView user agent
 * (it contains "; wv"), and a tapped video must be allowed to start without a
 * second gesture inside the embed, so both are adjusted here. This adds no
 * JavaScript bridge or file access; main-frame navigation stays first-party
 * only in the navigation client.
 */
internal fun configureCircuitScopeImageLoading(webView: WebView) {
    webView.settings.loadsImagesAutomatically = true
    webView.settings.blockNetworkImage = false
    webView.settings.mediaPlaybackRequiresUserGesture = false
    webView.settings.userAgentString =
        webView.settings.userAgentString?.replace("; wv", "")
}

private const val CIRCUITSCOPE_WEBVIEW_TAG = "CircuitScopeWebView"

/** Distinguishes internet-dependent content from the bundled workbench. */
@Composable
internal fun ReferenceStatus(label: String, online: Boolean, onHero: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < .35f
    val foreground = when {
        onHero || (!online && dark) -> Color(0xFFA9F4C3)
        online -> scheme.onPrimaryContainer
        else -> Color(0xFF14542D)
    }
    Surface(
        color = when {
            onHero -> Color(0xFF152754)
            online -> scheme.primaryContainer
            dark -> Color(0xFF15452F)
            else -> Color(0xFFD5F5DD)
        },
        contentColor = foreground,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(painterResource(if (online) R.drawable.ic_home_wifi else R.drawable.ic_home_check), null, Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** Compact page heading with an availability badge that wraps at larger font sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReferenceSectionHeading(title: String, subtitle: String, icon: Painter, online: Boolean) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(27.dp), tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
        ReferenceStatus(if (online) "Online services" else "Offline ready", online)
    }
}

/** Full-width shortcut with a consistent visual hierarchy across both tabs. */
@Composable
internal fun ReferenceShortcut(title: String, summary: String, icon: Painter, action: () -> Unit) {
    ElevatedCard(onClick = action, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(9.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp))
        }
    }
}

/** Dedicated CircuitScope tab; its cards open real routes in the app. */
@Composable
internal fun CircuitScopeBrowse(modifier: Modifier, onOpen: (CircuitSection) -> Unit, onLearn: () -> Unit) {
    Box(modifier) {
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize().align(Alignment.TopCenter).testTag("circuitscope_browse"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.circuit_home_explore),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            listOf(
                CircuitSection.COMPONENTS to R.drawable.ic_home_chip,
                CircuitSection.LAB to R.drawable.ic_home_lab,
                CircuitSection.ASK to R.drawable.ic_home_chat,
            ).forEach { (section, icon) ->
                item {
                    ReferenceShortcut(stringResource(section.title), stringResource(section.summary), painterResource(icon)) { onOpen(section) }
                }
            }
            item {
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.fillMaxWidth().clip(shape)
                    .background(Brush.linearGradient(listOf(Color(0xFF0B124C), Color(0xFF2C3AA5))))) {
                    HomeCircuitBackdrop(rememberHomeMotion(), Modifier.matchParentSize())
                    Icon(painterResource(R.drawable.ic_home_chip), null,
                        Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(86.dp),
                        tint = Color(0xFF9EC7FF).copy(alpha = .18f))
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Engineering Learning", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text("Guides, tutorials and practical electronics topics.", color = Color(0xFFE8EDFF), style = MaterialTheme.typography.bodySmall)
                        Button(onLearn, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF152B83))) {
                            Text("Launch")
                        }
                    }
                }
            }
            item {
                val section = CircuitSection.SITE
                ReferenceShortcut(stringResource(section.title), stringResource(section.summary), painterResource(R.drawable.ic_home_web)) { onOpen(section) }
            }
        }
    }
}

/** Persistent native navigation for the first-party website embedded on the Home destination. */
@Composable
internal fun CircuitScopeWebsiteNavigation(
    selected: CircuitSection,
    onSelect: (CircuitSection) -> Unit,
) {
    val sections = listOf(
        Triple(CircuitSection.SITE, R.string.circuit_nav_home, R.drawable.ic_home_globe),
        Triple(CircuitSection.COMPONENTS, R.string.circuit_components_title, R.drawable.ic_home_chip),
        Triple(CircuitSection.LAB, R.string.circuit_nav_electrolab, R.drawable.ic_home_lab),
        Triple(CircuitSection.ASK, R.string.circuit_nav_ask, R.drawable.ic_home_chat),
    )
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("circuitscope_top_navigation"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sections.forEach { (section, label, icon) ->
                FilterChip(
                    selected = selected == section,
                    onClick = { onSelect(section) },
                    label = { Text(stringResource(label), maxLines = 1) },
                    leadingIcon = {
                        Icon(painterResource(icon), null, Modifier.size(18.dp))
                    },
                )
            }
        }
    }
}

// The native app bar owns branding; retain breadcrumbs, lesson navigation, and accessibility content.
private val CIRCUITSCOPE_EMBED_CHROME = """
    (() => {
        if (location.origin !== 'https://circuitscope.pages.dev') return;
        const header = document.querySelector('body > header.shell.top');
        if (header) header.style.setProperty('display', 'none', 'important');
    })()
""".trimIndent()

// The trusted first-party simulations and Ask need scripts, without file access or a bridge.
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun CircuitScopeEmbeddedPage(
    section: CircuitSection,
    close: () -> Unit,
    modifier: Modifier,
    onOpenTools: () -> Unit,
    onOpenLearn: () -> Unit,
) {
    var view by remember(section) { mutableStateOf<WebView?>(null) }
    var busy by remember(section) { mutableStateOf(true) }
    var unavailable by remember(section) { mutableStateOf(false) }
    var attempt by remember(section) { mutableIntStateOf(0) }
    var pendingReference by remember(section, attempt) { mutableStateOf<String?>(null) }
    var customView by remember(section) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(section) {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    val context = LocalContext.current
    fun hideCustomView() {
        val callback = customViewCallback
        customView = null
        customViewCallback = null
        callback?.onCustomViewHidden()
    }
    fun goBack() {
        if (customView != null) { hideCustomView(); return }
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
    Box(modifier) {
    Column(Modifier.fillMaxSize()) {
        if (busy && !unavailable) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (unavailable) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(stringResource(R.string.circuit_offline_message))
                Button(
                    onClick = { unavailable = false; busy = true; attempt++ },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.ui_retry))
                }
                OutlinedButton(onOpenTools, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.circuit_offline_tools))
                }
                OutlinedButton(onOpenLearn, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.circuit_offline_lessons))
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
                        configureCircuitScopeImageLoading(this)
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setSupportMultipleWindows(false)
                        settings.setGeolocationEnabled(false)
                        // The Instagram/YouTube embeds on the trusted first-party
                        // page need third-party cookies to load and play;
                        // main-frame navigation itself remains first-party only.
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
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
                            override fun onPageFinished(webView: WebView, url: String) {
                                if (isCircuitScopeUrl(url) && webView.url?.let(::isCircuitScopeUrl) == true) {
                                    webView.evaluateJavascript(CIRCUITSCOPE_EMBED_CHROME, null)
                                }
                                busy = false
                            }
                            override fun onReceivedError(webView: WebView, request: WebResourceRequest, error: WebResourceError) {
                                Log.w(
                                    CIRCUITSCOPE_WEBVIEW_TAG,
                                    "Load error ${error.errorCode}: ${error.description} for ${request.url}",
                                )
                                if (request.isForMainFrame) { busy = false; unavailable = true }
                            }
                            override fun onReceivedHttpError(webView: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                                Log.w(
                                    CIRCUITSCOPE_WEBVIEW_TAG,
                                    "HTTP ${response.statusCode} ${response.reasonPhrase} for ${request.url}",
                                )
                                if (request.isForMainFrame) { busy = false; unavailable = true }
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(
                                view: View?,
                                callback: CustomViewCallback?,
                            ) {
                                if (view == null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                if (customView != null) hideCustomView()
                                customView = view
                                customViewCallback = callback
                            }
                            override fun onHideCustomView() {
                                hideCustomView()
                            }
                            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                    Log.e(
                                        CIRCUITSCOPE_WEBVIEW_TAG,
                                        "JS error ${message.message()} at ${message.sourceId()}:${message.lineNumber()}",
                                    )
                                }
                                return true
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
                    webView.webChromeClient = null
                    hideCustomView()
                    webView.destroy()
                },
            )
        }
    }
    // Fullscreen HTML5 video (Instagram/YouTube embed) covers the page until
    // the page or the back button exits it through hideCustomView().
    customView?.let { fullscreen ->
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            key(fullscreen) {
                AndroidView(
                    factory = {
                        (fullscreen.parent as? ViewGroup)?.removeView(fullscreen)
                        fullscreen
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
    }
}
