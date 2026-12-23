// ROUND 3 (owner, 2026-12-23): THE GREETING'S MOVEMENT.
//
// The owner's order: "No separate animator, delay, target state or LaunchedEffect for keyboard
// open/close. Remove the 17/51/71/86/93/96/98/100 timing I gave before. ... keep the smooth glide
// when a line is added or removed."
//
// So the box-synced greeting clocks are GONE (the tests that pinned them were replaced in
// GreetingLogoTest by the tests of the new contract: the greeting is the box's own top-edge progress,
// see GreetingFollowsBoxUiTest for the real-app frame-by-frame proof). What remains animated is the
// LINE glide only: adding or removing a text line, or typing the first character, moves the greeting
// on the owner's G2 curve (0.30 / 0.75 / 0.94 / 1.00 of the distance at 41 / 82 / 124 / 165 ms).
//
// These tests drive the REAL Animatable with the REAL spec under a CONTROLLED CLOCK
// (compose.mainClock.autoAdvance = false, one 42 ms step per frame) and assert the glide shows real
// intermediate positions, never goes backwards, never overshoots, and a retarget mid-move continues
// from the current value instead of snapping.
package com.gratis.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.gratis.app.ui.greetingLineMoveSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GreetingMotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** 41.7 ms is one frame of the owner's 24 fps recording; the owner writes its rounded 42 ms. */
    private val frameMs = 42L

    @Test
    fun aLineAddedGlidesOnTheG2CurveInsteadOfJumping() {
        // extra lines 1 -> 2: the glide covers 0.30 / 0.75 / 0.94 / 1.00 at 41 / 82 / 124 / 165 ms.
        val anim = Animatable(1f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(Unit) { anim.animateTo(2f, greetingLineMoveSpec(1f, 2f)) }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        val samples = mutableListOf<Float>()
        repeat(5) {
            compose.mainClock.advanceTimeBy(frameMs)
            samples.add(anim.value)
        }
        compose.mainClock.autoAdvance = true

        // The exact phase of the first sample depends on when the effect's first frame landed on the
        // held clock, so the assertions are about the SHAPE of the glide, not one index: real
        // intermediate values (the G2 curve is pinned exactly by greetingTheGlideFractionsAreTheOwnersStops
        // and greetingLineMoveSpec is built from the same arrays), monotone, no overshoot, target reached.
        assertTrue(
            "the line glide must show real intermediate positions (not a jump), had $samples",
            samples.count { it > 1.05f && it < 1.95f } >= 2
        )
        assertTrue("the first sampled frame must already have moved a real share: $samples", samples[0] > 1.05f)
        assertTrue("the first sampled frame must not already be at the target: $samples", samples[0] < 2f)
        for (i in 1 until samples.size) {
            assertTrue("never backwards: $samples", samples[i] >= samples[i - 1] - 0.0001f)
        }
        for (v in samples) assertTrue("never past the target: $samples", v <= 2.0001f)
        assertEquals("it ends on the target", 2f, anim.value, 0.001f)
    }

    @Test
    fun aLineRemovedGlidesBackOnTheSameCurve() {
        // extra lines 2 -> 1: the same distances, measured from the current value.
        val anim = Animatable(2f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(Unit) { anim.animateTo(1f, greetingLineMoveSpec(2f, 1f)) }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        val samples = mutableListOf<Float>()
        repeat(5) {
            compose.mainClock.advanceTimeBy(frameMs)
            samples.add(anim.value)
        }
        compose.mainClock.autoAdvance = true

        assertTrue(
            "the line glide must show real intermediate positions (not a jump), had $samples",
            samples.count { it < 1.95f && it > 1.05f } >= 2
        )
        assertTrue("the first sampled frame must not jump straight to the target: $samples", samples[0] > 1.05f)
        for (i in 1 until samples.size) {
            assertTrue("never forwards again: $samples", samples[i] <= samples[i - 1] + 0.0001f)
        }
        for (v in samples) assertTrue("never past the target: $samples", v >= 0.9999f)
        assertEquals("it ends on the target", 1f, anim.value, 0.001f)
    }

    @Test
    fun aRetargetMidMoveContinuesFromTheCurrentValue() {
        val anim = Animatable(1f)
        var phase by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(phase) {
                if (phase == 0) {
                    anim.animateTo(3f, greetingLineMoveSpec(anim.value, 3f))
                } else {
                    anim.animateTo(1f, greetingLineMoveSpec(anim.value, 1f))
                }
            }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        repeat(1) { compose.mainClock.advanceTimeBy(frameMs) }
        val before = anim.value
        assertTrue("the glide must be under way before the retarget: $before", before > 1.2f && before < 3f)

        compose.runOnUiThread { phase = 1 }
        compose.mainClock.advanceTimeBy(frameMs)
        val after = anim.value
        compose.mainClock.autoAdvance = true

        assertTrue("a mid-move retarget must not snap to the new target: $before -> $after", after > 1f)
        assertTrue("it must continue from the current value, not jump back: $before -> $after", after <= before + 0.0001f)

        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(800)
        assertEquals("and it continues to the new target", 1f, anim.value, 0.001f)
        compose.mainClock.autoAdvance = true
    }
}
