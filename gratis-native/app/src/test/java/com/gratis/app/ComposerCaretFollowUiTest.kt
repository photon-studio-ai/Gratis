// P1 — THE CARET MUST BE DRAWN AT THE CURSOR, NOT AT AN OLD POSITION.
//
// The owner's recording 1000438068, frames 1014–1068: the box showed 7 short lines "Hi" while the caret
// blinked at x 276 px, y 1227–1292 px — the end of the long line he had just deleted. It only moved when he
// tapped the text (frame 1074). The cause was two things:
//   1. the caret read `textLayout`, a state written inside the field's MEASURE pass by `onTextLayout`, so the
//      draw used the layout of the text BEFORE the deletion; and
//   2. the caret's vertical position assumed the field's internal scroll (`composerCaretTopPx` subtracts
//      "cursor line + 1 - 7" lines) instead of reading the real scroll offset, so a finger scroll moved the
//      words but not the caret.
//
// The fix measured the caret's layout IN COMPOSITION from the current text and width, and draws the caret
// inside the field's own `Modifier.verticalScroll(textScroll)`, so the bar shares the text's coordinates.
// The drawn rect is published through `ComposerCaretRectKey` (a semantics value, no pixels to guess at).
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP
import com.gratis.app.ui.COMPOSER_PLACEHOLDER_SP
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.ComposerCaretRectKey
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerCaretFollowUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false
    private lateinit var measurer: androidx.compose.ui.text.TextMeasurer

    private val pxPerDp = 2.75f

    /** The composer is rendered exactly as the other composer UI tests render it, on the page's own padding. */
    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            measurer = rememberTextMeasurer()
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .testTag("gratis_root_probe")
                        .background(Color(0xFF191919))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        keyboardVisibleOverride = keyboardUp.value,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    /** The rect the caret is actually drawn at, in the field's viewport coordinates (px). */
    private fun caretRect(): androidx.compose.ui.geometry.Rect =
        compose.onNodeWithTag("composer_caret", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(ComposerCaretRectKey)
            ?: error("P1: the composer published no caret rect")

    private val fieldTag = "chat_composer"

    /** The width the field's text is laid out at, in px - the same width the composer measures the caret at. */
    private fun fieldWidthPx(): Int = run {
        val b = compose.onNodeWithTag(fieldTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        (b.right - b.left).toInt()
    }

    /** The viewport's height in px, so "outside the box" can be judged from the rect alone. */
    private fun viewportHeightPx(): Float = run {
        val b = compose.onNodeWithTag("composer_text_viewport", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        b.bottom - b.top
    }

    /** The text laid out the way the composer lays it out: same style, same width, all lines. */
    private fun expectedLayout(text: String): TextLayoutResult = measurer.measure(
        text = AnnotatedString(text),
        style = TextStyle(
            fontSize = COMPOSER_PLACEHOLDER_SP.sp,
            lineHeight = COMPOSER_LINE_HEIGHT_DP.sp,
        ),
        maxLines = Int.MAX_VALUE,
        constraints = Constraints(maxWidth = fieldWidthPx()),
    )

    private fun type(text: String) {
        compose.onNodeWithTag(fieldTag).performTextInput(text)
        compose.waitForIdle()
    }

    // ================================================================================================
    // (1) TYPE 12 LONG WRAPPED LINES, THEN DELETE DOWN TO 7 SHORT LINES.
    // The caret must sit right after the last letter of the LAST line - this is the owner's frames
    // 1014–1068, where it sat at the end of the deleted long line instead.
    // ================================================================================================
    @Test
    fun p1AfterDeletingTheCaretSitsAfterTheLastRemainingLetter() {
        setComposer()
        // Twelve lines of long, wrapping words: enough to make the box scroll.
        val long = (1..12).joinToString("\n") {
            "this is a fairly long line of words number $it that wraps"
        }
        type(long)
        assertTrue(
            "P1 precondition: the long text must be more than 7 laid-out lines so the box really scrolls",
            expectedLayout(long).lineCount > 7,
        )

        // DELETE EVERYTHING, then type the seven short lines the owner's recording shows.
        compose.onNodeWithTag(fieldTag).performTextClearance()
        compose.waitForIdle()
        val short = (1..7).joinToString("\n") { "Hi" }
        type(short)

        val layout = expectedLayout(short)
        val cursor = layout.getCursorRect(short.length)
        val rect = caretRect()

        assertEquals(
            "P1: the caret's left edge is ${rect.left} px but the last letter ends at ${cursor.left} px " +
                "(${cursor.left / pxPerDp} dp); the old code left it at the deleted long line's end",
            cursor.left, rect.left, 2f * pxPerDp,
        )
        assertEquals(
            "P1: the caret's top is ${rect.top} px but the last line starts at ${cursor.top} px " +
                "(${cursor.top / pxPerDp} dp)",
            cursor.top, rect.top, 2f * pxPerDp,
        )
        // And it is inside the viewport: the seven-line box fits it.
        assertTrue(
            "P1: the caret (${rect.top}..${rect.bottom} px) is outside the viewport (${viewportHeightPx()} px)",
            rect.top >= -0.5f && rect.bottom <= viewportHeightPx() + 0.5f,
        )
    }

    // ================================================================================================
    // (2) WITH 12 LINES, SCROLL THE TEXT BY 100 dp.
    // The caret must move with the text by the same amount (and it may end up outside the box, where it is
    // clipped away). The old code's formula could not see the real scroll offset at all.
    // ================================================================================================
    @Test
    fun p1TheCaretMovesWithAFingerScrollByTheSameDistance() {
        setComposer()
        val long = (1..12).joinToString("\n") {
            "this is a fairly long line of words number $it that wraps"
        }
        type(long)

        // NORMALISE THE SCROLL FIRST: a big positive delta scrolls to the END of the text (the scroll state
        // clamps it to its maximum), so the measurement below does not depend on where the field's own
        // cursor-follow left it.
        val thousandDpPx = 1000f * pxPerDp
        compose.onNodeWithTag(fieldTag, useUnmergedTree = true)
            // ScrollBy's action is (x, y): the vertical delta is the second argument.
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, thousandDpPx) }
        compose.waitForIdle()
        val before = caretRect()

        // SCROLL THE TEXT BY 100 dp. The scroll is our own ScrollState, so its semantics action is exact:
        // a negative delta scrolls back towards the start of the text, i.e. the words move DOWN.
        val hundredDpPx = 100f * pxPerDp
        compose.onNodeWithTag(fieldTag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -hundredDpPx) }
        compose.waitForIdle()
        val after = caretRect()

        val movedPx = after.top - before.top
        val expectedPx = 100f * pxPerDp
        assertEquals(
            "P1: a 100 dp scroll (${expectedPx} px) moved the caret by ${movedPx} px; it must move WITH the " +
                "text by the same distance (before ${before.top} px, after ${after.top} px)",
            expectedPx, movedPx, 3f,
        )
        // ... and after that scroll the caret's line is below the box, so it must be hidden (it is drawn
        // outside the viewport and clipped away).
        val viewport = viewportHeightPx()
        assertTrue(
            "P1: the caret at ${after.top}..${after.bottom} px should be outside the ${viewport} px viewport " +
                "after scrolling the text down by 100 dp, so it is not drawn at all",
            after.top >= viewport || after.bottom <= 0f,
        )
    }

    // ================================================================================================
    // (3) A CURSOR IN THE MIDDLE OF THE TEXT.
    // The caret must be at that index, not at the end and not at an old position.
    // ================================================================================================
    @Test
    fun p1TheCaretSitsAtTheCursorIndexInTheMiddleOfTheText() {
        setComposer()
        val text = (1..5).joinToString("\n") { "line number $it" }
        type(text)

        val middle = text.indexOf("number 3")
        compose.onNodeWithTag(fieldTag)
            .performTextInputSelection(TextRange(middle, middle))
        compose.waitForIdle()

        val layout = expectedLayout(text)
        val cursor = layout.getCursorRect(middle)
        val rect = caretRect()

        assertEquals(
            "P1: the cursor is at index $middle (line ${layout.getLineForOffset(middle)}), so the caret's left " +
                "edge must be ${cursor.left} px; it is ${rect.left} px",
            cursor.left, rect.left, 2f * pxPerDp,
        )
        assertEquals(
            "P1: the cursor is at index $middle, whose line starts at ${cursor.top} px; the caret's top is " +
                "${rect.top} px",
            cursor.top, rect.top, 2f * pxPerDp,
        )
    }
}