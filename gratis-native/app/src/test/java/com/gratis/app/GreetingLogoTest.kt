package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_PX_PER_DP
import com.gratis.app.ui.GREETING_CLOSE_STOP_MS
import com.gratis.app.ui.GREETING_IDLE_EXTRA_PAD_DP
import com.gratis.app.ui.GREETING_IDLE_LOGO_DP
import com.gratis.app.ui.GREETING_LETTERS_GAP_PX
import com.gratis.app.ui.GREETING_LETTERS_GAP_TODAY_PX
import com.gratis.app.ui.GREETING_LETTERS_LIFT_PX
import com.gratis.app.ui.GREETING_LETTERS_TOP_GAP_PX
import com.gratis.app.ui.GREETING_LOGO_BOX_PX
import com.gratis.app.ui.GREETING_LOGO_OPEN_TRAVEL_DP
import com.gratis.app.ui.GREETING_LOGO_SIZE_DP
import com.gratis.app.ui.GREETING_MOVE_STOP_FRACTION
import com.gratis.app.ui.GREETING_MOVE_STOP_MS
import com.gratis.app.ui.GREETING_OPEN_STOP_FRACTION
import com.gratis.app.ui.GREETING_OPEN_STOP_MS
import com.gratis.app.ui.GREETING_RING_INK_PX
import com.gratis.app.ui.GREETING_RING_INK_INSET_PX
import com.gratis.app.ui.GREETING_TOP_TRIM_DP
import com.gratis.app.ui.HomeSpec
import com.gratis.app.ui.greetingCloseFractionAt
import com.gratis.app.ui.greetingLogoTopDp
import com.gratis.app.ui.greetingMoveFraction
import com.gratis.app.ui.greetingOffsetAtFraction
import com.gratis.app.ui.greetingOpenFractionAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * G1: THE GREETING LOGO NEVER SHRINKS OR FADES FOR 1..7 LINES; ONLY ITS TOP MOVES.
 *
 * The owner's numbers are px on his 1080 px screen. The code converts them with [COMPOSER_PX_PER_DP]
 * (the phone's real 2.75 px per dp), so multiplying the dp result back by 2.75 has to land on his px
 * series within half a pixel:
 *   closed, empty box ............... 980
 *   open:    590, 557, 524, 491, 458, 425, 392   = 590 - 33 * (lines - 1)
 *   closed:  980, 914, 848, 782, 716, 650, 584   = 980 - 66 * (lines - 1)
 * The travel between closed and open is 390 px, the logo box is a constant (HomeSpec.RingDp = 76.06 dp),
 * and the only floor is an ink top at/above 330 px (not reached by 1..7 lines).
 *
 * THE FRAME: these y values are the tops of the ring's VISIBLE INK, not of the 76.06 dp box - his own
 * 161 / 49 letter pair proves it, and [greetingTheOwnerLettersPairMatchesTheRingInk] is that proof.
 *
 * G2: the greeting GLIDES to its target on the owner's four stops (0.30 / 0.75 / 0.94 / 1.00 of the
 * distance at 41 / 82 / 124 / 165 ms). [greetingTheGlideFractionsAreTheOwnersStops] tests the pure map
 * the AnimationSpec is built from.
 */
class GreetingLogoTest {

    @Test
    fun g1TheLogoSizeNeverChangesAcrossOneToSevenLines() {
        // The size is a constant: it must equal HomeSpec.RingDp (76.06 dp) for every line count, so it can
        // never be squeezed by the composer's remaining height again, and G1 does not resize the mark.
        for (lines in 1..COMPOSER_MAX_LINES) {
            assertEquals(
                "line $lines: the logo box must stay 76.06 dp (205.4 px at the owner's 2.7, " +
                    "209.2 px at the phone's 2.75) - it may never depend on the line count",
                76.06f, GREETING_LOGO_SIZE_DP, 0.001f
            )
            assertEquals(
                "line $lines: GREETING_LOGO_SIZE_DP must be HomeSpec.RingDp (76.06 dp = " +
                    "205.4 px at the owner's 2.7, 209.2 px at the phone's 2.75)",
                HomeSpec.RingDp, GREETING_LOGO_SIZE_DP, 0.001f
            )
        }
    }

