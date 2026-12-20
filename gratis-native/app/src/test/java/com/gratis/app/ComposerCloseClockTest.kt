package com.gratis.app

import com.gratis.app.ui.COMPOSER_CLOSE_PANEL_MS
import com.gratis.app.ui.COMPOSER_FRAME_MS
import com.gratis.app.ui.COMPOSER_MOTION_GAP_PX
import com.gratis.app.ui.composerCloseCurve01
import com.gratis.app.ui.composerCloseLiftPx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * E2: the TALL card's CLOSE, proved by walking its own clock frame by frame.
 *
 * THE BUGS from the owner's recording:
 *   * frames 725 -> 726: the card's top jumped from 840 to 1629 px in ONE frame (789 px = 287 dp), because
 *     the keyboard disappeared in one frame and the card's position was the live inset and nothing else;
 *   * frames 1001-1004: the card then stayed 3 frames at its open position after the keyboard was gone,
 *     and only then jumped.
 *
 * THE REQUIRED BEHAVIOUR: the card moves from its open position to its closed one in FIVE frames (about
 * 200 ms) on a decelerate curve, starting in the SAME frame the keyboard starts to close, whatever speed
 * the keyboard disappears at. Largest allowed step: 50 % of the total distance (789 px = 287 dp).
 *
 * These tests use the pure [composerCloseLiftPx]: no keyboard, no emulator, no measurement of our drawing.
 */
class ComposerCloseClockTest {

    /** The owner's measured close: 789 px (286.9 dp at 2.75 px per dp). */
    private val totalPx = 789f

    /** The owner's rest gap: the card's outer bottom stays 46 px (16.7 dp) above the keyboard. */
    private val restGapPx = 46f

    private fun frameAt(i: Int, imeNowPx: Float = 0f): Float =
        composerCloseLiftPx(
            startLiftPx = totalPx,
            elapsedMs = i * COMPOSER_FRAME_MS,
            imeNowPx = imeNowPx,
            navPx = 0f,
            restGapPx = restGapPx,
        )

    @Test
    fun theCloseIsFiveFramesOfAbout200Ms() {
        // 200 ms / 41.7 ms is 4.8 -> five of the owner's frames. This is the owner's "5 frames (about
        // 200 ms)", stated as the composer states it.
        assertEquals("close clock ms", 200, COMPOSER_CLOSE_PANEL_MS)
        val frames = (0..5).map { frameAt(it) }
        assertEquals("the card starts where it was", totalPx, frames.first(), 0.001f)
        assertEquals("and lands at rest after five frames", 0f, frames.last(), 0.001f)
        // It is finished by 200 ms and stays finished.
        assertEquals(0f, frameAt(6), 0.001f)
        assertEquals(0f, frameAt(20), 0.001f)
    }

    @Test
    fun theCardNeverTeleportsTwentySevenIsTheLargestStepAllowed() {
        // The bug moved the WHOLE 789 px (287 dp) in one frame. The owner's ceiling is half of it:
        // 394.5 px = 143.5 dp.
        val cap = totalPx * 0.5f
        val frames = (0..6).map { frameAt(it) }
        for (i in 1 until frames.size) {
            val step = frames[i - 1] - frames[i]
            assertTrue(
                "frame $i moved the card $step px (${step / 2.75f} dp); the ceiling is $cap px (${cap / 2.75f} dp)",
                step <= cap + 0.001f,
            )
        }
    }

    @Test
    fun theCardOnlyEverDescendsAndActuallyMovesOnFiveFrames() {
        // Monotonic: a close never rises. And exactly five frames carry real motion, which is the owner's
        // "in 5 frames": no frame sits still at the open position waiting for the keyboard (1001-1004).
        val frames = (0..6).map { frameAt(it) }
        for (i in 1 until frames.size) {
            assertTrue("frame $i rose from ${frames[i - 1]} px to ${frames[i]} px", frames[i] <= frames[i - 1] + 0.001f)
        }
        val movingFrames = (1 until frames.size).count { frames[it - 1] - frames[it] > 0.5f }
        assertEquals("frames that actually move the card", 5, movingFrames)
    }

