package com.gratis.app.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// THE FOUR-VARIANT COMPARISON LOG (owner's round H, 2026-12-21).
//
// This file changes NOTHING by itself: it is a plain object plus one composable, and nothing calls it unless
// a variant build asks for it. That is why it can live on main while main's default app stays exactly as it
// is - the owner's instruction for this round.
//
// Its job is to answer ONE question by comparison: when the flicker happens, WHICH of these five events
// happens at the same millisecond, and does it happen in the variant that is well behaved too?
//   FOCUS gained / lost          - the text field taking or giving focus
//   KEYBOARD show / hide         - with the reason string the caller passes
//   TEXTFIELD created / disposed - the field being torn down and rebuilt (a rebuild drops the keyboard)
//   TAP x,y                      - in dp, so it matches what the owner sees and what he reports
//   BACK pressed                 - so a back gesture is never mistaken for a layout event
//
// TWO HARD LIMITS, both learned the hard way in earlier rounds:
// 1. The overlay must not take touches. A Column with a background and no pointerInput is not a hit target,
//    so taps fall through to the composer underneath. Adding clickable/pointerInput here would create the
//    very defect it is meant to measure.
// 2. The overlay must not change layout. It is a BoxScope extension with align(TopStart): it sits over the
//    content instead of measuring beside it, so no sibling's size or position moves.
object DebugLog {

    // THE ONE SWITCH FOR THE ON-SCREEN LOG.
    //
    // false means the overlay draws NOTHING and takes no layout space, and add() returns before it touches the
    // list, so a normal build pays nothing for this file - not a draw, not an allocation, not a recomposition.
    // The code is kept rather than deleted because the same mechanism is what made the four-variant comparison
    // possible, and a future round must be able to turn it back on by changing THIS ONE LINE, not by
    // re-inventing the plumbing. true restores the exact behaviour the variants were built with.
    const val SHOW_DEBUG_LOG: Boolean = false

    // Ten lines are shown (the owner's number); 200 are kept so a burst of events never hides its own cause.
    private const val SHOWN = 10
    private const val KEPT = 200

    private val kept = mutableStateListOf<String>()
    private var origin = -1L

    fun add(tag: String, detail: String = "") {
        // Off: return immediately. The list cannot grow, so nothing is recorded and nothing can leak into a
        // recomposition - the switch is honoured at the source, not only at the drawing end.
        if (!SHOW_DEBUG_LOG) return
        val now = SystemClock.uptimeMillis()
        if (origin < 0L) origin = now
        val line = (now - origin).toString() + "ms " + tag + (if (detail.isEmpty()) "" else " " + detail)
        kept.add(line)
        while (kept.size > KEPT) kept.removeAt(0)
    }

    // Read by the overlay below. `kept` is a SnapshotStateList, so reading it inside a composable makes that
    // composable recompose when a line is added - no extra plumbing, and no read of our own drawn geometry
    // (the forbidden pattern from earlier rounds) anywhere in this mechanism.
    fun recent(): List<String> = kept.takeLast(SHOWN)
}

// THE OVERLAY IS A TOP-LEVEL FUNCTION, NOT A MEMBER OF THE OBJECT, AND THAT IS A COMPILE FIX.
//
// It was written first as `object DebugLog { @Composable fun BoxScope.DebugOverlay() }`, and every variant
// that called `DebugLog.DebugOverlay()` failed to compile with `Unresolved reference 'DebugOverlay'`: a
// member extension needs BOTH receivers implicit at the call site, and the dispatch receiver (the object) is
// never implicit when you spell its name out. CI run 50743493353 proves it - all four variants died on that
// one line. It is exactly the class of error `scripts/check-kotlin.py` cannot see, because it does not
// type-check. So the composable is top-level and the object only holds the data.
@Composable
fun BoxScope.DebugOverlay() {
    // Off: draw NOTHING and occupy no layout space. A composable that emits no node is not measured and does not
    // push, pad or clip anything beside it, which is why the call site in MainActivity may stay without a cost.
    if (!DebugLog.SHOW_DEBUG_LOG) return
    Column(
        Modifier
            .align(Alignment.TopStart)
            .background(Color.Black.copy(alpha = 0.6f))
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        DebugLog.recent().forEach { line ->
            Text(text = line, color = Color.White, fontSize = 9.sp, lineHeight = 11.sp)
        }
    }
}
