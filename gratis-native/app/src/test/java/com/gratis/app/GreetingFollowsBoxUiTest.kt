// ROUND 3 (owner, 2026-12-23): THE LOGO AND GREETING MUST MOVE WITH THE CHAT BOX.
//
// The owner's recording: "the box moves first, the logo starts about 1 frame after the box stops, then
// takes about 200 ms more. Both directions, every time."
//
// This test drives the REAL app (GratisApp, empty chat, the greeting visible) through a keyboard open
// and close, FRAME BY FRAME, with the compose clock held still (autoAdvance = false, 42 ms = one frame
// at 24 fps): every frame it dispatches the next IME inset into the activity's view tree (the same
// WindowInsets.ime the composer's imePadding reads; the gesture bar is the owner's 45 px, the keyboard
// his 832 px), advances one frame, and records BOTH numbers the owner measures:
//   box top  = the composer card's live top edge ("composer_pill" bounds top)
//   logo top = the topmost clay ink pixel of the ring in the real drawn picture (captured root bitmap)
// Every frame is printed as a "GREETING-FRAME" line, so the lag is readable as data.
//
// WHAT IT ASSERTS, and this is the owner's test: at 0, 25, 50, 75 and 100 % of the keyboard movement -
// on the way open AND on the way closed - the logo's progress equals the box's progress within 2 px:
//   box progress  = (boxRest - boxNow) / (boxRest - boxOpen)
//   logo progress = (logoRest - logoNow) / (logoRest - logoOpen)
//   |logo progress - box progress| x 390 px <= 2 px
// It must FAIL on the code before round 3 and PASS after it.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Insets
import android.view.WindowInsets
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var greetingFollowShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class GreetingFollowsBoxUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f
    /** The owner's keyboard height and gesture bar, in his screen px (his recording's numbers). */
    private val keyboardPx = 832
    private val gestureBarPx = 45

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** The keyboard's live inset: the same WindowInsets.ime the composer's imePadding reads. */
    private fun dispatchKeyboard(imePx: Int) {
        compose.runOnUiThread {
            val insets = WindowInsets.Builder()
                .setVisible(WindowInsets.Type.ime(), imePx > 0)
                .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, imePx))
                .setVisible(WindowInsets.Type.navigationBars(), true)
                .setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, gestureBarPx))
                .build()
            compose.activity.window.decorView.dispatchApplyWindowInsets(insets)
        }
    }

    private fun boxTopPx(): Float =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun captureRoot(): Bitmap {
        val file = File(compose.activity.cacheDir, "greeting-follow-${greetingFollowShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /**
     * The ring's INK top in the drawn picture: the topmost clay pixel (#DB6B4A: red high, blue low).
     * The greeting text "freely." is clay too but sits below the ring, so the topmost clay pixel of the
     * whole frame is the ring's ink top - the number the owner measures (980 closed, 590 open).
     */
    private fun logoInkTopPx(bmp: Bitmap): Float {
        var top = Int.MAX_VALUE
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r >= 150 && g in 50..150 && b <= 120 && r - b >= 70) {
                    if (y < top) top = y
                }
            }
        }
        return top.toFloat()
    }

    /** One recorded frame: what the owner would read off the screen in that frame. */
    private class Frame(val label: String, val boxTop: Float, val logoTop: Float)

    private val frames = mutableListOf<Frame>()

    /** One frame of the keyboard animation: dispatch the new inset, advance 42 ms, read both tops. */
    private fun frame(label: String, imePx: Int) {
        dispatchKeyboard(imePx)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(42)
        compose.waitForIdle()
        val box = boxTopPx()
        val logo = logoInkTopPx(captureRoot())
        frames += Frame(label, box, logo)
        println(
            "GREETING-FRAME %-22s ime=%4d boxTop=%7.1f logoTop=%7.1f".format(label, imePx, box, logo)
        )
    }

    private fun progress(from: Float, to: Float, now: Float): Float =
        if (abs(to - from) < 0.5f) 0f else ((now - from) / (to - from)).coerceIn(0f, 1f)

    @Test
    fun theLogoMovesWithTheBoxInTheSameFrameBothWays() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        // The keyboard's gesture bar is dispatched at rest too, exactly as on the phone.
        dispatchKeyboard(0)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false

        // ---- the live rest position, read before anything moves --------------------------------
        val restBox = boxTopPx()
        val restLogo = logoInkTopPx(captureRoot())
        println("GREETING-FRAME %-22s ime=%4d boxTop=%7.1f logoTop=%7.1f".format("rest", 0, restBox, restLogo))

        // Two opens and two closes: "every time" in the owner's recording. Pass 1 is the first
        // keyboard of the session (the app has to learn the keyboard's height), pass 2 is after it.
        val stagePercent = intArrayOf(25, 50, 75, 100)
        for (pass in 1..2) {
            for (pc in stagePercent) {
                frame("open$pass ${pc}%", (keyboardPx * pc / 100f).roundToInt())
            }
            // let the card finish its own open morph (250 ms = six 42 ms frames)
            repeat(7) { i ->
                compose.mainClock.advanceTimeBy(42)
                compose.waitForIdle()
                if (i == 6) {
                    val box = boxTopPx()
                    val logo = logoInkTopPx(captureRoot())
                    frames += Frame("open$pass settled", box, logo)
                    println("GREETING-FRAME %-22s ime=%4d boxTop=%7.1f logoTop=%7.1f".format("open$pass settled", keyboardPx, box, logo))
                }
            }
            for (pc in intArrayOf(75, 50, 25, 0)) {
                frame("close$pass ${pc}%", (keyboardPx * pc / 100f).roundToInt())
            }
            // let the card finish its own close morph (412 ms = ten 42 ms frames)
            repeat(11) { i ->
                compose.mainClock.advanceTimeBy(42)
                compose.waitForIdle()
                if (i == 10) {
                    val box = boxTopPx()
                    val logo = logoInkTopPx(captureRoot())
                    frames += Frame("close$pass settled", box, logo)
                    println("GREETING-FRAME %-22s ime=%4d boxTop=%7.1f logoTop=%7.1f".format("close$pass settled", 0, box, logo))
                }
            }
        }
        compose.mainClock.autoAdvance = true

        // ---- the references: rest and fully open ------------------------------------------------
        val openSettled = frames.first { it.label == "open1 settled" }
        val restBoxTop = frames.first { it.label == "rest" }.boxTop
        val restLogoTop = frames.first { it.label == "rest" }.logoTop
        val openBoxTop = openSettled.boxTop
        val openLogoTop = openSettled.logoTop
        val logoTravel = restLogoTop - openLogoTop
        println(
            "GREETING-REF restBox=%.1f openBox=%.1f restLogo=%.1f openLogo=%.1f logoTravel=%.1f".format(
                restBoxTop, openBoxTop, restLogoTop, openLogoTop, logoTravel
            )
        )
        assertTrue(
            "the box must really move with the keyboard (it moved ${restBoxTop - openBoxTop} px): " +
                "a dispatched IME inset must reach Compose's WindowInsets.ime",
            restBoxTop - openBoxTop > 200f
        )
        assertTrue(
            "the ring must really move (it moved $logoTravel px, expected ~390)",
            logoTravel > 300f
        )

        // ---- THE OWNER'S TEST: at 0/25/50/75/100 % of keyboard movement the logo's progress
        // equals the box's progress within 2 px - on the way open AND on the way closed ----
        val failures = mutableListOf<String>()
        var checked = 0
        for (f in frames) {
            if (f.label == "rest" || f.label.endsWith("settled")) continue
            val boxP = progress(restBoxTop, openBoxTop, f.boxTop)
            val logoP = progress(restLogoTop, openLogoTop, f.logoTop)
            val offPx = abs(logoP - boxP) * logoTravel
            checked++
            if (offPx > 2f) {
                failures += "%s: box progress %.3f, logo progress %.3f -> logo %.1f px off (boxTop %.1f, logoTop %.1f)".format(
                    f.label, boxP, logoP, offPx, f.boxTop, f.logoTop
                )
            }
        }
        assertTrue("the test must have checked the moving frames (checked $checked)", checked >= 16)
        assertTrue(
            "the logo must move WITH the box: at 0/25/50/75/100 % of the keyboard movement the logo's " +
                "progress must equal the box's progress within 2 px, in the same frame:\n" +
                failures.joinToString("\n"),
            failures.isEmpty()
        )
    }
}
