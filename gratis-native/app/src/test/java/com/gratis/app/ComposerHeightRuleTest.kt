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
    fun zeroOrNegativeLinesClampToOneLine() {
        assertEquals(24f, composerFieldHeightDp(0), 0.001f)
        assertEquals(24f, composerFieldHeightDp(-4), 0.001f)
    }
}
