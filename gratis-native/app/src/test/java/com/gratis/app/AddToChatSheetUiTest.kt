// Add-to-chat sheet: every row that exists is real, the rows this app cannot back
// (Record video, Connectors) are absent, and the sheet wraps its own content so the
// Roborazzi capture is the whole sheet and never a fixed crop.
// The wrap-content height is the sum of the measured rows:
// drag handle 4 + 5 + header 56 + 8 + tiles 106.35 + 16 + project row 58 + 8 + web row 58 + 24 = 343.35 dp.
package com.gratis.app

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.GratisComposer
import com.gratis.app.ui.ProjectChoice
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w392dp-h871dp")
class AddToChatSheetUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun resetPreferences(context: Context) {
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private fun setComposerContent(
        draft: MutableState<String>,
        preferences: NativePreferences,
        voice: VoiceController,
        projectName: String = "None",
        projects: List<ProjectChoice> = emptyList(),
        onSelectProject: (String?) -> Unit = {},
        onPickFile: () -> Unit = {},
        onPickImage: () -> Unit = {},
        onTakePhoto: () -> Unit = {}
    ) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        GratisComposer(
                            draft = draft.value,
                            onDraftChange = { draft.value = it },
                            streaming = false,
                            onSend = {},
                            onStop = {},
                            onPickFile = onPickFile,
                            onPickImage = onPickImage,
                            onTakePhoto = onTakePhoto,
                            preferences = preferences,
                            voice = voice,
                            onVoiceText = {},
                            onVoiceError = {},
                            expanded = false,
                            projectName = projectName,
                            projects = projects,
                            onSelectProject = onSelectProject
                        )
                    }
                }
            }
        }
    }

    // Opens the sheet through the composer's real attach button, and re-opens it only if it closed.
    private fun openAddSheet() {
        compose.waitForIdle()
        val alreadyOpen = compose.onAllNodesWithTag("composer_add_sheet").fetchSemanticsNodes().isNotEmpty()
        if (!alreadyOpen) {
            compose.onNodeWithTag("attach_file").performClick()
            compose.waitForIdle()
        }
    }

    private fun sheetBoundsDp(): androidx.compose.ui.geometry.Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag("composer_add_sheet").fetchSemanticsNode().boundsInRoot
        return androidx.compose.ui.geometry.Rect(
            px.left / density, px.top / density, px.right / density, px.bottom / density
        )
    }

    @Test
    fun addSheetShowsEveryBuiltRow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        setComposerContent(draft, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("add_camera_entry").assertIsDisplayed()
        compose.onNodeWithTag("add_photos_entry").assertIsDisplayed()
        compose.onNodeWithTag("add_files_entry").assertIsDisplayed()
        compose.onNodeWithTag("add_project_row").assertIsDisplayed()
        compose.onNodeWithTag("add_web_search_row").assertIsDisplayed()
        compose.onNodeWithTag("add_web_search_switch").assertIsDisplayed()
        compose.onNodeWithText("Camera").assertIsDisplayed()
        compose.onNodeWithText("Photos").assertIsDisplayed()
        compose.onNodeWithText("Files").assertIsDisplayed()
        compose.onNodeWithText("Add to project").assertIsDisplayed()
        compose.onNodeWithText("Web search").assertIsDisplayed()
        compose.onAllNodesWithText("Record video").assertCountEquals(0)
        compose.onAllNodesWithText("Connectors").assertCountEquals(0)
    }

    @Test
    fun cameraPhotosAndFilesTilesStartTheirRealActions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        var fired = ""
        setComposerContent(
            draft, NativePreferences(context), VoiceController(context),
            onPickFile = { fired = "files" },
            onPickImage = { fired = "photos" },
            onTakePhoto = { fired = "camera" }
        )
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("add_camera_entry").performClick()
        assertEquals("camera", fired)

        openAddSheet()
        compose.onNodeWithTag("add_photos_entry").performClick()
        assertEquals("photos", fired)

        openAddSheet()
        compose.onNodeWithTag("add_files_entry").performClick()
        assertEquals("files", fired)
    }

    @Test
    fun webSearchSwitchReallyToggles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        setComposerContent(draft, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("add_web_search_switch").assertIsOff().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("add_web_search_switch").assertIsOn().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("add_web_search_switch").assertIsOff()
    }

    @Test
    fun addToProjectRowRevealsProjectsAndSelectingOneCallsBack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        var pickedId: String? = "unset"
        var callbackCount = 0
        setComposerContent(
            draft, NativePreferences(context), VoiceController(context),
            projectName = "None",
            projects = listOf(ProjectChoice("p1", "One"), ProjectChoice("p2", "Two")),
            onSelectProject = { pickedId = it; callbackCount++ }
        )
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("add_project_row").assertIsDisplayed()
        compose.onAllNodesWithTag("add_project_option_none").assertCountEquals(0)
        compose.onAllNodesWithTag("add_project_option_p1").assertCountEquals(0)
        compose.onAllNodesWithTag("add_project_option_p2").assertCountEquals(0)

        compose.onNodeWithTag("add_project_row").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("add_project_option_none").assertIsDisplayed()
        compose.onNodeWithTag("add_project_option_p1").assertIsDisplayed()
        compose.onNodeWithTag("add_project_option_p2").assertIsDisplayed()
        compose.onNodeWithText("One").assertIsDisplayed()
        compose.onNodeWithText("Two").assertIsDisplayed()

        compose.onNodeWithTag("add_project_option_p2").performClick()
        compose.waitForIdle()
        assertEquals(1, callbackCount)
        assertEquals("p2", pickedId)
        compose.onNodeWithTag("add_project_value", useUnmergedTree = true).assertTextEquals("Two")
        compose.onAllNodesWithTag("add_project_option_none").assertCountEquals(0)
        compose.onAllNodesWithTag("add_project_option_p1").assertCountEquals(0)
        compose.onAllNodesWithTag("add_project_option_p2").assertCountEquals(0)
    }

    @Test
    fun wholeSheetIsCapturedWithoutAFixedCrop() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        setComposerContent(draft, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("composer_add_sheet").captureRoboImage("build/screenshots/add-to-chat-sheet-full.png")

        val bounds = sheetBoundsDp()
        // Every row must fit inside the capture: tiles 106.35 dp + header 56 dp + two 58 dp rows plus
        // the spacings and padding come to 343.35 dp, so a fixed 468 px crop could never reach 330 dp.
        assertTrue(
            "captured sheet height was ${bounds.height} dp; the sheet must wrap every row (about 343.35 dp)",
            bounds.height > 330f
        )
        assertTrue(
            "captured sheet bottom was ${bounds.bottom} dp, outside the 871 dp screen",
            bounds.bottom <= 871.5f
        )
        assertTrue(
            "captured sheet top was ${bounds.top} dp, outside the 871 dp screen",
            bounds.top >= 0f
        )
    }

    @Test
    fun closeButtonDismissesTheSheet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        resetPreferences(context)
        val draft = mutableStateOf("")
        setComposerContent(draft, NativePreferences(context), VoiceController(context))
        compose.waitForIdle()

        openAddSheet()
        compose.onNodeWithTag("composer_add_sheet").assertIsDisplayed()
        compose.onNodeWithTag("sheet_close").performClick()
        compose.waitForIdle()
        compose.onAllNodesWithTag("composer_add_sheet").assertCountEquals(0)
    }
}