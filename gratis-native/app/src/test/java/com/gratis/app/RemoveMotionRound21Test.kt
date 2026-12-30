// ROUND 21 ITEM 3 (owner, 2026-12-30): REMOVE ATTACHMENT.
//
// The owner's table: card and X shrink AND fade together in 130 ms; after that the box height, text and
// buttons animate in one smooth motion finished by 270 ms; the X is never outside the box; nothing
// overlaps (the model pill is gone before the collapsing "Ask Gratis" row can reach it).
package com.gratis.app

import com.gratis.app.ui.AttachmentMotion
import com.gratis.app.ui.pillRemovalFade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoveMotionRound21Test {
    @Test
    fun theRemovalTableIsTheOwners130Then270Table() {
        assertEquals("card + X beat is 130 ms", 130, AttachmentMotion.REMOVE_TILE_MS)
        assertEquals("the X starts with the card (no second beat)", 0, AttachmentMotion.REMOVE_X_DELAY_MS)
        assertEquals("the X shrinks over the card's own 130 ms", 130, AttachmentMotion.REMOVE_X_MS)
        assertEquals("the box waits for the card beat (start 130 ms)", 130, AttachmentMotion.REMOVE_BOX_START_MS)
        assertEquals("the box motion is 140 ms", 140, AttachmentMotion.REMOVE_LAST_BOX_MS)
        assertEquals("box finishes by 270 ms", 270, AttachmentMotion.REMOVE_BOX_START_MS + AttachmentMotion.REMOVE_LAST_BOX_MS)
        // The removal EVENT (for the survivors' old slots and their 170..380 ms slide) outlives the shift.
        assertEquals("event cleared after the shift ends", 400, AttachmentMotion.REMOVE_EVENT_CLEAR_MS)
        assertTrue(AttachmentMotion.REMOVE_EVENT_CLEAR_MS >= AttachmentMotion.REMOVE_SHIFT_DELAY_MS + AttachmentMotion.REMOVE_SHIFT_MS)
    }

    @Test
    fun thePillIsInvisibleBeforeTheCollapsingTextCanReachItsRow() {
        // While attachments remain (middle removal) the pill is untouched.
        assertEquals(1f, pillRemovalFade(0.5f, attachmentsEmpty = false), 0.001f)
        // Last attachment: full at the start of the card beat, and completely gone by lift 0.75 — before
        // the shrinking text row's bottom reaches the pill row (which happens below lift 0.625).
        assertEquals(1f, pillRemovalFade(1f, attachmentsEmpty = true), 0.001f)
        assertEquals(0f, pillRemovalFade(0.75f, attachmentsEmpty = true), 0.001f)
        assertEquals(0f, pillRemovalFade(0.625f, attachmentsEmpty = true), 0.001f)
        assertEquals(0f, pillRemovalFade(0f, attachmentsEmpty = true), 0.001f)
        // Mid-fade: 25 % of the lift range fades the pill.
        assertEquals(0.5f, pillRemovalFade(0.875f, attachmentsEmpty = true), 0.01f)
    }
}
