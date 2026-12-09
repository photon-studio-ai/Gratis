package com.gratis.app.ui

// Every measurement the two Phase 0 screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
// also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object GratisShellSpec {
    const val PanelTopDp = 98.36f       // v2: the panel's top edge, y 271 px
    const val PanelRadiusDp = 27.6f     // v2: corner circle fit, r = 76 px
    const val HeaderPillDp = 43.9f      // v2: the header's rounded pill buttons are 43.6-44.6 dp
    const val HeaderPillInsetDp = 16.0f // v2: the left pill starts at x 16.0
    // v2-01: the glyph INSIDE a header pill is 18.1 dp of ink (50 px / 2.7551), and the pill carries no
    // glyph taller than that. ic_private spans y 2..22 of a 24 viewBox plus a 1.5 stroke, so its ink is
    // box * 21.5/24: a 20 dp box paints 17.9 dp (0.2 dp off the reference) and its right edge lands at
    // 362.8 dp against the reference's 363.3. The 24 dp default painted 21.5 and was 3.7 dp too tall.
    const val HeaderMarkDp = 20f
}

// Reference 07's long-press action bar, measured in study/measure/chat-menus.md (§2 and §4). Every number
// here cites the measurement it came from. The bar is the ODD ONE OUT in the whole design: 2.3 dp radius
// where every other surface is 11-24 dp, and #424242 where every other surface is #20201E.
