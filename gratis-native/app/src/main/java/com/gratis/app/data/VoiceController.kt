package com.gratis.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Date
import java.util.Locale

/** The three states of the voice composer, straight from the owner's Flutter reference. */
enum class VoiceInputMode { IDLE, RECORDING, TRANSCRIBING }

/**
 * The app's ONE microphone owner, rebuilt to the owner's `voice_composer_free.dart` flow.
 *
 * That file is Flutter, so it cannot be compiled into this Kotlin app; its BEHAVIOUR is what is translated
 * here, line for line in spirit:
 *   - ONE recogniser session per take, never a restart loop (the loops were what froze);
 *   - partial words are published live (`live`) while the user speaks;
 *   - stop -> TRANSCRIBING for ~700 ms while the recogniser delivers its cleaned final, then the text is
 *     handed to the composer;
 *   - if the recogniser ends by itself (long silence), the take finishes normally instead of dying;
 *   - the loudness (`level`, 0..1) is published for the waveform, which has its own clock and fades when
 *     reports stop, so the bars never freeze.
 *
 * This class also keeps text-to-speech (the read-aloud button and voice mode used it) because that is a
 * different feature, not a second microphone user.
 */
class VoiceController(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private var recognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = TextToSpeech(appContext, this)
    private var ttsReady = false
    private var lastUtteranceDone: (() -> Unit)? = null
    private var lastUtteranceId: String? = null
    private var utteranceSeq = 0L

    /** True while the recogniser is actually capturing. */
    var mode by mutableStateOf(VoiceInputMode.IDLE)
        private set

    /** The words the recogniser has heard so far in this take, live. */
    var live by mutableStateOf("")
        private set

    /** Microphone loudness normalised to 0..1, for the waveform only. */
    var level by mutableStateOf(0f)
        private set

    /** A plain sentence when speech input cannot run at all. */
    var error by mutableStateOf("")
        private set

    private var onResultSink: ((String, Boolean) -> Unit)? = null
    private var onErrorSink: ((String) -> Unit)? = null
    private var sendAfterStop = false
    private var finished = false
    private var takeStartedAt = 0L
    private val takeLog = StringBuilder()

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    /**
     * Start ONE take. The callback receives the final words and whether the user asked to send immediately.
     * A second call while recording is ignored, not stacked - two listeners on one microphone is exactly
     * the freezing the owner described.
     */
    fun start(onResult: (String, Boolean) -> Unit, onError: (String) -> Unit): Boolean {
        if (mode != VoiceInputMode.IDLE) return false
        error = ""
        live = ""
        level = 0f
        sendAfterStop = false
        finished = false
        takeStartedAt = SystemClock.elapsedRealtime()
        takeLog.setLength(0)
        logTake("start")
        if (!isRecognitionAvailable()) {
            error = SPEECH_UNAVAILABLE_MESSAGE
            onError(error)
            return false
        }
        onResultSink = onResult
        onErrorSink = onError
        mode = VoiceInputMode.RECORDING
        return launch()
    }

    /** Stop the take and deliver the text after the recogniser's final (at most 700 ms). */
    fun stop(send: Boolean = false) {
        if (mode != VoiceInputMode.RECORDING) return
        sendAfterStop = send
        logTake(if (send) "stop-send" else "stop")
        mode = VoiceInputMode.TRANSCRIBING
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            finish()
        }
        // The reference waits 700 ms for the cleaned-up final; if it does not arrive, the live text is used.
        mainHandler.postDelayed({ finish() }, TRANSCRIBE_WAIT_MS)
    }

    /** Throw the take away, as the X does in the reference. */
    fun cancel() {
        logTake("cancel")
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        mode = VoiceInputMode.IDLE
        live = ""
        level = 0f
        sendAfterStop = false
        onResultSink = null
        onErrorSink = null
        resetWave()
        publishTakeLog()
    }

    private fun launch(): Boolean {
        destroyRecognizer()
        return try {
            val speech = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = speech
            speech.setRecognitionListener(listener)
            speech.startListening(recognizerIntent())
            true
        } catch (_: Exception) {
            destroyRecognizer()
            error = SPEECH_UNAVAILABLE_MESSAGE
            onErrorSink?.invoke(error)
            mode = VoiceInputMode.IDLE
            false
        }
    }

    private fun recognizerIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // The reference asks for a five-minute take with a 20 s pause tolerance. Android's own extras
            // express the same intent: do not finalise merely because the speaker paused.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_500L)
        }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            logTake("ready")
            if (mode == VoiceInputMode.TRANSCRIBING) return
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // The reference maps the package's min/max sound level to 0..1. Android reports rmsdB, usually
            // -2 (silence) to 10 (loud); a fixed window does the same job without a second mic session.
            level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank() && mode == VoiceInputMode.RECORDING) {
                if (text != live) {
                    live = text
                    logTake("partial", text)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
            if (!text.isNullOrBlank()) {
                live = text
                logTake("result", text)
            }
            // A final ends the take: if the user had already pressed stop, deliver now; if the recogniser
            // ended by itself (long silence), finish normally, exactly like the reference's status handler.
            finish()
        }

        override fun onError(errorCode: Int) {
            logTake("error", errorName(errorCode))
            // The reference's onError finishes the take instead of retrying in a loop; the words heard so
            // far are kept, so a no-match at the end can never lose them.
            finish()
        }
    }

    /** Deliver the take once, then return to idle. */
    private fun finish() {
        if (finished) return
        finished = true
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        val text = live.trim()
        val send = sendAfterStop
        mode = VoiceInputMode.IDLE
        live = ""
        level = 0f
        sendAfterStop = false
        logTake("finish", text)
        publishTakeLog()
        val sink = onResultSink
        onResultSink = null
        onErrorSink = null
        if (text.isNotEmpty()) sink?.invoke(text, send)
    }

    private fun destroyRecognizer() {
        val current = recognizer
        recognizer = null
        if (current == null) return
        try {
            current.cancel()
        } catch (_: Exception) {
        }
        try {
            current.destroy()
        } catch (_: Exception) {
        }
    }

    private fun resetWave() {
        level = 0f
    }

    private fun logTake(tag: String, detail: String = "") {
        val ms = if (takeStartedAt == 0L) 0 else SystemClock.elapsedRealtime() - takeStartedAt
        takeLog.append(ms).append(" ms  ").append(tag)
        if (detail.isNotBlank()) takeLog.append("  ").append(detail)
        takeLog.append('\n')
    }

    /** Write the last take to Downloads (one stable file), readable without the screen. */
    private fun publishTakeLog() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val body = buildString {
            append("Gratis mic log  ")
                .append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
                .append('\n')
            append("device SDK ").append(Build.VERSION.SDK_INT).append('\n')
            append("recognition available: ").append(isRecognitionAvailable()).append('\n')
            append("---\n").append(takeLog)
        }
        Thread {
            try {
                val resolver = appContext.contentResolver
                val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                resolver.query(
                    collection,
                    arrayOf(MediaStore.Downloads._ID),
                    "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?",
                    arrayOf("gratis-mic-log%"),
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        resolver.delete(
                            android.content.ContentUris.withAppendedId(collection, cursor.getLong(0)),
                            null,
                            null
                        )
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, LOG_FILE_NAME)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(collection, values) ?: return@Thread
                resolver.openOutputStream(uri)?.use { it.write(body.toByteArray()) }
            } catch (_: Exception) {
                // Diagnostics must never break the microphone.
            }
        }.start()
    }

    // ------------------------------------------------------------------ text to speech

    private val speechProgress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit
        override fun onDone(utteranceId: String?) = completeSpeech(utteranceId)
        override fun onError(utteranceId: String?) = completeSpeech(utteranceId)
        override fun onStop(utteranceId: String?, interrupted: Boolean) = completeSpeech(utteranceId)
    }

    fun speak(text: String, onDone: () -> Unit = {}) {
        val tts = textToSpeech
        if (text.isBlank() || !ttsReady || tts == null) {
            mainHandler.post { onDone() }
            return
        }
        val id = "gratis-speak-" + (++utteranceSeq)
        lastUtteranceId = id
        lastUtteranceDone = onDone
        val queued = try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (queued != TextToSpeech.SUCCESS) {
            val done = lastUtteranceDone
            lastUtteranceDone = null
            lastUtteranceId = null
            mainHandler.post { done?.invoke() }
        }
    }

    fun stopSpeaking() {
        val pending = lastUtteranceDone
        lastUtteranceDone = null
        lastUtteranceId = null
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        if (pending != null) mainHandler.post { pending() }
    }

    private fun completeSpeech(utteranceId: String?) {
        if (utteranceId == null || utteranceId != lastUtteranceId) return
        val done = lastUtteranceDone ?: return
        lastUtteranceDone = null
        lastUtteranceId = null
        mainHandler.post { done() }
    }

    fun release() {
        cancel()
        stopSpeaking()
        mainHandler.removeCallbacksAndMessages(null)
        try {
            textToSpeech?.shutdown()
        } catch (_: Exception) {
        }
        textToSpeech = null
        ttsReady = false
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        val tts = textToSpeech
        if (ttsReady && tts != null) {
            tts.language = Locale.getDefault()
            tts.setSpeechRate(0.92f)
            tts.setPitch(1.0f)
            tts.setOnUtteranceProgressListener(speechProgress)
        }
    }

    private fun errorName(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "ERROR_AUDIO"
        SpeechRecognizer.ERROR_CLIENT -> "ERROR_CLIENT"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ERROR_INSUFFICIENT_PERMISSIONS"
        SpeechRecognizer.ERROR_NETWORK -> "ERROR_NETWORK"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ERROR_NETWORK_TIMEOUT"
        SpeechRecognizer.ERROR_NO_MATCH -> "ERROR_NO_MATCH"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "ERROR_RECOGNIZER_BUSY"
        SpeechRecognizer.ERROR_SERVER -> "ERROR_SERVER"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "ERROR_SPEECH_TIMEOUT"
        else -> "ERROR_" + code
    }

    companion object {
        const val SPEECH_UNAVAILABLE_MESSAGE = "Speech recognition is not available on this device."
        private const val LOG_FILE_NAME = "gratis-mic-log.txt"

        /** The reference waits 700 ms for the final, cleaned text. */
        private const val TRANSCRIBE_WAIT_MS = 700L
    }
}
