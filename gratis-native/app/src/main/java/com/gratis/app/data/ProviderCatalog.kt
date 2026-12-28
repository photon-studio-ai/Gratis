package com.gratis.app.data

data class ModelProvider(
    val id: String,
    val label: String,
    val endpoint: String,
    val models: List<String>
)

data class ModelOption(
    val id: String,
    val provider: String,
    val displayName: String,
    val subtitle: String,
    // ROUND 16 ITEM A (owner, 2026-12-28): the model sheet shows a small blue pill BADGE beside the
    // name (the key the model needs / "Offline") and the DESCRIPTION line under the name.
    val badge: String = "",
    val description: String = "",
)

// Provider metadata only; a model is not ready until its key is saved and tested.
object ProviderCatalog {
    // The offline demo model. It has no endpoint and no key on purpose: it answers from fixed text.
    const val OFFLINE_PROVIDER = "gratis"
    const val OFFLINE_MODEL = "gratis-1"

    val providers = listOf(
        ModelProvider(OFFLINE_PROVIDER, "Gratis", "", listOf(OFFLINE_MODEL)),
        ModelProvider("gemini", "Gemini", "https://generativelanguage.googleapis.com",
            listOf("gemini-2.0-flash", "gemini-2.5-pro")),
        ModelProvider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1",
            listOf("openai/gpt-4o-mini", "google/gemini-2.0-flash-001")),
        ModelProvider("nvidia", "NVIDIA", "https://integrate.api.nvidia.com/v1",
            listOf("meta/llama-3.1-8b-instruct", "nvidia/llama-3.1-nemotron"))
    )

    val modelOptions = listOf(
        ModelOption(OFFLINE_MODEL, OFFLINE_PROVIDER, "Gratis 1", "Built in · works offline",
            badge = "Offline", description = "Built in"),
        ModelOption("gemini-2.0-flash", "gemini", "Gratis 2 Fast", "Google key · quick replies",
            badge = "Google key", description = "Quick replies"),
        ModelOption("gemini-2.5-pro", "gemini", "Gratis 2 Deep", "Google key · deeper reasoning",
            badge = "Google key", description = "Deeper reasoning"),
        ModelOption("openai/gpt-4o-mini", "openrouter", "Gratis 3 Chat", "OpenRouter key · general chat",
            badge = "OpenRouter key", description = "General chat"),
        ModelOption("google/gemini-2.0-flash-001", "openrouter", "Gratis 3 Flash", "OpenRouter key · fast and cheap",
            badge = "OpenRouter key", description = "Fast and cheap"),
        ModelOption("meta/llama-3.1-8b-instruct", "nvidia", "Gratis 4 Lean", "NVIDIA key · small and lean",
            badge = "NVIDIA key", description = "Small and lean"),
        ModelOption("nvidia/llama-3.1-nemotron", "nvidia", "Gratis 4 Pro", "NVIDIA key · long context",
            badge = "NVIDIA key", description = "Long context")
    )

    fun modelOption(provider: String, id: String): ModelOption? =
        modelOptions.firstOrNull { it.provider == provider && it.id == id }

    // The one place a model name is turned into words. It is always the explicit `displayName` in the
    // table above; an unknown pair shows its raw id, and nothing is ever prettified or capitalised.
    fun displayName(provider: String, id: String): String =
        modelOption(provider, id)?.displayName ?: id

    fun find(id: String): ModelProvider? = providers.firstOrNull { it.id == id }
}
