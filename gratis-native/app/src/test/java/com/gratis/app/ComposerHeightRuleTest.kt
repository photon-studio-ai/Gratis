package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.closedBarPreview
import com.gratis.app.ui.composerCardHeightDp
import com.gratis.app.ui.composerFieldHeightDp
import com.gratis.app.ui.composerIsStateB
import com.gratis.app.ui.greetingAlphaFor
import com.gratis.app.ui.greetingLogoAlpha
import com.gratis.app.ui.oneLineGreetingAlpha
import com.gratis.app.ui.GREETING_IDLE_LOGO_DP
import com.gratis.app.ui.GREETING_OPEN_TRAVEL_DP
import com.gratis.app.ui.GREETING_PER_LINE_DP
import com.gratis.app.ui.greetingBasePx
import com.gratis.app.ui.greetingLiftPx
import com.gratis.app.ui.greetingSafetyAlpha
import com.gratis.app.ui.greetingTravelPx
import com.gratis.app.ui.pillAlphaClose
import com.gratis.app.ui.pillAlphaOpen
import com.gratis.app.ui.pillWidthClose
import com.gratis.app.ui.pillWidthOpen
import com.gratis.app.ui.textSlideClose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** M1's height rule, driven directly: one line is the locked height, each extra line adds one, max six. */
class ComposerHeightRuleTest {
    @Test
    fun oneLineIsTheLockedSingleLineHeight() {
        assertEquals(24f, composerFieldHeightDp(1), 0.001f)
    }

    @Test
    fun threeLinesAreOneLinePlusTwoExtraLines() {
        assertEquals(24f + 2 * 24f, composerFieldHeightDp(3), 0.001f)
    }

    @Test
    fun sixLinesAreTheMaximum() {
        assertEquals(24f * COMPOSER_MAX_LINES, composerFieldHeightDp(6), 0.001f)
    }

    @Test
    fun twentyLinesStillGiveTheMaximum() {
        assertEquals(composerFieldHeightDp(6), composerFieldHeightDp(20), 0.001f)
    }

    @Test
    fun fontScaleGrowsEveryLineAndKeepsTheOneLineDefault() {
        // N1: the line height is 16 sp × 1.5 scaled by the system font scale.
        val scales = listOf(1.0f, 1.15f, 1.3f, 1.5f)
        for (scale in scales) {
            val line = 24f * scale
            assertEquals(line, composerFieldHeightDp(1, line), 0.001f)
            assertEquals(line * 3f, composerFieldHeightDp(3, line), 0.001f)
            assertEquals(line * 6f, composerFieldHeightDp(6, line), 0.001f)
            assertEquals(line * 6f, composerFieldHeightDp(30, line), 0.001f)
        }
    }

    @Test
    fun zeroOrNegativeLinesClampToOneLine() {
        assertEquals(24f, composerFieldHeightDp(0), 0.001f)
        assertEquals(24f, composerFieldHeightDp(-4), 0.001f)
    }

    @Test
    fun theKeyboardAloneChoosesStateB() {
        // B6: empty text included; State A only when the keyboard is hidden.
        assertTrue(composerIsStateB(true))
        assertTrue(composerIsStateB(true))
        assertFalse(composerIsStateB(false))
    }

    @Test
    fun fieldHeightNeverExceedsTheCardMinusTheBottomRow() {
        for (lines in listOf(1, 3, 6, 20)) {
            for (scale in listOf(1.0f, 1.15f, 1.3f, 1.5f)) {
                val line = 24f * scale
                val field = composerFieldHeightDp(lines, line)
                val card = composerCardHeightDp(lines, line)
                assertTrue("field $field > card-bottomrow ${card - 45f}", field <= card - 45f)
            }
        }
    }

