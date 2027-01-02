// ROUND 23 PART 2 (owner, 2026-01-02): SHEET DRAG — FILE PREVIEW.
//
// The owner's order:
//  - "Now, scrolling and releasing closes the preview. It must not."
//  - "While the text is scrolled down, drags only scroll. Scroll momentum reaching the top must STOP
//    there and never move the sheet."
//  - "The sheet moves only for a new finger drag that starts at the text top, or on the header."
//  - "It follows the finger 1:1 while held."
//  - "On release it SPRINGS BACK, unless it was dragged more than 50% of its height, or quickly
//    flicked down on the header."
//  - "Test: fast fling up and down 20 times. The sheet must never move or close."
//
// The fix is in GratisSheetHost (restricted mode: drag permission decided at touch-down; momentum
// never moves the sheet; flick close only from the header) and FileSheetPreview (contentAtTop).
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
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
class SheetDragRound23Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val markdown = (1..40).joinToString("\n\n") {
        "Paragraph $it with enough words to wrap onto a second line inside the file preview body."
    }

    private val opened = mutableStateOf(true)

    private fun textFile() = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = "long-notes-file.md", mimeType = "text/markdown",
        bytes = markdown.toByteArray(), typeLabel = "MD", textContent = markdown,
    )

    private fun render() {
        opened.value = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened.value) {
                        AttachmentPreviewOverlay(item = textFile(), onDismiss = { opened.value = false })
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun scrollY(node: SemanticsNodeInteraction): Float =
        node.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun body() = compose.onNodeWithTag("preview_file_content_markdown", useUnmergedTree = true)
    private fun header() = compose.onNodeWithTag("preview_file_header", useUnmergedTree = true)
    private fun page() = compose.onNodeWithTag("preview_file_page", useUnmergedTree = true)

    private fun settle(ms: Int = 600) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(ms.toLong())
        compose.waitForIdle()
    }

    @Test
    fun fastFlingUpAndDownTwentyTimesNeverMovesOrClosesTheFileSheet() {
        render()
        assertEquals("resting sheet top y=132", 132f, bounds("preview_file_page").top, 2f)

        // 20 fast flings alternating up (scroll down) and down (momentum back toward the top). Each
        // down-fling starts while the text is scrolled (the previous up-fling scrolled it down), so
        // it may only scroll; the momentum that reaches the top must stop there.
        var flings = 0
        repeat(10) {
            // Fling UP: the text scrolls down.
            body().performTouchInput {
                down(Offset(centerX, centerY))
                repeat(5) { moveBy(Offset(0f, -90f), delayMillis = 8) }
                up()
            }
            flings++
            settle(150)
            val topUp = bounds("preview_file_page").top
            assertEquals("after fling #$flings (up) the sheet must not move (top $topUp)", 132f, topUp, 2f)
            assertTrue("after fling #$flings (up) the preview must still be open", exists("preview_file_page"))

            // Fling DOWN: momentum scrolls the text back toward the top; the sheet must never move.
            body().performTouchInput {
                down(Offset(centerX, centerY))
                repeat(5) { moveBy(Offset(0f, 90f), delayMillis = 8) }
                up()
            }
            flings++
            settle(150)
            val topDown = bounds("preview_file_page").top
            assertEquals(
                "after fling #$flings (down) the sheet must not move (top $topDown, scroll ${scrollY(body())})",
                132f, topDown, 2f,
            )
            assertTrue("after fling #$flings (down) the preview must still be open", exists("preview_file_page"))
        }
        assertEquals("20 flings were performed", 20, flings)
        settle(600)
        assertEquals("the sheet is still at y=132 at rest", 132f, bounds("preview_file_page").top, 2f)
        assertTrue("the preview is still open after 20 flings", exists("preview_file_page"))
    }

    @Test
    fun aHeaderDragFollowsTheFingerSpringsBackAndClosesPastHalfTheHeight() {
        render()
        val rest = bounds("preview_file_page").top
        val headerOffset = bounds("preview_file_header").top - rest

        // Drag DOWN on the header 300 px and hold: the sheet follows 1:1.
        header().performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 150f), delayMillis = 60)
            moveBy(Offset(0f, 150f), delayMillis = 60)
            advanceEventTime(300)
        }
        settle(100)
        val dragged = bounds("preview_file_page").top
        assertTrue("the header drag moves the sheet 1:1 (top $dragged for 300 px)", dragged in rest + 250f..rest + 350f)
        assertEquals("the header stays on the sheet", dragged + headerOffset, bounds("preview_file_header").top, 1.5f)

        // Release slowly (held): a short drag SPRINGS BACK to y=132.
        header().performTouchInput { up() }
        settle(600)
        assertEquals("a short header drag springs back to y=132", 132f, bounds("preview_file_page").top, 2f)
        assertTrue("the preview is still open after the spring back", exists("preview_file_page"))

        // Drag DOWN on the header past 50 % of the sheet's height (sheet height 2268 -> half 1134 px).
        header().performTouchInput {
            down(Offset(centerX, centerY))
            repeat(7) { moveBy(Offset(0f, 200f), delayMillis = 80) }
            advanceEventTime(300)
        }
        settle(100)
        val longTop = bounds("preview_file_page").top
        assertTrue("pulled past half the sheet height (top $longTop)", longTop > 132f + 1134f)
        header().performTouchInput { up() }
        settle(600)
        assertTrue("dragged past 50 % of its height the preview closes", !exists("preview_file_page"))
        assertTrue("onDismiss was called for the drag close", !opened.value)
    }

    @Test
    fun aQuickFlickDownOnTheHeaderClosesThePreview() {
        render()
        header().performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 120f), delayMillis = 8)
            moveBy(Offset(0f, 120f), delayMillis = 8)
            up()
        }
        settle(600)
        assertTrue("a quick flick down on the header closes the preview", !exists("preview_file_page"))
        assertTrue("onDismiss was called for the flick close", !opened.value)
    }

    @Test
    fun aTextDragAtTheTopMovesTheSheetAndAFlickThereSpringsBack() {
        render()
        assertEquals("the text starts at its top", 0f, scrollY(body()), 1f)
        val rest = bounds("preview_file_page").top

        // NEW finger drag that starts at the text top: the sheet follows the finger 1:1.
        body().performTouchInput {
            down(Offset(centerX, 300f))
            moveBy(Offset(0f, 150f), delayMillis = 60)
            moveBy(Offset(0f, 150f), delayMillis = 60)
            advanceEventTime(300)
        }
        settle(100)
        val dragged = bounds("preview_file_page").top
        assertTrue("a text-at-top drag moves the sheet 1:1 (top $dragged for 300 px)", dragged in rest + 250f..rest + 350f)

        // Slow release: SPRINGS BACK (not closed).
        body().performTouchInput { up() }
        settle(600)
        assertEquals("a short text-at-top drag springs back to y=132", 132f, bounds("preview_file_page").top, 2f)
        assertTrue("still open after the text-at-top spring back", exists("preview_file_page"))

        // A FAST flick down on the text at its top is NOT a header flick: it must SPRING BACK.
        body().performTouchInput {
            down(Offset(centerX, 300f))
            moveBy(Offset(0f, 140f), delayMillis = 8)
            moveBy(Offset(0f, 140f), delayMillis = 8)
            up()
        }
        compose.waitForIdle()
        val flickTop = if (exists("preview_file_page")) bounds("preview_file_page").top else -1f
        val flickOpened = opened.value
        val flickScroll = if (exists("preview_file_content_markdown")) scrollY(body()) else -1f
        settle(700)
        println("FLICK23 mid top=$flickTop opened=$flickOpened scroll=$flickScroll after exists=${exists("preview_file_page")}")
        assertTrue(
            "a flick down on the text at the top must NOT close the preview " +
                "(mid top=$flickTop, opened mid=$flickOpened, scroll=$flickScroll, opened now=${opened.value}; " +
                "last=${com.gratis.app.ui.SheetGestureTrace.last})",
            exists("preview_file_page"),
        )
        assertEquals("it springs back to y=132", 132f, bounds("preview_file_page").top, 2f)
    }
}
