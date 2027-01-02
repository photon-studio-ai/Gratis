// THE COMPOSER'S REAL LAYOUT BOUNDS AND ITS REAL INK, measured on the owner's own canvas.
//
// Everything here runs on the 1080 x 2400 px reference canvas: `w393dp-h873dp-440dpi` is 393 x 873 dp at
// 440 dpi, so Android renders 1 dp = 2.75 px - the factor every target in COMPOSER_TODO.md is converted
// with. A bound is asserted in dp (px / 2.75) with a half-dp tolerance, which is smaller than one of the
// owner's screen pixels, so a unit slip or a moved edge fails the build.
//
// WHY THE COMPOSER IS RENDERED DIRECTLY, AND WHY IT IS TOLD WHICH SIDE OF THE KEYBOARD IT IS ON: a JVM
// test has no keyboard, and the running environment may even report one that is not there. Left to
// itself the composer therefore renders as if the keyboard were up, which measures the OPEN card and
// silently passes closed-bar assertions that only look at x or at ink size. The tests pass
// `keyboardVisibleOverride` so the state is stated, never guessed - the same hoisted-state pattern the
// composer already uses for progress, position and line count.
//
// THE PAGE PADDING IS MIRRORED FROM ChatScreen USING THE SAME CONSTANTS, so the outer edges are the ones
// the app really places: 44 px at the sides and 47 px of clearance underneath.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.COMPOSER_BOTTOM_GAP_PX
import com.gratis.app.ui.COMPOSER_SIDE_INSET_PX
import com.gratis.app.ui.VoiceComposer
import com.gratis.app.ui.composerDpFromPx
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerGeometryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    /** The px-per-dp the owner's phone really uses. Kept local so the test states the fact it relies on. */
    private val pxPerDp = 2.75f

    private var captureCount = 0

    /**
     * Renders the composer the way ChatScreen does: on the page colour, inside the page's own insets.
     * [keyboardUp] states which side of the keyboard is being measured.
     */
    private val keyboardUp = mutableStateOf(false)
    private var contentSet = false

    /** Renders ONCE, then states which side of the keyboard the composer is on (a test cannot setContent twice). */
    private fun setComposer(up: Boolean = false) {
        if (!contentSet) {
            contentSet = true
            compose.setContent {
                GratisTheme(darkTheme = true) {
                    // BottomCenter: in ChatScreen the composer is the last child of a full-height Column,
                    // so it sits at the bottom of the page. A plain Box would put it at the top and the
                    // "47 px of clearance underneath" would be measured against the wrong edge.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .testTag("gratis_root_probe")
                            .background(Color(0xFF191919))
                            .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                            .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        VoiceComposer(
                            onSend = {},
                            modelLabel = "Gratis 1 Medium",
                            onModelClick = {},
                            keyboardVisibleOverride = keyboardUp.value,
                        )
                    }
                }
            }
        }
        keyboardUp.value = up
        compose.waitForIdle()
    }

    private fun boundsDp(tag: String): Rect {
        val density = compose.activity.resources.displayMetrics.density
        val px = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return Rect(px.left / density, px.top / density, px.right / density, px.bottom / density)
    }

    private fun assertNear(expectedDp: Float, actualDp: Float, label: String) {
        assertEquals(label, expectedDp, actualDp, 0.5f)
    }

    /** A real pixel capture of one node, so an INK size (what the owner measures) is proven. */
    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "composer-geometry-${captureCount++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /** Inclusive ink bounding box [left, top, right, bottom] inside a region, above a brightness floor. */
    private fun inkBox(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, minBrightness: Int): IntArray {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in y0 until minOf(y1, bmp.height)) {
            for (x in x0 until minOf(x1, bmp.width)) {
                val pixel = bmp.getPixel(x, y)
                val sum = ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                if (sum / 3 >= minBrightness) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        return intArrayOf(left, top, right, bottom)
    }


    /**
     * The topmost ink ROW in a band, ignoring the tallest [skipColumns] columns. The caret is drawn just
     * before the first letter and is 66 px tall, so a plain bounding box reports the caret's top; the words
     * themselves start lower. Skipping the tallest columns gives the letter's cap top, which is the number
     * the owner measured (60 px).
     */
    private fun inkTopSkipping(
        bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int, minBrightness: Int, skipColumns: Int,
    ): Int {
        val tops = ArrayList<Int>()
        for (x in x0 until minOf(x1, bmp.width)) {
            for (y in y0 until minOf(y1, bmp.height)) {
                val pixel = bmp.getPixel(x, y)
                val sum = ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                if (sum / 3 >= minBrightness) {
                    tops.add(y)
                    break
                }
            }
        }
        tops.sort()
        require(tops.size > skipColumns) { "no ink found in the band" }
        return tops[skipColumns]
    }

    /**
     * B1: the TOP of every line of text in one band, found by walking the rows and recording where ink starts
     * after a gap. Each line of letters starts at its cap top, so the distance between two starts is the line
     * height on screen - the number the owner measured as 66 px.
     */
    private fun inkRunStarts(
        bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int, minBrightness: Int,
    ): List<Int> {
        val starts = ArrayList<Int>()
        var inside = false
        for (y in y0 until minOf(y1, bmp.height)) {
            var hasInk = false
            for (x in x0 until minOf(x1, bmp.width)) {
                val pixel = bmp.getPixel(x, y)
                val sum = ((pixel shr 16) and 0xFF) + ((pixel shr 8) and 0xFF) + (pixel and 0xFF)
                if (sum / 3 >= minBrightness) { hasInk = true; break }
            }
            if (hasInk && !inside) starts.add(y)
            inside = hasInk
        }
        return starts
    }

    /**
     * B1. ONE line height in both states. The reference steps its lines 66 px apart (its 24.4 dp written as
     * px / 2.7, which is exactly 24 dp at this screen's 2.75), the first line's cap top is 56-58 px under the
     * fill top, and the text style must NOT change between the open and the closed card. Ours was 56 px
     * closed and 54 px open, so the gap grew 10 px per line and the text drifted 4 px on every keyboard open.
     *
     * WHAT IS ASSERTED, AND WHAT IS NOT: the box the field actually receives is the 24 sp (66 px) one in BOTH
     * states, and the card that holds it steps exactly 66 px per line. The JVM text engine's own reported
     * line step is NOT asserted: measured here it reports 57 px for a 24 sp box where the same engine reports
     * 56 px with no box at all, so that number belongs to the test font, not to the layout. The phone is where
     * the step is readable, and COMPOSER_TODO.md says so.
     */
    @Test
    fun b1TheLinesCarryTheSixtySixPxBoxInBothStates() {
        // The constant the style, the field and the card all share: 24 dp, which is 66 px on this screen.
        assertEquals(24f, com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP, 0.001f)
        assertEquals("line height px", 66f, com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP * pxPerDp, 0.5f)

        /** The style the field is really using, read back from the laid-out text. */
        fun fieldLineHeightSp(): Float {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            assertEquals("line count", 3, layout.lineCount)
            return layout.layoutInput.style.lineHeight.value
        }

        setComposer(up = true)
        compose.onNodeWithTag("chat_composer").performTextInput("a\nb\nc")
        compose.waitForIdle()
        assertEquals(
            "open line box the text engine received (24 sp = 66 px)",
            com.gratis.app.ui.COMPOSER_LINE_HEIGHT_DP, fieldLineHeightSp(), 0.01f
        )
        val openCardPx = boundsDp("composer_pill").height * pxPerDp

        // The SAME style with the keyboard down: this is the state that used to drift, so its box must be
        // identical and the card must keep the same height.
        setComposer(up = false)
        compose.waitForIdle()
        assertEquals("closed line box the text engine received", 24f, fieldLineHeightSp(), 0.01f)
        val shutCardPx = boundsDp("composer_pill").height * pxPerDp
        assertEquals("the card changed height when only the keyboard changed", openCardPx, shutCardPx, 2f)
        assertEquals("three-line card px (287 + 2 x 66)", 419f, shutCardPx, 2f)
    }

    // B2. THE CARD'S HEIGHT IS ITS CONTENT, IN BOTH DIRECTIONS. One line is 287 px, every extra line is
    // +66 px, SEVEN is the ceiling (683 px), and DELETING lines walks the SAME 66 px step back down. Ours
    // stayed at the six-line height with 0-3 lines inside it for 140+ frames, because the height waited for
    // a layout callback that did not arrive while the field was clamped. The count is measured from the text.
    @Test
    fun b2TheCardHeightFollowsTheTextUpAndDownBySixtySixPx() {
        setComposer(up = true)
        /** 287 px at one line, plus exactly 66 px for each line after it. */
        fun expectedPx(lines: Int) = 287f + 66f * (lines - 1)
        fun heightPx() = boundsDp("composer_pill").height * pxPerDp

        // UP: one line at a time, each step exactly 66 px on the owner's screen.
        // D2: the ceiling is SEVEN lines now, so the walk goes all the way to it.
        var previousPx = 0f
        for (lines in 1..com.gratis.app.ui.COMPOSER_MAX_LINES) {
            compose.onNodeWithTag("chat_composer").performTextClearance()
            compose.onNodeWithTag("chat_composer")
                .performTextInput((1..lines).joinToString("\n") { "line $it" })
            compose.waitForIdle()
            val height = heightPx()
            assertEquals("card at $lines line(s)", expectedPx(lines), height, 2f)
            if (lines > 1) assertEquals("growth step to $lines lines px", 66f, height - previousPx, 2f)
            previousPx = height
        }

        // DOWN: the same curve backwards, with the SAME 66 px step, so deleting shrinks the card.
        for (lines in com.gratis.app.ui.COMPOSER_MAX_LINES - 1 downTo 1) {
            compose.onNodeWithTag("chat_composer").performTextClearance()
            compose.onNodeWithTag("chat_composer")
                .performTextInput((1..lines).joinToString("\n") { "line $it" })
            compose.waitForIdle()
            val height = heightPx()
            assertEquals("card after deleting back to $lines line(s)", expectedPx(lines), height, 2f)
            assertEquals("shrink step to $lines lines px", 66f, previousPx - height, 2f)
            previousPx = height
        }

        // EMPTY: one line's worth of card again - never the maximum height.
        compose.onNodeWithTag("chat_composer").performTextClearance()
        compose.waitForIdle()
        assertEquals("empty box height px", 287f, heightPx(), 2f)
    }

    // B2. The text is TOP-aligned in BOTH states: the field's own top is the same 44.5 px below the card's
    // outer top whatever the card's height, so nothing slides when lines are added or deleted.
    @Test
    fun b2TheTextIsTopAlignedSoTheFirstLineNeverMoves() {
        setComposer(up = true)
        compose.onNodeWithTag("chat_composer").performTextInput("one\ntwo\nthree")
        compose.waitForIdle()
        val openTopPx = (boundsDp("chat_composer").top - boundsDp("composer_pill").top) * pxPerDp

        setComposer(up = false)
        compose.waitForIdle()
        val shutTopPx = (boundsDp("chat_composer").top - boundsDp("composer_pill").top) * pxPerDp

        assertEquals("open field top px (the 44.5 px pad)", 44.5f, openTopPx, 1.5f)
        assertEquals("closed field top px", 44.5f, shutTopPx, 1.5f)
    }


    // B4. A TAP MUST NOT MOVE ANYTHING. Pressing the text, the empty area, an edge or the space between the
    // circles may not scroll the words: the owner filmed his first line jumping 51 -> 71 -> 292 -> 42 -> 219
    // px within four frames after a tap (his frames 531-535). With six lines or fewer there is nothing that
    // needs scrolling, so the first line must not move by a single pixel.
    @Test
    fun b4ATapGridNeverMovesTheText() {
        setComposer(up = true)
        compose.onNodeWithTag("chat_composer").performTextInput("one\ntwo\nthree")
        compose.waitForIdle()

        /** The first line's own y inside the field - the number that jumped on the phone. */
        fun firstLineTopPx(): Float {
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            return results.single().getLineTop(0)
        }

        val before = firstLineTopPx()
        val card = boundsDp("composer_pill")
        val widthDp = card.right - card.left
        val heightDp = card.bottom - card.top

        // 10 x 3 points across the card, all above the circles' own row.
        for (i in 1..10) {
            val x = widthDp * i / 11f
            for (fraction in listOf(0.10f, 0.35f, 0.55f)) {
                val y = heightDp * fraction
                // The CARD is the node whose coordinates these are - the field is only as tall as its text,
                // so a card-relative point on the field would fall outside it.
                compose.onNodeWithTag("composer_surface", useUnmergedTree = true).performTouchInput {
                    // A node's touch space is its own pixel size, so dp becomes px with the real density.
                    click(Offset(x * pxPerDp, y * pxPerDp))
                }
                compose.waitForIdle()
                assertEquals(
                    "a tap at (${x.toInt()}, ${y.toInt()}) dp moved the first line",
                    before, firstLineTopPx(), 0.01f
                )
            }
        }
        // And it ends where B4's soak test expects: the full card, unchanged.
        assertEquals("card height after the taps px", 419f, boundsDp("composer_pill").height * pxPerDp, 2f)
    }

    // B5. THE TOOLBAR GOES WHEN THE KEYBOARD DOES. The owner watched "Paste | Select all" stay at its old
    // screen position while the card slid down underneath it and covered the text (his frames 597-601). The
    // platform toolbar is a CompositionLocal, so a fake one is installed here and the composer's requests are
    // recorded: hiding the keyboard must hide it, and the card must fold on the same event.
    // OWNER'S ORDER 2026-12-21: "B is fine on everything, so B stays as the composer. Do NOT put back any
    // of the removed pieces (B1 to B5 are cancelled)." The old B5 behaviour - the composer itself telling
    // the platform selection toolbar to hide when the keyboard leaves - was part of the machinery the bare
    // composer removed. This test therefore pins what the KEPT composer does instead: it never touches the
    // platform toolbar (no hide, no show) and the card still folds to the 155 px bar on that same event.
    @Test
    fun b5TheComposerLeavesThePlatformToolbarAloneAndTheCardStillFolds() {
        val hides = mutableListOf<Int>()
        if (!contentSet) {
            contentSet = true
            compose.setContent {
                GratisTheme(darkTheme = true) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalTextToolbar provides object : TextToolbar {
                            override val status: TextToolbarStatus = TextToolbarStatus.Shown
                            override fun showMenu(rect: Rect, onCopyRequested: (() -> Unit)?,
                                                  onPasteRequested: (() -> Unit)?,
                                                  onCutRequested: (() -> Unit)?,
                                                  onSelectAllRequested: (() -> Unit)?) = Unit
                            override fun hide() { hides.add(1) }
                        }
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("gratis_root_probe")
                                .background(Color(0xFF191919))
                                .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
                                .padding(bottom = composerDpFromPx(COMPOSER_BOTTOM_GAP_PX).dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            VoiceComposer(
                                onSend = {},
                                modelLabel = "Gratis 1 Medium",
                                onModelClick = {},
                                keyboardVisibleOverride = keyboardUp.value,
                            )
                        }
                    }
                }
            }
            compose.waitForIdle()
        }

        keyboardUp.value = true
        compose.waitForIdle()
        val before = hides.size

        // The keyboard leaves. The bare composer owns no selection toolbar: it must ask the platform
        // toolbar for NOTHING, and the card must still fold on the same event.
        keyboardUp.value = false
        compose.waitForIdle()

        assertEquals(
            "the composer must not ask the platform toolbar to hide any more - the selection toolbar is the " +
                "platform's own business now (B5 cancelled by the owner 2026-12-21): $hides",
            before, hides.size
        )
        assertEquals("the card did not fold on the same event", 155f, boundsDp("composer_pill").height * pxPerDp, 2f)
    }
    // ITEM 0. The card's OUTER edges: 44 px at the sides (16 dp exactly) and 47 px of clearance underneath
    // (the owner gives 46 in item 0 and 48 in item 3, so the one constant sits inside both). Measured from
    // the app's own root, so Robolectric's display rounding cannot leak into the expectation.
    @Test
    fun item0TheCardOuterEdgesAreFortyFourPxSidesAnd47PxBelow() {
        setComposer(up = false)
        val root = boundsDp("gratis_root_probe")
        val card = boundsDp("composer_pill")

        assertNear(16f, card.left, "left margin dp (44 px at 2.75)")
        assertNear(16f, root.right - card.right, "right margin dp (44 px at 2.75)")
        assertNear(47f / pxPerDp, root.bottom - card.bottom, "bottom clearance dp (47 px at 2.75)")
        assertNear(992f, (card.right - card.left) * pxPerDp, "card width px")
    }

    // ITEM 6. The two OUTER heights, outline included: 155 px closed, 287 px open with one line, and 66 px
    // for every extra line. The open state is measured for real because the test states it.
    @Test
    fun item6TheBarIs155PxClosedAnd287PxOpenWithOneLine() {
        setComposer(up = false)
        assertNear(155f / pxPerDp, boundsDp("composer_pill").height, "closed bar height dp (155 px)")

        setComposer(up = true)
        assertNear(287f / pxPerDp, boundsDp("composer_pill").height, "open card, one line dp (287 px)")

        compose.onNodeWithTag("chat_composer").performTextInput("second line\nhere")
        compose.waitForIdle()
        assertNear(
            353f / pxPerDp, boundsDp("composer_pill").height,
            "open card, two lines dp (287 + 66 px)"
        )
    }


    /**
     * ITEM 6, the owner's "Also" note: the closed bar's FILL is 148 px and needs 151, and the open one-line
     * card's fill is 283 against an outer 287. Fill means the #1F1F1F interior between the 2 px #3B3B3B
     * outline, so fill = outer - 4 px when the outline is drawn correctly. This reads the real pixels at a
     * column that carries neither text nor a button.
     */
    private fun fillHeightPx(bmp: Bitmap): Int {
        val x = (bmp.width * 0.60f).toInt()
        var top = -1
        var bottom = -1
        for (y in 0 until bmp.height) {
            val p = bmp.getPixel(x, y)
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            // #1F1F1F is 31; the border is 59 and the page is 25, so a small tolerance sees the fill alone.
            if (kotlin.math.abs(r - 31) <= 4 && kotlin.math.abs(g - 31) <= 4 && kotlin.math.abs(b - 31) <= 4) {
                if (top < 0) top = y
                bottom = y
            }
        }
        return if (top < 0) 0 else bottom - top + 1
    }

    /**
     * D4 — THE FILL IS THE OUTER HEIGHT MINUS TWO OUTLINES OF TWO PIXELS EACH.
     *
     * The owner's numbers: 151 closed and 283 open, where we showed 149 and 281. Both of ours were exactly
     * 2 px short, and both because the outline was written as `2 / 2.7` = 0.741 dp: at 2.75 px per dp that
     * renders 2.037 px, so the border spilled onto a THIRD row (he saw the pixel values 59 59 59) and the
     * #1F1F1F fill lost 3 px at each edge instead of 2. With the outline at exactly 2 px the fills are
     * 155 - 4 = 151 and 287 - 4 = 283 - his two numbers, from one fix.
     *
     * WHAT A ROBOLECTRIC CAPTURE CAN PROVE: the FILL is solid #1F1F1F at a column with no text and no
     * button, so the rows between the two borders are measurable here and now. The BORDER's own two rows
     * are asserted in dp arithmetic (ComposerHeightRuleTest.item5): a capture's row count is the renderer's,
     * not the screen's, and pretending otherwise would be measuring the test, not the phone.
     */
    @Test
    fun item6TheClosedBarFillIs151PxAndTheOpenOneLineFillIs283Px() {
        setComposer(up = false)
        val bar = capture("composer_pill")
        assertEquals("closed bar outer height px", 155f, bar.height.toFloat(), 1f)
        assertEquals(
            "closed bar fill height px (outer 155 - 2 x 2 px outline)", 151f, fillHeightPx(bar).toFloat(), 2f
        )

        setComposer(up = true)
        val card = capture("composer_pill")
        assertEquals("open one-line outer height px", 287f, card.height.toFloat(), 1f)
        assertEquals(
            "open one-line fill height px (outer 287 - 2 x 2 px outline)", 283f, fillHeightPx(card).toFloat(), 2f
        )

        // The one constant both numbers come from, stated where the fills are: 2 px, not 2.037 px.
        assertEquals(
            "the outline is two pixels of the owner's screen",
            2f,
            com.gratis.app.ui.COMPOSER_OUTLINE_DP * pxPerDp,
            0.005f
        )
    }

    // ITEM 7. The three circles are 99 px and sit 28 px from the card's OUTER bottom edge in BOTH states;
    // in the closed bar that also makes them 28 px from the outer top, i.e. centred. The pill is on the
    // same row as the circles.
    @Test
    fun item7TheCirclesAre99PxAnd28PxFromTheOuterEdges() {
        for (up in listOf(false, true)) {
            setComposer(up)
            val card = boundsDp("composer_pill")
            for ((label, tag) in listOf(
                "plus" to "attach_file",
                "mic" to "mic_input",
                "disc" to "voice_mode",
            )) {
                val bounds = boundsDp(tag)
                val where = if (up) "open" else "closed"
                assertNear(99f / pxPerDp, bounds.height, "$where $label height dp (99 px)")
                assertNear(28f / pxPerDp, card.bottom - bounds.bottom, "$where $label clearance below dp")
                if (!up) {
                    assertNear(28f / pxPerDp, bounds.top - card.top, "closed $label clearance above dp")
                }
            }
            assertNear(boundsDp("attach_file").top, boundsDp("model_picker").top, "pill row top dp")
        }
    }

    // ITEM 8. The owner's numbers are ink sizes in SCREEN PX, so this measures ink in a real capture. The
    // plus is #ECECEC (236) and the placeholder beside it is #A3A3A3 (163), so the 200 floor sees the plus
    // alone. The mic is #C8C8C8 (200) in a cell left of the white voice disc, so a 150 floor sees it alone.
    @Test
    fun item8ThePlusAndTheMicInkAreTheOwnersPixelSizes() {
        setComposer(up = false)
        val card = capture("composer_pill")
        assertTrue(
            "the captured closed bar is ${card.width} x ${card.height} px; expected about 992 x 155 px",
            card.width in 985..1000
        )

        val plus = inkBox(card, 20, 15, 140, card.height - 15, 200)
        assertEquals("plus ink width px", 46f, (plus[2] - plus[0] + 1).toFloat(), 2f)
        assertEquals("plus ink height px", 46f, (plus[3] - plus[1] + 1).toFloat(), 2f)

        val mic = inkBox(card, 725, 15, 845, card.height - 15, 150)
        // ROUND 23 PART 5: the Lucide mic keeps the owner's 50 px width; its ink box is 16 x 22 units, so
        // the height is 68.75 px (was 56 px with the old hand-drawn mic).
        assertEquals("mic ink width px", 50f, (mic[2] - mic[0] + 1).toFloat(), 2f)
        assertEquals("mic ink height px", 68.75f, (mic[3] - mic[1] + 1).toFloat(), 3f)
    }

    // ITEM 9. The words: x 212 with the keyboard down, x 82 with it up (the owner's two positions, 130 px
    // apart), a line box centred on the circles, and the glyph top 60 px under the outer top when open.
    @Test
    fun item9TheWordsSitAtX212ClosedAndX82Open() {
        setComposer(up = false)
        var card = boundsDp("composer_pill")
        var placeholder = boundsDp("composer_placeholder")
        assertNear(
            166.75f / pxPerDp, placeholder.left - card.left,
            "closed placeholder origin inside the card dp (166.75 px)"
        )
        assertNear(
            77.5f / pxPerDp, (placeholder.top + placeholder.bottom) / 2f - card.top,
            "closed placeholder centre dp (77.5 px from the outer top)"
        )
        // A capture of the card starts at the card's OWN left edge, so the screen's 44 px margin is not in
        // it: x 212 of the screen is x 168 of the capture.
        var shot = capture("composer_pill")
        // The plus's own ink reaches x 100 of the capture, so the band starts to the right of it.
        var ink = inkBox(shot, 130, 2, 560, 140, 120)
        assertEquals("closed placeholder ink left px", 168f, ink[0].toFloat(), 3f)
        assertEquals(
            "closed placeholder ink top px", 60f,
            inkTopSkipping(shot, 150, 210, 2, 140, 120, 8).toFloat(), 3f
        )

        setComposer(up = true)
        card = boundsDp("composer_pill")
        placeholder = boundsDp("composer_placeholder")
        assertNear(
            36.75f / pxPerDp, placeholder.left - card.left,
            "open placeholder origin inside the card dp (36.75 px)"
        )
        shot = capture("composer_pill")
        // With the keyboard up the words start LEFT of the plus, so both bands stop before the plus's ink
        // at x 54 and the letter's apex (about x 48) is still inside them.
        ink = inkBox(shot, 10, 2, 52, 140, 120)
        assertEquals("open placeholder ink left px", 38f, ink[0].toFloat(), 3f)
        // The cap top is read in the narrow band between the caret (up to x 43) and the plus's ink (from
        // x 54): that band holds the apex of the first capital and nothing else bright.
        assertEquals(
            "open placeholder ink top px", 60f,
            inkTopSkipping(shot, 45, 53, 2, 140, 120, 0).toFloat(), 3f
        )
    }

    // ITEM 10. The caret is drawn by hand, so it is measured in pixels: 5 x 66 px of #EDEDED just before
    // the words. In the closed bar it is ALWAYS on, even though the field is not focused.
    @Test
    fun item10TheCaretIsFiveBySixtySixPxAndAlwaysVisibleWhenClosed() {
        setComposer(up = false)
        val bar = capture("composer_pill")
        // #EDEDED is 237 and the placeholder beside it is #A3A3A3 (163), so 210 sees only the caret.
        val caret = inkBox(bar, 140, 2, 200, bar.height - 2, 210)
        assertEquals("caret width px", 5f, (caret[2] - caret[0] + 1).toFloat(), 2f)
        assertEquals("caret height px", 66f, (caret[3] - caret[1] + 1).toFloat(), 2f)
        assertEquals("caret left px", 166f, caret[0].toFloat(), 3f)
        assertEquals("caret top px", 44.5f, caret[1].toFloat(), 3f)
    }

    // ITEM 11. The pill's height and its two text paddings, measured on the real nodes.
    @Test
    fun item11ThePillIs99PxTallWithA46PxAndA44PxTextPad() {
        setComposer(up = true)
        val pill = boundsDp("model_picker")
        assertNear(99f / pxPerDp, pill.height, "pill height dp (99 px)")

        val name = boundsDp("model_pill_name")
        val effort = boundsDp("model_pill_effort")
        assertNear(46f / pxPerDp, name.left - pill.left, "text pad start dp (46 px)")
        assertNear(44f / pxPerDp, pill.right - effort.right, "text pad end dp (44 px)")
    }

    // ITEM 2. A box that holds text never shrinks: with the keyboard DOWN it keeps its FULL height (287 px
    // for one line) and there is no one-line "..." preview any more. Only an empty box morphs to the bar.
    @Test
    fun item2ABoxWithTextKeepsItsFullHeightWhenTheKeyboardIsDown() {
        setComposer(up = false)
        assertNear(155f / pxPerDp, boundsDp("composer_pill").height, "empty bar height dp (155 px)")

        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()

        assertNear(
            287f / pxPerDp, boundsDp("composer_pill").height,
            "card height with text and no keyboard dp (287 px)"
        )
        assertTrue(
            "the one-line preview is still drawn; item 2 removed it",
            compose.onAllNodesWithTag("composer_preview").fetchSemanticsNodes().isEmpty()
        )
    }

    // ITEM 13. Enter makes a NEW LINE and does not send, and a 200-line paste is clamped to the seven-line
    // card. Sending would clear the box and drop the card back to 155 px, so the height IS the proof.
    @Test
    fun item13EnterAddsALineAndTwoHundredPastedLinesClampAtSix() {
        setComposer(up = true)

        compose.onNodeWithTag("chat_composer").performTextInput("first line")
        compose.waitForIdle()
        assertNear(287f / pxPerDp, boundsDp("composer_pill").height, "one line dp (287 px)")

        compose.onNodeWithTag("chat_composer").performTextInput("\nsecond line")
        compose.waitForIdle()
        assertNear(
            353f / pxPerDp, boundsDp("composer_pill").height,
            "two lines dp (287 + 66 px); a send would have cleared the box instead"
        )

        compose.onNodeWithTag("chat_composer").performTextInput("\n" + (1..200).joinToString("\n") { "line $it" })
        compose.waitForIdle()
        assertNear(
            683f / pxPerDp, boundsDp("composer_pill").height,
            "200 pasted lines clamp to the seven-line card dp (287 + 6 x 66 px)"
        )
    }
}
