package com.gratis.app.ui

// Every measurement the two Phase 0 screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
// also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object HomeSpec {
    // MEASURED, and this was a real defect until now: the ring's VISIBLE INK is 41.0 dp in BOTH
    // references (01-home-empty-dark x 484-596 px and v2-01-home-dark x 484-596 px, i.e. 113 / 2.7551).
    // GratisRing draws its ink as box * (2*120 + 36) / 512 = box * 276/512, so a 41 dp BOX renders only
    // 22.1 dp of ink - which is what our capture measured (ui ring 510-570 px = 22.1 dp). The old value
    // "41f" was the ink size being used as the box size, shrinking the owner's mark by 46 %. The box that
    // produces 41.0 dp of ink is 41.0 * 512 / 276 = 76.06 dp. The geometry itself is untouched: still
    // radius 120/512, stroke 36/512 and dot 34/512 out of logo.svg, so the ink/box ratio 276/512 - and
    // therefore the proportions of the mark - is exactly the owner's file, only drawn at the right size.
    const val RingDp = 76.06f         // ink = RingDp * 276/512 = 41.0 dp, as both references measure
    // RingStrokeDp and RingDotDp USED TO BE HERE and are deleted, on the lead's order (2026-12-07).
    // They were 5.2 and 5.6, commented "36 / 512 * 41", i.e. arithmetic on the OLD 41 dp box - so they
    // described a stroke and a dot 46 % too small. Nothing referenced them (grepped the whole source
    // tree: declaration only), and GratisRing() derives stroke 36/512 and dot 68/512 from the box
    // itself, so the two constants could only ever mislead. They were never measured numbers, only
    // arithmetic on a wrong one: deleting is honest, keeping a "corrected" copy would invite the next
    // reader to think a 5-ish dp stroke had been measured somewhere.
    const val GreetingDp = 26f        // the greeting ink is 26 css tall (UNUSED - kept only as the note)
    const val ComposerHeightDp = 52f  // 01: the pill runs y 2169..2311 px = 52 css
    const val ComposerSideDp = 16f
    const val ComposerControlDp = 36f // the "+", the mic and the voice disc are all 36 css
    const val ComposerBottomGapDp = 32.5f
    const val ComposerTextLeftDp = 73f
    const val ScreenWidthDp = 392f    // the reference is 1080 px / 2.755 = 392 css wide
    const val ScreenHeightDp = 871f
}

// Screens 22/23/24, measured in `study/measure/projects-artifacts.md` from the reference pixels.
// Every number here cites the measurement it came from; none is a design guess.

object HomeV2Spec {
    const val MarkDp = 41f               // v2-01: the spark's ink is 41.0 x 41.0 dp, centred on x 196
    const val QuestionSp = 22f            // v2-01: the question's ink is 22.1 dp tall
    const val QuestionLineSp = 28f        // one line, so the line box only has to hold the ink
    const val QuestionGapDp = 18.1f       // v2-01: spark bottom 421.8 -> question top 439.9
    const val PlanPillHeightDp = 35.9f    // v2-01: the pill is 145.9 x 35.9 dp
    const val PlanPillPadDp = 16f         // side padding that produces the measured 145.9 dp width
    const val PlanGapDp = 41.4f           // v2-01: question bottom 461.7 -> pill top 503.1
    const val PlanSp = 14f                // v2-01: the pill's label ink is 13.1 dp tall
}

// Reference 18's chat rows, measured in study/measure and re-checked against our own render.
