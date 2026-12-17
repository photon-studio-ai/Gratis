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
import kotlin.math.pow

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
// THE WAVEFORM IS REAL AMPLITUDE, NOT AN ANIMATION - AND IT NO LONGER RUNS FLAT. Android's
// RecognitionListener.onRmsChanged reports the actual RMS level of the microphone buffer, and this class
// ignores nothing: each report is mapped to 0..1, auto-gained against a rolling peak, shaped and pushed
// into a 32-slot history. THE AUTO-GAIN IS THE FIX FOR "the mic still tops": the old map put everything
// from 8 to 25 dB inside a 0.78..0.94 band, so while the owner SPOKE every bar sat at the same height and
// the row read as frozen. Normalising each sample against the loudest recent one, then lifting the quiet
// ones with a gentle power curve, makes the bars follow the words again. There is still no timer and no
// random number anywhere in this file - the level, the gain and the fall are all driven by the samples
// themselves. If a device's recogniser never calls onRmsChanged, the bars stay at their resting height,
// which is the honest picture of "unknown amplitude" rather than a fake dance.
class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private val lastLevel = FloatArray(WAVE_BARS)

    /**
     * The rolling gain reference: the loudest level seen recently, decaying 10 % per callback so a
     * quieter voice is not displayed as if it were silence. Fixed scale cannot do this - speech from
     * 8 dB to 20 dB would share one band - so each sample is divided by this peak instead.
     */
    private var peak = 0f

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
        // This cancel also resets the gain and the history, so a new dictation starts from a clean peak
        // and an empty row instead of inheriting the last take's loudness or bars.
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
                    // A sample that arrives after the owner pressed stop (or after our own cancel) is
                    // not wanted: the row is closing, and letting a late loud sample land would paint
                    // one more full-height frame on the way out.
                    if (!recording) return
                    // Real microphone level, mapped LINEARLY IN dB and gated at the silence floor.
                    // Android documents rmsdB as "usually between -2 and 10 dB", with -2 dB being
                    // silence. The old map was an exponential, 1 - exp(-db / 8), which squeezed
                    // everything from 8 dB to 25 dB into 0.78..0.94: a narrow band at the top, so every
                    // bar looked the same height and the row read as frozen while he spoke. This map is
                    // straight, so a 3 dB louder syllable is a genuinely taller bar, and everything at
                    // or below 0 dB (room tone, breath) is exact silence rather than 0.22:
                    //
                    //   rmsdB     0     4     8    12    16    20+
                    //   level     0  0.22  0.44  0.67  0.89  1.00
                    //
                    // pushLevel() then auto-gains this against the recent peak, so the bars swing
                    // through the row instead of clipping flat at the top.
                    val aboveSilence = (rmsdB - SILENCE_DB).coerceIn(0f, LEVEL_SPAN_DB)
                    pushLevel(aboveSilence / LEVEL_SPAN_DB)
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
        // THE FALL. onRmsChanged stops being delivered as soon as the recogniser stops capturing, and
        // without this the row kept its last heights - a wall of full bars that looked frozen at the
        // moment the owner pressed stop. Two zero samples shrink the 0.75/0.25 blend to about a
        // sixteenth of its height (a 25 dp bar falls to about 6 dp), so if one more frame is drawn while
        // the row leaves it already looks at rest. The history is kept on purpose: cancelListening(),
        // which every result and error path reaches, clears it completely. There is no timer behind this
        // - it is two samples, pushed once, here.
        pushLevel(0f)
        pushLevel(0f)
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
        resetWave()
    }

    /**
     * Forget the gain and every bar. cancelListening() calls it, and startListening() calls
     * cancelListening() first, so a session can neither inherit the last take's peak nor leave a wall of
     * bars behind.
     */
    private fun resetWave() {
        peak = 0f
        lastLevel.fill(0f)
        wave = FloatArray(WAVE_BARS)
    }

    private fun pushLevel(level: Float) {
        val sample = level.coerceIn(0f, 1f)

        // ROLLING AUTO-GAIN. The reference is the loudest recent sample, decaying 10 % per callback so
        // it follows a quieter voice instead of holding the loud one forever. Dividing by it is what
        // turns a narrow dB band into the full 5..25 dp height: the loud end reaches 1.0 and every
        // syllable below it keeps its own height instead of sitting on a flat top line.
        peak = maxOf(sample, peak * PEAK_DECAY)
        val norm = if (peak < 0.02f) 0f else (sample / peak).coerceIn(0f, 1f)
        // Gentle presence curve, so quiet speech is still visible without flattening the loud end at 1.
        val shaped = if (norm < 0.01f) 0f else norm.pow(0.80f)

        // A LIGHT blend, 75 % new / 25 % previous, not the old 60/40: two neighbouring bars stay close
        // enough to read as one wave, but each sample keeps its own height instead of a flat top line.
        val smoothed = shaped * 0.75f + lastLevel[WAVE_BARS - 1] * 0.25f
        for (i in 0 until WAVE_BARS - 1) lastLevel[i] = lastLevel[i + 1]
        // A very low sample falls to 0 rather than sticking at the smallest visible height: silence
        // (level 0 from the dB gate) shrinks the blend by three quarters per sample until it is gone.
        lastLevel[WAVE_BARS - 1] = if (smoothed < 0.004f) 0f else smoothed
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

        /** The rolling gain reference forgets 10 % of its height per microphone callback. */
        private const val PEAK_DECAY = 0.90f

        /**
         * Speech starts here. 0 dB is the quietest level worth drawing as a bar: Android reports about
         * -2 dB for silence, and everything at or below 0 dB is room tone, so drawing it would put the
         * auto-gain in charge of a room and lift the row back to the top while nobody is speaking.
         */
        private const val SILENCE_DB = 0f

        /** How many dB above [SILENCE_DB] fill the full bar height: 0 dB -> 0, 18 dB -> 1. */
        private const val LEVEL_SPAN_DB = 18f
    }
}