    @Test
    fun g1TheLogoTopClosedAndEmptyIsNineHundredEightyPixels() {
        // The idle greeting: keyboard down, empty box. One number, and it is the new base of everything.
        val actualPx = greetingLogoTopDp(1, 0f, hasText = false) * COMPOSER_PX_PER_DP
        assertEquals(
            "closed empty: target 980 px (362.96 dp at the phone's 2.75, 363.0 dp at the owner's 2.7); " +
                "got $actualPx px",
            980f, actualPx, 0.5f
        )
    }

    @Test
    fun g1TheLogoTopOpenIsTheMeasuredSeries() {
        for (lines in 1..COMPOSER_MAX_LINES) {
            val targetPx = 590f - 33f * (lines - 1)
            val actualPx = greetingLogoTopDp(lines, 1f, hasText = true) * COMPOSER_PX_PER_DP
            assertEquals(
                "open, $lines lines: target ${targetPx.toInt()} px " +
                    "(${targetPx / 2.7f} dp at the owner's 2.7, ${targetPx / COMPOSER_PX_PER_DP} dp at " +
                    "the phone's 2.75); got $actualPx px",
                targetPx, actualPx, 0.5f
            )
        }
    }

    @Test
    fun g1TheLogoTopClosedWithTextIsTheMeasuredSeries() {
        for (lines in 1..COMPOSER_MAX_LINES) {
            val targetPx = 980f - 66f * (lines - 1)
            val actualPx = greetingLogoTopDp(lines, 0f, hasText = true) * COMPOSER_PX_PER_DP
            assertEquals(
                "closed with text, $lines lines: target ${targetPx.toInt()} px " +
                    "(${targetPx / 2.7f} dp at the owner's 2.7, ${targetPx / COMPOSER_PX_PER_DP} dp at " +
                    "the phone's 2.75); got $actualPx px",
                targetPx, actualPx, 0.5f
            )
        }
    }

    @Test
    fun g1TheTravelIsThreeHundredNinetyPixels() {
        // 980 (closed, empty) - 590 (open, one line) = 390 px, and it is expressed once, in dp.
        assertEquals(
            "the open travel must be 390 px = ${390f / COMPOSER_PX_PER_DP} dp at the phone's 2.75",
            390f, GREETING_LOGO_OPEN_TRAVEL_DP * COMPOSER_PX_PER_DP, 0.5f
        )
    }

    @Test
    fun g1TheLogoNeverRisesAboveTheFloor() {
        // 330 px = 122.2 dp at the owner's 2.7, 120.0 dp at the phone's 2.75. The owner allows a fade
        // only if the top would pass this floor; 1..7 lines never reach it, so alpha stays 1.
        for (lines in 1..COMPOSER_MAX_LINES) {
            for (position in listOf(0f, 0.5f, 1f)) {
                val topPx = greetingLogoTopDp(lines, position, hasText = true) * COMPOSER_PX_PER_DP
                assertTrue(
                    "lines $lines at position $position: top is $topPx px " +
                        "(${topPx / COMPOSER_PX_PER_DP} dp at the phone's 2.75, ${topPx / 2.7f} dp at " +
                        "the owner's 2.7) - it must never rise above the 330 px floor " +
                        "(122.2 dp at the owner's 2.7, 120.0 dp at the phone's 2.75)",
                    topPx >= 330f - 0.5f
                )
            }
        }
    }

    @Test
    fun g1TheLogoMovesWithTheCardPosition() {
        // As the card opens (position 0 -> 1) the logo top may only stay level or move up, never down,
        // for every line count. One pure function drives it, so every open/close frame moves with the card.
        for (lines in 1..COMPOSER_MAX_LINES) {
            var previousPx = 1000f
            for (position in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val topPx = greetingLogoTopDp(lines, position, hasText = true) * COMPOSER_PX_PER_DP
                assertTrue(
                    "lines $lines at position $position: top is $topPx px " +
                        "(${topPx / COMPOSER_PX_PER_DP} dp at the phone's 2.75, ${topPx / 2.7f} dp at " +
                        "the owner's 2.7) - it must be non-increasing as the card opens; " +
                        "previous was $previousPx px",
                    topPx <= previousPx + 0.01f
                )
                previousPx = topPx
            }
        }
    }

