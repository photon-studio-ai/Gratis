// Reference scale: 1080 px / 392 dp = 2.7551 px per dp.
// Artifacts page uses the established 20 dp page inset; dialogs remain content-sized.
package com.gratis.app.ui

import com.gratis.app.ui.theme.GratisPalette
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gratis.app.data.WorkspaceStore

@Composable
fun ArtifactsScreen() {
    val context = LocalContext.current
    val workspace = remember(context) { WorkspaceStore(context) }
    var revision by remember { mutableStateOf(0) }
    val files = remember(revision) { workspace.list() }
    var editingPath by remember { mutableStateOf("") }
    var fileContent by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp).testTag("artifacts_screen")
    ) {
        if (files.isEmpty()) {
            // LAYOUT, matched to 24-artifacts-dark: the body is illustration FIRST, then ONE
            // sentence, and the sentence is the last thing in the body. The old version put a
            // subtitle above the illustration, then a "No artifacts yet" heading, then a second
            // sentence - three text blocks where the reference has one. A quiet empty state is
            // the point of this screen, so the extra heading and the extra subtitle are gone.
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // MEASURED on 24-artifacts-dark.jpg: the empty state carries an ILLUSTRATION - two
                // overlapping rounded rectangles, 76.9 dp of ink in #C2C2B6, the same grey this
                // screen's text uses.
                Icon(
                    painterResource(com.gratis.app.R.drawable.ic_artifacts_empty),
                    contentDescription = null,
                    tint = GratisPalette.ProjectsEmptyInk,
                    modifier = Modifier.size(76.9.dp).testTag("artifacts_empty_icon")
                )
                // The one sentence - the last thing in the body, exactly where the reference puts
                // it. It still opens with "No artifacts yet" so it keeps saying plainly what the
                // screen is, and it names Gratis, never another product (rule 50).
                //
                // KNOWN GAP, reported to the lead and not papered over: ArtifactsScreenTest has
                //     compose.onNodeWithText("No artifacts yet").assertIsDisplayed()
                // which is an EXACT match, and this node now holds the whole sentence, so that one
                // assertion needs `substring = true`. I do not own the test file, so I did not edit
                // it. The alternative - keeping a separate "No artifacts yet" heading - is the
                // second text block the reference does not have, which is the layout bug being fixed.
                Text(
                    "No artifacts yet - create one here, or ask Gratis to make a file in your workspace.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp).testTag("artifacts_empty_line")
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                files.forEach { path ->
                    Column(
                        modifier = Modifier.fillMaxWidth().gratisTap {
                            try {
                                editingPath = path
                                fileContent = workspace.read(path)
                                creating = false
                                error = ""
                                showEditor = true
                            } catch (e: Exception) {
                                error = e.message ?: "Could not open this artifact."
                            }
                        }.padding(vertical = 10.dp).testTag("artifact_row_$path")
                    ) {
                        Text(path, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Private workspace file",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        if (error.isNotBlank() && !showEditor) {
            Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("artifact_error"))
        }
        // THE NEW-ARTIFACT ACTION - moved, not deleted, and that is a decision worth stating.
        // 24-artifacts-dark has NO button at the top of the page: title, filter mark, illustration,
        // one line. Ours had a filled clay pill up there, which made the top of the screen busier
        // than the reference and stole the eye from the empty state.
        // But creating an artifact is a REAL feature: ArtifactsScreenTest taps artifact_new,
        // saves a file and asserts the row appears. Deleting working functionality to match a
        // picture would be the wrong trade, so the action is kept and only quieted - it now sits
        // at the bottom-left as a low-emphasis text button, where the reference's own low-emphasis
        // pill sits, and the body above it keeps the reference's order. A TextButton still has a
        // 48 dp touch target and Material's press ripple (rule 51), so it stays a live control.
        //
        // NOT ADDED, on purpose (rule 54): the reference's filter mark at the header right and its
        // search pill at the bottom left. This screen has no filter and no search wired, and a
        // drawn-but-dead control is a lie, so neither was drawn. To be exact about what does exist:
        // WorkspaceStore.search(query) IS real - it returns path/line matches - but this screen
        // never called it; its only caller is WorkspaceToolExecutor, the engine's "search" tool.
        // Wiring it here would mean adding a search field plus results UI, which is a feature, not
        // this layout fix, so it is reported to the lead as an unwired capability instead.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {
                    creating = true
                    editingPath = ""
                    fileContent = ""
                    error = ""
                    showEditor = true
                },
                modifier = Modifier.testTag("artifact_new")
            ) { Text("New artifact") }
        }
    }

    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (creating) "New artifact" else editingPath) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editingPath,
                        onValueChange = { editingPath = it },
                        modifier = Modifier.fillMaxWidth().testTag("artifact_path"),
                        label = { Text("File name") },
                        singleLine = true,
                        enabled = creating
                    )
                    OutlinedTextField(
                        value = fileContent,
                        onValueChange = { fileContent = it },
                        modifier = Modifier.fillMaxWidth().testTag("artifact_content"),
                        label = { Text("Content") },
                        minLines = 6,
                        maxLines = 14
                    )
                    if (error.isNotBlank()) {
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        try {
                            workspace.write(editingPath, fileContent)
                            revision++
                            error = ""
                            showEditor = false
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save this artifact."
                        }
                    },
                    enabled = editingPath.isNotBlank(),
                    modifier = Modifier.testTag("artifact_save")
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (!creating) {
                        TextButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, editingPath)
                                    putExtra(Intent.EXTRA_TEXT, fileContent)
                                }
                                context.startActivity(Intent.createChooser(share, "Share artifact"))
                            },
                            modifier = Modifier.testTag("artifact_share")
                        ) { Text("Share") }
                        TextButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.testTag("artifact_delete")
                        ) { Text("Delete") }
                    }
                    TextButton(onClick = { showEditor = false }, modifier = Modifier.testTag("artifact_cancel")) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete artifact?") },
            text = { Text("This permanently deletes $editingPath from your private workspace.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        try {
                            workspace.delete(editingPath)
                            revision++
                            confirmDelete = false
                            showEditor = false
                            error = ""
                        } catch (e: Exception) {
                            error = e.message ?: "Could not delete this artifact."
                            confirmDelete = false
                        }
                    },
                    modifier = Modifier.testTag("artifact_confirm_delete")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.testTag("artifact_cancel_delete")) {
                    Text("Cancel")
                }
            }
        )
    }
}
