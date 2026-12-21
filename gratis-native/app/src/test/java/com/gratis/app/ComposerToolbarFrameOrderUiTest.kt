// E3: THE SELECTION TOOLBAR MUST BE GONE BEFORE THE CARD MOVES.
//
// THE OWNER'S RECORDING 1000431882 (24 fps) shows the Copy / Paste / Cut / Select all toolbar still
// floating at its OLD screen position on frames 726 and 727 - after the keyboard had closed and after the
// card had already moved out from under it. A toolbar drawn away from its selection is a lie about where
// the selection is, so the contract is exact: the toolbar is dismissed, and its anchor cleared, in the
// SAME frame the keyboard-close STARTS - before the card changes its bounds by even 1 px.
//
// WHY THE OLD CODE COULD NOT DO THAT: it was
//     LaunchedEffect(keyboardVisible) { if (!keyboardVisible) textToolbar.hide() }
// and an effect runs only AFTER recomposition finishes. So on the closing frame the composer recomposed,
// the card was measured and placed at its new bounds, and hide() ran at the end of that frame or on the
// next one. That is the two-frame lag in the recording.
//
// WHAT THIS TEST DOES: it installs its own TextToolbar through LocalTextToolbar so the composer's calls to
// hide() and showMenu() are recorded, and it records the frame on which the card's own bounds first change.
// The assertion is the owner's rule, in frame numbers: hideFrame <= firstBoundsChangeFrame.
//
// WHY THE CLOCK IS CONTROLLED: the claim is about ORDER WITHIN FRAMES, so the clock must be ours. The clock
// is stopped (autoAdvance = false) and advanced by exactly one 24 fps frame (1000 / 24 = 41.7 ms) at a
// time, so "frame N" means one real frame of the owner's recording. Nothing here is measured from our own
// output: the 12-frame horizon is the recording's own length, not a number read off this test.
//
// WHAT THIS TEST CANNOT SEE, STATED PLAINLY: a JVM test has no keyboard, so the composer is TOLD which side
// of the keyboard it is on through `keyboardVisibleOverride` (the same hoisted state ComposerSoakUiTest
// uses). The override replaces BOTH branches of the composer's close trigger, so this test proves the
// hide-before-move ORDER for the close event it is given, and it does NOT separately exercise the
// live-inset branch (`imeHeightPx == 0 || hideStarted`) that fires on the phone. With no real IME the
// card's lift is also 0 px, so the motion this test observes is the card's HEIGHT on its close clock -
// which is why the bounds comparison covers all four edges, not just the top.
package com.gratis.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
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
class ComposerToolbarFrameOrderUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The keyboard side, stated by the test - a JVM has no keyboard to ask. */
    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false

    /** The frame number the clock is on. -1 means "not on a measured frame". */
    private var frame = -1

    /** Every frame on which the composer asked the toolbar to hide. */
    private val hideFrames = mutableListOf<Int>()

    /** Every frame on which something asked the toolbar to show - must stay empty (the anchor is gone). */
    private val showFrames = mutableListOf<Int>()

    /**
     * One 24 fps frame of the owner's recording, 1000 / 24 = 41.7 ms. It is a Long because
     * `mainClock.advanceTimeBy` takes milliseconds as a Long; CI 50637735250 caught the Float and refused
     * to compile the test. 42 ms is the same 41.7 ms rounded up, which is the step the owner's own close
     * table uses for frame 1.
     */
    private val frameMs = 42L

    private val fakeToolbar = object : TextToolbar {
        override var status: TextToolbarStatus = TextToolbarStatus.Hidden

        override fun showMenu(
            rect: Rect,
            onCopyRequested: (() -> Unit)?,
            onPasteRequested: (() -> Unit)?,
            onCutRequested: (() -> Unit)?,
            onSelectAllRequested: (() -> Unit)?,
        ) {
            status = TextToolbarStatus.Shown
            showFrames.add(frame)
        }

        override fun hide() {
            status = TextToolbarStatus.Hidden
            hideFrames.add(frame)
        }
    }

    /** Renders the real composer with the fake toolbar installed. Called once; the keyboard state moves after. */
    private fun setComposer(up: Boolean) {
        if (!contentSet) {
            contentSet = true
            compose.setContent {
                GratisTheme(darkTheme = true) {
                    CompositionLocalProvider(LocalTextToolbar provides fakeToolbar) {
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
            compose.waitForIdle()
        }
        keyboardUp.value = up
        compose.waitForIdle()
    }

    /** The card's own bounds, in the root's own pixels. All four edges, because a close changes the height. */
    private fun cardBounds(): Rect =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

    /** True when any of the card's four edges moved by more than half a pixel. */
    private fun boundsMoved(before: Rect, now: Rect): Boolean =
        kotlin.math.abs(before.left - now.left) > 0.5f ||
            kotlin.math.abs(before.top - now.top) > 0.5f ||
            kotlin.math.abs(before.right - now.right) > 0.5f ||
            kotlin.math.abs(before.bottom - now.bottom) > 0.5f

    // ---- THE CONTRACT AFTER THE BARE COMPOSER -----------------------------------------------------
    //
    // OWNER'S ORDER 2026-12-21: "B is fine on everything, so B stays as the composer. Do NOT put back any of
    // the removed pieces (B1 to B5 are cancelled)." This file used to pin E3/B5 - the composer itself
    // calling LocalTextToolbar.hide() on the keyboard-close frame. That call was part of the machinery the
    // bare composer removed, so the composer now owns NO toolbar behaviour at all: its text field is a plain
    // BasicTextField and the selection toolbar is Compose's/the platform's own business.
    //
    // What is still worth pinning, and what these two tests now assert:
    //   1. the composer makes ZERO toolbar requests (no hide, no show) while the card closes and while it
    //      reopens - so no leftover toolbar code is hiding in the composer;
    //   2. the card itself still moves on the close, so the harness is really exercising a close (the
    //      assertion that used to guard against a silent no-op close is kept).
    @Test
    fun e3TheBareComposerNeverAsksTheToolbarToHideWhenTheCardCloses() {
        setComposer(up = true)
        val openBounds = cardBounds()

        compose.mainClock.autoAdvance = false
        hideFrames.clear()
        showFrames.clear()
        frame = 0

        keyboardUp.value = false

        var firstBoundsChangeFrame = -1
        for (f in 1..12) {
            frame = f
            compose.mainClock.advanceTimeBy(frameMs)
            if (firstBoundsChangeFrame < 0 && boundsMoved(openBounds, cardBounds())) {
                firstBoundsChangeFrame = f
            }
        }
        compose.mainClock.autoAdvance = true

        assertTrue(
            "the harness never saw the card move at all, so this test proves nothing - the close did not run",
            firstBoundsChangeFrame > 0,
        )
        assertTrue(
            "the bare composer asked the platform toolbar to hide during the close: frames $hideFrames. " +
                "It must make no toolbar request at all (B5 cancelled 2026-12-21)",
            hideFrames.isEmpty(),
        )
        assertTrue(
            "the bare composer asked the platform toolbar to show during the close: frames $showFrames",
            showFrames.isEmpty(),
        )
    }

    @Test
    fun e3TheBareComposerNeverAsksTheToolbarToShowOnReopen() {
        setComposer(up = true)
        compose.mainClock.autoAdvance = false
        hideFrames.clear()
        showFrames.clear()
        frame = 0

        keyboardUp.value = false // close
        for (f in 1..12) {
            frame = f
            compose.mainClock.advanceTimeBy(frameMs)
        }

        keyboardUp.value = true // reopen
        for (f in 13..24) {
            frame = f
            compose.mainClock.advanceTimeBy(frameMs)
        }
        compose.mainClock.autoAdvance = true

        assertTrue(
            "the bare composer asked the platform toolbar to hide: frames $hideFrames",
            hideFrames.isEmpty(),
        )
        assertEquals(
            "something asked the toolbar to show - the composer owns no toolbar behaviour any more",
            0,
            showFrames.size,
        )
    }
}
