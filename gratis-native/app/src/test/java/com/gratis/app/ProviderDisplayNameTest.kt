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
        Triple("gemini", "gemini-2.0-flash", "Gemini 2.0 Flash"),
        Triple("gemini", "gemini-2.5-pro", "Gemini 2.5 Pro"),
        Triple("openrouter", "openai/gpt-4o-mini", "GPT-4o mini"),
        Triple("openrouter", "google/gemini-2.0-flash-001", "Gemini 2.0 Flash 001"),
        Triple("nvidia", "meta/llama-3.1-8b-instruct", "Llama 3.1 8B Instruct"),
        Triple("nvidia", "nvidia/llama-3.1-nemotron", "Nemotron 3.1")
    )

    @Test
    fun exactModelDisplayNames() {
        assertEquals("Gratis 1", ProviderCatalog.modelOption("gratis", "gratis-1")!!.displayName)
        assertEquals("Gratis 1", ProviderCatalog.displayName("gratis", "gratis-1"))
        assertEquals("Gemini 2.0 Flash", ProviderCatalog.modelOption("gemini", "gemini-2.0-flash")!!.displayName)
        assertEquals("Gemini 2.5 Pro", ProviderCatalog.modelOption("gemini", "gemini-2.5-pro")!!.displayName)
        assertEquals("GPT-4o mini", ProviderCatalog.modelOption("openrouter", "openai/gpt-4o-mini")!!.displayName)
        assertEquals(
            "Gemini 2.0 Flash 001",
            ProviderCatalog.modelOption("openrouter", "google/gemini-2.0-flash-001")!!.displayName
        )
        assertEquals(
            "Llama 3.1 8B Instruct",
            ProviderCatalog.modelOption("nvidia", "meta/llama-3.1-8b-instruct")!!.displayName
        )
        assertEquals(
            "Nemotron 3.1",
            ProviderCatalog.modelOption("nvidia", "nvidia/llama-3.1-nemotron")!!.displayName
        )
        assertEquals(7, ProviderCatalog.modelOptions.size)
    }

    @Test
    fun subtitleIsTheProviderName() {
        assertEquals("Offline demo", ProviderCatalog.modelOption("gratis", "gratis-1")!!.subtitle)
        assertEquals("Gemini", ProviderCatalog.modelOption("gemini", "gemini-2.0-flash")!!.subtitle)
        assertEquals("Gemini", ProviderCatalog.modelOption("gemini", "gemini-2.5-pro")!!.subtitle)
        assertEquals("OpenRouter", ProviderCatalog.modelOption("openrouter", "openai/gpt-4o-mini")!!.subtitle)
        assertEquals(
            "OpenRouter",
            ProviderCatalog.modelOption("openrouter", "google/gemini-2.0-flash-001")!!.subtitle
        )
        assertEquals(
            "NVIDIA",
            ProviderCatalog.modelOption("nvidia", "meta/llama-3.1-8b-instruct")!!.subtitle
        )
        assertEquals("NVIDIA", ProviderCatalog.modelOption("nvidia", "nvidia/llama-3.1-nemotron")!!.subtitle)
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
            // The offline demo card is specified as "Gratis 1" over "Offline demo", so its subtitle is a
            // role rather than the provider label; every keyed provider still keeps label == subtitle.
            if (option.provider != ProviderCatalog.OFFLINE_PROVIDER) {
                assertEquals(
                    "the provider label and the card subtitle must agree",
                    provider.label,
                    option.subtitle
                )
            }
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