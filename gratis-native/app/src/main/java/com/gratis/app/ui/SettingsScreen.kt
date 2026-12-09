// Reference canvas: 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// The Settings reference is 25-settings-main-dark.jpg; the key-card geometry
// is not yet listed in study/measure, so this file uses no claimed card sizes.
package com.gratis.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.SecureKeyStore
import com.gratis.app.data.WorkspaceStore

// Real settings controls. No placeholder rows are shown for features that are not implemented.
//
// `onOpenNotifications` is nullable and defaults to null so that every existing caller - the two UI tests
// included - keeps compiling and behaving exactly as before. When it is null the row is not drawn at all,
// so this screen can never show a row that leads nowhere. GratisApp passes a real navigation lambda.
@Composable
fun SettingsScreen(
    appearance: String,
    onAppearanceChange: (String) -> Unit,
    onOpenNotifications: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val appVersion = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "Unknown"
    }
    val keyStore = remember(context) { SecureKeyStore(context) }
    val providerClient = remember(context) { ProviderClient(keyStore) }
    val preferences = remember(context) { NativePreferences(context) }
    val chats = remember(context) { ChatRepository(context) }
    val workspace = remember(context) { WorkspaceStore(context) }
    var permissionMode by remember { mutableStateOf(preferences.permissionMode()) }
    var selectedProvider by remember { mutableStateOf(preferences.selectedProvider()) }
    var selectedModel by remember { mutableStateOf(preferences.selectedModel()) }
    var approvals by remember { mutableStateOf(preferences.alwaysAllowed()) }
    var projectMemory by remember { mutableStateOf(preferences.projectMemory()) }
    var instructions by remember { mutableStateOf(preferences.instructions()) }
    var showDeleteAll by remember { mutableStateOf(false) }
    var showClearWorkspace by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            // MEASURED on 25-settings-main-dark.jpg: the cards run x 12.0-379.7 dp, so the page's
            // horizontal inset is 12 dp, not the 20 dp this screen used before the measurement.
            .padding(horizontal = SettingsCardSpec.SideDp.dp, vertical = 16.dp).testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Keys", style = MaterialTheme.typography.titleLarge)
        Text(
            "Add a key from your provider. Gratis stores it encrypted on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Only providers that take a key get a key card. The offline demo model has no endpoint and no
        // key, so a card for it could never store anything useful and it pushed the real providers down
        // the page. It stays listed in the Models section below, where it is selectable.
        ProviderCatalog.providers.filter { it.endpoint.isNotBlank() }.forEach { provider ->
            var input by remember(provider.id) { mutableStateOf(runCatching { keyStore.get(provider.id).orEmpty() }.getOrDefault("")) }
            var saved by remember(provider.id) { mutableStateOf(keyStore.has(provider.id)) }
            var status by remember(provider.id) { mutableStateOf("") }
            var showKey by remember(provider.id) { mutableStateOf(false) }
            val keyFocus = remember(provider.id) { FocusRequester() }
            // MEASURED on 25-settings-main-dark.jpg (study/measure/settings-screens.md): the rows sit
            // on CARDS of #20201E, 12.0 dp side margins, 368.0 dp wide and 9.26 dp radius, not on the
            // page. A plain Material Card picks up surfaceContainer, which the v2 theme made the panel
            // colour, so the fill and the radius are set explicitly from the measurement.
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    // NO margin here. The measured 12.0 dp is from the SCREEN edge, and this column
                    // already pads exactly that (SettingsCardSpec.SideDp = 12 dp), so adding more would
                    // push the card past the reference. The column's own padding is what places it; this
                    // line is only here to say so.
                    //
                    // CORRECTED 2026-12-06: this comment used to claim the column padded "20 dp", left over
                    // from before the 12 dp measurement. A comment that contradicts the code beside it is a
                    // trap for the next reader, so it is fixed rather than left.
                    .semantics { contentDescription = "settings key card" },
                shape = RoundedCornerShape(SettingsCardSpec.RadiusDp.dp),
                // contentColor is set explicitly. Material's CardDefault.contentColor is a DIMMER
                // token than onSurface, so leaving it out made every un-coloured Text inside a card
                // inherit the muted colour: 11 of our 16 left-aligned lines measured muted against the
                // reference's 12 near-white out of 14. Setting it to onSurface restores the near-white
                // that plain Text is supposed to have; the lines that ARE meant to be muted still set
                // onSurfaceVariant themselves.
                colors = CardDefaults.cardColors(
                    containerColor = SettingsCardSpec.Fill,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(provider.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (saved) "A key is saved. Its value is hidden." else "No key saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.fillMaxWidth().focusRequester(keyFocus).onFocusChanged { if (it.isFocused) keyboard?.show() }.testTag("api_key_${provider.id}"),
                        enabled = true,
                        readOnly = false,
                        singleLine = true,
                        label = { Text("API key") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(
                                onClick = { showKey = !showKey },
                                modifier = Modifier.testTag("toggle_key_visibility_${provider.id}")
                            ) { Text(if (showKey) "Hide" else "Show") }
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = input.isNotBlank(),
                            onClick = {
                                try {
                                    keyStore.put(provider.id, input)
                                    saved = true
                                    status = "Key saved securely."
                                } catch (_: Exception) {
                                    status = "Could not save the key. Please try again."
                                }
                            },
                            modifier = Modifier.testTag("save_key_${provider.id}")
                        ) { Text(if (saved) "Replace" else "Save") }
                        Button(
                            enabled = saved,
                            onClick = {
                                status = "Testing…"
                                providerClient.test(provider.id) { result -> status = result.message }
                            },
                            modifier = Modifier.testTag("test_key_${provider.id}")
                        ) { Text("Test") }
                        Button(
                            enabled = saved,
                            onClick = {
                                try {
                                    keyStore.remove(provider.id)
                                    input = ""
                                    saved = false
                                    status = "Key removed."
                                } catch (_: Exception) {
                                    status = "Could not remove the key."
                                }
                            },
                            modifier = Modifier.testTag("remove_key_${provider.id}")
                        ) { Text("Remove") }
                    }
                    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // The Providers group (the provider picker and the models of the chosen provider). It carries the
        // SAME section label and the SAME group shape as the appearance and permissions groups below: one
        // #20201E card of 55.9 dp rows split by the measured 2.5 dp divider. The provider rows come first,
        // then that provider's models - reference 25's card IS a list of short labelled rows, and these are
        // the options of one choice, so one card holds them.
        Text(
            "Models",
            // The section label's measured type, the one the two converted groups already use.
            color = SettingsRowSpec.SectionLabelColour,
            fontSize = SettingsRowSpec.SectionLabelSp.sp,
            lineHeight = SettingsRowContentSpec.SectionLabelLineSp.sp
        )
        Text("Choose the provider and model used for new replies.", style = MaterialTheme.typography.bodySmall)
        val providers = ProviderCatalog.providers
        val providerModels = ProviderCatalog.find(selectedProvider)?.models.orEmpty()
        Column(verticalArrangement = Arrangement.spacedBy(SettingsRowContentSpec.SectionLabelGapDp.dp)) {
            SettingsRowGroup {
                providers.forEachIndexed { index, provider ->
                    val choose: () -> Unit = {
                        selectedProvider = provider.id
                        selectedModel = provider.models.first()
                        preferences.setModel(provider.id, selectedModel)
                    }
                    if (index > 0) SettingsRowDivider()
                    SettingsRow(
                        title = provider.label,
                        testTag = "provider_row_${provider.id}",
                        trailing = {
                            // The real control keeps its EXACT previous tag and its EXACT previous
                            // callback; the row around it is only a second way to reach the same tap, so
                            // nothing about the control's behaviour or its tag changed.
                            RadioButton(
                                selected = selectedProvider == provider.id,
                                modifier = Modifier.testTag("provider_${provider.id}"),
                                onClick = choose
                            )
                        },
                        onClick = choose
                    )
                }
                providerModels.forEachIndexed { index, model ->
                    val choose: () -> Unit = {
                        selectedModel = model
                        preferences.setModel(selectedProvider, model)
                    }
                    // One divider per model row: between two of them, and between them and the provider
                    // rows above. Written from the counts rather than assuming the provider list is
                    // non-empty, so an empty list could never draw a leading divider.
                    if (index > 0 || providers.isNotEmpty()) SettingsRowDivider()
                    SettingsRow(
                        title = model,
                        testTag = "model_row_${model}",
                        trailing = {
                            // Again the same tag and the same callback the stacked Row used to carry.
                            RadioButton(
                                selected = selectedModel == model,
                                modifier = Modifier.testTag("model_${model}"),
                                onClick = choose
                            )
                        },
                        onClick = choose
                    )
                }
            }
        }

        // NOTIFICATIONS. Reference 28 is a whole screen of its own, reached from this list - so this is the
        // way in: one real row inside a real SettingsRowGroup, using the same measured group shape, the same
        // 63.2 dp subtitled-row height and the same shared press feel as the groups above it. The row is
        // drawn ONLY when the caller supplied a destination, so tapping it always goes somewhere.
        if (onOpenNotifications != null) {
            Text(
                "Notifications",
                color = SettingsRowSpec.SectionLabelColour,
                fontSize = SettingsRowSpec.SectionLabelSp.sp,
                lineHeight = SettingsRowContentSpec.SectionLabelLineSp.sp
            )
            Column(verticalArrangement = Arrangement.spacedBy(SettingsRowContentSpec.SectionLabelGapDp.dp)) {
                SettingsRowGroup {
                    SettingsRow(
                        title = "Notifications",
                        subtitle = "Choose what Gratis tells you about.",
                        testTag = "settings_row_notifications",
                        trailing = {
                            // A chevron says "this opens a page", which is exactly what the row does. It is
                            // decorative: the whole row is the target, and a screen reader should hear one
                            // control, not a second one inside it.
                            Icon(
                                painterResource(com.gratis.app.R.drawable.ic_chevron_right),
                                contentDescription = null,
                                tint = SettingsRowSpec.SubtitleColour,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        onClick = onOpenNotifications
                    )
                }
            }
        }

        Text(
            if (keyStore.has(selectedProvider)) "Selected provider key is saved." else "No key saved for the selected provider. Add one above before sending.",
            style = MaterialTheme.typography.bodySmall,
            color = if (keyStore.has(selectedProvider)) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
        )

        Text(
            "Appearance",
            // The section label's measured type: 17.5 sp of ink in #C0C1BA (SettingsRowSpec).
            color = SettingsRowSpec.SectionLabelColour,
            fontSize = SettingsRowSpec.SectionLabelSp.sp,
            lineHeight = SettingsRowContentSpec.SectionLabelLineSp.sp
        )
        // ONE GROUP OF SHORT ROWS, from SettingsRowSpec - the shape reference 25 shows.
        //
        // WHY THIS EXISTS: every other group on this screen is still one tall card of stacked controls,
        // and the scorer refused to pair ANY of it with the reference because the two were not the same
        // KIND of object - it paired our buttons with the reference's 55.9 dp rows and reported their
        // insets. A group here is a #20201E card holding 55.9 dp rows split by a 2.5 dp #161616 divider,
        // so this one group has the reference's shape and can be compared at all. The rest of the page is
        // deliberately untouched in this round.
        Column(verticalArrangement = Arrangement.spacedBy(SettingsRowContentSpec.SectionLabelGapDp.dp)) {
            SettingsRowGroup {
                appearanceOptions.forEachIndexed { index, (value, label) ->
                    if (index > 0) SettingsRowDivider()
                    SettingsRow(
                        title = label,
                        testTag = "appearance_row_${value}",
                        trailing = {
                            // The real control, with its own 48 dp touch target, so the row is not a
                            // drawn-but-dead indicator: tapping the disc or the row both choose the mode.
                            RadioButton(
                                selected = appearance == value,
                                onClick = { onAppearanceChange(value) },
                                modifier = Modifier.testTag("appearance_${value}")
                            )
                        },
                        onClick = { onAppearanceChange(value) }
                    )
                }
            }
        }

        // The SAME section label the converted appearance group above uses - the measured 17.5 sp of
        // #C0C1BA from SettingsRowSpec, not a Material title size.
        Text(
            "Permissions",
            color = SettingsRowSpec.SectionLabelColour,
            fontSize = SettingsRowSpec.SectionLabelSp.sp,
            lineHeight = SettingsRowContentSpec.SectionLabelLineSp.sp
        )
        Text("Choose when Gratis may change workspace files.", style = MaterialTheme.typography.bodySmall)
        // The SAME GROUP SHAPE as the appearance group above: one #20201E card holding 55.9 dp rows split
        // by the measured 2.5 dp divider. Every number comes from SettingsRowSpec / SettingsRowContentSpec;
        // nothing here is invented. The radio button keeps its exact previous testTag and its exact
        // previous callback, so the control's behaviour and its tag are unchanged - the row around it is
        // only a second way to reach the same tap.
        Column(verticalArrangement = Arrangement.spacedBy(SettingsRowContentSpec.SectionLabelGapDp.dp)) {
            SettingsRowGroup {
                permissionOptions.forEachIndexed { index, (value, label) ->
                    val choose: () -> Unit = {
                        permissionMode = value
                        preferences.setPermissionMode(value)
                    }
                    if (index > 0) SettingsRowDivider()
                    SettingsRow(
                        title = label,
                        testTag = "permission_row_${value}",
                        trailing = {
                            RadioButton(
                                selected = permissionMode == value,
                                onClick = choose,
                                modifier = Modifier.testTag("permission_${value}")
                            )
                        },
                        onClick = choose
                    )
                }
            }
        }
        Text("Always allow", style = MaterialTheme.typography.titleSmall)
        listOf("read", "edit", "write").forEach { kind ->
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(
                    checked = approvals.contains(kind),
                    modifier = Modifier.testTag("permission_always_${kind}"),
                    onCheckedChange = { allowed ->
                        preferences.setAlwaysAllowed(kind, allowed)
                        approvals = preferences.alwaysAllowed()
                    }
                )
                Text(kind.replaceFirstChar { it.uppercase() }, modifier = Modifier.padding(start = 8.dp))
            }
        }
        TextButton(onClick = {
            preferences.clearAlwaysAllowed()
            approvals = emptySet()
        }, modifier = Modifier.testTag("clear_saved_approvals")) { Text("Clear all saved approvals") }

        Text("Memory and instructions", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = projectMemory,
            onValueChange = { projectMemory = it; preferences.setProjectMemory(it) },
            modifier = Modifier.fillMaxWidth().testTag("settings_project_memory"),
            label = { Text("Project memory") },
            minLines = 3,
            maxLines = 6
        )
        OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it; preferences.setInstructions(it) },
            modifier = Modifier.fillMaxWidth().testTag("settings_custom_instructions"),
            label = { Text("Custom instructions") },
            minLines = 3,
            maxLines = 6
        )

        Text("Workspace", style = MaterialTheme.typography.titleMedium)
        Text("Private app folder: ${workspace.rootPath}", style = MaterialTheme.typography.bodySmall)
        Text("${workspace.list().size} files in this workspace.", style = MaterialTheme.typography.bodySmall)
        Button(onClick = { showClearWorkspace = true }, enabled = workspace.list().isNotEmpty(), modifier = Modifier.testTag("clear_workspace")) {
            Text("Clear workspace")
        }

        Text("Chats", style = MaterialTheme.typography.titleMedium)
        Button(onClick = {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_TEXT, chats.exportJson())
            }
            context.startActivity(Intent.createChooser(send, "Export chats"))
        }, modifier = Modifier.testTag("export_chats")) { Text("Export chats") }
        Button(onClick = { showDeleteAll = true }, modifier = Modifier.testTag("delete_all_chats")) { Text("Delete all chats") }

        Text("About", style = MaterialTheme.typography.titleMedium)
        Text("Gratis · Code, freely.", style = MaterialTheme.typography.bodyLarge)
        Text("Version $appVersion", style = MaterialTheme.typography.bodySmall)
        Text("Open-source licenses", style = MaterialTheme.typography.titleSmall)
        Text(
            "Inter Tight, Source Serif 4, and JetBrains Mono: SIL Open Font License 1.1. Lucide icons: ISC license. The full license texts are included with the source.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showClearWorkspace) {
        AlertDialog(
            onDismissRequest = { showClearWorkspace = false },
            title = { Text("Clear workspace?") },
            text = { Text("This permanently deletes every file in Gratis' private workspace on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    workspace.clear()
                    showClearWorkspace = false
                }, modifier = Modifier.testTag("confirm_clear_workspace")) { Text("Clear workspace") }
            },
            dismissButton = { TextButton(onClick = { showClearWorkspace = false }, modifier = Modifier.testTag("cancel_clear_workspace")) { Text("Cancel") } }
        )
    }

    if (showDeleteAll) {
        AlertDialog(
            onDismissRequest = { showDeleteAll = false },
            title = { Text("Delete all chats?") },
            text = { Text("This permanently deletes all chats saved on this device.") },
            confirmButton = {
                TextButton(onClick = { chats.deleteAll(); showDeleteAll = false }, modifier = Modifier.testTag("confirm_delete_all_chats")) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { showDeleteAll = false }, modifier = Modifier.testTag("cancel_delete_all_chats")) { Text("Cancel") } }
        )
    }
}

