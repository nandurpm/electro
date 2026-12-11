package com.electrokit.app.ui.screens

import java.net.URI

/** Top-level navigation is limited to the one first-party HTTPS origin. */
internal fun isCircuitScopeUrl(raw: String): Boolean {
    val url = runCatching { URI(raw) }.getOrNull() ?: return false
    return url.scheme.equals("https", ignoreCase = true) &&
        url.host.equals("circuitscope.pages.dev", ignoreCase = true) &&
        url.rawUserInfo == null && (url.port == -1 || url.port == 443)
}

/**
 * Validate an external HTTPS reference for display, copying or external handoff only.
 * This is not an allowlist for WebView loads, or an assertion that the destination is trusted.
 * Preserve escaped path/query/fragment data, display ASCII (including punycode), and reject
 * ambiguous authorities, credentials, unusual ports and excessively long destinations.
 */
internal fun externalCircuitScopeReference(raw: String): String? {
    if (raw.length > 4096 || isCircuitScopeUrl(raw)) return null
    val url = runCatching { URI(raw) }.getOrNull() ?: return null
    if (!url.scheme.equals("https", ignoreCase = true) || url.isOpaque || url.rawUserInfo != null) return null
    val host = url.host ?: return null
    val authority = when (url.port) {
        -1 -> host
        443 -> "$host:443"
        else -> return null
    }
    if (!authority.equals(url.rawAuthority, ignoreCase = true)) return null
    val ascii = url.toASCIIString()
    if (ascii.length > 4096) return null
    // Android intent scheme matching is case-sensitive; retain the remaining encoded URI.
    return "https" + ascii.substring(url.scheme.length)
}

/** Offer a native prompt only for an eligible GET navigation from the first-party page. */
internal fun externalCircuitScopePrompt(
    source: String?,
    destination: String,
    mainFrame: Boolean,
    userGesture: Boolean,
    redirect: Boolean,
    method: String,
): String? {
    if (source == null || !isCircuitScopeUrl(source) || !mainFrame || !userGesture || redirect || method != "GET") return null
    return externalCircuitScopeReference(destination)
}
