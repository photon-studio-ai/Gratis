package com.gratis.app.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.runtime.withFrameNanos

/**
 * ROUND 21 (owner, 2026-12-30): RELEASE frame-timing recorder for the sheet-open and attachment-removal
 * motions. The owner asked to "record frame timing for items 3 and 4 on the RELEASE build and report
 * longest frame time".
 *
 * It is enabled ONLY in a non-debuggable build (the release APK). Debug builds and the JVM tests have
 * `FLAG_DEBUGGABLE` set, so they pay nothing and their virtual clocks are never disturbed. In release it
 * writes one logcat line per rendered frame and one summary, with the exact shape the emulator proof
 * script reads:
 *
 *   FRAME scene=sheet_open i=3 dtMs=17
 *   FRAME_SUMMARY scene=sheet_open frames=13 longestMs=24 averageMs=16
 *   FRAME scene=removal i=5 dtMs=18
 *   FRAME_SUMMARY scene=removal frames=18 longestMs=21 averageMs=16
 *
 * The dt is the wall time between two Choreographer frame callbacks (withFrameNanos). The trace stops
 * after its window, so it can never run forever.
 */
internal object FrameTiming {
    const val TAG = "GratisFrame"

    /** True only when the app is NOT debuggable, i.e. the release build the owner installs. */
    fun enabled(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0

    /**
     * Trace rendered frames for [durationMs] and log each interval plus a summary. Call from a coroutine
     * (e.g. scope.launch) at the start of the animation being measured.
     */
    suspend fun trace(scene: String, durationMs: Long, maxFrames: Int = 60) {
        val start = withFrameNanos { it }
        var prev = start
        var now = start
        var frames = 0
        var longestMs = 0L
        var totalMs = 0L
        while (now - start < durationMs * 1_000_000L && frames < maxFrames) {
            now = withFrameNanos { it }
            val dt = (now - prev) / 1_000_000L
            prev = now
            // ROUND 21 FIX: EVERY interval counts, including the first one. The first version excluded
            // i=0, so a single 683 ms stall on the emulator was reported as frames=1 longestMs=0.
            if (dt > longestMs) longestMs = dt
            totalMs += dt
            Log.d(TAG, "FRAME scene=$scene i=$frames dtMs=$dt")
            frames++
        }
        val count = frames.coerceAtLeast(1)
        val average = totalMs / count
        Log.d(TAG, "FRAME_SUMMARY scene=$scene frames=$frames longestMs=$longestMs averageMs=$average")
    }
}
