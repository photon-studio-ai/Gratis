// ROUND 9 ITEM 2 (owner, 2026-12-25): NO TYPED TEXT OVER "Sending...".
//
// Old bug: the send click cleared `text` but not `fieldValue`, so the composer switched to the
// "Sending..." placeholder in one frame while BasicTextField still DREW the old "Hi" (until
// LaunchedEffect(text) copied the empty text into fieldValue a frame later).
//
// This renders the real VoiceComposer with a held compose clock. "Hi" is typed, send is invoked through
// its semantics click, and the very first frame of the sending state is read: the placeholder must be
// "Sending..." and the field's own EditableText must already be empty; that must stay true on the next
// frames, and the sent text must still be exactly "Hi".
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class SendOverlapRound9Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val streaming = mutableStateOf(false)
    private var sentText: String? = null

    private fun setComposer() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF191919))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = { text ->
                            sentText = text
                            streaming.value = true
                        },
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        streaming = streaming.value,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun fieldText(): String =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text ?: ""

    private fun count(tag: String): Int =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    /** The placeholder's text, or null when no placeholder node exists (the field is not empty). */
    private fun placeholderTextOrNull(): String? {
        val nodes = compose.onAllNodesWithTag("composer_placeholder", useUnmergedTree = true)
            .fetchSemanticsNodes()
        if (nodes.isEmpty()) return null
        return nodes.first().config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
    }

    @Test
    fun theTypedTextIsGoneWhenSendingAppearsAndTheTwoNeverOverlap() {
        setComposer()

        compose.onNodeWithTag("chat_composer").performTextInput("Hi")
        compose.waitForIdle()
        assertEquals("the typed text must be in the field before sending", "Hi", fieldText())
        assertEquals("the send arrow must exist for typed text", 1, count("send_message"))

        // Hold the clock and invoke the real send click. The state change may take one or two frames to
        // compose; what must NEVER happen is a frame that draws "Sending..." while the field still holds
        // the typed words (the old bug, where fieldValue lagged `text` by a LaunchedEffect frame).
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("send_message", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)

        var firstSendingFrame = -1
        val maxFrames = 8
        var frame = 0
        while (frame < maxFrames) {
            frame++
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()

            assertTrue("frame $frame: the chat must be in its sending state", streaming.value)
            assertEquals("frame $frame: the send must still carry exactly what was typed", "Hi", sentText)

            val placeholder = placeholderTextOrNull()
            val field = fieldText()
            if (placeholder == "Sending...") {
                if (firstSendingFrame < 0) firstSendingFrame = frame
                assertEquals(
                    "frame $frame: when Sending... is drawn the typed text must already be gone",
                    "",
                    field
                )
            }
            // The invariant that fails on the old code: typed text + "Sending..." may never coexist.
            assertTrue(
                "frame $frame: the typed text and Sending... must never be drawn together " +
                    "(field='$field', placeholder='$placeholder')",
                !(placeholder == "Sending..." && field.isNotEmpty())
            )
            if (firstSendingFrame > 0 && frame >= firstSendingFrame + 4) break
        }
        assertTrue(
            "the composer must show Sending... after the send (waited $frame frames)",
            firstSendingFrame in 1..maxFrames
        )

        // After the sending placeholder is up it stays up with an empty field - no crossfade to or from
        // the typed words.
        repeat(3) { extra ->
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            assertEquals("post-sending frame ${extra + 1}: placeholder", "Sending...", placeholderTextOrNull())
            assertEquals("post-sending frame ${extra + 1}: field must stay empty", "", fieldText())
        }

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("after the frames the field is still empty", "", fieldText())
        assertEquals("after the frames the placeholder is still Sending...", "Sending...", placeholderTextOrNull())
    }
}
