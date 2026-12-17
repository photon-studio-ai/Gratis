// Select-model sheet, measured from reference 13 (13-model-picker-dark.jpg, 1080 x 2400 px, 1 dp =
// 2.7551 px). Every number below is from study/measure/sheets-screens.md sections 3, 4 and 5, not a guess:
// sheet fill #151515, sheet top corners 43.3 dp, scrim black 33 %, NO drag handle (reference 13 has 0 pixels
// above the sheet surface brighter than the sheet), and the model list is ONE grouped block (368.40 dp wide,
// rows 60.62 dp tall, 2.14 dp gaps, outer corners 15.8 / 15.15 dp, inner corners 2.54 dp) rather than four
// separate cards. A selected row carries no border and no tint: it differs only by the check mark at its
// right end, in the project's clay Accent (the reference's blue belongs to another product's palette).
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
// row #20201E. The page reads #0E0E0E because the modal scrim (33 % black) darkens the #151515 page, so the
// page token is right and the sheet is the fill the sheet itself draws.
private val ModelSheetFill = Color(0xFF151515)
private val ModelRowFill = Color(0xFF20201E)
private val ModelTitleInk = Color(0xFFF0F0EE)
private val ModelSubtitleInk = Color(0xFF979592)
private val ModelMutedInk = Color(0xFF979691)
private val ModelFootnoteInk = Color(0xFFC2C2BC)
private val ModelPillFill = Color(0xFF2B2B29)
private val ModelPillInk = Color(0xFFC2C2BC)

