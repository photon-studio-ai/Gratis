package com.gratis.app

// Offline demo model checks. No screen is needed: these pin the fixed answer text, the word-by-word
// stream, its cancel path, and the keyless provider test. Nothing here opens a socket or a mock.
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.EncryptedValue
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.OfflineResponder
import com.gratis.app.data.OfflineStream
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.ProviderTestResult
import com.gratis.app.data.SecretCipher
import com.gratis.app.data.SecureKeyStore
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineDemoTest {

    private val haikuPrompt = "write a haiku about rain"
    private val codePrompt = "write python code for a calculator"
    // No "haiku", "code", "python" or "calculator" word, so this one gets the default answer.
    private val plainPrompt = "explain recursion in simple words"

    @Test
    fun haikuAnswerHasExactlyThreeLines() {
        val lines = OfflineResponder.script(haikuPrompt).trimEnd().lines()
        assertEquals("a haiku is exactly three lines", 3, lines.size)
        lines.forEach { line -> assertTrue("a haiku line is empty: '$line'", line.isNotBlank()) }
    }

    @Test
    fun codeAnswerWrapsALongPythonBlockAndShowsInlineCode() {
        val script = OfflineResponder.script(codePrompt)
        val lines = script.lines()
        val opening = lines.indexOfFirst { it.trim() == "```python" }
        assertTrue("the python block must open on its own ```python line", opening >= 0)
        val closing = lines.withIndex().drop(opening + 1).firstOrNull { it.value.trim() == "```" }?.index ?: -1
        assertTrue("the python block must be closed", closing > opening)
        val bodyLines = closing - opening - 1
        assertTrue("the python block is only $bodyLines lines long", bodyLines >= 20)

        // Inline code lives in the closing sentence, outside the fence.
        val afterFence = lines.drop(closing + 1).joinToString("\n")
        assertTrue(
            "the closing sentence must show inline code: '$afterFence'",
            Regex("`[^`\n]+`").containsMatchIn(afterFence)
        )
    }

    @Test
    fun defaultAnswerHasTwoParagraphsThreeBulletsAndOneBoldWord() {
        val script = OfflineResponder.script(plainPrompt).trim()
        val paragraphs = script.split(Regex("\n\\s*\n")).map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals("the default answer is two paragraphs", 2, paragraphs.size)

        val bullets = script.lines().map { it.trim() }.filter { it.startsWith("- ") }
        assertEquals("the bullet list has three lines", 3, bullets.size)
        bullets.forEach { bullet ->
            assertTrue("a bullet has no text: '$bullet'", bullet.removePrefix("- ").isNotBlank())
        }

        assertEquals("exactly one bold word is allowed", 2, script.split("**").size - 1)
    }

    @Test
    fun theSamePromptAlwaysGivesTheSameAnswer() {
        assertEquals(OfflineResponder.script(haikuPrompt), OfflineResponder.script(haikuPrompt))
        assertEquals(OfflineResponder.script(codePrompt), OfflineResponder.script(codePrompt))
        assertEquals(OfflineResponder.script(plainPrompt), OfflineResponder.script(plainPrompt))
        assertNotNull(OfflineResponder.script(""))
        assertTrue(
            "two different prompts must not share one answer",
            OfflineResponder.script(haikuPrompt) != OfflineResponder.script(codePrompt)
        )
    }

    @Test
    fun streamingHandsBackTheAnswerWordByWord() {
        val words = Collections.synchronizedList(mutableListOf<String>())
        val completions = AtomicInteger(0)
        val done = CountDownLatch(1)
        // A synchronous schedule drives the whole answer inside start(), which is what makes the
        // word-by-word count checkable without a timer.
        val run = OfflineStream(delayMs = 1L, schedule = { _, action -> action() })
            .start(plainPrompt, { word -> words.add(word) }, {
                completions.incrementAndGet()
                done.countDown()
            })
        assertTrue("the stream never completed", done.await(5, TimeUnit.SECONDS))
        assertNotNull(run)

        assertTrue("a word-by-word stream needs more than three words, got ${words.size}", words.size > 3)
        assertEquals(
            "the words must rebuild the answer",
            singleSpaced(OfflineResponder.script(plainPrompt)),
            singleSpaced(words.joinToString(" "))
        )
        assertEquals("onComplete must fire exactly once", 1, completions.get())
    }

    @Test
    fun cancellingStopsTheStreamAfterTheFirstWord() {
        val words = Collections.synchronizedList(mutableListOf<String>())
        val completions = AtomicInteger(0)
        val firstWord = CountDownLatch(1)
        // A real one-shot timer, not a synchronous schedule: a synchronous schedule finishes the whole
        // answer inside start(), so no cancel could ever come first and the test would prove nothing.
        val timer = Executors.newSingleThreadScheduledExecutor()
        try {
            val run = OfflineStream(delayMs = 20L, schedule = { delay, action ->
                timer.schedule(Runnable { action() }, delay, TimeUnit.MILLISECONDS)
            }).start(plainPrompt, { word ->
                words.add(word)
                firstWord.countDown()
            }, { completions.incrementAndGet() })

            assertTrue("no first word arrived", firstWord.await(5, TimeUnit.SECONDS))
            run.cancel()
            val deliveredAtCancel = words.size
            assertTrue("the first word must be delivered", deliveredAtCancel >= 1)

            // Several more ticks fire in this window if the cancel did not take effect.
            Thread.sleep(300)
            assertEquals("a cancelled stream must not deliver more words", deliveredAtCancel, words.size)
            assertEquals("a cancelled stream must not report completion", 0, completions.get())
        } finally {
            timer.shutdownNow()
        }
    }

    @Test
    fun offlineProviderTestsOkWithoutAnySavedKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_preferences").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        // A plain local cipher keeps the keystore off the Android Keystore; no key is saved anyway.
        val keys = SecureKeyStore(context, OfflineTestCipher)
        val io = Executors.newSingleThreadExecutor()
        try {
            val client = ProviderClient(keys = keys, io = io, callbacks = Executor { it.run() })
            val answer = AtomicReference<ProviderTestResult?>()
            val done = CountDownLatch(1)
            client.test(ProviderCatalog.OFFLINE_PROVIDER) { result ->
                answer.set(result)
                done.countDown()
            }
            assertTrue("the offline provider test did not finish", done.await(5, TimeUnit.SECONDS))
            // requireNotNull, not assertNotNull: a JUnit assert gives Kotlin no smart cast, so the
            // nullable receiver would not compile for the three reads below it.
            val outcome = requireNotNull(answer.get()) { "the offline provider test returned nothing" }
            assertTrue("the offline provider must report ok: ${outcome.message}", outcome.ok)
            val message = outcome.message.lowercase()
            assertTrue("the message must mention a key: ${outcome.message}", message.contains("key"))
            assertTrue(
                "the message must say no key is needed: ${outcome.message}",
                message.contains("no ") || message.contains("without")
            )
        } finally {
            io.shutdownNow()
        }
    }

    @Test
    fun aFreshPreferenceStoreStartsOnTheOfflineModel() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_preferences", Context.MODE_PRIVATE).edit().clear().commit()
        val preferences = NativePreferences(context)
        assertEquals(ProviderCatalog.OFFLINE_PROVIDER, preferences.selectedProvider())
        assertEquals(ProviderCatalog.OFFLINE_MODEL, preferences.selectedModel())
        assertEquals("gratis", preferences.selectedProvider())
        assertEquals("gratis-1", preferences.selectedModel())
        assertEquals(
            "the default pair must have a real display name",
            "Gratis 1",
            ProviderCatalog.displayName(preferences.selectedProvider(), preferences.selectedModel())
        )
    }

    private fun singleSpaced(text: String): String =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    private object OfflineTestCipher : SecretCipher {
        override fun encrypt(plain: ByteArray): EncryptedValue =
            EncryptedValue(byteArrayOf(7), plain.map { (it.toInt() xor 0x5a).toByte() }.toByteArray())

        override fun decrypt(value: EncryptedValue): ByteArray =
            value.ciphertext.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    }
}