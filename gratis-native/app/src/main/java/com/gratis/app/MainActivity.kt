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
import com.gratis.app.ui.EditTextDebugScreen
import com.gratis.app.ui.theme.GratisTheme

// The only Activity, for VARIANT D of the four-APK comparison round (owner's round H, 2026-12-21).
//
// This build opens ONE screen and nothing else: the minimal composer with an `android.widget.EditText`
// inside `AndroidView` (see EditTextDebugScreen.kt), plus the shared DebugLog overlay that all four variants
// use to timestamp taps, focus changes and text-field teardown. `enableEdgeToEdge()` is kept so the screen
// lays out under the system bars exactly as the real app does - the comparison is only fair if the insets
// behave the same.
//
// The normal app (GratisApp, the appearance preference, the theme-aware system bar painting) is deliberately
// NOT wired here: this APK exists to answer one question about the keyboard, not to be the app.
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
                    EditTextDebugScreen()
                    DebugOverlay()
                }
            }
        }
    }
}
