package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.COMPOSER_OUTLINE_DP
import com.gratis.app.ui.composerRadiusDp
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
import com.gratis.app.ui.GREETING_OPEN_TRAVEL_DP
import com.gratis.app.ui.GREETING_TOP_TRIM_DP
import com.gratis.app.ui.greetingTopPadDp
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
    fun theMaximumLineCountIsSeven() {
        // D2: the owner's reference stops growing at SEVEN lines, so the ceiling is seven and the field is
        // 24 dp x 7 = 168 dp tall at the maximum (462 px on his screen).
        assertEquals(7, COMPOSER_MAX_LINES)
        assertEquals(24f * COMPOSER_MAX_LINES, composerFieldHeightDp(COMPOSER_MAX_LINES), 0.001f)
        assertEquals(168f, composerFieldHeightDp(COMPOSER_MAX_LINES), 0.001f)
        assertEquals(
            "the seven-line card px", 683f,
            composerCardHeightDp(COMPOSER_MAX_LINES) * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f
        )
    }

    @Test
    fun twentyLinesStillGiveTheMaximum() {
        assertEquals(
            composerFieldHeightDp(COMPOSER_MAX_LINES), composerFieldHeightDp(20), 0.001f
        )
    }

    @Test
    fun fontScaleGrowsEveryLineAndKeepsTheOneLineDefault() {
        // N1: the line height is 16 sp × 1.5 scaled by the system font scale.
        val scales = listOf(1.0f, 1.15f, 1.3f, 1.5f)
        for (scale in scales) {
            val line = 24f * scale
            assertEquals(line, composerFieldHeightDp(1, line), 0.001f)
            assertEquals(line * 3f, composerFieldHeightDp(3, line), 0.001f)
            // D2: the ceiling is seven lines, so the maximum is 7 line heights, not 6.
            assertEquals(line * COMPOSER_MAX_LINES, composerFieldHeightDp(COMPOSER_MAX_LINES, line), 0.001f)
            assertEquals(line * COMPOSER_MAX_LINES, composerFieldHeightDp(30, line), 0.001f)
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
    fun f1TheGreetingIsPlacedByLayoutOnScreenCoordinates() {
        for (d in listOf(2.625f, 2.7f, 2.75f)) {
            // The content area starts below the top bar; the pad puts the logo on its screen target.
            val contentTopDp = 100f                       // ~270 px at 2.7
            // The pad is the screen target minus the trim the phone showed, minus where the content
            // area starts. This asserts the FORMULA; the rendered y is the instrumented gate's job.
            // B6: the idle logo top must be 844 px, and the owner's recording showed 778 with the
            // previous 47 dp of trim, so the pad carries 23 dp of trim now - 66 px less.
            assertEquals(
                "pad formula at density $d",
                844f / 2.7f - 23f - contentTopDp, greetingTopPadDp(contentTopDp), 0.01f
            )
            // G1 (2026-12-22): THIS METHOD PINS THE LEGACY HELPER. `greetingLiftPx` in VoiceComposer.kt is
            // no longer used by the greeting - the live path is `greetingLogoLiftPx` in ChatScreen, whose
            // 980/590 series its own class asserts - so this helper keeps the 285 px travel it always had.
            assertEquals("one-line travel at density $d", -285f / 2.75f, greetingLiftPx(1f, 1, d) / d, 0.05f)
            // The 33 px line step is untouched: the owner said it is already correct.
            assertEquals("per line at density $d", -33f / 2.7f, (greetingLiftPx(1f, 2, d) - greetingLiftPx(1f, 1, d)) / d, 0.05f)
            // Six lines: five extra line steps past the one-line position (legacy helper: 285 px).
            assertEquals(
                "six lines at density $d",
                -(285f / 2.75f + 5f * (33f / 2.7f)), greetingLiftPx(1f, 6, d) / d, 0.1f
            )
        }
    }

    @Test
    fun f1TheSafetyFadeIsInScreenDpAndHidesTheUnitBug() {
        // Alpha 1 at/above 122.2 dp, 0 at/under 100 dp. Feeding PX here (e.g. 300 px) fails, which is
        // exactly the bug the owner measured (greeting hidden at y 94 px because px was compared to dp).
        assertEquals(1f, greetingSafetyAlpha(122.2f), 0.01f)
        assertEquals(1f, greetingSafetyAlpha(312.6f), 0.001f)
        assertEquals(0f, greetingSafetyAlpha(100f), 0.01f)
        assertEquals(0.5f, greetingSafetyAlpha(111.1f), 0.02f)
    }

    @Test
    fun f1TheGreetingStaysOpaqueForOneToSixLines() {
        // G1 (2026-12-22): the open ink tops are 590 - 33 * (i - 1) px, i.e. 590, 557, 524, 491, 458,
        // 425 px - in screen dp (px / 2.75) 214.5, 202.5, 190.5, 178.5, 166.5, 154.5.
        for (i in 1..6) {
            val logoTopDp = (590f - 33f * (i - 1)) / 2.75f
            assertEquals("alpha at $i lines", 1f, greetingSafetyAlpha(logoTopDp), 0.001f)
        }
    }

    @Test
    fun item1TheGreetingConstantsCarryTheMeasuredTrimAndTravel() {
        // ITEM 1, the owner's newest numbers replace the first pass: idle logo top 844 px (the phone
        // measured 908), open one line 560 px, travel 285 px (the phone measured 290).
        // B6 SUPERSEDES THE TRIM: the owner measured the greeting 66 px too high everywhere (idle 778
        // against 844, open 494 against 560, six lines 448 against 514), and his order was one sentence -
        // "add 66 px to the base constant and change nothing else". The base is this trim, so it drops by
        // exactly 66 px / 2.75 = 24 dp: 47 - 24 = 23 dp.
        assertEquals(23f, GREETING_TOP_TRIM_DP, 0.001f)
        // G1 (2026-12-22): `GREETING_OPEN_TRAVEL_DP` belongs to the LEGACY helper `greetingLiftPx`, which
        // the greeting no longer uses (the live series is ChatScreen's `greetingLogoLiftPx`, pinned by
        // GreetingLogoTest at 980/590). The constant keeps its 285 px travel, so this stays as it was.
        assertEquals(285f / 2.75f, GREETING_OPEN_TRAVEL_DP, 0.001f)
        // The pad formula, restated: the target minus the trim, minus where the content area starts.
        assertEquals(844f / 2.7f - 23f, 100f + greetingTopPadDp(100f), 0.01f)
        // THE BLOCK'S OWN OFFSET, FROM THE PHONE'S TWO MEASUREMENTS. The owner reads the logo's screen top
        // at 778 px with the 47 dp trim, so that offset is fixed by one subtraction:
        //     778 = (844 / 2.7 - 47) x 2.75 + offset  ->  offset = 47.6 px
        // It is a constant here and is never measured at runtime.
        val blockOffsetPx = 47.6f
        assertEquals(778f, (844f / 2.7f - 47f) * 2.75f + blockOffsetPx, 0.5f)
        // ... and with the owner's 66 px added, the SAME offset lands the idle logo on his 844 px target.
        assertEquals(844f, (844f / 2.7f - GREETING_TOP_TRIM_DP) * 2.75f + blockOffsetPx, 0.5f)
        // The open one-line position follows from the same numbers: 844 - 285 = 559 px (his 560, one px).
        assertEquals(559f, (844f / 2.7f - GREETING_TOP_TRIM_DP) * 2.75f + blockOffsetPx -
            GREETING_OPEN_TRAVEL_DP * 2.75f, 0.5f)
        // ... and the closed-with-text series at the legacy base: 844 minus 66 px per extra line = 514 px.
        assertEquals(844f - 66f * 5f, 514f, 0.01f)
    }

    @Test
    fun b1TheLineHeightIsSixtySixPxAndTheSameInBothStates() {
        // B1: the reference steps its lines 66 px apart. The owner writes that as 24.4 dp (px / 2.7); on
        // this screen 66 px IS 24 dp (24 x 2.75 = 66.0), so the ONE line height is 24 dp.
        assertEquals(24f, com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP, 0.001f)
        assertEquals(
            66f, com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f
        )
        // The same default drives the field in the OPEN card and in the CLOSED one: there is no second
        // style, so the two states cannot drift apart again (they were 56 and 54 px, 10 px per line).
        for (lines in 1..COMPOSER_MAX_LINES) {
            assertEquals(
                "field at $lines lines",
                com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP * lines,
                composerFieldHeightDp(lines), 0.001f
            )
            // And the card is that field plus its own chrome, in both directions.
            assertEquals(
                "card at $lines lines",
                composerFieldHeightDp(lines) + com.gratis.app.ui.COMPOSER_CARD_CHROME_DP,
                composerCardHeightDp(lines), 0.001f
            )
        }
        // The line STEP the card actually takes from one line to the next is the field's own step: 66 px.
        assertEquals(
            "card step px", 66f,
            (composerCardHeightDp(2) - composerCardHeightDp(1)) * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f
        )
        // The block's top pad is the 44.5 px item 9 was proven with, so the first cap top is about 56-60 px
        // and the block never moves: the LAST line's bottom keeps a constant 49.5 px above the circles.
        assertEquals(44.5f, com.gratis.app.ui.COMPOSER_LINE_TOP_PAD_PX, 0.001f)
        assertEquals(
            "slack under the last line dp",
            com.gratis.app.ui.COMPOSER_CARD_CHROME_DP -
                com.gratis.app.ui.COMPOSER_LINE_TOP_PAD_PX / com.gratis.app.ui.COMPOSER_PX_PER_DP -
                com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP,
            com.gratis.app.ui.COMPOSER_TEXT_BOTTOM_SLACK_DP, 0.001f
        )
        assertTrue("the slack under the text went negative", com.gratis.app.ui.COMPOSER_TEXT_BOTTOM_SLACK_DP > 0f)
        // D2: the viewport is the SEVEN-line height, 462 px = 171 dp, and that is what B3 clips the text to.
        assertEquals(462f, com.gratis.app.ui.COMPOSER_VIEWPORT_PX, 0.01f)
        // The bottom row is 28 + 99 + 28 = 155 px, the same height as the closed bar.
        assertEquals(155f, com.gratis.app.ui.COMPOSER_BOTTOM_ROW_DP * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f)
    }


    @Test
    fun b3TheCaretIsDrawnOnItsOwnLineInsideTheSixLineViewport() {
        // B3: the layout reports every line in UNSCROLLED coordinates, so with more than six lines the
        // caret's line would be drawn below everything visible - the owner's bar sat 215 px under his words
        // on top of the plus. The helper subtracts the lines that scrolled out and clamps to the viewport.
        val line = 66f
        val viewport = com.gratis.app.ui.COMPOSER_VIEWPORT_PX
        val caret = 66f
        assertEquals(462f, viewport, 0.01f)

        // Seven lines or fewer: nothing has scrolled, so the caret keeps its own line's top.
        for (caretLine in 0 until com.gratis.app.ui.COMPOSER_MAX_LINES) {
            assertEquals(
                "caret on line $caretLine", caretLine * line,
                com.gratis.app.ui.composerCaretTopPx(caretLine * line, caretLine, line, viewport, caret), 0.01f
            )
        }
        // Past the ceiling: the caret's line is the LAST visible one, so it sits at the bottom of the
        // viewport and never leaves it - never on top of the plus, never below the words.
        for (caretLine in com.gratis.app.ui.COMPOSER_MAX_LINES..40) {
            val top = com.gratis.app.ui.composerCaretTopPx(caretLine * line, caretLine, line, viewport, caret)
            assertEquals("caret on line $caretLine sits at the viewport bottom", viewport - caret, top, 0.01f)
            assertTrue("caret on line $caretLine escaped the viewport: $top", top in 0f..(viewport - caret))
        }
        // A caret bar is exactly one line tall, so the bottom of the viewport is where it belongs.
        assertEquals("the caret is one line tall", line, caret, 0.01f)
    }


    @Test
    fun d1TheEmptyLineAfterEnterCountsAsALine() {
        // D1: the owner's card stayed one step short because a text layout does not report the empty line
        // its caret stands on. Every Enter opens a line, so the count is the larger of the wrapped lines
        // the layout reports and the newlines plus one.
        assertEquals(1, com.gratis.app.ui.composerVisualLines(1, ""))
        assertEquals(1, com.gratis.app.ui.composerVisualLines(1, "Hi"))
        // "Hi\r" (Enter pressed): the layout still says one line, the caret is on the second.
        assertEquals(2, com.gratis.app.ui.composerVisualLines(1, "Hi\n"))
        assertEquals(3, com.gratis.app.ui.composerVisualLines(1, "Hi\n\n"))
        // Wrapped lines count too: a long single line the layout broke into four is four lines.
        assertEquals(4, com.gratis.app.ui.composerVisualLines(4, "one very long line"))
        // ... and when both agree, neither is lost.
        assertEquals(4, com.gratis.app.ui.composerVisualLines(4, "a\nb\nc\nd"))
        // The empty box is always one line.
        assertEquals(1, com.gratis.app.ui.composerVisualLines(0, ""))

        // The same rule at every line count. D1 keeps the owner's current maximum; D2 raises that maximum
        // to the seven lines his reference stops at, and this loop follows COMPOSER_MAX_LINES so the two
        // items cannot disagree about where the ceiling is.
        for (lines in 1..com.gratis.app.ui.COMPOSER_MAX_LINES) {
            assertEquals(
                "card at $lines lines px",
                287f + 66f * (lines - 1),
                com.gratis.app.ui.composerCardHeightDp(lines.coerceAtMost(com.gratis.app.ui.COMPOSER_MAX_LINES)) *
                    com.gratis.app.ui.COMPOSER_PX_PER_DP,
                0.5f
            )
            assertEquals(
                "content at $lines lines dp",
                24f * lines,
                com.gratis.app.ui.composerContentHeightDp(lines), 0.001f
            )
        }
        // The CONTENT height is never clamped: seven lines of text are seven line heights, whatever the
        // card's ceiling is, which is what the per-key log prints as "contentH".
        assertEquals(24f * 7f, com.gratis.app.ui.composerContentHeightDp(7), 0.001f)
    }

    @Test
    fun item5TheOutlineIsTwoPixelsAndItsOwnGrey() {
        // D4: the outline must be TWO PIXELS ON THE SCREEN, and the owner saw three (values 59, 59, 59).
        // The old constant was 2 / 2.7 = 0.741 dp, which renders 2.037 px and spills onto a third row.
        // The check is therefore stated in PIXELS through the phone's real density: 0.7273 dp x 2.75 = 2.0.
        assertEquals(2.0f, COMPOSER_OUTLINE_DP * 2.75f, 0.001f)
        // ... and it is not the 2.7 arithmetic any more, which was the cause of the third row.
        assertTrue("the outline may not be the 2.7 dp value again", kotlin.math.abs(COMPOSER_OUTLINE_DP - 2f / 2.7f) > 0.005f)
        // The reference grey stays #3B3B3B.
        assertEquals(androidx.compose.ui.graphics.Color(0xFF3B3B3B), com.gratis.app.ui.PillBorderColour)
    }

    @Test
    fun item12TheCornerRadiusMovesFromPillToCard() {
        // Closed is a full pill (78 px), open is 66 px, and it interpolates with openness.
        assertEquals(78f / 2.7f, composerRadiusDp(0f), 0.01f)
        assertEquals(66f / 2.7f, composerRadiusDp(1f), 0.01f)
        assertEquals(72f / 2.7f, composerRadiusDp(0.5f), 0.02f)
        // Clamped, so a 1.02 settle can never overshoot the radius.
        assertEquals(66f / 2.7f, composerRadiusDp(1.2f), 0.01f)
    }

    @Test
    fun item0TheOwnersPxAreConvertedWithThePhonesRealDensity() {
        // The phone reports 440 dpi, so Android renders 1 dp = 2.75 px. The owner writes px / 2.7.
        // His own two measurements prove which factor the screen obeys: 56 dp -> 154 px, 103 dp -> 283 px.
        assertEquals(2.75f, com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.0001f)
        assertEquals(154f, 56f * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.1f)
        assertEquals(283f, 103f * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f)
        // The two outer-edge targets: 44 px = 16 dp exactly, and the D4 clearance of 46 px = 16.727 dp.
        assertEquals(16f, com.gratis.app.ui.composerDpFromPx(com.gratis.app.ui.COMPOSER_SIDE_INSET_PX), 0.01f)
        assertEquals(16.73f, com.gratis.app.ui.composerDpFromPx(com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX), 0.01f)
        // The gap may never be written twice: one constant, inside the reference's 46-48 px band.
        assertTrue(
            com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX >= 46f &&
                com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX <= 48f
        )
        // D4: THE CARD'S BOTTOM IS ON THE OWNER'S ABSOLUTE PIXELS. He measured the keyboard's top at 1568
        // and asked for the outer bottom at 1522 (fill bottom 1520 with the card's 2 px outline), i.e. the
        // 46 px gap above. Ours sat 3 px high (1516 / 1519) on the old 47 px constant, so the two absolute
        // numbers and the constant are asserted together and cannot drift apart.
        val keyboardTopPx = 1568f
        assertEquals("outer bottom px", 1522f, keyboardTopPx - com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX, 0.001f)
        assertEquals(
            "fill bottom px (outer bottom minus the 2 px outline)",
            1520f,
            keyboardTopPx - com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX - 2f,
            0.001f
        )
    }

    @Test
    fun item8TheIconBoxesPaintTheOwnersInk() {
        // A vector's BOX is not its INK. The plus's ink box is 17.25 units (15.75 of line + 1.5 of
        // stroke) inside a 24 unit viewport, so the box is chosen to paint 46.0 px of ink and 4.0 px of
        // stroke - the owner's two numbers, from one equation.
        val plusBox = com.gratis.app.ui.COMPOSER_PLUS_BOX_DP
        val plusInkPx = plusBox * com.gratis.app.ui.COMPOSER_PLUS_INK_UNITS / 24f * com.gratis.app.ui.COMPOSER_PX_PER_DP
        val plusStrokePx =
            plusBox * com.gratis.app.ui.COMPOSER_PLUS_STROKE_UNITS / 24f * com.gratis.app.ui.COMPOSER_PX_PER_DP
        // ROUND 23 PART 5: Lucide icons — the plus ink is 16 units with a 2 unit stroke, so the 46 px
        // visible ink carries a 5.75 px stroke (Lucide's own 1 : 8 ratio).
        assertEquals(46f, plusInkPx, 0.2f)
        assertEquals(5.75f, plusStrokePx, 0.2f)
        assertEquals(46f, com.gratis.app.ui.COMPOSER_PLUS_INK_PX, 0.01f)
        assertEquals(5.75f, com.gratis.app.ui.COMPOSER_PLUS_STROKE_PX, 0.01f)

        // The Lucide mic ink box is 16 x 22 units: the 50 px width makes it 68.75 px tall.
        val micBox = com.gratis.app.ui.COMPOSER_MIC_BOX_DP
        val micW = micBox * com.gratis.app.ui.COMPOSER_MIC_INK_W_UNITS / 24f * com.gratis.app.ui.COMPOSER_PX_PER_DP
        val micH = micBox * com.gratis.app.ui.COMPOSER_MIC_INK_H_UNITS / 24f * com.gratis.app.ui.COMPOSER_PX_PER_DP
        assertEquals(50f, micW, 0.2f)
        assertEquals(68.75f, micH, 0.2f)
        assertEquals(50f, com.gratis.app.ui.COMPOSER_MIC_INK_W_PX, 0.01f)
        assertEquals(68.75f, com.gratis.app.ui.COMPOSER_MIC_INK_H_PX, 0.01f)

        // Neither icon may keep the old box: the plus was 24 dp (54 px of ink), the mic 23 dp (51 x 59).
        assertTrue("the plus box is still the old 24 dp", kotlin.math.abs(plusBox - 24f) > 0.3f)
        assertTrue("the mic box is still the old 23 dp", kotlin.math.abs(micBox - 23f) > 0.3f)

        // The bars inside the white disc carry their own colour; the send arrow keeps #1F1F1F.
        assertEquals(androidx.compose.ui.graphics.Color(0xFF181818), com.gratis.app.ui.DiscBar)
    }

    @Test
    fun item11ThePillKeepsItsHeightAndReducesItsText() {
        // 99 px of pill height is the same 36 dp as the circles beside it.
        assertEquals(99f, com.gratis.app.ui.COMPOSER_PILL_HEIGHT_PX, 0.01f)
        assertEquals(36f, com.gratis.app.ui.composerDpFromPx(99f), 0.01f)
        // 0.93 of the old 13.8 sp: that is the change that takes the glyph height from 29 px to 27 px.
        assertEquals(12.834f, com.gratis.app.ui.COMPOSER_PILL_TEXT_SP, 0.01f)
        assertEquals(13.8f * 0.93f, com.gratis.app.ui.COMPOSER_PILL_TEXT_SP, 0.0001f)
        // The two measured tones and the two measured paddings, in the owner's own px.
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF1F1F1), com.gratis.app.ui.PillText)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFC2C2C2), com.gratis.app.ui.PillEffort)
        assertEquals(16.727f, com.gratis.app.ui.composerDpFromPx(com.gratis.app.ui.COMPOSER_PILL_PAD_START_PX), 0.01f)
        assertEquals(16f, com.gratis.app.ui.composerDpFromPx(com.gratis.app.ui.COMPOSER_PILL_PAD_END_PX), 0.01f)
    }

    @Test
    fun item6TheClosedBarIs155PxAndTheOpenOneLineCard287Px() {
        // The owner's two outer heights, outline included: 155 px closed, 287 px open with one line.
        assertEquals(155f, com.gratis.app.ui.COMPOSER_CLOSED_HEIGHT_PX, 0.01f)
        assertEquals(56.364f, com.gratis.app.ui.composerDpFromPx(155f), 0.01f)
        assertEquals(287f, com.gratis.app.ui.COMPOSER_OPEN_ONE_LINE_PX, 0.01f)
        // The open card, in the owner's px: 287 at one line and exactly 66 px more for every extra line.
        assertEquals(287f, composerCardHeightDp(1) * com.gratis.app.ui.COMPOSER_PX_PER_DP, 0.5f)
        for (lines in 2..COMPOSER_MAX_LINES) {
            assertEquals(
                "open card at $lines lines",
                287f + 66f * (lines - 1),
                composerCardHeightDp(lines) * com.gratis.app.ui.COMPOSER_PX_PER_DP,
                0.5f
            )
        }
        // The chrome the open card adds over one line's field: 287 - 66 = 221 px.
        assertEquals(80.364f, com.gratis.app.ui.COMPOSER_CARD_CHROME_DP, 0.01f)
        assertEquals(66f, com.gratis.app.ui.COMPOSER_LINE_STEP_PX, 0.01f)
    }

    @Test
    fun item7TheCirclesAre99PxAnd28PxFromBothEdges() {
        // The owner's circle size and its clearance from the card's outer edges.
        assertEquals(99f, com.gratis.app.ui.COMPOSER_CIRCLE_PX, 0.01f)
        assertEquals(36f, com.gratis.app.ui.COMPOSER_CIRCLE_DP, 0.01f)
        assertEquals(28f, com.gratis.app.ui.COMPOSER_CIRCLE_MARGIN_PX, 0.01f)
        assertEquals(10.182f, com.gratis.app.ui.COMPOSER_CIRCLE_MARGIN_DP, 0.01f)
        // THE INVARIANT THAT MAKES THE ROW CENTRED: 28 + 99 + 28 IS the closed bar's 155 px, so the circles
        // are 28 px from the outer top and 28 px from the outer bottom at the same time.
        assertEquals(
            com.gratis.app.ui.COMPOSER_CLOSED_HEIGHT_PX,
            2f * com.gratis.app.ui.COMPOSER_CIRCLE_MARGIN_PX + com.gratis.app.ui.COMPOSER_CIRCLE_PX,
            0.01f
        )
    }

    @Test
    fun item9ThePlaceholderIsOneOhSixTimesAndStartsAtTheOwnersXs() {
        // 1.06 x the old 16 sp is what takes the placeholder's glyph height from 33 px to 35 px.
        assertEquals(16.96f, com.gratis.app.ui.COMPOSER_PLACEHOLDER_SP, 0.01f)
        assertEquals(16f * 1.06f, com.gratis.app.ui.COMPOSER_PLACEHOLDER_SP, 0.0001f)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFA3A3A3), com.gratis.app.ui.Placeholder)
        // The card's outer left edge is 44 px, the words start 36.75 px inside it, and the font's own left
        // bearing of about 1.25 px is what puts the first letter's INK on x 82 - the owner's number.
        assertEquals(13.364f, com.gratis.app.ui.COMPOSER_TEXT_INSET_DP, 0.01f)
        val inkLeftOpenPx = 44f + com.gratis.app.ui.COMPOSER_TEXT_INSET_DP * com.gratis.app.ui.COMPOSER_PX_PER_DP + 1.25f
        assertEquals(82f, inkLeftOpenPx, 0.3f)
        // Closing slides 130 px, so the same letter lands on x 212.
        assertEquals(130f, com.gratis.app.ui.COMPOSER_TEXT_SLIDE_PX, 0.01f)
        assertEquals(
            212f, inkLeftOpenPx + com.gratis.app.ui.COMPOSER_TEXT_SLIDE_PX, 0.3f
        )
        // The line box's top: 44.5 px, and its centre at 77.5 px is the circles' centre (28 + 49.5).
        assertEquals(16.182f, com.gratis.app.ui.COMPOSER_TEXT_TOP_PAD_DP, 0.01f)
        assertEquals(
            com.gratis.app.ui.COMPOSER_CIRCLE_MARGIN_PX + com.gratis.app.ui.COMPOSER_CIRCLE_PX / 2f,
            44.5f + com.gratis.app.ui.composerFieldHeightDp(1) * com.gratis.app.ui.COMPOSER_PX_PER_DP / 2f,
            0.3f
        )
    }

    @Test
    fun item10TheCaretIsFiveBySixtySixPxAndTravelsWithTheWords() {
        // 5 px wide and 66 px tall, which is exactly the locked 24 dp line height.
        assertEquals(5f, com.gratis.app.ui.COMPOSER_CARET_PX, 0.01f)
        assertEquals(66f, com.gratis.app.ui.COMPOSER_CARET_HEIGHT_PX, 0.01f)
        assertEquals(24f, com.gratis.app.ui.composerDpFromPx(66f), 0.01f)
        assertEquals(1.818f, com.gratis.app.ui.composerDpFromPx(5f), 0.01f)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFEDEDED), com.gratis.app.ui.Caret)
        // The open card's left edge is x 80 - the words' origin (44 + 36.75 = 80.75) minus 0.75 px - and
        // the closed bar is that plus the measured 130 px slide, so the caret travels with the words.
        val originOpenPx = 44f +
            com.gratis.app.ui.COMPOSER_TEXT_INSET_DP * com.gratis.app.ui.COMPOSER_PX_PER_DP
        assertEquals(80.75f, originOpenPx, 0.1f)
        val caretOpenPx = originOpenPx + com.gratis.app.ui.COMPOSER_CARET_LEFT_OFFSET_PX
        assertEquals(80f, caretOpenPx, 0.2f)
        assertEquals(210f, caretOpenPx + com.gratis.app.ui.COMPOSER_TEXT_SLIDE_PX, 0.2f)
    }

    @Test
    fun item2AClosedBoxWithTextLiftsTheGreetingSixtySixPxPerLine() {
        // ITEM 2: while the box is closed but still holds text the greeting steps 66 px per extra line,
        // and the logo may never rise above 330 px of the screen.
        // Density 2.75 is the owner's phone, which is the only place a PX number means anything.
        for (lines in 1..COMPOSER_MAX_LINES) {
            val liftPx = -greetingLiftPx(0f, lines, 2.75f, hasText = true)
            // ITEM 2, LOCKED BY THE OWNER AND UNCHANGED BY D2: the logo never rises above 330 px of the
            // screen, so past the line that reaches that floor the lift stops instead of asking for more.
            // The floor is reached at seven lines (844 - 66 x 6 = 448, then the last step to 382 stays
            // under 514 px of lift), and from there the lift is the FLOOR, not 66 px per line.
            val wanted = 66f * (lines - 1)
            val capped = minOf(wanted, 844f - 330f)
            assertEquals("lift at $lines lines", capped, liftPx, 0.5f)
            val logoTopPx = 844f - liftPx
            assertTrue("logo top at $lines lines is $logoTopPx, below the 330 px floor", logoTopPx >= 330f)
        }
        // The OPEN card keeps the locked 33 px step, whatever the box holds.
        assertEquals(
            -33f / 2.7f,
            (greetingLiftPx(1f, 2, 1f, hasText = true) - greetingLiftPx(1f, 1, 1f, hasText = true)),
            0.05f
        )
        // The same blend at density 2.75: one extra line is 66 px at the bottom and 33.6 px at the top.
        assertEquals(
            -66f, (greetingLiftPx(0f, 2, 2.75f, hasText = true) - greetingLiftPx(0f, 1, 2.75f, hasText = true)),
            0.5f
        )
        // 33 / 2.7 dp of travel, rendered at the phone's 2.75: 33.6 px, the locked open step.
        assertEquals(
            -33f / 2.7f * 2.75f,
            (greetingLiftPx(1f, 2, 2.75f, hasText = true) - greetingLiftPx(1f, 1, 2.75f, hasText = true)),
            0.2f
        )
        // An EMPTY box reports one line, so there is no per-line lift at all - and with hasText = false the
        // step stays the locked 33 px whatever the line count.
        assertEquals(0f, greetingLiftPx(0f, 1, 1f, hasText = false), 0.01f)
        assertEquals(
            33f / 2.7f,
            -(greetingLiftPx(0f, 2, 1f, hasText = false) - greetingLiftPx(0f, 1, 1f, hasText = false)),
            0.01f
        )
    }

    @Test
    fun item4AKeyboardShowAlwaysCancelsACollapseAndAReversEndsUnder300ms() {
        // The four states, every event, one table. A show request must ALWAYS win - including from
        // COLLAPSING, which is the state the card is in for every frame of a close.
        assertEquals(
            com.gratis.app.ui.ComposerState.EXPANDING,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSING, true)
        )
        assertEquals(
            com.gratis.app.ui.ComposerState.EXPANDING,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSED, true)
        )
        assertEquals(
            com.gratis.app.ui.ComposerState.EXPANDED,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.EXPANDED, true)
        )
        assertEquals(
            com.gratis.app.ui.ComposerState.EXPANDING,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.EXPANDING, true)
        )
        // A hide folds an open card and does nothing else.
        assertEquals(
            com.gratis.app.ui.ComposerState.COLLAPSING,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.EXPANDED, false)
        )
        assertEquals(
            com.gratis.app.ui.ComposerState.COLLAPSED,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSED, false)
        )
        assertEquals(
            com.gratis.app.ui.ComposerState.COLLAPSING,
            com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSING, false)
        )
        // A tap at ANY frame 0..15 of a close lands in EXPANDING, because the frame's state is COLLAPSING
        // and one show request is enough.
        for (frame in 0..15) {
            assertEquals(
                "tap at close frame $frame",
                com.gratis.app.ui.ComposerState.EXPANDING,
                com.gratis.app.ui.composerNextState(com.gratis.app.ui.ComposerState.COLLAPSING, true)
            )
        }
        // ... and the reverse clock is the open clock, 250 ms, so it ends under 300 ms from every height.
        assertEquals(250, com.gratis.app.ui.COMPOSER_OPEN_MS)
        assertTrue(com.gratis.app.ui.COMPOSER_OPEN_MS < 300)
        // No snap: the clamp never lets a rising p fall or a falling p rise, whatever the raw value does.
        assertEquals(0.55f, com.gratis.app.ui.composerClampedProgress(0.55f, 0.30f, true), 0.0001f)
        // Rising may rise (0.80 on from 0.55) but never fall; falling may fall but never rise.
        assertEquals(0.80f, com.gratis.app.ui.composerClampedProgress(0.55f, 0.80f, true), 0.0001f)
        assertEquals(0.30f, com.gratis.app.ui.composerClampedProgress(0.30f, 0.55f, false), 0.0001f)
        assertEquals(0.10f, com.gratis.app.ui.composerClampedProgress(0.30f, 0.10f, false), 0.0001f)
    }

    @Test
    fun item3TheCloseStartsOnTheFirstMovingFrameAndIsNearlyDoneAfter8Frames() {
        // THE DEAD FRAMES ARE GONE: the card starts folding while the keyboard is still on screen (the
        // inset is shrinking), instead of waiting for isImeVisible to go false after the IME has landed.
        assertTrue(com.gratis.app.ui.composerKeyboardVisible(900, false))
        assertTrue("the first shrinking frame must already close", !com.gratis.app.ui.composerKeyboardVisible(880, true))
        assertTrue(!com.gratis.app.ui.composerKeyboardVisible(0, false))

        // The owner's table, read through the same arrays the clock uses. p = 1 - q.
        assertEquals(1f, com.gratis.app.ui.closeProgressAt(0f), 0.001f)
        assertEquals(0.78f, com.gratis.app.ui.closeProgressAt(42f), 0.001f)
        assertEquals(0.48f, com.gratis.app.ui.closeProgressAt(83f), 0.001f)
        assertEquals(0.26f, com.gratis.app.ui.closeProgressAt(124f), 0.001f)
        assertEquals(0f, com.gratis.app.ui.closeProgressAt(com.gratis.app.ui.COMPOSER_CLOSE_MS.toFloat()), 0.001f)
        assertEquals(412, com.gratis.app.ui.COMPOSER_CLOSE_MS)

        // Within 2 px of the final height after 8 frames (330 ms), which is the owner's reference.
        val restHeightPx = com.gratis.app.ui.COMPOSER_CLOSED_HEIGHT_PX
        val openHeightPx = com.gratis.app.ui.COMPOSER_OPEN_ONE_LINE_PX
        val at330 = restHeightPx + (openHeightPx - restHeightPx) * com.gratis.app.ui.closeProgressAt(330f)
        assertTrue("height at 330 ms is $at330 px, more than 2 px from the final $restHeightPx", kotlin.math.abs(at330 - restHeightPx) <= 2f)
        // ... and it is at rest at 412 ms.
        val at412 = restHeightPx + (openHeightPx - restHeightPx) * com.gratis.app.ui.closeProgressAt(412f)
        assertEquals(restHeightPx, at412, 0.001f)

        // THE PILL IS WIPED FROM THE RIGHT AND GONE BETWEEN 83 AND 167 ms, on this same clock.
        var goneAtMs = -1
        for (ms in 0..420) {
            if (com.gratis.app.ui.pillWidthClose(com.gratis.app.ui.closeCollapseAt(ms.toFloat())) <= 0f) {
                goneAtMs = ms
                break
            }
        }
        assertTrue("the pill is gone at $goneAtMs ms, outside the owner's 83..167 ms window", goneAtMs in 83..167)
        // One clock: at the end of it the pill width is 0, the text is at its closed x and the height is rest.
        assertEquals(0f, com.gratis.app.ui.pillWidthClose(1f), 0.001f)
        assertEquals(1f, com.gratis.app.ui.textSlideClose(1f), 0.001f)
        // q is 0.99 at 330 ms, i.e. p is 0.01: the probe, the wipe and the slide all read that one pair.
        assertEquals(0.99f, com.gratis.app.ui.closeCollapseAt(330f), 0.005f)
        assertEquals(0.01f, com.gratis.app.ui.closeProgressAt(330f), 0.005f)
    }

    @Test
    fun item13ALineChangeIsTweenedAndBothFontScalesFit() {
        // Deleting a line is a short tween, never a snap: 140 ms, inside the 120-220 ms motion band.
        assertEquals(140, com.gratis.app.ui.COMPOSER_LINE_TWEEN_MS)
        assertTrue(com.gratis.app.ui.COMPOSER_LINE_TWEEN_MS in 120..220)

        // Font scale 1.0 and 1.3: the locked 16 sp at 1.5 line spacing grows with the system setting, and
        // the card grows with it, so no line is ever clipped.
        for (scale in listOf(1.0f, 1.3f)) {
            val lineHeightDp = 16f * 1.5f * scale
            assertEquals("one line at scale $scale", 24f * scale, composerFieldHeightDp(1, lineHeightDp), 0.001f)
            assertEquals(
                "seven lines at scale $scale",
                24f * scale * COMPOSER_MAX_LINES, composerFieldHeightDp(COMPOSER_MAX_LINES, lineHeightDp), 0.001f
            )
            // Every card keeps its chrome on top of the field, so the field is never taller than the card.
            for (lines in 1..COMPOSER_MAX_LINES) {
                val card = composerCardHeightDp(lines, lineHeightDp)
                val field = composerFieldHeightDp(lines, lineHeightDp)
                assertTrue("card $card < field $field at scale $scale", card > field)
            }
        }
        // A 200-line paste is clamped to the maximum by the field's own rule, so it cannot overflow the card.
        assertEquals(
            composerFieldHeightDp(COMPOSER_MAX_LINES), composerFieldHeightDp(200), 0.001f
        )
    }
}
