package com.gratis.app.ui

// Every measurement the two Phase 0 screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
// also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object ProjectSpec {
    // 22: the field's outer box starts at y 109.6 dp IN THE PICTURE. The picture includes a status bar;
    // our body starts below BOTH the status bar and the 52 dp header band, i.e. at 94.5 dp. Using the
    // picture's absolute number as padding INSIDE the body put the field at 204.1 dp - a real 94.5 dp
    // error, caught by measuring our own capture. The value below is the padding the body needs.
    const val SearchTopDp = 15.1f         // = 109.6 (picture) - 94.5 (frame + header band)
    const val SearchHeightDp = 39.9f      // 22: 110 px tall
    const val SearchRadiusDp = 11.61f     // 22: refit by tracing the BORDER silhouette; r = 32 px,
                                          // rmse 0.71 px over 30 rows. The earlier 9.1 dp came from
                                          // fitting the fill instead, which the border hides.
    const val EmptyIconWidthDp = 68.6f    // 22: the tray illustration is 189 x 211 px
    const val EmptyIconHeightDp = 76.6f
    const val EmptyTextGapDp = 25.4f      // 22: illustration bottom 442.1 -> first text top 467.5

    // WHY THE TWO NUMBERS ABOVE DID NOT PRODUCE THAT SIZE (found and measured 2026-12-07).
    // They are INK sizes, but `ic_archive.xml` is an 80 x 80 dp viewport whose ink only covers
    // x 20.5..59.5 (39 units) and y 24.5..57.5 (33 units) of it - stroke 3, round caps. `Icon` also
    // draws a painter with ContentScale.Fit, so the 80 x 80 painter was fitted as a 68.6 dp SQUARE
    // centred in the 68.6 x 76.6 box. The ink therefore painted at its own scale inside that square:
    //   lid  (39/80 x 68.6) = 33.44 dp   <- the widest row
    //   tray (31/80 x 68.6) = 26.58 dp
    // Our capture agrees to within antialiasing: 93 px = 33.75 dp lid, 73 px = 26.50 dp tray
    // (review/latest/projects-empty-dark.png, ink rows y 1306..1383 px). So the composable DID pass
    // 68.6 dp to .size(); the glyph simply drew at its intrinsic size instead of being grown to it.
    // Scaling by viewport / ink width makes the INK carry the measured 68.6 dp, while the LAYOUT box
    // stays EmptyIconWidthDp x EmptyIconHeightDp, so EmptyTextGapDp still measures from the same edge.
    // The scaled ink still lands inside the box, so nothing is clipped.
    // REDRAWN 2026-12-07 by the icon-a agent, because a uniform scale cannot change an ASPECT RATIO and
    // our old drawable was a wide tray (39 x 33 units = 1.18) against the picture's taller-than-wide
    // illustration (68.6 x 76.6 = 0.90). The old glyph also had the wrong SHAPE: the reference is THREE
    // elements - a short bar, a long bar, and the tray - not the two we drew.
    //
    // The redrawn ic_archive.xml is a 24-unit viewport whose ink is 20.7148 x 22.9996 units, i.e. aspect
    // 0.90066 against the picture's 0.8990 - 0.18 % off. Its pathData was checked three ways (ElementTree
    // parse, a pathData grammar walk, and a re-render), and rasterising it over the reference at the same
    // 50 %-coverage threshold disagreed on 0.52 % of pixels.
    //
    // THE SCALE MUST BE DERIVED FROM THE NEW VIEWPORT. It was 80/39 = 2.0513 for the old 80-unit file;
    // with a 24-unit viewport the same formula gives 24/20.7148 = 1.15859. Using the old constant here
    // would draw the icon 1.77x too large, so the two numbers below are changed together, never alone.
    const val EmptyIconArtViewportDp = 24f        // ic_archive.xml android:width/height, as redrawn
    const val EmptyIconArtInkWidthDp = 20.7148f   // its ink across, in viewport units
    const val EmptyIconScale = EmptyIconArtViewportDp / EmptyIconArtInkWidthDp  // = 1.15859
    // Result after scaling: ink 68.60 dp wide x 76.17 dp tall, against the picture's 68.6 x 76.6 -
    // 0.57 % short on height, where the previous drawable was 24 % short. The remaining 0.4 dp is
    // antialiasing at the coverage threshold, not a layout error.
    const val PillWidthDp = 149.5f        // 22: the white pill is 412 x 121 px
    const val PillHeightDp = 43.9f
    const val PillRightInsetDp = 16.0f    // 22: 44 px from the screen edge
    const val PillBottomInsetDp = 32.3f   // 22: 89 px from the bottom
}

// The v2 shell, measured on study/screenshots-v2/v2-01-home-dark.jpg (2026-12-05). The current app draws
// a darker page behind and one big rounded panel in front; this is the panel's geometry. The radius is a
// real circle fit (rmse 2.69 px over 76 rows of the corner), not an eyeballed round number.
