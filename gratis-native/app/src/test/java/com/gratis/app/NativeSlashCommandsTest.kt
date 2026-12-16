// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// Slash command tests contain no screen geometry.
package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.NativeSlashCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NativeSlashCommandsTest {
    private fun preferences(): NativePreferences {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
        return NativePreferences(context)
    }

    @Test
    fun helpAndUnknownCommandsAlwaysReturnUsefulLocalReplies() {
        val prefs = preferences()
        val help = NativeSlashCommands.execute("/help", prefs) { false }!!
        assertTrue(help.text.contains("/model"))
        assertTrue(help.text.contains("/clear"))

        val unknown = NativeSlashCommands.execute("/not-a-command", prefs) { false }!!
        assertTrue(unknown.text.contains("There is no command called"))
        assertTrue(unknown.text.contains("/help"))
        assertNull(NativeSlashCommands.execute("hello", prefs) { false })
    }

    @Test
    fun modelCommandReportsReadinessWithoutExposingKeys() {
        val prefs = preferences()
        val result = NativeSlashCommands.execute("/model", prefs) { it == "gemini" }!!
        assertTrue(result.text.contains("ready"))
        assertTrue(result.text.contains("not ready"))
        assertTrue(result.text.contains(prefs.selectedModel()))
        assertFalse(result.text.contains("AIza"))
    }

    @Test
    fun memoryCommandReflectsSavedSettings() {
        val prefs = preferences()
        assertTrue(NativeSlashCommands.execute("/memory", prefs) { false }!!.text.contains("remembers nothing"))
        prefs.setProjectMemory("Gratis migration")
        prefs.setInstructions("Prefer native Kotlin")
        val result = NativeSlashCommands.execute("/memory", prefs) { false }!!
        assertTrue(result.text.contains("Gratis migration"))
        assertTrue(result.text.contains("Prefer native Kotlin"))
    }

    @Test
    fun planCommandChangesTheActualPermissionMode() {
        val prefs = preferences()
        assertEquals("ask", prefs.permissionMode())
        val result = NativeSlashCommands.execute("/plan", prefs) { false }!!
        assertEquals("plan", prefs.permissionMode())
        assertTrue(result.text.contains("Plan mode is enabled"))
    }

    @Test
    fun clearCommandRequestsANewChatWithoutDeletingHistory() {
        val result = NativeSlashCommands.execute("/clear", preferences()) { false }!!
        assertEquals("clear-chat", result.action)
        assertTrue(result.text.contains("Starting a new chat"))
    }
}
