package com.gratis.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceScreenUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun createsAndSavesAWorkspaceFile() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        // The tab bar is not on the home screen (reference 01), so Code is opened from the drawer.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_code").performClick()
        compose.onNodeWithTag("workspace_screen").assertIsDisplayed()
        compose.onNodeWithTag("workspace_new_file").performClick()
        compose.onNodeWithTag("workspace_file_path").performTextInput("notes.txt")
        compose.onNodeWithTag("workspace_file_content").performTextInput("Gratis workspace")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("notes.txt").assertIsDisplayed()
    }
}
