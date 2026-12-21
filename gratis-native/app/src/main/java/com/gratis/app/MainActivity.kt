package com.gratis.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.gratis.app.ui.DebugLog
import com.gratis.app.ui.DebugOverlay
import com.gratis.app.ui.MinimalDebugScreen
import com.gratis.app.ui.theme.GratisTheme

// The only Activity. Two jobs:
//
// 1. `enableEdgeToEdge` so the page draws behind the system bars and the insets come from the platform
//    instead of hardcoded bar heights.
// 2. Nothing else — the whole UI is Compose.
//
// VARIANT C (owner's round H, 2026-12-21): this build shows ONLY MinimalDebugScreen — a dark page with one
// plain BasicTextField in an imePadding() box — plus the DebugLog overlay. The composer, the theme switch,
// the appearance preference and the BackHandler are all deliberately gone, so nothing but the platform's
// own keyboard handling can move anything. `windowSoftInputMode` is `adjustResize` in the manifest and is
// unchanged.
class MainActivity : ComponentActivity() {

    // BACK, LOGGED WITHOUT CHANGING WHAT BACK DOES. This screen registers no BackHandler, so Back finishes
    // the Activity - and that must stay true, or the log would be measuring itself. Overriding the deprecated
    // onBackPressed() is the one hook that runs on the same path and then continues to super, so the system
    // action is byte-for-byte what it was; it only means we can see the moment in the overlay.
    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        DebugLog.add("BACK pressed")
        super.onBackPressed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    MinimalDebugScreen()
                    DebugOverlay()
                }
            }
        }
    }
}
