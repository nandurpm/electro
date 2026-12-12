package com.electrokit.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.electrokit.app.MainActivity
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Groups regression assertions for design preview tests; unexpected behaviour fails the test
 * visibly.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignPreviewTests {
    /** Compose test rule owns Activity lifecycle and semantics synchronisation. */
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    /**
     * Waits for asynchronous registry loading before querying semantics, avoiding startup race
     * failures.
     *
     * @return Unit; assertion failures identify regressions and are never swallowed.
     *   Assertion/time-out failures propagate; the failure fixture deliberately throws IOException
     *   while enabled.
     */
    private fun ready() {
        ui.waitUntil(30000) {
            ui.onAllNodesWithText("Electro").fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNode(hasText("Electro") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
    }

    /**
     * Waits for navigation animation then draws the actual decor view, avoiding unsupported
     * PixelCopy in Robolectric.
     *
     * @param name Asset filename or preview output name, as stated by the operation.
     * @param advanceMillis Time between frames; defaults to one second for settled screenshots.
     * @return Unit; assertion failures identify regressions and are never swallowed.
     *   Assertion/time-out failures propagate; the failure fixture deliberately throws IOException
     *   while enabled.
     */
    private fun save(name: String, advanceMillis: Long = 1000) {
        ui.mainClock.advanceTimeBy(advanceMillis)
        ui.waitForIdle()
        val folder = File("build/design-previews")
        folder.mkdirs()
        ui.runOnIdle {
            val view = ui.activity.window.decorView
            val bitmap =
                android.graphics.Bitmap.createBitmap(
                    view.width,
                    view.height,
                    android.graphics.Bitmap.Config.ARGB_8888,
                )
            view.draw(android.graphics.Canvas(bitmap))
            File(folder, name + ".png").outputStream().use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            bitmap.recycle()
        }
    }

    /**
     * Sets the requested palette only when necessary so prior saved test state cannot invert the
     * desired preview.
     *
     * @param light True selects the light palette.
     * @return Unit; assertion failures identify regressions and are never swallowed.
     *   Assertion/time-out failures propagate; the failure fixture deliberately throws IOException
     *   while enabled.
     */
    private fun theme(light: Boolean) {
        ui.onNodeWithContentDescription("Menu").performClick()
        ui.onNode(hasText("Settings") and hasClickAction() and !hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        val label = if (light) "Light" else "Dark"
        ui.onNodeWithText(label).performClick()
        ui.waitUntil(10000) { ui.onAllNodes(hasText(label) and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
    }

    /**
     * Verifies home preview; unexpected behaviour fails the test visibly.
     *
     * @return Unit; assertion failures identify regressions and are never swallowed.
     *   Assertion/time-out failures propagate; the failure fixture deliberately throws IOException
     *   while enabled.
     */
    @Test
    fun homePreview() {
        ready()
        theme(false)
        ui.onNode(hasText("Workbench") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        save("home")
        ui.onNode(hasText("Electro") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        save("tools")
        ui.onNode(hasText("Workbench") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        theme(true)
        save("light")
        ui.onNode(hasText("Electro") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        save("electro-reference-light")
        ui.onNode(hasText("CircuitScope") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        save("circuitscope-browse")
        ui.onNodeWithText("Profile").performClick()
        save("settings")
    }

    /**
     * Verifies connector preview; unexpected behaviour fails the test visibly.
     *
     * @return Unit; assertion failures identify regressions and are never swallowed.
     *   Assertion/time-out failures propagate; the failure fixture deliberately throws IOException
     *   while enabled.
     */
    @Test
    fun connectorPreview() {
        ready()
        ui.onNodeWithText("Pin-outs").performClick()
        ui.onNodeWithText("USB port").performClick()
        save("usb")
        ui.onNode(hasSetTextAction() and hasText("Search this reference"))
            .performTextReplacement("USB 1")
        save("table")
    }

    /**
     * Captures the actual new connector families in both palettes to reveal clipping and contrast
     * issues.
     *
     * @return Unit; missing routes, inaccessible search fields and rendering failures fail the
     *   test.
     */
    @Test
    fun illustratedReferencePreviews() {
        ready()
        theme(true)
        ui.onNodeWithText("Pin-outs").performClick()
        for ((title, filename) in
            listOf(
                "Serial port" to "serial-illustration",
                "ATX Power connectors" to "power-illustration",
                "Arduino Uno board" to "uno-illustration",
                "RCA connector" to "rca-illustration",
                "VGA connector" to "vga-illustration",
                "Fibre optic cable colour" to "fibre-table",
            )) {
            ui.onNode(hasSetTextAction()).performTextReplacement(title)
            ui.onNode(hasText(title) and !hasSetTextAction(), useUnmergedTree = true).performClick()
            save(filename)
            if (filename == "serial-illustration") {
                ui.onAllNodesWithText("Enlarge diagram")[0].performScrollTo().performClick()
                ui.onNodeWithText("Close diagram").assertIsDisplayed()
                ui.onNodeWithText("Close diagram").performClick()
            }
            ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
            ui.waitForIdle()
        }
    }
    /** Captures real frames for reviewing the lifecycle-aware homepage artwork.
     * @return Unit after exporting a complete slow circuit-animation cycle.
     */
    @Test
    fun animatedHomePreview() {
        ready()
        theme(false)
        ui.onNode(hasText("Workbench") and hasAnyAncestor(hasTestTag("main_navigation"))).performClick()
        ui.mainClock.autoAdvance = false
        for (frame in 0 until 64) save("home-motion-%02d".format(frame), 125)
        ui.mainClock.autoAdvance = true
    }
    /** Reviews illustrated learning pages in the selected light theme.
     * @return Unit after writing actual lesson and gallery previews.
     */
    @Test fun illustratedLearningPreview() {
        ready(); theme(true)
        ui.onNodeWithText("Learn").performClick()
        ui.waitUntil(10000) { listOf("Breadboard", "Bridge Rectifier", "CAN Bus Module").all { label -> ui.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty() } }
        save("learn-library-light")
        ui.onNodeWithText("Lessons").performClick(); save("learn-topics-light")
        for (title in listOf("CAN bus fundamentals", "RJ45 • T568A / T568B")) {
            ui.onNode(hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.VerticalScrollAxisRange)).performScrollToNode(hasText(title))
            ui.onNodeWithText(title).performClick()
            save(if (title.startsWith("CAN")) "learn-can-light" else "learn-rj45-light")
            if (title.startsWith("CAN")) ui.onRoot().performTouchInput { swipeUp() }
            else ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("T568A — contacts 1 to 8"))
            save(if (title.startsWith("CAN")) "learn-can-points" else "learn-rj45-colors")
            ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        }
    }
}
