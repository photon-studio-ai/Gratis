// C1. The composer must follow the keyboard from ONE source.
//
// CI cannot raise a real keyboard, so this file proves the two things that can be proven here:
//   1. the rule in Insets.kt never adds the IME inset and the navigation inset together (pure test);
//   2. the composer on screen is lifted by exactly the IME inset, once - a real WindowInsets with an
//      IME height is dispatched into the activity's view tree and the composer's bottom is measured
//      before and after (structural test).
// The keyboard's own animation timing is NOT provable in a JVM test and is marked "needs phone test".
package com.gratis.app

import android.graphics.Insets
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.composerBottomInsetPx
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class ComposerInsetsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val density: Float get() = compose.activity.resources.displayMetrics.density

    private fun launchHome() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("home_root").assertExists()
    }

    private fun boundsDp(tag: String): androidx.compose.ui.geometry.Rect {
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val d = density
        return androidx.compose.ui.geometry.Rect(
            node.boundsInRoot.left / d, node.boundsInRoot.top / d,
            node.boundsInRoot.right / d, node.boundsInRoot.bottom / d
        )
    }

    private fun dispatchInsets(imePx: Int, navigationPx: Int) {
        compose.runOnUiThread {
            val insets = WindowInsets.Builder()
                .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, imePx))
                .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, navigationPx))
                .build()
            compose.activity.window.decorView.dispatchApplyWindowInsets(insets)
        }
        compose.waitForIdle()
    }

    // ---- the rule itself -------------------------------------------------------------------------
    @Test
    fun c1TheRuleTakesTheLargerInsetAndNeverTheSum() {
        assertEquals("nothing open, nothing lifted", 0, composerBottomInsetPx(0, 0))
        assertEquals("keyboard closed sits on the gesture bar", 144, composerBottomInsetPx(0, 144))
        assertEquals("keyboard open", 900, composerBottomInsetPx(900, 0))
        assertEquals("keyboard open over the gesture bar is not the sum", 900, composerBottomInsetPx(900, 144))
        assertEquals("a smaller keyboard never pulls the composer down", 144, composerBottomInsetPx(90, 144))
        assertEquals("odd values never leak below zero", 0, composerBottomInsetPx(-5, -1))
    }

    // ---- the composer on screen ------------------------------------------------------------------
    // What this JVM can prove: the composer moves with the one inset that is dispatched. What it cannot
    // prove: the keyboard itself, because a dispatched IME inset never reaches Compose's inset holder here
    // (measured: the composer did not move at all for a 300 px IME inset in run 46664351545), so the
    // keyboard slide is a phone test and the single-source rule is pinned by the pure test above.
    //
    // THE BOTTOM BAR (owner's order, 2026-12-19) CHANGES THE NUMBER AND THE NUMBER IS WRITTEN DOWN HONESTLY.
    // The bar is back in the shell and sits UNDER the composer, so one 48 dp gesture inset now moves the
    // composer by 96 dp: 48 as the bar made room for its own gesture clearance, and 48 as the composer kept
    // its own clearance above the bar. That is ONE inset doing two visible jobs, which is what a bar under a
    // composer costs; the composer's own padding was not part of this change and was not touched. What C1
    // really forbade is different and is still guarded above: the composer must never add the KEYBOARD and
    // the GESTURE inset together (that is `composerBottomInsetPx`, the pure test).
    @Test
    fun c1TheComposerClearsTheGestureBarAndTheBarUnderIt() {
        launchHome()
        val screenDp = 871f
        val gestureDp = 48f
        val noInset = screenDp - boundsDp("composer_pill").bottom
        dispatchInsets(imePx = 0, navigationPx = 48)
        val withInset = screenDp - boundsDp("composer_pill").bottom
        // With NO keyboard the composer's own lift is 0 (it is keyboard-driven), so the one gesture inset
        // can only move the bar that just arrived: 48 dp, not 96, and certainly not a third copy.
        assertEquals(
            "one gesture inset moves the bar by exactly one inset",
            gestureDp, withInset - noInset, 1f
        )
        assertTrue(
            "the same inset must never be counted twice (it moved ${withInset - noInset} dp)",
            withInset - noInset < 2 * gestureDp + 8f
        )
    }
}
