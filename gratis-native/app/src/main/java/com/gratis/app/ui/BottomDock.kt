// E (owner's order, 2026-12-23): THE BOTTOM BAR UNDER THE RESTING COMPOSER BOX.
//
// The owner's px on his 1080x2400 phone (all measured from the screen's top-left):
//   - the closed box outline rests on y 2014..2168 in the EMPTY chat (so the dock's own top is 2168 and
//     it is 2400 - 2168 = 232 px tall, COMPOSER_RESTING_LIFT_PX);
//   - four icons, about 57 px, centred at x 216, 432, 648, 864 and y 2279: Chats, Projects, Code, Artifacts;
//   - Chats selected: a pill x 125..307, y 2218..2339 (182 x 121 px), fill #292929, icon #EEEEEE;
//     the other three icons are #808080;
//   - each icon opens what the same side-menu (drawer) row opens: chats -> CHATS, projects -> PROJECTS,
//     code -> CODE, artifacts -> ARTIFACTS.
//
// ROUND 2 ITEM 3 (owner, 2026-12-23): "Draw all icons yourself" and these four shapes:
//   Chats      two overlapping FILLED chat bubbles (the front one cut out of the back one by a gap)
//   Projects   an open box (a tapered tray with its rim drawn) with two short lines stacked above
//   Code       a rounded square outline with < > inside
//   Artifacts  two overlapping, slightly tilted cards (rounded outlines)
// All four are Canvas drawings in this file - no drawable resource, no Material icon. The ink SIZES and
// CENTRES are the owner's unchanged numbers (about 57 px, x 216/432/648/864, y 2279).
//
// The bar is shown ONLY on an empty new chat (ChatScreen passes `showDock`); a chat with messages has no
// bar. The dock slides down with the keyboard by composerDockLiftPx: 0 while closed, 787 px at the
// owner's 832 px keyboard, putting its top at 2955 px - wholly off the 2400 px screen. The gesture area
// is the page's own #181818 (the page is drawn behind the dock by ChatScreen, and MainActivity hands the
// system navigation bar the same #181818).
package com.gratis.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Every measurement of the bottom dock, in the owner's px plus the one dp conversion. */
object DockSpec {
    /** Centre x of the four icons: 216, 432, 648, 864 -> one pitch of 216 px, the row 864 px wide. */
    const val FirstCentrePx = 216f
    const val PitchPx = 216f
    /** "About 57 px": each icon is its own Canvas drawing in a 57 px (20.727 dp) square box. */
    const val IconPx = 57f
    val IconBoxDp: Float = composerDpFromPx(IconPx)
    /** Chats' selected pill: x 125..307, y 2218..2339 on the screen -> 182 x 121 px. */
    const val PillWidthPx = 182f
    const val PillHeightPx = 121f
    val PillFill = Color(0xFF292929)
    val SelectedInk = Color(0xFFEEEEEE)
    val OtherInk = Color(0xFF808080)
    /** From the screen's bottom edge to the dock's top edge (= the resting box's bottom): 232 px. */
    const val HeightPx = 232f
    /** Icon centre y measured from the dock's own top: 2279 - 2168 = 111 px. */
    const val IconCentreFromDockTopPx = 111f
    /** The icon box's top: centre 111 minus half the 57 px box = 82.5 px from the dock's top. */
    const val IconTopFromDockTopPx = IconCentreFromDockTopPx - IconPx / 2f
    /** Pill top measured from the dock's own top: 2218 - 2168 = 50 px. */
    const val PillTopFromDockTopPx = 50f
    /** The four rows in the owner's order, with the same destinations the drawer rows open. */
    val Rows = listOf(
        "chats" to "Chats",
        "projects" to "Projects",
        "code" to "Code",
        "artifacts" to "Artifacts",
    )
}

/**
 * ITEM 3: ONE ICON, DRAWN BY US in a 57 x 57 px square. [tint] is the owner's #EEEEEE (selected) or
 * #808080; [cut] is what sits behind the icon (the pill #292929 when selected, the page #181818
 * otherwise) and is used for the gap between the Chats icon's two overlapping bubbles.
 */
