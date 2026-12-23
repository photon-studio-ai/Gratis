// E (owner's order, 2026-12-23): THE BOTTOM BAR UNDER THE RESTING COMPOSER BOX.
//
// The owner's px on his 1080x2400 phone (all measured from the screen's top-left):
//   - the closed box outline now rests on y 2014..2168 (was 2155..2309), so the dock's own top is 2168
//     and it is 2400 - 2168 = 232 px tall (COMPOSER_RESTING_LIFT_PX);
//   - four icons, about 57 px, centred at x 216, 432, 648, 864 and y 2279: Chats, Projects, Code, Artifacts;
//   - Chats selected: a pill x 125..307, y 2218..2339 (182 x 121 px), fill #292929, icon #EEEEEE;
//     the other three icons are #808080;
//   - each icon opens what the same side-menu (drawer) row opens: chats -> CHATS, projects -> PROJECTS,
//     code -> CODE, artifacts -> ARTIFACTS.
// The bar lives in the chat screen only, below the composer. It slides down with the keyboard by the
// same lift the box gets (composerDockLiftPx): 0 while the keyboard is closed, 787 px at the owner's
// 832 px keyboard, which puts its top at 2955 px - wholly off the 2400 px screen, hidden.
// The gesture area stays the page's own #181818 (the page is drawn behind it by ChatScreen).
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Every measurement of the bottom dock, in the owner's px plus the one dp conversion. */
object DockSpec {
    /** Centre x of the four icons: 216, 432, 648, 864 -> one pitch of 216 px, the row 864 px wide. */
    const val FirstCentrePx = 216f
    const val PitchPx = 216f
    /** "About 57 px": the drawables' ink spans 20 of their 24-unit viewport, so 24.5 dp paints 56.2 px. */
    const val IconPx = 57f
    const val IconBoxDp = 24.5f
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
    /** Pill top measured from the dock's own top: 2218 - 2168 = 50 px. */
    const val PillTopFromDockTopPx = 50f
    /** The four rows in the owner's order, with the same destinations the drawer rows open. */
    val Rows = listOf(
        "chats" to "Chats",
        "projects" to "Projects",
        "code" to "Code",
        "artifacts" to "Artifacts",
    )

    internal fun iconRes(key: String): Int = when (key) {
        "chats" -> com.gratis.app.R.drawable.ic_chat
        "projects" -> com.gratis.app.R.drawable.ic_projects
        "code" -> com.gratis.app.R.drawable.ic_code
        else -> com.gratis.app.R.drawable.ic_artifacts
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
    // The icon BOX is centred on the owner's y 2279: its top = 111 px - half the box (24.5 dp / 2).
    val iconTopDp = composerDpFromPx(DockSpec.IconCentreFromDockTopPx).dp - DockSpec.IconBoxDp.dp / 2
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
                        .clickable { onSelect(key) }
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
                    Icon(
                        painter = painterResource(DockSpec.iconRes(key)),
                        contentDescription = null,
                        tint = if (active) DockSpec.SelectedInk else DockSpec.OtherInk,
                        modifier = Modifier
                            .padding(top = iconTopDp)
                            .size(DockSpec.IconBoxDp.dp)
                            .testTag("dock_icon_$key")
                    )
                }
            }
        }
    }
}
