package com.gratis.app

import com.gratis.app.ui.COMPOSER_MAX_LINES
import com.gratis.app.ui.composerFieldHeightDp
import org.junit.Assert.assertEquals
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
}
