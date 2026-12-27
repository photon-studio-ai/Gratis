// ROUND 14 (owner, 2026-12-28): THE VIDEO-PREVIEW DIAGNOSTICS — GUARD RAILS.
//
// Round 13 did not stop the owner's video preview from flashing black and closing itself, so this round
// ships proof instead of another guess (VideoPreviewDiag.kt, PreviewDiagBox.kt, AttachmentPreview.kt):
//   * the sheet composes its header and X FIRST and only mounts the AndroidView player after the 200 ms
//     open slide plus one frame; the diag log proves the order (HEADER_FIRST before PLAYER_MOUNT);
//   * a video preview can be closed ONLY by the X or by Back: a plain state reset of the host is refused,
//     logged as BLOCKED_CLOSE, and the preview stays open;
//   * an uncaught exception is persisted to filesDir/diag/video_preview_crash.txt by the handler installed
//     in VideoPreviewDiag.install and shown on the NEXT launch (crashShown, exceptionLine, crashBlock);
//   * the on-screen diag box's Copy button copies what closed the preview, the crash and the build.
//
// The tests are JVM Robolectric tests, so no decoder exists; the player mount only has to LOG, and the
// AndroidView itself is never drawn (the round-13 tests already proved Robolectric tolerates VideoView).
package com.gratis.app