    @Test
    fun greetingAlphaIsOneWithRoomAndZeroUnderTheTopBar() {
        // B6: 1 well below the top bar, 0 when the top edge reaches the bar, linear in between.
        assertEquals(1f, greetingAlphaFor(500f, 270f, 48f), 0.001f)
        assertEquals(0f, greetingAlphaFor(270f, 270f, 48f), 0.001f)
        assertEquals(0f, greetingAlphaFor(200f, 270f, 48f), 0.001f)
        assertEquals(0.5f, greetingAlphaFor(294f, 270f, 48f), 0.001f)
    }

    @Test
    fun closedBarShowsTheFirstLineWithDotsWhenThereIsMore() {
        assertEquals("hello", closedBarPreview("hello"))
        assertEquals("hello...", closedBarPreview("hello\nworld"))
        assertEquals("one...", closedBarPreview("one\ntwo\nthree"))
        assertEquals("", closedBarPreview(""))
    }

    @Test
    fun theOneLineGreetingNeverFades() {
        // C1/C8: with a one-line input the logo sits around 590-1066 px, always below the 400 px
        // fade start, so alpha is 1 for every progress value the greeting can take.
        assertTrue(greetingLogoAlpha(1066f) == 1f)
        assertTrue(greetingLogoAlpha(755f) == 1f)
        assertTrue(greetingLogoAlpha(590f) == 1f)
    }

    @Test
    fun theGreetingFadesOnlyBetweenFourHundredAndTheTopBar() {
        assertEquals(1f, greetingLogoAlpha(400f), 0.001f)
        assertEquals(0f, greetingLogoAlpha(270f), 0.001f)
        assertEquals(0.5f, greetingLogoAlpha(335f), 0.001f)
        assertEquals(0f, greetingLogoAlpha(200f), 0.001f)
    }

    @Test
    fun theOpenPillFollowsTheMeasuredTable() {
        // C3: width 0 @0, 0 @42, .42 @83, .63 @125, .85 @167, 1 @208 ms (p = 0/.20/.45/.65/.82/.93/1)
        assertEquals(0f, pillWidthOpen(0f), 0.02f)
        assertEquals(0.42f, pillWidthOpen(0.45f), 0.02f)
        assertEquals(0.63f, pillWidthOpen(0.65f), 0.02f)
        assertEquals(0.85f, pillWidthOpen(0.82f), 0.02f)
        assertEquals(1f, pillWidthOpen(1f), 0.02f)
        assertEquals(0f, pillAlphaOpen(0.20f), 0.02f)
        assertEquals(0.4f, pillAlphaOpen(0.45f), 0.02f)
        assertEquals(1f, pillAlphaOpen(1f), 0.02f)
    }

    @Test
    fun theClosePillAndTextFollowTheMeasuredTables() {
        // C2 at q = 0/.22/.50/.68/.82: width 1/.75/.47/.25/0, alpha 1/.82/.45/.2/0.
        assertEquals(1f, pillWidthClose(0f), 0.02f)
        assertEquals(0.75f, pillWidthClose(0.22f), 0.02f)
        assertEquals(0.47f, pillWidthClose(0.50f), 0.02f)
        assertEquals(0.25f, pillWidthClose(0.68f), 0.02f)
        assertEquals(0f, pillWidthClose(0.82f), 0.02f)
        assertEquals(1f, pillAlphaClose(0f), 0.02f)
        assertEquals(0.82f, pillAlphaClose(0.22f), 0.02f)
        assertEquals(0.45f, pillAlphaClose(0.50f), 0.02f)
        assertEquals(0.2f, pillAlphaClose(0.68f), 0.02f)
        // Text slide: 0 @0, .85 @.50, 1.13 @.82 (the measured 15 % overshoot), 1 @1.
        assertEquals(0f, textSlideClose(0f), 0.02f)
        assertEquals(0.85f, textSlideClose(0.50f), 0.02f)
        assertEquals(1.13f, textSlideClose(0.82f), 0.02f)
        assertEquals(1f, textSlideClose(1f), 0.02f)
    }

