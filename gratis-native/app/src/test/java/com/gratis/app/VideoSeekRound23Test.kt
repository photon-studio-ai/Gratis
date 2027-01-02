// ROUND 23 ITEM 3.3 (owner, 2026-01-02): "Movement: update on EVERY display frame from the player
// position, interpolating between player updates. Now it steps every 100ms."
//
// The fix: the player position is still sampled every 100 ms, but the displayed position is computed
// on every display frame from the last sample plus the elapsed frame-clock time (playback speed),
// re-synced at each poll. This test drives the clock frame by frame with a position probe that only
// changes every 100 ms, and asserts the displayed position moves on every 16 ms frame — the old
// 100 ms-step code can only change on the poll frames.
package com.gratis.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.LocalPreviewVideoPosition
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewPositionMsKey
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoSeekRound23Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private var fakeBase = 0L

    private fun poster(): ImageBitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF00CC66.toInt())
        return bmp.asImageBitmap()
    }

    private fun videoItem() = PreviewAttachment(
        id = "v1", kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(2048) { 2 }, bitmap = poster(), durationMs = 25_000L,
        durationLabel = "0:25", typeLabel = "Video",
    )

    private fun render() {
        opened.value = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalPreviewVideoPrepared provides true,
                    // The "player": its position updates only every 100 ms (the owner's complaint).
                    LocalPreviewVideoPosition provides {
                        val t = (compose.mainClock.currentTime - fakeBase).coerceAtLeast(0L)
                        (t / 100L) * 100L
                    },
                ) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        if (opened.value) {
                            AttachmentPreviewOverlay(item = videoItem(), onDismiss = { opened.value = false })
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun advance(ms: Int) {
        var left = ms
        while (left > 0) {
            val d = minOf(16, left)
            compose.mainClock.advanceTimeBy(d.toLong())
            compose.waitForIdle()
            left -= d
        }
    }

    private fun displayedMs(): Long =
        compose.onNodeWithTag("preview_seek", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPositionMsKey]

    @Test
    fun theDisplayedPositionUpdatesOnEveryDisplayFrameInterpolatingBetweenPlayerUpdates() {
        compose.mainClock.autoAdvance = false
        render()
        advance(600)
        fakeBase = compose.mainClock.currentTime
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(32)

        val samples = mutableListOf<Long>()
        repeat(18) {
            advance(16)
            samples += displayedMs()
        }
        val deltas = samples.zipWithNext { a, b -> b - a }
        println("SEEK23 frame deltas (ms per 16 ms frame): $deltas samples=$samples")
        val movingFrames = deltas.count { it in 8..24 }
        assertTrue(
            "the displayed position must update on EVERY display frame (~16 ms), not every 100 ms " +
                "(deltas $deltas)",
            movingFrames >= 15,
        )
        // It follows the playback clock even though the probe only changes every 100 ms (interpolation).
        val expected = compose.mainClock.currentTime - fakeBase
        assertTrue(
            "the displayed position tracks the playback clock (displayed ${samples.last()}, clock $expected)",
            abs(samples.last() - expected) < 120,
        )
        compose.mainClock.autoAdvance = true
    }
}