// Geometry, all measured (section 5.2 / 5.3 / 3 of the measure file).
private val SheetCornerDp = 43.3.dp
private val BlockInsetDp = 12.dp
private val RowHeightDp = 60.62.dp
private val RowGapDp = 2.dp
private val RowOuterTopDp = 15.8.dp
private val RowOuterBottomDp = 15.15.dp
private val RowInnerDp = 2.54.dp
private val BlockGapDp = 12.dp
private val ActionRowHeightDp = 55.91.dp
private val MoreRowHeightDp = 55.90.dp
private val ActionRowCornerDp = 15.8.dp
private val HeaderTopPadDp = 12.dp
private val HeaderHeightDp = 52.dp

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
        shape = RoundedCornerShape(topStart = SheetCornerDp, topEnd = SheetCornerDp),
        containerColor = ModelSheetFill,
        contentColor = ModelTitleInk,
        scrimColor = Color.Black.copy(alpha = 0.33f),
        tonalElevation = 0.dp,
        // NO drag handle. Reference 13 has 0 pixels above the sheet surface brighter than the sheet in
        // y 964-1042 px, all x, while reference 11 (the attach sheet) does carry a grabber. This sheet's
        // header supplies its own 12 dp top padding below instead.
        dragHandle = {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BlockInsetDp)
                .verticalScroll(rememberScrollState())
                .testTag("model_picker_sheet"),
            // The footnote, the Effort row and the More models row stand 12 dp apart (measured 12.13 dp
            // above the footnote ink and 13.60 dp below it, which is the same 12 dp pitch inside the text
            // box's leading).
            verticalArrangement = Arrangement.spacedBy(BlockGapDp)
        ) {
            ModelSheetHeader("Select model", onDismiss, "model_sheet_title")

            // ONE grouped block: first row's top corners are round, the last row's bottom corners are
            // round, and every corner inside the block is 2.54 dp. The 2 dp gaps show the sheet fill
            // through, which is exactly how reference 13 separates its rows.
            Column(verticalArrangement = Arrangement.spacedBy(RowGapDp)) {
                configuredModels.forEachIndexed { index, model ->
                    ModelRow(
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

            // The space under the last row is not empty in the reference: it holds this two-line muted
            // footnote. The 12.5 sp size is measured: at this width the sentence needs two lines, exactly
            // as the reference footnote does. The reference's ink starts 25.04 dp from the page edge (13 dp
            // in from the block edge); this text keeps the block's own 12 dp inset because the verified
            // two-line wrap is measured against the full 368 dp block width.
            Text(
                "Gratis 1 works offline and needs no key. Other models need your own API key from " +
                    "Google, OpenRouter or another provider.",
                color = ModelFootnoteInk,
                fontFamily = InterTight,
                fontSize = 12.5.sp,
                lineHeight = 17.0.sp,
                modifier = Modifier.testTag("model_sheet_footnote")
            )

            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ActionRowHeightDp)
                        .clip(RoundedCornerShape(ActionRowCornerDp))
                        .background(ModelRowFill)
                        .gratisTap(onClick = { effortMenu = true })
                        .padding(horizontal = 12.dp)
                        .testTag("effort_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Effort", modifier = Modifier.weight(1f), color = ModelTitleInk, fontSize = 18.sp)
                    Box(
                        modifier = Modifier
                            .height(21.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ModelPillFill)
                            .padding(horizontal = 8.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Recommended", color = ModelPillInk, fontSize = 12.sp, maxLines = 1)
                    }
                    Spacer(Modifier.width(8.dp))
                    // The current value is MUTED in the reference (#979691), not a title: only the row's
                    // own label carries the primary ink.
                    Text(
                        preferences.effort().replaceFirstChar { it.uppercase() },
                        color = ModelMutedInk,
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

            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MoreRowHeightDp)
                        .clip(RoundedCornerShape(ActionRowCornerDp))
                        .background(ModelRowFill)
                        .gratisTap(onClick = { moreModels = !moreModels })
                        .padding(horizontal = 12.dp)
                        .testTag("more_models"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("More models", modifier = Modifier.weight(1f), color = ModelTitleInk, fontSize = 18.sp)
                    Text(if (moreModels) "⌃" else "›", color = ModelMutedInk, fontSize = 26.sp)
                }
                if (moreModels) {
                    Spacer(Modifier.height(8.dp))
                    if (additionalModels.isEmpty()) {
                        Text(
                            "All catalog models are already shown.",
                            modifier = Modifier.padding(12.dp),
                            color = ModelMutedInk,
                            fontSize = 14.sp
                        )
                    } else {
                        // The expansion is a second grouped block: the same row heights, the same 2 dp
                        // gaps and the same outer/inner corners as the first block.
                        Column(verticalArrangement = Arrangement.spacedBy(RowGapDp)) {
                            additionalModels.forEachIndexed { index, model ->
                                ModelRow(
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
            // Reference 13 leaves 16.16 dp of plain sheet surface under the More models row, so the last
            // 12 dp block gap plus this 4 dp spacer is that bottom band.
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ModelSheetHeader(title: String, onDismiss: () -> Unit, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Its own top padding, because the sheet draws no drag handle: the header's close ink then
            // lands at about 30.34 dp below the sheet tip, which is the reference's own number.
            .padding(top = HeaderTopPadDp)
            .height(HeaderHeightDp)
            .padding(horizontal = 2.dp),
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
                // 18 sp gives a 13.07 dp capital in Inter Tight, which is the reference cap height.
                fontSize = 18.sp,
                maxLines = 1
            )
        }
        Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun ModelRow(
    model: ModelOption,
    selected: Boolean,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(
        topStart = if (first) RowOuterTopDp else RowInnerDp,
        topEnd = if (first) RowOuterTopDp else RowInnerDp,
        bottomStart = if (last) RowOuterBottomDp else RowInnerDp,
        bottomEnd = if (last) RowOuterBottomDp else RowInnerDp
    )
    // ONE tag rule, no aliases: the model id's last path segment, with '-' written as '_'. That is the
    // form the tests already use (model_option_nvidia_llama_3.1_8b_instruct), and a second hidden tag on
    // the same row would be two clickable nodes for one control.
    val rowTag = "model_option_${model.provider}_${model.id.substringAfterLast('/').replace('-', '_')}"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeightDp)
            .clip(shape)
            .background(ModelRowFill)
            .gratisTap(onClick = onClick)
            .padding(horizontal = 12.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                model.displayName,
                color = ModelTitleInk,
                fontFamily = InterTight,
                // 17.5 sp, measured: the capital F of "Fable 5.2" in reference 13 has 37 px = 13.43 dp of
                // ink, while an 18 sp capital measured 38 px = 13.79 dp, so the reference name is one
                // pixel of cap height smaller.
                fontSize = 17.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                model.subtitle,
                color = ModelSubtitleInk,
                fontFamily = InterTight,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            ModelCheckMark("model_check_" + model.id)
            // The check ends 19.41 dp from the row's right edge in the reference, and this row already
            // spends 12 dp of padding on that side.
            Spacer(Modifier.width(7.dp))
        }
    }
}

// The selected row's mark: 18.15 x 15.97 dp of clay Accent, drawn as two round-capped strokes so the box is
// exactly the measured size (a font glyph's ink box would depend on the typeface). It is the ONLY signal a
// selected row carries, which is what reference 13 shows.
@Composable
private fun ModelCheckMark(tag: String) {
    Box(modifier = Modifier.size(width = 18.15.dp, height = 15.97.dp).testTag(tag)) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val stroke = h * 0.19f
            drawLine(
                color = GratisPalette.Accent,
                start = Offset(w * 0.04f, h * 0.52f),
                end = Offset(w * 0.36f, h * 0.86f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = GratisPalette.Accent,
                start = Offset(w * 0.36f, h * 0.86f),
                end = Offset(w * 0.96f, h * 0.14f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