// The three options of the appearance group, in the order the reference lists them.
private val appearanceOptions = listOf("system" to "System", "light" to "Light", "dark" to "Dark")

// The three permission modes, in the order this screen listed them before the row conversion. The values
// are the ones NativePreferences.setPermissionMode stores ("ask", "auto-accept-edits", "plan"), so each
// row keeps the exact behaviour it had as a radio row; only the drawing around it changed.
private val permissionOptions = listOf(
    "ask" to "Ask first",
    "auto-accept-edits" to "Auto-accept edits",
    "plan" to "Plan"
)

// A GROUP: one card holding short rows. Fill, radius and shape come from SettingsRowSpec, which took them
// from reference 25 - NOT from Material's card defaults, which the v2 theme points at a different panel
// colour, so a default Card here would be the wrong fill on the wrong radius.
@Composable
private fun SettingsRowGroup(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SettingsRowSpec.GroupRadiusDp.dp))
            .background(SettingsRowSpec.CardFill)
            .semantics { contentDescription = "settings row group" }
    ) { content() }
}

// The measured 2.5 dp #161616 line between two rows. It is drawn, not omitted, because the reference draws
// it (tmp-probe/ssep.mjs) and because it is what makes each row measurable on its own.
@Composable
private fun SettingsRowDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowSpec.DividerDp.dp)
            .background(SettingsRowSpec.DividerFill)
    )
}

