// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// Command handling is data-only and does not define screen geometry.
package com.gratis.app.data

data class NativeSlashCommandResult(
    val text: String,
    val action: String? = null
)

// Local-only slash commands. These never send command text to a remote model.
object NativeSlashCommands {
    private const val HELP =
        "Available commands: /help (show commands), /model (provider readiness), " +
        "/memory (saved context), /plan (enable plan mode), /clear (start a new chat)."

    fun execute(
        input: String,
        preferences: NativePreferences,
        hasProviderKey: (String) -> Boolean
    ): NativeSlashCommandResult? {
        val raw = input.trim()
        if (!raw.startsWith("/")) return null
        val command = raw.substringBefore(' ').lowercase()
        return when (command) {
            "/help" -> NativeSlashCommandResult(HELP)
            "/plan" -> {
                preferences.setPermissionMode("plan")
                NativeSlashCommandResult("Plan mode is enabled. Gratis will describe workspace changes before applying them.")
            }
            "/model" -> {
                val selectedProvider = ProviderCatalog.find(preferences.selectedProvider())
                val lines = ProviderCatalog.providers.map { provider ->
                    val status = if (hasProviderKey(provider.id)) "ready" else "not ready"
                    val selected = if (provider.id == selectedProvider?.id) {
                        " · selected model: ${preferences.selectedModel()}"
                    } else ""
                    "${provider.label}: $status$selected"
                }
                NativeSlashCommandResult("Models and providers:\n" + lines.joinToString("\n"))
            }
            "/memory" -> {
                val project = preferences.projectMemory().trim()
                val instructions = preferences.instructions().trim()
                if (project.isBlank() && instructions.isBlank()) {
                    NativeSlashCommandResult(
                        "Gratis remembers nothing yet. Add project memory or custom instructions in Settings."
                    )
                } else {
                    val parts = mutableListOf<String>()
                    if (project.isNotBlank()) parts += "Project memory: ${short(project)}"
                    if (instructions.isNotBlank()) parts += "Custom instructions: ${short(instructions)}"
                    NativeSlashCommandResult("What Gratis remembers:\n" + parts.joinToString("\n"))
                }
            }
            "/clear" -> NativeSlashCommandResult("Starting a new chat.", action = "clear-chat")
            else -> NativeSlashCommandResult(
                "There is no command called \"$command\" in Gratis. $HELP"
            )
        }
    }

    private fun short(value: String): String =
        value.replace(Regex("\\s+"), " ").take(120).let { if (value.length > 120) "$it..." else it }
}
