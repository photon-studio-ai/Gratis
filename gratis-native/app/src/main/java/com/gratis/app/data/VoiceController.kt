package com.gratis.app.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Kept for source compatibility with the old composer tests; the live input no longer uses it. */
enum class VoiceInputMode { IDLE, RECORDING, TRANSCRIBING }

/**
 * SPEECH OUTPUT ONLY.
 *
 * The microphone now belongs to exactly one place, `ui/VoiceComposer.kt`, which owns its own
 * SpeechRecognizer. The old dictation engine was deleted so two parts of the app can never hold the
 * microphone at the same time. What remains here is the text-to-speech used by "Read aloud"; it never
 * records anything.
 */
class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var done: (() -> Unit)? = null
    private var currentId: String? = null
    private var seq = 0L

    // Stubs for the removed input API, so any stale reference stays inert instead of grabbing a mic.
    var mode by mutableStateOf(VoiceInputMode.IDLE)
        private set
    var live by mutableStateOf("")
        private set
    var level by mutableStateOf(0f)
        private set
    var error by mutableStateOf("")
        private set

    fun isRecognitionAvailable(): Boolean = false
    fun start(onResult: (String, Boolean) -> Unit, onError: (String) -> Unit): Boolean {
        error = "Microphone input is handled by the composer."
        return false
    }

    fun stop(send: Boolean = false) = Unit
    fun cancel() = Unit

    private val progress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = complete(utteranceId)
        override fun onError(utteranceId: String?) = complete(utteranceId)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = complete(utteranceId)
    }

    fun speak(text: String, onDone: () -> Unit = {}) {
        val engine = tts
        if (text.isBlank() || !ready || engine == null) {
            mainHandler.post { onDone() }
            return
        }
        val id = "gratis-speak-" + (++seq)
        currentId = id
        done = onDone
        val queued = try {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (queued != TextToSpeech.SUCCESS) {
            val pending = done
            done = null
            currentId = null
            mainHandler.post { pending?.invoke() }
        }
    }

    fun stopSpeaking() {
        val pending = done
        done = null
        currentId = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (pending != null) mainHandler.post { pending() }
    }

    private fun complete(utteranceId: String?) {
        if (utteranceId == null || utteranceId != currentId) return
        val pending = done ?: return
        done = null
        currentId = null
        mainHandler.post { pending() }
    }

    fun release() {
        stopSpeaking()
        mainHandler.removeCallbacksAndMessages(null)
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ready = false
    }

    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        val engine = tts
        if (ready && engine != null) {
            engine.language = Locale.getDefault()
            engine.setSpeechRate(0.92f)
            engine.setPitch(1.0f)
            engine.setOnUtteranceProgressListener(progress)
        }
    }

    companion object {
        const val SPEECH_UNAVAILABLE_MESSAGE = "Speech recognition is not available on this device."
        const val WAVE_BARS = 32
    }
}
