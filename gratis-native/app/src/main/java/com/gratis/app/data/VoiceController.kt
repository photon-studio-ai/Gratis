package com.gratis.app.data

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

// Explicit user-triggered Android speech input and spoken replies.
//
// THE RECORDING STATE LIVES HERE, AND IT IS THE ONLY SOURCE OF IT. References 15 and 16
// (study/screenshots/15-dictation-recording-dark.jpg and 16-dictation-keyboard-dark.jpg) show a whole
// recording row - cancel disc, live waveform, stop disc - replacing the composer while dictation runs.
// A row like that may only be drawn from state that is real, so `recording` and `wave` are published
// here, straight from SpeechRecognizer's own callbacks, and the composer reads them. Before this, the
// only visible change while dictating was an icon tint swap on one 36 dp disc (ui/VoiceControls.kt),
// because nothing outside that disc could know that listening had started.
//
// THE WAVEFORM IS REAL AMPLITUDE, NOT AN ANIMATION. Android's RecognitionListener.onRmsChanged reports
// the actual RMS level of the microphone buffer, and this class ignores nothing any more: each report is
// normalised to 0..1, smoothed, and pushed into a 32-slot history. There is no timer and no random
// number anywhere in this file - if nothing is being said, onRmsChanged reports a low level and the bars
// stay short. If a device's recogniser never calls onRmsChanged, the bars stay at their resting height,
// which is the honest picture of "unknown amplitude" rather than a fake dance.
class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private val lastLevel = FloatArray(WAVE_BARS)

    /** True from the moment the recogniser accepts startListening until it ends, fails or is cancelled. */
    var recording by mutableStateOf(false)
        private set

    /**
     * The last [WAVE_BARS] real amplitude samples, oldest first, each 0f..1f. Replaced rather than mutated
     * so Compose sees the new value. Read inside a draw scope by the waveform, so a new sample repaints
     * only the bars.
     */
    var wave by mutableStateOf(FloatArray(WAVE_BARS))
        private set

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(onText: (String) -> Unit, onFailure: (String) -> Unit): Boolean {
        if (!isRecognitionAvailable()) {
            onFailure("Speech recognition is not available on this device.")
            return false
        }
        cancelListening()
        return try {
            val speech = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = speech
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    recording = true
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    // Real microphone level. The old LINEAR map pinned to 1 as soon as rmsdB reached
                    // 10 dB, so while the owner SPOKE every bar sat at the same full height and the
                    // waveform looked FROZEN - which is exactly what he reported: "when I speak the
                    // moving thing stops". A soft curve never saturates:
                    //   rmsdB -2 -> 0.00, 0 -> 0.22, 5 -> 0.58, 10 -> 0.78, 20 -> 0.94
                    // so loud speech still swings the bars instead of clipping them flat.
                    val db = (rmsdB + 2f).coerceAtLeast(0f)
                    val level = 1f - kotlin.math.exp(-db / 8f)
                    pushLevel(level)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (text.isNullOrBlank()) onFailure("No speech was recognized.") else onText(text)
                    cancelListening()
                }
                override fun onError(error: Int) {
                    onFailure(errorMessage(error))
                    cancelListening()
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            speech.startListening(intent)
            // onReadyForSpeech normally flips `recording`, but not every implementation calls it. Setting
            // it here as well means the row appears as soon as the request is accepted; the callbacks
            // below are what end it.
            recording = true
            true
        } catch (_: Exception) {
            cancelListening()
            onFailure("Could not start speech recognition.")
            false
        }
    }

    /**
     * Finish dictation and keep the words. This asks the recogniser to stop capturing and deliver
     * onResults, which hands the transcript to the caller's onText. It does NOT destroy the recogniser,
     * because destroying it is what throws the pending result away - that is what [cancelListening] is for.
     */
    fun stopListening() {
        if (!recording) return
        recording = false
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            cancelListening()
        }
    }

    /** Throw the dictation away. The X disc in reference 15 does this. */
    fun cancelListening() {
        recognizer?.let {
            try { it.cancel() } catch (_: Exception) { }
            it.destroy()
        }
        recognizer = null
        recording = false
        lastLevel.fill(0f)
        wave = FloatArray(WAVE_BARS)
    }

    private fun pushLevel(level: Float) {
        // A light smoothing pass so the bars read as a wave rather than as a row of flicking sticks. It
        // is still the measured level: 60 % of the new sample, 40 % of the previous one.
        val smoothed = level * 0.6f + lastLevel[WAVE_BARS - 1] * 0.4f
        for (i in 0 until WAVE_BARS - 1) lastLevel[i] = lastLevel[i + 1]
        lastLevel[WAVE_BARS - 1] = if (smoothed < 0.001f) 0f else smoothed
        wave = lastLevel.copyOf()
    }

    fun speak(text: String) {
        if (text.isNotBlank() && ttsReady) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "gratis-reply")
        }
    }

    fun stopSpeaking() {
        textToSpeech?.stop()
    }

    fun release() {
        cancelListening()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) textToSpeech?.language = Locale.getDefault()
    }

    private fun errorMessage(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognition was cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs a working network connection."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech was recognized."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Try again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was heard."
        else -> "Speech recognition failed. Try again."
    }

    companion object {
        /** Reference 15 and 16 both draw exactly 32 bars in the waveform. */
        const val WAVE_BARS = 32
    }
}
