// "Add to chat" bottom sheet, moved out of ComposerBar.kt.
// Geometry and colours are the measured ones: 45 dp top corners, sheet fill 0xFF20201E,
// tiles 106.35 dp inside RoundedCornerShape(18.dp) on 0xFF2F2F2D, value rows 58 dp on the
// same fill, drag handle 36 x 5 dp.
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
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

private val AddSheetFill = Color(0xFF20201E)
private val AddSheetInk = Color(0xFFF5F5F3)
private val AddSheetMutedInk = Color(0xFFAAA9A4)
private val AddSheetRowFill = Color(0xFF2F2F2D)
// Reference 10's icon plates are a step lighter than the row they sit on.
private val AddSheetPlateFill = Color(0xFF3A3A38)
private val AddSheetCircleFill = Color(0xFF323232)
private val AddSheetHandleFill = Color(0xFF3C3C3A)

// One selectable project in the sheet's project list.
internal data class ProjectChoice(val id: String, val name: String)

// Rows that are deliberately absent:
// - "Record video" is not rendered because this app has no video capture and no video attachment
// path (the only camera path is ActionContracts.TakePicturePreview, a still photo; attachments are
// text or image only), so the row would be a fake control.
// - "Connectors" is not rendered because no connector system exists anywhere in the app.
// Both are decisions, not omissions.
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
        shape = RoundedCornerShape(topStart = 45.dp, topEnd = 45.dp),
        containerColor = AddSheetFill,
        contentColor = AddSheetInk,
        scrimColor = Color.Black.copy(alpha = 0.33f),
        tonalElevation = 0.dp,
        dragHandle = {}
    ) {
        // Wrap-content column: the whole sheet is as tall as its rows so a screenshot captures all of it.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("composer_add_sheet")
        ) {
            AddSheetDragHandle()
            AddSheetHeader("Add to chat", onDismiss, "add_sheet_title")
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AddSheetRowFill)
                    // Rule 51/56: the shared press motion, not a bare clickable. Same lambda, same position
                    // in the chain, so the row's measured 58 dp geometry is untouched (scale is a draw-time
                    // transform and does not change measured bounds).
                    .gratisTap { projectsOpen = !projectsOpen }
                    .padding(horizontal = 14.dp)
                    .testTag("add_project_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Reference 10's rows each carry a 39.93 dp circular ICON PLATE 12.16 dp from the row's
                // left edge, which is why the reference's label ink starts at 62.98 dp and ours started at
                // 30.13. The plate is what the row is missing, not the wording.
                AddSheetIconPlate(R.drawable.ic_archive)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Add to project",
                    modifier = Modifier.weight(1f),
                    color = AddSheetInk,
                    fontFamily = InterTight,
                    fontSize = 16.sp,
                    maxLines = 1
                )
                Text(
                    currentName,
                    color = AddSheetMutedInk,
                    fontFamily = InterTight,
                    fontSize = 16.sp,
                    maxLines = 1,
                    modifier = Modifier.testTag("add_project_value")
                )
                Spacer(Modifier.width(8.dp))
                Text("›", color = AddSheetMutedInk, fontFamily = InterTight, fontSize = 22.sp)
            }

            if (projectsOpen) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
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
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AddSheetRowFill)
                    .padding(horizontal = 14.dp)
                    .testTag("add_web_search_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AddSheetIconPlate(R.drawable.ic_web)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Web search",
                    modifier = Modifier.weight(1f),
                    color = AddSheetInk,
                    fontFamily = InterTight,
                    fontSize = 16.sp
                )
                Switch(
                    checked = webSearchEnabled,
                    onCheckedChange = onWebSearchChange,
                    modifier = Modifier.testTag("add_web_search_switch")
                )
            }

        }
    }
}

/**
 * The circular icon plate every row of reference 10 carries: 39.93 dp across, filled like the row's own
 * surface, holding a small glyph. Measured in study/measure/sheets-screens.md: the plate sits 12.16 dp
 * from the row's left edge and pushes the label's ink to 62.98 dp, which is why the rows looked
 * left-shifted without it.
 */
@Composable
private fun AddSheetIconPlate(icon: Int) {
    Box(
        modifier = Modifier
            .size(39.93.dp)
            .clip(CircleShape)
            .background(AddSheetPlateFill),
        contentAlignment = Alignment.Center
    ) {
        // A REAL ICON, not a dot. This plate used to draw a 14 dp grey circle because the parameter did
        // not exist - so both rows that call it showed an empty plate where the reference shows the app's
        // own glyph for the row. It was a placeholder that shipped. The icon is tinted with the same muted
        // ink the dot used, so the plate's contrast against the row fill does not change.
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = AddSheetMutedInk,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun AddSheetDragHandle() {
    Box(
        Modifier
            .padding(top = 4.dp)
            .size(width = 36.dp, height = 5.dp)
            .clip(CircleShape)
            .background(AddSheetHandleFill)
    )
}

@Composable
private fun AddSheetHeader(title: String, onDismiss: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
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
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = null,
                tint = AddSheetInk,
                modifier = Modifier.size(24.dp)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(
                title,
                modifier = Modifier.testTag(tag),
                color = AddSheetInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = 18.sp,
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
    Column(
        modifier = modifier
            .height(106.35.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(AddSheetRowFill)
            .gratisTap(onClick = onClick)
            .testTag(tag)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AddSheetCircleFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = AddSheetInk,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            label,
            color = AddSheetInk,
            fontFamily = InterTight,
            fontSize = 18.sp,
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
            color = AddSheetInk,
            fontFamily = InterTight,
            fontSize = 15.sp,
            maxLines = 1
        )
    }
}