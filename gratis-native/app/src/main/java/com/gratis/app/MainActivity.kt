package com.gratis.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gratis.app.data.NativePreferences
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.gratis.app.ui.DebugLog
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.DebugOverlay
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.LocalImagePreviewHost
import androidx.core.view.WindowInsetsControllerCompat
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.GratisTheme

// The only Activity. Two jobs:
//
// 1. `enableEdgeToEdge` with theme-aware bar icon colours. `SystemBarStyle.light(scrim, darkScrim)` paints
// DARK icons (for a light page) and `SystemBarStyle.dark(scrim)` paints LIGHT icons (for a dark page).
// The scrim is the page colour, so when the bar is drawn translucent the page and the bar agree and there
// is no visible stripe. No bar height is written anywhere: the insets come from the platform.
// 2. Nothing else — the whole UI is Compose.
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val preferences = remember { NativePreferences(this@MainActivity) }
            var appearance by remember { mutableStateOf(preferences.appearance()) }
            val nowDark = when (appearance) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            // ROUND 8: the image preview lives at the top of THIS activity window, above GratisApp,
            // DebugOverlay, the header, the tab bar, the composer and the system-bar areas. No Dialog.
            val imagePreviewHost = remember { ImagePreviewHostState() }
            val imagePreviewOpen = imagePreviewHost.item?.kind == ComposerAttachmentKind.IMAGE
            GratisTheme(darkTheme = nowDark) {
                // The system bars follow the selected app theme, including Light/Dark/System.
                SideEffect {
                    if (imagePreviewOpen) {
                        // ROUND 10 ITEM 1: the image preview is full-screen BEHIND the status and
                        // navigation bars, so the preview's bars must be TRANSPARENT (not black): the
                        // image and the top/bottom shadings show through them. Icons stay light and
                        // there is no contrast scrim; the navigation handle is kept (nav bars are never
                        // hidden). The normal bars are restored by the branch below on close.
                        val clear = android.graphics.Color.TRANSPARENT
                        enableEdgeToEdge(
                            statusBarStyle = SystemBarStyle.dark(clear),
                            navigationBarStyle = SystemBarStyle.dark(clear),
                        )
                        this@MainActivity.window.statusBarColor = clear
                        this@MainActivity.window.navigationBarColor = clear
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            this@MainActivity.window.isStatusBarContrastEnforced = false
                            this@MainActivity.window.isNavigationBarContrastEnforced = false
                        }
                        WindowInsetsControllerCompat(
                            this@MainActivity.window,
                            this@MainActivity.window.decorView,
                        ).apply {
                            isAppearanceLightStatusBars = false
                            isAppearanceLightNavigationBars = false
                        }
                        return@SideEffect
                    }
                    // THE TOP MUST BE ONE COLOUR. Measured from the owner's two recordings: Claude's
                    // status bar and header are BOTH #090909 and only the panel below is lighter; ours
                    // painted the status bar with PageDark (#151515) while the header sat on ShellDark
                    // (#0B0B0B), which is the "chat colour, black, chat colour again" band he reported.
                    // Painting the system bars with the SHELL colour makes the whole top one band.
                    val colour = if (nowDark) GratisPalette.ShellDark else GratisPalette.PageLight
                    // ITEM 3 (owner, 2026-12-23): the gesture area is the PAGE colour (#181818 in the
                    // dark theme), NOT the #0A0A0A of the status bar. The navigation bar used to be
                    // handed the same ShellDark as the status bar, which is exactly what he measured
                    // under the bottom bar. The status bar keeps #0A0A0A.
                    val navColour = GratisPalette.navigationBarColour(nowDark)
                    enableEdgeToEdge(
                        statusBarStyle = if (nowDark) {
                            SystemBarStyle.dark(colour.toArgb())
                        } else {
                            SystemBarStyle.light(colour.toArgb(), colour.toArgb())
                        },
                        navigationBarStyle = if (nowDark) {
                            SystemBarStyle.dark(navColour.toArgb())
                        } else {
                            SystemBarStyle.light(navColour.toArgb(), navColour.toArgb())
                        }
                    )
                }
                CompositionLocalProvider(LocalImagePreviewHost provides imagePreviewHost) {
                    Box(Modifier.fillMaxSize()) {
                        GratisApp(appearance = appearance, onAppearanceChange = { selected ->
                            appearance = selected
                            preferences.setAppearance(selected)
                        })
                        // VARIANT B: the shared overlay. It is an align(TopStart) Column with a background and
                        // no pointerInput, so it is not a hit target and touches pass through to the composer.
                        DebugOverlay()
                        // ROUND 8: the image preview is the LAST child, so it is above everything in this
                        // window; it draws #000000 over the whole window (including the system-bar areas).
                        ImagePreviewHostOverlay(imagePreviewHost)
                    }
                }
            }
        }
    }
}
