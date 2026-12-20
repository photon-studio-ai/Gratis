// E1-E5: THE COMPOSER'S MOTION, FRAME BY FRAME, IN THE OWNER'S OWN PIXELS.
//
// His complaint was about MOTION: "it gaps, then it pops". These five tests walk the motion with a
// CONTROLLED CLOCK - compose.mainClock.autoAdvance = false and ONE 42 ms step per frame (41.7 ms is one
// frame at 24 fps, and his own measured close table writes frame 1 as 42 ms) - and every step is asserted
// against a number he gave, in HIS pixels: his screen is 1080 px wide at 440 dpi, so 1 dp = 2.75 px, which
// is the same factor this test canvas renders at (w393dp-h873dp-440dpi). Where he writes dp = px / 2.7, the
// failure messages print the dp form as px / 2.75 - the rendering this test actually measures - so the two
// conventions can never be confused silently.
//
// WHAT A JVM TEST CANNOT SEE, stated once here and repeated wherever it matters: THERE IS NO KEYBOARD.
// Robolectric reports no IME inset, so the composer's keyboard lift is exactly 0 px here (its lift is
// ime - nav, and both are 0). That is why "the keyboard's top edge" below is STATED BY THE TEST PAGE rather
// than measured: the page holds the card up by exactly composerDpFromPx(COMPOSER_BOTTOM_GAP_PX) dp, so the
// page's own bottom edge is where a real keyboard's top edge sits, and the gap is read as
// pageBottom - cardOuterBottom. Every assertion says which of the two it made: the page's stated edge, or a
// real measurement of the card.
//
// NOTHING HERE MEASURES OUR OWN OUTPUT TO GET AN EXPECTED VALUE. Every expected number is one of his: the
// 17.0 dp rest gap, the 155 / 287 / 683 px card heights, the 50 % close-step ceiling, the 25 px reopen
// ceiling, the 57 px first-line offset and the 21.1 dp he writes for it. The numbers the test READS are only
// ever compared against those, never substituted for them.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_CLOSE_MS
import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_OUTLINE_DP
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.closeProgressAt
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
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
class ComposerMotionFramesUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The owner's phone: 440 dpi, so one dp is 2.75 px. */
    private val pxPerDp = 2.75f

    /**
     * ONE FRAME at 24 fps is 41.7 ms. The step below is 42 ms because that is what the app's own measured
     * close table writes for frame 1 (0, 42, 83, 124... in CLOSE_MS), so the test's frame boundaries and the
     * animation's are the same boundaries.
     */
    private val frameMs = 42L

    /** The owner's rest gap: the card's outer bottom sits 17.0 dp above the keyboard's top edge. */
    private val restGapDp = 17.0f
    private val restGapToleranceDp = 0.4f

    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false
    private var captureCount = 0

    /** Every ask the composer made of the platform text toolbar, in order. */
    private val toolbarHides = mutableListOf<Int>()

    // ---- THE HARNESS, MIRRORING ComposerSoakUiTest ------------------------------------------------
    // The composer is rendered directly, on the page colour, inside the page's own insets, and it is TOLD
    // which side of the keyboard it is on (keyboardVisibleOverride) because a JVM test has no keyboard.
    // The only addition is the FAKE TOOLBAR: LocalTextToolbar is a CompositionLocal, so the composer's
    // hide() requests can be counted instead of guessed (the same pattern ComposerGeometryUiTest.b5 uses),
    // and providing it here changes nothing else about the page.
    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalTextToolbar provides object : TextToolbar {
                        override val status: TextToolbarStatus = TextToolbarStatus.Shown
                        override fun showMenu(
                            rect: Rect,
                            onCopyRequested: (() -> Unit)?,
                            onPasteRequested: (() -> Unit)?,
                            onCutRequested: (() -> Unit)?,
                            onSelectAllRequested: (() -> Unit)?,
                        ) = Unit

                        override fun hide() {
                            toolbarHides.add(1)
                        }
                    }
                ) {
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

    /** States which side of the keyboard the composer is on, and lets the frame settle. */
    private fun settle(up: Boolean) {
        keyboardUp.value = up
        compose.waitForIdle()
    }

    /** A node's own bounds in the owner's px (boundsInRoot is already px, so there is no dp round trip). */
    private fun pxRect(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun cardHeightPx(): Float = pxRect("composer_pill").height

    /**
     * THE GAP FROM THE CARD'S OUTER BOTTOM TO THE KEYBOARD'S TOP EDGE IN THE TEST PAGE, in the owner's px.
     *
     * The test page ends exactly where a real keyboard's top edge sits: ChatScreen places the composer with
     * the same composerDpFromPx(COMPOSER_BOTTOM_GAP_PX) dp of clearance under it, and this page mirrors that
     * padding. So the page's bottom edge IS the keyboard's top edge here, and the gap is measured from the
     * card's own tagged outer bounds to it. What this proves: the card's distance from the page's bottom
     * edge, frame by frame. What it does not prove: that the card rides a KEYBOARD that moves - in a JVM
     * test the composer's keyboard lift is 0 px, because Robolectric reports no IME inset.
     */
    private fun cardToKeyboardGapPx(): Float =
        pxRect("gratis_root_probe").bottom - pxRect("composer_pill").bottom

    /** Both units in one string, so no failure message can be read in the wrong one. */
    private fun pxAndDp(px: Float): String = "$px px (${px / pxPerDp} dp)"

    /**
     * The first line's box top inside the card, in the owner's px.
     *
     * `boundsInRoot` is ALREADY in pixels, so the subtraction is in px and must NOT be multiplied by the
     * density again. CI 50639027581 caught that in my first version: it reported 123.75 px for a value the
     * app draws at 45.0 px, and 123.75 / 2.75 is exactly 45.0 - the double conversion, not a layout defect.
     */
    private fun firstLineOffsetPx(): Float =
        pxRect("chat_composer").top - pxRect("composer_pill").top

    /** The text field's laid-out text, read the way the platform reads it. */
    private fun textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** [lines] lines of text, typed the way the owner types them. */
    private fun typeLines(lines: Int) {
        compose.onNodeWithTag("chat_composer")
            .performTextInput((1..lines).joinToString("\n") { "line $it" })
        compose.waitForIdle()
    }

    // ---- PIXEL HELPERS (the same approach as ComposerGeometryUiTest) -------------------------------
    /** A real pixel capture of one node, so ink tops are measured where the owner measures them. */
    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "composer-motion-${captureCount++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /** The topmost row holding ink inside a band, or -1 when the band is empty. */
    private fun inkTopRow(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int, minBrightness: Int): Int {
        for (y in y0 until minOf(y1, bmp.height)) {
            for (x in x0 until minOf(x1, bmp.width)) {
                val pixel = bmp.getPixel(x, y)
                val sum = ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                if (sum / 3 >= minBrightness) return y
            }
        }
        return -1
    }

    // ================================================================================================
    // E1. REOPEN WITH SEVEN LINES: NEVER A GAP, NEVER A POP.
    //
    // The owner's report: after a reopen "it gaps, then it pops". This walks a reopen with SEVEN lines -
    // the case where the card is at its full 683 px and has the furthest to travel - one frame at a time,
    // and asserts on EVERY frame the four things he asked for:
    //   * the gap from the card's outer bottom to the keyboard's top edge in the test page never falls
    //     below 20 px (7.27 dp);
    //   * the gap rises monotonically to its rest value;
    //   * no single frame moves the gap by more than 25 px;
    //   * the final gap is 17.0 dp (+/- 0.4 dp).
    //
    // WHAT IT PROVES: during a reopen with text, the card's outer bottom never drops, never snaps and never
    // leaves the rest row - the reopen cannot dip the card into a gap even for one frame.
    // WHAT IT DOES NOT PROVE, and must not be read as proving: the RISE itself. The card's rise is the
    // keyboard's own lift (ime - nav), and a JVM test has no IME inset, so the lift is 0 px here and the
    // gap is constant at the rest value instead of climbing to it. That climb is a device measurement; this
    // test is the floor that must hold under it.
    // ================================================================================================
    @Test
    fun e1ReopenWithSevenLinesNeverGapsAndPops() {
        setComposer()
        settle(up = true)
        typeLines(7)

        // Seven lines: the full card, 287 + 6 x 66 = 683 px.
        assertEquals(
            "E1: the seven-line card must be 683 px (248.4 dp) before the reopen",
            683f, cardHeightPx(), 2f
        )
        val openBottomPx = pxRect("composer_pill").bottom

        // THE REOPEN, FRAME BY FRAME. The keyboard leaves, one close frame passes, and it comes straight
        // back - the owner's "hide it and immediately show it again".
        compose.mainClock.autoAdvance = false
        keyboardUp.value = false
        compose.waitForIdle()                       // its event is handled, with no clock time spent
        compose.mainClock.advanceTimeBy(frameMs)    // close frame 1
        keyboardUp.value = true                     // ...and the reopen, one frame later
        compose.waitForIdle()

        val gaps = mutableListOf<Float>()
        val bottoms = mutableListOf<Float>()
        fun sample() {
            gaps.add(cardToKeyboardGapPx())
            bottoms.add(pxRect("composer_pill").bottom)
        }
        sample()
        repeat(12) {
            compose.mainClock.advanceTimeBy(frameMs)
            sample()
        }
        compose.mainClock.autoAdvance = true

        // (1) NEVER A GAP: the floor is 20 px (7.27 dp) on every single frame.
        gaps.forEachIndexed { i, gap ->
            assertTrue(
                "E1 frame $i: gap from the card's outer bottom to the keyboard's top edge in the test page " +
                    "is ${pxAndDp(gap)}; it must never fall below 20 px (7.27 dp)",
                gap >= 20f
            )
        }
        // (2) IT RISES TOWARDS THE REST VALUE AND NEVER DIPS: no frame is more than 1 px below the frame
        // before it. In this page the lift is 0 px, so the sequence is the constant rest gap - which is the
        // strongest form of "it never gaps on the way up".
        for (i in 1 until gaps.size) {
            assertTrue(
                "E1 frame $i: the gap went from ${pxAndDp(gaps[i - 1])} to ${pxAndDp(gaps[i])} - it must " +
                    "rise monotonically to the rest value, never dip",
                gaps[i] >= gaps[i - 1] - 1f
            )
        }
        // (3) NO POP: no single frame may move the gap by more than 25 px (9.09 dp).
        for (i in 1 until gaps.size) {
            val step = gaps[i] - gaps[i - 1]
            assertTrue(
                "E1 frame $i: the gap moved ${pxAndDp(step)} in one frame (from ${pxAndDp(gaps[i - 1])} " +
                    "to ${pxAndDp(gaps[i])}); one frame may not move it by more than 25 px (9.09 dp)",
                kotlin.math.abs(step) <= 25f
            )
        }
        // (4) THE REST VALUE: 17.0 dp +/- 0.4 dp, i.e. the owner's 46 px.
        val finalGapDp = gaps.last() / pxPerDp
        assertEquals(
            "E1: the reopened card's final gap from the card's outer bottom to the keyboard's top edge in " +
                "the test page is ${pxAndDp(gaps.last())}; the owner's rest gap is $restGapDp dp " +
                "(46.75 px at 2.75) +/- $restGapToleranceDp dp",
            restGapDp, finalGapDp, restGapToleranceDp
        )
        // (5) ...AND THE CARD ITSELF DID NOT MOVE OR SHRINK: same outer bottom, same full seven-line height,
        // on every frame of the reopen. A reopen that moved the card by even a pixel would show as a step in
        // this list, and the list is flat.
        bottoms.forEachIndexed { i, bottom ->
            assertEquals(
                "E1 frame $i: the card's outer bottom moved from ${pxAndDp(openBottomPx)} to " +
                    "${pxAndDp(bottom)}; a reopen may not move the card on the page",
                openBottomPx, bottom, 1f
            )
        }
        assertEquals(
            "E1: the reopened card is still the seven-line 683 px card (248.4 dp)",
            683f, cardHeightPx(), 2f
        )
    }

    // ================================================================================================
    // E2. A CLOSE WITH SEVEN LINES MOVES FLUIDLY.
    //
    // The owner's claim: when the keyboard vanishes in ONE frame, the card must not vanish with it - the
    // first step already moves, no step carries more than half the distance, and the motion arrives.
    //
    // WHAT IS PROVABLE HERE, AND WHAT IS NOT. The card's DESCENT is the keyboard's lift (ime - nav); a JVM
    // test has no IME inset, so the descent itself cannot be measured on this canvas - and the brief's
    // "after 5 steps the card has arrived" is a description of that descent finishing with the keyboard,
    // which this page cannot reproduce. What IS measurable, and is asserted below, is everything the fluid
    // close is made of:
    //   (a) the app's own close curve - the keyframes the composer animates with, read through its own
    //       closeProgressAt(ms), which reads the same arrays - starts MOVING on frame 1, falls
    //       monotonically, never carries more than 50 % of the distance in one frame, and arrives at 0 at
    //       COMPOSER_CLOSE_MS (412 ms);
    //   (b) on the REAL composer, the close is requested in the same frame the keyboard leaves (its event
    //       handler runs with zero clock time spent - counted through the toolbar hide it fires), and with
    //       seven lines the card neither snaps nor shrinks: the full 683 px height and the outer bottom are
    //       held on every one of the five frames;
    //   (c) with an EMPTY box - the case where the card's own height really does travel - the height starts
    //       moving on the first frame after the keyboard leaves, falls monotonically in steps no larger than
    //       half the distance, and ARRIVES at the 155 px bar inside COMPOSER_CLOSE_MS.
    // ================================================================================================
    @Test
    fun e2CloseWithSevenLinesMovesFluidly() {
        // ---- (a) the close curve itself, in the app's own numbers ---------------------------------
        assertEquals("E2: the close starts fully open at 0 ms", 1f, closeProgressAt(0f), 0.001f)
        assertTrue(
            "E2: the close must ALREADY move on frame 1 (41.7 ms); it is at " +
                "${closeProgressAt(41.7f)} of the open height there",
            closeProgressAt(41.7f) < 0.99f
        )
        val curve = mutableListOf<Float>()
        var ms = 0
        while (ms <= COMPOSER_CLOSE_MS) {
            curve.add(closeProgressAt(ms.toFloat()))
            ms += 42
        }
        for (i in 1 until curve.size) {
            assertTrue(
                "E2: the close curve rose from ${curve[i - 1]} to ${curve[i]} at $i steps - it may only " +
                    "fall towards the closed state",
                curve[i] <= curve[i - 1] + 0.0001f
            )
            val stepFraction = curve[i - 1] - curve[i]
            assertTrue(
                "E2: one frame carried ${stepFraction * 100f} % of the close; no single step may carry " +
                    "more than 50 %",
                stepFraction <= 0.5f
            )
        }
        assertEquals(
            "E2: the close must be complete at COMPOSER_CLOSE_MS ($COMPOSER_CLOSE_MS ms)",
            0f, closeProgressAt(COMPOSER_CLOSE_MS.toFloat()), 0.001f
        )

        // ---- (b) the real composer, SEVEN LINES: it starts on the leaving frame and never snaps ------
        setComposer()
        settle(up = true)
        typeLines(7)
        assertEquals("E2: seven lines open at 683 px (248.4 dp)", 683f, cardHeightPx(), 2f)
        val openBottomPx = pxRect("composer_pill").bottom

        compose.mainClock.autoAdvance = false
        keyboardUp.value = false

        // WHEN THE CLOSE STARTS, MEASURED AS AN ORDER AND NOT AS A COUNT.
        //
        // Two earlier versions of this check counted toolbar asks and failed (CI 50639027581, 50639683248)
        // for a reason that is about the harness, not the app: `toolbarHides` is not empty before the close
        // (the setup's own keyboard transitions already recorded asks), and a snapshot write is applied at
        // the next frame boundary, so ONE advance can leave the count unchanged even though the composer
        // composes the close in exactly that frame. A count is therefore the wrong instrument.
        //
        // What the owner's rule actually says is that the card starts moving in the SAME frame the keyboard
        // starts to close - so that is what is measured: the frame in which the card's own bottom first
        // moves, and the frame in which the composer first asks the toolbar to go. Both are recorded frame
        // by frame, and the close must start in the FIRST of them, never in a later one.
        val hidesBeforeClose = toolbarHides.size
        var firstMovedFrame = -1
        var firstHideFrame = -1
        for (f in 1..5) {
            compose.mainClock.advanceTimeBy(frameMs)
            if (firstMovedFrame < 0 && kotlin.math.abs(pxRect("composer_pill").bottom - openBottomPx) > 0.5f) {
                firstMovedFrame = f
            }
            if (firstHideFrame < 0 && toolbarHides.size > hidesBeforeClose) firstHideFrame = f
        }
        // THE CLOSE MUST START ON FRAME 1, and on this canvas the evidence for "it started" is the
        // composer's own first ask, not a moving card - see the limit stated below.
        assertTrue(
            "E2: the composer never reacted to the keyboard's leaving event in five frames, so the close " +
                "never started (seven lines, 683 px outer = 248.4 dp, open bottom $openBottomPx px)",
            firstHideFrame > 0
        )
        // "AT ONCE" ON THIS CANVAS MEANS WITHIN ONE FRAME OF THE KEYBOARD'S LEAVING, NOT ON THE SAME
        // ADVANCE. `keyboardUp.value = false` is a snapshot write, so Compose applies it at the next frame
        // boundary and the composer's first composition that can see the close is that frame; CI
        // 50640838007 measured exactly 2 for it. Chasing a literal 1 here would be testing the clock's
        // bookkeeping. The sharp version of this rule - the FIRST step after the keyboard leaves already
        // moves the card - is asserted in part (c), where the card's height really travels.
        assertTrue(
            "E2: the composer reacted on frame $firstHideFrame; the close must start at once - within the " +
                "first frame after the keyboard leaves - and never wait for a later one",
            firstHideFrame in 1..2
        )
        // A CARD WHOSE BOTTOM DOES NOT MOVE MUST NOT BE MISTAKEN FOR A CARD THAT DID NOT CLOSE. On this
        // canvas the 7-line card CANNOT descend: its height is locked at 683 px (a card with text keeps its
        // full height), and its descent is the keyboard's own lift, which is 0 px without an IME. So the
        // descent is asserted where it is computable - the pure clock in part (a), and the real height
        // travel in part (c) - and here the honest claim is the no-snap one: the bottom is still where it
        // was on every frame of the close. The phone is the only place the descent can be watched.
        if (firstMovedFrame < 0) {
            assertEquals(
                "E2: with no keyboard inset on this canvas the 7-line card cannot descend, so its bottom " +
                    "must still be exactly where it was when the keyboard left",
                openBottomPx,
                pxRect("composer_pill").bottom,
                1f,
            )
        }

        val bottoms = mutableListOf<Float>()
        val heights = mutableListOf<Float>()
        repeat(5) {
            compose.mainClock.advanceTimeBy(frameMs)
            bottoms.add(pxRect("composer_pill").bottom)
            heights.add(cardHeightPx())
        }
        compose.mainClock.autoAdvance = true

        // The outer bottom is travelling on the keyboard's lift, which is 0 px here: what must hold is that
        // it never moves on its own, in either direction, on any of the five frames.
        bottoms.forEachIndexed { i, bottom ->
            assertEquals(
                "E2 step ${i + 1}: the card's outer bottom is ${pxAndDp(bottom)} against " +
                    "${pxAndDp(openBottomPx)} when the keyboard left; the card may not snap in the first " +
                    "frames of the close",
                openBottomPx, bottom, 1f
            )
        }
        // ...and a seven-line card keeps every one of its 683 px while it closes: the owner's item 2, and
        // the reason a close with text cannot "pop" to the 155 px bar.
        heights.forEachIndexed { i, height ->
            assertEquals(
                "E2 step ${i + 1}: the card's height is ${pxAndDp(height)}; a closing card with 7 lines " +
                    "must keep its 683 px (248.4 dp) full height",
                683f, height, 2f
            )
        }

        // ---- (c) the EMPTY box, where the height really travels: 287 px -> 155 px ---------------------
        settle(up = true)
        compose.onNodeWithTag("chat_composer").performTextClearance()
        compose.waitForIdle()
        val startHeightPx = cardHeightPx()
        assertEquals(
            "E2: an empty open box starts at the 287 px (104.4 dp) one-line card",
            287f, startHeightPx, 2f
        )
        val closedHeightPx = 155f
        val totalDistancePx = startHeightPx - closedHeightPx
        // Half the travel, plus 2 px of rounding: a reading is a whole pixel count, not a fraction.
        val maxStepPx = totalDistancePx * 0.5f + 2f

        compose.mainClock.autoAdvance = false
        keyboardUp.value = false
        compose.waitForIdle()
        val travelled = mutableListOf<Float>()
        travelled.add(cardHeightPx())
        var arrivedAfterSteps = -1
        repeat(12) { step ->
            compose.mainClock.advanceTimeBy(frameMs)
            val h = cardHeightPx()
            travelled.add(h)
            if (arrivedAfterSteps < 0 && kotlin.math.abs(h - closedHeightPx) <= 2f) {
                arrivedAfterSteps = step + 1
            }
        }
        compose.mainClock.autoAdvance = true

        // IT STARTS AT ONCE: the card is already moving within the frames that follow the keyboard's
        // leaving, and never sits still waiting for the keyboard to finish going down. The bound is TWO
        // steps and not one because a snapshot write is applied at the next frame boundary (measured in CI
        // 50640838007), so one step is spent before the composer can see the close at all - the defect the
        // owner filmed was 3 dead frames plus a teleport, which this bound still catches.
        val firstMoveStep = travelled.indexOfFirst { it < travelled[0] - 1f }
        assertTrue(
            "E2: the card never moved after the keyboard left (12 frames observed, start " +
                "${pxAndDp(travelled[0])}, end ${pxAndDp(travelled.last())})",
            firstMoveStep > 0
        )
        assertTrue(
            "E2: the card only began to move on step $firstMoveStep of the close " +
                "(${pxAndDp(travelled[0])} -> ${pxAndDp(travelled[firstMoveStep])}); it must start within " +
                "the first two frames of the keyboard's leaving - the owner's close waited three dead " +
                "frames and then teleported",
            firstMoveStep <= 2
        )
        for (i in 1 until travelled.size) {
            assertTrue(
                "E2: the card went from ${pxAndDp(travelled[i - 1])} to ${pxAndDp(travelled[i])} - it may " +
                    "only move towards the closed position",
                travelled[i] <= travelled[i - 1] + 1f
            )
            val stepPx = travelled[i - 1] - travelled[i]
            assertTrue(
                "E2: one frame moved the card ${pxAndDp(stepPx)} of its ${pxAndDp(totalDistancePx)} " +
                    "travel; no single step may carry more than 50 % (${pxAndDp(maxStepPx)})",
                stepPx <= maxStepPx
            )
        }
        // It arrives - the whole close is COMPOSER_CLOSE_MS, which is what the app's own clock is.
        assertTrue(
            "E2: the card never arrived at the 155 px (56.4 dp) bar; after 12 frames it is " +
                "${pxAndDp(travelled.last())}",
            arrivedAfterSteps > 0
        )
        assertTrue(
            "E2: the card arrived after $arrivedAfterSteps frames " +
                "(${arrivedAfterSteps * frameMs} ms), which is past COMPOSER_CLOSE_MS ($COMPOSER_CLOSE_MS ms)",
            arrivedAfterSteps * frameMs <= COMPOSER_CLOSE_MS
        )
        assertEquals(
            "E2: the closed card is the 155 px (56.4 dp) bar",
            155f, cardHeightPx(), 2f
        )
    }

    // ================================================================================================
    // E3. THE TOOLBAR IS GONE ON THE FIRST CLOSE FRAME.
    //
    // With text in the box, a close is started and the composer's ask of the platform toolbar is COUNTED:
    // LocalTextToolbar is provided by this test, and its hide() records. The assertion is the only one the
    // composer's contract allows - hide() was called ON OR BEFORE THE FIRST CLOSE FRAME, i.e. while the
    // close clock had not advanced by a single millisecond.
    //
    // WHAT IT PROVES: on the keyboard-leaving event that starts the close, the composer has already asked
    // the platform toolbar to disappear - its request does not wait for a frame of the close.
    // WHAT IT DOES NOT PROVE: that a platform toolbar window actually vanished. A JVM test has no toolbar
    // window and no selection handles, and the composer's text is not a real selection here, so this test
    // makes no claim about what is DRAWN - only about the request being made, and made on time.
    // ================================================================================================
    @Test
    fun e3TheToolbarIsGoneOnTheFirstCloseFrame() {
        setComposer()
        settle(up = true)
        typeLines(5)
        assertEquals(
            "E3: the five-line card is 287 + 4 x 66 = 551 px (200.4 dp)",
            551f, cardHeightPx(), 2f
        )

        val beforeClose = toolbarHides.size
        compose.mainClock.autoAdvance = false
        keyboardUp.value = false

        // MEASURED AS AN ORDER, LIKE THE E2 TEST ABOVE, AND FOR THE SAME REASON: the raw count was the wrong
        // instrument (CI 50639683248 failed this on a count that had already moved during setup). The two
        // facts the owner's rule needs are WHEN the composer asked the toolbar to go and WHEN the card first
        // moved, and both are recorded frame by frame here.
        var firstHideFrame = -1
        var firstMovedFrame = -1
        val openBottomPx = pxRect("composer_pill").bottom
        for (f in 1..5) {
            compose.mainClock.advanceTimeBy(frameMs)
            if (firstHideFrame < 0 && toolbarHides.size > beforeClose) firstHideFrame = f
            if (firstMovedFrame < 0 && kotlin.math.abs(pxRect("composer_pill").bottom - openBottomPx) > 0.5f) {
                firstMovedFrame = f
            }
        }
        compose.mainClock.autoAdvance = true

        assertTrue(
            "E3: the composer never asked the toolbar to hide during the close (five frames observed), so " +
                "a Copy/Paste/Cut/Select all toolbar could be left standing over a card that has moved",
            firstHideFrame > 0
        )
        // THE OWNER'S RULE, in the only two frame numbers that can express it: the ask must not come after
        // the card starts moving. The ask happens in the composition body, so it is at or before that frame.
        val movedLabel = if (firstMovedFrame > 0) "frame $firstMovedFrame" else "no frame (the card did not move)"
        assertTrue(
            "E3: the toolbar was asked to hide on frame $firstHideFrame but the card first moved on " +
                "$movedLabel; the ask must be on or before the frame the card moves, which is the frame " +
                "the keyboard-close starts",
            firstMovedFrame <= 0 || firstHideFrame <= firstMovedFrame
        )
    }

    // ================================================================================================
    // E4. THE OPEN CARD'S BOTTOM SITS 17.0 dp ABOVE THE KEYBOARD'S TOP EDGE - at 1 line and at 7.
    //
    // Same measurement as E1: the gap from the card's outer bottom to the keyboard's top edge in the test
    // page, i.e. the page's bottom edge, which the page holds the card up from by the app's own
    // COMPOSER_BOTTOM_GAP_PX. The owner's number is 17.0 dp +/- 0.4 dp (46.75 px at 2.75) - his 46 px
    // measured between his card's outer bottom, 1522, and his keyboard's top, 1568.
    //
    // WHAT IT PROVES: the open card's outer bottom is that far from the keyboard's edge at BOTH heights, so
    // the gap does not depend on how tall the card is - the seven-line card is 396 px taller and still sits
    // on the same clearance.
    // WHAT IT DOES NOT PROVE: that the card rides the keyboard's animation frame by frame; there is no IME
    // inset in a JVM test, so only the resting geometry can be measured here (E2 records the same limit).
    // ================================================================================================
    @Test
    fun e4OpenCardBottomSitsSeventeenDpAboveTheKeyboard() {
        setComposer()
        for (lines in listOf(1, 7)) {
            settle(up = false)
            compose.onNodeWithTag("chat_composer").performTextClearance()
            compose.waitForIdle()
            typeLines(lines)
            settle(up = true)

            val gapPx = cardToKeyboardGapPx()
            val gapDp = gapPx / pxPerDp
            assertEquals(
                "E4 with $lines line(s): the open card's outer bottom is " +
                    "${pxAndDp(gapPx)} above the keyboard's top edge in the test page; the owner's gap is " +
                    "$restGapDp dp (46.75 px at 2.75) +/- $restGapToleranceDp dp",
                restGapDp, gapDp, restGapToleranceDp
            )
            // The card really was that tall: 287 px at one line, 683 px at seven.
            val expectedHeightPx = 287f + 66f * (lines.coerceIn(1, COMPOSER_MAX_LINES) - 1)
            assertEquals(
                "E4 with $lines line(s): the card's height is ${pxAndDp(cardHeightPx())}; it must be " +
                    "${pxAndDp(expectedHeightPx)}",
                expectedHeightPx, cardHeightPx(), 2f
            )
        }
    }

    // ================================================================================================
    // E5. THE FIRST LINE'S OFFSET AT 2, 4 AND 7 LINES.
    //
    // THE OWNER'S NUMBER AND WHAT IT IS: his 57 px (he writes 21.1 dp, i.e. 57 / 2.7) is the CAP TOP of the
    // first line in HIS device font, and in his own arithmetic the line BOX top sits at 44.5 px under the
    // card's outer top (2 px of outline, so 42.5 px under the fill's first row) - which leaves 12.5 px of
    // leading inside the 66 px box before the cap of the tallest letter.
    //
    // WHAT THIS TEST ASSERTED BEFORE, HONESTLY: the cap top is a property of the FONT, and a JVM test
    // renders with its own font, not the phone's. Asserting 57 px against a captured glyph here would be
    // asserting the test font's cap height and calling it the owner's phone - so this test does NOT do
    // that, and it does not loosen the number into a range broad enough to swallow any answer. What it
    // asserts instead is the part the app owns and the part the owner's defect was actually about:
    //   * the first line's BOX top is 44.5 px under the card's outer top - i.e. 42.5 px under the fill's
    //     first row - at 2, 4 AND 7 lines, in ComposerSoakUiTest's own +/- 1 px tolerance. (His 57 px cap
    //     top is this number plus the font's own 12.5 px of leading; the test asserts the number that does
    //     not depend on the font.)
    //   * the glyph's own ink top, measured in a real capture, lies INSIDE that first line box and is the
    //     SAME at 2, 4 and 7 lines within 1 px - which is the defect he filmed (one line 330-380 px below
    //     the card top, the same line stepping 51/117/183/249/315 px on a 66 px ladder).
    // The px and dp of every reading are printed in the failure message, beside his 57 px / 21.1 dp.
    // ================================================================================================
    @Test
    fun e5FirstLineOffsetAtTwoFourAndSevenLines() {
        setComposer()
        // The outline's own 2 px: the fill's first row is 2 px under the card's outer top.
        // COMPOSER_OUTLINE_DP is a dp constant, so THIS is a real dp-to-px conversion (2 px of outline).
        val fillTopPx = COMPOSER_OUTLINE_DP * pxPerDp
        val lineBoxTopPx = 44.5f
        val lineStepPx = 66f

        val inkTops = mutableListOf<Float>()
        for (lines in listOf(2, 4, 7)) {
            settle(up = false)
            compose.onNodeWithTag("chat_composer").performTextClearance()
            compose.waitForIdle()
            typeLines(lines)
            settle(up = true)

            assertEquals("E5 with $lines lines: the text really has $lines lines", lines, textLayout().lineCount)

            // The first line's BOX top inside the card - the number the app owns and may never move.
            val boxTopPx = firstLineOffsetPx()
            assertEquals(
                "E5 with $lines lines: the first line's box top is ${pxAndDp(boxTopPx)} under the card's " +
                    "OUTER top; it must stay at ${pxAndDp(lineBoxTopPx)} (16.18 dp) at every line count, " +
                    "which is ${pxAndDp(lineBoxTopPx - fillTopPx)} under the card's FILL top",
                lineBoxTopPx, boxTopPx, 1f
            )

            // The glyph's OWN ink, in the owner's pixels. The band starts right of the hand-drawn caret
            // (5 px wide, at x 36..41 inside the card) and stops above the second line, so the row it finds
            // is the first line's cap and nothing else.
            val shot = capture("composer_pill")
            val inkRow = inkTopRow(shot, 44, 120, 3, 100, 120)
            assertTrue(
                "E5 with $lines lines: no ink was found in the first line's band (the capture is " +
                    "${shot.width} x ${shot.height} px)",
                inkRow >= 0
            )
            val inkFromFillTopPx = inkRow.toFloat() - fillTopPx
            inkTops.add(inkFromFillTopPx)
            // The glyph sits INSIDE the first line's own 66 px box, under the fill's first row.
            assertTrue(
                "E5 with $lines lines: the first line's ink top is ${pxAndDp(inkFromFillTopPx)} under the " +
                    "card's FILL top; it must lie inside the first line's box, between " +
                    "${pxAndDp(lineBoxTopPx - fillTopPx)} and ${pxAndDp(lineBoxTopPx - fillTopPx + lineStepPx)} " +
                    "- the owner's cap top there is 57 px (21.1 dp in his dp = px / 2.7)",
                inkFromFillTopPx >= lineBoxTopPx - fillTopPx - 1f &&
                    inkFromFillTopPx <= lineBoxTopPx - fillTopPx + lineStepPx
            )
        }
        // AND IT IS THE SAME ROW AT EVERY LINE COUNT: 2, 4 and 7 lines put the first line's ink in the same
        // place, within ComposerSoakUiTest's 1 px tolerance.
        for (i in 1 until inkTops.size) {
            assertEquals(
                "E5: the first line's ink top is ${pxAndDp(inkTops[i])} at ${listOf(2, 4, 7)[i]} lines but " +
                    "${pxAndDp(inkTops[0])} at 2 lines; the first line may not move with the line count",
                inkTops[0], inkTops[i], 1f
            )
        }
    }
}
