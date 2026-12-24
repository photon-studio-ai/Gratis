// ROUND 4 (owner, 2026-12-24): THE ADD-TO-CHAT SHEET (tap +).
//
// Same sheet and motion as the model menu: #181818, 100 px top corners, 60 % scrim over page + status
// bar, 78/88/96/98/100 % open at 33 ms steps, 150 ms close, follows the finger. The handle is 99 x 14 px
// 15 px below the top. The sheet RESTS at y=1263 and can be dragged up to y=126; dragging down closes.
// From the full open top (y=126) the content is: tiles at +209..+495 (Camera 33-357, Photos 379-702,
// Files 724-1047, 122 px grey circle icons); Record video +528..+682; Add to project ("None", >)
// +715..+889; Web search with a BLUE switch +922..+1076; Connectors > +1082..+1236 (shows "Coming
// soon"). The project chooser lists the app's existing projects plus "None".
package com.gratis.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.theme.InterTight

private enum class AddPage { MAIN, PROJECT }

private const val ADD_SHEET_H_PX = 2274f
private const val ADD_REST_TOP_PX = 1263f
private const val ADD_FULL_TOP_PX = 126f
private const val ADD_SIDE_PX = 33f
private const val ADD_CARD_RADIUS_PX = 44f
private const val ADD_TILE_TOP_PX = 209f
private const val ADD_TILE_H_PX = 286f
private const val ADD_TILE_GAP_PX = 22f
private const val ADD_TILE_CIRCLE_PX = 122f
private const val ADD_ROW_TOP_PX = 528f
private const val ADD_ROW_PX = 154f
private const val ADD_PROJECT_ROW_PX = 174f
private const val ADD_ROW_SIDE_PAD_PX = 33f
private const val ADD_PLATE_PX = 110f
private const val ADD_ROW_GAP_PX = 33f
private const val ADD_CONNECTORS_GAP_PX = 6f
private const val ADD_ROW_ICON_PX = 46f
private const val ADD_TILE_ICON_PX = 52f
private const val PROJECT_ROWS_START_PX = 221f

