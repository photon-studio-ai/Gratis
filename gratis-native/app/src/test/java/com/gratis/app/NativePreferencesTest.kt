package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NativePreferencesTest {
    @Test
    fun savesAppearancePermissionApprovalsAndMemory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        val preferences = NativePreferences(context)
        preferences.setAppearance("dark")
        preferences.setModel("openrouter", "openai/gpt-4o-mini")
        preferences.setEffort("high")
        preferences.setPermissionMode("plan")
        preferences.setAlwaysAllowed("read", true)
        preferences.setProjectMemory("project details")
        preferences.setInstructions("use Kotlin")
        assertEquals("dark", preferences.appearance())
        assertEquals("openrouter", preferences.selectedProvider())
        assertEquals("openai/gpt-4o-mini", preferences.selectedModel())
        assertEquals("high", preferences.effort())
        assertEquals("plan", preferences.permissionMode())
        assertTrue(preferences.alwaysAllowed().contains("read"))
        assertEquals("project details", preferences.projectMemory())
        assertEquals("use Kotlin", preferences.instructions())
    }
}
