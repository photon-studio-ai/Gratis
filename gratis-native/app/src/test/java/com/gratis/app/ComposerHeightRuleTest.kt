package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.closedBarPreview
import com.gratis.app.ui.composerCardHeightDp
import com.gratis.app.ui.composerFieldHeightDp
import com.gratis.app.ui.composerIsStateB
import com.gratis.app.ui.greetingAlphaFor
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
}
