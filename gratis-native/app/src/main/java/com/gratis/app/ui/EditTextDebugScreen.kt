package com.gratis.app.ui

import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

// VARIANT D of the four-APK comparison round (owner's round H, 2026-12-21).
//
// The question this build answers: when the composer flickers while the keyboard opens, is the cause inside
// Compose's own text field, or does a plain Android EditText do it too?
//
// So the screen is deliberately the SAME look as variant C - one dark page, one rounded bottom box, one
// text field inside it - and differs in exactly one thing: the field is an `android.widget.EditText`
// hosted by `AndroidView` instead of a Compose `BasicTextField`. Everything else is kept away on purpose:
// no ViewModel, no toolbar, no greeting, no selection code, no focus requester, no keyboard controller,
// no animation, no custom inset maths. If the flicker still happens here, Compose's text field is not the
// only suspect.
//
// The box is pushed up ONLY by Modifier.imePadding(), which is the plain platform keyboard inset - the
// same single rule variant C uses, so the two builds are comparable by construction.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTextDebugScreen() {
    // Kept so the state survives a recomposition. Nothing reads it yet on purpose: this build measures the
    // field's own behaviour, not what is done with the text.
    var text by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(28.dp)

    // THE KEYBOARD SHOW/HIDE, LOGGED BY WATCHING, NOT BY ASKING. This screen never calls hide() or show():
    // the EditText asks for the IME by itself when it is tapped. So the only honest way to record the event
    // is to watch the IME inset flip, exactly as variant C does - which keeps the two builds comparable.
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
            // Observes taps WITHOUT consuming them: PointerEventPass.Initial runs before the child
            // AndroidView sees the event, and we never call consume(), so every tap still reaches the
            // EditText and focus works exactly as it would with the observer removed.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { change ->
                            if (change.pressed && !change.previousPressed) {
                                val x = (change.position.x / density).roundToInt()
                                val y = (change.position.y / density).roundToInt()
                                DebugLog.add("TAP", "$x,${y}dp")
                            }
                        }
                    }
                }
            }
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .background(Color(0xFF20201E), shape)
                .border(1.dp, Color(0xFF363636), shape)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    DebugLog.add("TEXTFIELD created")
                    EditText(ctx).apply {
                        onFocusChangeListener = View.OnFocusChangeListener { _, hasFocus ->
                            DebugLog.add(if (hasFocus) "FOCUS gained" else "FOCUS lost")
                        }
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        setTextColor(android.graphics.Color.parseColor("#FAF8F7"))
                        setHintTextColor(android.graphics.Color.parseColor("#7E7D79"))
                        hint = "Message"
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        isSingleLine = false
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        minLines = 1
                        maxLines = 7
                        gravity = Gravity.TOP or Gravity.START
                        setPadding(0, 0, 0, 0)
                        setLineSpacing(0f, 1.0f)
                        // Writing back into the Compose state keeps `text` honest without rebuilding the
                        // view: the listener only records, it never re-renders the field.
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                                text = s?.toString() ?: ""
                            }
                            override fun afterTextChanged(s: Editable?) {}
                        })
                    }
                },
                onRelease = {
                    DebugLog.add("TEXTFIELD disposed")
                }
            )
        }
    }
}
