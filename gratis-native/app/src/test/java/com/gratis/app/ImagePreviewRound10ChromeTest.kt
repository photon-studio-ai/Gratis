// ROUND 10 ITEM 3 (owner, 2026-12-25): ONE TAP HIDES / SHOWS THE PREVIEW CHROME.
//
// One tap anywhere on the preview hides the name, pencil, X, both shadings and "Coming soon"; the next
// tap shows them again; 200 ms fade each way. The image itself does NOT move or resize. Hidden buttons
// take no taps (the chrome layer is removed; during the hide fade the buttons are disabled). The Android
// status bar is hidden/shown from the same state (proven in ImagePreviewRound10MainActivityTest), and
// Back while hidden restores it.
//
// A 1080x2400 band image (cyan top 0..199, blue 200..2199, green 2200..2399) lets the shadings and the
// image position be read from real pixels: shown = shaded cyan/green top/bottom; hidden = unshaded.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewChromeAlphaKey
import com.gratis.app.ui.PreviewChromeHiddenKey
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var chromeRound10Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound10ChromeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dismissed = mutableStateOf(false)
    private var hiddenCallback: Boolean? = null

    private fun bandImage(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(1080 * 2400)
        for (y in 0 until 2400) {
            val colour = when {
                y < 200 -> 0xFF00FFFF.toInt()
                y < 2200 -> 0xFF0000FF.toInt()
                else -> 0xFF00FF00.toInt()
            }
            for (x in 0 until 1080) pixels[y * 1080 + x] = colour
        }
        bmp.setPixels(pixels, 0, 1080, 0, 0, 1080, 2400)
        return bmp
    }

    private fun render() {
        hiddenCallback = false
        val item = PreviewAttachment(
            id = "bands",
            kind = ComposerAttachmentKind.IMAGE,
            name = "bands.png",
            mimeType = "image/png",
            bitmap = bandImage().asImageBitmap(),
            bytes = ByteArray(32) { 1 },
        )
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (!dismissed.value) {
                        AttachmentPreviewOverlay(
                            item = item,
                            onDismiss = { dismissed.value = true },
                            onChromeHiddenChange = { hiddenCallback = it },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun chromeHidden(): Boolean =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewChromeHiddenKey]

    private fun chromeAlpha(): Float =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewChromeAlphaKey]

    private fun step() {
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
    }

    private fun tap(x: Float, y: Float) {
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .performTouchInput { click(Offset(x, y)) }
        compose.waitForIdle()
    }

    private fun capture(label: String): Bitmap {
        val file = File(compose.activity.cacheDir, "r10-chrome-$label-${chromeRound10Shot++}.png")
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture $label was not written" }
    }

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    private fun assertImageUnmoved(before: androidx.compose.ui.geometry.Rect, label: String) {
        val after = bounds("preview_image")
        near("$label: image left", before.left, after.left, 0.6f)
        near("$label: image top", before.top, after.top, 0.6f)
        near("$label: image width", before.width, after.width, 0.6f)
        near("$label: image height", before.height, after.height, 0.6f)
    }

    @Test
    fun oneTapHidesTheChromeAndTheNextTapShowsItAgainOver200Ms() {
        compose.mainClock.autoAdvance = false
        render()
        // Finish the 100 ms preview open fade: everything is shown on open.
        repeat(16) { step() }
        assertTrue("the preview must open with its chrome shown", !chromeHidden() && exists("preview_header"))
        near("the chrome opens fully shown", 1f, chromeAlpha(), 0.01f)
        assertEquals("the chrome-hidden callback starts false (shown)", false, hiddenCallback)
        assertTrue("the name must be shown on open", exists("preview_name"))
        assertTrue("the pencil must be shown on open", exists("preview_edit"))
        assertTrue("the X must be shown on open", exists("preview_close"))

        val imageBefore = bounds("preview_image")
        near("image fills the window (left)", 0f, imageBefore.left, 1f)
        near("image fills the window (top)", 0f, imageBefore.top, 1f)
        near("image width", 1080f, imageBefore.width, 1f)
        near("image height", 2400f, imageBefore.height, 1f)

        // Shown: top cyan is shaded 70 % (0,77,77) and bottom green 58 % (0,107,0); middle blue is unchanged.
        val shown = capture("shown")
        val topShown = shown.getPixel(30, 60)
        assertTrue(
            "shown: the top cyan must be shaded (~77), was (${r(topShown)},${g(topShown)},${b(topShown)})",
            r(topShown) <= 40 && g(topShown) in 50..115 && b(topShown) in 50..115 && abs(g(topShown) - b(topShown)) <= 12
        )
        val bottomShown = shown.getPixel(30, 2380)
        assertTrue(
            "shown: the bottom green must be shaded (~107), was (${r(bottomShown)},${g(bottomShown)},${b(bottomShown)})",
            g(bottomShown) in 80..155 && g(bottomShown) >= r(bottomShown) + 50
        )
        val midShown = shown.getPixel(30, 1200)
        assertTrue("shown: the middle blue must be unshaded (was ${b(midShown)})", b(midShown) >= 240 && r(midShown) <= 10 && g(midShown) <= 10)

        // ---- ONE TAP ANYWHERE HIDES: collect the 200 ms fade frame by frame -----------------------
        tap(540f, 1200f)
        val hideAlphas = mutableListOf<Float>()
        var hiddenAt = -1
        var frame = 0
        while (frame < 100) {
            frame++
            step()
            if (chromeHidden()) {
                if (hiddenAt < 0) hiddenAt = frame
                val a = chromeAlpha()
                hideAlphas += a
                if (a <= 0.001f) break
            }
        }
        assertTrue("one tap must hide the chrome (waited $frame frames)", hiddenAt > 0)
        assertEquals("hiding must be reported to the host (status bar)", true, hiddenCallback)
        assertTrue("the hide fade must reach 0 (last alpha ${hideAlphas.lastOrNull()})", hideAlphas.isNotEmpty() && hideAlphas.last() <= 0.002f)
        val drop = hideAlphas.indexOfFirst { it < 0.999f }
        assertTrue("the hide fade must pass through intermediate frames (alphas=$hideAlphas)", drop >= 0)
        if (drop + 6 < hideAlphas.size) {
            assertTrue(
                "96 ms into the 200 ms hide fade the alpha must be about 0.5 (was ${hideAlphas[drop + 6]})",
                hideAlphas[drop + 6] in 0.20f..0.80f
            )
        }
        val hideFrames = hideAlphas.size - 1 - drop
        assertTrue("the hidden fade must take about 200 ms at 16 ms frames (got $hideFrames)", hideFrames in 6..20)

        // Fully hidden: the header, name, pencil and X are gone from the tree; the shadings are gone; the
        // image has not moved or resized.
        repeat(4) { step() }
        assertTrue("hidden: the header must be gone", !exists("preview_header"))
        assertTrue("hidden: the name must be gone", !exists("preview_name"))
        assertTrue("hidden: the pencil must be gone", !exists("preview_edit"))
        assertTrue("hidden: the X must be gone", !exists("preview_close"))
        assertTrue("hidden: the preview itself stays", exists("preview_overlay"))
        assertImageUnmoved(imageBefore, "after hiding")
        val hiddenShot = capture("hidden")
        val topHidden = hiddenShot.getPixel(30, 60)
        assertTrue(
            "hidden: the top cyan must be UNSHADED (0,255,255), was (${r(topHidden)},${g(topHidden)},${b(topHidden)})",
            r(topHidden) <= 30 && g(topHidden) >= 200 && b(topHidden) >= 200
        )
        val bottomHidden = hiddenShot.getPixel(30, 2380)
        assertTrue(
            "hidden: the bottom green must be UNSHADED (0,255,0), was (${r(bottomHidden)},${g(bottomHidden)},${b(bottomHidden)})",
            g(bottomHidden) >= 200 && r(bottomHidden) <= 30 && b(bottomHidden) <= 30
        )
        val midHidden = hiddenShot.getPixel(30, 1200)
        assertEquals("hidden: the middle blue is the same image pixel", b(midShown), b(midHidden))

        // ---- HIDDEN BUTTONS TAKE NO TAPS: tapping where the X was SHOWS the chrome, it does not close.
        tap(976f, 165f)
        val showAlphas = mutableListOf<Float>()
        var shownAt = -1
        frame = 0
        while (frame < 100) {
            frame++
            step()
            if (!chromeHidden()) {
                if (shownAt < 0) shownAt = frame
                val a = chromeAlpha()
                showAlphas += a
                if (a >= 0.999f) break
            }
        }
        assertTrue("tapping the hidden X area must show the chrome again (waited $frame frames)", shownAt > 0)
        assertEquals("showing must be reported to the host (status bar)", false, hiddenCallback)
        assertTrue("the hidden X must NOT have closed the preview", !dismissed.value && exists("preview_overlay"))
        val rise = showAlphas.indexOfFirst { it > 0.001f }
        assertTrue("the show fade must pass through intermediate frames (alphas=$showAlphas)", rise >= 0)
        if (rise + 6 < showAlphas.size) {
            assertTrue(
                "96 ms into the 200 ms show fade the alpha must be about 0.5 (was ${showAlphas[rise + 6]})",
                showAlphas[rise + 6] in 0.20f..0.80f
            )
        }
        val showFrames = showAlphas.size - 1 - rise
        assertTrue("the show fade must take about 200 ms at 16 ms frames (got $showFrames)", showFrames in 6..20)

        // Shown again: the header is back, the shadings are back, and the image did not move.
        assertTrue("shown again: the header must be back", exists("preview_header"))
        assertTrue("shown again: the X must be back", exists("preview_close"))
        assertImageUnmoved(imageBefore, "after showing")
        val reshow = capture("reshown")
        val topReshown = reshow.getPixel(30, 60)
        assertTrue(
            "shown again: the top must be shaded again (~77), was (${r(topReshown)},${g(topReshown)},${b(topReshown)})",
            r(topReshown) <= 40 && g(topReshown) in 50..115 && b(topReshown) in 50..115
        )
    }

    @Test
    fun backWhileHiddenReportsTheStatusBarRestoredAndClosesThePreview() {
        compose.mainClock.autoAdvance = false
        render()
        repeat(16) { step() }

        // Hide and wait for the fade to finish.
        tap(540f, 1200f)
        var frame = 0
        while (frame < 100 && !(chromeHidden() && chromeAlpha() <= 0.002f)) {
            frame++
            step()
        }
        assertTrue("the chrome must be hidden before Back", chromeHidden() && !exists("preview_header"))
        assertEquals("hidden callback true before Back", true, hiddenCallback)

        // Back closes the preview and must restore the chrome/status bar (report false), not stay hidden.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals("Back while hidden must restore the status bar (report chrome visible)", false, hiddenCallback)
        assertTrue("the preview starts closing on Back", !dismissed.value || exists("preview_overlay"))
        // Let the 130 ms close fade finish.
        repeat(20) { step() }
        assertTrue("Back must close the preview", dismissed.value && !exists("preview_overlay"))
        assertEquals("after Back the chrome/status bar is visible", false, hiddenCallback)
    }
}
