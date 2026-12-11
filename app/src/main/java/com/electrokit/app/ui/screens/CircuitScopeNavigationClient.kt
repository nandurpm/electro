package com.electrokit.app.ui.screens

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/** A WebView navigation callback may offer a reference, but never dispatch an external intent. */
internal open class CircuitScopeNavigationClient(
    private val offerReference: (WebView, String) -> Unit,
) : WebViewClient() {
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

    // The deprecated callback lacks gesture/frame/redirect information; it never offers a prompt.
    override fun shouldOverrideUrlLoading(webView: WebView, url: String): Boolean =
        !isCircuitScopeUrl(url)
}
