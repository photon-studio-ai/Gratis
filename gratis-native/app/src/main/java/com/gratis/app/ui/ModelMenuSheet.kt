// ROUND 4 (owner, 2026-12-24): THE MODEL SHEET (tap the model pill).
//
// Sheet top y=961, title "Select model" centred 105 px below it, X at x=105. Model cards x 33..1047,
// radius 44 px, from y=1182 (sheet top + 221), 162 px tall, 6 px apart. Selected row: blue name, blue
// description and a blue tick. 33 px under the last card: the Effort row (154 px, value + chevron); 33 px
// under that: More models (154 px) because this app really has 7 models (more than 4).
//
// Effort page: the SAME sheet glides its top to y=1228 in 200 ms while the old page fades out over 70 ms
// and the new page fades in over 130 ms (never both in the composition at once); back arrow at x=105,
// rows 154 px: Low, Medium ("Recommended" tag), High, Extra, Max. Picking effort moves the tick and
// STAYS. More models page: sheet top 961, back arrow, all 7 models (7 x 162 + 6 x 6 = 1170 px, ending at
// y=2352 inside the 2400 screen). Picking a model saves it and closes the sheet (about 150 ms).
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.ModelOption
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.ui.theme.InterTight

private enum class ModelPage { MAIN, EFFORT, MORE }

private const val MODEL_SHEET_H_PX = 1439f
private const val MODEL_TOP_PX = 961f
private const val EFFORT_TOP_PX = 1228f
private const val MORE_TOP_PX = 961f
private const val ROWS_START_PX = 221f
private const val SIDE_PX = 33f
private const val MODEL_ROW_PX = 162f
private const val ROW_GAP_PX = 6f
private const val ACTION_ROW_PX = 154f
private const val CARD_RADIUS_PX = 44f

/** A model's stable tag id: '/' and '-' both become '_' (e.g. openai/gpt-4o-mini -> openai_gpt_4o_mini). */
internal fun modelTagId(modelId: String): String = modelId.replace('/', '_').replace('-', '_')

