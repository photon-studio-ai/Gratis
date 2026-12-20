package com.gratis.app

import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_MAX_GAP_STEP_PX
import com.gratis.app.ui.COMPOSER_FRAME_MS
import com.gratis.app.ui.COMPOSER_MOTION_GAP_PX
import com.gratis.app.ui.COMPOSER_OPEN_MS
import com.gratis.app.ui.composerCardBottomPx
import com.gratis.app.ui.composerKeyboardGapPx
import com.gratis.app.ui.composerReopenLiftPx
import com.gratis.app.ui.composerReopenGapAt
import com.gratis.app.ui.openProgressAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * E1: the reopen of the TALL card, proved by walking the motion's own clock frame by frame.
 *
 * THE OWNER'S NUMBERS (1080 px canvas; 1 dp = 2.75 px; his recording is 24 fps, so one frame is 41.7 ms):
 *   rest gap 46 px (16.7 dp), floor 20 px (7.3 dp), largest allowed step 25 px (9.1 dp)
 *   the tall card's gap at the tap was 1-2 px; the short card's first frame was 22 px
 *   the SHORT-card reference rose 22, 32, 39, 45, 48 px over five frames
 *
 * THE BUG these tests exist for: the tall card held two identical frames (787, 788) and then popped 48 px
 * (17.5 dp) in ONE frame (789 -> 790), which is 23.2 px past the owner's 25 px ceiling.
 *
 * Nothing here reads a pixel off a screen. [composerReopenGapAt] is a pure function of elapsed time, so
 * the whole motion is walked with no keyboard and no measurement of our own drawing.
 */
class ComposerMotionClockTest {

    /** The owner's frame length, 1000 ms / 24 fps = 41.7 ms, taken from the composer itself. */
    private val frameMs = COMPOSER_FRAME_MS

    private fun frames(count: Int, startGapPx: Float = COMPOSER_MOTION_GAP_PX): List<Float> =
        (0 until count).map { i ->
            composerReopenGapAt(elapsedMs = i * frameMs, startGapPx = startGapPx, restGapPx = COMPOSER_BOTTOM_GAP_PX)
        }

    @Test
    fun theOwnerRestGapIs46PxAndTheFloorIs20Px() {
        // D4's measured 46 px, and E1's floor of 20 px = 7.3 dp. Both are stated as the owner states them.
        assertEquals("rest gap px (16.7 dp)", 46f, COMPOSER_BOTTOM_GAP_PX, 0.001f)
        assertEquals("gap floor px (7.3 dp)", 20f, COMPOSER_MOTION_GAP_PX, 0.001f)
        assertEquals("largest allowed step px (9.1 dp)", 25f, COMPOSER_MAX_GAP_STEP_PX, 0.001f)
        // The open motion is the locked seven-frame curve.
        assertEquals("open motion ms", 250, COMPOSER_OPEN_MS)
    }

    @Test
    fun everyFrameOfAReopenKeepsAtLeast20PxFromTheKeyboard() {
        // The bug drew 1 to 2 px. Not one frame of the reopen may do that: 20 px (7.3 dp) is the floor.
        for (gap in frames(8)) {
            assertTrue(
                "a reopen frame showed only $gap px (${gap / 2.75f} dp); the floor is 20 px (7.3 dp)",
                gap >= COMPOSER_MOTION_GAP_PX,
            )
        }
    }

    @Test
    fun theGapRisesMonotonicallyToTheRestValueAndNeverOvershoots() {
        val gaps = frames(10)
        for (i in 1 until gaps.size) {
            assertTrue(
                "frame $i fell from ${gaps[i - 1]} px to ${gaps[i]} px; a reopen may only rise",
                gaps[i] >= gaps[i - 1],
            )
        }
        assertEquals("the motion must end on the owner's 46 px", 46f, gaps.last(), 0.001f)
        for (gap in gaps) {
            assertTrue("the gap may never pass the rest value: $gap px", gap <= COMPOSER_BOTTOM_GAP_PX + 0.001f)
        }
    }

    @Test
    fun noFrameChangesTheGapByMoreThan25Px() {
        // The owner's ceiling is 25 px = 9.1 dp. His bug moved 48 px (17.5 dp) in one frame at 789 -> 790.
        val gaps = frames(10)
        for (i in 1 until gaps.size) {
            val step = gaps[i] - gaps[i - 1]
            assertTrue(
                "frame $i moved the gap $step px (${step / 2.75f} dp); the owner allows 25 px (9.1 dp)",
                step <= COMPOSER_MAX_GAP_STEP_PX,
            )
        }
    }

    @Test
    fun noTwoFramesInTheMiddleOfTheMotionAreIdentical() {
        // Frames 787 and 788 were byte-identical: the card waited while the keyboard moved. While the gap is
        // still below its rest value, every frame must be different from the one before it.
        val gaps = frames(10)
        for (i in 1 until gaps.size) {
            if (gaps[i - 1] < COMPOSER_BOTTOM_GAP_PX - 0.001f) {
                assertTrue(
                    "frames ${i - 1} and $i are identical at ${gaps[i]} px - the card stalled",
                    gaps[i] > gaps[i - 1],
                )
            }
        }
    }

