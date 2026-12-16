package com.gratis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gratis.app.data.NativePreferences
import androidx.compose.ui.graphics.toArgb
import com.gratis.app.ui.GratisApp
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
            GratisTheme(darkTheme = nowDark) {
                // The system bars follow the selected app theme, including Light/Dark/System.
                SideEffect {
                    val colour = if (nowDark) GratisPalette.PageDark else GratisPalette.PageLight
                    enableEdgeToEdge(
                        statusBarStyle = if (nowDark) {
                            SystemBarStyle.dark(colour.toArgb())
                        } else {
                            SystemBarStyle.light(colour.toArgb(), colour.toArgb())
                        },
                        navigationBarStyle = if (nowDark) {
                            SystemBarStyle.dark(colour.toArgb())
                        } else {
                            SystemBarStyle.light(colour.toArgb(), colour.toArgb())
                        }
                    )
                }
                GratisApp(appearance = appearance, onAppearanceChange = { selected ->
                    appearance = selected
                    preferences.setAppearance(selected)
                })
            }
        }
    }
}