@Composable
internal fun AddToChatMenu(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    projectName: String,
    projects: List<ProjectChoice>,
    onSelectProject: (String?) -> Unit,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit,
    onRecordVideo: () -> Unit,
) {
    var page by remember { mutableStateOf(AddPage.MAIN) }
    var chosenProject by remember(projectName) { mutableStateOf(projectName) }
    var webOn by remember(webSearchEnabled) { mutableStateOf(webSearchEnabled) }
    var connectorsSoon by remember { mutableStateOf(false) }

    GratisSheetHost(
        sheetTag = "add_menu_sheet",
        scrimTag = "add_menu_scrim",
        sheetHeightPx = ADD_SHEET_H_PX,
        restTopPx = ADD_REST_TOP_PX,
        targetTopPx = ADD_REST_TOP_PX,
        snapRestTopPx = ADD_REST_TOP_PX,
        snapFullTopPx = ADD_FULL_TOP_PX,
        dragEnabled = true,
        pageKey = page,
        onBack = {
            if (page != AddPage.MAIN) {
                page = AddPage.MAIN
                true
            } else {
                false
            }
        },
        onDismiss = onDismiss,
    ) { controller ->
        // ROUND 5 ITEM 7: sequential page swap. Only the page currently drawn is composed; the target
        // page's top is handed to the host at request time. The sheet's top does not change between the
        // main page and the project chooser (both rest at 1263), but if it was dragged up it glides back
        // over 200 ms while the old content fades out and the new content fades in.
        SheetPageSwitcher(target = page, modifier = Modifier.fillMaxSize()) { shown ->
            val shownPage = shown as AddPage
            Box(Modifier.fillMaxSize()) {
                SheetHeader(
                    title = if (shownPage == AddPage.MAIN) "Add to chat" else "Add to project",
                    titleTag = if (shownPage == AddPage.MAIN) "add_menu_title" else "add_menu_project_title",
                    back = shownPage != AddPage.MAIN,
                    leftTag = if (shownPage == AddPage.MAIN) "add_menu_close" else "add_menu_back",
                    onLeftClick = {
                        if (shownPage != AddPage.MAIN) page = AddPage.MAIN else controller.close()
                    },
                )
                when (shownPage) {
                    AddPage.MAIN -> Box(Modifier.fillMaxSize().testTag("add_menu_main_page")) {
                    // Handle: 99 x 14 px, 15 px below the sheet top, centred.
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = sheetDp(15f))
                            .size(width = sheetDp(99f), height = sheetDp(14f))
                            .clip(RoundedCornerShape(50))
                            .background(SheetHandleFill)
                            .testTag("add_menu_handle"),
                    )

                    // Tiles at +209..+495: x 33-357, 379-702, 724-1047 (324/323/323 px wide, 22 px gaps).
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = sheetDp(ADD_TILE_TOP_PX), start = sheetDp(ADD_SIDE_PX), end = sheetDp(ADD_SIDE_PX)),
                        horizontalArrangement = Arrangement.spacedBy(sheetDp(ADD_TILE_GAP_PX)),
                    ) {
                        AddTile(
                            label = "Camera",
                            glyph = SheetGlyph.Camera,
                            tag = "add_menu_camera",
                            onClick = { if (controller.dismissNow()) onTakePhoto() },
                            modifier = Modifier.weight(1f),
                        )
                        AddTile(
                            label = "Photos",
                            glyph = SheetGlyph.Photos,
                            tag = "add_menu_photos",
                            onClick = { if (controller.dismissNow()) onPickImage() },
                            modifier = Modifier.weight(1f),
                        )
                        AddTile(
                            label = "Files",
                            glyph = SheetGlyph.Files,
                            tag = "add_menu_files",
                            onClick = { if (controller.dismissNow()) onPickFile() },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = sheetDp(ADD_ROW_TOP_PX), start = sheetDp(ADD_SIDE_PX), end = sheetDp(ADD_SIDE_PX)),
                    ) {
                        AddRow(
                            label = "Record video",
                            glyph = SheetGlyph.Video,
                            tag = "add_menu_record_video",
                            onClick = { if (controller.dismissNow()) onRecordVideo() },
                            showChevron = false,
                        )
                        Spacer(Modifier.height(sheetDp(ADD_ROW_GAP_PX)))
                        ProjectRow(
                            value = chosenProject,
                            onClick = { page = AddPage.PROJECT },
                        )
                        Spacer(Modifier.height(sheetDp(ADD_ROW_GAP_PX)))
                        WebSearchRow(
                            checked = webOn,
                            onCheckedChange = { next ->
                                webOn = next
                                onWebSearchChange(next)
                            },
                        )
                        Spacer(Modifier.height(sheetDp(ADD_CONNECTORS_GAP_PX)))
                        AddRow(
                            label = "Connectors",
                            glyph = SheetGlyph.Connectors,
                            tag = "add_menu_connectors_row",
                            onClick = { connectorsSoon = true },
                            trailing = if (connectorsSoon) {
                                {
                                    Text(
                                        "Coming soon",
                                        color = SheetMutedInk,
                                        fontFamily = InterTight,
                                        fontSize = 14.5.sp,
                                        maxLines = 1,
                                        modifier = Modifier.testTag("add_menu_connectors_soon"),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
                AddPage.PROJECT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("add_menu_project_page")
                            .padding(top = sheetDp(PROJECT_ROWS_START_PX), start = sheetDp(ADD_SIDE_PX), end = sheetDp(ADD_SIDE_PX)),
                    ) {
                        ProjectChoiceRow(
                            label = "None",
                            selected = chosenProject == "None",
                            tag = "add_menu_project_none",
                            onClick = {
                                chosenProject = "None"
                                onSelectProject(null)
                                page = AddPage.MAIN
                            },
                        )
                        projects.forEachIndexed { index, choice ->
                            Spacer(Modifier.height(sheetDp(6f)))
                            ProjectChoiceRow(
                                label = choice.name,
                                selected = chosenProject == choice.name,
                                tag = "add_menu_project_${choice.id}",
                                onClick = {
                                    chosenProject = choice.name
                                    onSelectProject(choice.id)
                                    page = AddPage.MAIN
                                },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun AddTile(
    label: String,
    glyph: SheetGlyph,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(sheetDp(ADD_TILE_H_PX))
            .clip(RoundedCornerShape(sheetDp(ADD_CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .testTag(tag)
            .padding(top = sheetDp(43f)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(sheetDp(ADD_TILE_CIRCLE_PX))
                .clip(CircleShape)
                .background(SheetPlate),
            contentAlignment = Alignment.Center,
        ) {
            SheetGlyphIcon(glyph = glyph, tint = SheetGlyphInk, glyphSize = sheetDp(ADD_TILE_ICON_PX))
        }
        Spacer(Modifier.height(sheetDp(24f)))
        Text(
            label,
            color = SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 17.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun AddRow(
    label: String,
    glyph: SheetGlyph,
    tag: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(ADD_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(ADD_CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .padding(horizontal = sheetDp(ADD_ROW_SIDE_PAD_PX))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowPlate(glyph)
        Spacer(Modifier.width(sheetDp(32f)))
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            SheetGlyphIcon(glyph = SheetGlyph.Chevron, tint = SheetMutedInk, glyphSize = sheetDp(26f))
        }
    }
}

@Composable
private fun ProjectRow(
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(ADD_PROJECT_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(ADD_CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .padding(horizontal = sheetDp(ADD_ROW_SIDE_PAD_PX))
            .testTag("add_menu_project_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowPlate(SheetGlyph.Project)
        Spacer(Modifier.width(sheetDp(32f)))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(sheetDp(5f)),
        ) {
            Text(
                "Add to project",
                color = SheetBodyInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                value,
                color = SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 15.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("add_menu_project_value"),
            )
        }
        SheetGlyphIcon(glyph = SheetGlyph.Chevron, tint = SheetMutedInk, glyphSize = sheetDp(26f))
    }
}

@Composable
private fun WebSearchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(ADD_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(ADD_CARD_RADIUS_PX)))
            .background(SheetCard)
            .padding(horizontal = sheetDp(ADD_ROW_SIDE_PAD_PX))
            .testTag("add_menu_web_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowPlate(SheetGlyph.Web)
        Spacer(Modifier.width(sheetDp(32f)))
        Text(
            "Web search",
            modifier = Modifier.weight(1f),
            color = SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AddSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun RowPlate(glyph: SheetGlyph) {
    Box(
        modifier = Modifier
            .size(sheetDp(ADD_PLATE_PX))
            .clip(CircleShape)
            .background(SheetPlate),
        contentAlignment = Alignment.Center,
    ) {
        SheetGlyphIcon(glyph = glyph, tint = SheetGlyphInk, glyphSize = sheetDp(ADD_ROW_ICON_PX))
    }
}

@Composable
private fun ProjectChoiceRow(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(ADD_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(ADD_CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .padding(horizontal = sheetDp(42f))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = if (selected) SheetBlue else SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 19.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) SheetTick(tag = tag + "_tick")
    }
}

/**
 * The Web search switch: the owner asked for a BLUE switch. Track 120 x 66 px, 52 px white thumb; ON
 * track #2977D5, OFF #373735; the thumb slides over 180 ms. The touch target is 48 dp (132 px) around it.
 */
@Composable
private fun AddSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val thumbOffset by animateDpAsState(
        targetValue = sheetDp(if (checked) 60f else 7f),
        animationSpec = tween(180),
        label = "add menu switch thumb",
    )
    val trackFill by animateColorAsState(
        targetValue = if (checked) SheetBlue else SheetSwitchOff,
        animationSpec = tween(180),
        label = "add menu switch track",
    )
    Box(
        modifier = Modifier
            .size(sheetDp(132f))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics {
                this[SheetSwitchTrackKey] = if (checked) SHEET_SWITCH_ON_ARGB else SHEET_SWITCH_OFF_ARGB
            }
            .testTag("add_menu_web_switch"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = sheetDp(120f), height = sheetDp(66f))
                .clip(RoundedCornerShape(50))
                .background(trackFill),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(sheetDp(52f))
                    .clip(CircleShape)
                    .background(SheetSwitchThumb),
            )
        }
    }
}
