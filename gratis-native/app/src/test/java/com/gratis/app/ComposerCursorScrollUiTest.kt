// S1 — THE BOX MUST FOLLOW THE CURSOR.
//
// The owner's recording 1000438894: the card reaches its seven-line maximum at frame 325; at frame 378 he
// starts typing on the 8th line (the keyboard's word strip shows the words) and the box stays frozen on lines
// 1–7 until frame 556 — 7.4 s — with his new text and the caret below the visible area, and no caret on
// screen. He has to scroll with his finger at frame 560.
//
// STEP 0 (COMPOSER_DONE.md) proves the cause: P1 removed the field's height clamp (`maxLines =
// Int.MAX_VALUE`), so the field's OWN cursor-follow — its internal `TextFieldScrollerPosition`, whose
// `maximum` is now 0 — cannot scroll, and the legacy field asks for a bring-into-view only when it gains
// focus, never while typing. Nothing was left to scroll our `textScroll`, so the words sat at offset 0.
//
// These tests drive the real composer with real text input and real key events, and read the caret's published
// rect (`ComposerCaretRectKey`, P1's test seam) plus the field's own text layout, so the scroll is derived from
// two independent sources rather than from the composer's own arithmetic.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_CURSOR_CLEARANCE_DP
import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.ComposerCaretRectKey
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerCursorScrollPx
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
class ComposerCursorScrollUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false

    private val pxPerDp = 2.75f

    private val fieldTag = "chat_composer"

    /** The composer is rendered exactly as the other composer UI tests render it. */
    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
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

    /** The rect the caret is really drawn at, in the field's viewport coordinates (px). */
    private fun caretRect(): androidx.compose.ui.geometry.Rect =
        compose.onNodeWithTag("composer_caret", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(ComposerCaretRectKey)
            ?: error("S1: the composer published no caret rect")

    /** The visible height of the text box, in px — the window the cursor's line has to be inside. */
    private fun viewportHeightPx(): Float = run {
        val b = compose.onNodeWithTag("composer_text_viewport", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        b.bottom - b.top
    }

    /** The field's OWN text layout: every line of the text, unclamped, with its cursor index's line. */
    private fun fieldLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(fieldTag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun selectionEnd(): Int {
        val config = compose.onNodeWithTag(fieldTag, useUnmergedTree = true).fetchSemanticsNode().config
        val range = config.getOrNull(SemanticsProperties.TextSelectionRange)
            ?: error("S1: the field published no selection")
        return range.end
    }

    private fun type(text: String) {
        compose.onNodeWithTag(fieldTag).performTextInput(text)
        compose.waitForIdle()
    }

    private fun backspace() {
        compose.onNodeWithTag(fieldTag).performKeyInput { pressKey(Key.Backspace) }
        compose.waitForIdle()
    }

    private fun scrollByHand(deltaPx: Float) {
        compose.onNodeWithTag(fieldTag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, deltaPx) }
        compose.waitForIdle()
    }

    /** Drives real frames with the controlled clock, the same way ComposerMotionFramesUiTest does. */
    private fun lightUpFrames(count: Int) {
        compose.mainClock.autoAdvance = false
        repeat(count) { compose.mainClock.advanceTimeBy(16) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    /**
     * THE ONE CHECK EVERY S1 TEST MAKES, and what it means:
     *
     *  - the cursor's whole line is INSIDE the box (this is the owner's frozen box: his line 8+ was below it);
     *  - when the scroll has room, the line also keeps the owner's 12 dp of clearance at each edge;
     *  - the two cases where the clearance is impossible are stated, not hidden: the FIRST line cannot be
     *    moved down (offset 0) and the LAST line of the text sits on the box's bottom edge when the scroll is
     *    at its maximum — that is what "scrolled to the end" means, and the locked card height is what it is.
     *
     * The scroll offset is DERIVED, never asked for: `lineTop - caretTop` from two independent sources (the
     * field's own layout, and the caret rect the composer actually drew).
     */
    private fun assertCursorLineShown(step: String) {
        val viewport = viewportHeightPx()
        val layout = fieldLayout()
        val text = layout.layoutInput.text.text
        val index = selectionEnd().coerceIn(0, text.length)
        val line = layout.getLineForOffset(index)
        val lineTop = layout.getLineTop(line).toFloat()
        val lineHeight = layout.getLineBottom(line) - layout.getLineTop(line)
        val contentHeight = layout.size.height.toFloat()
        val maxScroll = (contentHeight - viewport).coerceAtLeast(0f)
        val rect = caretRect()
        val scroll = lineTop - rect.top
        val clearance = COMPOSER_CURSOR_CLEARANCE_DP * pxPerDp

        assertTrue(
            "$step: the cursor is on line ${line + 1} of the text, which starts at $lineTop px, but the caret " +
                "is drawn at ${rect.top} px — above the box's top",
            rect.top >= -0.5f,
        )
        assertTrue(
            "$step: the caret's line ends at ${rect.top + lineHeight} px but the box is only $viewport px tall, " +
                "so the line the owner is typing on is BELOW the visible area (his frames 378–556)",
            rect.top + lineHeight <= viewport + 0.5f,
        )
        if (scroll > 0.5f) {
            assertTrue(
                "$step: scrolled to $scroll px, the caret is at ${rect.top} px with only that much room above " +
                    "it; the cursor's line must keep $clearance px of clearance from the top",
                rect.top >= clearance - 2f,
            )
        }
        if (scroll < maxScroll - 0.5f) {
            assertTrue(
                "$step: scrolled to $scroll px of $maxScroll possible, the caret's line ends at " +
                    "${rect.top + lineHeight} px with the box $viewport px tall; it must keep $clearance px of " +
                    "clearance from the bottom",
                rect.top + lineHeight <= viewport - clearance + 2f,
            )
        }
    }

    private fun lineCount(): Int = fieldLayout().lineCount

    // ================================================================================================
    // (0) THE RULE ITSELF, in the owner's px: the box is seven 66 px lines = 462 px, clearance 12 dp = 33 px.
    // ================================================================================================
    @Test
    fun s1TheScrollRuleIsTheLeastAmountNeededAndNeverLeavesItsRange() {
        // The box: seven 66 px lines = 462 px tall. Clearance: 12 dp = 33 px.
        val viewport = 462f
        val clearance = 33f

        // Five lines of text: 330 px of content in a 462 px box -> nothing to scroll, ever.
        assertEquals("five lines must not scroll", 0f, composerCursorScrollPx(264f, 330f, 330f, viewport, clearance), 0.01f)

        // One line, and the first line of a long text: it cannot be pushed down.
        assertEquals("the first line must not scroll", 0f, composerCursorScrollPx(0f, 66f, 462f, viewport, clearance), 0.01f)
        assertEquals("the first line must not scroll", 0f, composerCursorScrollPx(0f, 66f, 792f, viewport, clearance), 0.01f)

        // Eight lines (528 px): the cursor on line 8 wants 99 px (528 - 429) but only 66 px exists.
        assertEquals(
            "the last line scrolls to the maximum, not past it",
            66f,
            composerCursorScrollPx(462f, 528f, 528f, viewport, clearance),
            0.01f,
        )

        // Twelve lines (792 px, 330 px of scroll available): the cursor on line 9 sits at 528..594 px, so it
        // needs exactly 594 - 429 = 165 px — no more, no jump.
        assertEquals(
            "line 9 needs the least amount: 165 px",
            165f,
            composerCursorScrollPx(528f, 594f, 792f, viewport, clearance),
            0.01f,
        )

        // Deleting back up to line 3 (132..198 px): it is already visible, so the text goes back to 0 px.
        assertEquals("line 3 needs no scroll", 0f, composerCursorScrollPx(132f, 198f, 792f, viewport, clearance), 0.01f)

        // The last line of twelve: it needs 792 - 429 = 363 px but the range ends at 330.
        assertEquals(
            "the last line of twelve clamps to the range",
            330f,
            composerCursorScrollPx(726f, 792f, 792f, viewport, clearance),
            0.01f,
        )

        // No box, or no clearance: the rule stays inside its range and never goes negative.
        assertEquals("no box yet", 0f, composerCursorScrollPx(0f, 66f, 792f, 0f, clearance), 0.01f)
        assertEquals(
            "zero clearance still pulls the last line to the end of the range",
            330f,
            composerCursorScrollPx(726f, 792f, 792f, viewport, 0f),
            0.01f,
        )
        assertTrue(
            "a clearance wider than half the box is clamped, never negative",
            composerCursorScrollPx(0f, 66f, 792f, viewport, 999f) >= 0f,
        )
    }

    // ================================================================================================
    // (1) TYPE TWELVE LINES: after EVERY new line the cursor's line is inside the box.
    // This is the owner's own case — he typed on line 8 and the box never moved.
    // ================================================================================================
    @Test
    fun s1TypingTwelveLinesKeepsTheCursorLineInView() {
        setComposer()
        type("line 1")
        assertCursorLineShown("after line 1")
        for (n in 2..12) {
            type("\nline $n")
            assertCursorLineShown("after line $n")
            // The box really does hold all twelve lines, so the test is not passing on a short text.
            assertEquals("line count after line $n", n, lineCount())
        }
        // Twelve 66 px lines are 792 px in a 462 px box: the box MUST have scrolled, or the cursor's line
        // would sit 264 px below it — the owner's bug.
        val layout = fieldLayout()
        val caret = caretRect()
        assertTrue(
            "S1: the twelfth line is at ${layout.getLineTop(11)} px, below the ${viewportHeightPx()} px box, " +
                "so the box must have scrolled to show it",
            layout.getLineTop(11) > viewportHeightPx(),
        )
        assertTrue(
            "S1: after twelve lines the text must be scrolled: line 12 starts at ${layout.getLineTop(11)} px " +
                "but the caret is drawn at ${caret.top} px, so nothing scrolled",
            caret.top < layout.getLineTop(11) - 0.5f,
        )
    }

    // ================================================================================================
    // (2) TYPE A LONG WORD THAT WRAPS ONTO THE 8TH AND 9TH LINE: the cursor's line is visible after each
    // character. The first block is typed at once to reach the wrap; from there EVERY character is one real
    // keystroke, which is the part that used to freeze the box.
    // ================================================================================================
    @Test
    fun s1ALongWordWrappingOntoTheEighthAndNinthLineKeepsTheCursorVisible() {
        setComposer()
        // Reach the five-line point in blocks (the wrap point depends on the test font, so it is FOUND, not
        // guessed), then type every further character as its own keystroke: those are the ones that cross the
        // 7-line limit, which is exactly the owner's frames 378–556.
        var blocks = 0
        while (lineCount() < 5 && blocks < 60) { type("x".repeat(10)); blocks++ }
        var checked = 0
        while (lineCount() < COMPOSER_MAX_LINES + 2 && checked < 400) {
            type("x")
            checked++
            assertCursorLineShown("after wrapped character $checked")
        }
        assertTrue(
            "S1 precondition: the word must have wrapped onto an 8th and 9th line, it only reached " +
                "${lineCount()} lines after $checked single characters",
            lineCount() >= COMPOSER_MAX_LINES + 2,
        )
        // The characters that crossed the limit were typed one at a time, so this is not a bulk-input test.
        assertTrue("S1: the wrapping characters must really have been typed one by one", checked > 0)
    }

    // ================================================================================================
    // (3) DELETE BACK UP TO LINE 3: the cursor's line is visible after each delete, and the text follows it
    // back up instead of staying scrolled.
    // ================================================================================================
    @Test
    fun s1DeletingBackUpToLineThreeKeepsTheCursorLineInView() {
        setComposer()
        // Twelve short lines: "ab" on each, so a delete walks a whole line every third press.
        type((1..12).joinToString("\n") { "ab" })
        assertEquals("S1 precondition: twelve lines", 12, lineCount())
        assertCursorLineShown("before deleting")

        var deletes = 0
        while (lineCount() > 3 && deletes < 60) {
            backspace()
            deletes++
            assertCursorLineShown("after delete $deletes")
        }
        assertEquals("S1: the deletes must reach line 3", 3, lineCount())
        // Back on line 3 the text is short enough to be shown from its start: the scroll must be back at 0,
        // i.e. the caret is drawn exactly at its line's own top.
        val layout = fieldLayout()
        val line = layout.getLineForOffset(selectionEnd().coerceIn(0, layout.layoutInput.text.text.length))
        assertEquals(
            "S1: after deleting back to line 3 the text must be scrolled back to 0 px",
            layout.getLineTop(line).toFloat(), caretRect().top, 1f,
        )
    }

    // ================================================================================================
    // (4) SCROLL BY HAND TO THE TOP, THEN TYPE ONE LETTER: the box must come back to the cursor's line.
    // ================================================================================================
    @Test
    fun s1AScrollToTheTopIsUndoneByTheNextTypedLetter() {
        setComposer()
        type((1..12).joinToString("\n") { "line $it" })
        // A big positive delta means "scroll to the end" for a semantics ScrollBy, so a big NEGATIVE one goes
        // to the very top.
        scrollByHand(-100000f)
        val top = caretRect().top
        assertTrue(
            "S1 precondition: scrolled to the top, the caret must be below the ${viewportHeightPx()} px box " +
                "(it is at $top px)",
            top > viewportHeightPx(),
        )

        type("z")
        assertCursorLineShown("after one letter typed while scrolled to the top")
        assertTrue(
            "S1: typing one letter must bring the cursor's line back into the box (the caret is at " +
                "${caretRect().top} px of ${viewportHeightPx()} px)",
            caretRect().top < viewportHeightPx(),
        )
    }

    // ================================================================================================
    // (5) A FINGER SCROLL ALONE IS NEVER UNDONE: the manual scroll wins until the next typing or cursor move.
    // ================================================================================================
    @Test
    fun s1AFingerScrollAloneIsNeverUndone() {
        setComposer()
        type((1..12).joinToString("\n") { "line $it" })
        scrollByHand(-275f) // exactly 100 dp up
        val before = caretRect()
        // Frames pass with no text and no cursor change: nothing may move the text.
        lightUpFrames(10)
        val after = caretRect()
        assertEquals(
            "S1: a hand scroll must not be undone by the composer (caret top ${before.top} px -> ${after.top} px)",
            before.top,
            after.top,
            0.5f,
        )
        assertEquals("S1: the caret's column must not move either", before.left, after.left, 0.5f)
    }

    // ================================================================================================
    // (6) FIVE LINES: nothing scrolls at all.
    // ================================================================================================
    @Test
    fun s1FiveLinesNeverScroll() {
        setComposer()
        type((1..5).joinToString("\n") { "line $it" })
        assertEquals("S1 precondition: five lines", 5, lineCount())
        val layout = fieldLayout()
        val line = layout.getLineForOffset(selectionEnd().coerceIn(0, layout.layoutInput.text.text.length))
        assertEquals(
            "S1: with five lines the text must sit at scroll 0, so the caret is drawn on its own line's top",
            layout.getLineTop(line).toFloat(),
            caretRect().top,
            0.5f,
        )
        // And then nothing may move it: ten frames with no edit.
        val before = caretRect().top
        lightUpFrames(10)
        assertEquals("S1: five lines must not scroll on their own", before, caretRect().top, 0.5f)
        assertTrue("S1: the five-line box must be fully visible", caretRect().bottom <= viewportHeightPx() + 0.5f)
    }
}
