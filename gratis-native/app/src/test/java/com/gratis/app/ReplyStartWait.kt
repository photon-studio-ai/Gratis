package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.fail

/**
 * ROUND 2 ITEM 4 (owner, 2026-12-23): wait until the app has reached the REPLY-START header.
 *
 * This is a UI wait, deliberately: the offline demo answers a word every 30 ms on a real timer, and
 * the header swaps from search+ghost to new-chat+three-dots only when the first reply words exist.
 * Polling the COMPOSE TREE for the new-chat button is the direct question ("has the header swapped?"),
 * it does not depend on a second repository instance or on what is left in shared preferences from an
 * earlier test (both of which made the earlier repository-based wait exit early or never), and it is
 * the same kind of wait that SendingComposerUiTest already uses for the stop circle.
 *
 * After the swap the compose clock is advanced 900 ms and the tree is allowed to settle, so the
 * ~150 ms + ~150 ms pill swap and the 300 ms + 200 ms title reveal are finished before the caller
 * measures anything.
 */
internal fun waitForMessageHeader(rule: AndroidComposeTestRule<*, ComponentActivity>) {
    val deadline = System.currentTimeMillis() + 12000
    while (System.currentTimeMillis() < deadline) {
        rule.waitForIdle()
        val swapped = rule.onAllNodesWithTag("header_new_chat", useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (swapped) break
        Thread.sleep(60)
    }
    rule.mainClock.advanceTimeBy(900)
    rule.waitForIdle()
    val nodes = rule.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).fetchSemanticsNodes()
    if (nodes.size != 1) {
        fail(
            "the reply-start header (new-chat + three dots) never appeared: header_new_chat nodes = ${nodes.size}; " +
                "screen_title nodes = " +
                rule.onAllNodesWithTag("screen_title", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; chat_top_search nodes = " +
                rule.onAllNodesWithTag("chat_top_search", useUnmergedTree = true).fetchSemanticsNodes().size
        )
    }
}
