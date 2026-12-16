// Tappable-control audit uses the reference viewport scale: 1080 px / 392 dp = 2.7551 px per dp.
// This test does not invent geometry; it verifies that every visible click action has a stable test tag.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.GratisComposer
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.ProjectsScreen
import com.gratis.app.ui.SettingsScreen
import com.gratis.app.ui.WorkspaceScreen
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TappableControlsAuditTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun assertEveryClickableNodeHasATag() {
        val clickable = compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
        val missing = clickable.filter { node ->
            val descriptions = if (node.config.contains(SemanticsProperties.ContentDescription)) {
                node.config[SemanticsProperties.ContentDescription]
            } else emptyList()
            !node.config.contains(SemanticsProperties.TestTag) &&
                descriptions.none { it == "Close sheet" || it == "Close navigation menu" }
        }
        assertTrue(
            "Clickable nodes missing testTag: " + missing.joinToString { it.config.toString() },
            missing.isEmpty()
        )
    }

    @Test
    fun homeDrawerAndNavigationControlsHaveStableTags() {
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        assertEveryClickableNodeHasATag()

        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        assertEveryClickableNodeHasATag()
        compose.onNodeWithContentDescription("Close navigation menu").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.waitForIdle()
        assertEveryClickableNodeHasATag()
    }

    @Test
    fun settingsActionsAndEditableFieldsHaveStableTags() {
        val appearance = mutableStateOf("system")
        compose.setContent {
            GratisTheme(darkTheme = true) {
                SettingsScreen(appearance = appearance.value, onAppearanceChange = { appearance.value = it })
            }
        }
        assertEveryClickableNodeHasATag()
    }

    @Test
    fun projectEditorActionsHaveStableTags() {
        compose.setContent { GratisTheme(darkTheme = true) { ProjectsScreen() } }
        assertEveryClickableNodeHasATag()
        compose.onNodeWithTag("new_project").performClick()
        compose.waitForIdle()
        assertEveryClickableNodeHasATag()
    }

    @Test
    fun workspaceEditorActionsHaveStableTags() {
        compose.setContent { GratisTheme(darkTheme = true) { WorkspaceScreen() } }
        assertEveryClickableNodeHasATag()
        compose.onNodeWithTag("workspace_new_file").performClick()
        compose.waitForIdle()
        assertEveryClickableNodeHasATag()
    }

    @Test
    fun composerAndAttachmentSheetActionsHaveStableTags() {
        val context = compose.activity
        val draft = mutableStateOf("")
        val preferences = NativePreferences(context)
        val voice = VoiceController(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                GratisComposer(
                    draft = draft.value,
                    onDraftChange = { draft.value = it },
                    streaming = false,
                    onSend = {},
                    onStop = {},
                    onPickFile = {},
                    preferences = preferences,
                    voice = voice,
                    onVoiceText = {},
                    onVoiceError = {},
                    expanded = false
                )
            }
        }
        assertEveryClickableNodeHasATag()
        compose.onNodeWithTag("attach_file").performClick()
        compose.waitForIdle()
        assertEveryClickableNodeHasATag()
        compose.onNodeWithTag("add_files_entry").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close sheet").performClick()
        compose.waitForIdle()
        voice.release()
    }
}