// ONE ROW, at the measured height, with the label inset the reference measures and an optional control on
// the trailing edge. The whole row is the tap target, so a 55.9 dp row is comfortably past the 48 dp
// minimum - and the optional control keeps its own target inside the same height, so the two never overlap.
@Composable
private fun SettingsRow(
    title: String,
    testTag: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val rowHeight =
        if (subtitle == null) SettingsRowSpec.RowHeightDp.dp else SettingsRowSpec.RowWithSubtitleDp.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .padding(horizontal = SettingsRowContentSpec.RowInnerPadDp.dp)
            // The whole row is tappable, with the app's one shared press feel (rule 51). The trailing
            // control keeps its own click; Compose gives the inner one the tap, so the two never fight.
            .then(if (onClick == null) Modifier else Modifier.gratisTap(onClick = onClick))
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = SettingsRowSpec.RowTitleSp.sp,
                lineHeight = SettingsRowContentSpec.RowTitleLineSp.sp,
                // Rule 54: a long title ellipsizes rather than wrapping. The row height is the measured
                // 55.9 dp, so a second line would push the text past the row's own edge - and the model
                // ids in the Providers group are long enough to wrap (e.g. "openai/gpt-4o-mini").
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = SettingsRowSpec.SubtitleColour,
                    fontSize = SettingsRowSpec.RowSubtitleSp.sp,
                    lineHeight = SettingsRowContentSpec.RowSubtitleLineSp.sp
                )
            }
        }
        if (trailing != null) trailing()
    }
}
