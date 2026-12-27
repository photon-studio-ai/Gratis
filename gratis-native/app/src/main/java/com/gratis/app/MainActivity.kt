package com.gratis.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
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
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.DebugLog
import com.gratis.app.ui.PreviewDiagBox
import com.gratis.app.ui.VideoPreviewDiag
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.DebugOverlay
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.LocalImagePreviewHost
import androidx.core.view.WindowInsetsCompat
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

    // ROUND 14 (owner, 2026-12-28): the host state is an activity property (not a `remember`) so the
    // activity-level Back guard and the diagnostic logs can see it, and so an in-process activity
    // recreate can restore a video preview from VideoPreviewKeepAlive instead of dropping to the chat.
    private val previewHost = ImagePreviewHostState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ROUND 14: diagnostics FIRST, so a failure in the first composition is also recorded. The box is
        // drawn only in the diagnostic release build (BuildConfig.DIAG_BUILD); see VideoPreviewDiag.kt.
        VideoPreviewDiag.install(applicationContext)
        VideoPreviewDiag.event(
            "ACTIVITY_CREATE",
            "savedState=${savedInstanceState != null} commit=${BuildConfig.BUILD_COMMIT} diagBuild=${BuildConfig.DIAG_BUILD}"
        )
        previewHost.restoreFromKeepAlive()
        // ROUND 14: EVERY Back while a preview is open is consumed here when no Compose BackHandler has
        // handled it yet - it can never fall through to finish() the app. With no preview open this keeps
        // the normal Back behaviour (finish). Compose BackHandlers added later in composition (the video
        // sheet's own, a sheet's, the delete dialog's) take priority because the dispatcher is LIFO.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val open = previewHost.item
                VideoPreviewDiag.event(
                    "BACK_ACTIVITY",
                    "preview=${open?.kind ?: "none"} name=${open?.name ?: "-"} uri=${VideoPreviewDiag.uriTypeOf(open?.uri)}"
                )
                if (open != null) {
                    // Preview open: Back is consumed. The sheet's own BackHandler closes a settled sheet;
                    // a Back that arrives before the sheet composes must NEVER close the app.
                    return
                }
                finish()
            }
        })
        handleDiagIntent(intent)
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
            // ROUND 14: the host is the activity's own property (see the top of the class).
            val imagePreviewHost = previewHost
            val imagePreviewOpen = imagePreviewHost.item?.kind == ComposerAttachmentKind.IMAGE
            // ROUND 10 ITEM 3: read the chrome state during composition so a tap that hides the preview
            // chrome recomposes MainActivity and the SideEffect below hides / restores the status bar.
            val imagePreviewChromeHidden = imagePreviewHost.chromeHidden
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
                        // ROUND 10 ITEM 3: hide the STATUS bar while the preview chrome is hidden, show it
                        // again when the chrome returns. The navigation bar and its handle are never
                        // hidden. The preview overlay ignores insets, so the image does not move or resize.
                        PreviewSystemBars.setStatusBarHidden(this@MainActivity, imagePreviewChromeHidden)
                        return@SideEffect
                    }
                    // ROUND 10 ITEM 3: outside the image preview the status bar is always shown (this also
                    // restores it when the preview closes, including Back while the chrome was hidden).
                    PreviewSystemBars.setStatusBarHidden(this@MainActivity, false)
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
                        // ROUND 8: the image preview is the LAST child of the app content, so it is above
                        // everything in this window; it draws #000000 over the whole window (including the
                        // system-bar areas).
                        ImagePreviewHostOverlay(imagePreviewHost)
                        // ROUND 14: the diagnostic box is drawn AFTER the preview overlay, so it stays on
                        // screen while the preview is open, after it closes and after the app restarts.
                        // Only the diagnostic release build has BuildConfig.DIAG_BUILD = true.
                        if (BuildConfig.DIAG_BUILD) {
                            PreviewDiagBox(
                                Modifier
                                    .align(Alignment.TopStart)
                                    // y = 152 dp: below the video sheet's header on a 2.75 px/dp screen (302 px)
                                    // AND on the emulator's 2.625 px/dp (398 px), so it never covers the X.
                                    .offset(x = 4.dp, y = 152.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        VideoPreviewDiag.event("ACTIVITY_NEW_INTENT")
        handleDiagIntent(intent)
    }

    override fun onDestroy() {
        VideoPreviewDiag.event(
            "ACTIVITY_DESTROY",
            "finishing=$isFinishing changingConfig=$isChangingConfigurations previewOpen=${previewHost.item != null}"
        )
        super.onDestroy()
    }

    /** ROUND 14, diagnostic build only: `--es gratis_diag recorded` attaches the pushed diag_input.mp4. */
    private fun handleDiagIntent(intent: Intent?) {
        val cmd = intent?.getStringExtra("gratis_diag")
        if (!cmd.isNullOrBlank()) {
            VideoPreviewDiag.event("DIAG_INTENT", "gratis_diag=$cmd")
            VideoPreviewDiag.requestCommand(cmd)
        }
    }
}

/**
 * ROUND 10 ITEM 3: the ONE place that hides/shows the Android status bar for the image preview. The
 * navigation bar/handle is deliberately never touched. `lastStatusBarHidden` records the last requested
 * visibility so the JVM tests can prove the hide -> show -> restore sequence; the real call is the
 * WindowInsetsControllerCompat line below. On-glass visibility still needs the phone.
 */
internal object PreviewSystemBars {
    @Volatile
    var lastStatusBarHidden: Boolean? = null

    fun setStatusBarHidden(activity: ComponentActivity, hidden: Boolean) {
        lastStatusBarHidden = hidden
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}