    @Test
    fun greetingTheOwnerLettersPairMatchesTheRingInk() {
        // HIS TWO NUMBERS, AND WHAT THEY PROVE. He states that the letters' glyph top starts 161 px below
        // the logo's top and that the visible gap from the logo's bottom up to the letters is 49 px, so
        // the ring between them is 161 - 49 = 112 px. The box that draws the mark is 76.06 dp = 209.17 px,
        // but the INK inside it is 276/512 of that box = 112.75 px - his 112 to the pixel. So his y values
        // are ink tops, and this assertion is what keeps the two halves of his measurement from drifting.
        assertEquals(
            "161 - 49 must be the ring's visible ink (76.06 dp * 276/512 * 2.75 = 112.75 px at the " +
                "phone's 2.75, 112.28 px at his 2.7); got ${GREETING_LETTERS_TOP_GAP_PX - GREETING_LETTERS_GAP_PX} px " +
                "against ${GREETING_RING_INK_PX} px of ink",
            112f, GREETING_LETTERS_TOP_GAP_PX - GREETING_LETTERS_GAP_PX, 1.5f
        )
        assertEquals(
            "the ink of the 76.06 dp box must be RingDp * 276/512 * 2.75 = 112.75 px",
            GREETING_RING_INK_PX, (GREETING_LETTERS_TOP_GAP_PX - GREETING_LETTERS_GAP_PX), 1.5f
        )
        // And the box is not the ink: it is 209.17 px, with 48.21 px of empty box above and below.
        assertTrue(
            "the box must be larger than its ink - 76.06 dp * 2.75 = ${GREETING_LOGO_BOX_PX} px of box " +
                "around ${GREETING_RING_INK_PX} px of ink",
            GREETING_LOGO_BOX_PX > GREETING_RING_INK_PX
        )
        assertEquals(
            "the empty box above the ink is (209.17 - 112.75) / 2 = 48.21 px = 17.53 dp",
            48.21f, GREETING_RING_INK_INSET_PX, 0.05f
        )
        assertEquals(
            "the inset is half the difference between the box and its ink",
            (GREETING_LOGO_BOX_PX - GREETING_RING_INK_PX) / 2f, GREETING_RING_INK_INSET_PX, 0.001f
        )
    }

    @Test
    fun greetingTheOwnerLettersMoveFromNinetyFourToFortyNinePixels() {
        // TODAY the gap is 94 px and the letters' glyph top sits 76.06 dp + 10 dp spacer + ascent below the
        // ring's box top; the owner wants 49 px. The delta is measured, never guessed: 94 - 49 = 45 px.
        assertEquals(94f, GREETING_LETTERS_GAP_TODAY_PX, 0.001f)
        assertEquals(49f, GREETING_LETTERS_GAP_PX, 0.001f)
        assertEquals(
            "the letters must rise by exactly 94 - 49 = 45 px",
            45f, GREETING_LETTERS_GAP_TODAY_PX - GREETING_LETTERS_GAP_PX, 0.001f
        )
        assertEquals("and that is the constant the UI applies", 45f, GREETING_LETTERS_LIFT_PX, 0.001f)
        // AFTER the move the visible gap is the owner's 49 px: 161 px to the glyph top minus the ink.
        assertEquals(
            "after the 45 px lift the visible gap must be 161 - 112.75 = 48.25 px, his 49 px",
            49f, GREETING_LETTERS_TOP_GAP_PX - GREETING_RING_INK_PX, 1.5f
        )
    }

