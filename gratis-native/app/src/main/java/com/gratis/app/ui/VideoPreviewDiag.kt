// ROUND 14 (owner, 2026-12-28): THE VIDEO-PREVIEW DIAGNOSTICS — THIS BUILD ONLY.
//
// The owner's order: the round-13 fix did not stop the video preview from flashing black and closing
// itself, so "do not guess again. Get proof." This object is the proof machine:
//
//   * every preview open / close request / close / blocked close / player event / activity lifecycle event
//     is appended to ONE persisted file (filesDir/diag/video_preview_diag.txt) with a timestamp and the
//     caller's stack, and is also written to logcat under the tag "GratisDiag" (so a CI emulator logcat
//     proves the order of events);
//   * the LAST uncaught Java exception (name, message, top 5 stack lines, URI type, build commit) is
//     written to filesDir/diag/video_preview_crash.txt by a default uncaught-exception handler and is
//     shown on the NEXT launch (the file is kept until the owner taps Clear);
//   * a flag file is created while a preview is open and deleted when it closes: on the next launch a
//     still-present flag with no crash file newer than it means the process died WITHOUT a Java exception
//     (native crash or kill) while the preview was open — that is reported instead of silently lost;
//   * a small always-on-top box (PreviewDiagBox.kt) shows the last failure summary on screen and has a
//     Copy button. It is drawn above the preview overlay in MainActivity, so it survives the preview
//     closing and the app restarting.
//
// The whole thing is compiled into the release build only through BuildConfig.DIAG_BUILD (true for the
// round-14 release build, false in debug so the JVM tests and the normal debug builds do not draw it).
// Nothing here changes what the app does; it only records it.
package com.gratis.app.ui

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gratis.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object VideoPreviewDiag {

    /** Logcat tag. The CI emulator script greps `-s GratisDiag:V` and the owner can grep logcat too. */
    const val TAG = "GratisDiag"

    private const val DIR_NAME = "diag"
    private const val LOG_FILE = "video_preview_diag.txt"
    private const val CRASH_FILE = "video_preview_crash.txt"
    private const val OPEN_FLAG = "video_preview_open.flag"

    /** How many event lines are kept in memory / read back on the next launch. */
    private const val KEPT = 240

    /** The last close reason the owner's report can name: X, BACK, STATE_RESET, PLAYER_ERROR, CRASH. */
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    // ---- Compose-observable state read by PreviewDiagBox ------------------------------------------
    val lines = mutableStateListOf<String>()
    var buildCommit by mutableStateOf("local")
    var stateLine by mutableStateOf("state: -")
    var closeLine by mutableStateOf("closed: none")
    var exceptionLine by mutableStateOf("exc: -")
    var uriLine by mutableStateOf("uri: -")
    var playerLine by mutableStateOf("player: not created")
    /** The full last crash block (name, message, URI, build, top 5 stack lines), "" when none. */
    var crashBlock by mutableStateOf("")
    var crashShown by mutableStateOf(false)

    /** The diagnostic launch command (intent extra `gratis_diag`); read by ChatScreen. */
    val pendingCommand = mutableStateOf<String?>(null)

    @Volatile private var appContext: Context? = null
    @Volatile private var handlerInstalled = false
    @Volatile private var openPreviewId: String? = null
    @Volatile private var openUriType: String = "none"
    @Volatile private var openName: String = ""

    private fun stamp(): String = timeFormat.format(Date())

    private fun diagDir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }
    private fun logFile(context: Context): File = File(diagDir(context), LOG_FILE)
    private fun crashFile(context: Context): File = File(diagDir(context), CRASH_FILE)
    private fun openFlag(context: Context): File = File(diagDir(context), OPEN_FLAG)

    /**
     * The caller of a diagnostic event, as short frames: `Class.method:line <- Class.method:line ...`.
     * Frames inside this object are skipped so the FIRST frame is the real caller (ChatScreen, the host
     * state, the sheet, MainActivity).
     */
    fun caller(limit: Int = 6): String {
        val frames = Throwable().stackTrace
            .filterNot { it.className == "com.gratis.app.ui.VideoPreviewDiag" }
            .filterNot { it.className.startsWith("com.gratis.app.ui.VideoPreviewDiag$") }
            .take(limit)
        return frames.joinToString(" <- ") {
            "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
        }
    }

    /** content / file / none — the URI TYPE the owner asked to see. */
    fun uriTypeOf(uri: Uri?): String = when (uri?.scheme?.lowercase(Locale.US)) {
        null -> "none"
        "content" -> "content"
        "file" -> "file"
        else -> uri?.scheme?.lowercase(Locale.US) ?: "none"
    }

    /** The URI type plus its authority and last path segment — never a key, never a full private path. */
    fun uriDetailOf(uri: Uri?): String {
        if (uri == null) return "(no uri)"
        return when (uri.scheme?.lowercase(Locale.US)) {
            "content" -> "content://${uri.authority ?: "?"}/${uri.lastPathSegment ?: "?"}"
            "file" -> "file://.../${uri.lastPathSegment ?: "?"}"
            else -> "${uri.scheme ?: "?"}://.../${uri.lastPathSegment ?: "?"}"
        }
    }

    private fun persistedRead(uri: Uri?): Boolean {
        val ctx = appContext ?: return false
        if (uri == null || uri.scheme != "content") return false
        return runCatching {
            ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
        }.getOrDefault(false)
    }

    // ---- persistence + logcat ----------------------------------------------------------------

    /** Append ONE event line to the state list, the persisted file and logcat. */
    fun event(kind: String, details: String = "") {
        val line = "${stamp()} $kind ${details.trim()}".trim()
        val serious = kind == "CRASH" || kind.startsWith("PLAYER_ERROR") || kind == "BLOCKED_CLOSE" ||
            kind == "UNEXPECTED_PROCESS_END" || kind == "DIAG_COMMAND_FAILED"
        if (serious) Log.e(TAG, line) else Log.i(TAG, line)
        val onMain = Looper.myLooper() == Looper.getMainLooper()
        val appendState = { lines.add(line); while (lines.size > KEPT) lines.removeAt(0) }
        if (onMain) {
            runCatching { appendState() }
        } else {
            // A crash happens on an arbitrary thread; the box's Compose state is only touched on main.
            runCatching { android.os.Handler(Looper.getMainLooper()).post { runCatching { appendState() } } }
        }
        val ctx = appContext ?: return
        runCatching {
            val f = logFile(ctx)
            f.appendText(line + "\n")
            if (f.length() > 400_000L) {
                val tail = f.readLines().takeLast(KEPT)
                f.writeText(tail.joinToString("\n") + "\n")
            }
        }
    }

    /**
     * Called once per process from MainActivity.onCreate BEFORE the first composition: installs the
     * uncaught-exception handler, loads the persisted events and the previous crash (shown on this
     * launch), and flags a process death that had no Java exception while a preview was open.
     */
    fun install(context: Context, installHandler: Boolean = true) {
        val app = context.applicationContext
        appContext = app
        buildCommit = BuildConfig.BUILD_COMMIT
        if (installHandler && !handlerInstalled) {
            handlerInstalled = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, error ->
                runCatching { recordCrash(app, thread, error) }
                previous?.uncaughtException(thread, error)
            }
        }
        if (lines.isEmpty()) {
            runCatching {
                val f = logFile(app)
                if (f.exists()) {
                    val kept = f.readLines().filter { it.isNotBlank() }.takeLast(KEPT)
                    lines.addAll(kept)
                }
            }
        }
        runCatching {
            val c = crashFile(app)
            if (c.exists() && c.length() > 0L) {
                crashBlock = c.readText()
                crashShown = true
                applyCrashFields(crashBlock)
            }
        }
        // A preview that was open when the previous process died is the one case the in-process logs
        // cannot show: report it plainly instead of pretending nothing happened.
        runCatching {
            val flag = openFlag(app)
            if (flag.exists()) {
                val crash = crashFile(app)
                val crashIsNewer = crash.exists() && crash.lastModified() >= flag.lastModified()
                if (!crashIsNewer) {
                    event(
                        "UNEXPECTED_PROCESS_END",
                        "the preview was open (${flag.readText().trim()}) and no Java exception was recorded: " +
                            "native crash or process kill"
                    )
                    closeLine = "closed: PROCESS_END (no Java exception)"
                    exceptionLine = "exc: none (native crash or kill)"
                }
                flag.delete()
            }
        }
        event("APP_START", "pid=${Process.myPid()} commit=${BuildConfig.BUILD_COMMIT} diagBuild=${BuildConfig.DIAG_BUILD}")
    }

    private fun applyCrashFields(block: String) {
        val name = block.lineStarting("name: ")?.removePrefix("name: ") ?: "unknown"
        val message = block.lineStarting("message: ")?.removePrefix("message: ") ?: "(no message)"
        val uri = block.lineStarting("uri: ")?.removePrefix("uri: ") ?: "none"
        val build = block.lineStarting("build: ")?.removePrefix("build: ") ?: "?"
        exceptionLine = "exc: $name: $message"
        closeLine = "closed: CRASH"
        stateLine = "state: CLOSED"
        uriLine = "uri: $uri"
        buildCommit = build
    }

    private fun String.lineStarting(prefix: String): String? =
        lineSequence().firstOrNull { it.startsWith(prefix) }?.trim()

    private fun recordCrash(context: Context, thread: Thread, error: Throwable) {
        val name = error.javaClass.name
        val message = error.message ?: "(no message)"
        val stack = error.stackTrace.take(5).map { "  at $it" }
        val block = buildString {
            appendLine("CRASH")
            appendLine("name: $name")
            appendLine("message: $message")
            appendLine("thread: ${thread.name} at ${stamp()}")
            appendLine("uri: ${openUriType.ifEmpty { "none" }} ${openName.ifEmpty { "-" }} open=${openPreviewId != null}")
            appendLine("build: ${BuildConfig.BUILD_COMMIT}")
            appendLine("stack:")
            stack.forEach { appendLine(it) }
        }
        crashFile(context).writeText(block)
        event("CRASH", "$name: $message stack=${stack.joinToString(" | ")}")
        Log.e(TAG, "UNCAUGHT $name: $message", error)
    }

    // ---- preview lifecycle (called from the ONE host state and the sheet) ----------------------

    fun previewOpened(item: PreviewAttachment) {
        openPreviewId = item.id
        openUriType = uriTypeOf(item.uri)
        openName = item.name
        stateLine = "state: OPEN"
        closeLine = "closed: none"
        playerLine = "player: not created yet"
        uriLine = "uri: ${uriTypeOf(item.uri)} ${uriDetailOf(item.uri)}"
        appContext?.let { ctx ->
            runCatching { openFlag(ctx).writeText("${item.id} ${uriTypeOf(item.uri)} ${stamp()}") }
        }
        event(
            "OPEN",
            "id=${item.id} kind=${item.kind} name=${item.name} uriType=${uriTypeOf(item.uri)} " +
                "detail=${uriDetailOf(item.uri)} persistedRead=${persistedRead(item.uri)} caller=${caller(4)}"
        )
    }

    /** The X or Back tap asks for the close. */
    fun closeRequested(reason: String) {
        event("CLOSE_REQUEST", "reason=$reason caller=${caller(4)}")
    }

    /** The sheet actually dismissed (after its 200 ms slide) because the X or Back asked for it. */
    fun previewClosed(reason: String) {
        openPreviewId = null
        stateLine = "state: CLOSED"
        closeLine = "closed: $reason"
        appContext?.let { ctx -> runCatching { openFlag(ctx).delete() } }
        event("CLOSE_DONE", "reason=$reason")
    }

    /** A close attempt that is NOT X or Back while a video preview is open. It is refused (never closes). */
    fun blockedClose(item: PreviewAttachment, reason: String?) {
        stateLine = "state: OPEN"
        closeLine = "blocked: STATE_RESET (${reason ?: "no X/BACK request"})"
        event(
            "BLOCKED_CLOSE",
            "a close that is not X or Back was refused; preview stays open; id=${item.id} " +
                "caller=${caller(8)}"
        )
    }

    fun headerFirst() {
        event("HEADER_FIRST", "header and X are on screen; the video player is created afterwards")
    }

    fun playerMounting(target: Uri?) {
        playerLine = "player: creating"
        event("PLAYER_MOUNT", "creating VideoView for uriType=${uriTypeOf(target)} ${uriDetailOf(target)}")
    }

    fun playerCreated() {
        playerLine = "player: created"
        event("PLAYER_CREATED")
    }

    fun sourceCheck(target: Uri?, readable: Boolean) {
        event(
            "SOURCE_CHECK",
            "uriType=${uriTypeOf(target)} detail=${uriDetailOf(target)} readable=$readable " +
                "persistedRead=${persistedRead(target)}"
        )
    }

    fun playerPrepared(durationMs: Long, failedFlag: Boolean = false) {
        playerLine = "player: prepared duration=${durationMs}ms"
        event("PLAYER_PREPARED", "duration=$durationMs failed=$failedFlag")
    }

    fun playerError(what: Int, extra: Int, exception: Throwable? = null) {
        if (exception != null) exceptionLine = "exc: ${exception.javaClass.name}: ${exception.message ?: "(no message)"}"
        playerLine = "player: ERROR what=$what extra=$extra" + (exception?.let { " ${it.javaClass.name}: ${it.message}" } ?: "")
        closeLine = "closed: none (player error kept the preview open)"
        event(
            "PLAYER_ERROR",
            "what=$what extra=$extra exception=${exception?.let { it.javaClass.name + ": " + it.message } ?: "-"} " +
                "uriType=$openUriType name=$openName"
        )
    }

    fun playerCompleted() {
        event("PLAYER_COMPLETED")
    }

    /** The on-screen Copy button: everything a person needs to paste into a report. */
    fun copyText(): String = buildString {
        appendLine("GRATIS VIDEO PREVIEW DIAGNOSTICS")
        appendLine("build: $buildCommit")
        appendLine(stateLine)
        appendLine(closeLine)
        appendLine(exceptionLine)
        appendLine(uriLine)
        appendLine(playerLine)
        if (crashBlock.isNotBlank()) {
            appendLine("---- last crash ----")
            appendLine(crashBlock.trim())
        }
        appendLine("---- last events ----")
        lines.takeLast(40).forEach { appendLine(it) }
    }

    fun requestCommand(name: String) {
        pendingCommand.value = name
        event("DIAG_COMMAND_REQUESTED", "cmd=$name")
    }

    fun consumeCommand(): String? {
        val c = pendingCommand.value
        pendingCommand.value = null
        return c
    }

    /** The owner tapped Clear: the last crash is forgotten (the event log stays). */
    fun clearCrash() {
        val ctx = appContext
        if (ctx != null) runCatching { crashFile(ctx).delete() }
        crashBlock = ""
        crashShown = false
        exceptionLine = "exc: -"
        if (closeLine.startsWith("closed: CRASH")) closeLine = "closed: none"
        event("CRASH_CLEARED")
    }

    // ---- test seams (JVM tests only; never called by the app) ---------------------------------

    internal fun resetForTest() {
        synchronized(this) { lines.clear() }
        buildCommit = "test-build"
        stateLine = "state: -"
        closeLine = "closed: none"
        exceptionLine = "exc: -"
        uriLine = "uri: -"
        playerLine = "player: not created"
        crashBlock = ""
        crashShown = false
        pendingCommand.value = null
        openPreviewId = null
        openUriType = "none"
        openName = ""
        handlerInstalled = false
        appContext = null
    }
}
