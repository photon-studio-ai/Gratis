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
class ChatRepositoryUpdateTest {
    @Test
    fun updatesPartialAssistantMessageDuringStreaming() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("gratis_native_chats", Context.MODE_PRIVATE).edit().clear().commit()
        val repository = ChatRepository(context)
        val chat = repository.create()
        val message = repository.addMessage(chat.id, "assistant", "")
        repository.updateMessageText(chat.id, message.id, "partial")
        assertEquals("partial", repository.get(chat.id)?.messages?.single()?.text)
    }
}
