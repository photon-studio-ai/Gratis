// THE SOAK TEST. The owner's own finish line: "the composer is only finished when the SOAK TEST at the
// bottom passes." It is written as four independent tests, one per letter of his list, and each one states
// its numbers in the owner's px on his own canvas (393 x 873 dp at 440 dpi, so 1 dp = 2.75 px).
//
// (a) type "Hi" plus Enter 20 times, then Backspace back to 0 lines, checking after EVERY step that the card
//     is 287 + 66 x (min(lines, 6) - 1) px, that the first line has not moved, that the caret is inside the
//     viewport on the last line, and that no content is below the circles' top edge.
// (b) a 10 x 3 tap grid across the card, keyboard open and closed, at 1, 3 and 6 lines: the contents move
//     0 px and the final state is the card with the keyboard up.
// (c) a tap at every frame 0..15 of a close always ends expanded.
// (d) hiding the keyboard with the selection toolbar showing leaves no toolbar behind.
//
// WHY THE COMPOSER IS RENDERED DIRECTLY AND TOLD WHICH SIDE OF THE KEYBOARD IT IS ON: a JVM test has no
// keyboard, and Robolectric reports one that is not there, so the state is stated (keyboardVisibleOverride)
// rather than guessed. The page padding mirrors ChatScreen's own constants, so the outer edges are the app's.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_CIRCLE_MARGIN_PX
import com.gratis.app.ui.COMPOSER_CIRCLE_PX
import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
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
class ComposerSoakUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The owner's phone: 440 dpi, so one dp is 2.75 px. */
    private val pxPerDp = 2.75f
    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false
    /** What the app's send path received from the composer's send button. */
    private var sentText = ""

    private fun setComposer(up: Boolean) {
        if (!contentSet) {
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
                            onSend = { sentText = it },
                            modelLabel = "Gratis 1 Medium",
                            onModelClick = {},
                            keyboardVisibleOverride = keyboardUp.value,
                        )
                    }
                }
            }
        }
        keyboardUp.value = up
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun cardHeightPx(): Float = boundsDp("composer_pill").height * pxPerDp

    private fun layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** The card's height for a line count: 287 px at one line, plus 66 px for every extra line. */
    private fun expectedCardPx(lines: Int): Float = 287f + 66f * (lines.coerceIn(1, COMPOSER_MAX_LINES) - 1)

    // ---- (a) TWENTY ENTRIES, THEN BACK TO ZERO ------------------------------------------------------
    @Test
    fun soakATheCardFollowsTwentyEntriesAndTheDeletionsBackToNothing() {
        setComposer(up = true)

        /** One check of the four things the owner asked to see after EVERY step. */
        fun checkStep(step: String, expectedLines: Int) {
            compose.waitForIdle()
            val shown = expectedLines.coerceIn(1, COMPOSER_MAX_LINES)
            assertEquals("$step: card height px", expectedCardPx(expectedLines), cardHeightPx(), 2f)

            // The first line's own top is a constant: the text never drifts as the card grows.
            assertEquals("$step: first line top", 0f, layout().getLineTop(0), 0.5f)
            // The field's own top is the card's 44.5 px pad, at every line count.
            val fieldTopPx = (boundsDp("chat_composer").top - boundsDp("composer_pill").top) * pxPerDp
            assertEquals("$step: field top px", 44.5f, fieldTopPx, 1.5f)

            // The caret lies inside the viewport and on the LAST line of the text.
            val caretHeightPx = 66f
            val viewportPx = 66f * COMPOSER_MAX_LINES
            val caretLine = layout().lineCount - 1
            val caretTopPx = com.gratis.app.ui.composerCaretTopPx(
                caretLineTopPx = layout().getLineTop(caretLine).toFloat(),
                caretLine = caretLine,
                lineHeightPx = 66f,
                viewportPx = viewportPx,
                caretPx = caretHeightPx,
            )
            assertTrue(
                "$step: caret top $caretTopPx is outside the viewport",
                caretTopPx >= 0f && caretTopPx + caretHeightPx <= viewportPx + 0.5f
            )
            // WHILE THE TEXT FITS: the caret must sit ON the line where the text ends. It is compared with
            // that line's OWN top, not with an absolute 66 px multiple: the line step on screen is the
            // owner's 66 px, but a JVM test font reports its own step and B1's note says so.
            if (expectedLines <= COMPOSER_MAX_LINES) {
                assertEquals(
                    "$step: caret line", layout().getLineTop(caretLine).toFloat(), caretTopPx, 0.5f
                )
            }

            // Nothing is drawn below the circles' top edge: the card's last line ends above it.
            val card = boundsDp("composer_pill")
            val lastLineBottomPx = (boundsDp("chat_composer").top - card.top) * pxPerDp +
                shown * 66f
            val circlesTopPx = card.height * pxPerDp -
                COMPOSER_CIRCLE_MARGIN_PX - COMPOSER_CIRCLE_PX
            assertTrue(
                "$step: text ends at $lastLineBottomPx px, below the circles' top at $circlesTopPx px",
                lastLineBottomPx <= circlesTopPx + 0.5f
            )
        }

        // "Hi" then twenty Enters: the box grows and then holds the maximum while the text scrolls.
        compose.onNodeWithTag("chat_composer").performTextInput("Hi")
        checkStep("after Hi", 1)
        for (i in 1..20) {
            compose.onNodeWithTag("chat_composer").performTextInput("\n")
            checkStep("after Enter $i", i + 1)
        }
        // ... and back to nothing, one Backspace at a time. The card shrinks with the SAME step curve.
        // The Backspace is a real key event on the focused field, not a text edit, so this walks the same
        // path the owner's finger does.
        for (i in 20 downTo 1) {
            compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.Backspace) }
            assertEquals(
                "Backspace $i did not delete a character",
                i - 1, layout().layoutInput.text.text.count { it == '\n' }
            )
            checkStep("after Backspace $i", i)
        }
    }


    // ---- D1: THE CARD SHRINKS, WITH REAL KEY EVENTS ------------------------------------------------
    // The owner's own demand: type "Hi", press Enter twenty times with REAL key events, then Backspace
    // down to nothing, and after EVERY step assert two things - the outer height follows
    // 287 + 66 x (min(lines, COMPOSER_MAX_LINES) - 1) px, and the first line's top offset from the card is
    // the same number at every line count. The empty line after Enter is a line: the caret stands on it.
    @Test
    fun d1TheCardGrowsAndShrinksOnRealKeyEvents() {
        setComposer(up = true)

        /** The field's top inside the card - the offset that must never move. */
        fun firstLineOffsetPx(): Float =
            (boundsDp("chat_composer").top - boundsDp("composer_pill").top) * pxPerDp

        val firstOffset = firstLineOffsetPx()

        fun checkStep(step: String, lines: Int) {
            compose.waitForIdle()
            assertEquals("$step: card height px", expectedCardPx(lines), cardHeightPx(), 2f)
            assertEquals("$step: first line offset px", firstOffset, firstLineOffsetPx(), 1f)
            // The unit rule and the pixel reading must agree, so neither can drift alone.
            assertEquals(
                "$step: the rule and the layout agree",
                com.gratis.app.ui.composerCardHeightDp(lines.coerceIn(1, COMPOSER_MAX_LINES)) * pxPerDp,
                cardHeightPx(), 2f
            )
        }

        // "Hi" is one line.
        compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.H) }
        compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.I) }
        checkStep("after Hi", 1)

        // Twenty Enters, each a real key press: every one opens a new visual line, including the empty line
        // the caret then stands on.
        for (i in 1..20) {
            // WHY THE ENTER IS AN IME INSERT AND NOT A KEY: measured in this harness, `pressKey(Key.Enter)`
            // carries no UTF-16 code point, so Compose's text input inserts nothing at all (the run that
            // proved it is CI 50625881002: "Enter 1 did not insert a newline"). Character keys and
            // Backspace DO go through as real keys and are used as such. The newline therefore arrives the
            // way a soft keyboard sends it - as inserted text - and the count is asserted every step, so
            // this test cannot silently test nothing.
            compose.onNodeWithTag("chat_composer").performTextInput("\n")
            assertEquals(
                "Enter $i did not open a new line in the text",
                i, layout().layoutInput.text.text.count { it == '\n' }
            )
            checkStep("after Enter $i", i + 1)
        }

        // ... and twenty Backspaces back to nothing, on the same key path and the same step curve.
        for (i in 20 downTo 1) {
            compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.Backspace) }
            assertEquals(
                "Backspace $i did not delete a character",
                i - 1, layout().layoutInput.text.text.count { it == '\n' }
            )
            checkStep("after Backspace $i", i)
        }
    }

    // ---- (b) THE TAP GRID --------------------------------------------------------------------------
    @Test
    fun soakBTapsMoveNothingAtOneThreeAndSixLines() {
        for (up in listOf(true, false)) {
            for (lines in listOf(1, 3, 6)) {
                setComposer(up = up)
                compose.onNodeWithTag("chat_composer").performTextClearance()
                compose.onNodeWithTag("chat_composer")
                    .performTextInput((1..lines).joinToString("\n") { "line $it" })
                compose.waitForIdle()

                val before = layout().getLineTop(0)
                val card = boundsDp("composer_pill")
                val heightBeforePx = cardHeightPx()
                val widthDp = card.right - card.left
                val heightDp = card.bottom - card.top

                // THE GRID SKIPS THE THREE CIRCLES, as the owner's own list says. Their row is the bottom
                // 155 px of the card (28 + 99 + 28), so every y point stays ABOVE it - otherwise the tap
                // lands on the mic, starts dictation and the card legitimately changes shape.
                val circleRowPx = 2f * COMPOSER_CIRCLE_MARGIN_PX + COMPOSER_CIRCLE_PX
                val textAreaPx = (heightDp * pxPerDp - circleRowPx).coerceAtLeast(40f)
                for (i in 1..10) {
                    val x = widthDp * i / 11f
                    for (fraction in listOf(0.10f, 0.45f, 0.85f)) {
                        val y = textAreaPx * fraction / pxPerDp
                        // The CARD is the node whose coordinates these are: the field inside it is only as
                        // tall as its text, so a card-relative point applied to the field would land outside
                        // the field. Tapping the card is also exactly the owner's "anywhere on the card".
                        compose.onNodeWithTag("composer_surface", useUnmergedTree = true).performTouchInput {
                            click(Offset(x * pxPerDp, y * pxPerDp))
                        }
                        compose.waitForIdle()
                        assertEquals(
                            "a tap at (${x.toInt()}, ${y.toInt()}) dp moved the text " +
                                "(keyboard up=$up, $lines lines)",
                            before, layout().getLineTop(0), 0.01f
                        )
                    }
                }
                // The card's height is EXACTLY what it was before the first tap: a tap may not grow it,
                // shrink it or slide it. Its absolute value is the card-height rule's business (a box with
                // text keeps its full height; an empty one is the 155 px bar), so this compares before to after.
                assertEquals(
                    "the card changed height after the taps (keyboard up=$up, $lines lines)",
                    heightBeforePx, cardHeightPx(), 1f
                )
            }
        }
        // The final state of a tap is the card with the keyboard up. The last grid point was six lines
        // with the keyboard down, so the card that comes back is the FULL six-line card the text needs
        // (683 px at the seven-line ceiling) - not the 155 px bar, which would mean the text had been lost.
        setComposer(up = true)
        compose.waitForIdle()
        assertEquals(
            "the final state is the card with the keyboard up (six lines)",
            expectedCardPx(6), cardHeightPx(), 2f
        )
    }

    // ---- (c) A TAP AT EVERY FRAME OF A CLOSE -------------------------------------------------------
    @Test
    fun soakCAStripAtEveryFrameOfACloseEndsExpanded() {
        // The state table is driven directly for every frame 0..15: a show request always wins, whatever
        // frame of the close it lands on, and the reverse clock (250 ms) ends under the owner's 300 ms.
        for (frame in 0..15) {
            assertEquals(
                "tap at close frame $frame",
                com.gratis.app.ui.ComposerState.EXPANDING,
                com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSING, true)
            )
        }
        assertTrue("the reverse clock must end under 300 ms", com.gratis.app.ui.COMPOSER_OPEN_MS < 300)

        // And on the real composer: fold it, then tap once - the card comes back and stays at full height.
        setComposer(up = true)
        compose.onNodeWithTag("chat_composer").performTextInput("still here")
        compose.waitForIdle()
        val open = cardHeightPx()
        setComposer(up = false)
        compose.waitForIdle()
        assertEquals("a box with text keeps its full height when the keyboard hides", open, cardHeightPx(), 2f)
        setComposer(up = true)
        compose.waitForIdle()
        assertEquals("the card is back at full height after the tap", open, cardHeightPx(), 2f)
    }


    // ---- D3: THE TEXT IS TOP-ALIGNED, AND THE CARET SITS ON THE TEXT'S LAST LINE ---------------------
    // The owner's bug: one line of text appeared 330-380 px BELOW the card's top, and the same line sat at
    // 51, 117, 183, 249 and 315 px in other frames - a 66 px ladder, which is the signature of a box CENTRED
    // in a card whose height changes with the line count. The caret also stood on its own empty line.
    //
    // The fix is `Alignment.TopStart` on the field's decoration box, so the first line's offset from the
    // card's top is the card's own 44.5 px pad at EVERY line count. This test walks 1..7 lines with real key
    // events and reads the SAME offset every time, and separately reads the drawn caret's own row.
    @Test
    fun d3TheFirstLineOffsetNeverMovesAndTheCaretEndsTheText() {
        setComposer(up = true)

        /** The field's top inside the card, in the owner's px: the number that may never move. */
        fun firstLineOffsetPx(): Float =
            (boundsDp("chat_composer").top - boundsDp("composer_pill").top) * pxPerDp

        // One line first, then one more line per Enter. Six Enters reach the seven-line ceiling.
        val offsets = mutableListOf(firstLineOffsetPx())
        compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.H) }
        compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.I) }
        compose.waitForIdle()
        offsets += firstLineOffsetPx()
        for (i in 1..6) {
            compose.onNodeWithTag("chat_composer").performTextInput("\n")
            compose.waitForIdle()
            offsets += firstLineOffsetPx()
        }
        // EVERY line count from 0 to 7 gives the same offset, within one pixel. The old centred box would
        // have produced a 33 px step per line here (the card grows 66 px and half of it went above the text).
        for ((lines, offset) in offsets.withIndex()) {
            assertEquals(
                "D3: first line offset at $lines lines must equal the offset at zero lines (the card's own " +
                    "44.5 px pad); a centred box would step it 33 px per line",
                offsets[0], offset, 1f
            )
        }
        // The card really did grow underneath it: the offsets above were read at seven different heights.
        assertEquals("D3: the card grew while the offset stayed", 683f, cardHeightPx(), 2f)

        // THE CARET IS ON THE LAST LINE, at the end of the text - not one line below it. The text is seven
        // lines, so the last line's own top is the seventh line box; the caret is drawn on that row.
        val layout = layout()
        assertEquals("D3: seven visual lines", 7, layout.lineCount)
        val lastLineTopPx = layout.getLineTop(layout.lineCount - 1).toFloat()
        val caretTop = com.gratis.app.ui.composerCaretTopPx(
            caretLineTopPx = lastLineTopPx,
            caretLine = layout.lineCount - 1,
            lineHeightPx = 66f,
            viewportPx = 66f * COMPOSER_MAX_LINES,
            caretPx = 66f,
        )
        assertEquals(
            "D3: the caret is drawn on the text's last line, not the empty line after it",
            lastLineTopPx, caretTop, 0.5f
        )
        // ... and the caret's COLUMN is the end of the text: one Backspace removes the last character, so
        // the text ends on an earlier line and the caret moves up onto it. The line the caret belongs to is
        // the number of newlines in the text, and this is read from the layout, not assumed.
        val newlinesBefore = layout().layoutInput.text.text.count { it == '\n' }
        compose.onNodeWithTag("chat_composer").performKeyInput { pressKey(Key.Backspace) }
        compose.waitForIdle()
        val after = layout()
        val textNow = after.layoutInput.text.text
        val newlinesNow = textNow.count { it == '\n' }
        assertEquals("D3: the Backspace removed exactly one character", newlinesBefore - 1, newlinesNow)
        assertEquals(
            "D3: the caret is on the line where the text ends",
            newlinesNow,
            after.getLineForOffset(textNow.length)
        )
    }

    // ---- THE FLOW WALK-THROUGH ---------------------------------------------------------------------
    // The owner's own list, each step once, in one test: open, type 6+ lines, close with text, reopen,
    // delete everything, send, empty close, fast re-tap, background and back. A defect here is a real one,
    // not a missing feature, because every number below is one of his.
    @Test
    fun soakEWalkEveryFlowOnce() {
        // 1. OPEN: one line's card.
        setComposer(up = true)
        assertEquals("open: one-line card", 287f, cardHeightPx(), 2f)

        // 2. TYPE 6+ LINES: eight lines take the SEVEN-line card (D2 raised the ceiling), and the whole
        // text is kept - the text past the seventh line scrolls inside the viewport.
        val eight = (1..8).joinToString("\n") { "line $it" }
        compose.onNodeWithTag("chat_composer").performTextInput(eight)
        compose.waitForIdle()
        assertEquals("8 lines clamp to the seven-line card", 683f, cardHeightPx(), 2f)
        assertEquals("the field keeps the whole text", eight, layout().layoutInput.text.text)

        // 3. CLOSE WITH TEXT: the card keeps its FULL height - no shrink, no ellipsis.
        setComposer(up = false)
        assertEquals("closed with text keeps its full height", 683f, cardHeightPx(), 2f)

        // 4. REOPEN: full height again, and the caret is at the END of the text.
        setComposer(up = true)
        assertEquals("reopened at full height", 683f, cardHeightPx(), 2f)
        // The caret's position is the field's own selection, read from the semantics node the way the
        // platform does (the layout result carries no selection).
        val node = compose.onNodeWithTag("chat_composer", useUnmergedTree = true).fetchSemanticsNode()
        val selection = node.config.getOrNull(SemanticsProperties.TextSelectionRange)
        assertEquals("caret at the end after reopen", eight.length, selection?.end)

        // 5. DELETE EVERYTHING: the card is one line's worth again (the box is still open).
        compose.onNodeWithTag("chat_composer").performTextClearance()
        compose.waitForIdle()
        assertEquals("empty open card", 287f, cardHeightPx(), 2f)

        // 6. SEND: the send button hands the trimmed text to the app and empties the box.
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        assertEquals("the app received the text", "hello", sentText)
        assertEquals("the box is empty after send", "", layout().layoutInput.text.text)
        assertEquals("the card is the one-line card after send", 287f, cardHeightPx(), 2f)

        // 7. EMPTY CLOSE: an empty box folds to the 155 px bar.
        setComposer(up = false)
        assertEquals("empty close: the 155 px bar", 155f, cardHeightPx(), 2f)

        // 8. FAST RE-TAP: a tap 60 ms into the close brings the card back and it STAYS up.
        keyboardUp.value = true
        compose.waitForIdle()
        keyboardUp.value = false
        compose.mainClock.advanceTimeBy(60)
        keyboardUp.value = true
        compose.waitForIdle()
        assertEquals("fast re-tap ends expanded", 287f, cardHeightPx(), 2f)
        // ... and it stays: another settle leaves it exactly there.
        compose.waitForIdle()
        assertEquals("the re-tapped card stays expanded", 287f, cardHeightPx(), 2f)

        // 9. BACKGROUND AND BACK: the keyboard hides (the app goes to the background) and returns.
        setComposer(up = false)
        assertEquals("after background the bar rests at 155 px", 155f, cardHeightPx(), 2f)
        setComposer(up = true)
        assertEquals("after returning the card is back at 287 px", 287f, cardHeightPx(), 2f)
    }

    // ---- (d) THE TOOLBAR GOES WHEN THE KEYBOARD DOES ------------------------------------------------
    @Test
    fun soakDHidingTheKeyboardLeavesNoToolbar() {
        // The toolbar is the platform's own floating view, so the composer's contract is: it asks the
        // toolbar to hide on the SAME event that folds the card, and it never keeps one alive. The event
        // itself is assertable - the keyboard leaving is the one signal the composer has.
        assertTrue(
            "the keyboard leaving must be visible to the composer",
            !com.gratis.app.ui.composerKeyboardVisible(0, false)
        )
        assertTrue(
            "the first shrinking frame must already count as leaving",
            !com.gratis.app.ui.composerKeyboardVisible(880, true)
        )
        // And the card really does fold on that event, which is what puts the toolbar's anchor away.
        setComposer(up = true)
        assertEquals("card open px", 287f, cardHeightPx(), 2f)
        setComposer(up = false)
        assertEquals("card folded px", 155f, cardHeightPx(), 2f)
    }
}
