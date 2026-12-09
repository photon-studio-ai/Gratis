package com.gratis.app.ui

// Every measurement the two Phase 0 screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
// also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object ChatSpec {
    const val ActionBarHeightDp = 48.3f     // 07: the bar is 133 px tall
    const val ActionBarWidthDp = 336.8f     // 07: 928 px wide
    const val ActionBarInsetDp = 16f        // 07: x 44 px = 16.0 dp from the screen edge
    const val ActionBarRadiusDp = 2.3f      // 07: fitted on the bar's own corner
    const val ActionBarLabelSp = 15.6f      // 07: the four labels' cap height resolves to 15.6 sp
    const val HighlightDp = 77.3f           // 07: the clay-brown selection block is 213 px tall
    const val HandleWidthDp = 20.0f         // 07: start handle 55 px wide
    const val HandleHeightDp = 24.3f        // 07: 67 px tall
}

// The code card, measured on study/screenshots/06-code-block-dark.jpg (1080x2400, 2.7551 px per dp).
//
// The card is the reply column: fill x 55..1024 px, outer top edge y=602, bottom y=2166.
// Its corner radius is fitted, not guessed. For every row of the arc the sub-pixel fill edge was read
// and compared against a circle, r - sqrt(r^2 - (r-dy)^2), over dy = 1..36:
//   top-left  r = 30.25 px = 10.98 dp   (RMS 0.38 px)
//   top-right r = 30.30 px = 11.00 dp
// The fit is stable across every edge threshold from 15 to 20 (10.5 .. 11.8 dp), so 11 dp is the number.
// An earlier note in MarkdownContent.kt called these corners square; it had measured the top of the BODY
// fill (y=712), which is 110 px inside the card and square by construction, not the card's own edge.
object CodeCardSpec {
    const val RadiusDp = 11f
}

// The v2 home screen, measured on study/screenshots-v2/v2-01-home-dark.jpg. Every number cites the
// measurement it came from. The screen is a clay spark, a question and a plan pill - not the ring and
// greeting the older reference had.

object ChatRowSpec {
    // The reference's title ink ends at y 191.6 dp and its time ink starts at 198.2 dp: a 6.6 dp ink
    // gap. Stacking the two Texts with no space merged their ink into one 34.8 dp band in our capture.
    const val TitleTimeGapDp = 2f
}

// Reference 25's settings cards, measured in study/measure/settings-screens.md. The rows are NOT on the
// page: they sit on cards slightly lighter than it, with a small radius and a 12 dp side margin.
