package com.gratis.app.data

data class WorkspaceToolCall(
    val action: String,
    val path: String = "",
    val content: String = "",
    val find: String = "",
    val replacement: String = "",
    val query: String = "",
    val replaceAll: Boolean = false
)

data class WorkspaceToolResult(
    val success: Boolean,
    val approvalRequired: Boolean = false,
    val message: String,
    val output: String = ""
)

// Safe workspace tools. No shell or arbitrary code execution is exposed.
class WorkspaceToolExecutor(
    private val workspace: WorkspaceStore,
    private val permissions: AgentPermissions
) {
    fun execute(call: WorkspaceToolCall, approvedOnce: Boolean = false): WorkspaceToolResult {
        val kind = when (call.action) {
            "read", "list", "search" -> "read"
            "write" -> "write"
            "edit" -> "edit"
            else -> return WorkspaceToolResult(false, message = "That workspace tool is not supported.")
        }
        val decision = permissions.decide(kind)
        if (!decision.allowed) {
            if (!decision.requiresApproval) {
                return WorkspaceToolResult(false, message = decision.message)
            }
            if (!approvedOnce) {
                return WorkspaceToolResult(
                    success = false,
                    approvalRequired = true,
                    message = "Approval needed: ${decision.message}"
                )
            }
        }
        return try {
            val output = when (call.action) {
                "read" -> workspace.read(call.path)
                "list" -> workspace.list(call.path).joinToString("\n")
                "search" -> workspace.search(call.query).joinToString("\n") {
                    "${it.path}:${it.lineNumber}: ${it.line}"
                }
                "write" -> "Wrote ${workspace.write(call.path, call.content)} characters."
                "edit" -> "Updated ${workspace.edit(call.path, call.find, call.replacement, call.replaceAll)} occurrence(s)."
                else -> ""
            }
            WorkspaceToolResult(true, message = "Workspace action completed.", output = output)
        } catch (e: Exception) {
            WorkspaceToolResult(false, message = e.message ?: "Workspace action failed.")
        }
    }
}
