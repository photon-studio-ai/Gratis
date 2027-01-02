// "Add to chat" bottom sheet, moved out of ComposerBar.kt.
//
// GEOMETRY AND COLOUR ARE THE MEASURED ONES, from study/measure/sheets-screens.md sections 1 and 4
// (reference pictures 11-attach-options-dark.jpg and 10-plus-menu-dark.jpg, at 2.7551 px per dp):
// sheet fill #151515 with 43.3 dp top corners over a 33 % black scrim, grabber 36.28 x 5.45 dp in #343231,
// title cap 12.70 dp, content side inset 12 dp, tiles 117.6 x 103.83 dp on a 15.6 dp corner with a 7.6 dp
// gap, the "Add to project" row 63.18 dp with two text lines, the "Web search" row 55.94 dp as a stadium,
// every gap 12 dp, and both row fills #20201E. The switch is drawn in GREY (#373735 off, #6E6D69 on), not
// the reference's blue: AGENTS.md rule 23 allows no blue in Gratis, and a grey switch is the honest
// translation of the design, not a missing colour.
package com.gratis.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.R
import com.gratis.app.ui.theme.InterTight

// Every colour this sheet uses is declared here and nowhere else. The reference has exactly two surfaces
// inside the sheet (the sheet itself and the rows/tiles one step above it), one plate fill, one grabber, a
// primary ink per surface and one muted ink, so that is all this file declares.
private val AddSheetFill = Color(0xFF151515)          // sheet surface, measured 704 000 px of one value
private val AddSheetSurfaceFill = Color(0xFF20201E)   // tiles AND rows - the reference's only other fill
private val AddSheetPlateFill = Color(0xFF373735)     // the circular icon plate, tiles and rows alike
private val AddSheetTitleInk = Color(0xFFF1F0EE)      // title, close glyph, plate glyphs
private val AddSheetTileInk = Color(0xFFF0EFEE)       // tile labels
private val AddSheetRowInk = Color(0xFFF0F0EE)        // row labels
private val AddSheetMutedInk = Color(0xFF979691)      // the "None" value on the project row
private val AddSheetChevronInk = Color(0xFF989691)    // the project row's chevron
private val AddSheetHandleFill = Color(0xFF343231)    // the grabber, measured 560 px of one value
// Grey-only switch: the reference paints its ON track #2977D5, which this app may not use (rule 23).
private val AddSheetSwitchOffFill = Color(0xFF373735)
private val AddSheetSwitchOnFill = Color(0xFF6E6D69)
private val AddSheetSwitchThumb = Color(0xFFFFFFFF)

// One selectable project in the sheet's project list.
internal data class ProjectChoice(val id: String, val name: String)

