package com.electrokit.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipDescription
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.electrokit.app.MainActivity
import com.electrokit.app.ui.screens.CircuitScopeNavigationClient
import com.electrokit.app.ui.screens.CircuitScopeReferenceDialog
import com.electrokit.app.ui.screens.configureCircuitScopeImageLoading
import com.electrokit.app.ui.screens.circuitScopeReferenceClip
import com.electrokit.app.ui.screens.circuitScopeReferenceIntent
import com.electrokit.app.ui.screens.openCircuitScopeReference
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Simulated Android callbacks and native dialog; not a live WebView/device test. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CircuitScopeReferenceUiTests {
    /** Drives the native CircuitScope screens under Robolectric. */
    @get:Rule
    val ui = createAndroidComposeRule<MainActivity>()
    private val source = "https://circuitscope.pages.dev/components/photoelectric-sensor/"
    private val target = "https://creativecommons.org/licenses/by-sa/3.0/"

    private fun request(destination: String, main: Boolean = true, gesture: Boolean = true,
                        redirect: Boolean = false, method: String = "GET"): WebResourceRequest =
        object : WebResourceRequest {
            override fun getUrl() = Uri.parse(destination)
            override fun isForMainFrame() = main
            override fun isRedirect() = redirect
            override fun hasGesture() = gesture
            override fun getMethod() = method
            override fun getRequestHeaders(): Map<String, String> = emptyMap()
        }

    @Test
    fun embeddedWebViewAllowsNetworkImagesAndEmbedPlayback() {
        ui.runOnUiThread {
            val webView = WebView(ui.activity)
            try {
                webView.settings.userAgentString =
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A; wv) AppleWebKit/537.36"
                configureCircuitScopeImageLoading(webView)
                assertTrue(webView.settings.loadsImagesAutomatically)
                assertFalse(webView.settings.blockNetworkImage)
                assertFalse(webView.settings.mediaPlaybackRequiresUserGesture)
                // Instagram's embed refuses the default WebView user agent.
                assertEquals(
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP1A) AppleWebKit/537.36",
                    webView.settings.userAgentString,
                )
            } finally {
                webView.destroy()
            }
        }
    }

    @Test
    fun actualNavigationCallbackBlocksExternalAndOnlyOffersEligibleReference() {
        ui.runOnUiThread {
            val offered = mutableListOf<String>()
            val webView = object : WebView(ui.activity) {
                override fun getUrl(): String = source
            }
            val client = CircuitScopeNavigationClient { _, url -> offered.add(url) }
            try {
                assertFalse(client.shouldOverrideUrlLoading(webView, request(source)))
                assertTrue(client.shouldOverrideUrlLoading(webView, request(target)))
                assertEquals(listOf(target), offered)
                offered.clear()
                assertTrue(client.shouldOverrideUrlLoading(webView, request(target, gesture = false)))
                assertTrue(client.shouldOverrideUrlLoading(webView, request(target, main = false)))
                assertTrue(client.shouldOverrideUrlLoading(webView, request(target, redirect = true)))
                assertTrue(client.shouldOverrideUrlLoading(webView, request(target, method = "POST")))
                assertTrue(client.shouldOverrideUrlLoading(webView, request("intent://example.com/#Intent;end")))
                assertTrue(client.shouldOverrideUrlLoading(webView, target))
                assertFalse(client.shouldOverrideUrlLoading(webView, source))
                assertTrue(offered.isEmpty())
            } finally {
                webView.destroy()
            }
        }
    }

    @Test
    fun nativeDialogDoesNothingUntilAnActionIsSelected() {
        var opened = 0
        var copied = 0
        var cancelled = 0
        ui.runOnUiThread {
            ui.activity.setContent {
                MaterialTheme {
                    CircuitScopeReferenceDialog(target, { opened++ }, { copied++ }, { cancelled++ })
                }
            }
        }
        ui.onNodeWithText(target).assertExists()
        ui.runOnIdle { assertEquals(0, opened + copied + cancelled) }
        ui.onNodeWithText("Copy link").performClick()
        ui.runOnIdle { assertEquals(0, opened); assertEquals(1, copied); assertEquals(0, cancelled) }
        ui.onNodeWithText("Open externally").performClick()
        ui.runOnIdle { assertEquals(1, opened); assertEquals(1, copied); assertEquals(0, cancelled) }
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertEquals(1, opened); assertEquals(1, copied); assertEquals(1, cancelled) }
    }

    @Test
    fun cancelDismissesWithoutAnyHandoff() {
        val visible = mutableStateOf(true)
        var actions = 0
        ui.runOnUiThread {
            ui.activity.setContent {
                MaterialTheme {
                    if (visible.value) CircuitScopeReferenceDialog(
                        target, { actions++ }, { actions++ }, { visible.value = false },
                    )
                }
            }
        }
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("External reference").assertDoesNotExist()
        ui.runOnIdle { assertEquals(0, actions) }
    }

    @Test
    fun missingExternalHandlerReturnsFailureInsteadOfCrashing() {
        ui.runOnUiThread {
            val noHandler = object : ContextWrapper(ui.activity) {
                override fun startActivity(intent: Intent) { throw ActivityNotFoundException() }
            }
            assertFalse(openCircuitScopeReference(noHandler, target))
        }
    }

    @Test
    fun intentAndClipboardContainOnlyValidatedReference() {
        val intent = requireNotNull(circuitScopeReferenceIntent(target))
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(target, intent.dataString)
        assertEquals(setOf(Intent.CATEGORY_BROWSABLE), intent.categories)
        assertNull(intent.component)
        assertNull(intent.`package`)
        assertNull(intent.extras)
        assertNull(intent.clipData)
        assertNull(intent.selector)
        assertEquals(0, intent.flags)
        val clip = requireNotNull(circuitScopeReferenceClip(target))
        assertEquals(1, clip.itemCount)
        assertEquals(target, clip.getItemAt(0).text.toString())
        assertNull(clip.getItemAt(0).intent)
        assertNull(clip.getItemAt(0).uri)
        assertTrue(clip.description.hasMimeType("text/plain"))
        assertTrue(clip.description.extras!!.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        for (bad in listOf(source, "http://example.com", "intent://example.com/#Intent;end", "https://user@example.com/")) {
            assertNull(circuitScopeReferenceIntent(bad))
            assertNull(circuitScopeReferenceClip(bad))
        }
    }
}
