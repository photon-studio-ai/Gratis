// ROUND 23 ITEM 1.2 (owner, 2026-01-02): "Selecting or moving handles must never move the sheet."
//
// This is the long-press → selection-drag half of that item, run on API 27 on purpose: from API 28 the
// Compose text selection opens the platform Magnifier, whose PopupWindow/Surface is not implemented in
// Robolectric 4.14 and crashes the sandbox (NPE at Magnifier$InternalPopupWindow.destroy / Surface null,
// CI 53311273791). The selection itself (blue highlight, handles) is the same code path on API 27; the
// magnifier is simply not present there. The selectable/blue assertions on API 34 live in
// FilePreviewRound23Test.
//
// The fix under test: the selection's drag consumes its pointer changes, and GratisSheetHost's wrapper
// drag detector yields when a child consumed the slop (childOwnsSlop) — so dragging a selection or a
// handle never starts the sheet drag.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
@Config(sdk = [27], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewSelectionDragRound23Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)

    private val markdown = (1..40).joinToString("\n\n") {
        "Paragraph $it with enough words to wrap onto a second line inside the file preview body."
    }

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

    @Test
    fun aLongPressSelectionDragNeverMovesTheSheet() {
        render()
        val page = compose.onNodeWithTag("preview_file_page", useUnmergedTree = true)
        assertEquals("resting sheet top y=132", 132f, page.fetchSemanticsNode().boundsInRoot.top, 2f)
        val body = compose.onNodeWithTag("preview_file_content_markdown", useUnmergedTree = true)

        // Long press on the text (past the long-press timeout), then drag down: this is the selection
        // gesture. The selection consumes the drag, so the sheet must not follow the finger.
        body.performTouchInput {
            down(Offset(centerX, 300f))
            advanceEventTime(700)
            moveBy(Offset(0f, 120f), delayMillis = 60)
            moveBy(Offset(0f, 120f), delayMillis = 60)
            moveBy(Offset(0f, 120f), delayMillis = 60)
        }
        compose.waitForIdle()
        val midTop = page.fetchSemanticsNode().boundsInRoot.top
        assertEquals("a selection drag must not move the sheet (top $midTop)", 132f, midTop, 2f)
        // Release and let any spring settle: the sheet is still open at y=132.
        body.performTouchInput { advanceEventTime(200); up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue("the sheet is still open after the selection drag", exists("preview_file_page"))
        assertEquals("the sheet is still at y=132 after the selection drag", 132f, bounds("preview_file_page").top, 2f)
    }
}
