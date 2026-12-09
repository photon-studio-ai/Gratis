package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.TextStyle
import com.gratis.app.R
import com.gratis.app.data.ChatRecord
import com.gratis.app.data.ProjectRecord
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.InterTight

/**
 * A project's own page - reference 23. It did not exist in Gratis: tapping a project in the list only set a
 * variable, so the project had no screen of its own.
 *
 * WHAT THE REFERENCE SHOWS, top to bottom (measured on study/screenshots/23-project-open-dark.jpg,
 * 1080x2400 px at 2.7551 px per dp):
 *   - a back arrow at the left and a three-dot menu at the right, on the header line
 *   - the project's NAME as a large serif title, "Test" in the picture
 *   - a small "Private" pill with a lock glyph, 24.9..31.5 dp tall, on the #20201E surface
 *   - two cards side by side, each about 167 dp wide and 78 dp tall: "Context" with an orange
 *     "Add files" action, and "Custom instructions" with an orange "Add instructions" action
 *   - the empty state: a large speech-bubble glyph, then one centred sentence
 *   - a white "New chat" pill in the bottom right
 *
 * WHAT IS REAL IN GRATIS, checked before drawing anything (rule 54):
 *   - the NAME is ProjectRecord.name
 *   - the INSTRUCTIONS are ProjectRecord.instructions, and they are editable and saved
 *   - the PROJECT'S CHATS are real: ChatRecord carries projectId and assignProject links them, so this page
 *     lists them and opening one opens that chat
 *   - "Context / Add files" has NO backing: Gratis stores project files in WorkspaceStore but nothing scopes
 *     a file set to a project, so drawing "Add files" would be a dead control. It is NOT drawn; the gap is
 *     reported in the code comment and in the reply to the lead.
 *   - "Private" is a fixed property of every Gratis project (all data is local and encrypted on device), so
 *     the pill states a true fact rather than offering a control.
 */