@Composable
internal fun ModelMenuSheet(
    preferences: NativePreferences,
    onDismiss: () -> Unit,
    onSelectionChanged: () -> Unit = {},
) {
    var page by remember { mutableStateOf(ModelPage.MAIN) }
    // The current effort is read once and then kept locally so the tick moves the moment a row is tapped.
    var currentEffort by remember { mutableStateOf(preferences.effort()) }
    val allModels = ProviderCatalog.modelOptions
    val mainModels = allModels.take(4)
    val selectedProvider = preferences.selectedProvider()
    val selectedModel = preferences.selectedModel()
    val pageTop = when (page) {
        ModelPage.MAIN -> MODEL_TOP_PX
        ModelPage.EFFORT -> EFFORT_TOP_PX
        ModelPage.MORE -> MORE_TOP_PX
    }

    GratisSheetHost(
        sheetTag = "model_menu_sheet",
        scrimTag = "model_menu_scrim",
        sheetHeightPx = MODEL_SHEET_H_PX,
        // restTop = the target page's own top so the scrim stays at 60 % on every page. The host glides
        // the top from the current position to targetTopPx over 200 ms in one direction (retargeting
        // from the current top if asked again mid-glide); the content swap itself is the 70 + 130 ms
        // sequential fade in SheetPageSwitcher, never a cross-fade.
        restTopPx = pageTop,
        targetTopPx = pageTop,
        snapRestTopPx = pageTop,
        snapFullTopPx = pageTop,
        dragEnabled = true,
        pageKey = page,
        onBack = {
            if (page != ModelPage.MAIN) {
                page = ModelPage.MAIN
                true
            } else {
                false
            }
        },
        onDismiss = onDismiss,
    ) { controller ->
        // ROUND 5 ITEM 7: sequential page swap. Only the page currently drawn is composed; the target
        // page's top is handed to the host at request time so the 200 ms glide starts with the fade.
        SheetPageSwitcher(target = page, modifier = Modifier.fillMaxSize()) { shown ->
            val shownPage = shown as ModelPage
            Box(Modifier.fillMaxSize()) {
                SheetHeader(
                    title = when (shownPage) {
                        ModelPage.MAIN -> "Select model"
                        ModelPage.EFFORT -> "Effort"
                        ModelPage.MORE -> "More models"
                    },
                    titleTag = "model_menu_title",
                    back = shownPage != ModelPage.MAIN,
                    leftTag = if (shownPage != ModelPage.MAIN) "model_menu_back" else "model_menu_close",
                    onLeftClick = {
                        if (shownPage != ModelPage.MAIN) page = ModelPage.MAIN else controller.close()
                    },
                )
                when (shownPage) {
                    ModelPage.MAIN -> ModelMainPage(
                        models = mainModels,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        effort = currentEffort,
                        onPickModel = { model ->
                            preferences.setModel(model.provider, model.id)
                            onSelectionChanged()
                            controller.close()
                        },
                        onOpenEffort = { page = ModelPage.EFFORT },
                        onOpenMore = { page = ModelPage.MORE },
                    )
                    ModelPage.EFFORT -> EffortPage(
                        effort = currentEffort,
                        onPick = { level ->
                            preferences.setEffort(level)
                            currentEffort = level
                            onSelectionChanged()
                        },
                    )
                    ModelPage.MORE -> MoreModelsPage(
                        models = allModels,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        onPickModel = { model ->
                            preferences.setModel(model.provider, model.id)
                            onSelectionChanged()
                            controller.close()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelMainPage(
    models: List<ModelOption>,
    selectedProvider: String,
    selectedModel: String,
    effort: String,
    onPickModel: (ModelOption) -> Unit,
    onOpenEffort: () -> Unit,
    onOpenMore: () -> Unit,
) {
    Box(Modifier.fillMaxSize().testTag("model_menu_main_page")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetDp(ROWS_START_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            models.forEachIndexed { index, model ->
                ModelCard(
                    model = model,
                    selected = model.provider == selectedProvider && model.id == selectedModel,
                    onClick = { onPickModel(model) },
                )
                if (index != models.lastIndex) Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
            }
            Spacer(Modifier.height(sheetDp(33f)))
            ActionRow(
                label = "Effort",
                value = effort.replaceFirstChar { it.uppercase() },
                tag = "model_menu_effort_row",
                onClick = onOpenEffort,
            )
            Spacer(Modifier.height(sheetDp(33f)))
            ActionRow(
                label = "More models",
                value = null,
                tag = "model_menu_more_row",
                onClick = onOpenMore,
            )
        }
    }
}

@Composable
private fun EffortPage(
    effort: String,
    onPick: (String) -> Unit,
) {
    Box(Modifier.fillMaxSize().testTag("model_menu_effort_page")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetDp(ROWS_START_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            NativePreferences.EFFORT_LEVELS.forEachIndexed { index, level ->
                val selected = level == effort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(sheetDp(ACTION_ROW_PX))
                        .clip(RoundedCornerShape(sheetDp(CARD_RADIUS_PX)))
                        .background(SheetCard)
                        .gratisTap(onClick = { onPick(level) })
                        .padding(horizontal = sheetDp(42f))
                        .testTag("model_menu_effort_$level"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        level.replaceFirstChar { it.uppercase() },
                        color = SheetBodyInk,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 19.sp,
                        maxLines = 1,
                    )
                    if (level == "medium") {
                        Spacer(Modifier.width(sheetDp(20f)))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(SheetTagFill)
                                .padding(horizontal = sheetDp(22f), vertical = sheetDp(8f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Recommended",
                                color = SheetMutedInk,
                                fontFamily = InterTight,
                                fontSize = 13.sp,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (selected) {
                        SheetTick(tag = "model_menu_effort_tick_$level")
                    }
                }
                if (index != NativePreferences.EFFORT_LEVELS.lastIndex) {
                    Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
                }
            }
        }
    }
}

@Composable
private fun MoreModelsPage(
    models: List<ModelOption>,
    selectedProvider: String,
    selectedModel: String,
    onPickModel: (ModelOption) -> Unit,
) {
    Box(Modifier.fillMaxSize().testTag("model_menu_more_page")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetDp(ROWS_START_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            models.forEachIndexed { index, model ->
                ModelCard(
                    model = model,
                    selected = model.provider == selectedProvider && model.id == selectedModel,
                    onClick = { onPickModel(model) },
                )
                if (index != models.lastIndex) Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: ModelOption,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(MODEL_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .padding(horizontal = sheetDp(36f))
            .testTag("model_menu_row_${modelTagId(model.id)}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(sheetDp(4f)),
        ) {
            Text(
                model.displayName,
                color = if (selected) SheetBlue else SheetBodyInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                model.subtitle,
                color = if (selected) SheetBlue else SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(sheetDp(14f)))
        if (selected) {
            SheetTick(tag = "model_menu_tick_${modelTagId(model.id)}")
        } else {
            // Reserve the same space so a selected row's text does not reflow when the tick appears.
            Spacer(Modifier.size(sheetDp(40f)))
        }
    }
}

@Composable
private fun ActionRow(
    label: String,
    value: String?,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(ACTION_ROW_PX))
            .clip(RoundedCornerShape(sheetDp(CARD_RADIUS_PX)))
            .background(SheetCard)
            .gratisTap(onClick = onClick)
            .padding(horizontal = sheetDp(42f))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 19.sp,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        if (value != null) {
            Text(
                value,
                color = SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 17.sp,
                maxLines = 1,
                modifier = Modifier.testTag(tag + "_value"),
            )
            Spacer(Modifier.width(sheetDp(14f)))
        }
        SheetGlyphIcon(glyph = SheetGlyph.Chevron, tint = SheetMutedInk, glyphSize = sheetDp(26f))
    }
}
