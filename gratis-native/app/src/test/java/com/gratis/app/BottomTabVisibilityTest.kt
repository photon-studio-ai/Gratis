// Where the bottom tab bar is and is not allowed to appear.
//
// THE OWNER'S ORDER (2026-12-19): "the bottom navigation bar must stay in the app, BUT when the user sends
// a message and the reply is streaming, the bar must slide away with an animation (out of the bottom) so
// the chat gets the full height, and it must slide back in smoothly when streaming ends."
//
// So the bar is on the chat and on the four list screens, and the ONE thing that takes it away is a reply
// that is still arriving. (The rule itself, including the keyboard case, is pinned without a device in
// BottomBarVisibilityRuleTest; these tests check that the shell is actually wired to it.)
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class BottomTabVisibilityTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun launch() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
    }

    @Test
    fun theHomeScreenCarriesTheBar() {
        launch()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
        compose.onNodeWithTag("bottom_navigation").assertIsDisplayed()
    }

    // The whole point of the order: a reply that is arriving owns the height, so the bar is gone for as
    // long as it is arriving, and it is back the moment the reply stops.
    @Test
    fun aStreamingReplyTakesTheBarAwayAndStoppingBringsItBack() {
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("Does the bar get out of the way")
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        // The offline reply is driven by a real word timer, so it is still arriving here - which is what
        // ChatBatchBTest proves with this same stop control. If it had already finished, this test would
        // be measuring the finished state instead.
        compose.onNodeWithTag("stop_stream").assertIsDisplayed()
        compose.onAllNodesWithTag("bottom_navigation").assertCountEquals(0)

        // Ending the reply slides the bar back in, so the bar returns to the tree.
        compose.onNodeWithTag("stop_stream").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bottom_navigation").assertIsDisplayed()
    }

    // Every one of the other screens is still reachable through the drawer, exactly as before, and each
    // of them carries the bar while nothing is streaming.
    @Test
    fun everyListScreenIsReachableAndCarriesTheBar() {
        launch()

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()
        compose.onNodeWithTag("bottom_navigation").assertIsDisplayed()

        // C2, unchanged: the Chats list carries a BACK ARROW where the other screens carry the drawer
        // button, so the way out of it is that arrow, not the menu button.
        compose.onNodeWithTag("chats_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()

        // C2, unchanged: Code and Artifacts are reached through the drawer, not through a bar.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_code").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("workspace_screen").assertIsDisplayed()

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("artifacts_screen").assertIsDisplayed()

        // One bar in the shell, not one per screen.
        compose.onAllNodesWithTag("bottom_navigation").assertCountEquals(1)
    }

    @Test
    fun theChatScreenCarriesTheBarWhileNothingIsStreaming() {
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()

        // The Projects screen DOES carry the drawer button, so this path is fine. This test seeds no
        // chats, so there is no drawer_recent_0 to click; the drawer's own "+ New chat" pill is the
        // way into the chat when the recents list is empty.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").assertIsDisplayed()
        compose.onNodeWithTag("bottom_navigation").assertIsDisplayed()
    }
}
