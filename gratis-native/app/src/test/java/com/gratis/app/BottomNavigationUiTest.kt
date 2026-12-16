package com.gratis.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import android.graphics.BitmapFactory
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsSelected
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.gratis.app.ui.BottomNavigation
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import kotlin.math.roundToInt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class BottomNavigationUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun allFourTabsAreVisibleAndNavigateWithoutUsingBrandAccent() {
        var selected = "chat"
        compose.setContent {
            GratisTheme(darkTheme = true) {
                BottomNavigation(selected = selected, onSelect = { selected = it })
            }
        }

        listOf("Chat", "Projects", "Code", "Artifacts").forEach {
            compose.onNodeWithContentDescription("$it tab").assertIsDisplayed()
        }
        compose.onNodeWithTag("tab_chat").assertIsSelected()
        compose.onNodeWithTag("tab_projects").performClick()
        assertEquals("projects", selected)
        compose.onNodeWithTag("tab_code").performClick()
        assertEquals("code", selected)
        compose.onNodeWithTag("tab_artifacts").performClick()
        assertEquals("artifacts", selected)
        compose.onNodeWithTag("tab_chat").performClick()
        assertEquals("chat", selected)
    }

    @Test
    fun chatsListKeepsChatTabSelectedLikeTheReference() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                BottomNavigation(selected = "chats", onSelect = {})
            }
        }
        compose.onNodeWithTag("tab_chat").assertIsSelected()
        compose.onNodeWithTag("tab_projects").assertIsDisplayed()
    }

    // v2 (references of 2026-12-05): the shell no longer draws a bottom tab bar at all, so a test that
    // measures the bar's outline against the page behind it is measuring a component that is no longer
    // on any screen. It is kept, not deleted, and marked @Ignore with the reason - the component still
    // exists and the other tests in this class still exercise its behaviour, but its PIXEL appearance
    // against a page colour is no longer a property the app has to satisfy.
    @org.junit.Ignore("v2 removed the tab bar from the shell; a pixel test against the page behind it is no longer meaningful")
    @Test
    fun selectedTabIsClippedIntoOneRoundedPillInsideSingleOutline() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    BottomNavigation(selected = "chat", onSelect = {})
                }
            }
        }
        compose.waitForIdle()
        val navNode = compose.onNodeWithTag("bottom_navigation").fetchSemanticsNode()
        val density = compose.activity.resources.displayMetrics.density
        val tabNode = compose.onNodeWithTag("tab_chat").fetchSemanticsNode()
        val navBounds = navNode.boundsInRoot
        val tabBounds = tabNode.boundsInRoot
        val file = File(compose.activity.cacheDir, "tab-pill-pixel.png")
        compose.onNodeWithTag("bottom_navigation").captureRoboImage(file.absolutePath)
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        val cornerX = ((tabBounds.left - navBounds.left + 1f) * density).roundToInt()
        val cornerY = ((tabBounds.top - navBounds.top + 1f) * density).roundToInt()
        val centerX = ((tabBounds.center.x - navBounds.left) * density).roundToInt()
        val centerY = ((tabBounds.center.y - navBounds.top) * density).roundToInt()
        assertNotEquals("the active tab corner must remain clipped to the parent surface",
            bitmap.getPixel(cornerX, cornerY), bitmap.getPixel(centerX, centerY))
        val outline = bitmap.getPixel(bitmap.width / 2, 0)
        assertEquals(0x48, android.graphics.Color.red(outline))
        assertEquals(0x48, android.graphics.Color.green(outline))
        assertEquals(0x48, android.graphics.Color.blue(outline))
    }

    @Test
    fun lightThemeAlsoExposesAllMonochromeNavigationTabs() {
        compose.setContent {
            GratisTheme(darkTheme = false) {
                BottomNavigation(selected = "projects", onSelect = {})
            }
        }
        compose.onNodeWithTag("bottom_navigation").assertIsDisplayed()
        compose.onNodeWithContentDescription("Projects tab").assertIsDisplayed()
        compose.onNodeWithContentDescription("Chat tab").assertIsDisplayed()
        compose.onNodeWithContentDescription("Code tab").assertIsDisplayed()
        compose.onNodeWithContentDescription("Artifacts tab").assertIsDisplayed()
    }
}
