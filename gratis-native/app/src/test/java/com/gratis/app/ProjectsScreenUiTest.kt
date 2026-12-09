package com.gratis.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectsScreenUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun createsProjectAndStartsAChatInsideIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("gratis_native_projects", Context.MODE_PRIVATE).edit().clear().commit()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        // The tab bar is not on the home screen (reference 01), so Projects is opened from the drawer.
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_row_projects").performClick()
        compose.onNodeWithTag("new_project").performClick()
        compose.onNodeWithText("Project name").performTextInput("Gratis native")
        compose.onNodeWithText("Save").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Gratis native").performClick()
        compose.onNodeWithTag("project_new_chat").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("home_root").assertIsDisplayed()
        assertNotNull(ChatRepository(context).list().single().projectId)
    }
}
