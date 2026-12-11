package com.electrokit.app.ui.screens

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** A WebView navigation callback may offer a reference, but never dispatch an external intent. */
internal open class CircuitScopeNavigationClient(
    private val offerReference: (WebView, String) -> Unit,
) : WebViewClient() {
    /**
     * Allows first-party navigation and offers eligible external references for manual review.
     * @param webView the embedded CircuitScope view and current page.
     * @param request the requested navigation, including frame and user-gesture metadata.
     * @return true to block WebView navigation, false to allow it on the first-party origin.
     */
    override fun shouldOverrideUrlLoading(webView: WebView, request: WebResourceRequest): Boolean {
        val destination = request.url.toString()
        if (isCircuitScopeUrl(destination)) return false
        externalCircuitScopePrompt(
            source = webView.url,
            destination = destination,
            mainFrame = request.isForMainFrame,
            userGesture = request.hasGesture(),
            redirect = request.isRedirect,
            method = request.method,
        )?.let { offerReference(webView, it) }
        // Every non-first-party navigation stays blocked, including eligible references.
        return true
    }

    /**
     * Handles legacy navigation without offering an external reference prompt.
     * @param webView the embedded view invoking the legacy callback.
     * @param url the requested navigation destination.
     * @return true to block destinations outside the first-party origin.
     */
    override fun shouldOverrideUrlLoading(webView: WebView, url: String): Boolean =
        !isCircuitScopeUrl(url)
}
