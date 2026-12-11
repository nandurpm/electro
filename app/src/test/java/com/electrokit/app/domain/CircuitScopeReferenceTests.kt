package com.electrokit.app.domain

import com.electrokit.app.ui.screens.externalCircuitScopePrompt
import com.electrokit.app.ui.screens.externalCircuitScopeReference
import com.electrokit.app.ui.screens.isCircuitScopeUrl
import org.junit.Assert.*
import org.junit.Test

/** External handoff is distinct from the existing first-party WebView origin policy. */
class CircuitScopeReferenceTests {
    private val source = "https://circuitscope.pages.dev/components/photoelectric-sensor/"
    private val references = listOf(
        "https://www.ia.omron.com/data_pdf/guide/43/photoelectric_tg_e_8_2.pdf",
        "https://www.ia.omron.com/support/guide/43/explanation_of_terms.html",
        "https://commons.wikimedia.org/wiki/File:Photoelectric_sensor.jpg",
        "https://creativecommons.org/licenses/by-sa/3.0/",
        "https://www.instagram.com/circuitscope.tech/",
    )

    @Test
    fun actualReferencesAreOfferedButNeverEmbedded() {
        for (reference in references) {
            assertFalse(reference, isCircuitScopeUrl(reference))
            assertEquals(reference, externalCircuitScopeReference(reference))
            assertEquals(reference, externalCircuitScopePrompt(source, reference, true, true, false, "GET"))
        }
    }

    @Test
    fun rejectsUnsafeSchemesAuthoritiesAndPorts() {
        listOf(
            "http://example.com/", "javascript:alert(1)", "file:///etc/passwd",
            "content://example.com/item", "intent://example.com/#Intent;end", "data:text/html,hello",
            "mailto:test@example.com", "tel:1234", "//example.com/", "https:example.com",
            "https:///example.com/", "https://user@example.com/", "https://example.com@evil.example/",
            "https://example.com:8443/", "https://example.com:/", "https://example.com:0443/",
            "https://exa%6dple.com/", "https://example.com\\@evil.example/", "https://example.com/\n",
            "https://example.com/" + "a".repeat(4096),
            "https://circuitscope.pages.dev/", "https://circuitscope.pages.dev:443/",
        ).forEach { assertNull(it, externalCircuitScopeReference(it)) }
    }

    @Test
    fun canonicalizesSchemeAndDisplayWithoutDroppingUrlData() {
        assertEquals("https://example.com:443/a%20b?q=%2F#part", externalCircuitScopeReference("HTTPS://example.com:443/a%20b?q=%2F#part"))
        assertEquals("https://example.com/%E2%80%AE", externalCircuitScopeReference("https://example.com/\u202e"))
        val lookalike = "https://circuitscope.pages.dev.example.com/"
        assertFalse(isCircuitScopeUrl(lookalike))
        assertEquals(lookalike, externalCircuitScopeReference(lookalike))
    }

    @Test
    fun nonUserNonMainFrameRedirectPostAndUntrustedSourceNeverOfferPrompt() {
        val target = references.first()
        assertNull(externalCircuitScopePrompt(source, target, false, true, false, "GET"))
        assertNull(externalCircuitScopePrompt(source, target, true, false, false, "GET"))
        assertNull(externalCircuitScopePrompt(source, target, true, true, true, "GET"))
        assertNull(externalCircuitScopePrompt(source, target, true, true, false, "POST"))
        assertNull(externalCircuitScopePrompt(null, target, true, true, false, "GET"))
        assertNull(externalCircuitScopePrompt("https://evil.example/", target, true, true, false, "GET"))
        assertNull(externalCircuitScopePrompt("https://circuitscope.pages.dev:8443/", target, true, true, false, "GET"))
        assertNull(externalCircuitScopePrompt(source, source, true, true, false, "GET"))
    }
}
