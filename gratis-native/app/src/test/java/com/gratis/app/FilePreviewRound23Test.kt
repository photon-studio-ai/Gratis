// ROUND 23 ITEM 1.2 (owner, 2026-01-02): THE MD FILE PREVIEW TEXT IS SELECTABLE IN NORMAL AND CODE VIEW.
//
// The owner's order: "Text must be selectable, in normal AND code view: long press gives blue highlight,
// drag handles, magnifier, and 'Copy / Select all'. Selecting or moving handles must never move the sheet."
//
// The fix wraps the rendered markdown and the code view in a SelectionContainer whose selection colours
// are the platform blue #4286F4 (wash at 40 %), provided from OUTSIDE the container so the wash and the
// handles both take it. A selection drag consumes its changes; GratisSheetHost's wrapper yields on a
// consumed slop, so a selection drag never starts the sheet drag.
package com.gratis.app

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewCodeModeKey
import com.gratis.app.ui.PreviewCodeTextGlyphKey
import com.gratis.app.ui.PreviewCopyPressKey
import com.gratis.app.ui.PreviewCopyShownKey
import com.gratis.app.ui.PreviewSelectableKey
import com.gratis.app.ui.PreviewSelectionArgbKey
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
class FilePreviewRound23Test {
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

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun theNormalAndTheCodeViewAreBothSelectableAndTheSelectionIsBlue() {
        render(textFile())
        assertTrue("rendered view is selectable", exists("preview_file_selectable"))
        val selectable = compose.onNodeWithTag("preview_file_selectable", useUnmergedTree = true)
            .fetchSemanticsNode().config
        assertEquals("the rendered view reports selectable", true, selectable[PreviewSelectableKey])
        assertEquals(
            "the selection highlight is the platform blue #4286F4",
            0xFF4286F4.toInt(), selectable[PreviewSelectionArgbKey],
        )

        // Code view: tap the </> toggle.
        compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("code view is shown", exists("preview_file_content"))
        assertTrue("code view is selectable", exists("preview_code_selectable"))
        val codeSelectable = compose.onNodeWithTag("preview_code_selectable", useUnmergedTree = true)
            .fetchSemanticsNode().config
        assertEquals("the code view reports selectable", true, codeSelectable[PreviewSelectableKey])
        assertEquals(
            "the code view selection highlight is the platform blue #4286F4",
            0xFF4286F4.toInt(), codeSelectable[PreviewSelectionArgbKey],
        )
    }

    @Test
    fun aLongPressSelectionDragNeverMovesTheSheet() {
        render(textFile())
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

    @Test
    fun copyShowsTheGreyPressCircleThenAGreenCheckAndCopiesTheRealFileTextThenReturnsAfterTwoSeconds() {
        render(textFile())
        val copy = compose.onNodeWithTag("preview_copy", useUnmergedTree = true)
        fun state() = copy.fetchSemanticsNode().config
        assertEquals("start: copy icon shown", 0f, state()[PreviewCopyShownKey], 0.01f)
        assertEquals("start: no press circle", 0f, state()[PreviewCopyPressKey], 0.01f)

        // Press and hold: the grey circle press fades in behind the copy icon.
        copy.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(150)
        compose.waitForIdle()
        val pressAlpha = copy.fetchSemanticsNode().config[PreviewCopyPressKey]
        assertTrue("a grey circle press is visible while held (alpha $pressAlpha)", pressAlpha > 0.5f)
        copy.performTouchInput { up() }
        compose.waitForIdle()

        // On tap: the file text goes to the clipboard; the green check grows in over ~180 ms.
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("after tap: the green check is fully shown", 1f, copy.fetchSemanticsNode().config[PreviewCopyShownKey], 0.05f)
        val clipboard = compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals("the REAL file text is on the clipboard", markdown, clipText)

        // After 2 s the copy icon comes back.
        compose.mainClock.advanceTimeBy(2100)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertEquals("after 2 s: back to the copy icon", 0f, copy.fetchSemanticsNode().config[PreviewCopyShownKey], 0.05f)
    }

    @Test
    fun theCodeToggleShowsTheTtTextIconInCodeViewAndHasTheGreyCirclePress() {
        render(textFile())
        val toggle = compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true)
        fun config() = toggle.fetchSemanticsNode().config
        assertEquals("normal view: code mode false", false, config()[PreviewCodeModeKey])
        assertEquals("normal view: </> glyph, not tT", false, config()[PreviewCodeTextGlyphKey])

        // Grey circle press on the code button (same as the copy button).
        toggle.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(150)
        compose.waitForIdle()
        val pressAlpha = toggle.fetchSemanticsNode().config[PreviewCopyPressKey]
        assertTrue("a grey circle press is visible while held (alpha $pressAlpha)", pressAlpha > 0.5f)
        toggle.performTouchInput { up() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // After the tap: code view + the tT text glyph.
        assertEquals("code view: code mode true", true, config()[PreviewCodeModeKey])
        assertEquals("code view: the icon is the tT text glyph", true, config()[PreviewCodeTextGlyphKey])

        // Tap again -> back to the rendered view and the </> glyph.
        toggle.performClick()
        compose.waitForIdle()
        assertEquals("back to rendered: code mode false", false, config()[PreviewCodeModeKey])
        assertEquals("back to rendered: </> glyph again", false, config()[PreviewCodeTextGlyphKey])
    }
}