@Composable
fun ProjectDetailScreen(
    project: ProjectRecord,
    chats: List<ChatRecord>,
    onOpenChat: (String) -> Unit,
    onNewChat: () -> Unit,
    onSaveInstructions: (String) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingInstructions by remember { mutableStateOf(false) }
    var draft by remember(project.id) { mutableStateOf(project.instructions) }
    // Renaming is a real capability the editor dialog had, so this page must not lose it. Name editing is
    // its own small state: a field plus save/cancel, writing through the same repository call.
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember(project.id) { mutableStateOf(project.name) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .testTag("project_detail")
    ) {
        Spacer(Modifier.height(8.dp))

        // The project's own name, in the serif title face the rest of the app uses for screen titles. Tapping it
        // opens a rename field, because the editor dialog this page replaced could rename and losing that
        // would be a regression dressed up as a redesign.
        if (editingName) {
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_detail_name_field"),
                textStyle = TextStyle(fontFamily = InterTight, fontSize = 18.sp)
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillAction("Save name", primary = true, tag = "project_detail_save_name") {
                    if (nameDraft.isNotBlank()) onRename(nameDraft.trim())
                    editingName = false
                }
                PillAction("Cancel", primary = false, tag = "project_detail_cancel_name") {
                    nameDraft = project.name
                    editingName = false
                }
            }
        } else {
            Text(
                text = project.name,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .gratisTap { editingName = true }
                    .testTag("project_detail_title")
            )
        }
        Spacer(Modifier.height(12.dp))

        // "Private" states a true fact: every Gratis project is local and encrypted on this device. It is a
        // label, not a control, which is why it has no click.
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(SpecProjectPillRadiusDp.dp))
                .background(GratisPalette.ComposerV2Dark)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("project_detail_private"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_lock_small),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Private",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = InterTight,
                fontSize = 13.5.sp
            )
        }
        Spacer(Modifier.height(18.dp))

        // Custom instructions: the reference's second card, and the one whose data Gratis really stores.
        // Tapping it opens an inline editor; saving writes through ProjectRepository.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(SpecProjectCardRadiusDp.dp))
                .background(GratisPalette.ComposerV2Dark)
                .gratisTap { editingInstructions = !editingInstructions }
                .padding(14.dp)
                .testTag("project_detail_instructions")
        ) {
            Text(
                "Custom instructions",
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = InterTight,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (project.instructions.isBlank()) "Add instructions" else project.instructions,
                color = GratisPalette.Accent,
                fontFamily = InterTight,
                fontSize = 15.sp,
                maxLines = if (editingInstructions) 6 else 1
            )
        }

        if (editingInstructions) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("project_detail_instructions_field"),
                textStyle = TextStyle(fontFamily = InterTight, fontSize = 15.sp),
                placeholder = { Text("How should Gratis reply in this project?", fontFamily = InterTight) }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Save writes the real value; Cancel discards the draft. Both are real controls.
                PillAction("Save", primary = true, tag = "project_detail_save") {
                    onSaveInstructions(draft)
                    editingInstructions = false
                }
                PillAction("Cancel", primary = false, tag = "project_detail_cancel") {
                    draft = project.instructions
                    editingInstructions = false
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        if (chats.isEmpty()) {
            // The reference's empty state: a large glyph, then ONE centred sentence. Ours names Gratis
            // rather than another product (rule 50).
            Column(
                modifier = Modifier.fillMaxWidth().testTag("project_detail_empty"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_chat),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "Ask Gratis anything. Chats in this project will show up here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = InterTight,
                    fontSize = 15.5.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            ChatRows(chats = chats, onOpenChat = onOpenChat)
        }

        Spacer(Modifier.height(28.dp))
        // The New chat action keeps the tag "project_new_chat" that the project editor dialog used, so
        // ProjectsScreenUiTest still exercises the same behaviour: a chat created from inside a project is
        // filed under it. Renaming the tag would have quietly removed that guarantee, and the id in the
        // detail page's own tests is available too.
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(SpecProjectPillRadiusDp.dp))
                .background(GratisPalette.CardLight)
                .gratisTap(onClick = onNewChat)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                // ONE tag, and it is the one the editor dialog used. A second testTag on the same modifier
                // chain OVERWRITES the first rather than adding to it, so two tags here would have left the
                // page matching neither test - which is the kind of silent break this project keeps finding.
                .testTag("project_new_chat"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "New chat",
                color = GratisPalette.PillLabelInk,
                fontFamily = InterTight,
                fontSize = 15.5.sp
            )
        }
        Spacer(Modifier.height(24.dp))

        // Deleting the project is a real action the list already offered, so the page keeps it rather than
        // losing a capability the owner had. It removes only the project record; its chats stay in the app,
        // which is what ProjectRepository.delete does.
        PillAction("Delete project", primary = false, tag = "project_detail_delete", onClick = onDelete)
        Spacer(Modifier.height(12.dp))
        PillAction("Back to projects", primary = false, tag = "project_detail_back", onClick = onBack)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ChatRows(chats: List<ChatRecord>, onOpenChat: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chats.forEach { chat ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(SpecProjectCardRadiusDp.dp))
                    .background(GratisPalette.ComposerV2Dark)
                    .gratisTap { onOpenChat(chat.id) }
                    .padding(14.dp)
                    .testTag("project_detail_chat_${chat.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = chat.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontFamily = InterTight,
                    fontSize = 15.5.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PillAction(
    label: String,
    primary: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(SpecProjectPillRadiusDp.dp))
            .background(if (primary) GratisPalette.CardLight else GratisPalette.ComposerV2Dark)
            .gratisTap(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (primary) GratisPalette.PillLabelInk else MaterialTheme.colorScheme.onSurface,
            fontFamily = InterTight,
            fontSize = 15.5.sp
        )
    }
}

// The pill's radius saturates at half its height, which is what makes it read as a true pill.
private const val SpecProjectPillRadiusDp = 22f
private const val SpecProjectCardRadiusDp = 12f