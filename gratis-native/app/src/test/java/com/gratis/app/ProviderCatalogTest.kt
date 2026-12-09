package com.gratis.app

import com.gratis.app.data.ProviderCatalog
import com.gratis.app.data.SecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ProviderCatalogTest {
    @Test
    fun exposesExactlyTheSupportedProvidersAndConfiguredModels() {
        assertEquals(SecureKeyStore.SUPPORTED_PROVIDERS, ProviderCatalog.providers.map { it.id }.toSet())
        assertEquals("the offline demo sits on top of the three keyed providers", 4, ProviderCatalog.providers.size)
        assertEquals("gratis", ProviderCatalog.OFFLINE_PROVIDER)
        assertEquals("gratis-1", ProviderCatalog.OFFLINE_MODEL)
        // The offline demo is the first entry: it needs no key, so it must also be the default choice.
        val first = ProviderCatalog.providers.first()
        assertEquals(ProviderCatalog.OFFLINE_PROVIDER, first.id)
        assertEquals("Gratis", first.label)
        assertEquals("the offline provider has no endpoint by design", "", first.endpoint)
        assertEquals(listOf(ProviderCatalog.OFFLINE_MODEL), first.models)
        assertNotNull(ProviderCatalog.find("gratis"))
        assertNotNull(ProviderCatalog.find("gemini"))
        assertNotNull(ProviderCatalog.find("openrouter"))
        assertNotNull(ProviderCatalog.find("nvidia"))
        assertEquals(null, ProviderCatalog.find("unsupported"))
        assertEquals("https://generativelanguage.googleapis.com", ProviderCatalog.find("gemini")?.endpoint)
    }
    @Test
    fun modelOptionsExposeExactDisplayNamesAndProviderSubtitles() {
        assertEquals("six keyed models plus the offline demo", 7, ProviderCatalog.modelOptions.size)
        assertEquals(
            listOf(
                "Gratis 1",
                "Gemini 2.0 Flash", "Gemini 2.5 Pro", "GPT-4o mini",
                "Gemini 2.0 Flash 001", "Llama 3.1 8B Instruct", "Nemotron 3.1"
            ),
            ProviderCatalog.modelOptions.map { it.displayName }
        )
        assertEquals(
            listOf("Offline demo", "Gemini", "Gemini", "OpenRouter", "OpenRouter", "NVIDIA", "NVIDIA"),
            ProviderCatalog.modelOptions.map { it.subtitle }
        )
        val offline = ProviderCatalog.modelOptions.first()
        assertEquals("gratis-1", offline.id)
        assertEquals("gratis", offline.provider)
        assertEquals(ProviderCatalog.OFFLINE_MODEL, offline.id)
        assertEquals(ProviderCatalog.OFFLINE_PROVIDER, offline.provider)
    }

}