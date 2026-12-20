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

    // ---- E3: hide() at or before the first frame in which the card's bounds change -------------------
    @Test
    fun e3TheToolbarIsHiddenOnOrBeforeTheFrameTheCardFirstMoves() {
        setComposer(up = true)
        // The open card settles while the clock is still free-running, so the baseline is a real resting
        // frame and not a frame in the middle of the opening animation.
        val openBounds = cardBounds()

        // From here every "frame" is one 24 fps frame, advanced by us.
        compose.mainClock.autoAdvance = false
        hideFrames.clear()
        showFrames.clear()
        frame = 0

        // THE CLOSE STARTS. Nothing has recomposed yet: this is the state change the composer sees first.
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
            "the composer never asked the toolbar to hide during the close",
            hideFrames.isNotEmpty(),
        )
        val hideFrame = hideFrames.first()
        assertTrue(
            "the toolbar was hidden on frame $hideFrame but the card's bounds first changed on frame " +
                "$firstBoundsChangeFrame - the toolbar outlived the card's position, which is exactly the " +
                "Copy/Paste/Cut/Select all ghost the owner filmed on frames 726-727 of 1000431882",
            hideFrame <= firstBoundsChangeFrame,
        )
        // THE SHARPER HALF, and the reason it is measured this way rather than as an absolute frame number.
        //
        // MEASURED FACT (CI 50638341854 and 50639027581): the toolbar's hide is recorded one frame BEFORE the
        // card's bounds first change - 2 against 3, and 1 against 2 in the first run. That is not a defect,
        // it is the two mechanisms, and the direction is the one the owner asked for:
        //   * hide() runs in the COMPOSITION body, so it happens in the first frame the composer sees the
        //     close at all;
        //   * the collapse itself is entered from a LaunchedEffect, which runs AFTER composition, and the
        //     animation clock only starts advancing on the frame after that.
        // So the toolbar is asked to go before the card can move by even 1 px, which is the whole rule.
        //
        // WHAT IS ASSERTED: the hide lands at or before the card's first moving frame (the block above), and
        // it is at most ONE frame ahead of it - so a toolbar that hid "safely early" long before the card
        // moved, or one that let a frame slip in between, both fail here.
        val framesAhead = firstBoundsChangeFrame - hideFrame
        assertTrue(
            "the toolbar was hidden $framesAhead frame(s) before the card first moved " +
                "(hidden on $hideFrame, card first moved on $firstBoundsChangeFrame); it must be on or " +
                "before that frame and at most one frame ahead of it",
            framesAhead in 0..1,
        )
    }

    // ---- E3: THE ANCHOR IS CLEARED - nothing re-shows the toolbar at an old position ------------------
    // "Cleared" means the composer keeps no remembered screen position for the toolbar and has no path that
    // raises it again on its own. The fake records showMenu(), so a re-show would be caught here rather than
    // argued about in a comment.
    @Test
    fun e3TheToolbarIsNeverShownAgainAfterTheHide() {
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
        assertTrue("the toolbar must be hidden during the close", hideFrames.isNotEmpty())

        // Re-opening raises the keyboard again. The composer must NOT put a toolbar back on screen by
        // itself: with no selection menu open there is no rect to anchor to, and a toolbar drawn at a
        // remembered rect is the stale ghost this whole item is about.
        keyboardUp.value = true
        for (f in 13..24) {
            frame = f
            compose.mainClock.advanceTimeBy(frameMs)
        }
        compose.mainClock.autoAdvance = true

        assertEquals(
            "something asked the toolbar to show after the close - its anchor was not cleared",
            0,
            showFrames.size,
        )
    }
}
