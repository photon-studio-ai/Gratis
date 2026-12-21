package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// VARIANT C - THE MINIMAL SCREEN (owner's round H, 2026-12-21).
//
// The smallest thing that can still show the keyboard flicker: a dark page and ONE plain BasicTextField in
// a rounded box pinned to the bottom and lifted by the keyboard with imePadding() and nothing else.
//
// It exists to split one question in two. If the flicker still happens HERE, no line of the composer's logic
// is doing it - the platform is. If it does NOT happen here, the composer is the guilty party.
//
// So the rules for this file are subtractive on purpose:
// - no ViewModel, no greeting, no card, no toolbar, no selection code, no focusRequester, no
//   keyboardController, no LaunchedEffect, no inset maths of our own;
// - the only motion is what imePadding() does by itself;
// - the only additions are the five log events from DebugLog, and the TAP observer on the dark root, which
//   LOOKS at the pointer stream and never consumes it, so taps still reach the field.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinimalDebugScreen() {
    val shape = RoundedCornerShape(28.dp)
    var text by remember { mutableStateOf("") }

    // The keyboard itself is never asked for by this screen - the field asks. We only watch whether the IME
    // inset is visible, and log the flip, so a real show/hide can be compared with the owner's report.
    val imeVisible = WindowInsets.isImeVisible
    var lastIme by remember { mutableStateOf(imeVisible) }
    SideEffect {
        if (imeVisible != lastIme) {
            DebugLog.add(if (imeVisible) "KEYBOARD show" else "KEYBOARD hide")
            lastIme = imeVisible
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF151515))
            // OBSERVER ONLY. awaitEachGesture with a single awaitFirstDown makes the gesture handler look
            // at the stream and report it; it never calls consume(), so the down reaches the text field
            // underneath exactly as if this modifier were absent.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val x = (down.position.x / density).toInt()
                    val y = (down.position.y / density).toInt()
                    DebugLog.add("TAP", x.toString() + "," + y.toString() + "dp")
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                // THE ONLY THING THAT MOVES THIS BOX WITH THE KEYBOARD. It comes BEFORE the background on
                // purpose: a padding modifier reserves its space on the outer edge, so the decoration below
                // it is drawn on the already-lifted area. Put it after the background and the panel would
                // stay glued to the screen bottom and only stretch taller behind the keyboard.
                .imePadding()
                .background(Color(0xFF20201E), shape)
                .border(1.dp, Color(0xFF363636), shape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            if (text.isEmpty()) {
                Text(text = "Message", color = Color(0xFF7E7D79), fontSize = 16.sp)
            }
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        DebugLog.add(if (state.isFocused) "FOCUS gained" else "FOCUS lost")
                    },
                textStyle = TextStyle(color = Color(0xFFFAF8F7), fontSize = 16.sp),
                cursorBrush = SolidColor(Color(0xFFDB6B4A)),
                maxLines = 7
            )
            DisposableEffect(Unit) {
                DebugLog.add("TEXTFIELD created")
                onDispose { DebugLog.add("TEXTFIELD disposed") }
            }
        }
    }
}
