package com.gratis.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class GratisExtraColors(
    val quiet: Color,
    val note: Color,
    val placeholder: Color,
    val circle: Color,
    val iconOnCircle: Color,
    val drawerSurface: Color,
    val drawerActive: Color,
    val drawerDivider: Color,
    val pillFill: Color,
    val pillInk: Color,
    // The header's round pill SURFACE. It must be theme-aware: the dark reference sets the mark on a
    // #2C2C2C disc, but the LIGHT reference (01-home-empty-light.jpg) has NO pill at all - its mark
    // sits bare on the page. In light the pill therefore takes the page's own surface so it disappears
    // instead of painting a dark disc on a white screen.
    val headerPill: Color
)

val LocalGratisColors = staticCompositionLocalOf {
    GratisExtraColors(
        quiet = GratisPalette.QuietLight,
        note = GratisPalette.NoteLight,
        placeholder = GratisPalette.PlaceholderLight,
        circle = GratisPalette.CircleLight,
        iconOnCircle = GratisPalette.IconOnCircleLight,
        drawerSurface = GratisPalette.DrawerSurfaceLight,
        drawerActive = GratisPalette.DrawerActiveLight,
        drawerDivider = GratisPalette.DrawerDividerLight,
        pillFill = GratisPalette.PillFillLight,
        pillInk = GratisPalette.PillInkLight,
        headerPill = GratisPalette.CircleLight
    )
}

// Every Material 3 colour role is explicit in both schemes. This prevents the
// library's default purple seed roles (including surface tint/container roles)
// from leaking into dialogs, menus, sheets, switches or selected controls.
private val LightScheme = lightColorScheme(
    primary = GratisPalette.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0EFEB),
    onPrimaryContainer = GratisPalette.TextLight,
    inversePrimary = GratisPalette.Accent,
    secondary = GratisPalette.MutedLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7E6E2),
    onSecondaryContainer = GratisPalette.TextLight,
    tertiary = GratisPalette.QuietLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF0EFEB),
    onTertiaryContainer = GratisPalette.TextLight,
    background = GratisPalette.PageLight,
    onBackground = GratisPalette.TextLight,
    surface = GratisPalette.CardLight,
    onSurface = GratisPalette.TextLight,
    surfaceVariant = GratisPalette.SurfaceLight,
    onSurfaceVariant = GratisPalette.MutedLight,
    surfaceTint = Color.Transparent,
    inverseSurface = GratisPalette.TextLight,
    inverseOnSurface = Color.White,
    error = GratisPalette.Accent,
    onError = Color.White,
    errorContainer = Color(0xFFF0EFEB),
    onErrorContainer = GratisPalette.TextLight,
    outline = GratisPalette.BorderLight,
    outlineVariant = GratisPalette.BorderLight,
    scrim = Color.Black,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFE4E3DF),
    surfaceContainer = Color(0xFFF0EFEB),
    surfaceContainerHigh = Color(0xFFE7E6E2),
    surfaceContainerHighest = Color(0xFFE4E3DF),
    surfaceContainerLow = Color(0xFFF5F5F3),
    surfaceContainerLowest = Color.White
)

private val DarkScheme = darkColorScheme(
    primary = GratisPalette.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2F2F2D),
    onPrimaryContainer = Color(0xFFF5F5F3),
    inversePrimary = GratisPalette.Accent,
    secondary = Color(0xFFAAA9A4),
    onSecondary = Color(0xFF151515),
    secondaryContainer = Color(0xFF323232),
    onSecondaryContainer = Color(0xFFF5F5F3),
    tertiary = Color(0xFF3C3C3A),
    onTertiary = Color(0xFFF5F5F3),
    tertiaryContainer = Color(0xFF2F2F2D),
    onTertiaryContainer = Color(0xFFF5F5F3),
    // v2 (references of 2026-12-05): the page now has TWO levels. `background` is the DARKER shell
    // #0B0B0B and `surface` is the #151515 panel that sits on it, moving up from #20201E. Measured
    // samples: #0B0B0B at x20 y200 and #151515 at x540 y600 of v2-01-home-dark.jpg.
    //
    // Doing it HERE, in the theme, is deliberate: a colour cannot move a line of layout, so every
    // measured position from the earlier batches stays exactly where it was. An earlier attempt put a
    // 98 dp spacer into GratisApp.kt to place the panel, which pushed the header and every body down
    // and broke five geometry checks plus the drawer.
    background = GratisPalette.ShellDark,
    onBackground = GratisPalette.TextDark,
    surface = GratisPalette.PanelDark,
    onSurface = Color(0xFFF5F5F3),
    surfaceVariant = Color(0xFF2F2F2D),
    onSurfaceVariant = Color(0xFFAAA9A4),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF5F5F3),
    inverseOnSurface = Color(0xFF151515),
    error = GratisPalette.Accent,
    onError = Color.White,
    errorContainer = Color(0xFF2F2F2D),
    onErrorContainer = Color(0xFFF5F5F3),
    outline = Color(0xFF3C3C3A),
    outlineVariant = Color(0xFF3C3C3A),
    scrim = Color.Black,
    surfaceBright = Color(0xFF323232),
    surfaceDim = Color(0xFF151515),
    surfaceContainer = Color(0xFF20201E),
    surfaceContainerHigh = Color(0xFF2F2F2D),
    surfaceContainerHighest = Color(0xFF323232),
    surfaceContainerLow = Color(0xFF20201E),
    surfaceContainerLowest = Color(0xFF151515)
)

private val LightExtra = GratisExtraColors(
    quiet = GratisPalette.QuietLight,
    note = GratisPalette.NoteLight,
    placeholder = GratisPalette.PlaceholderLight,
    circle = GratisPalette.CircleLight,
    iconOnCircle = GratisPalette.IconOnCircleLight,
    drawerSurface = GratisPalette.DrawerSurfaceLight,
    drawerActive = GratisPalette.DrawerActiveLight,
    drawerDivider = GratisPalette.DrawerDividerLight,
    pillFill = GratisPalette.PillFillLight,
    pillInk = GratisPalette.PillInkLight,
    headerPill = GratisPalette.CircleLight
)

private val DarkExtra = GratisExtraColors(
    quiet = GratisPalette.QuietDark,
    note = GratisPalette.NoteDark,
    placeholder = Color(0xFF969590),
    circle = Color(0xFF323232),
    iconOnCircle = Color(0xFFF5F5F3),
    drawerSurface = GratisPalette.DrawerSurfaceDark,
    drawerActive = GratisPalette.DrawerActiveDark,
    drawerDivider = GratisPalette.DrawerDividerDark,
    pillFill = GratisPalette.PillFillDark,
    pillInk = GratisPalette.PillInkDark,
    headerPill = GratisPalette.HeaderPillDark
)

fun gratisColorScheme(darkTheme: Boolean) = if (darkTheme) DarkScheme else LightScheme
fun gratisExtraColors(darkTheme: Boolean) = if (darkTheme) DarkExtra else LightExtra

@Composable
fun GratisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = gratisColorScheme(darkTheme)
    val extra = gratisExtraColors(darkTheme)
    CompositionLocalProvider(LocalGratisColors provides extra) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GratisTypography,
            content = content
        )
    }
}
