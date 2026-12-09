// Chat motion tokens.
// Attached tab-bar reference: 1080 × 2400 px at 97/4 fps.
// Measured baseline: pill travel 220 ms; page crossfade 150 ms.
// Repository recordings: drawer and model sheet transitions are approximately 220–250 ms.
package com.gratis.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing

internal object MotionTokens {
    const val tabPillMs = 220
    const val pageFadeMs = 150
    const val sheetMs = 220
    const val drawerMs = 240
    const val imeBarMs = 150
    const val sendSwapMs = 150
    const val scrollChipMs = 150
    const val streamWordMs = 55

    val tabPillEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val standardEasing = FastOutSlowInEasing
    val enterEasing = LinearOutSlowInEasing
}
