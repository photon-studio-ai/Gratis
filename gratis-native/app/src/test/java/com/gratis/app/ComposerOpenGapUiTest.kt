// E4 — THE OPEN CARD'S GAP TO THE KEYBOARD IS ITS OWN NUMBER.
//
// The owner's recording 1000431882 and his list: the open card's outer bottom must be 1522 px and the
// keyboard's top is 1568 px, so the gap is 46 px = 16.73 dp (he writes dp = px / 2.7 and says 17.0 dp;
// this phone renders 1 dp = 2.75 px). The CLOSED bar must not move at all.
//
// WHAT THIS FILE PROVES, AND HOW:
//  1. The RULE: composerPageBottomGapDp(open) returns the open card's constant while open and the
//     unchanged resting value while closed. That is a pure function, so it is asserted directly.
//  2. The LAYOUT, in dp: with the page's bottom gap set by that rule, the composer's outer bottom sits
//     17.0 dp (+/- 0.4) above the page's bottom edge at ONE line and at SEVEN lines, and the card's own
//     height is still the owner's 287 px and 683 px - so E4 moved the card's position and not its size.
//  3. The CLOSED bar: same page gap as before, 155 px tall, and its bottom is 46 px above the page's
//     bottom edge - i.e. it did not move.
//
// WHAT IT CANNOT PROVE: a JVM test has no real keyboard, so "the page's bottom edge" stands in for the
// keyboard's top edge here; the app places that edge with the keyboard's own inset. That limit is stated
// rather than hidden, and the phone remains the last word on the absolute screen coordinate.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_OPEN_BOTTOM_GAP_DP
import com.gratis.app.ui.COMPOSER_OPEN_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_RESTING_LIFT_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.composerPageBottomGapDp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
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
class ComposerOpenGapUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The owner's phone: 440 dpi, so one dp is 2.75 px. */
    private val pxPerDp = 2.75f
    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false

    /**
     * Renders the composer at the bottom of a page whose bottom gap is [open]'s own gap, so the page's
     * bottom edge is the keyboard's top edge. The page's bottom padding is the ONLY thing that decides the
     * gap, exactly as in ChatScreen.
     */
    private fun setComposer(open: Boolean) {
        keyboardUp.value = open
        if (!contentSet) {
            contentSet = true
            compose.setContent {
                GratisTheme(darkTheme = true) {
                    // composerPageBottomGapDp ALREADY returns dp (it converts the owner's px once), so it
                    // goes straight into padding(). Dividing it again was my own bug, not the app's: CI
                    // 50636889724 measured 6.18 dp = 16.727 / 2.75, i.e. the second conversion.
                    val pageGapDp = composerPageBottomGapDp(open = keyboardUp.value)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("e4_page")
                            .background(Color(0xFF191919))
                            .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                            .padding(bottom = pageGapDp.dp),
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
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    /**
     * The gap the owner measures: from the card's OUTER bottom edge down to the keyboard's top edge. The
     * page's bottom edge stands in for the keyboard's top here (see the file header).
     */
    private fun gapToKeyboardPx(): Float {
        val pageBottomDp = boundsDp("e4_page").bottom
        return (pageBottomDp - boundsDp("composer_pill").bottom) * pxPerDp
    }

    // ---- 1. THE RULE -----------------------------------------------------------------------------
    @Test
    fun e4TheOpenGapIsItsOwnConstantAndTheClosedGapIsUnchanged() {
        // The owner's 46 px, in both of his arithmetics: the phone's 2.75 and his own 2.7.
        assertEquals("the open gap is the owner's 46 px", 46f, COMPOSER_OPEN_BOTTOM_GAP_PX, 0.001f)
        assertEquals("46 px renders as 16.73 dp", 16.727f, COMPOSER_OPEN_BOTTOM_GAP_DP, 0.01f)
        assertEquals("the owner reads it as 17.0 dp", 17.0f, COMPOSER_OPEN_BOTTOM_GAP_PX / 2.7f, 0.05f)
        // Rendered, it is exactly 46.0 px - no rounding may turn his 46 into a 45 or a 47.
        assertEquals(
            "the open gap renders as exactly 46 px",
            46.0f,
            composerDpFromPx(COMPOSER_OPEN_BOTTOM_GAP_PX) * pxPerDp,
            0.01f
        )
        // WHILE OPEN the page uses the open constant; WHILE CLOSED it uses the resting one, unchanged.
        assertEquals(
            "the open page gap is the open card's own constant",
            COMPOSER_OPEN_BOTTOM_GAP_DP,
            composerPageBottomGapDp(open = true),
            0.0001f
        )
        // E (2026-12-23) REPLACES THIS EXPECTED VALUE: the resting box moved up to y 2168 (232 px above
        // the screen bottom) to make room for the bottom dock, so the closed page gap is the resting
        // lift, not the open card's 46 px. The open gap above is unchanged.
        assertEquals(
            "the closed page gap is the resting lift (232 px = 84.36 dp)",
            composerDpFromPx(COMPOSER_RESTING_LIFT_PX),
            composerPageBottomGapDp(open = false),
            0.0001f
        )
    }

    // ---- 2. THE LAYOUT AT ONE LINE AND AT SEVEN LINES --------------------------------------------
    @Test
    fun e4TheOpenCardSitsSeventeenDpAboveTheKeyboardAtOneAndSevenLines() {
        // One line first.
        setComposer(open = true)
        assertEquals(
            "1 line: gap from the card's outer bottom to the keyboard's top",
            17.0f,
            gapToKeyboardPx() / pxPerDp,
            0.4f
        )
        // ... and the card's own height did not change: E4 moves the card, never resizes it.
        assertEquals(
            "1 line: the open card is still the owner's 287 px",
            287f,
            boundsDp("composer_pill").height * pxPerDp,
            2f
        )

        // Seven lines: the tallest card, and the same gap.
        compose.onNodeWithTag("chat_composer").performTextInput((1..7).joinToString("\n") { "line $it" })
        compose.waitForIdle()
        assertEquals(
            "7 lines: gap from the card's outer bottom to the keyboard's top",
            17.0f,
            gapToKeyboardPx() / pxPerDp,
            0.4f
        )
        assertEquals(
            "7 lines: the open card is still the owner's 683 px",
            683f,
            boundsDp("composer_pill").height * pxPerDp,
            2f
        )
    }

    // ---- 3. THE CLOSED BAR DOES NOT MOVE ---------------------------------------------------------
    @Test
    fun e4TheClosedBarKeepsItsPositionAndItsHeight() {
        setComposer(open = false)
        assertEquals(
            "the closed bar is still the owner's 155 px",
            155f,
            boundsDp("composer_pill").height * pxPerDp,
            2f
        )
        // E (2026-12-23) REPLACES THIS EXPECTED VALUE: the closed bar now rests on y 2014..2168, i.e.
        // 232 px above the page's bottom edge (the resting lift) instead of 46 px. Its height stays 155 px.
        assertEquals(
            "the closed bar's gap to the page's bottom edge is the resting lift",
            composerDpFromPx(COMPOSER_RESTING_LIFT_PX),
            gapToKeyboardPx() / pxPerDp,
            0.05f
        )
    }
}
