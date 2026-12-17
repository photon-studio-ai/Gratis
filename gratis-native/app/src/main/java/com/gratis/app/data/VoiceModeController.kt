package com.gratis.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The four honest states of the live voice mode. Nothing is drawn from a state this enum cannot name:
 * the panel is listening, the words are on their way to the AI, the AI is speaking, or speech input is
 * not available on this device at all.
 */
enum class VoicePhase { LISTENING, THINKING, SPEAKING, UNAVAILABLE }

/**
 * The live conversation loop behind the right-hand white disc: listen, send what was said, speak the
 * reply, listen again - one recogniser session per turn, no timers and no invented audio.
 *
 * The controller owns no microphone and no speaker of its own; [VoiceController] does the real work.
 * This class only sequences it and publishes the phase the panel draws, which keeps the two features
 * apart: the grey mic is dictation into the composer, this is a conversation.
 */
class VoiceModeController(
    private val voice: VoiceController,
    private val onUserSaid: (String) -> Unit
) {
    /** True while the voice panel is on screen and the loop is allowed to run. */
    var open by mutableStateOf(false)
        private set

    var phase by mutableStateOf(VoicePhase.LISTENING)
        private set

    /** What the device heard, partial first and then the final segment. */
    var heard by mutableStateOf("")
        private set

    /** The assistant's answer, once it has been handed over by [deliverReply]. */
    var reply by mutableStateOf("")
        private set

    /** A plain sentence for the panel when speech input cannot run. */
    var error by mutableStateOf("")
        private set

    /** True between "the user finished a sentence" and "the reply has been handed to us". */
    var awaitingReply by mutableStateOf(false)
        private set

    /** The live microphone level, straight from the recogniser that is actually running. */
    val wave: FloatArray get() = voice.wave

    /** Open the panel and start listening. Calling it again while open changes nothing. */
    fun open() {
        if (open) return
        open = true
        heard = ""
        reply = ""
        error = ""
        awaitingReply = false
        listen()
    }

    /** Close the panel: stop the microphone, stop the voice, and let no late callback restart it. */
    fun close() {
        open = false
        awaitingReply = false
        phase = VoicePhase.LISTENING
        voice.cancelDictation()
        voice.stopSpeaking()
    }

    /**
     * Hand the assistant's answer to the voice. Only accepted while the panel is open and a sentence is
     * actually waiting for it, so a reply that arrives after the owner closed the panel is not spoken to
     * an empty room.
     */
    fun deliverReply(text: String) {
        if (!open || !awaitingReply) return
        awaitingReply = false
        reply = text
        phase = VoicePhase.SPEAKING
        // The reply ends this turn, so any half-heard fragment still in the recogniser is thrown away
        // rather than arriving later as a second message.
        voice.cancelDictation()
        // The loop closes here: when the voice finishes, listen again. The callback runs on the main
        // thread and is skipped if the panel was closed while the sentence was being spoken.
        voice.speak(text) {
            if (open) listen()
        }
    }

    /** Try the microphone again after an error, without losing what is already on screen. */
    fun retry() {
        if (!open) return
        error = ""
        listen()
    }

    private fun listen() {
        phase = VoicePhase.LISTENING
        if (!voice.isRecognitionAvailable()) {
            error = VoiceController.SPEECH_UNAVAILABLE_MESSAGE
            phase = VoicePhase.UNAVAILABLE
            return
        }
        val started = voice.startDictation(
            onPartial = { heard = it },
            onSegment = { text ->
                // A segment can land after the panel closed; it must not send a message then.
                if (open && text.isNotBlank()) {
                    heard = text
                    awaitingReply = true
                    phase = VoicePhase.THINKING
                    // ONE TURN, ONE SENTENCE: stop the continuous dictation here, or the engine would
                    // restart and send a second message while the AI is still answering the first.
                    voice.stopDictation()
                    onUserSaid(text)
                }
            },
            onFailure = { message ->
                if (open) {
                    error = message
                    phase = VoicePhase.UNAVAILABLE
                }
            }
        )
        if (!started && open) {
            if (error.isBlank()) error = VoiceController.SPEECH_UNAVAILABLE_MESSAGE
            phase = VoicePhase.UNAVAILABLE
        }
    }
}
