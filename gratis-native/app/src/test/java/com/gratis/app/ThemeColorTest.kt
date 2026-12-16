package com.gratis.app

import androidx.compose.ui.graphics.Color
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.gratisColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ThemeColorTest {
    @Test
    fun lightAndDarkCardAndSurfaceTokensMatchGratisPalette() {
        val light = gratisColorScheme(false)
        val dark = gratisColorScheme(true)
        assertEquals(Color(0xFFF9F9F7), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFFF0EFEB), light.surfaceVariant)
        // v2 (references of 2026-12-05): the dark page now has TWO measured levels instead of one.
        // `background` is the darker shell #0B0B0B and `surface` is the #151515 panel that sits on it.
        // Both were sampled from v2-01-home-dark.jpg (x20 y200 and x540 y600), so this assertion follows
        // the reference rather than being relaxed to make a build pass.
        assertEquals(Color(0xFF0B0B0B), dark.background)
        assertEquals(Color(0xFF151515), dark.surface)
        assertEquals(Color(0xFF2F2F2D), dark.surfaceVariant)
        assertEquals(Color(0xFFC46141), GratisPalette.Accent)
        assertEquals(Color.White, dark.onPrimary)
        assertEquals(Color.Transparent, dark.surfaceTint)
        assertEquals(Color(0xFF3C3C3A), dark.outline)
    }

    @Test
    fun everyMaterialColorRoleIsExplicitlyNeutralOrClayNotDefaultPurple() {
        val dark = gratisColorScheme(true)
        val forbiddenPurple = setOf(
            Color(0xFF6750A4), Color(0xFF625B71), Color(0xFF7D5260),
            Color(0xFFD0BCFF), Color(0xFFCCC2DC), Color(0xFFEFB8C8)
        )
        val roles = listOf(
            dark.primary, dark.onPrimary, dark.primaryContainer, dark.onPrimaryContainer,
            dark.inversePrimary, dark.secondary, dark.onSecondary, dark.secondaryContainer,
            dark.onSecondaryContainer, dark.tertiary, dark.onTertiary, dark.tertiaryContainer,
            dark.onTertiaryContainer, dark.background, dark.onBackground, dark.surface,
            dark.onSurface, dark.surfaceVariant, dark.onSurfaceVariant, dark.surfaceTint,
            dark.inverseSurface, dark.inverseOnSurface, dark.error, dark.onError,
            dark.errorContainer, dark.onErrorContainer, dark.outline, dark.outlineVariant,
            dark.scrim, dark.surfaceBright, dark.surfaceDim, dark.surfaceContainer,
            dark.surfaceContainerHigh, dark.surfaceContainerHighest, dark.surfaceContainerLow,
            dark.surfaceContainerLowest
        )
        assertFalse("A dark Material role still contains the default purple palette", roles.any { it in forbiddenPurple })
        val light = gratisColorScheme(false)
        val lightRoles = listOf(
            light.primary, light.onPrimary, light.primaryContainer, light.onPrimaryContainer,
            light.inversePrimary, light.secondary, light.onSecondary, light.secondaryContainer,
            light.onSecondaryContainer, light.tertiary, light.onTertiary, light.tertiaryContainer,
            light.onTertiaryContainer, light.background, light.onBackground, light.surface,
            light.onSurface, light.surfaceVariant, light.onSurfaceVariant, light.surfaceTint,
            light.inverseSurface, light.inverseOnSurface, light.error, light.onError,
            light.errorContainer, light.onErrorContainer, light.outline, light.outlineVariant,
            light.scrim, light.surfaceBright, light.surfaceDim, light.surfaceContainer,
            light.surfaceContainerHigh, light.surfaceContainerHighest, light.surfaceContainerLow,
            light.surfaceContainerLowest
        )
        assertFalse("A light Material role still contains the default purple palette", lightRoles.any { it in forbiddenPurple })
    }
}