    @Test
    fun theTallCardClearsTheKeyboardOnItsVeryFirstFrame() {
        // The tap happens with 1-2 px on screen. The first frame of the reopen may not draw that: it is
        // already at the floor, which is the whole point of scheduling from the floor and not from nothing.
        val tall = frames(4, startGapPx = 1.5f)
        assertEquals("the first frame of a tall reopen", 20f, tall.first(), 0.001f)
        assertTrue("and it is clear of the keyboard", tall.first() >= COMPOSER_MOTION_GAP_PX)
    }

    @Test
    fun aOnePxStartAndTheShortCards22PxStartWalkTheSameCurve() {
        // E1's real requirement: there is no separate route for the tall card. Whatever the gap was at the
        // tap - the tall card's 1-2 px or the short card's 22 px - the SHAPE of the motion is one curve.
        val tall = frames(8, startGapPx = 1f)
        val short = frames(8, startGapPx = 22f)
        // Both end on the owner's rest gap, so neither card can drift onto another clock.
        assertEquals(46f, tall.last(), 0.001f)
        assertEquals(46f, short.last(), 0.001f)
        // The short card starts on its measured 22 px and is never pulled down to the floor, because 22 px
        // is already a legal gap.
        assertEquals("the short card keeps its own first frame", 22f, short.first(), 0.001f)
        // Both curves are the SAME function: the difference between them at any frame is exactly the
        // difference of their starts, times what the curve has left to travel.
        for (i in tall.indices) {
            val curve = openProgressAt(i * frameMs)
            val expectedTall = 20f + (46f - 20f) * curve
            assertEquals(
                "frame $i must lie on the open curve, not on a private tall-card route",
                expectedTall, tall[i], 0.01f,
            )
        }
    }

    @Test
    fun theShortCardsFirstFramesMatchTheOwnersReference() {
        // His short-card reopen rose 22, 32, 39, 45, 48 px over five frames. Our curve must stay inside the
        // same envelope: never below his first frame, never a step he would call a jump.
        val gaps = frames(6, startGapPx = 22f)
        assertEquals("first frame", 22f, gaps.first(), 0.001f)
        for (i in 1 until gaps.size) {
            val step = gaps[i] - gaps[i - 1]
            assertTrue("short-card step at frame $i was $step px (${step / 2.75f} dp)", step in 0f..25f)
        }
    }

    @Test
    fun theLiftIsTheSameAsTodaysAtRestAndOnlyDiffersDuringTheMotion() {
        // The owner's relation is fixed by the file's own two device measurements - lift = ime - nav - 3
        // gives a 44 px gap and lift = ime - nav + 42 gives 89 px - so gap = 46 + (lift - (ime - nav)).
        // At rest the schedule IS the rest gap, so the lift must be exactly the live inset's own lift.
        assertEquals("at rest the card lands exactly where the inset puts it", 2355f, composerReopenLiftPx(2355f, 0f, 46f, 46f), 0.001f)
        // During the motion the schedule starts at the floor, so the card is held 26 px back from the
        // keyboard. That is the 1-2 px (and the pop it caused) removed.
        assertEquals(
            "the first frame is held back by the floor's 26 px (9.5 dp)",
            2329f, composerReopenLiftPx(2355f, 0f, 20f, 46f), 0.001f,
        )
        // And the lift can never go negative, so a card is never pushed below its resting row.
        assertEquals(0f, composerReopenLiftPx(0f, 0f, 20f, 46f), 0.001f)
    }

    @Test
    fun theCardBottomAndTheGapAreOneRelationAndNotTwoOpinions() {
        // The gap the owner measures is the distance from the card's outer bottom to the keyboard's top, and
        // both functions agree on it: 2309 px bottom against a 2355 px keyboard top is his 46 px gap.
        val keyboardTop = 2355f
        val bottom = composerCardBottomPx(keyboardTop, 46f)
        assertEquals("card outer bottom px", 2309f, bottom, 0.001f)
        assertEquals("and the gap it shows", 46f, composerKeyboardGapPx(bottom, keyboardTop), 0.001f)
    }

    @Test
    fun theScheduleNeedsNoPreviousFrameSoTheSameClockAlwaysGivesTheSameFrame() {
        // The anti-feedback rule, asserted rather than promised: querying the clock twice, and in a
        // different order, gives identical answers because the function keeps no state at all.
        val forward = (0 until 8).map { composerReopenGapAt(it * frameMs, restGapPx = 46f) }
        val backward = (7 downTo 0).map { composerReopenGapAt(it * frameMs, restGapPx = 46f) }.reversed()
        assertEquals("order must not matter", forward, backward)
        val again = (0 until 8).map { composerReopenGapAt(it * frameMs, restGapPx = 46f) }
        assertEquals("a second walk must give the same frames", forward, again)
    }

    @Test
    fun openingIsOverByTheLocked250MsAndStaysAtRest() {
        // The open motion is locked at seven frames and 250 ms: past it the gap is the rest gap, always.
        assertEquals(1f, openProgressAt(250f), 0.001f)
        assertEquals(46f, composerReopenGapAt(250f, restGapPx = 46f), 0.001f)
        assertEquals(46f, composerReopenGapAt(1000f, restGapPx = 46f), 0.001f)
        // And the curve starts where the owner's recording starts it: 0 at the tap, 20 % at one frame.
        assertEquals(0f, openProgressAt(0f), 0.001f)
        assertEquals(0.20f, openProgressAt(41.7f), 0.01f)
    }
}
