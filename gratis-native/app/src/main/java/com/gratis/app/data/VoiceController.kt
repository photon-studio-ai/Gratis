package com.gratis.app.data

import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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
// here, straight from SpeechRecognizer's own callbacks, and the composer reads them.
//
// TWO ENGINES, ONE MIC.
//  - [startDictation] is CONTINUOUS. Android's recogniser ends a session at the first pause, so a
//    dictation used to die after one sentence. This engine takes each finished segment, hands it to the
//    composer, and immediately starts a fresh recogniser while `recording` stays true, so the row does
//    not flicker on every pause. Partial results are published as they arrive, so the words appear while
//    the owner is still speaking.
//  - [speak] is the reply voice. It reports completion back to the caller, because the live voice mode
//    (VoiceModeController) has to know when it may listen again.
// [startListening] / [stopListening] / [cancelListening] remain as thin wrappers with their old one-shot
// behaviour, so the existing mic button, composer row and read-aloud action keep working unchanged.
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

    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    /** True while a dictation is running, across every automatic recogniser restart. */
    private var dictating = false

    /** Set by [stopDictation]: no more restarts, the last result is still wanted. */
    private var stopRequested = false

    /** The legacy [startListening] contract: deliver one segment and end. */
    private var oneShot = false

    /**
     * A recogniser that accepts startListening but never calls back is not "listening", it is dead. The
     * clip of Claude's mic shows one continuous take for 10+ seconds; this watchdog is what makes sure a
     * silent start cannot leave the row up with nothing behind it. It only fires when NO callback has
     * arrived since the last start, so a normal pause between words can never trip it.
     */
    private var callbacksSinceStart = 0
    private var startAttempts = 0
    private var lastCallbackAt = 0L
    private var dictationStartedAt = 0L
    /** The last moment the microphone level said "someone is speaking". */
    private var lastLoudAt = 0L
    /** The last moment the engine produced a partial or a final word. */
    private var lastTextAt = 0L

    /**
     * A human-readable record of one take, written to Downloads as `gratis-mic-log.txt` when the take
     * ends. It exists because the microphone can only be proven on a real phone: after one press, the log
     * says whether the engine started, what partials and finals arrived, which errors came, why the take
     * ended, and the text that was handed to the composer. No audio is stored, only event names and words.
     */
    private val takeLog = StringBuilder()
    private var lastPartialLogged = ""

    /**
     * Bumped every time a recogniser is created or destroyed. Callbacks carry the session they belong
     * to, so a late callback from a destroyed recogniser cannot restart or end the live one.
     */
    private var sessionId = 0

    private var onPartialSink: ((String) -> Unit)? = null
    private var onSegmentSink: ((String) -> Unit)? = null
    private var onFailureSink: ((String) -> Unit)? = null

    /** The one reply that is being spoken, and what to tell the caller when it ends. */
    private var speechDone: (() -> Unit)? = null
    private var speechUtteranceId: String? = null
    private var utteranceSeq = 0L

    /**
     * Declared before the engine so it exists even if a device reports readiness immediately, and
     * installed once instead of on every reply.
     */
    private val speechProgress = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = completeSpeech(utteranceId)

        override fun onError(utteranceId: String?) = completeSpeech(utteranceId)

        override fun onStop(utteranceId: String?, interrupted: Boolean) = completeSpeech(utteranceId)
    }

    /** True from the moment the recogniser accepts startListening until the dictation really ends. */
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

    /**
     * The continuous dictation engine. Partials arrive while the owner speaks, each finished segment
     * arrives as it is recognised, and a pause restarts the recogniser instead of ending the dictation.
     * Returns false when there is no recogniser or it could not be started.
     */
    fun startDictation(
        onPartial: (String) -> Unit,
        onSegment: (String) -> Unit,
        onFailure: (String) -> Unit
    ): Boolean = startDictation(onPartial, onSegment, onFailure, oneShot = false)

    /**
     * The shared engine. [oneShot] exists only to keep the old [startListening] contract - one segment,
     * then done - without giving the public entry point a flag no caller should pass.
     */
    private fun startDictation(
        onPartial: (String) -> Unit,
        onSegment: (String) -> Unit,
        onFailure: (String) -> Unit,
        oneShot: Boolean
    ): Boolean {
        if (!isRecognitionAvailable()) {
            onFailure(SPEECH_UNAVAILABLE_MESSAGE)
            return false
        }
        // This cancel also resets the gain and the history, so a new dictation starts from a clean peak
        // and an empty row instead of inheriting the last take's loudness or bars.
        cancelDictation()
        this.oneShot = oneShot
        onPartialSink = onPartial
        onSegmentSink = onSegment
        onFailureSink = onFailure
        dictating = true
        stopRequested = false
        startAttempts = 0
        // onReadyForSpeech normally flips `recording`, but not every implementation calls it. Setting
        // it here as well means the row appears as soon as the request is accepted.
        recording = true
        dictationStartedAt = SystemClock.elapsedRealtime()
        lastLoudAt = 0L
        lastTextAt = dictationStartedAt
        takeLog.setLength(0)
        lastPartialLogged = ""
        logTake("start")
        armLiveness()

        if (launchRecognizer()) return true
        onFailure("Could not start speech recognition.")
        finishDictation()
        return false
    }

    /** Old one-shot dictation: one recognised sentence, then the session ends. */
    fun startListening(onText: (String) -> Unit, onFailure: (String) -> Unit): Boolean =
        startDictation({}, onText, onFailure, oneShot = true)

    /**
     * Finish the dictation and keep the words. Restarts stop here, the recogniser is asked to deliver its
     * last result, and `recording` stays true until that result arrives (or the attempt fails).
     */
    fun stopDictation() {
        if (!recording && !dictating) return
        // DEBOUNCE THE FIRST 400 ms. The stop square sits in the same slot the mic occupied, so an
        // impatient second tap right after starting lands on it. In the owner's recording that second tap
        // was what queued a stop five seconds before the take closed. A take shorter than 400 ms cannot
        // contain a word, so ignoring a stop that early can never lose speech.
        if (SystemClock.elapsedRealtime() - dictationStartedAt < STOP_DEBOUNCE_MS) return
        stopRequested = true
        logTake("stop")
        // THE ROW CLOSES NOW, NOT WHEN THE RECOGNISER DECIDES TO ANSWER. The owner's video showed the
        // take staying on screen for FIVE SECONDS after a stop and then closing on the next final
        // result - which looked exactly like "it stops by itself" (and a second tap on the stop slot,
        // which sits where the mic was, guaranteed it). `recording` is cleared immediately, so the card
        // returns at the moment of the tap; the words already heard stay in the draft, and a late final
        // result may still replace the last partial through onSegment.
        mainHandler.removeCallbacksAndMessages(null)
        recording = false
        val current = recognizer
        if (current == null) {
            finishDictation()
            return
        }
        try {
            current.stopListening()
        } catch (_: Exception) {
            finishDictation()
        }
    }

    /** Throw the dictation away. The X disc in reference 15 does this. */
    fun cancelDictation() {
        dictating = false
        stopRequested = false
        oneShot = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        recording = false
        onPartialSink = null
        onSegmentSink = null
        onFailureSink = null
        resetWave()
    }

    /** Legacy alias with the old name and the new continuous meaning. */
    fun stopListening() {
        stopDictation()
    }

    /** Legacy alias with the old name and the new continuous meaning. */
    fun cancelListening() {
        cancelDictation()
    }

    /**
     * Speak a reply and report completion on the main thread, so a caller can start listening again.
     * The callback ALWAYS runs: a blank text, a missing engine or a failed request must not leave the
     * caller waiting for a voice that will never start.
     */
    fun speak(text: String, onDone: () -> Unit = {}) {
        val tts = textToSpeech
        if (text.isBlank() || !ttsReady || tts == null) {
            mainHandler.post { onDone() }
            return
        }
        val id = "gratis-speak-" + (++utteranceSeq)
        speechUtteranceId = id
        speechDone = onDone
        val queued = try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (queued != TextToSpeech.SUCCESS) {
            val done = speechDone
            speechDone = null
            speechUtteranceId = null
            mainHandler.post { done?.invoke() }
        }
    }

    fun stopSpeaking() {
        val pending = speechDone
        speechDone = null
        speechUtteranceId = null
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {
        }
        // An interrupted reply is still finished as far as the caller is concerned; without this the
        // voice mode could wait for a callback that will never come.
        if (pending != null) mainHandler.post { pending() }
    }

    fun release() {
        cancelDictation()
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
            // "It is too fast" (owner, 2026-12-17): Android's default 1.0 rate reads an answer in a
            // rush. 0.92 is still a normal speaking pace but lets each sentence land, which is what a
            // hands-free conversation needs. Pitch stays default.
            tts.setSpeechRate(0.92f)
            tts.setPitch(1.0f)
            tts.setOnUtteranceProgressListener(speechProgress)
        }
    }

    // ------------------------------------------------------------------ recogniser

    private fun launchRecognizer(): Boolean {
        destroyRecognizer()
        val session = ++sessionId
        callbacksSinceStart = 0
        return try {
            val speech = SpeechRecognizer.createSpeechRecognizer(appContext)
            recognizer = speech
            speech.setRecognitionListener(listener(session))
            speech.startListening(recognizerIntent())
            armStartWatchdog()
            true
        } catch (_: Exception) {
            destroyRecognizer()
            false
        }
    }

    /**
     * If THREE seconds pass after a start with no callback at all, the recogniser did not really start.
     * Try a fresh one (at most three times), then close with an honest message instead of a silent row.
     */
    private fun armStartWatchdog() {
        mainHandler.postDelayed({
            if (!dictating || stopRequested) return@postDelayed
            if (callbacksSinceStart > 0) return@postDelayed
            startAttempts++
            if (startAttempts <= MAX_START_ATTEMPTS) {
                if (!launchRecognizer()) {
                    onFailureSink?.invoke("Speech recognition stopped and could not restart.")
                    finishDictation()
                }
            } else {
                onFailureSink?.invoke("Speech recognition is not responding. Try again.")
                finishDictation()
            }
        }, START_WATCHDOG_MS)
    }

    private fun recognizerIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            // ASK THE ENGINE NOT TO CLOSE ON A PAUSE. The owner's Claude clip is ONE take of ~19 seconds;
            // Android's default ends a session after roughly a second of silence, which is why our take
            // looked like it stopped to type every sentence. These extras are honoured by the Google
            // recogniser (and ignored harmlessly by others): keep the session alive for a minute, and do
            // not finalise merely because the speaker paused.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 60_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_500L)
        }

    /**
     * Destroying bumps the session first, so anything the old recogniser still tries to report is
     * ignored instead of being mistaken for the new session's first word.
     */
    private fun markCallback(): Int {
        callbacksSinceStart++
        lastCallbackAt = SystemClock.elapsedRealtime()
        return callbacksSinceStart
    }

    /**
     * Liveness. If a take is running and NO callback of any kind arrives for three seconds, the engine is
     * not listening any more (some implementations go silent instead of reporting an error). A fresh
     * recogniser is opened, the transcript already collected stays, and the row never closes. The check
     * itself is cheap: one main-thread tick every 1.5 s for the duration of a take.
     */
    private val liveness = object : Runnable {
        override fun run() {
            if (!dictating || stopRequested) return
            // Only a take that HAD callbacks can be stalled mid-way; a listener that never called back at
            // all is the start watchdog's job, so the two can never restart each other in a loop.
            // THE FREEZE THE WATCHDOG COULD NOT SEE: the owner's 10:29 log has the engine "ready" while
            // he spoke for eight seconds and produced no partial at all. If the microphone says speech
            // (loud within the last 1.2 s) but no word has arrived for 3.5 s, the session is deaf even
            // though it is alive: replace it on a fresh recogniser. The draft is untouched.
            val now = SystemClock.elapsedRealtime()
            val speakingNow = now - lastLoudAt < 1_200L
            val wordsStalled = now - lastTextAt > SPEECH_NO_TEXT_MS
            if (speakingNow && wordsStalled) {
                lastTextAt = now
                logTake("restart-deaf")
                if (!launchRecognizer()) {
                    onFailureSink?.invoke("Speech recognition stopped and could not restart.")
                    finishDictation()
                    return
                }
                armLiveness()
                return
            }
            if (callbacksSinceStart > 0 &&
                SystemClock.elapsedRealtime() - lastCallbackAt > LIVENESS_TIMEOUT_MS
            ) {
                if (!launchRecognizer()) {
                    onFailureSink?.invoke("Speech recognition stopped and could not restart.")
                    finishDictation()
                    return
                }
            }
            mainHandler.postDelayed(this, LIVENESS_TICK_MS)
        }
    }

    private fun armLiveness() {
        mainHandler.removeCallbacks(liveness)
        lastCallbackAt = SystemClock.elapsedRealtime()
        mainHandler.postDelayed(liveness, LIVENESS_TICK_MS)
    }

    private fun destroyRecognizer() {
        sessionId++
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

    private fun listener(session: Int): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            callbacksSinceStart = markCallback()
            logTake("ready")
            if (session == sessionId && dictating) recording = true
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            callbacksSinceStart = markCallback()
            // A sample that arrives after the owner pressed stop (or after our own cancel) is not
            // wanted: the row is closing, and letting a late loud sample land would paint one more
            // full-height frame on the way out.
            if (!recording || session != sessionId) return
            // Real microphone level, mapped LINEARLY IN dB and gated at the silence floor. Android
            // documents rmsdB as "usually between -2 and 10 dB", with -2 dB being silence. The old map
            // was an exponential, 1 - exp(-db / 8), which squeezed everything from 8 dB to 25 dB into
            // 0.78..0.94: a narrow band at the top, so every bar looked the same height and the row read
            // as frozen while he spoke. This map is straight, so a 3 dB louder syllable is a genuinely
            // taller bar, and everything at or below 0 dB (room tone, breath) is exact silence:
            //
            //   rmsdB     0     4     8    12    16    20+
            //   level     0  0.22  0.44  0.67  0.89  1.00
            //
            // pushLevel() then auto-gains this against the recent peak, so the bars swing through the
            // row instead of clipping flat at the top.
            // ABSOLUTE SCALE WITH A NOISE GATE. There is no auto-gain any more, and the reason is
            // the owner's report "it takes noises as sound and still stops when I speak":
            //  - normalising every sample against the recent loudest one lifted ROOM NOISE to full bars
            //    as soon as the room went quiet, and
            //  - while he spoke, a sustained vowel made peak == level, so every sample became 1.0 and the
            //    row froze as a wall of full bars - the SAME symptom the previous curve was meant to fix.
            // A fixed window from GATE_DB (below this it is room tone, clamped to 0) to FULL_DB (this
            // and louder is the top of the bar) keeps a real dynamic range, so syllables visibly differ
            // and silence draws nothing.
            val aboveGate = (rmsdB - GATE_DB).coerceIn(0f, FULL_DB - GATE_DB)
            // A SQUARE-ROOT presence curve, not a linear one: it lifts the quiet half of speech so the
            // bars are readable, while compressing the loud half so a shout does not pin the whole
            // history to the top. It is still a fixed scale - the level maps to the same bar every time,
            // so room noise below the gate stays at zero instead of being amplified by the old auto-gain.
            val level = kotlin.math.sqrt(aboveGate / (FULL_DB - GATE_DB))
            if (level > 0.25f) lastLoudAt = SystemClock.elapsedRealtime()
            pushLevel(level)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        // onResults is the only end that matters: it arrives after the engine has finalised the words,
        // so waiting for it here is what keeps a trailing syllable from being cut off.
        override fun onEndOfSpeech() = Unit

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            callbacksSinceStart = markCallback()
            if (session != sessionId || !dictating || stopRequested) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) {
                if (text != lastPartialLogged) {
                    lastPartialLogged = text
                    lastTextAt = SystemClock.elapsedRealtime()
                    logTake("partial", text)
                }
                onPartialSink?.invoke(text)
            }
        }

        override fun onResults(results: Bundle?) {
            callbacksSinceStart = markCallback()
            if (session != sessionId) return
            handleResults(results)
        }

        override fun onError(error: Int) {
            callbacksSinceStart = markCallback()
            if (session != sessionId) return
            handleError(error)
        }
    }

    private fun handleResults(results: Bundle?) {
        if (!dictating) return
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (!text.isNullOrBlank()) {
            logTake("result", text)
            lastTextAt = SystemClock.elapsedRealtime()
            onSegmentSink?.invoke(text)
        } else if (oneShot) {
            onFailureSink?.invoke("No speech was recognized.")
            finishDictation()
            return
        }
        // The segment callback could have ended or cancelled the session; do not restart a dead one.
        if (!dictating) return
        if (oneShot || stopRequested) {
            finishDictation()
        } else {
            scheduleRestart()
        }
    }

    private fun handleError(error: Int) {
        if (!dictating) return
        if (oneShot) {
            onFailureSink?.invoke(errorMessage(error))
            finishDictation()
            return
        }
        logTake("error", errorName(error))
        when (error) {
            // A pause, a cough, a quiet room, or the recogniser's own bus/client hiccup is NOT a
            // failure to the owner. This is the "it still stops when I speak" fix: some devices emit
            // ERROR_CLIENT or ERROR_RECOGNIZER_BUSY mid-speech (audio focus, an engine restart), and
            // treating those as fatal closed the recording row in the middle of a sentence.
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                // silence: the same recogniser is healthy, keep it
                if (stopRequested) finishDictation() else scheduleRestart()
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_AUDIO ->
                // the service itself hiccuped: replace this one instance, keep the dictation open
                if (stopRequested) finishDictation() else scheduleRestart(fresh = true)
            else -> {
                // NOTHING ELSE ENDS THE TAKE WHILE THE OWNER IS DICTATING. He has reported "it still
                // stops" twice; the only error that can genuinely end dictation is a missing
                // permission, because no retry can fix that. A network, server or engine error is
                // retried with a fresh recogniser after a short pause, and the row stays up so he can
                // press X himself. A recogniser that keeps failing leaves a row he can cancel - which
                // is visible - instead of a row that silently vanishes.
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    onFailureSink?.invoke(errorMessage(error))
                    finishDictation()
                } else {
                    scheduleRestart(fresh = true, delayMs = ERROR_RESTART_DELAY_MS)
                }
            }
        }
    }

    /**
     * Continue the SAME recogniser after a finished sentence.
     *
     * THE OLD CODE DESTROYED AND RE-CREATED IT EVERY TIME, and that is the "it stops and feels like it
     * is stopping to type what I said" the owner reported: a destroy + create costs 200-400 ms, the row's
     * bars fall while it happens, and some devices refuse the new instance outright (which closed the
     * row). Android's SpeechRecognizer is reusable after onResults, so the normal path now just calls
     * startListening again on the live object, 60 ms later - the sentence is typed and the next one is
     * already being heard, with no visible gap. Only a recogniser that reports CLIENT/BUSY/AUDIO is
     * replaced, because those mean the service itself is unhappy.
     */
    private fun scheduleRestart(fresh: Boolean = false, delayMs: Long = 0L) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (!dictating || stopRequested) return@postDelayed
            if (!fresh) {
                val live = recognizer
                if (live != null && runCatching { live.startListening(recognizerIntent()) }.isSuccess) {
                    armLiveness()
                    armStartWatchdog()
                    return@postDelayed
                }
            }
            if (!launchRecognizer()) {
                onFailureSink?.invoke("Speech recognition stopped and could not restart.")
                finishDictation()
            } else {
                armLiveness()
            }
        }, if (delayMs > 0L) delayMs else if (fresh) FRESH_RESTART_DELAY_MS else RESTART_DELAY_MS)
    }

    private fun logTake(tag: String, detail: String = "") {
        val ms = if (dictationStartedAt == 0L) 0 else SystemClock.elapsedRealtime() - dictationStartedAt
        takeLog.append(ms).append(" ms  ").append(tag)
        if (detail.isNotBlank()) takeLog.append("  ").append(detail)
        takeLog.append('\n')
    }

    /**
     * Write the take log to Downloads through MediaStore (no storage permission is needed on API 29+).
     * The previous file is replaced so the newest take is always the one at a stable path.
     */
    private fun publishTakeLog() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val body = buildString {
            append("Gratis mic log  ").append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())).append('\n')
            append("device SDK ").append(Build.VERSION.SDK_INT).append('\n')
            append("recognition available: ").append(isRecognitionAvailable()).append('\n')
            append("---\n")
            append(takeLog)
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
                        val id = cursor.getLong(0)
                        resolver.delete(
                            android.content.ContentUris.withAppendedId(collection, id), null, null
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
                // A diagnostic file must never crash or block the microphone.
            }
        }.start()
    }

    private fun finishDictation() {
        val wasRecording = recording
        dictating = false
        stopRequested = false
        oneShot = false
        mainHandler.removeCallbacksAndMessages(null)
        destroyRecognizer()
        // THE FALL: two zero samples shrink the 0.75/0.25 blend to about a sixteenth of its height, so a
        // row that is leaving already looks at rest. There is no timer behind this - it is two samples,
        // pushed once, here.
        if (wasRecording) {
            pushLevel(0f)
            pushLevel(0f)
        }
        recording = false
        logTake("finish")
        onPartialSink = null
        onSegmentSink = null
        onFailureSink = null
        publishTakeLog()
    }

    // ------------------------------------------------------------------ text to speech

    private fun completeSpeech(utteranceId: String?) {
        if (utteranceId == null || utteranceId != speechUtteranceId) return
        val done = speechDone ?: return
        speechDone = null
        speechUtteranceId = null
        mainHandler.post { done() }
    }

    // ------------------------------------------------------------------ waveform

    /**
     * Forget the gain and every bar. cancelDictation() calls it, and startDictation() calls
     * cancelDictation() first, so a session can neither inherit the last take's peak nor leave a wall of
     * bars behind.
     */
    private fun resetWave() {
        lastLevel.fill(0f)
        wave = FloatArray(WAVE_BARS)
    }

    private fun pushLevel(level: Float) {
        val sample = level.coerceIn(0f, 1f)

        // A very light blend so neighbouring bars read as one wave, not as flicking sticks. 85 % new /
        // 15 % previous: enough to smooth, not enough to flatten a syllable into its neighbour.
        // 0.70/0.30 instead of 0.85/0.15: the clip's envelope has visibly different neighbouring
        // heights, while the old blend flattened a run of samples into a solid block.
        val smoothed = sample * 0.70f + lastLevel[WAVE_BARS - 1] * 0.30f
        for (i in 0 until WAVE_BARS - 1) lastLevel[i] = lastLevel[i + 1]
        // Anything the gate already called silence is exact 0, so room tone cannot draw a bar.
        lastLevel[WAVE_BARS - 1] = if (smoothed < 0.02f) 0f else smoothed
        wave = lastLevel.copyOf()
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

    private fun errorMessage(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognition was cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition needs a working network connection."
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech was recognized."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognition is busy. Try again."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech was heard."
        else -> "Speech recognition failed. Try again."
    }

    companion object {
        /** Reference 15 and 16 both draw exactly 32 bars in the waveform. */
        const val WAVE_BARS = 32

        /** The sentence the voice mode shows when this device has no speech recogniser at all. */
        const val SPEECH_UNAVAILABLE_MESSAGE = "Speech recognition is not available on this device."

        /** The diagnostic file's stable name in Downloads. */
        private const val LOG_FILE_NAME = "gratis-mic-log.txt"

        /** A stop this soon after the start is the second half of an impatient double tap. */
        private const val STOP_DEBOUNCE_MS = 400L

        /** Speaking but no words for this long means the session is deaf; replace it. */
        private const val SPEECH_NO_TEXT_MS = 3_500L

        /** No callback of any kind for this long means the take's engine has gone silent. */
        private const val LIVENESS_TIMEOUT_MS = 3_000L

        /** How often the liveness check runs during a take. */
        private const val LIVENESS_TICK_MS = 1_500L

        /**
         * A recogniser that has not even called onReadyForSpeech this long after a start is DEAD, not
         * listening. The owner's 09:57 take shows why 3 s was far too patient: after a no-match the next
         * session never called back, the waveform and the text froze for FIVE seconds (video frames
         * 4.0-9.5 s identical), and only the 3 s liveness check revived it. At 900 ms a dead start is
         * replaced before the user can read a freeze, and six attempts survive a flaky engine.
         */
        private const val START_WATCHDOG_MS = 900L

        /** A dead start is retried this many times before the take closes with a message. */
        private const val MAX_START_ATTEMPTS = 6

        /** The seamless handoff between two sentences on the SAME recogniser. */
        private const val RESTART_DELAY_MS = 120L

        /** A recogniser that reported CLIENT/BUSY/AUDIO is replaced, with a little more room. */
        private const val FRESH_RESTART_DELAY_MS = 300L

        /** A network/server error is retried on a fresh recogniser after this pause. */
        private const val ERROR_RESTART_DELAY_MS = 600L


        /**
         * Room tone stops here. Android reports about -2 dB for silence; below 1 dB nothing is drawn,
         * which is what "it takes noises as sound" asked for. Kept LOW on purpose: a 6 dB gate silenced
         * phones whose recogniser reports quiet speech, which then looked like the row had stopped.
         */
        private const val GATE_DB = 1f

        /**
         * This level and louder fills the bar. 1..18 dB leaves headroom above a normal phone voice, so a
         * loud syllable cannot pin the whole history to the top (the old auto-gain did exactly that and
         * read as "it stops when I speak").
         */
        private const val FULL_DB = 28f
    }
}
