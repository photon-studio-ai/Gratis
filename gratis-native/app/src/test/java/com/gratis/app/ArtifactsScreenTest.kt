// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// Artifacts screen uses the established 20 dp page inset; no guessed control sizes.
package com.gratis.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.WorkspaceStore
import com.gratis.app.ui.ArtifactsScreen
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArtifactsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun createsOpensAndDeletesWorkspaceArtifacts() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val workspace = WorkspaceStore(context)
        workspace.clear()
        compose.setContent { GratisTheme(darkTheme = true) { ArtifactsScreen() } }

        compose.onNodeWithTag("artifact_new").performClick()
        compose.onNodeWithTag("artifact_path").performTextInput("release-notes.md")
        compose.onNodeWithTag("artifact_content").performTextInput("# Gratis release notes")
        compose.onNodeWithTag("artifact_save").performClick()

        assertEquals("# Gratis release notes", workspace.read("release-notes.md"))
        compose.onNodeWithTag("artifact_row_release-notes.md").assertIsDisplayed()
        compose.onNodeWithTag("artifact_row_release-notes.md").performClick()
        compose.onNodeWithTag("artifact_content").assertIsDisplayed()
        compose.onNodeWithTag("artifact_delete").performClick()
        compose.onNodeWithTag("artifact_confirm_delete").performClick()

        // substring = true, because the empty state is now ONE sentence, not a standalone heading plus
        // sentences - the reference shows a single line under the illustration. The exact-match form
        // would fail against the longer string even though the screen is correct.
        compose.onNodeWithText("No artifacts yet", substring = true).assertIsDisplayed()
        assertEquals(emptyList<String>(), workspace.list())
    }
}
