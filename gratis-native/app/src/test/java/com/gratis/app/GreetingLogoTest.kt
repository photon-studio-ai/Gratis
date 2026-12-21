package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_PX_PER_DP
import com.gratis.app.ui.GREETING_LOGO_SIZE_DP
import com.gratis.app.ui.HomeSpec
import com.gratis.app.ui.greetingLogoTopDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L1: THE GREETING LOGO NEVER SHRINKS OR FADES FOR 1..7 LINES; ONLY ITS TOP MOVES.
 *
 * The owner's numbers are px on his 1080 px screen. The code converts them with [COMPOSER_PX_PER_DP]
 * (the phone's real 2.75 px per dp), so multiplying the dp result back by 2.75 must land on his px
 * series within half a pixel:
 *   open:   560, 527, 494, 461, 428, 395, 362   = 560 - 33 * (lines - 1)
 *   closed: 844, 778, 712, 646, 580, 514, 448   = 844 - 66 * (lines - 1)
 * The logo box is a constant (HomeSpec.RingDp = 76.06 dp), never a function of the line count, and the
 * only floor is a top at/above 330 px (not reached by 1..7 lines).
 */
class GreetingLogoTest {

    @Test
    fun l1TheLogoSizeNeverChangesAcrossOneToSevenLines() {
        // The size is a constant: it must equal HomeSpec.RingDp (76.06 dp) for every line count, so it can
        // never be squeezed by the composer's remaining height again.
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
    fun l1TheLogoTopOpenIsTheMeasuredSeries() {
        for (lines in 1..COMPOSER_MAX_LINES) {
            val targetPx = 560f - 33f * (lines - 1)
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
    fun l1TheLogoTopClosedIsTheMeasuredSeries() {
        for (lines in 1..COMPOSER_MAX_LINES) {
            val targetPx = 844f - 66f * (lines - 1)
            val actualPx = greetingLogoTopDp(lines, 0f, hasText = true) * COMPOSER_PX_PER_DP
            assertEquals(
                "closed, $lines lines: target ${targetPx.toInt()} px " +
                    "(${targetPx / 2.7f} dp at the owner's 2.7, ${targetPx / COMPOSER_PX_PER_DP} dp at " +
                    "the phone's 2.75); got $actualPx px",
                targetPx, actualPx, 0.5f
            )
        }
    }

    @Test
    fun l1TheLogoNeverRisesAboveTheFloor() {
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
    fun l1TheLogoMovesWithTheCardPosition() {
        // As the card opens (position 0 -> 1) the logo top may only stay level or move up, never down,
        // for every line count. One pure function drives it, so every open/close frame moves with the card.
        for (lines in 1..COMPOSER_MAX_LINES) {
            var previousPx = 900f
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
}
