// Settings UI tests use the 392 x 871 dp reference viewport (1080 / 392 = 2.7551 px/dp).
// API-key field focus and typing are interaction assertions, not visual-size guesses.
package com.gratis.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.gratis.app.ui.SettingsScreen
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsScreenUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun settingsShowModelsPermissionsWorkspaceAndAbout() {
        val appearance = mutableStateOf("system")
        compose.setContent {
            GratisTheme(darkTheme = true) {
                SettingsScreen(appearance = appearance.value, onAppearanceChange = { appearance.value = it })
            }
        }
        compose.onNodeWithTag("settings_screen").assertIsDisplayed()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Models"))
        compose.onNodeWithText("Models").assertIsDisplayed()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Permissions"))
        compose.onNodeWithText("Permissions").assertIsDisplayed()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Workspace"))
        compose.onNodeWithText("Workspace").assertIsDisplayed()
        compose.onNodeWithTag("settings_screen").performScrollToNode(hasText("Open-source licenses"))
        compose.onNodeWithText("Open-source licenses").assertIsDisplayed()
    }
    @Test
    fun geminiApiKeyFieldCanBeFocusedAndTyped() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("gratis_native_private_keys", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                SettingsScreen(appearance = "dark", onAppearanceChange = {})
            }
        }
        compose.onNodeWithTag("test_key_gemini").assertIsNotEnabled()
        compose.onNodeWithTag("remove_key_gemini").assertIsNotEnabled()
        compose.onNodeWithTag("api_key_gemini").performClick().assertIsFocused()
        compose.onNodeWithTag("api_key_gemini").performTextInput("test-api-key")
        compose.onNodeWithTag("save_key_gemini").assertIsEnabled()
        assertEquals(
            "••••••••••••",
            compose.onNodeWithTag("api_key_gemini").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        )
        compose.onNodeWithTag("toggle_key_visibility_gemini").performClick()
        assertEquals(
            "test-api-key",
            compose.onNodeWithTag("api_key_gemini").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        )
    }

    @Test
    fun apiKeyVisibilityToggleIsTappable() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                SettingsScreen(appearance = "dark", onAppearanceChange = {})
            }
        }
        compose.onNodeWithTag("toggle_key_visibility_gemini").performClick()
        compose.onNodeWithTag("api_key_gemini").assertIsDisplayed()
    }

}
