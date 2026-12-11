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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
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
    LAB("/electro/#tools/simulations", R.string.circuit_lab_title, R.string.circuit_lab_intro),
    FEATURED("/electro/#tools/simulations/rc-step", R.string.circuit_dash_feature_title, R.string.circuit_dash_feature_note),
    ASK("/ask/", R.string.circuit_ask_title, R.string.circuit_ask_intro),
    SITE("/", R.string.circuit_site_title, R.string.circuit_site_intro);

    /** Absolute fixed HTTPS URL for the embedded initial document. */
    val url: String get() = "https://circuitscope.pages.dev$path"
}

/** Native dashboard built from Compose, with no network dependencies until a route opens. */
@Composable
internal fun CircuitScopeHome(
    modifier: Modifier,
    onOpen: (CircuitSection) -> Unit,
    onElectro: () -> Unit,
    onLearn: () -> Unit,
) {
    BoxWithConstraints(modifier) {
        val columns = if (maxWidth >= 360.dp && LocalDensity.current.fontScale < 1.45f) 2 else 1
        val shortcuts = listOf(
            DashboardShortcut(R.string.circuit_components_title, R.string.circuit_dash_parts, Icons.Default.List, 0) { onOpen(CircuitSection.COMPONENTS) },
            DashboardShortcut(R.string.circuit_dash_simulations, R.string.circuit_dash_lab, Icons.Default.PlayArrow, 1) { onOpen(CircuitSection.LAB) },
            DashboardShortcut(R.string.circuit_dash_lessons, R.string.circuit_dash_learn, Icons.Default.Info, 2, onLearn),
            DashboardShortcut(R.string.circuit_dash_tools, R.string.circuit_dash_electro, Icons.Default.Build, 3, onElectro),
        )
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize().align(Alignment.TopCenter).testTag("circuitscope_home"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                OutlinedCard(onClick = { onOpen(CircuitSection.ASK) }, modifier = Modifier.fillMaxWidth().testTag("circuit_home_ask")) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.circuit_dash_ask), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(20.dp))
                    }
                }
            }
            item { CircuitFeature { onOpen(CircuitSection.FEATURED) } }
            item {
                Text(stringResource(R.string.circuit_dash_workspace), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            shortcuts.chunked(columns).forEach { row ->
                item {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { item -> DashboardTile(item, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
    }
}

/**
 * Describes one entry in the native quick-access grid.
 * @property title Localized shortcut label.
 * @property description Localized brief description or availability cue.
 * @property icon Decorative icon shown beside the label.
 * @property tone Index selecting a theme palette pair for the badge.
 * @property action Destination opened when the card is selected.
 */
private data class DashboardShortcut(
    val title: Int,
    val description: Int,
    val icon: ImageVector,
    val tone: Int,
    val action: () -> Unit,
)

@Composable
private fun DashboardTile(item: DashboardShortcut, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val (badge, ink) = when (item.tone) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.tertiaryContainer to colors.onTertiaryContainer
        2 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    ElevatedCard(onClick = item.action, modifier = modifier, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = badge, contentColor = ink) {
                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                    Icon(item.icon, null, Modifier.size(21.dp))
                }
            }
            Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(stringResource(item.description), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun CircuitFeature(open: () -> Unit) {
    val bright = Color(0xFF93F5E2)
    val paper = Color(0xFFF2F8FF)
    Card(
        modifier = Modifier.fillMaxWidth().testTag("circuit_home_feature"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C192C), contentColor = paper),
    ) {
        Column(
            Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF0C192C), Color(0xFF173B51))))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.circuit_dash_feature_label), color = bright,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.circuit_dash_feature_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            CircuitTrace(Modifier.fillMaxWidth().height(66.dp), bright)
            Text(stringResource(R.string.circuit_dash_feature_note), style = MaterialTheme.typography.bodyMedium)
            Button(
                open, colors = ButtonDefaults.buttonColors(containerColor = bright, contentColor = Color(0xFF082925)),
            ) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(20.dp))
                Spacer(Modifier.width(7.dp))
                Text(stringResource(R.string.circuit_dash_launch))
            }
        }
    }
}

/** Stylized input step and RC charging response on a scope grid; decorative, not calibrated. */
@Composable
private fun CircuitTrace(modifier: Modifier, accent: Color) {
    Canvas(modifier) {
        val step = size.width / 12f
        for (column in 0..12) {
            val x = column * step
            drawLine(accent.copy(alpha = 0.15f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        }
        for (row in 0..4) {
            val y = size.height * row / 4f
            drawLine(accent.copy(alpha = 0.15f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        val edge = size.width * 0.20f
        val bottom = size.height * 0.80f
        val top = size.height * 0.20f
        val input = Path().apply {
            moveTo(0f, bottom)
            lineTo(edge, bottom)
            lineTo(edge, top)
            lineTo(size.width, top)
        }
        val output = Path().apply {
            moveTo(0f, bottom)
            lineTo(edge, bottom)
            for (point in 1..60) {
                val t = point / 60f
                val y = top + (bottom - top) * kotlin.math.exp(-4f * t)
                lineTo(edge + (size.width - edge) * t, y)
            }
        }
        drawPath(input, Color(0xFFA8BDE7), style = Stroke(1.dp.toPx()))
        drawPath(output, accent.copy(alpha = 0.22f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        drawPath(output, accent, style = Stroke(2.25.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
internal fun CircuitScopeBrowse(modifier: Modifier, onOpen: (CircuitSection) -> Unit) {
    LazyColumn(
        modifier.testTag("circuitscope_browse"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.circuit_dash_browse), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        listOf(CircuitSection.COMPONENTS, CircuitSection.LAB, CircuitSection.ASK, CircuitSection.SITE).forEach { section ->
            item {
                OutlinedCard(onClick = { onOpen(section) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(section.title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(section.summary), style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                    }
                }
            }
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
            TextButton({ close() }) { Text(stringResource(R.string.circuit_dash_back)) }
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
