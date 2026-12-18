package com.gratis.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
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
class HeaderUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun homeShowsGratisPrivateMarkAndChatShowsActions() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        // THE OWNER'S ORDER: the eye mark is gone from the bar, and a brand-new chat carries the same
        // three right-hand buttons an existing chat does - copy, new chat, menu. Asserting the absence of
        // the mark is the point: it used to be the only thing on that side, and it made the eye the
        // first thing a reader saw.
        compose.onAllNodesWithTag("header_private", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("header_copy_chat").assertIsDisplayed()
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        compose.onNodeWithTag("menu_button").performClick()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
        compose.onNodeWithTag("header_chat_menu").performClick()
        // By tag: the tag is the stable handle. The menu is a one-row popup again (the four-row in-page
        // panel is reverted - see PhoneScreenshotTest.phoneChatMenu for the full reason), and this row
        // still carries the tag both this test and BatchCTest already use.
        compose.onNodeWithTag("header_delete_chat").performClick()
        compose.waitForIdle()
        // THE DIALOG MUST BE CONFIRMED, not just opened. Pressing the Delete ROW sets
        // confirmDeleteCurrentChat = true, which raises an AlertDialog - and while a dialog is up the
        // header behind it is not "displayed", so asserting on it without confirming fails. This test
        // never confirmed, which is why it reported "The component is not displayed" against the very
        // mark it had just checked. Cancel instead of confirm: deleting is not this test's subject, it
        // only wanted the menu to work.
        compose.onNodeWithTag("cancel_delete_current_chat").performClick()
        compose.waitForIdle()
        // ASSERT THE MENU DID ITS JOB, not a mark that is correctly gone. The old final line checked for
        // contentDescription "Gratis" - but that description lives on header_private, which is drawn only
        // while selectedChatId is null. This test CREATES a chat at the top (drawer_new_chat), so a chat
        // is selected and the private mark is rightly absent; the assertion was stale from a version of
        // the test that never opened a chat. What this test is actually about is the menu, so that is
        // what it checks: the delete row was reachable, the dialog appeared, and after cancelling the
        // header is back with its chat controls.
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
    }
}
