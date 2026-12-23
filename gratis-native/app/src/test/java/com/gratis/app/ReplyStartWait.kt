package com.gratis.app

import android.content.Context
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.fail
import org.robolectric.Shadows.shadowOf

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
        // The offline demo's words arrive as Handler posts on the main looper from a background timer
        // thread (OfflineStream -> defaultSchedule). Robolectric's main looper is paused: its queue is
        // drained here explicitly, every round, so the words really land before the tree is read - this
        // is what the three legacy-graphics test classes were missing (the reply stayed at zero words,
        // the header stayed in search+ghost, CI 51341072522).
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val swapped = rule.onAllNodesWithTag("header_new_chat", useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (swapped) break
        Thread.sleep(60)
    }
    rule.mainClock.advanceTimeBy(900)
    shadowOf(Looper.getMainLooper()).idle()
    rule.waitForIdle()
    val nodes = rule.onAllNodesWithTag("header_new_chat", useUnmergedTree = true).fetchSemanticsNodes()
    if (nodes.size != 1) {
        // Diagnostics: what the stored conversation looks like, and what the UI is showing instead.
        val context = rule.activity.applicationContext
        val prefs = context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE)
        val stored = prefs.all.entries.joinToString(" | ") { "${it.key}=${it.value}" }.take(1400)
        val placeholder = runCatching {
            rule.onAllNodesWithTag("composer_placeholder", useUnmergedTree = true).fetchSemanticsNodes()
                .firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "none"
        }.getOrElse { "err ${it.message}" }
        val userText = runCatching {
            rule.onAllNodesWithTag("message_user_text", useUnmergedTree = true).fetchSemanticsNodes()
                .joinToString("; ") { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "" }
        }.getOrElse { "err ${it.message}" }
        fail(
            "the reply-start header (new-chat + three dots) never appeared: header_new_chat nodes = ${nodes.size}; " +
                "screen_title nodes = " +
                rule.onAllNodesWithTag("screen_title", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; chat_top_search nodes = " +
                rule.onAllNodesWithTag("chat_top_search", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; stop_stream nodes = " +
                rule.onAllNodesWithTag("stop_stream", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; message_user nodes = " +
                rule.onAllNodesWithTag("message_user", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; message_assistant nodes = " +
                rule.onAllNodesWithTag("message_assistant", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; chat_bottom_dock nodes = " +
                rule.onAllNodesWithTag("chat_bottom_dock", useUnmergedTree = true).fetchSemanticsNodes().size +
                "; composer placeholder = [$placeholder]; user text = [$userText]; stored chats = [$stored]"
        )
    }
}
