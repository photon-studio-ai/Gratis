package com.gratis.app.ui

// C1. The composer follows the keyboard from ONE source.
//
// Android reports the keyboard as the IME inset, and that inset already covers the navigation bar
// area, so padding the composer with the navigation inset AND the IME inset lifts it one gesture bar
// too high, and it arrives in two steps. The rule held here is: the composer sits exactly as high as
// the LARGER of the two. Keyboard closed -> the gesture bar. Keyboard open -> the keyboard. Never the
// sum, and never twice.
fun composerBottomInsetPx(imeBottomPx: Int, navigationBarBottomPx: Int): Int {
    val ime = if (imeBottomPx > 0) imeBottomPx else 0
    val bar = if (navigationBarBottomPx > 0) navigationBarBottomPx else 0
    return if (ime > bar) ime else bar
}