    @Test
    fun g1TheIdleSeriesIsPlacedByTheBoxTopNotByTheOld844Note() {
        // B (owner's recording 2026-12-23): the greeting landed at 933/934 px closed and 543 px open
        // (owner: 980 and 590). The old equation assumed 844 px was a BOX top; it is not - the helper
        // places the block at (GREETING_IDLE_LOGO_DP - GREETING_TOP_TRIM_DP + extraPad) dp, so the box
        // top is what must be checked, and the ink top is the box top plus the ink inset.
        val boxTopPx = (GREETING_IDLE_LOGO_DP - GREETING_TOP_TRIM_DP + GREETING_IDLE_EXTRA_PAD_DP) * COMPOSER_PX_PER_DP
        assertEquals(
            "the box top must be 980 - 48.21 = 931.79 px so the INK lands on 980: " +
                "(${GREETING_IDLE_LOGO_DP} - ${GREETING_TOP_TRIM_DP} + ${GREETING_IDLE_EXTRA_PAD_DP}) x $COMPOSER_PX_PER_DP = $boxTopPx",
            931.79f, boxTopPx, 0.5f
        )
        assertEquals(
            "and the ink top is box top + 48.21 px = 980 px",
            980f, boxTopPx + GREETING_RING_INK_INSET_PX, 0.5f
        )
        assertEquals(
            "and the open one-line top is the same series: 980 - 390 = 590 px",
            590f, 980f - 390f, 0.001f
        )
        // A LOOSE BOUND ON PURPOSE: the pad is derived from the unchanged helper's 23 dp trim, so the
        // bound pins the correction (the old 31.93 dp pad was 47.6 px / 17.31 dp short) without pinning
        // the last decimal of another file's constants.
        assertTrue(
            "the extra idle pad is $GREETING_IDLE_EXTRA_PAD_DP dp; it must sit in 48.5..50.0 dp " +
                "(338.833 dp of box top minus the helper's 289.593 dp = 49.240 dp; the old 31.93 dp was 47.6 px high)",
            GREETING_IDLE_EXTRA_PAD_DP >= 48.5f && GREETING_IDLE_EXTRA_PAD_DP <= 50.0f
        )
    }

    @Test
    fun greetingTheGlideFractionsAreTheOwnersStops() {
        // G2: the greeting glides instead of jumping. The stops are 0.30 / 0.75 / 0.94 / 1.00 of the
        // remaining distance at 41 / 82 / 124 / 165 ms, and the AnimationSpec is built from these same
        // arrays, so the spec and this test cannot disagree.
        val expected = listOf(0L to 0.00f, 41L to 0.30f, 82L to 0.75f, 124L to 0.94f, 165L to 1.00f)
        for ((ms, fraction) in expected) {
            assertEquals(
                "at $ms ms the offset must have covered $fraction of the distance",
                fraction, greetingMoveFraction(ms), 0.02f
            )
        }
        // It is finished and stays finished: a late sample cannot push past 1.00 (no overshoot).
        assertEquals("at 200 ms it must be done", 1f, greetingMoveFraction(200), 0.02f)
        assertEquals("and it never reverses past the target", 1f, greetingMoveFraction(10_000), 0.02f)
        // Before the first stop - and at negative/first frames - it starts at 0.
        assertEquals("at 0 ms nothing has moved yet", 0f, greetingMoveFraction(0), 0.001f)
        // Monotonic between the stops: no sawtooth, no re-start, no overshoot anywhere.
        var previous = greetingMoveFraction(0)
        for (ms in 1..200) {
            val now = greetingMoveFraction(ms.toLong())
            assertTrue(
                "the glide must be non-decreasing: at ${ms}ms it is $now against $previous",
                now >= previous - 0.0001f
            )
            assertTrue("the glide must never pass 1.0: at ${ms}ms it is $now", now <= 1.0001f)
            previous = now
        }
        // The stops themselves are in the arrays, not only in this test.
        assertEquals(5, GREETING_MOVE_STOP_MS.size)
        assertEquals(5, GREETING_MOVE_STOP_FRACTION.size)
        assertEquals(41L, GREETING_MOVE_STOP_MS[1])
        assertEquals(0.75f, GREETING_MOVE_STOP_FRACTION[2], 0.001f)
        assertEquals(165L, GREETING_MOVE_STOP_MS.last())
    }

