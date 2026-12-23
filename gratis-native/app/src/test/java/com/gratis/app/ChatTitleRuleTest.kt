// ITEM 4 (owner, 2026-12-23): THE TITLE IS A SHORT TOPIC, NOT THE RAW MESSAGE.
//
// "Title is a short topic, not the raw message: for now use 'Greeting' for hi/hello, otherwise the
// first 3 words."
//
// The rule lives in ChatRepository (the ONE place a new chat is named; the list row and the chat header
// both read that stored title), so it is checked here through the real repository.
package com.gratis.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatTitleRuleTest {
    private fun repository(): ChatRepository {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE).edit().clear().commit()
        var tick = 100L
        var id = 0
        return ChatRepository(context, now = { tick++ }, newId = { "id-${id++}" })
    }

    private fun titleFor(prompt: String): String {
        val store = repository()
        val chat = store.create()
        store.addMessage(chat.id, "user", prompt)
        return store.get(chat.id)!!.title
    }

    @Test
    fun item4HiAndHelloBecomeGreeting() {
        assertEquals("Greeting", titleFor("Hi"))
        assertEquals("Greeting", titleFor("hi"))
        assertEquals("Greeting", titleFor("Hello"))
        assertEquals("Greeting", titleFor("hello"))
        assertEquals("Greeting", titleFor("hello!"))
        assertEquals("Greeting", titleFor("Hi there, how are you?"))
        assertEquals("Greeting", titleFor("  Hello,  friend "))
    }

    @Test
    fun item4EverythingElseIsTheFirstThreeWords() {
        assertEquals("Write a haiku", titleFor("Write a haiku about rain"))
        assertEquals("explain recursion in", titleFor("explain recursion in simple words, please"))
        assertEquals("one two", titleFor("one two"))
        assertEquals("Sgngsigs", titleFor("Sgngsigs"))
        // A run of long words still respects the 30-character cap by dropping whole words.
        assertEquals(
            "extraordinarily complicated",
            titleFor("extraordinarily complicated internationalisation continues")
        )
        // The opening words are kept as typed (case preserved), and trailing punctuation is dropped.
        assertEquals("Plan the launch", titleFor("Plan the launch,"))
    }
}