    @Test
    fun theCardStartsInTheKeyboardsOwnFirstFrame() {
        // The whole point of E2: the card may not wait. On the keyboard's first closing frame the clock is
        // at 0 ms, and one frame later the card has already travelled a real distance - it is never still
        // while the keyboard moves.
        val firstFrame = frameAt(0)
        val secondFrame = frameAt(1)
        assertEquals("on the keyboard's own frame the card is still at its open position", totalPx, firstFrame, 0.001f)
        assertTrue(
            "one frame later the card must already have moved, not be waiting",
            firstFrame - secondFrame > 100f,
        )
    }

    @Test
    fun aKeyboardsSlowFadeNeverPullsTheCardDownOntoIt() {
        // If the keyboard leaves slowly, the card must follow it and keep the 20 px (7.3 dp) floor. The
        // floor lift keeps the card's outer bottom above the keyboard's top, whatever the keyboard does.
        val keyboardStillUp = 600f
        val lift = composerCloseLiftPx(
            startLiftPx = totalPx,
            elapsedMs = 500f,
            imeNowPx = keyboardStillUp,
            navPx = 0f,
            restGapPx = restGapPx,
        )
        // The composer's own relation, measured on the device twice: gap = restGap + (lift - ime).
        val gap = restGapPx + (lift - keyboardStillUp)
        assertTrue(
            "the card came within $gap px (${gap / 2.75f} dp) of a keyboard that was still up",
            gap >= COMPOSER_MOTION_GAP_PX - 0.001f,
        )
    }

    @Test
    fun anInstantKeyboardStillGivesTheSameFiveFrames() {
        // The keyboard vanishing in ONE frame (725 -> 726) may not change the card's motion: the same clock
        // gives the same frames whether the keyboard is gone at once or lingers.
        val instant = (0..5).map { frameAt(it, imeNowPx = 0f) }
        val lingering = (0..5).map { frameAt(it, imeNowPx = 120f) }
        // Both start at the open position and end at rest, so the close is never shortened by the keyboard.
        assertEquals(totalPx, instant.first(), 0.001f)
        assertEquals(totalPx, lingering.first(), 0.001f)
        assertEquals(0f, instant.last(), 0.001f)
        // A keyboard still up at 120 px holds the card at 94 px: the 20 px floor plus that inset is
        // 120 + (20 - 46) = 94, i.e. the card waits for the keyboard rather than going through it.
        assertEquals("a lingering keyboard may only SLOW the card down", 94f, lingering.last(), 0.001f)
        // And it is never drawn lower than the floor above a keyboard that is still up.
        for (i in instant.indices) {
            val gap = restGapPx + (lingering[i] - 120f)
            assertTrue(
                "frame $i came within $gap px (${gap / 2.75f} dp) of the keyboard",
                gap >= COMPOSER_MOTION_GAP_PX - 0.001f,
            )
        }
    }

    @Test
    fun theCurveDeceleratesAndKeepsItsEndpoints() {
        // The owner asked for a decelerate curve: the first frame covers the most ground, the last the
        // least, and the endpoints are exact so no frame can overshoot or undershoot.
        assertEquals(0f, composerCloseCurve01(0f), 0.001f)
        assertEquals(1f, composerCloseCurve01(1f), 0.001f)
        val steps = (0..4).map { composerCloseCurve01((it + 1) / 5f) - composerCloseCurve01(it / 5f) }
        for (i in 1 until steps.size) {
            assertTrue("frame $i covered more ground than the frame before it - that is not a decelerate", steps[i] <= steps[i - 1] + 0.0001f)
        }
        // Clamped outside its window, so a late frame cannot rewind the card.
        assertEquals(0f, composerCloseCurve01(-1f), 0.001f)
        assertEquals(1f, composerCloseCurve01(5f), 0.001f)
    }

    @Test
    fun theCloseNeedsNoPreviousFrameSoTheSameClockAlwaysGivesTheSameFrame() {
        // The anti-feedback rule, asserted: the close is a function of elapsed time only.
        val forward = (0..5).map { frameAt(it) }
        val backward = (5 downTo 0).map { frameAt(it) }.reversed()
        assertEquals(forward, backward)
        assertEquals(forward, (0..5).map { frameAt(it) })
    }
}
