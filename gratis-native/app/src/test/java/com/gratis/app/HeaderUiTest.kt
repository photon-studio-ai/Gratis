package com.gratis.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertTrue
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

    /** ROUND 2 ITEM 4: wait for the reply to START, then let the header animation settle. */
    private fun waitForReplyStart() {
        // Wait until the offline demo has actually STREAMED a reply into the repository (a word every
        // 30 ms on a real timer). Reading the repository is independent of semantics merging/visibility.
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
        // The header swaps only now; let the ~150+150 ms pill swap and the 300+200 ms title fade finish
        // (the compose test clock advances only while the test drives it).
        compose.mainClock.advanceTimeBy(900)
        compose.waitForIdle()
        val diagNode = compose.onNodeWithTag("header_new_chat").fetchSemanticsNode()
        val decorRect = android.graphics.Rect()
        val decorVisible = compose.activity.window.decorView.getGlobalVisibleRect(decorRect)
        val contentView = compose.activity.findViewById<android.view.View>(android.R.id.content)
        val composeView = (contentView as? android.view.ViewGroup)?.getChildAt(0)
        val viewLoc = intArrayOf(0, 0)
        composeView?.getLocationInWindow(viewLoc)
        val viewRect = android.graphics.Rect()
        val viewVisible = composeView?.getGlobalVisibleRect(viewRect) ?: false
        assertTrue(
            "DIAG header_new_chat: boundsInRoot=${diagNode.boundsInRoot} boundsInWindow=${diagNode.boundsInWindow} " +
                "placed=${diagNode.layoutInfo.isPlaced} parentPlaced=${diagNode.layoutInfo.parentInfo?.isPlaced} " +
                "viewClass=${composeView?.javaClass?.name} viewSize=${composeView?.width}x${composeView?.height} " +
                "viewLoc=${viewLoc.toList()} viewVisible=$viewVisible viewRect=$viewRect " +
                "decorVisible=$decorVisible decorRect=$decorRect " +
                "decorSize=${compose.activity.window.decorView.width}x${compose.activity.window.decorView.height} " +
                "windowVisible=${composeView?.windowVisibility} visibility=${composeView?.visibility} " +
                "attached=${composeView?.isAttachedToWindow} focus=${composeView?.hasWindowFocus()}",
            false
        )
    }

    @Test
    fun homeShowsGratisPrivateMarkAndChatShowsActions() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        // U2 + U3 (owner's order, 2026-12-22, final): AN EMPTY CHAT NO LONGER CARRIES THE THREE
        // BUTTONS. It wears the new bar - one left circle and one joined search/ghost pill - with no
        // title, and the three working buttons return with the first message. That is what this test
        // asserts first; the rest of it (the menu flow) then runs on a chat that HAS a message, which is
        // where those assertions now apply.
        compose.onAllNodesWithTag("header_private", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("chat_top_circle", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("chat_top_pill").assertIsDisplayed()
        compose.onAllNodesWithTag("header_copy_chat", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("header_chat_menu", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("screen_title", useUnmergedTree = true).assertCountEquals(0)

        // ONE MESSAGE brings the old bar back whole: title, copy, new chat and menu.
        compose.onNodeWithTag("chat_composer").performTextInput("first message")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        waitForReplyStart()
        // ROUND 2 ITEM 4: the reply-start bar keeps the left circle and the joined pill (same tags as
        // the empty bar), with the new-chat and three-dot buttons inside the pill; the file button is
        // gone from the bar. Expected value replaced: chat_top_circle count 0 -> 1.
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        compose.onAllNodesWithTag("chat_top_circle", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag("chat_top_pill").assertIsDisplayed()
        compose.onAllNodesWithTag("header_copy_chat", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("header_chat_menu").performClick()
        compose.waitForIdle()
        // ITEM 4: the copy action now lives in the three-dot menu.
        compose.onNodeWithTag("header_copy_chat").assertExists()
        // By tag: the tag is the stable handle. The menu is a one-row popup again (the four-row in-page
        // panel is reverted - see PhoneScreenshotTest.phoneChatMenu for the full reason), and this row
        // still carries the tag both this test and BatchCTest already use.
        compose.onNodeWithTag("header_delete_chat").performClick()
        compose.waitForIdle()
        // THE DIALOG MUST BE CONFIRMED, not just opened. Pressing the Delete ROW sets
        // confirmDeleteCurrentChat = true, which raises the in-page confirmation; while it is up the
        // header behind it is not "displayed", so asserting on it without dismissing fails. Cancel
        // instead of confirm: deleting is not this test's subject, it only wanted the menu to work.
        compose.onNodeWithTag("cancel_delete_current_chat").performClick()
        compose.waitForIdle()
        // What this test is actually about is the menu: the delete row was reachable, the dialog
        // appeared, and after cancelling the header is back with its chat controls.
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
    }
}
