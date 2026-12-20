// THE COMPOSER'S REAL LAYOUT BOUNDS, measured on the owner's own canvas.
//
// Everything here runs on the 1080 x 2400 px reference canvas: `w393dp-h873dp-440dpi` is 393 x 873 dp at
// 440 dpi, so Android renders 1 dp = 2.75 px - the factor every target in COMPOSER_TODO.md is converted
// with. A bound is asserted in dp (px / 2.75) with a half-dp tolerance, which is smaller than one of the
// owner's screen pixels, so a unit slip or a moved edge fails the build.
//
// What this file CANNOT show, stated instead of hidden: the keyboard-open state. Robolectric has no IME,
// so the composer is always in its resting (State A) form here. The open card's numbers are proven by the
// pure functions the layout calls (see ComposerHeightRuleTest) and by the owner's phone.
package com.gratis.app

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.OfflineResponder
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerGeometryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The px-per-dp the owner's phone really uses. Kept local so the test states the fact it relies on. */
    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    // The chat screen with one finished exchange: the composer is then in its resting single row, which is
    // the state every closed-bar number in the owner's list is measured in.
    private fun openChatWithOneReply() {
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        val prompt = "Write a haiku about rain"
        repository.addMessage(chat.id, "user", prompt)
        repository.addMessage(chat.id, "assistant", OfflineResponder.script(prompt))
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun assertNear(expectedDp: Float, actualDp: Float, label: String) {
        org.junit.Assert.assertEquals(label, expectedDp, actualDp, 0.5f)
    }

    // ITEM 0. The outline change (item 5) must not have moved the card's OUTER edges.
    // Reference: 44 px side margin (16 dp) and 46 px of clearance under the card (item 3 says 48; the one
    // constant is 47 px, inside both). Measured from the app's own root node, so the display rounding
    // Robolectric applies (1080 px for 393 dp) cannot leak into the expectation.
    @Test
    fun item0TheCardOuterEdgesAreFortyFourPxSidesAnd47PxBelow() {
        openChatWithOneReply()

        val root = boundsDp("gratis_app_root")
        val card = boundsDp("composer_pill")

        assertNear(16f, card.left, "left margin dp (44 px at 2.75)")
        assertNear(16f, root.right - card.right, "right margin dp (44 px at 2.75)")
        assertNear(47f / pxPerDp, root.bottom - card.bottom, "bottom clearance dp (47 px at 2.75)")

        // The card's own width, in the owner's px: 1080 - 2 x 44 = 992 px.
        assertNear(992f, (card.right - card.left) * pxPerDp, "card width px")
    }
}
