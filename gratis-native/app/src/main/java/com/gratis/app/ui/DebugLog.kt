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
//   FOCUS gained / lost      - the text field taking or giving focus
//   KEYBOARD show / hide     - with the reason string the caller passes
//   TEXTFIELD created / disposed - the field being torn down and rebuilt (a rebuild drops the keyboard)
//   TAP x,y                  - in dp, so it matches what the owner sees and what he reports
//   BACK pressed             - so a back gesture is never mistaken for a layout event
//
// TWO HARD LIMITS, both learned the hard way in earlier rounds:
// 1. The overlay must not take touches. A Column with a background and no pointerInput is not a hit target,
//    so taps fall through to the composer underneath. Adding clickable/pointerInput here would create the
//    very defect it is meant to measure.
// 2. The overlay must not change layout. It is a BoxScope extension with align(TopStart): it sits over the
//    content instead of measuring beside it, so no sibling's size or position moves.
object DebugLog {

    // Ten lines are shown (the owner's number); 200 are kept so a burst of events never hides its own cause.
    private const val SHOWN = 10
    private const val KEPT = 200

    private val kept = mutableStateListOf<String>()
    private var origin = -1L

    fun add(tag: String, detail: String = "") {
        val now = SystemClock.uptimeMillis()
        if (origin < 0L) origin = now
        val line = (now - origin).toString() + "ms " + tag + (if (detail.isEmpty()) "" else " " + detail)
        kept.add(line)
        while (kept.size > KEPT) kept.removeAt(0)
    }

    // zz- prefixed so it sorts last in a tree walk: the caller puts it after the content it watches.
    @Composable
    fun BoxScope.DebugOverlay() {
        Column(
            Modifier
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            kept.takeLast(SHOWN).forEach { line ->
                Text(text = line, color = Color.White, fontSize = 9.sp, lineHeight = 11.sp)
            }
        }
    }
}