    @Test
    fun aTheOpenClockIsTheOwnersEightFramesOnePer41Point7Ms() {
        // Owner, item A: "Open: 17, 51, 71, 86, 93, 96, 98, 100% of the distance, one value per 41.7 ms."
        val expected = listOf(
            42L to 0.17f, 83L to 0.51f, 125L to 0.71f, 167L to 0.86f,
            208L to 0.93f, 250L to 0.96f, 292L to 0.98f, 334L to 1.00f
        )
        for ((ms, fraction) in expected) {
            assertEquals(
                "at $ms ms the logo must have covered $fraction of the distance",
                fraction, greetingOpenFractionAt(ms), 0.02f
            )
        }
        assertEquals("at 0 ms nothing has moved", 0f, greetingOpenFractionAt(0), 0.001f)
        assertEquals("it finishes and stays finished", 1f, greetingOpenFractionAt(500), 0.001f)
        var previous = greetingOpenFractionAt(0)
        for (ms in 1..400) {
            val now = greetingOpenFractionAt(ms.toLong())
            assertTrue("the open glide must never go backwards at ${ms}ms: $now after $previous", now >= previous - 0.0001f)
            assertTrue("the open glide must never pass 1.0 at ${ms}ms: $now", now <= 1.0001f)
            previous = now
        }
        // One value per 41.7 ms: the eight stops really are the owner's frame times (rounded to ms).
        assertEquals(9, GREETING_OPEN_STOP_MS.size)
        assertEquals(9, GREETING_OPEN_STOP_FRACTION.size)
        for (frame in 1..8) {
            assertEquals("frame $frame is ${41.7f * frame} ms", 41.7f * frame, GREETING_OPEN_STOP_MS[frame].toFloat(), 1f)
        }
    }

    @Test
    fun aTheCloseClockIsTheBoxesOwnCloseClock() {
        // Owner, item A: "Close: same timing as the box." The box's close is VoiceComposer's CLOSE_Q:
        // q = 0.22/0.52/0.74/0.87/0.92/0.96/0.99/1 at 42/83/124/165/206/247/330/412 ms. The greeting's
        // close fraction is the same q - the share of the distance from open back to closed covered so far.
        val moves = listOf(
            0L to 0f, 42L to 0.22f, 83L to 0.52f, 124L to 0.74f, 165L to 0.87f,
            206L to 0.92f, 247L to 0.96f, 330L to 0.99f, 412L to 1f
        )
        for ((ms, fraction) in moves) {
            assertEquals(
                "close: at $ms ms the distance covered must be $fraction",
                fraction, greetingCloseFractionAt(ms), 0.02f
            )
        }
        assertEquals("close ends at the box's 412 ms", 1f, greetingCloseFractionAt(412), 0.001f)
        assertEquals("and stays closed", 1f, greetingCloseFractionAt(1000), 0.001f)
        assertEquals(9, GREETING_CLOSE_STOP_MS.size)
        assertEquals(412L, GREETING_CLOSE_STOP_MS.last())
    }

    @Test
    fun aLineChangesStillUseTheG2Curve() {
        // Owner, item A: "Line changes keep the G2 curve." The G2 stops are untouched.
        val expected = listOf(0L to 0f, 41L to 0.30f, 82L to 0.75f, 124L to 0.94f, 165L to 1.00f)
        for ((ms, fraction) in expected) {
            assertEquals("G2 at $ms ms", fraction, greetingMoveFraction(ms), 0.02f)
        }
    }

    @Test
    fun aTheKeyframesCarryAbsolutePixelsNotFractionNumbers() {
        // THE CAUSE OF THE ONE-STEP JUMP: the old spec wrote 0.30 / 0.75 / 0.94 / 1.00 into the keyframes
        // as if a FRACTION were a POSITION, so an Animatable holding about -390 px only ever reached
        // about 1 px and the real move happened in one step at the end (the recording's 934 -> 542).
        // The builder now converts a fraction of the distance into the real offset: 17 % of 390 is 66.3.
        assertEquals(-66.3f, greetingOffsetAtFraction(0f, -390f, 0.17f), 0.01f)
        assertEquals(-198.9f, greetingOffsetAtFraction(0f, -390f, 0.51f), 0.01f)
        assertEquals(-335.4f, greetingOffsetAtFraction(0f, -390f, 0.86f), 0.01f)
        assertEquals(-390f, greetingOffsetAtFraction(0f, -390f, 1f), 0.001f)
        assertEquals(0f, greetingOffsetAtFraction(0f, -390f, 0f), 0.001f)
        // Closing from -390 back to 0: 22 % of the way back is -304.2 px, never 0.22 px.
        assertEquals(-304.2f, greetingOffsetAtFraction(-390f, 0f, 0.22f), 0.01f)
        // Clamped into [0,1]: no keyframe can overshoot the target.
        assertEquals(-390f, greetingOffsetAtFraction(0f, -390f, 1.7f), 0.001f)
        assertEquals(0f, greetingOffsetAtFraction(0f, -390f, -0.4f), 0.001f)
    }
}
