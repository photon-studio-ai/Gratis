package com.gratis.app.ui

// Every measurement the two Phase 0 screens use, in dp (= css px, see Type.kt for the scale note).
//
// Each number is copied from the web app, where it was measured from the reference screenshots:
// - the drawer numbers come from `study/screenshots/17-sidebar-open-dark.jpg` (css = px / 2.755) and are
// also mirrored as tokens in the web app's `app/css/theme.css` (`--drawer-*`);
// - the home numbers come from `study/screenshots/01-home-empty-dark.jpg` and `study/measure/01-home-empty-dark.md`.
// Keeping them in one object is what lets the JVM layout test assert them without an emulator.

object DrawerSpec {
    const val WidthDp = 359f          // --drawer-width: the edge sits at x 988 of 1080 px
    const val WordmarkLeftDp = 22.6f  // the reference's ink starts at 24 css; the serif's side bearing adds 1.4
    // Documentation only, kept so the reference's own number is not lost: the wordmark's INK top, measured
    // on 17-sidebar-open-dark.jpg. The padding that produces it is WordmarkTopDp below; this constant is
    // what that padding is checked against, and no code positions anything with it directly.
    const val WordmarkTopInkDp = 67.15f

    // ---- the drawer's vertical rhythm, re-measured 2026-12-07 --------------------------------------
    // WHY THESE ARE NAMED NOW. Until today the top block's three gaps were the literals 24.dp, 18.dp and
    // 4.dp inside DrawerScreen, and the bottom row's was 12.dp, so the only way to judge them was to
    // read a rendered picture - and a render only arrives from a CI run. Measuring them against
    // 17-sidebar-open-dark.jpg found the drawer's whole top block sitting too low and two of its gaps
    // out of order. The reference and the capture share the same 42.5 dp status strip (that is
    // PhoneScreenshotTest.statusBarDp, and the reference's own clock ink sits 14.2..26.9 dp, centred on
    // it), so the two pictures are directly comparable in dp:
    //
    //                                    reference     ours (capture r15)   error
    //   wordmark ink top                  67.15 dp        75.50 dp           +8.35 too low
    //   first nav icon ink centre        136.84 dp       152.26 dp          +15.42 too low
    //   divider row                      340.82 dp       356.07 dp          +15.25 too low
    //   "Recents" label ink top          362.96 dp       374.94 dp          +11.98 too low
    //   first recents row ink top        401.80 dp       414.50 dp          +12.70 too low
    //   avatar ink bottom                838.80 dp       834.80 dp           -4.00 too HIGH
    //
    // and, read as frame-free gaps (ink-to-ink, which cancels the status strip entirely), the two gaps
    // that are genuinely wrong rather than merely displaced:
    //
    //   wordmark ink bottom -> first icon ink top :  39.2 dp reference,  44.3 dp ours  (+5.1, too loose)
    //   divider row        -> "Recents" ink top   :  22.1 dp reference,  18.9 dp ours  (-3.2, too tight)
    //
    // Each child of the Column shifts the moment the padding above it changes, so the four paddings are
    // solved as one chain and every anchor then lands ON the reference - residuals 0.00/0.00/0.00/0.00 dp,
    // and the two gaps that were actually wrong come out right too (39.2 and 22.1 dp):
    //   step 1  wordmark pad 24.0  -> 15.65 lifts everything 8.35 dp, wordmark ink onto 67.15 dp;
    //   step 2  nav pad      18.0  -> 11.10 lifts the rows a further 7.07 dp, so the divider row lands on
    //            340.82 dp and the nav label centre on 137.0 dp against the reference's measured 137.4;
    //   step 3  label pad     4.0  ->  7.27 lowers the "Recents" ink 3.27 dp relative to the divider,
    //            because it was 3.2 dp too close to it - ink onto 362.96 dp, a 22.14 dp gap;
    //   step 4  bottom pad   12.0  ->  8.0 lowers the avatar 4.0 dp, ink bottom onto 838.80 dp. This one
    //            is anchored to the screen bottom, not to the block above, so it is solved on its own.
    //
    // REVERTED TO 12.0 on 2026-12-07 after CI run 47864393275: at 8.0 the "+ New chat" pill's bottom landed
    // at 863.0 dp on an 871 dp screen, and BatchCTest.c5TheDrawerKeepsTheAvatarAndPillAboveTheGestureBar
    // requires it to stay 12 dp clear of the bottom (<= 859 dp). The 4 dp the avatar won was spent out of
    // the pill's safety margin, which is a real regression for a person on a gesture-bar phone, so the
    // measured 4 dp is given up rather than the margin. The other three paddings are unaffected: they were
    // solved from the block above and this one is anchored to the screen bottom.
    const val WordmarkTopDp = 15.65f
    const val NavTopDp = 11.1f
    const val SectionLabelTopDp = 7.27f
    const val BottomRowBottomDp = 12f
    const val NavPitchDp = 56.1f      // icon ink centres 136.9 -> 305.1 over four rows
    const val NavIconDp = 24f         // a 24 dp Lucide box paints the reference's 20 css of ink
    const val NavIconLeftDp = 25.8f
    const val NavLabelLeftDp = 60.3f
    const val DividerInsetDp = 16f
    const val RowPitchDp = 42.8f      // recents row ink tops 401.1 / 443.9 / 486.7 / 529.6
    const val RowIconDp = 12.3f
    const val RowIconLeftDp = 30.1f
    const val RowTextLeftDp = 61.3f
    const val HighlightInsetDp = 12f  // the highlight pill runs x 12..347 of the 359 dp drawer
    const val HighlightRadiusDp = 9.5f
    const val AvatarDp = 44f
    const val AvatarLeftDp = 16f
    const val PillWidthDp = 126f
    const val PillHeightDp = 44f
    const val PillRightEdgeDp = 343f  // = WidthDp - 16
}
