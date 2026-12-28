// ROUND 15 (owner, 2026-12-28): THE KEPT VIDEO-PREVIEW BEHAVIOUR, AFTER THE DIAGNOSTIC BUILD PARTS WERE
// REMOVED. The round-14 diagnostic box, log file, crash record and bundled test clip are gone; what stays
// and is guarded here:
//   * the sheet composes its header and X FIRST and creates the video player only after the 200 ms open
//     slide (published on the sheet as PreviewPlayerMountedKey, false then true);
//   * a video preview can be closed ONLY by the X or by Back: a plain state reset of the host is refused;
//   * an in-process activity recreate restores the preview from VideoPreviewKeepAlive;
//   * the sheet reports when it has opened and when a close starts (ChatScreen holds the chat still for
//     the slides — round 15 item 2).
package com.gratis.app

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewPlayerMountedKey
import com.gratis.app.ui.VideoPreviewKeepAlive
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class VideoPreviewRound15Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var opened by mutableStateOf(true)
    private var dismissed = 0
    private var sheetOpened = 0
    private var closeStarts = 0

    private fun videoFixture() = PreviewAttachment(
        id = "composer-video",
        kind = ComposerAttachmentKind.VIDEO,
        name = "clip.mp4",
        mimeType = "video/mp4",
        durationMs = 10_000L,
        durationLabel = "0:10",
        typeLabel = "Video",
        uri = Uri.fromFile(File("/nonexistent/clip.mp4")),
    )

    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun playerMounted(): Boolean =
        compose.onNodeWithTag("preview_video_page", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPlayerMountedKey]

    // ---- 1. HEADER AND X FIRST, THE PLAYER AFTERWARDS -------------------------------------------------

    @Test
    fun theHeaderAndXAreOnScreenBeforeTheVideoPlayerIsCreated() {
        compose.mainClock.autoAdvance = false
        val fixture = videoFixture()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened) {
                        AttachmentPreviewOverlay(
                            item = fixture,
                            onDismiss = {
                                opened = false
                                dismissed++
                            },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        advance(64)
        assertTrue("the video header must be on screen first", exists("preview_video_header"))
        assertTrue("the X must be on screen with the header", exists("preview_close"))
        assertFalse("the player must NOT be created before the 200 ms open slide has finished", playerMounted())
        assertEquals("nothing may dismiss the preview", 0, dismissed)

        advance(400)
        assertTrue("the player must be created after the open slide", playerMounted())
        assertTrue("the header must still be there", exists("preview_video_header"))
        assertEquals("the preview must never dismiss itself while the player mounts", 0, dismissed)
        compose.mainClock.autoAdvance = true
    }

    // ---- 2. ONLY X OR BACK CLOSES A VIDEO PREVIEW -----------------------------------------------------

    @Test
    fun aVideoPreviewCannotBeClosedByAStateResetOnlyByXOrBack() {
        compose.mainClock.autoAdvance = false
        val fixture = videoFixture()
        val host = ImagePreviewHostState()
        host.onDismiss = { dismissed++ }
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    ImagePreviewHostOverlay(host)
                }
            }
        }
        compose.waitForIdle()

        compose.runOnUiThread { host.item = fixture }
        compose.waitForIdle()
        advance(400)
        assertTrue("the video sheet must be open", exists("preview_video_page"))

        // A plain state reset must be REFUSED while a video preview is open.
        compose.runOnIdle { host.item = null }
        compose.waitForIdle()
        advance(200)
        assertTrue("a state reset must NOT close the video preview", exists("preview_video_page"))
        assertNotNull("the host must still hold the video preview", host.item)

        // X closes it.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        advance(400)
        assertNull("the X must clear the host item", host.item)
        assertTrue("the sheet must be gone after the X", !exists("preview_video_page"))

        // Re-open, then Back closes it.
        compose.runOnUiThread { host.item = fixture }
        compose.waitForIdle()
        advance(400)
        assertTrue("the video sheet must re-open", exists("preview_video_page"))
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        advance(400)
        assertNull("Back must clear the host item", host.item)
        assertTrue("the sheet must be gone after Back", !exists("preview_video_page"))
        assertEquals("the overlay must be dismissed once for the X and once for Back", 2, dismissed)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aBackWhileTheSheetIsStillSlidingInIsConsumed() {
        compose.mainClock.autoAdvance = false
        val fixture = videoFixture()
        val host = ImagePreviewHostState()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    ImagePreviewHostOverlay(host)
                }
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread { host.item = fixture }
        compose.waitForIdle()
        advance(32)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        advance(200)
        assertNotNull("a Back in the first frames must not close the preview", host.item)
        assertTrue("the preview must still be on screen", exists("preview_video_page"))
        assertFalse("the activity must not be finishing", compose.activity.isFinishing)
        compose.mainClock.autoAdvance = true
    }

    // ---- 3. THE PREVIEW SURVIVES AN IN-PROCESS ACTIVITY RECREATE --------------------------------------

    @Test
    fun thePreviewSurvivesAnInProcessActivityRecreate() {
        val fixture = videoFixture()
        val host1 = ImagePreviewHostState()
        host1.item = fixture
        assertNotNull("opening a video must keep it alive for the next host", VideoPreviewKeepAlive.item)

        val host2 = ImagePreviewHostState()
        host2.restoreFromKeepAlive()
        assertNotNull("the new host must restore the preview", host2.item)
        assertNull("no close reason may be pending on the restored preview", host2.pendingCloseReason)
        assertFalse("a restored preview must not clear on a dismiss with no X/BACK request", host2.clearOnDismiss())
        assertNotNull("the refused clear must keep the preview", host2.item)

        host2.requestClose("X")
        assertTrue("the X request must let the preview clear", host2.clearOnDismiss())
        assertNull("the X must clear the preview", host2.item)
        assertNull("the X must clear the keep-alive copy", VideoPreviewKeepAlive.item)
    }

    // ---- 4. THE SHEET TELLS CHATSCREEN WHEN IT HAS OPENED AND WHEN A CLOSE STARTS ----------------------

    @Test
    fun theSheetReportsItsOpenAndCloseStartSoTheChatCanBeHeldStill() {
        compose.mainClock.autoAdvance = false
        val fixture = videoFixture()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened) {
                        AttachmentPreviewOverlay(
                            item = fixture,
                            onDismiss = {
                                opened = false
                                dismissed++
                            },
                            onOpened = { sheetOpened++ },
                            onCloseStart = { closeStarts++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        // Mid-slide: the sheet has not landed yet, so ChatScreen is still holding the chat.
        advance(64)
        assertEquals("the sheet must not report 'opened' while it is still sliding in", 0, sheetOpened)
        assertEquals("no close may have started", 0, closeStarts)

        // Landed: the sheet reports it once.
        advance(400)
        assertEquals("the sheet must report 'opened' exactly once after the slide", 1, sheetOpened)
        assertEquals("no close may have started yet", 0, closeStarts)

        // X starts the close BEFORE the slide-down finishes (so the chat is held for the whole slide).
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(64)
        assertEquals("the close must be reported as soon as it starts", 1, closeStarts)
        assertEquals("the sheet must still be sliding down (not dismissed yet)", 0, dismissed)
        advance(400)
        assertEquals("the preview is dismissed once the slide-down ends", 1, dismissed)
        compose.mainClock.autoAdvance = true
    }
}