    @Test
    fun theOneLineGreetingIsOpaqueWhateverTheLogoY() {
        // D1: with a one-line card the fade is bypassed entirely.
        for (logoY in listOf(1066f, 900f, 755f, 590f, 400f, 335f, 270f, 100f)) {
            assertEquals(1f, oneLineGreetingAlpha(false, logoY), 0.001f)
        }
        // A tall card still fades, and only from the logo's own y.
        assertEquals(1f, oneLineGreetingAlpha(true, 420f), 0.001f)
        assertEquals(0f, oneLineGreetingAlpha(true, 260f), 0.001f)
        assertEquals(1f, oneLineGreetingAlpha(true, 400f), 0.001f)
    }

    @Test
    fun theGreetingTravelIsTheMeasuredTwoHundredEightyFivePixels() {
        // E1: 285 px at scale 2.7, so half the travel is 142.5 px.
        assertEquals(285f, greetingTravelPx(1f), 0.01f)
        assertEquals(142.5f, greetingTravelPx(0.5f), 0.01f)
        assertEquals(0f, greetingTravelPx(0f), 0.01f)
    }

    @Test
    fun f1TheGreetingTargetsHoldAtEverySupportedDensity() {
        for (d in listOf(2.625f, 2.7f, 2.75f)) {
            // Idle: the base correction lands the logo exactly on the measured 844 px target.
            val idleLogo = 1000f
            // The owner's number is px on a 2.7 px/dp screen, so the same dp target scales with the
            // density under test: 844 / 2.7 dp.
            assertEquals(
                "idle logo top at density $d",
                844f / 2.7f * d, idleLogo + greetingBasePx(idleLogo, d), 1.5f
            )
            // One line, keyboard open: 285 px of travel up.
            assertEquals(
                "one-line travel at density $d",
                -285f / 2.7f * d, greetingLiftPx(1f, 1, d), 1.5f
            )
            // Each extra line is 33 px more, and 6 lines is 5 x 33 px past the one-line position.
            val perLine = 33f / 2.7f * d
            assertEquals("per line at density $d", -perLine, greetingLiftPx(1f, 2, d) + 285f / 2.7f * d, 1.5f)
            assertEquals("six lines at density $d", -(285f / 2.7f * d) - 5f * perLine, greetingLiftPx(1f, 6, d), 2.5f)
            // The safety fade, in the owner's px.
            assertEquals("fade solid at density $d", 1f, greetingSafetyAlpha(330f / 2.7f * d, d), 0.02f)
            assertEquals("fade gone at density $d", 0f, greetingSafetyAlpha(270f / 2.7f * d, d), 0.02f)
            assertEquals("fade midpoint at density $d", 0.5f, greetingSafetyAlpha(300f / 2.7f * d, d), 0.02f)
        }
    }

    @Test
    fun f1TheGreetingNeverFadesForOneToSixLines() {
        // Logo tops for 1..6 lines, in px: 560, 527, 494, 461, 428, 395 - all below the 330 px band.
        for (logoTop in listOf(844f, 560f, 527f, 494f, 461f, 428f, 395f)) {
            assertEquals(1f, greetingSafetyAlpha(logoTop, 2.7f), 0.001f)
        }
        // At 6 lines the logo top is 395 px, which is below the 330 px band, so still opaque.
    }

    @Test
    fun f1TheGreetingIsPositionDrivenAndTheTravelIsTheOwnerNumber() {
        // Half the position is half the travel; the pure lift never takes a shrink-clock value.
        assertEquals(142.5f, -greetingLiftPx(0.5f, 1, 2.7f), 1f)
        assertEquals(GREETING_IDLE_LOGO_DP, 844f / 2.7f, 0.001f)
        assertEquals(GREETING_OPEN_TRAVEL_DP, 285f / 2.7f, 0.001f)
        assertEquals(GREETING_PER_LINE_DP, 33f / 2.7f, 0.001f)
    }
}