// Rows that are deliberately absent:
// - "Record video" is not rendered because this app has no video capture and no video attachment
// path (the only camera path is ActionContracts.TakePicturePreview, a still photo; attachments are
// text or image only), so the row would be a fake control.
// - "Connectors" is not rendered because no connector system exists anywhere in the app.
// Both are decisions, not omissions: reference 11 carries four rows and this sheet carries two, so the
// tile block is followed directly by "Add to project" (67.88 dp higher than the picture: Record video's
// 55.94 dp row plus its 11.94 dp gap), and the sheet ends after "Web search" instead of adding Connectors.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddToChatSheet(
    webSearchEnabled: Boolean,
    onWebSearchChange: (Boolean) -> Unit,
    projectName: String,
    projects: List<ProjectChoice>,
    onSelectProject: (String?) -> Unit,
    onDismiss: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickImage: () -> Unit,
    onPickFile: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentName by remember(projectName) { mutableStateOf(projectName) }
    var projectsOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 43.3.dp, topEnd = 43.3.dp),
        containerColor = AddSheetFill,
        contentColor = AddSheetTitleInk,
        scrimColor = Color.Black.copy(alpha = 0.33f),
        tonalElevation = 0.dp,
        dragHandle = {}
    ) {
        // Wrap-content column: the whole sheet is as tall as its rows so a screenshot captures all of it.
        // The measured sum is 346.8 dp - grabber 5 + 5.45, header 56, gap 9.4, tiles 103.83, gap 12,
        // project row 63.18, gap 12, web row 55.94, bottom padding 24.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("composer_add_sheet")
        ) {
            AddSheetDragHandle()
            AddSheetHeader("Add to chat", onDismiss, "add_sheet_title")
            // 9.4 dp puts the tile block's top 75.85 dp below the sheet's top edge, which is the
            // reference's 121.40 dp absolute minus its 45.55 dp sheet top.
            Spacer(Modifier.height(9.4.dp))

            // Tiles: 368.40 dp of row, 7.6 dp gaps, so each is 117.6 dp wide. Fixed side inset 12 dp.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.6.dp)
            ) {
                AddSheetTile(
                    label = "Camera",
                    icon = R.drawable.ic_camera,
                    tag = "add_camera_entry",
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f)
                )
                AddSheetTile(
                    label = "Photos",
                    icon = R.drawable.ic_photos,
                    tag = "add_photos_entry",
                    onClick = onPickImage,
                    modifier = Modifier.weight(1f)
                )
                AddSheetTile(
                    label = "Files",
                    icon = R.drawable.ic_file,
                    tag = "add_files_entry",
                    onClick = onPickFile,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))

            // "Add to project": 63.18 dp because it carries two text lines - the label and, under it, the
            // current project name in muted ink. Its 15.8 dp corner is the reference's row radius.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(63.18.dp)
                    .clip(RoundedCornerShape(15.8.dp))
                    .background(AddSheetSurfaceFill)
                    // Rule 51/56: the shared press motion, not a bare clickable. Same lambda, same position
                    // in the chain, so the measured 63.18 dp geometry is untouched (scale is a draw-time
                    // transform and does not change measured bounds).
                    .gratisTap { projectsOpen = !projectsOpen }
                    .padding(horizontal = 12.dp)
                    .testTag("add_project_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The plate is what the row was missing: the reference's label ink starts 62.98 dp in
                // because a 39.93 dp plate sits 12.16 dp from the row's left edge.
                AddSheetIconPlate(R.drawable.ic_archive)
                Spacer(Modifier.width(11.dp))
                // The two text lines are 26.13 dp apart in the picture (label ink top 318.32, value ink
                // top 344.45): 22 dp + 19 dp line boxes with a 4 dp gap draw exactly that, and the block
                // (45 dp) centred in the 63.18 dp row lands both inks within 0.2 dp of the measurement.
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Add to project",
                        color = AddSheetRowInk,
                        fontFamily = InterTight,
                        fontSize = 18.5.sp,
                        lineHeight = 22.sp,
                        maxLines = 1
                    )
                    Text(
                        currentName,
                        color = AddSheetMutedInk,
                        fontFamily = InterTight,
                        fontSize = 15.5.sp,
                        lineHeight = 19.sp,
                        maxLines = 1,
                        modifier = Modifier.testTag("add_project_value")
                    )
                }
                // 18 dp of a chevron vector whose ink is 6.5 x 13 of its 24 grid: about 5 x 9.75 dp of ink,
                // the reference's 5.81 x 9.44 dp.
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = AddSheetChevronInk,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (projectsOpen) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    // "None" is always offered, so the row stays usable even with no projects.
                    AddSheetOptionRow("None", "add_project_option_none") {
                        onSelectProject(null)
                        currentName = "None"
                        projectsOpen = false
                    }
                    projects.forEach { choice ->
                        AddSheetOptionRow(choice.name, "add_project_option_" + choice.id) {
                            onSelectProject(choice.id)
                            currentName = choice.name
                            projectsOpen = false
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // "Web search": 55.94 dp tall, and a STADIUM (27.97 dp = half the height) rather than the
            // 15.8 dp corner of the project row - that difference is in the picture.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(55.94.dp)
                    .clip(RoundedCornerShape(27.97.dp))
                    .background(AddSheetSurfaceFill)
                    // The tag is BEFORE the row's content padding on purpose: it names the whole 368.40 dp
                    // row (left edge 12 dp), not the 12 dp-inset content box inside it.
                    .testTag("add_web_search_row")
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AddSheetIconPlate(R.drawable.ic_web)
                Spacer(Modifier.width(11.dp))
                Text(
                    "Web search",
                    modifier = Modifier.weight(1f),
                    color = AddSheetRowInk,
                    fontFamily = InterTight,
                    fontSize = 17.5.sp,
                    maxLines = 1
                )
                AddSheetSwitch(checked = webSearchEnabled, onCheckedChange = onWebSearchChange)
            }
        }
    }
}

