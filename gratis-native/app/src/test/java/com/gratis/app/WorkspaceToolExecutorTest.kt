package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.AgentPermissions
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.WorkspaceStore
import com.gratis.app.data.WorkspaceToolCall
import com.gratis.app.data.WorkspaceToolExecutor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkspaceToolExecutorTest {
    @Test
    fun askFirstRequiresApprovalAndApprovedCallRuns() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val workspace = WorkspaceStore(context)
        workspace.clear()
        val preferences = NativePreferences(context)
        preferences.clearAlwaysAllowed()
        preferences.setPermissionMode("ask")
        val tools = WorkspaceToolExecutor(workspace, AgentPermissions(preferences))
        val call = WorkspaceToolCall(action = "write", path = "hello.txt", content = "hello")
        assertTrue(tools.execute(call).approvalRequired)
        assertTrue(tools.execute(call, approvedOnce = true).success)
        assertTrue(workspace.read("hello.txt") == "hello")
    }

    @Test
    fun planModeAndUnsupportedShellAreRefused() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = NativePreferences(context)
        preferences.setPermissionMode("plan")
        val workspace = WorkspaceStore(context)
        workspace.clear()
        workspace.write("readme.txt", "safe to read")
        val tools = WorkspaceToolExecutor(workspace, AgentPermissions(preferences))
        assertTrue(tools.execute(WorkspaceToolCall(action = "read", path = "readme.txt")).success)
        val planned = WorkspaceToolCall(action = "write", path = "blocked", content = "x")
        assertFalse(tools.execute(planned).success)
        assertFalse(tools.execute(planned, approvedOnce = true).success)
        assertFalse(tools.execute(WorkspaceToolCall(action = "shell", content = "rm -rf")).success)
    }
}
