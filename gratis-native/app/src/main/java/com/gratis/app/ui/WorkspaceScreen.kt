// Reference scale: 1080 px / 392 dp = 2.7551 px per dp.
// Workspace uses a 20 dp page inset; editor controls are content-driven, not assigned guessed sizes.
package com.gratis.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gratis.app.data.WorkspaceStore

@Composable
fun WorkspaceScreen() {
    val context = LocalContext.current
    val workspace = remember(context) { WorkspaceStore(context) }
    var revision by remember { mutableStateOf(0) }
    val files = remember(revision) { workspace.list() }
    var query by remember { mutableStateOf("") }
    var editingPath by remember { mutableStateOf<String?>(null) }
    var fileText by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var readError by remember { mutableStateOf("") }
    val visibleFiles = files.filter { it.contains(query, ignoreCase = true) }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp).testTag("workspace_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // C2: one title per screen - the header says "Code" for this screen, so the body does not
        // repeat a heading of its own (reference 22's list screens carry their name in the header only).
        Text(
            "Files in Gratis' private workspace on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("workspace_search"),
            singleLine = true,
            label = { Text("Search files") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                editingPath = ""
                fileText = ""
                showEditor = true
                readError = ""
            }, modifier = Modifier.testTag("workspace_new_file")) { Text("New file") }
            TextButton(onClick = { revision++ }, modifier = Modifier.testTag("workspace_refresh")) { Text("Refresh") }
        }
        if (visibleFiles.isEmpty()) {
            Text(
                if (query.isBlank()) "No workspace files yet. Create a file or add one from a chat."
                else "No files match your search.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            visibleFiles.forEach { path ->
                Text(
                    path,
                    modifier = Modifier.fillMaxWidth().clickable {
                        try {
                            fileText = workspace.read(path)
                            editingPath = path
                            showEditor = true
                            readError = ""
                        } catch (_: Exception) {
                            readError = "Could not read that workspace file."
                        }
                    }.padding(vertical = 8.dp).testTag("workspace_file_$path"),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        if (readError.isNotBlank()) Text(readError, color = MaterialTheme.colorScheme.error)
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editingPath.isNullOrBlank()) "New workspace file" else editingPath!!) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = editingPath.orEmpty(),
                        onValueChange = { editingPath = it },
                        modifier = Modifier.fillMaxWidth().testTag("workspace_file_path"),
                        label = { Text("Relative file path") },
                        singleLine = true,
                        enabled = editingPath.isNullOrEmpty() || !files.contains(editingPath)
                    )
                    OutlinedTextField(
                        value = fileText,
                        onValueChange = { fileText = it },
                        modifier = Modifier.fillMaxWidth().testTag("workspace_file_content"),
                        label = { Text("File content") },
                        minLines = 6,
                        maxLines = 14
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val path = editingPath.orEmpty()
                        workspace.write(path, fileText)
                        revision++
                        showEditor = false
                        readError = ""
                    } catch (e: Exception) {
                        readError = e.message ?: "Could not save that file."
                    }
                }, enabled = !editingPath.isNullOrBlank(), modifier = Modifier.testTag("workspace_save")) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (!editingPath.isNullOrBlank() && files.contains(editingPath)) {
                        TextButton(onClick = { confirmDelete = true }, modifier = Modifier.testTag("workspace_delete")) { Text("Delete") }
                    }
                    TextButton(onClick = { showEditor = false }, modifier = Modifier.testTag("workspace_cancel")) { Text("Cancel") }
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete workspace file?") },
            text = { Text("This permanently deletes $editingPath.") },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        workspace.delete(editingPath.orEmpty())
                        revision++
                        confirmDelete = false
                        showEditor = false
                    } catch (e: Exception) {
                        readError = e.message ?: "Could not delete that file."
                        confirmDelete = false
                    }
                }, modifier = Modifier.testTag("workspace_confirm_delete")) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, modifier = Modifier.testTag("workspace_cancel_delete")) { Text("Cancel") } }
        )
    }
}
