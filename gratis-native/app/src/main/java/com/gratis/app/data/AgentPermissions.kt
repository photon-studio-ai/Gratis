package com.gratis.app.data

data class PermissionDecision(
    val allowed: Boolean,
    val requiresApproval: Boolean,
    val message: String
)

// Applies the saved Ask first / Auto-accept edits / Plan policy to workspace actions.
class AgentPermissions(private val preferences: NativePreferences) {
    fun decide(kind: String): PermissionDecision {
        if (kind == "shell" || kind == "javascript") {
            return PermissionDecision(
                allowed = false,
                requiresApproval = false,
                message = "Real shell commands and unrestricted code execution are not available in this Android build."
            )
        }
        if (kind !in SUPPORTED_KINDS) {
            return PermissionDecision(false, false, "That workspace action is not supported.")
        }
        return when {
            preferences.permissionMode() == "plan" && kind in EDIT_KINDS ->
                PermissionDecision(false, false, "Plan mode is on. Gratis will describe changes without applying them.")
            preferences.permissionMode() == "plan" && kind == "read" ->
                PermissionDecision(true, false, "Plan mode allows reading workspace files.")
            preferences.alwaysAllowed().contains(kind) ->
                PermissionDecision(true, false, "You chose Always allow for this action.")
            preferences.permissionMode() == "auto-accept-edits" && kind in EDIT_KINDS ->
                PermissionDecision(true, false, "Auto-accept edits is on.")
            else ->
                PermissionDecision(false, true, "Ask first is on. Approval is needed before this action.")
        }
    }

    companion object {
        private val SUPPORTED_KINDS = setOf("read", "edit", "write")
        private val EDIT_KINDS = setOf("edit", "write")
    }
}
