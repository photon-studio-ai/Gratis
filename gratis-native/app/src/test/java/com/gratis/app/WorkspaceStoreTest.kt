package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.AgentPermissions
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.WorkspaceStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceStoreTest {
    private fun store(): WorkspaceStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkspaceStore(context).clear()
        return WorkspaceStore(context)
    }

    @Test
    fun writesReadsEditsListsAndSearchesPrivateFiles() {
        val workspace = store()
        workspace.write("src/Main.kt", "fun main() { println(\"hello\") }")
        assertTrue(workspace.read("src/Main.kt").contains("hello"))
        assertEquals(1, workspace.edit("src/Main.kt", "hello", "Gratis"))
        assertEquals(listOf("src/Main.kt"), workspace.list())
        assertTrue(workspace.search("gratis").single().line.contains("Gratis"))
    }

    @Test
    fun deletesOnlyTheSelectedWorkspaceFile() {
        val workspace = store()
        workspace.write("src/A.kt", "A")
        workspace.write("src/B.kt", "B")
        workspace.delete("src/A.kt")
        assertEquals(listOf("src/B.kt"), workspace.list())
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesParentTraversal() {
        store().read("../outside.txt")
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesAbsolutePaths() {
        store().write("/tmp/outside.txt", "no")
    }

    @Test
    fun permissionModesAreEnforced() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = NativePreferences(context)
        preferences.clearAlwaysAllowed()
        preferences.setPermissionMode("ask")
        assertTrue(AgentPermissions(preferences).decide("write").requiresApproval)
        preferences.setPermissionMode("auto-accept-edits")
        assertTrue(AgentPermissions(preferences).decide("write").allowed)
        preferences.setPermissionMode("plan")
        assertFalse(AgentPermissions(preferences).decide("write").allowed)
        assertFalse(AgentPermissions(preferences).decide("shell").requiresApproval)
    }
}
