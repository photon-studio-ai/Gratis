// ROUND 23 PART 4 (owner, 2026-01-02): "ADD TO CHAT" SHEET.
//
// 4.1  Tapping the Web search switch shows a grey/white SQUARE over it. Remove it. Only the switch
//      thumb and track animate, about 150 ms. No rectangle ripple or overlay. (Every switch in the app
//      got the same fix: indication = null on its toggleable.)
// 4.2  "Record video" row loses its grey background after a drag or press. All tiles and rows keep
//      their background always.
//
// The owner's first recording shows the Record video row with its #1F1F1F card at rest and WITHOUT it
// from the frame where the press animation ended during the drag (1.78 s -> 1.82 s); the card came
// back only when the sheet was reopened. These tests capture the real pixels of the row and of the
// switch before, during and after the gesture.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AddToChatMenu
import com.gratis.app.ui.ProjectChoice
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var addSheet23Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class AddToChatRound23Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val open = mutableStateOf(true)
    private val webOn = mutableStateOf(false)
    private var recordFired = 0

    private fun render() {
        open.value = true
        webOn.value = false
        recordFired = 0
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    if (open.value) {
                        AddToChatMenu(
                            webSearchEnabled = webOn.value,
                            onWebSearchChange = { webOn.value = it },
                            projectName = "None",
                            projects = listOf(ProjectChoice("p1", "Alpha")),
                            onSelectProject = {},
                            onDismiss = { open.value = false },
                            onCreateProject = {},
                            onTakePhoto = {},
                            onPickImage = {},
                            onPickFile = {},
                            onRecordVideo = { recordFired++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun frame(ms: Int) {
        var left = ms
        while (left > 0) {
            val d = minOf(16, left)
            compose.mainClock.advanceTimeBy(d.toLong())
            compose.waitForIdle()
            left -= d
        }
    }

    /** Capture one node's own pixels (the dialog window's node) as a bitmap. */
    private fun shot(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "add-sheet-r23-${addSheet23Shot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /** The card pixel of a row: left of its icon plate, at mid height. */
    private fun cardPixel(tag: String): Int {
        val b = shot(tag)
        return b.getPixel(12, b.height / 2) and 0xFFFFFF
    }

    @Test
    fun theRecordVideoRowAndTheCameraTileKeepTheirGreyCardDuringAndAfterAPressDrag() {
        compose.mainClock.autoAdvance = false
        render()
        frame(800) // the sheet has opened and settled

        assertEquals(
            "Record video row shows its grey #1F1F1F card at rest",
            0x1F1F1F, cardPixel("add_menu_record_video"),
        )
        assertEquals(
            "Camera tile shows its grey #1F1F1F card at rest",
            0x1F1F1F, cardPixel("add_menu_camera"),
        )

        // Press on the Record video row and drag the sheet UP by 240 px, holding the finger.
        compose.onNodeWithTag("add_menu_record_video", useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, -120f), delayMillis = 60)
            moveBy(Offset(0f, -120f), delayMillis = 60)
            advanceEventTime(300)
        }
        compose.waitForIdle()
        // Let the press fade/shrink animation FINISH while the finger is still held: this is the frame
        // on which the device lost the row's card (owner's recording 1.78 s -> 1.82 s).
        frame(400)
        assertEquals(
            "Record video row keeps its grey #1F1F1F card DURING the press-drag (after the press animation ends)",
            0x1F1F1F, cardPixel("add_menu_record_video"),
        )
        assertEquals(
            "Camera tile keeps its grey #1F1F1F card during the drag too",
            0x1F1F1F, cardPixel("add_menu_camera"),
        )

        // Release: the sheet springs back; the row is not clicked and still has its card.
        compose.onNodeWithTag("add_menu_record_video", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        frame(700)
        assertEquals("the drag did not click the Record video row", 0, recordFired)
        assertEquals(
            "Record video row keeps its grey #1F1F1F card AFTER the drag",
            0x1F1F1F, cardPixel("add_menu_record_video"),
        )
        assertEquals(
            "Camera tile keeps its grey #1F1F1F card after the drag",
            0x1F1F1F, cardPixel("add_menu_camera"),
        )
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun pressingTheWebSearchSwitchShowsNoSquareOverlay() {
        compose.mainClock.autoAdvance = false
        render()
        frame(800)

        val before = shot("add_menu_web_switch")
        // The switch's 132 x 132 box is mostly empty (the 120 x 66 track sits in the middle): the corners
        // show the row's #1F1F1F card. A Material ripple over the toggleable would paint them lighter.
        val cornerBefore = before.getPixel(8, 8) and 0xFFFFFF
        val nearTrackBefore = before.getPixel(before.width / 2, 14) and 0xFFFFFF
        assertEquals("the switch box corner is the row card #1F1F1F before the press", 0x1F1F1F, cornerBefore)

        // Press and hold on the switch.
        compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true).performTouchInput {
            down(center)
        }
        compose.waitForIdle()
        frame(150)
        val during = shot("add_menu_web_switch")
        val cornerDuring = during.getPixel(8, 8) and 0xFFFFFF
        val nearTrackDuring = during.getPixel(during.width / 2, 14) and 0xFFFFFF
        assertEquals(
            "NO grey/white square ripple over the switch while it is pressed (corner was $cornerBefore, now $cornerDuring)",
            0x1F1F1F, cornerDuring,
        )
        assertEquals(
            "NO overlay band just above the track while pressed (was $nearTrackBefore, now $nearTrackDuring)",
            nearTrackBefore, nearTrackDuring,
        )
        compose.onNodeWithTag("add_menu_web_switch", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        frame(400)
        assertEquals("the switch really toggled ON", true, webOn.value)
        compose.mainClock.autoAdvance = true
    }
}
