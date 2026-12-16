package com.gratis.app

import androidx.compose.ui.graphics.toArgb
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.gratisColorScheme
import com.gratis.app.ui.theme.gratisExtraColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

// The theme carries the web app's own values. If someone changes a colour in Color.kt without changing
// `app/css/theme.css` (or the other way round) this test fails, which is the point: the two apps share one
// palette and this is the tripwire.
class ThemeTest {

    @Test
    fun lightSchemeUsesTheWebAppsPageSurfaceAndAccent() {
        val scheme = gratisColorScheme(darkTheme = false)
        assertEquals(0xFFF9F9F7.toInt(), scheme.background.toArgb())
        assertEquals(0xFFFFFFFF.toInt(), scheme.surface.toArgb())
        assertEquals(0xFFF0EFEB.toInt(), scheme.surfaceVariant.toArgb())
        assertEquals(0xFFC46141.toInt(), scheme.primary.toArgb())
        assertEquals(0xFF121210.toInt(), scheme.onBackground.toArgb())
    }

    @Test
    fun darkSchemeUsesTheWebAppsPageSurfaceAndAccent() {
        val scheme = gratisColorScheme(darkTheme = true)
        // v2: two measured levels now - #0B0B0B behind, #151515 panel in front. See ThemeColorTest.
        assertEquals(0xFF0B0B0B.toInt(), scheme.background.toArgb())
        assertEquals(0xFF151515.toInt(), scheme.surface.toArgb())
        assertEquals(0xFF2F2F2D.toInt(), scheme.surfaceVariant.toArgb())
        assertEquals(0xFFC46141.toInt(), scheme.primary.toArgb())
        assertEquals(0xFFFAF8F7.toInt(), scheme.onBackground.toArgb())
    }

    @Test
    fun drawerTokensMatchTheMeasuredReference() {
        val dark = gratisExtraColors(darkTheme = true)
        assertEquals(0xFF111111.toInt(), dark.drawerSurface.toArgb())
        assertEquals(0xFF414141.toInt(), dark.drawerActive.toArgb())
        assertEquals(0xFF202020.toInt(), dark.drawerDivider.toArgb())
        assertEquals(0xFFF9F9F7.toInt(), dark.pillFill.toArgb())
        assertEquals(0xFF20201E.toInt(), dark.pillInk.toArgb())

        val light = gratisExtraColors(darkTheme = false)
        assertEquals(0xFFF5F5F3.toInt(), light.drawerSurface.toArgb())
        assertEquals(0xFF20201E.toInt(), light.pillFill.toArgb())
    }

    @Test
    fun theTwoThemesAreActuallyDifferent() {
        val light = gratisExtraColors(darkTheme = false)
        val dark = gratisExtraColors(darkTheme = true)
        assertNotEquals(light.drawerSurface.toArgb(), dark.drawerSurface.toArgb())
        assertNotEquals(light.quiet.toArgb(), dark.quiet.toArgb())
        assertNotEquals(light.note.toArgb(), dark.note.toArgb())
    }

    @Test
    fun theAccentIsTheOneClayInBothThemes() {
        assertEquals(0xFFC46141.toInt(), GratisPalette.Accent.toArgb())
        assertEquals(0xFF121210.toInt(), GratisPalette.OnAccent.toArgb())
    }
}
