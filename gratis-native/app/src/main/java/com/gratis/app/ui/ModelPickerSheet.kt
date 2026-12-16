// Select-model sheet. All visual numbers are copied from the sheet that used to sit at the bottom of
// ComposerBar.kt: sheet fill 0xFF20201E, 45 dp top corners, card fill 0xFF2F2F2D, card height 61.5 dp,
// 14 dp outer / 4 dp inner card radii, 2 dp between cards, 18 sp title, 14 sp subtitle, 24 sp check mark.
// A selected card carries NO border and NO tint: it differs only by the check mark at its right end.
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.ModelOption
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.InterTight

// Measured with sharp from study/screenshots/13-model-picker-dark.jpg: page #0E0E0E, sheet #151515,
// card #20201E. The page reads #0E0E0E because the modal scrim (33 % black) darkens the #151515 page,
// so the page token is right and only the sheet and the card were one step too light.
private val ModelSheetFill = Color(0xFF151515)
private val ModelCardFill = Color(0xFF20201E)
private val ModelFootnoteInk = Color(0xFFC1C2BC)
private val ModelHandleFill = Color(0xFF3C3C3A)
private val ModelBadgeFill = Color(0xFF3C3C3A)
private val ModelTitleInk = Color(0xFFF5F5F3)
private val ModelMutedInk = Color(0xFFAAA9A4)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelPickerSheet(
    preferences: NativePreferences,
    onDismiss: () -> Unit
) {
    var effortMenu by remember { mutableStateOf(false) }
    var moreModels by remember { mutableStateOf(false) }
    val selectedProvider = ProviderCatalog.find(preferences.selectedProvider()) ?: ProviderCatalog.providers.first()
    val orderedProviders = listOf(selectedProvider) + ProviderCatalog.providers.filterNot { it.id == selectedProvider.id }
    val allModels = orderedProviders.flatMap { provider -> ProviderCatalog.modelOptions.filter { it.provider == provider.id } }
    val configuredModels = allModels.take(4)
    val additionalModels = allModels.drop(4)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 45.dp, topEnd = 45.dp),
        containerColor = ModelSheetFill,
        contentColor = ModelTitleInk,
        scrimColor = Color.Black.copy(alpha = 0.33f),
        tonalElevation = 0.dp,
        dragHandle = { ModelSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .verticalScroll(rememberScrollState())
                .testTag("model_picker_sheet"),
            // 12 dp, measured: in reference 13 the gap between the Effort row and the More models row is
            // 31 px = 11.25 dp, so the sheet's block pitch is 12 dp rather than the 8 dp used before.
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ModelSheetHeader("Select model", onDismiss, "model_sheet_title")

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                configuredModels.forEachIndexed { index, model ->
                    ModelSheetCard(
                        model = model,
                        selected = preferences.selectedProvider() == model.provider &&
                            preferences.selectedModel() == model.id,
                        first = index == 0,
                        last = index == configuredModels.lastIndex,
                        onClick = {
                            preferences.setModel(model.provider, model.id)
                            onDismiss()
                        }
                    )
                }
            }

            // The space under the last card is not empty in the reference: it holds this two-line muted
            // footnote. Measured there: last card bottom to Effort row top = 161 px = 58.4 dp, the
            // footnote ink spans 1891..1977 px, and its ink colour is #C1C2BC. At 14 sp with a 17.2 sp
            // line height this block is about 34.4 dp tall, so 12 + 34.4 + 12 = 58.4 dp, which is the
            // reference number rather than an empty hole.
            Text(
                // Long enough to take two lines in the 344 dp measure, which is what the reference
                // footnote does and what makes the last-card to Effort-row space 58.4 dp. The size is
                // measured, not chosen: this 120-character sentence is 52.957 em of advance in Inter
                // Tight, so at 14 sp it needs 741 dp and wraps to THREE lines (CI measured the space at
                // 78.0 dp). Two lines in a 344 dp measure need 688 dp of advance, i.e. at most 12.99 sp;
                // 12.5 sp gives 662 dp and lands on two lines with 26 dp to spare. The reference's own
                // footnote ink is 33 px = 11.98 dp of cap plus descender, about 12.9 sp, so 12.5 sp is
                // the closest size to the reference that also wraps the way the reference does.
                "Gratis 1 works offline and needs no key. Other models need your own API key from " +
                    "Google, OpenRouter or another provider.",
                color = ModelFootnoteInk,
                fontFamily = InterTight,
                fontSize = 12.5.sp,
                // 17.0 sp keeps the two-line block at 34 dp, so 12 + 34 + 12 = 58 dp against the
                // measured 58.4 dp (CI reported 78.0 dp when this block was three lines at 14 sp).
                lineHeight = 17.0.sp,
                modifier = Modifier.testTag("model_sheet_footnote")
            )

            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ModelCardFill)
                        .clickable { effortMenu = true }
                        .padding(horizontal = 12.dp)
                        .testTag("effort_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Effort", modifier = Modifier.weight(1f), color = ModelTitleInk, fontSize = 18.sp)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(ModelBadgeFill)
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("Recommended", color = ModelMutedInk, fontSize = 12.sp, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        preferences.effort().replaceFirstChar { it.uppercase() },
                        color = ModelTitleInk,
                        fontSize = 16.sp,
                        modifier = Modifier.testTag("effort_current")
                    )
                    Text("›", color = ModelMutedInk, fontSize = 26.sp, modifier = Modifier.padding(start = 8.dp))
                }
                DropdownMenu(
                    expanded = effortMenu,
                    onDismissRequest = { effortMenu = false }
                ) {
                    listOf("low", "medium", "high").forEach { level ->
                        DropdownMenuItem(
                            text = { Text(level.replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.testTag("effort_$level"),
                            onClick = {
                                preferences.setEffort(level)
                                effortMenu = false
                            }
                        )
                    }
                }
            }

            Column(Modifier.padding(top = 3.25.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ModelCardFill)
                        .clickable { moreModels = !moreModels }
                        .padding(horizontal = 12.dp)
                        .testTag("more_models"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("More models", modifier = Modifier.weight(1f), color = ModelTitleInk, fontSize = 18.sp)
                    Text(if (moreModels) "⌃" else "›", color = ModelMutedInk, fontSize = 26.sp)
                }
                if (moreModels) {
                    if (additionalModels.isEmpty()) {
                        Text(
                            "All catalog models are already shown.",
                            modifier = Modifier.padding(12.dp),
                            color = ModelMutedInk,
                            fontSize = 14.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            additionalModels.forEachIndexed { index, model ->
                                ModelSheetCard(
                                    model = model,
                                    selected = preferences.selectedProvider() == model.provider &&
                                        preferences.selectedModel() == model.id,
                                    first = index == 0,
                                    last = index == additionalModels.lastIndex,
                                    onClick = {
                                        preferences.setModel(model.provider, model.id)
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ModelSheetDragHandle() {
    Box(
        Modifier
            .padding(top = 4.dp)
            .size(width = 36.dp, height = 5.dp)
            .clip(CircleShape)
            .background(ModelHandleFill)
    )
}

@Composable
private fun ModelSheetHeader(title: String, onDismiss: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("sheet_close")
        ) {
            Icon(
                painterResource(com.gratis.app.R.drawable.ic_close),
                // NOT "Close sheet": Material3's modal dismiss node already carries that description
                // (it is the node TappableControlsAuditTest clicks to close the sheet, and it worked in
                // the v60 tree where this icon also said "Close"). Reusing the same words here created a
                // second node with the identical description, which broke that test with "found 2".
                contentDescription = "Close",
                tint = ModelTitleInk,
                modifier = Modifier.size(24.dp)
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(
                title,
                modifier = Modifier.testTag(tag),
                color = ModelTitleInk,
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
private fun ModelSheetCard(
    model: ModelOption,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(
        topStart = if (first) 14.dp else 4.dp,
        topEnd = if (first) 14.dp else 4.dp,
        bottomStart = if (last) 14.dp else 4.dp,
        bottomEnd = if (last) 14.dp else 4.dp
    )
    // ONE tag rule, no aliases: the model id's last path segment, with '-' written as '_'. That is the
    // form the tests already use (model_option_nvidia_llama_3.1_8b_instruct), and a second hidden tag on
    // the same card would be two clickable nodes for one control.
    val cardTag = "model_option_${model.provider}_${model.id.substringAfterLast('/').replace('-', '_')}"
    ModelSheetCardBody(model, selected, shape, cardTag, onClick)
}

@Composable
private fun ModelSheetCardBody(
    model: ModelOption,
    selected: Boolean,
    shape: Shape,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(61.5.dp)
            .clip(shape)
            .background(ModelCardFill)
            .gratisTap(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                model.displayName,
                color = ModelTitleInk,
                fontFamily = InterTight,
                // 17.5 sp, measured: the capital F of "Fable 5.2" in reference 13 has 37 px = 13.43 dp of
                // ink, while our 18 sp capital G measured 38 px = 13.79 dp, so the reference name is one
                // pixel of cap height smaller. 13.43 dp / 0.7275 (Inter Tight cap ratio) = 18.46 sp gross,
                // and about 17.5 sp once the ~2 px antialias fringe is removed from both bands.
                fontSize = 17.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(model.subtitle, color = ModelMutedInk, fontFamily = InterTight, fontSize = 14.sp, maxLines = 1)
        }
        if (selected) {
            Text(
                "✓",
                color = GratisPalette.Accent,
                fontSize = 24.sp,
                modifier = Modifier.testTag("model_check_" + model.id)
            )
        }
    }
}
