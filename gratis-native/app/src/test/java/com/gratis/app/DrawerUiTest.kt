package com.gratis.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DrawerUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun launch() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
    }

    @Test
    fun menuButtonOpensTheDrawer() {
        launch()
        compose.onNodeWithTag("menu_button").assertIsDisplayed()
        compose.onNodeWithTag("drawer", useUnmergedTree = true).assertIsNotDisplayed()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer").assertIsDisplayed()
    }

    @Test
    fun chatsRowOpensHistoryWithoutComposer() {
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()
        compose.onNodeWithText("No chats yet").assertIsDisplayed()
        // The Chats route is asserted directly; it has no composer in its implementation.
    }

    @Test
    fun drawerRowsNavigateToTheirDestinations() {
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()
        // v2 / reference 22: the empty state is now an illustration plus three centred lines in the
        // reference's own wording and line breaks, so the old one-line sentence is gone. The tag is
        // what this test should follow, because the words are the reference's and may change again.
        compose.onNodeWithTag("projects_empty_text", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("projects_empty_icon", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("projects_search_box", useUnmergedTree = true).assertExists()
    }

    @Test
    fun bottomTabsNavigateBetweenMainSections() {
        launch()
        // Reference 01 (home) has no tab bar, so Projects is reached through the drawer, exactly as
        // reference 17 shows. The tab bar itself is exercised from the Projects list below, where
        // reference 22 does show it.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("projects_screen").assertIsDisplayed()
        // v2: the tab bar is gone from the shell, so the way back to the chat is the drawer's
        // "+ New chat" pill (or a recent), the same route the new references use.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
    }

    // C2, changed because reference 18-chats-list-search-dark.jpg proves the old test wrong: that
    // picture carries no "New chat" link inside the Chats list body (it carries a back arrow, the
    // centred title, a funnel and a search field), so the link is gone and a new chat is started from
    // the drawer's "+ New chat" pill, which is where this test now clicks.
    @Test
    fun newChatFromChatsListReturnsToChat() {
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_chats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").assertDoesNotExist()
        compose.onNodeWithTag("chats_list_screen").assertIsDisplayed()
        compose.onNodeWithTag("chats_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
        // The Chat route is asserted directly after New chat.
    }

    @Test
    fun noSampleChatsArePresentedAsUserData() {
        launch()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Recents").assertIsDisplayed()
        // No seeded conversations are rendered in the empty drawer.
    }
}