internal fun DrawScope.drawDockIcon(key: String, tint: Color, cut: Color) {
    // Every coordinate below is in the owner's 57 px square, so the whole drawing scales with density.
    val s = size.width / 57f
    val stroke = 4f * s
    when (key) {
        "chats" -> {
            // TWO OVERLAPPING FILLED CHAT BUBBLES. The big bubble sits up-left with a tail at its
            // bottom-left; the small one sits in front, down-right. A 4 px cut of the background colour
            // around the small bubble is what separates the two fills, exactly as in the reference.
            drawRoundRect(
                color = tint,
                topLeft = Offset(1f * s, 1f * s),
                size = Size(40f * s, 38f * s),
                cornerRadius = CornerRadius(16f * s, 16f * s),
            )
            val tail = Path().apply {
                moveTo(9f * s, 31f * s)
                lineTo(1f * s, 52f * s)
                lineTo(21f * s, 38f * s)
                close()
            }
            drawPath(tail, tint)
            // The cut: the small bubble's outline inflated by 4 px, in the background colour.
            drawRoundRect(
                color = cut,
                topLeft = Offset(25f * s, 19f * s),
                size = Size(38f * s, 38f * s),
                cornerRadius = CornerRadius(16f * s, 16f * s),
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(30f * s, 24f * s),
                size = Size(26f * s, 26f * s),
                cornerRadius = CornerRadius(12f * s, 12f * s),
            )
            // ROUND 23 PART 5 (owner, 2026-01-02): "two filled rounded bubbles, clean gap between
            // them, both with small tails" — the small bubble gets its own small tail too.
            val smallTail = Path().apply {
                moveTo(47f * s, 45f * s)
                lineTo(55f * s, 53f * s)
                lineTo(39f * s, 50f * s)
                close()
            }
            drawPath(smallTail, tint)
        }
        "projects" -> {
            // TWO SHORT STACKED LINES above an OPEN BOX: the top line is the shorter (26 px), the second
            // line longer (40 px), then a tapered tray 50 px wide at the rim and 40 px at the base,
            // 31 px tall, drawn as a 4 px rounded outline with its top rim closed.
            drawRoundRect(
                color = tint,
                topLeft = Offset(15.5f * s, 1f * s),
                size = Size(26f * s, 4f * s),
                cornerRadius = CornerRadius(2f * s, 2f * s),
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(8.5f * s, 11f * s),
                size = Size(40f * s, 4f * s),
                cornerRadius = CornerRadius(2f * s, 2f * s),
            )
            // ROUND 23 PART 5 (owner, 2026-01-02): "Projects: rounded bottom corners, about 7 px
            // radius." The tray's two bottom corners are quadratic arcs of ~7 px (with the 4 px round
            // stroke the visible rounding is ~9 px).
            val box = Path().apply {
                moveTo(7f * s, 21f * s)
                lineTo(50f * s, 21f * s)
                lineTo(46.5f * s, 45f * s)
                quadraticBezierTo(45.8f * s, 52f * s, 39f * s, 52f * s)
                lineTo(18f * s, 52f * s)
                quadraticBezierTo(11.2f * s, 52f * s, 10.5f * s, 45f * s)
                close()
            }
            drawPath(
                box,
                tint,
                style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        "code" -> {
            // ROUND 23 PART 5 (owner, 2026-01-02): "Code: 48x48 box (now 51), slightly tighter
            // corners." The visible (outer) box is 48 px: centre-line 44 px + the 4 px stroke; the
            // outer corner radius is 11 px (was ~13 px): centre-line radius 9 px.
            drawRoundRect(
                color = tint,
                topLeft = Offset(6.5f * s, 6.5f * s),
                size = Size(44f * s, 44f * s),
                cornerRadius = CornerRadius(9f * s, 9f * s),
                style = Stroke(width = stroke),
            )
            val left = Path().apply {
                moveTo(24f * s, 20f * s)
                lineTo(15f * s, 28.5f * s)
                lineTo(24f * s, 37f * s)
            }
            val right = Path().apply {
                moveTo(33f * s, 20f * s)
                lineTo(42f * s, 28.5f * s)
                lineTo(33f * s, 37f * s)
            }
            drawPath(left, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(right, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        else -> {
            // TWO OVERLAPPING, SLIGHTLY TILTED CARDS: the back card up-right tilted +10 degrees clockwise,
            // the front card down-left tilted 8 degrees the other way; each 26 x 34 px, corner radius
            // 6 px, 4 px outline. The pivots are the cards' own centres, so the tilt is about the card
            // itself, and the whole ink stays inside the 57 px box (x 0.5..55, y 1..56).
            rotate(degrees = 10f, pivot = Offset(38f * s, 21f * s)) {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(25f * s, 4f * s),
                    size = Size(26f * s, 34f * s),
                    cornerRadius = CornerRadius(6f * s, 6f * s),
                    style = Stroke(width = stroke),
                )
            }
            rotate(degrees = -8f, pivot = Offset(17f * s, 36f * s)) {
                // ROUND 23 PART 5 (owner, 2026-01-02): "two rounded cards; front card HIDES the lines of
                // the back card (now lines cross)". Fill the front card's outer shape with the colour
                // behind the icon (the pill when selected, the page otherwise) BEFORE stroking it, so
                // the back card's lines never show through the front card.
                drawRoundRect(
                    color = cut,
                    topLeft = Offset(4f * s, 19f * s),
                    size = Size(26f * s, 34f * s),
                    cornerRadius = CornerRadius(6f * s, 6f * s),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(4f * s, 19f * s),
                    size = Size(26f * s, 34f * s),
                    cornerRadius = CornerRadius(6f * s, 6f * s),
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

/**
 * The dock. [selected] is the route-like key of the highlighted row ("chats" on the chat screen);
 * [onSelect] receives the key of the tapped row - the same keys the drawer's rows send.
 */
@Composable
internal fun ChatBottomDock(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val heightDp = composerDpFromPx(DockSpec.HeightPx).dp
    val rowWidthDp = composerDpFromPx(DockSpec.PitchPx * DockSpec.Rows.size).dp
    val cellWidthDp = composerDpFromPx(DockSpec.PitchPx).dp
    val pillWidthDp = composerDpFromPx(DockSpec.PillWidthPx).dp
    val pillHeightDp = composerDpFromPx(DockSpec.PillHeightPx).dp
    val pillRadiusDp = composerDpFromPx(DockSpec.PillHeightPx / 2f).dp
    val pillTopDp = composerDpFromPx(DockSpec.PillTopFromDockTopPx).dp
    val iconTopDp = composerDpFromPx(DockSpec.IconTopFromDockTopPx).dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp)
            .testTag("chat_bottom_dock")
    ) {
        Row(
            modifier = Modifier.align(Alignment.TopCenter).width(rowWidthDp).height(heightDp),
            verticalAlignment = Alignment.Top
        ) {
            DockSpec.Rows.forEach { (key, label) ->
                val active = selected == key
                Box(
                    modifier = Modifier
                        .width(cellWidthDp)
                        .height(heightDp)
                        // ROUND 23 self-check (owner, 2026-01-02): the dock cell is a big transparent box:
                        // a plain .clickable paints Material's bounded RECTANGLE ripple over the whole
                        // 216 x 232 px cell on a tap. The shared gratisTap gives the same 4 % press
                        // shrink + fade as every other button in the app, with NO ripple rectangle.
                        .gratisTap(onClick = { onSelect(key) })
                        .semantics {
                            contentDescription = "$label dock"
                            this.selected = active
                        }
                        .testTag("dock_$key"),
                    contentAlignment = Alignment.TopCenter
                ) {
                    if (active) {
                        Box(
                            modifier = Modifier
                                .padding(top = pillTopDp)
                                .size(pillWidthDp, pillHeightDp)
                                .clip(RoundedCornerShape(pillRadiusDp))
                                .background(DockSpec.PillFill)
                                .testTag("dock_pill_$key")
                        )
                    }
                    // ITEM 3: our own icon. The cut colour follows what is really behind it: the pill
                    // when this row is selected, the page (#181818) otherwise.
                    Canvas(
                        modifier = Modifier
                            .padding(top = iconTopDp)
                            .size(DockSpec.IconBoxDp.dp)
                            .testTag("dock_icon_$key")
                    ) {
                        drawDockIcon(
                            key = key,
                            tint = if (active) DockSpec.SelectedInk else DockSpec.OtherInk,
                            cut = if (active) DockSpec.PillFill else ChatPageFill,
                        )
                    }
                }
            }
        }
    }
}
