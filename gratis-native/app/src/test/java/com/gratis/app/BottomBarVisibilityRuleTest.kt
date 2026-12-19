// THE BOTTOM BAR'S ONE RULE, proven without a device.
//
// The owner's order (2026-12-19): "the bottom navigation bar must stay in the app, BUT when the user sends
// a message and the reply is streaming, the bar must slide away with an animation (out of the bottom) so
// the chat gets the full height, and it must slide back in smoothly when streaming ends."
//
// That is one pure decision - (route, is a reply streaming, is the keyboard open) -> is the bar on screen -
// which is why it is a plain function in GratisApp.kt rather than logic buried in a composable. This file
// pins it: the shell's own wiring is covered by BottomTabVisibilityTest.
package com.gratis.app

import com.gratis.app.ui.bottomBarVisible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarVisibilityRuleTest {

    @Test
    fun theBarIsThereOnTheChatAndOnEveryListScreenWhenNothingIsHappening() {
        listOf("chat", "chats", "projects", "code", "artifacts").forEach { route ->
            assertTrue(
                "the bar belongs on the '$route' screen when no reply is streaming",
                bottomBarVisible(route, replyStreaming = false, keyboardOpen = false)
            )
        }
    }

    @Test
    fun aStreamingReplyTakesItAwayInTheChatOnly() {
        assertFalse(
            "a reply that is still arriving must get the whole height in the chat",
            bottomBarVisible("chat", replyStreaming = true, keyboardOpen = false)
        )
        // The streaming flag can only be true while the chat is the route, but the rule must not leak:
        // if it were ever true elsewhere, the list screens keep their bar.
        listOf("chats", "projects", "code", "artifacts").forEach { route ->
            assertTrue(
                "streaming must never take the bar away from the '$route' screen",
                bottomBarVisible(route, replyStreaming = true, keyboardOpen = false)
            )
        }
    }

    @Test
    fun theBarComesBackWhenTheReplyStops() {
        assertTrue(
            "a finished reply puts the chat's bar back",
            bottomBarVisible("chat", replyStreaming = false, keyboardOpen = false)
        )
    }

    // The keyboard covers the bar, so the owner does not want a second visible mechanism for it. What the
    // rule does have to do is give the bar's HEIGHT back, because the composer is tuned to sit on the
    // window's bottom edge; without this it would float one bar too high whenever the keyboard is open.
    @Test
    fun theBarKeepsItsHeightUnderTheKeyboardAndLeavesOnlyForStreaming() {
        // The keyboard covers the bar, but the bar must KEEP its layout space: removing it would move
        // the composer - whose lift is a locked value - down by one bar height while typing.
        listOf("chat", "chats", "projects", "code", "artifacts").forEach { route ->
            assertTrue(
                "the bar must keep its height under the keyboard on '$route'",
                bottomBarVisible(route, replyStreaming = false, keyboardOpen = true)
            )
        }
        assertFalse(
            "a streaming reply still hides the bar even with the keyboard open",
            bottomBarVisible("chat", replyStreaming = true, keyboardOpen = true)
        )
    }

    // Settings and its Notifications sub-page never carried the bar: both are entered and left with their
    // own back pill, and the owner's order did not ask for a second way out of a sub-page.
    @Test
    fun settingsAndNotificationsStillHaveNoBar() {
        listOf("settings", "notifications").forEach { route ->
            assertFalse(
                "the '$route' sub-page keeps its own full-height layout",
                bottomBarVisible(route, replyStreaming = false, keyboardOpen = false)
            )
        }
    }
}
