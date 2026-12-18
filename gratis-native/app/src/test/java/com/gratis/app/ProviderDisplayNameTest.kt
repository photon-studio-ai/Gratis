package com.gratis.app

import com.gratis.app.data.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The model sheet must always show the explicit name from the catalogue table.
// Nothing may build a model name out of the raw id, so these tests pin the table and the fallback.
class ProviderDisplayNameTest {

    private val catalog = listOf(
        Triple("gratis", "gratis-1", "Gratis 1"),
        Triple("gemini", "gemini-2.0-flash", "Gratis 2 Fast"),
        Triple("gemini", "gemini-2.5-pro", "Gratis 2 Deep"),
        Triple("openrouter", "openai/gpt-4o-mini", "Gratis 3 Chat"),
        Triple("openrouter", "google/gemini-2.0-flash-001", "Gratis 3 Flash"),
        Triple("nvidia", "meta/llama-3.1-8b-instruct", "Gratis 4 Lean"),
        Triple("nvidia", "nvidia/llama-3.1-nemotron", "Gratis 4 Pro")
    )

    @Test
    fun exactModelDisplayNames() {
        assertEquals("Gratis 1", ProviderCatalog.modelOption("gratis", "gratis-1")!!.displayName)
        assertEquals("Gratis 1", ProviderCatalog.displayName("gratis", "gratis-1"))
        assertEquals("Gratis 2 Fast", ProviderCatalog.modelOption("gemini", "gemini-2.0-flash")!!.displayName)
        assertEquals("Gratis 2 Deep", ProviderCatalog.modelOption("gemini", "gemini-2.5-pro")!!.displayName)
        assertEquals("Gratis 3 Chat", ProviderCatalog.modelOption("openrouter", "openai/gpt-4o-mini")!!.displayName)
        assertEquals(
            "Gratis 3 Flash",
            ProviderCatalog.modelOption("openrouter", "google/gemini-2.0-flash-001")!!.displayName
        )
        assertEquals(
            "Gratis 4 Lean",
            ProviderCatalog.modelOption("nvidia", "meta/llama-3.1-8b-instruct")!!.displayName
        )
        assertEquals(
            "Gratis 4 Pro",
            ProviderCatalog.modelOption("nvidia", "nvidia/llama-3.1-nemotron")!!.displayName
        )
        assertEquals(7, ProviderCatalog.modelOptions.size)
    }

    @Test
    fun subtitleNamesTheKeyTheModelNeeds() {
        assertEquals("Built in · works offline", ProviderCatalog.modelOption("gratis", "gratis-1")!!.subtitle)
        assertEquals("Google key · quick replies", ProviderCatalog.modelOption("gemini", "gemini-2.0-flash")!!.subtitle)
        assertEquals("Google key · deeper reasoning", ProviderCatalog.modelOption("gemini", "gemini-2.5-pro")!!.subtitle)
        assertEquals(
            "OpenRouter key · general chat",
            ProviderCatalog.modelOption("openrouter", "openai/gpt-4o-mini")!!.subtitle
        )
        assertEquals(
            "OpenRouter key · fast and cheap",
            ProviderCatalog.modelOption("openrouter", "google/gemini-2.0-flash-001")!!.subtitle
        )
        assertEquals(
            "NVIDIA key · small and lean",
            ProviderCatalog.modelOption("nvidia", "meta/llama-3.1-8b-instruct")!!.subtitle
        )
        assertEquals(
            "NVIDIA key · long context",
            ProviderCatalog.modelOption("nvidia", "nvidia/llama-3.1-nemotron")!!.subtitle
        )
    }

    @Test
    fun noModelNameIsDerivedFromTheId() {
        catalog.forEach { (provider, id, expected) ->
            val option = ProviderCatalog.modelOption(provider, id)
            assertNotNull("missing catalogue entry for $provider / $id", option)
            val name = option!!.displayName
            assertNotEquals("the display name must not be the raw id", id, name)
            assertNotEquals(
                "the display name must not be the id with its separators turned into spaces",
                id.replace('/', ' ').replace('-', ' '),
                name
            )
            assertFalse("the display name must not keep a path separator: $name", name.contains('/'))
            assertFalse("the display name must not be empty", name.isEmpty())
            assertEquals("$provider / $id uses the wrong display name", expected, name)
        }
    }

    @Test
    fun everyOptionPairsWithARealProviderAndModelEntry() {
        ProviderCatalog.modelOptions.forEach { option ->
            val provider = ProviderCatalog.find(option.provider)
            assertNotNull("no provider entry for '${option.provider}'", provider)
            assertTrue(
                "'${option.id}' is missing from ${option.provider}.models",
                provider!!.models.contains(option.id)
            )
            // The subtitle is a role, not the provider label: "Built in · works offline" on the demo card
            // and a key role on every keyed card, so it must never be empty.
            assertTrue(
                "the card subtitle must not be empty",
                option.subtitle.isNotEmpty()
            )
            assertEquals(
                "displayName(provider, id) must return the table value",
                option.displayName,
                ProviderCatalog.displayName(option.provider, option.id)
            )
        }
        assertEquals(listOf("Gratis", "Gemini", "OpenRouter", "NVIDIA"), ProviderCatalog.providers.map { it.label })
        assertEquals("Gratis 1", ProviderCatalog.displayName("gratis", "gratis-1"))
        assertEquals("unknown-model", ProviderCatalog.displayName("gemini", "unknown-model"))
        assertEquals("unknown-model", ProviderCatalog.displayName("unsupported", "unknown-model"))
    }
}