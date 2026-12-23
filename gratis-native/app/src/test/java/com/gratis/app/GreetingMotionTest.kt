// A — THE GREETING MOVES IN THE BOX'S FRAMES AND NEVER SNAPS.
//
// The owner's recording showed the logo going 934 -> 542 px (open) and 543 -> 933 px (close) in ONE step.
// The cause was in the G2 keyframes: the fractions 0.30 / 0.75 / 0.94 / 1.00 were written into `keyframes`
// as ABSOLUTE values, so the Animatable (holding about -390 px) only ever reached about 1 px and the real
// move happened in a single step when the animation ended. See COMPOSER_DONE.md, round A-E STEP 0.
//
// These tests drive the REAL Animatable with the REAL specs under a CONTROLLED CLOCK
// (compose.mainClock.autoAdvance = false, one 42 ms step per frame) and assert what the recording asks
// for: real intermediate positions on every frame, no backwards step, no overshoot, the target at the end,
// and a mid-move retarget that continues from the current value instead of snapping.
package com.gratis.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.gratis.app.ui.greetingBoxMoveSpec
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

    private fun intermediate(samples: List<Float>): Int =
        samples.count { it < -20f && it > -370f }

    @Test
    fun aTheOpenAnimationShowsTheOwnersFramesInsteadOfOneStep() {
        // The open travel is 390 px (980 closed, 590 open). 17 % of it is 66.3 px on the first frame and
        // 51 % is 198.9 px on the second - the OLD spec sat between 0 and about 1 px and then jumped.
        val anim = Animatable(0f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(Unit) { anim.animateTo(-390f, greetingBoxMoveSpec(0f, -390f, opening = true)) }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        val samples = mutableListOf<Float>()
        repeat(14) {
            compose.mainClock.advanceTimeBy(frameMs)
            samples.add(anim.value)
        }
        compose.mainClock.autoAdvance = true

        assertTrue("the open glide must show real intermediate positions, had $samples", intermediate(samples) >= 3)
        assertTrue(
            "by the second frame the logo must have covered at least 17 % (66.3 px) of the distance: $samples",
            samples[1] <= -40f
        )
        for (i in 1 until samples.size) {
            assertTrue("never backwards: $samples", samples[i] <= samples[i - 1] + 0.01f)
        }
        for (v in samples) assertTrue("never past the target: $samples", v >= -390.01f)
        assertEquals("it ends on the target", -390f, anim.value, 0.5f)
    }

    @Test
    fun aTheCloseAnimationShowsTheBoxesFramesInsteadOfOneStep() {
        // Close: same timing as the box (CLOSE_Q at 42/83/.../412 ms). The OLD spec had `0f at 0`, which
        // snapped a closing logo to zero on the first frame; these samples must be between the endpoints.
        val anim = Animatable(-390f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(Unit) { anim.animateTo(0f, greetingBoxMoveSpec(-390f, 0f, opening = false)) }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        val samples = mutableListOf<Float>()
        repeat(16) {
            compose.mainClock.advanceTimeBy(frameMs)
            samples.add(anim.value)
        }
        compose.mainClock.autoAdvance = true

        assertTrue("the close glide must show real intermediate positions, had $samples", intermediate(samples) >= 3)
        assertTrue("the first frame must not jump straight to zero: $samples", samples.first() < -100f)
        for (i in 1 until samples.size) {
            assertTrue("never forwards again: $samples", samples[i] >= samples[i - 1] - 0.01f)
        }
        for (v in samples) assertTrue("never past the closed offset: $samples", v <= 0.01f)
        assertEquals("it ends on the closed offset", 0f, anim.value, 0.5f)
    }

    @Test
    fun aRetargetMidMoveContinuesFromTheCurrentValue() {
        val anim = Animatable(0f)
        var phase by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LaunchedEffect(phase) {
                if (phase == 0) {
                    anim.animateTo(-390f, greetingBoxMoveSpec(anim.value, -390f, opening = true))
                } else {
                    anim.animateTo(0f, greetingBoxMoveSpec(anim.value, 0f, opening = false))
                }
            }
        }
        compose.mainClock.advanceTimeBy(frameMs)
        repeat(3) { compose.mainClock.advanceTimeBy(frameMs) }
        val before = anim.value
        assertTrue("the open glide must be under way before the retarget: $before", before < -60f && before > -390f)

        compose.runOnUiThread { phase = 1 }
        compose.mainClock.advanceTimeBy(frameMs)
        val after = anim.value
        compose.mainClock.autoAdvance = true

        assertTrue("a mid-move retarget must not snap to the new target: $before -> $after", after < 0f)
        assertTrue("it must continue from the current value, not jump: $before -> $after", after >= before - 0.01f)
        assertTrue(
            "it may cover only the first close frame's share of the way back: $before -> $after",
            after < before + 0.5f * (-before)
        )

        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(800)
        assertEquals("and it continues to the closed offset", 0f, anim.value, 0.5f)
        compose.mainClock.autoAdvance = true
    }
}
