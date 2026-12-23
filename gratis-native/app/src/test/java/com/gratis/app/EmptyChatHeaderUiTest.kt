// U2 + U3 — THE EMPTY CHAT'S HEADER, AND THE PAGE THAT MUST NOT MOVE.
//
// The owner's order (2026-12-22, final): an EMPTY chat shows only the left circle and the joined
// search/ghost pill - no title and none of the three old buttons - and the moment a message exists the
// OLD bar returns whole (title, copy conversation, new chat, menu). The page frame (52 dp band, 27.6 dp
// page radius) is IDENTICAL in both states, so the page neither moves nor changes shape when the first
// message is sent, nor on New chat.
//
// Every assertion here is a bounds/state check on the real app, in dp, at the owner's density.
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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class EmptyChatHeaderUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun boundsDp(tag: String): androidx.compose.ui.geometry.Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return androidx.compose.ui.geometry.Rect(
            px.left / density, px.top / density, px.right / density, px.bottom / density
        )
    }

    private fun nothing(tag: String) =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(0)

    /**
     * ROUND 2 ITEM 4: the reply-start bar (new-chat + three-dot pill and the title) appears when the
     * reply STARTS - the first streamed words - not when the user's message is stored. The offline demo
     * answers a word every 30 ms on a real timer, so wait (up to a few seconds) for the reply to start.
     */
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
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
    }

    /** Send the first message the way a person does: type it, then tap the send circle. */
    private fun sendFirstMessage() {
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
    }

    @Test
    fun u2u3AnEmptyChatHasOnlyTheCircleAndTheJoinedPill() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()

        // The owner's frame: the circle 44..163 px and the pill 784..1035 px on 1080, i.e. 16 dp inset
        // from each edge and 119 px (43.3 dp) tall.
        val circle = boundsDp("chat_top_circle")
        val pill = boundsDp("chat_top_pill")
        assertEquals("circle inset from the left edge dp (44 px)", 16f, circle.left, 1.5f)
        assertEquals("circle height dp (119 px)", 119f / 2.75f, circle.height, 1.5f)
        assertEquals("circle width dp (119 px)", 119f / 2.75f, circle.width, 1.5f)
        // The 16 dp inset is from the header band's own right edge (home_root is inset by the page
        // padding, so it is NOT the screen's edge - CI run 51009916515 proved that: the pill's right
        // edge sat 16 dp inside the screen, not inside home_root).
        val band = boundsDp("header_band")
        assertEquals(
            "pill ends 16 dp from the screen's right edge (1080 - 1035 = 45 px)",
            band.right - 16f, pill.right, 1.5f,
        )
        assertEquals("pill height is the circle's dp", circle.height, pill.height, 0.5f)

        // The two halves are 122 px each with a 6 px gap, so the pill is 250 px = 90.9 dp wide.
        val search = boundsDp("chat_top_search")
        val ghost = boundsDp("chat_top_ghost")
        assertEquals("search half dp (122 px)", 122f / 2.75f, search.width, 1.5f)
        assertEquals("ghost half dp (122 px)", 122f / 2.75f, ghost.width, 1.5f)
        assertEquals("the 6 px gap between the halves", 6f / 2.75f, ghost.left - search.right, 1f)

        // No title and none of the three old buttons while the chat is empty.
        nothing("screen_title")
        nothing("header_copy_chat")
        nothing("header_new_chat")
        nothing("header_chat_menu")
    }

    @Test
    fun u2u3TheOldBarReturnsWithTheFirstMessageAndThePageDoesNotMove() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()

        // THE PAGE FRAME BEFORE THE FIRST MESSAGE.
        val bandBefore = boundsDp("header_band")
        val panelBefore = boundsDp("shell_panel")
        val rootBefore = boundsDp("home_root")

        sendFirstMessage()
        waitForReplyStart()

        // ROUND 2 ITEM 4 (owner, 2026-12-23): once the reply starts the right pill becomes ONE joined
        // new-chat + three-dot pill, in the SAME place and size as the search+ghost pill; the title is
        // shown; the file button is NO LONGER in the bar (its copy action is in the three-dot menu).
        // Expected values replaced here, line by line: header_copy_chat displayed -> absent from the bar;
        // nothing(chat_top_circle) -> the left circle stays (count 1); nothing(chat_top_pill) -> the
        // joined pill stays (count 1); search and ghost are the halves that are gone.
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()
        compose.onNodeWithTag("header_chat_menu").assertIsDisplayed()
        compose.onNodeWithTag("screen_title").assertIsDisplayed()
        nothing("header_copy_chat")
        compose.onAllNodesWithTag("chat_top_circle", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("chat_top_pill", useUnmergedTree = true).assertCountEquals(1)
        nothing("chat_top_search")
        nothing("chat_top_ghost")

        // ... AND THE PAGE DID NOT MOVE OR CHANGE SHAPE. Same band, same page top, same radius (the
        // radius is a constant of the panel, so the panel's own bounds are the check that it is the same
        // surface), asserted to a third of a dp.
        val bandAfter = boundsDp("header_band")
        val panelAfter = boundsDp("shell_panel")
        val rootAfter = boundsDp("home_root")
        assertEquals("the band must not move when the first message lands (top)", bandBefore.top, bandAfter.top, 0.34f)
        assertEquals("the band must keep its height", bandBefore.height, bandAfter.height, 0.34f)
        assertEquals("the page must not move", rootBefore.top, rootAfter.top, 0.34f)
        assertEquals("the page must not move", rootBefore.bottom, rootAfter.bottom, 0.34f)
        assertEquals("the panel must not move", panelBefore.top, panelAfter.top, 0.34f)
    }

    @Test
    fun u2u3NewChatBringsBackTheEmptyBarAndKeepsThePageStill() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()

        val bandEmpty = boundsDp("header_band")
        val panelEmpty = boundsDp("shell_panel")

        sendFirstMessage()
        waitForReplyStart()
        compose.onNodeWithTag("header_new_chat").assertIsDisplayed()

        // New chat: a brand-new, empty conversation -> the new bar again.
        compose.onNodeWithTag("header_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("chat_top_circle", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("chat_top_pill").assertIsDisplayed()
        nothing("header_new_chat")
        nothing("screen_title")

        // And the page is exactly where it started.
        val bandAgain = boundsDp("header_band")
        val panelAgain = boundsDp("shell_panel")
        assertEquals("band top after New chat", bandEmpty.top, bandAgain.top, 0.34f)
        assertEquals("band height after New chat", bandEmpty.height, bandAgain.height, 0.34f)
        assertEquals("panel top after New chat", panelEmpty.top, panelAgain.top, 0.34f)
    }
}
