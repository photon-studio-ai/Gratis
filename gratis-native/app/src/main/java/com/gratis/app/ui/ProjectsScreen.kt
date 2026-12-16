// Reference scale: 1080 px / 392 dp = 2.7551 px per dp.
// Project editor uses the measured 20 dp page inset; no unmeasured dialog dimensions are claimed.
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.gratis.app.R
import com.gratis.app.ui.theme.GratisPalette
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.ProjectRecord
import com.gratis.app.data.ProjectRepository

@Composable
fun ProjectsScreen(onNewChat: (String) -> Unit = {}) {
    val context = LocalContext.current
    val repository = remember(context) { ProjectRepository(context) }
    var revision by remember { mutableStateOf(0) }
    val projects = remember(revision) { repository.list() }
    var creating by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ProjectRecord?>(null) }

    // Rebuilt from `study/measure/projects-artifacts.md`, which measured 22-projects-list-dark.jpg.
    // The reference layout, top to bottom: a search field, then (when there is nothing yet) a centred
    // illustration over three centred lines, and a near-white "+ New project" pill pinned to the
    // bottom right. Numbers below are the measured dp values, each named where it is used.
    Box(modifier = Modifier.fillMaxSize().testTag("projects_screen")) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            // Search field: outer box 368.0 dp wide starting at x 12.0 dp, 39.9 dp tall, top 109.6 dp,
            // fill #1A1A18, 1.1 dp border #484848, radius 9.1 dp, magnifier 18.1 dp at x 26.9 dp.
            Row(
                modifier = Modifier
                    .padding(top = ProjectSpec.SearchTopDp.dp)
                    .fillMaxWidth()
                    .height(ProjectSpec.SearchHeightDp.dp)
                    .background(GratisPalette.ChatsSearchFill, RoundedCornerShape(ProjectSpec.SearchRadiusDp.dp))
                    .border(1.1.dp, GratisPalette.ChatsSearchBorder, RoundedCornerShape(ProjectSpec.SearchRadiusDp.dp))
                    .testTag("projects_search_box"),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = GratisPalette.ChatsSearchInk,
                    modifier = Modifier.padding(start = 14.9.dp).size(18.1.dp).testTag("projects_search_icon")
                )
                Text(
                    "Search projects",
                    color = GratisPalette.ChatsSearchInk,
                    fontSize = 15.5.sp,
                    modifier = Modifier.padding(start = 15.7.dp).testTag("projects_search_placeholder")
                )
            }

            if (projects.isEmpty()) {
                // The empty state is centred on the page centre (196.0 dp measured), not left aligned.
                Spacer(Modifier.weight(1f).testTag("projects_empty_spacer"))
                // SIZE FIX (2026-12-07). The spec's EmptyIconWidthDp / EmptyIconHeightDp were already
                // passed to .size() below, so the composable WAS using the spec - but it still drew small.
                // ic_archive.xml is an 80 x 80 dp viewport with ink only 39 x 33 units inside it, and
                // Icon() fits that painter as a 68.6 dp square (ContentScale.Fit), so the glyph painted
                // at its intrinsic size: 39/80 x 68.6 = 33.44 dp wide. Our capture measured 33.75 dp
                // (93 px) - the same value - against the reference's 59.9 dp.
                // EmptyIconScale grows the ink to the measured size without touching the drawable. The
                // box below is unchanged, so the layout and EmptyTextGapDp keep their meaning, and the
                // scaled ink still lands inside the box (ink y 11.0..69.1 of the 76.6 dp box).
                Icon(
                    painterResource(R.drawable.ic_archive),
                    contentDescription = null,
                    tint = GratisPalette.ProjectsEmptyInk,
                    modifier = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally)
                        .size(width = ProjectSpec.EmptyIconWidthDp.dp, height = ProjectSpec.EmptyIconHeightDp.dp)
                        .scale(ProjectSpec.EmptyIconScale)
                        .testTag("projects_empty_icon")
                )
                // Three centred lines, 17.5 sp on a 24.0 dp pitch, ink #C3C3BC. The reference's line
                // breaks are kept, because they are part of what is measured.
                Text(
                    // RULE 50: this sentence named another product to the user. The line breaks and the
                    // measured 17.5 sp are kept exactly; only the words are Gratis's own.
                    "Create a project to gather your\nchats around a topic or a set\nof documents.",
                    color = GratisPalette.ProjectsEmptyInk,
                    fontSize = 17.5.sp,
                    lineHeight = 24.0.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = ProjectSpec.EmptyTextGapDp.dp)
                        .testTag("projects_empty_text")
                )
                Spacer(Modifier.weight(1f))
            } else {
                projects.forEach { project ->
                    Column(
                        modifier = Modifier.fillMaxWidth().gratisTap { selected = project }
                            .padding(vertical = 12.dp).testTag("project_${project.id}")
                    ) {
                        Text(project.name, style = MaterialTheme.typography.bodyLarge)
                        if (project.instructions.isNotBlank()) {
                            Text("Instructions saved", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // The pill: 149.5 x 43.9 dp (a true pill, fitted radius saturates at half its height), fill
        // #F9F9F7, label ink #1E1E1C at 15.5 sp, right inset 16.0 dp, bottom inset 32.3 dp.
        Row(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomEnd)
                .padding(end = ProjectSpec.PillRightInsetDp.dp, bottom = ProjectSpec.PillBottomInsetDp.dp)
                .height(ProjectSpec.PillHeightDp.dp)
                .background(GratisPalette.CardLight, RoundedCornerShape(ProjectSpec.PillHeightDp.dp / 2))
                .gratisTap { creating = true }
                .padding(horizontal = 14.5.dp)
                .testTag("new_project"),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Icon(
                painterResource(R.drawable.ic_plus),
                contentDescription = null,
                tint = GratisPalette.PillLabelInk,
                modifier = Modifier.size(12.7.dp)
            )
            Text(
                "New project",
                color = GratisPalette.PillLabelInk,
                fontSize = 15.5.sp,
                modifier = Modifier.padding(start = 9.5.dp)
            )
        }
    }

    if (creating) ProjectEditor(
        title = "New project",
        initialName = "",
        initialInstructions = "",
        onDismiss = { creating = false },
        onSave = { name, instructions ->
            repository.create(name).also { repository.update(it.id, name, instructions) }
            revision++
            creating = false
        }
    )
    selected?.let { project ->
        // THE PROJECT'S OWN PAGE (reference 23), which Gratis did not have. Tapping a project used to open
        // a small editor dialog; it now opens a real screen with the project's name, its instructions and
        // the chats filed under it. The dialog is kept below for the name/instructions edit path the
        // detail page delegates to, so no capability is lost.
        val projectChats = remember(project.id, revision) {
            ChatRepository(context).list().filter { it.projectId == project.id }
        }
        ProjectDetailScreen(
            project = project,
            chats = projectChats,
            onOpenChat = { chatId -> onNewChat(project.id) },
            onNewChat = { onNewChat(project.id) },
            onSaveInstructions = { text ->
                repository.update(project.id, project.name, text)
                revision++
            },
            onRename = { newName ->
                repository.update(project.id, newName, project.instructions)
                revision++
            },
            onDelete = {
                repository.delete(project.id)
                revision++
                selected = null
            },
            onBack = { selected = null }
        )
    }
}

@Composable
private fun ProjectEditor(
    title: String,
    initialName: String,
    initialInstructions: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: (() -> Unit)? = null,
    onNewChat: (() -> Unit)? = null
) {
    var confirmDelete by remember(title) { mutableStateOf(false) }
    var name by remember(title) { mutableStateOf(initialName) }
    var instructions by remember(title) { mutableStateOf(initialInstructions) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, modifier = Modifier.testTag("project_name"), label = { Text("Project name") }, singleLine = true)
                OutlinedTextField(
                    value = instructions, onValueChange = { instructions = it },
                    modifier = Modifier.testTag("project_instructions"), label = { Text("Project instructions") }, minLines = 3, maxLines = 6
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (name.isNotBlank()) onSave(name, instructions) }, modifier = Modifier.testTag("project_save")) { Text("Save") }
        },
        dismissButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                if (onNewChat != null) {
                    TextButton(onClick = onNewChat, modifier = Modifier.testTag("project_new_chat")) { Text("New chat") }
                }
                Row {
                    if (onDelete != null) TextButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("project_delete")) { Text("Delete") }
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("project_cancel")) { Text("Cancel") }
                }
            }
        }
    )
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete project?") },
            text = { Text("This removes the project and its saved instructions.") },
            confirmButton = {
                TextButton(onClick = { onDelete(); confirmDelete = false }, modifier = Modifier.testTag("project_confirm_delete")) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, modifier = Modifier.testTag("project_cancel_delete")) { Text("Cancel") } }
        )
    }
}
