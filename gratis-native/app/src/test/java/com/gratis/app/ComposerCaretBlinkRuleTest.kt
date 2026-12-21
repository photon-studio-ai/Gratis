package com.gratis.app

import com.gratis.app.ui.COMPOSER_CARET_BLINK_MS
import com.gratis.app.ui.COMPOSER_CARET_SOLID_MS
import com.gratis.app.ui.caretBlinkOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C1: the caret is SOLID for 500 ms after the last keystroke / Backspace / Enter / paste / tap / cursor
 * move / selection change, then OFF 500 ms, ON 500 ms, OFF 500 ms ... for ever.
 *
 * HONEST LIMIT: the pure function `caretBlinkOn` is the rule, and these tests prove the rule. The UI's
 * `delay` timer in `VoiceComposer` is NOT VERIFIED by a controlled-clock UI test: Compose's `mainClock`
 * cannot drive it (proven in the H1 round: `AndroidUiDispatcher` has no `Delay`, and a forever
 * `withFrameNanos` loop hangs `waitForIdle`). The on-phone blink therefore still needs the owner's own
 * recording; nothing here claims otherwise.
 */
class ComposerCaretBlinkRuleTest {

    @Test
    fun c1AfterATextChangeTheCaretIsSolidForHalfASecond() {
        // The owner's exact numbers: +0, +200 and +480 ms are still SOLID ON; +520 ms is the first blink
        // OFF; +1020 ms is the first blink ON again.
        assertTrue("t=0 must be on", caretBlinkOn(0L))
        assertTrue("t=200 must be on", caretBlinkOn(200L))
        assertTrue("t=480 must be on", caretBlinkOn(480L))
        assertFalse("t=520 must be off", caretBlinkOn(520L))
        assertTrue("t=1020 must be on", caretBlinkOn(1020L))

        // The two durations are the owner's 500 ms each.
        assertEquals(500L, COMPOSER_CARET_SOLID_MS)
        assertEquals(500L, COMPOSER_CARET_BLINK_MS)

        // The solid phase ends exactly at 500 ms, and the first off phase is the 500 ms that follows.
        assertTrue("t=499 is still solid", caretBlinkOn(499L))
        assertFalse("t=500 is the first off frame", caretBlinkOn(500L))
        assertFalse("t=999 is still off", caretBlinkOn(999L))
        assertTrue("t=1000 is on again", caretBlinkOn(1000L))
        assertFalse("t=1500 is off again", caretBlinkOn(1500L))
    }

    @Test
    fun c1TheCaretNeverGoesOffWhileTypingAtANormalPace() {
        // Events every 300 ms for 5 s. Between two events the elapsed time since the last event is always
        // less than 300 ms, which is under the 500 ms solid phase, so the caret must be ON at every one of
        // those instants - the owner's "12 frames on / 12 off while typing" must not happen again.
        var eventAtMs = 0L
        while (eventAtMs <= 5000L) {
            for (elapsed in 0L until 300L) {
                assertTrue(
                    "caret went off ${elapsed}ms after an event at ${eventAtMs}ms",
                    caretBlinkOn(elapsed)
                )
            }
            eventAtMs += 300L
        }
        // One check at the edge: at 300 ms since the last event the caret is still solid.
        assertTrue(caretBlinkOn(300L))
    }

    @Test
    fun c1TheCaretStillBlinksWhenIdle() {
        // Once the solid phase is over the caret keeps blinking for ever: 500 ms off, 500 ms on, ...
        assertTrue("1020 is on", caretBlinkOn(1020L))
        assertFalse("1520 is off", caretBlinkOn(1520L))
        assertTrue("2020 is on", caretBlinkOn(2020L))
        assertFalse("2520 is off", caretBlinkOn(2520L))

        // And it does not stop: one more full cycle still alternates.
        assertTrue("3020 is on", caretBlinkOn(3020L))
        assertFalse("3520 is off", caretBlinkOn(3520L))
        assertTrue("4020 is on", caretBlinkOn(4020L))
    }
}