/**
 * The circular icon plate every row and tile of reference 11 carries, filled #373735 and holding a 20 dp
 * glyph in #F1F0EE. Rows use 39.93 dp and tiles 44.28 dp, both measured from the picture, so the diameter
 * is a parameter instead of two near-identical composables.
 */
@Composable
private fun AddSheetIconPlate(icon: Int, diameterDp: Float = 39.93f) {
    Box(
        modifier = Modifier
            .size(diameterDp.dp)
            .clip(CircleShape)
            .background(AddSheetPlateFill),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = AddSheetTitleInk,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * The grabber: 36.28 x 5.45 dp in #343231, 5 dp below the sheet's top edge and CENTRED (it used to be a
 * bare Box in the Column and therefore sat flush left; the picture shows it on the centre line at
 * x 178.04-213.96 dp of a 392 dp page).
 */
@Composable
private fun AddSheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(width = 36.28.dp, height = 5.45.dp)
                .clip(CircleShape)
                .background(AddSheetHandleFill)
        )
    }
}

@Composable
private fun AddSheetHeader(title: String, onDismiss: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            // 14 dp of side padding + a 48 dp target + a 16 dp glyph puts the close ink at 30..46 dp, the
            // reference's 30.13-45.73 dp; the matching 48 dp spacer on the right keeps the title centred
            // on the page (its ink is centred at x 196 dp in the picture).
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // A Box + the shared press motion, not an IconButton. Material3's IconButton brings its own ripple,
        // and rule 56 forbids two animations fighting over one tap - so this keeps the SAME 48 dp target,
        // the SAME testTag and the SAME "Close" description, and swaps only the feedback for the project's
        // one motion (scale + fade, 90/160 ms, reduce-motion aware). Role.Button is set explicitly so a
        // screen reader still hears a button, exactly as IconButton announced it.
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .gratisTap(onClick = onDismiss)
                .semantics {
                    role = Role.Button
                    // NOT "Close sheet": Material3's modal dismiss node already carries that description
                    // (it is the node TappableControlsAuditTest clicks to close the sheet, and it worked in
                    // the v60 tree where this icon also said "Close"). Reusing the same words here created a
                    // second node with the identical description, which broke that test with "found 2".
                    contentDescription = "Close"
                }
                .testTag("sheet_close"),
            contentAlignment = Alignment.Center
        ) {
            // 15.97 dp of ink in the reference; 16 dp of this 24 dp glyph is the same size.
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                tint = AddSheetTitleInk,
                modifier = Modifier.size(16.dp)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(
                title,
                modifier = Modifier.testTag(tag),
                color = AddSheetTitleInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                // 17.5 sp of Inter Tight draws the reference's 12.70 dp cap height (the ratio measured on
                // this project's own font is 0.726 cap per sp, so 12.70 / 0.726 = 17.49).
                fontSize = 17.5.sp,
                maxLines = 1
            )
        }
        Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun AddSheetTile(
    label: String,
    icon: Int,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Inside the tile: plate top 15.44 dp, plate 44.28 dp, 8 dp, then the label's 20 dp line box - which
    // puts the label ink at 72.4 dp and its bottom at 83.7 dp, both within 0.1 dp of the picture.
    Column(
        modifier = modifier
            .height(103.83.dp)
            .clip(RoundedCornerShape(15.6.dp))
            .background(AddSheetSurfaceFill)
            .gratisTap(onClick = onClick)
            .testTag(tag)
            .padding(top = 15.44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AddSheetIconPlate(icon, diameterDp = 44.28f)
        Text(
            label,
            color = AddSheetTileInk,
            fontFamily = InterTight,
            // 16 sp draws the reference's 11.61 dp cap (11.61 / 0.726 = 15.99).
            fontSize = 16.sp,
            lineHeight = 20.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun AddSheetOptionRow(label: String, tag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .gratisTap(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = AddSheetRowInk,
            fontFamily = InterTight,
            fontSize = 15.5.sp,
            maxLines = 1
        )
    }
}

/**
 * The switch, drawn to the measured box instead of Material's default one.
 *
 * WHY NOT Material3's `Switch`: its track is a fixed 52 x 32 dp decided inside its own implementation, so an
 * outer size cannot be relied on to shrink the painted pill - and this project cannot build an APK on this
 * device to find out (AGENTS.md rule 9). Reference 11 measures the track at 43.56 x 23.96 dp with an
 * 18.87 dp pure-white thumb, so the geometry is drawn here where it is provable by reading the code.
 *
 * THE GREY. The reference's ON track is the reference app's blue (#2977D5); Gratis rule 23 allows no blue,
 * and rule 23 also says a toggle is grey. So ON is #6E6D69 - visibly lighter than the #373735 OFF track, so
 * the state still reads at a glance - and the thumb is #FFFFFF in both states, as measured.
 *
 * THE MOTION (rules 51/56): the thumb slides and the track fades over 180 ms with the project's own
 * MotionTokens.standardEasing, one animation for one state change, and it never delays the click. With the
 * system's "reduce motion" on, both snap so nothing moves.
 */
@Composable
private fun AddSheetSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    // ROUND 23 ITEM 4.1 (owner, 2026-01-02): ~150 ms thumb/track animation, and NO ripple overlay.
    val durationMs = if (reduceMotion) 0 else 150
    // The measured travel: the thumb rests 2.54 dp inside the track at the left and 2.90 dp from the right
    // edge when on, so it moves 19.25 dp (43.56 - 18.87 - 2.54 - 2.90).
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.79.dp else 2.54.dp,
        animationSpec = tween(durationMillis = durationMs, easing = MotionTokens.standardEasing),
        label = "add sheet switch thumb"
    )
    val trackFill by animateColorAsState(
        targetValue = if (checked) AddSheetSwitchOnFill else AddSheetSwitchOffFill,
        animationSpec = tween(durationMillis = durationMs, easing = MotionTokens.standardEasing),
        label = "add sheet switch track"
    )
    // 48 dp of touch target around the 23.96 dp pill (rule 54: never below 48 dp). The extra width also
    // puts the track's right edge about 14 dp inside the row, which is the reference's 16.14 dp.
    val switchInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            // toggleable gives this drawn Box the switch role and the on/off state a screen reader - and
            // Compose's assertIsOn / assertIsOff - expect. Without it the pill would be a picture.
            // ROUND 23 ITEM 4.1: indication = null — no grey/white square ripple over the switch.
            .toggleable(
                value = checked,
                interactionSource = switchInteraction,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .testTag("add_web_search_switch"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 43.56.dp, height = 23.96.dp)
                .clip(RoundedCornerShape(11.98.dp))
                .background(trackFill),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(18.87.dp)
                    .clip(CircleShape)
                    .background(AddSheetSwitchThumb)
            )
        }
    }
}
