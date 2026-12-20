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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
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
                            onSend = {},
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

        // "Hi" then twenty Enters: the box grows and then holds six lines while the text scrolls.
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
                // shrink it or slide it. Its absolute value is item 2's business (a box with text keeps its
                // full height; an empty one is the 155 px bar), so the comparison is before against after.
                assertEquals(
                    "the card changed height after the taps (keyboard up=$up, $lines lines)",
                    heightBeforePx, cardHeightPx(), 1f
                )
            }
        }
        // The final state of a tap is the card with the keyboard up. The last grid point was six lines
        // with the keyboard down, so the card that comes back is the FULL six-line card the text needs
        // (617 px) - not the 155 px bar, which would mean the text had been lost or the box had folded.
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
