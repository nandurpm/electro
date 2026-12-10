package com.electrokit.app.domain

import com.electrokit.app.ui.screens.CircuitSection
import com.electrokit.app.ui.screens.isCircuitScopeUrl
import org.junit.Assert.*
import org.junit.Test

/** Pure URL-policy checks for the embedded first-party website. */
class CircuitScopeOriginTests {
    @Test
    fun integrationEntriesStayOnFirstPartyHttpsOrigin() {
        for (section in CircuitSection.entries) assertTrue(section.url, isCircuitScopeUrl(section.url))
        assertTrue(isCircuitScopeUrl("https://circuitscope.pages.dev:443/electro/#tools"))
    }

    @Test
    fun blocksOtherSchemesOriginsAndCredentials() {
        listOf(
            "http://circuitscope.pages.dev/",
            "https://circuitscope.pages.dev.example.com/",
            "https://example.com/circuitscope.pages.dev/",
            "https://example.com@circuitscope.pages.dev/",
            "https://circuitscope.pages.dev@other.example/",
            "https://circuitscope.pages.dev:8443/",
            "file:///android_asset/index.html",
            "intent://circuitscope.pages.dev/",
            "javascript:void(0)",
        ).forEach { assertFalse(it, isCircuitScopeUrl(it)) }
    }
}