import android.content.Context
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewDiagBox
import com.gratis.app.ui.VideoPreviewDiag
import com.gratis.app.ui.VideoPreviewKeepAlive
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoPreviewRound14DiagTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var opened by mutableStateOf(true)
    private var dismissed = 0

    /** Same composer-style video fixture as round 13: a file URI with no bytes and no decoder behind it. */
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

    /**
     * Every test starts with an empty diag directory on disk AND an empty in-memory diag object, so a
     * crash file or event log from an earlier test can never leak into this one (Robolectric may reuse
     * filesDir between tests).
     */
    @Before
    fun cleanDiagBeforeEachTest() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.filesDir, "diag").deleteRecursively()
        VideoPreviewDiag.resetForTest()
    }

    @After
    fun cleanDiagAfterEachTest() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.filesDir, "diag").deleteRecursively()
        VideoPreviewDiag.resetForTest()
    }

    /** Advance REAL frames of the test clock, exactly as the phone would run them. */
    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun shows(text: String): Boolean =
        compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()

    private fun logLines(): List<String> = VideoPreviewDiag.lines.toList()

    /** A real exception with a real stack (this helper, the test, JUnit frames: five or more frames). */
    private fun crashWithRealStack(): IllegalStateException = IllegalStateException("preview boom")

    // ---- 1. THE HEADER IS FIRST, THE PLAYER AFTERWARDS ---------------------------------------------

    @Test
    fun theHeaderIsShownFirstAndThePlayerIsCreatedOnlyAfterwards() {
        compose.mainClock.autoAdvance = false
        val fixture = videoFixture()
        // The real host state setter calls previewOpened() when the sheet opens; do the same so the diag
        // fields are the ones the phone would have (playerLine = "player: not created yet").
        VideoPreviewDiag.previewOpened(fixture)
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

        // Two frames after opening: the sheet, the header and the X are already on screen; the player
        // (the AndroidView) must NOT have been created yet.
        advance(64)
        assertTrue("the video header must be on screen first", exists("preview_video_header"))
        assertTrue("the X must be on screen with the header", exists("preview_close"))
        val early = logLines()
        assertTrue(
            "the diag log must already record HEADER_FIRST: $early",
            early.any { it.contains("HEADER_FIRST") },
        )
        assertEquals(
            "the player must not be created before the 200 ms open slide has finished",
            "player: not created yet",
            VideoPreviewDiag.playerLine,
        )
        assertTrue(
            "no PLAYER_MOUNT may be logged while the header is still sliding in: $early",
            early.none { it.contains("PLAYER_MOUNT") },
        )

        // After the 200 ms open slide plus one frame the player is created, and the log proves the order.
        advance(400)
        val later = logLines()
        val headerIndex = later.indexOfFirst { it.contains("HEADER_FIRST") }
        val mountIndex = later.indexOfFirst { it.contains("PLAYER_MOUNT") }
        assertTrue("HEADER_FIRST must be logged: $later", headerIndex >= 0)
        assertTrue("PLAYER_MOUNT must be logged after the open slide: $later", mountIndex >= 0)
        assertTrue(
            "the player must be created AFTER the header was first on screen " +
                "(HEADER_FIRST at $headerIndex, PLAYER_MOUNT at $mountIndex): $later",
            mountIndex > headerIndex,
        )
        assertEquals("the preview must never dismiss itself while the player mounts", 0, dismissed)
        compose.mainClock.autoAdvance = true
    }

    // ---- 2. ONLY X OR BACK CLOSES A VIDEO PREVIEW --------------------------------------------------

    @Test
    fun aVideoPreviewCannotBeClosedByAStateResetOnlyByXOrBack() {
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

        // Open the video preview through the ONE host state, as the app does.
        compose.runOnUiThread { host.item = fixture }
        compose.waitForIdle()
        advance(400)
        assertTrue("the video sheet must be open", exists("preview_video_page"))
        assertEquals("the diag state must be OPEN", "state: OPEN", VideoPreviewDiag.stateLine)

        // A plain state reset (the old self-closing bug) must be REFUSED while a video preview is open.
        compose.runOnIdle { host.item = null }
        compose.waitForIdle()
        advance(200)
        assertTrue("a state reset must NOT close the video preview", exists("preview_video_page"))
        assertNotNull("the host must still hold the video preview", host.item)
        assertTrue(
            "the refused close must name STATE_RESET: ${VideoPreviewDiag.closeLine}",
            VideoPreviewDiag.closeLine.contains("STATE_RESET"),
        )
        assertTrue(
            "the diag log must record BLOCKED_CLOSE: ${logLines()}",
            logLines().any { it.contains("BLOCKED_CLOSE") },
        )

        // The X is the owner's way out: it closes and logs reason=X.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        advance(400)
        assertNull("the X must clear the host item", host.item)
        assertTrue("the sheet must be gone after the X", !exists("preview_video_page"))
        assertTrue(
            "the X close must be logged as CLOSE_DONE reason=X: ${logLines()}",
            logLines().any { it.contains("CLOSE_DONE") && it.contains("reason=X") },
        )

        // Re-open, then Back: the other allowed way out, logged as reason=BACK.
        compose.runOnUiThread { host.item = fixture }
        compose.waitForIdle()
        advance(400)
        assertTrue("the video sheet must re-open", exists("preview_video_page"))
        assertEquals("the diag state must be OPEN again", "state: OPEN", VideoPreviewDiag.stateLine)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        advance(400)
        assertNull("Back must clear the host item", host.item)
        assertTrue("the sheet must be gone after Back", !exists("preview_video_page"))
        assertTrue(
            "the Back close must be logged as CLOSE_DONE reason=BACK: ${logLines()}",
            logLines().any { it.contains("CLOSE_DONE") && it.contains("reason=BACK") },
        )
        compose.mainClock.autoAdvance = true
    }

    // ---- 3. AN UNCAUGHT CRASH IS PERSISTED AND SHOWN ON THE NEXT LAUNCH -----------------------------

    @Test
    fun anUncaughtCrashIsPersistedAndShownOnTheNextLaunch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        File(context.filesDir, "diag").deleteRecursively()
        VideoPreviewDiag.resetForTest()

        val crashFile = File(context.filesDir, "diag/video_preview_crash.txt")
        val originalHandler = Thread.getDefaultUncaughtExceptionHandler()
        val noOpHandler = Thread.UncaughtExceptionHandler { _, _ -> }
        try {
            // SAFEGUARD: the production handler calls the handler that was default when it was installed.
            // Install it over a no-op so that chained call can never reach the real JVM handler and kill
            // this test; nothing is ever thrown on a real thread (the dummy thread is passed explicitly).
            Thread.setDefaultUncaughtExceptionHandler(noOpHandler)

            VideoPreviewDiag.install(context, installHandler = true)
            VideoPreviewDiag.previewOpened(videoFixture())

            val installed = requireNotNull(Thread.getDefaultUncaughtExceptionHandler()) {
                "install(installHandler = true) must install a default uncaught exception handler"
            }
            // Keep the default a no-op while the installed handler runs; the previous handler it chained
            // is the same no-op, so the real handler is never invoked.
            Thread.setDefaultUncaughtExceptionHandler(noOpHandler)
            installed.uncaughtException(Thread("test-crash"), crashWithRealStack())

            assertTrue("the crash file must be written", crashFile.exists() && crashFile.length() > 0L)

            // ---- the next launch: reset the in-memory state, install again (no new handler) ----
            VideoPreviewDiag.resetForTest()
            VideoPreviewDiag.install(context, installHandler = false)

            assertTrue(
                "the next launch must show the persisted crash (crashShown=${VideoPreviewDiag.crashShown})",
                VideoPreviewDiag.crashShown,
            )
            assertTrue(
                "exceptionLine must name the crash: ${VideoPreviewDiag.exceptionLine}",
                VideoPreviewDiag.exceptionLine.startsWith(
                    "exc: java.lang.IllegalStateException: preview boom"
                ),
            )
            assertEquals(
                "the crash must be the stated close reason",
                "closed: CRASH",
                VideoPreviewDiag.closeLine,
            )
            val stackLines = VideoPreviewDiag.crashBlock.lines().filter { it.startsWith("  at ") }
            assertTrue(
                "crashBlock must keep at least 5 stack lines, was ${stackLines.size}",
                stackLines.size >= 5,
            )
            assertTrue(
                "crashBlock must name the build: ${VideoPreviewDiag.crashBlock}",
                VideoPreviewDiag.crashBlock.contains("build:"),
            )
            assertTrue(
                "crashBlock must name the uri: ${VideoPreviewDiag.crashBlock}",
                VideoPreviewDiag.crashBlock.contains("uri:"),
            )
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(originalHandler)
        }
    }

    // ---- 4. THE COPY BUTTON COPIES WHAT CLOSED IT, THE CRASH AND THE BUILD --------------------------

    @Test
    fun theCopyButtonCopiesWhatClosedThePreviewTheCrashAndTheBuild() {
        VideoPreviewDiag.resetForTest()
        val fixture = videoFixture()
        VideoPreviewDiag.buildCommit = "abc1234"
        VideoPreviewDiag.previewOpened(fixture)
        VideoPreviewDiag.closeRequested("X")
        VideoPreviewDiag.previewClosed("X")
        VideoPreviewDiag.closeLine = "closed: CRASH"
        VideoPreviewDiag.exceptionLine = "exc: java.lang.RuntimeException: boom"

        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    PreviewDiagBox(Modifier)
                }
            }
        }
        compose.waitForIdle()

        assertTrue("the state line must be on screen", shows("state: CLOSED"))
        assertTrue("the close line must be on screen", shows("closed: CRASH"))
        assertTrue("the exception line must be on screen", shows("exc: java.lang.RuntimeException: boom"))
        assertTrue("the uri line must be on screen", shows("uri: file"))

        compose.onNodeWithTag("preview_diag_copy", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        // Compose's LocalClipboardManager in this composition uses the ACTIVITY context's ClipboardManager;
        // read it from the activity first (Robolectric shadows the clip per service instance) and fall
        // back to the application context just in case.
        val activityCm: android.content.ClipboardManager? =
            compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        val appCm: android.content.ClipboardManager? =
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(android.content.ClipboardManager::class.java)
        val copied = (activityCm?.primaryClip ?: appCm?.primaryClip)?.getItemAt(0)?.text?.toString().orEmpty()

        assertTrue("the copied text must name the build: $copied", copied.contains("build: abc1234"))
        assertTrue("the copied text must name what closed the preview: $copied", copied.contains("closed: CRASH"))
        assertTrue(
            "the copied text must carry the exception: $copied",
            copied.contains("exc: java.lang.RuntimeException: boom"),
        )
        assertTrue("the copied text must name the uri type: $copied", copied.contains("uri: file"))
        assertTrue("the copied text must carry the last events: $copied", copied.contains("CLOSE_DONE"))
    }

    // ---- 5. THE PREVIEW SURVIVES AN IN-PROCESS ACTIVITY RECREATE ------------------------------------

    @Test
    fun thePreviewSurvivesAnInProcessActivityRecreate() {
        VideoPreviewDiag.resetForTest()
        val fixture = videoFixture()

        // The old activity's host opened the video: the keep-alive copy exists.
        val host1 = ImagePreviewHostState()
        host1.item = fixture
        assertNotNull("opening a video must keep it alive for the next host", VideoPreviewKeepAlive.item)

        // Activity recreated in-process: a new host restores the same preview.
        val host2 = ImagePreviewHostState()
        host2.restoreFromKeepAlive()
        assertNotNull("the new host must restore the preview", host2.item)
        assertNull("no close reason may be pending on the restored preview", host2.pendingCloseReason)
        assertFalse(
            "a restored preview must not clear on a dismiss with no X/BACK request",
            host2.clearOnDismiss(),
        )
        assertNotNull("the refused clear must keep the preview", host2.item)

        // Only the X (or Back) clears it, here through the same requestClose/clearOnDismiss pair.
        host2.requestClose("X")
        assertTrue("the X request must let the preview clear", host2.clearOnDismiss())
        assertNull("the X must clear the preview", host2.item)
        assertNull("the X must clear the keep-alive copy", VideoPreviewKeepAlive.item)
    }
}
