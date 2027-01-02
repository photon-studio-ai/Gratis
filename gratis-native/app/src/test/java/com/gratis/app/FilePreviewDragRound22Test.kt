// ROUND 22 ITEM A1 (owner, 2026-12-31): THE FILE PREVIEW SHEET IS ONE RIGID LAYER.
//
// THE BUG: while the sheet was dragged down (and while it sprang back) the grey page moved ~2x as far
// as the header and text, so the X / name / icons were clipped by the sheet's top edge.
//
// THE FIX: the sheet is the fixed-height box translated by ONE layout offset (no heightFollowsTop, no
// layoutAtFullHeight wrapper), and the sheet's own drag detector yields whenever the nested scroll
// connection of the scrollable markdown owns the gesture (so one gesture never moves the sheet twice).
// The tests below drag on the header (the sheet follows the finger 1:1, the page / header / name / body
// keep the same offset from the sheet top on the drag frame, and a short drag springs back to y=132),
// and drag on scrolled text (the text scrolls first and the sheet stays at y=132).
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewDragRound22Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val markdown = (1..40).joinToString("\n\n") {
        "Paragraph $it with enough words to wrap onto a second line inside the file preview body."
    }

    private fun textFile(content: String = markdown) = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = "long-notes-file.md", mimeType = "text/markdown",
        bytes = content.toByteArray(), typeLabel = "MD", textContent = content,
    )

    private fun render(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = item, onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** The scrollable body's current scroll offset in px, read from its own scroll semantics. */
    private fun scrollY(node: SemanticsNodeInteraction): Float =
        node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    @Test
    fun theFileSheetDragMovesTheBackgroundHeaderAndTextAsOneLayer() {
        render(textFile())
        assertTrue("the file sheet must be open", exists("preview_file_page"))
        val restSheet = bounds("preview_file_page").top
        assertEquals("resting sheet top y=132", 132f, restSheet, 2f)
        val headerOffset = bounds("preview_file_header").top - restSheet
        val nameOffset = bounds("preview_name").top - restSheet
        val bodyOffset = bounds("preview_file_content_markdown").top - restSheet

        // Drag DOWN on the header (a non-scrollable area) and hold the finger at +300 px.
        compose.onNodeWithTag("preview_file_header", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 150f))
            moveBy(Offset(0f, 150f))
        }
        compose.waitForIdle()
        val draggedSheet = bounds("preview_file_page").top
        val moved = draggedSheet - restSheet
        println("A1 drag: sheet moved $moved px for a 300 px finger drag")
        assertTrue(
            "the sheet follows the finger 1:1, not 2x (moved $moved for 300 px)",
            moved in 250f..350f,
        )
        assertEquals(
            "header stays at the same offset from the sheet top",
            headerOffset, bounds("preview_file_header").top - draggedSheet, 1.5f,
        )
        assertEquals(
            "name stays at the same offset from the sheet top",
            nameOffset, bounds("preview_name").top - draggedSheet, 1.5f,
        )
        assertEquals(
            "body stays at the same offset from the sheet top",
            bodyOffset, bounds("preview_file_content_markdown").top - draggedSheet, 1.5f,
        )

        // Release: a short drag springs back to y=132. The finger HOLDs still before lifting (the
        // sheet's release rules: a fast swipe down closes, a held short drag springs back).
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        compose.onNodeWithTag("preview_file_header", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals("a short drag springs back to y=132", 132f, bounds("preview_file_page").top, 2f)
        assertEquals(
            "header is back at its rest offset",
            headerOffset, bounds("preview_file_header").top - 132f, 1.5f,
        )
    }

    // ROUND 23 PART 2 (owner, 2026-01-02): a drag that starts on SCROLLED text only scrolls. Even
    // when the scroll reaches the top in the SAME gesture, the sheet must NOT start moving — the
    // sheet moves only for a NEW finger drag that starts at the top (or on the header).
    @Test
    fun aDragOnScrolledTextOnlyScrollsAndTheSheetNeverMoves() {
        render(textFile())
        val page = compose.onNodeWithTag("preview_file_page", useUnmergedTree = true)
        val body = compose.onNodeWithTag("preview_file_content_markdown", useUnmergedTree = true)

        // Scroll the text down a little with a slow upward drag on the body; the sheet stays at y=132.
        body.performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, -150f), delayMillis = 200)
            moveBy(Offset(0f, -150f), delayMillis = 200)
            advanceEventTime(400)
        }
        compose.waitForIdle()
        assertEquals("the sheet stayed at y=132 while the text scrolled", 132f, page.fetchSemanticsNode().boundsInRoot.top, 2f)
        val scrolled = scrollY(body)
        assertTrue("the text must be scrolled down before the drag (scroll $scrolled)", scrolled > 50f)

        // Drag DOWN on the scrolled text: the text scrolls back first; the sheet must not move.
        body.performTouchInput { moveBy(Offset(0f, 100f), delayMillis = 150) }
        compose.waitForIdle()
        val afterFirst = scrollY(body)
        assertTrue(
            "the text scrolled back down first (scroll $scrolled -> $afterFirst)",
            afterFirst < scrolled - 20f,
        )
        assertEquals(
            "the sheet must NOT move while the text can still scroll back",
            132f, page.fetchSemanticsNode().boundsInRoot.top, 2f,
        )

        // Keep dragging down in the SAME gesture: the text reaches its top and the scroll STOPS
        // there; the sheet must not move in this gesture (it needs a NEW drag that starts at the top).
        body.performTouchInput {
            repeat(7) { moveBy(Offset(0f, 120f), delayMillis = 120) }
            advanceEventTime(400)
        }
        compose.waitForIdle()
        assertEquals("the text is back at its top", 0f, scrollY(body), 1f)
        val movedTop = page.fetchSemanticsNode().boundsInRoot.top
        assertEquals(
            "the sheet must NOT move when scrolled text reaches the top in the same gesture (sheet top $movedTop)",
            132f, movedTop, 2f,
        )
        // Release: the sheet is still open and at y=132 (nothing closed it).
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        body.performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals("the sheet stays open at y=132 after the scrolled drag", 132f, page.fetchSemanticsNode().boundsInRoot.top, 2f)
    }
}
