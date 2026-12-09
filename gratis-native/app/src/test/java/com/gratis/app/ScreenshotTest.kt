package com.gratis.app

// Screenshot fixture size is 393 x 873 dp at 440 dpi (2.75 density), cropped/resized to the 1080 x 2400 px reference canvas:
// 1 dp = 1080 / 392 = 2.7551 image px. The three-line composer is measured at
// state A is 52 dp; state B is 100 dp; the three-line composer is 148 dp
// (16 top + 3 x 24 text + 16 gap + 36 controls + 8 bottom).
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun captureAll(dark: Boolean, suffix: String) {
        compose.setContent { GratisTheme(darkTheme = dark) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/home-$suffix.png")

        compose.onNodeWithTag("composer_pill").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/composer-focused-$suffix.png")

        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        // The sheet column is wrap-content, so capturing its node captures the WHOLE sheet: all three
        // tiles plus the "Add to project" row and the web-search row, not a fixed 468 px crop.
        compose.onNodeWithTag("composer_add_sheet").captureRoboImage("build/screenshots/add-to-chat-sheet-$suffix.png")
        compose.onNodeWithTag("add_project_row").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("composer_add_sheet").captureRoboImage("build/screenshots/add-to-chat-sheet-projects-open-$suffix.png")
        compose.onNodeWithTag("sheet_close").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("composer_pill").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("model_picker").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("model_picker_sheet").captureRoboImage("build/screenshots/select-model-sheet-$suffix.png")
        compose.onNodeWithTag("sheet_close").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("chat_composer").performTextInput("First line\nSecond line\nThird line")
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/home-3-lines-$suffix.png")

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/drawer-open-$suffix.png")

        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/projects-$suffix.png")

        // v2: no tab bar, so each destination is reached through the drawer.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_code").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/code-$suffix.png")

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_artifacts").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/artifacts-$suffix.png")

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_avatar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("gratis_app_root").captureRoboImage("build/screenshots/settings-keys-$suffix.png")
    }

    @Test fun homeAndAllScreensDark() = captureAll(true, "dark")
    @Test fun homeAndAllScreensLight() = captureAll(false, "light")
}
