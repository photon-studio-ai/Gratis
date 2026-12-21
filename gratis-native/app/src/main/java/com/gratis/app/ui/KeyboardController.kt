// F2 — THE ONE GATE FOR EVERY KEYBOARD AND FOCUS CHANGE THE COMPOSER MAKES.
//
// The owner's rule (recording 1000433162): the ONLY things that may hide the keyboard are the keyboard's
// own close button, the system back gesture, and sending a message. Touching text, the selection handles,
// or the Copy / Paste / Cut / Select all toolbar must NEVER change focus or the keyboard state - doing so
// was the bug: the keyboard closed (3-5 frame slide), the handle stayed floating at the old place, and the
// next tap reopened it (7 times in his video: frames 571, 598, 660, 686, 751, 776).
//
// EVERY focus.clearFocus, focusRequester.requestFocus, keyboard.show() and keyboard.hide() in the composer
// goes through KeyboardController.request(show, reason). The `reason` is a plain sentence naming the event
// that asked, so a phone's logcat answers "which call fired on a handle touch?" in one line. It is the only
// way a future regression can be traced without guessing, and it is also what lets a test inject a
// recording fake and assert that a selection gesture produced ZERO hide and ZERO show requests.
package com.gratis.app.ui

import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.SoftwareKeyboardController

/** F2: the single entry point for every keyboard/focus change in the composer. */
interface KeyboardController {
    /**
     * @param show true to focus the field and raise the keyboard, false to clear the focus and lower it.
     * @param reason a plain sentence naming the event that asked - carried through so it can be logged.
     */
    fun request(show: Boolean, reason: String)
}

/**
 * The production controller: two platform objects the composer already holds, behind one call.
 *
 * `show` requests the focus FIRST and the keyboard SECOND - a keyboard shown for an unfocused field is
 * closed again by the platform. `hide` clears the focus (force = true, so it also drops a stale focus that
 * would swallow the next request) and then asks the keyboard down.
 */
internal class PlatformKeyboardController(
    private val keyboard: SoftwareKeyboardController?,
    private val focus: FocusManager,
    private val focusRequester: FocusRequester,
) : KeyboardController {
    override fun request(show: Boolean, reason: String) {
        DebugLog.add(if (show) "KEYBOARD show" else "KEYBOARD hide", reason)
        if (show) {
            focusRequester.requestFocus()
            keyboard?.show()
        } else {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }
    }
}
