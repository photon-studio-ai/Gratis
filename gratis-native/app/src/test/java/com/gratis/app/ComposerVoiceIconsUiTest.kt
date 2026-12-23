// ITEM 2 (owner, 2026-12-23): THE TYPED VOICE BUTTON AND THE SEND ARROW.
//
// "VOICE BUTTON (typing): 5 centred rounded bars: dot, short, tall, short, dot, same icon shape as inside
// the white voice button, in white. Now the right two are missing. Send arrow: thinner, rounded ends,
// longer stem."
//
// The LIVE composer (`ui/VoiceComposer.kt`) is rendered at the owner's density (1080 x 2400 px window,
// 440 dpi, 1 dp = 2.75 px) and the two icons are captured from their own nodes and measured in px:
//   - typed_waveform: FIVE bar runs, heights 6 / 20 / 49 / 20 / 6 px, centred, white ink (#F4F3EE);
//   - voice_mode: the same five runs in the white disc - the vertical profiles must MATCH, which is
//     "same icon shape as inside the white voice button";
//   - send_message: our own arrow - 4 px stroke (thin), a stem 48 px long, arms 36 px wide, and a rounded
//     bottom end (the last ink row is narrower than the stem).
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var voiceIconShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerVoiceIconsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val keyboardUp = mutableStateOf(true)
    private var contentSet = false

    private fun setComposer() {
        if (contentSet) return
        contentSet = true
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF181818))
                        .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                        .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    VoiceComposer(
                        onSend = {},
                        modelLabel = "Gratis 1 Medium",
                        onModelClick = {},
                        keyboardVisibleOverride = keyboardUp.value,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "voice-icon-$tag-${voiceIconShot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun luma(bmp: Bitmap, x: Int, y: Int): Int {
        val p = bmp.getPixel(x, y)
        return (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
    }

    /**
     * The five vertical bars of the waveform icon, as (width px, height px) column runs, left to right:
     * a column counts when any pixel in [y0, y1) is ink. The ink test is "bright" for the dark typed
     * circle and "dark" for the white voice disc.
     */
    private fun barRuns(bmp: Bitmap, bright: Boolean, y0: Int, y1: Int, x0: Int, x1: Int): List<Pair<Int, Int>> {
        val isInk = { x: Int, y: Int -> if (bright) luma(bmp, x, y) >= 120 else luma(bmp, x, y) <= 110 }
        val runs = mutableListOf<Pair<Int, Int>>() // (firstX, lastX)
        var start = -1
        for (x in x0 until x1) {
            var any = false
            for (y in y0 until y1) if (isInk(x, y)) { any = true; break }
            if (any && start < 0) start = x
            if (!any && start >= 0) {
                runs.add(start to (x - 1))
                start = -1
            }
        }
        if (start >= 0) runs.add(start to (x1 - 1))
        return runs.map { (a, b) ->
            var top = Int.MAX_VALUE
            var bottom = -1
            for (x in a..b) for (y in y0 until y1) if (isInk(x, y)) {
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
            (b - a + 1) to (bottom - top + 1)
        }
    }

    @Test
    fun item2TheTypedVoiceButtonDrawsFiveWhiteBarsLikeTheWhiteDisc() {
        setComposer()
        // 1. The white voice disc's own icon: five dark bars inside the white 99 px circle.
        val disc = capture("voice_mode")
        assertEquals("the white voice disc is 99 px", 99, disc.width)
        val discBars = barRuns(disc, bright = false, y0 = 20, y1 = 79, x0 = 12, x1 = 87)
        assertEquals("the white voice button's icon must be five bars, was $discBars", 5, discBars.size)

        // 2. With text typed, the dark voice circle shows the SAME five bars, in WHITE.
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        val typed = capture("typed_waveform")
        assertEquals("the typed voice circle is 99 px", 99, typed.width)
        val typedBars = barRuns(typed, bright = true, y0 = 20, y1 = 79, x0 = 12, x1 = 87)
        assertEquals(
            "the typed voice button must draw FIVE bars (dot, short, tall, short, dot) - the right two " +
                "were missing; measured $typedBars",
            5, typedBars.size
        )

        // 3. Same icon shape as inside the white voice button: every bar's height matches the disc's.
        for (i in 0 until 5) {
            assertEquals(
                "bar $i height must match the white disc's bar (typed ${typedBars[i]}, disc ${discBars[i]})",
                discBars[i].second.toFloat(), typedBars[i].second.toFloat(), 2.5f
            )
            assertEquals(
                "bar $i width must match the white disc's bar (typed ${typedBars[i]}, disc ${discBars[i]})",
                discBars[i].first.toFloat(), typedBars[i].first.toFloat(), 2.0f
            )
        }
        // 4. The owner's heights in px, measured on his reference: 6 / 20 / 49 / 20 / 6 (dot, short,
        //    tall, short, dot). The tall centre bar is the tall one and the two dots are the short ones.
        val heights = typedBars.map { it.second }
        assertEquals("dot height px", 6f, heights[0].toFloat(), 2f)
        assertEquals("short height px", 20f, heights[1].toFloat(), 2f)
        assertEquals("tall height px", 49f, heights[2].toFloat(), 2f)
        assertEquals("short height px", 20f, heights[3].toFloat(), 2f)
        assertEquals("dot height px", 6f, heights[4].toFloat(), 2f)
        // 5. Centred in the 99 px circle: the five runs' ink span is symmetric about its centre.
        var l = Int.MAX_VALUE
        var r = -1
        for (y in 20 until 79) for (x in 12 until 87) if (luma(typed, x, y) >= 120) {
            if (x < l) l = x
            if (x > r) r = x
        }
        assertEquals("the five bars must be centred in the circle", typed.width / 2f, (l + r + 1) / 2f, 1.5f)
        // 6. In white: the bars' ink is the bright #F4F3EE, not a dim grey.
        var maxLuma = 0
        for (y in 20 until 79) for (x in 12 until 87) {
            val v = luma(typed, x, y)
            if (v > maxLuma) maxLuma = v
        }
        assertTrue("the typed bars must be white ink, brightest luma $maxLuma", maxLuma >= 220)
    }

    @Test
    fun item2TheSendArrowIsThinRoundedEndedAndHasALongerStem() {
        setComposer()
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        val bmp = capture("send_message")
        assertEquals("the send disc is 99 px", 99, bmp.width)

        // Dark ink inside the white disc (the disc's own corners are excluded by searching the middle).
        var l = Int.MAX_VALUE
        var r = -1
        var top = Int.MAX_VALUE
        var bottom = -1
        for (y in 18 until 81) for (x in 18 until 81) {
            if (luma(bmp, x, y) <= 110) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        assertTrue("the arrow ink was not found", r >= l && bottom >= top)
        val w = r - l + 1
        val h = bottom - top + 1
        // The owner's reference arrow: 48 px tall (the stem), 36 px across the chevron arms.
        assertEquals("arrow ink height px (longer stem)", 48f, h.toFloat(), 2.5f)
        assertEquals("arrow ink width px (arms)", 36f, w.toFloat(), 2.5f)
        assertTrue(
            "a longer stem than the old stock arrow: ink is $w x $h px",
            h >= 44
        )

        // Thin: the stem's stroke, measured on a row well below the chevron join (60 % down the ink).
        val stemRow = top + ((bottom - top) * 0.68f).toInt()
        var stem = 0
        for (x in l..r) if (luma(bmp, x, stemRow) <= 140) stem++
        assertTrue("the stem stroke must be thin: ${stem} px on row $stemRow (reference 4 px)", stem in 3..6)

        // Rounded bottom end: the very last ink row is narrower than the stem (the round cap narrows).
        var lastRowWidth = 0
        for (y in bottom downTo top) {
            var c = 0
            for (x in l..r) if (luma(bmp, x, y) <= 140) c++
            if (c > 0) { lastRowWidth = c; break }
        }
        assertTrue(
            "the arrow's bottom end must be rounded - the round cap must not make the last ink row " +
                "WIDER than the ${stem} px stem (a square end would add corners): it is ${lastRowWidth} px",
            lastRowWidth <= stem
        )
        // Rounded top: the first ink row (the tip) is narrow too.
        var firstRowWidth = 0
        for (y in top..bottom) {
            var c = 0
            for (x in l..r) if (luma(bmp, x, y) <= 140) c++
            if (c > 0) { firstRowWidth = c; break }
        }
        assertTrue(
            "the arrow's tip must be rounded - the first ink row must not be wider than the ${stem} px " +
                "stem (a square end would add corners): it is ${firstRowWidth} px",
            firstRowWidth <= stem
        )
    }
}
