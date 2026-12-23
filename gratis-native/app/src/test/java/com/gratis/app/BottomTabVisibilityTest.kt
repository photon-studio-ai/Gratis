// Where the bottom tab bar is allowed to appear, measured from the reference set:
// reference 01 (home) and 04 to 09 (an open chat) show no bar at all, while 18 (Chats) and 22
// (Projects) show it. These tests pin that rule so the bar cannot creep back onto the home screen.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.GratisApp
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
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
    fun homeHasNoTabBar() {
        launch()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
        compose.onAllNodesWithTag("bottom_navigation").assertCountEquals(0)
    }

    @Test
    fun openChatHasNoTabBar() {
        launch()
        compose.onNodeWithTag("chat_composer").performTextInput("Where is the tab bar")
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        // ROUND 2 ITEM 4: the chat header title exists once the reply has STARTED (the offline demo
        // answers a word every 30 ms on a real timer). Wait for a non-blank reply in the repository,
        // then let the header animation settle before asserting.
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val deadline = System.currentTimeMillis() + 6000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            val replied = repository.list().any { chat ->
                chat.messages.any { it.role == "assistant" && it.text.isNotBlank() }
            }
            if (replied) break
            Thread.sleep(40)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
        // The chat header title only exists once a chat is actually open, so this is not the home state.
        compose.onNodeWithTag("screen_title").assertIsDisplayed()
        compose.onAllNodesWithTag("message_user").assertCountEquals(1)
        compose.onAllNodesWithTag("bottom_navigation").assertCountEquals(0)
    }

    // v2 (references of 2026-12-05, study/screenshots-v2/): THE TAB BAR IS GONE from the shell.
    // None of the five new references has one - the home screen, the chat, the drawer, Projects and
    // Artifacts all reach their screens through the drawer - so the old claim "every list screen shows
    // the tab bar" is no longer what the app is supposed to look like. What still has to be true is:
    // every one of those screens is REACHABLE, and no tab bar is drawn anywhere.
    @Test
    fun everyListScreenIsReachableAndNoTabBarIsDrawn() {
        launch()

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()

        // C2, unchanged: the Chats list carries a BACK ARROW where the other screens carry the drawer
        // button, so the way out of it is that arrow, not the menu button.
        compose.onNodeWithTag("chats_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()

        // C2, unchanged: Code and Artifacts are reached through the drawer now, not through a bar.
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

        // The claim the new references actually make: no tab bar on any of them.
        assertEquals("v2 draws no bottom tab bar on any screen", 0,
            compose.onAllNodesWithTag("bottom_navigation").fetchSemanticsNodes().size)
    }

    @Test
    fun theChatScreenShowsNoTabBarEither() {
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
        compose.onAllNodesWithTag("bottom_navigation").assertCountEquals(0)
    }
}
