// ROUND 16 ITEM A (owner, 2026-12-28): THE MODEL SHEET — the owner's px layout.
//
// All numbers are screen px on the 1080 x 2400 screen (1 dp = 2.75 px), relative to the sheet top:
//   MAIN page: sheet top y=964; title "Model"; X visible 45 px at (105, 1068) = 104 below the top.
//     Model rows x 33..1047, from y=1172 (208 below the top), 167 px each, 6 px gaps, fill #1F1F1F,
//     only the group's ends rounded; text x=67; name 17 sp, description 14 sp grey; a small blue pill
//     badge beside the name; selected = light blue (#6CA9EE) name, description and a 50 x 46 px tick.
//     Grey footnote y 1885..1976: "Some models need your own key. Learn more" ("Learn more" underlined,
//     opens a short explanation). Effort row y 2015..2169 (value and > at right); "More models" row from
//     y=2201. The content scrolls and fades out at the bottom from y~2260.
//   MORE MODELS page: sheet top y=222, back arrow, title "More models", ONLY the models that are not on
//     the first page (3 Flash, 4 Lean, 4 Pro), with their badges.
//   EFFORT page: sheet top y=1229; rows 154 px, 6 px gaps, from y=1438: Low, Medium (grey "Recommended"
//     pill), High, Extra, Max (amber warning pill "Uses more of your key"); below, grey:
//     "Higher effort means more thorough responses, but takes longer and uses your limits faster."
//
// ROUND 16 ITEM B (motion, same file): the open slide uses the model curve (22, 46, 88, 96, 99, 100 % at
// 33 ms steps); a page change glides the top over 250 ms (74, 87, 92, 95 ... 100 %) while the old page
// fades out in 33 ms and the new one in 67 ms; picking a model turns the row blue at once, slides the
// tick from the old row to the new one in 130 ms, sweeps a highlight across the row and drops the sheet
// in 100 ms, and calls onSelectionChanged about 200 ms after the pick (so the composer pill rolls its
// name — the effort label rolls the same way — over 150 ms, see VoiceComposer's ModelChip).
package com.gratis.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.gratis.app.data.ModelOption
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.ui.theme.InterTight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ModelPage { MAIN, EFFORT, MORE }

// ---- the owner's screen px, relative to each page's own sheet top ----
private const val MODEL_TOP_PX = 964f
private const val EFFORT_TOP_PX = 1229f
private const val MORE_TOP_PX = 222f
private const val MODEL_SHEET_H_PX = 2400f - MORE_TOP_PX
private const val HEADER_CENTRE_OFFSET_PX = 104f // X/title centre 1068 at top 964
private const val HEADER_INK_PX = 45f
private const val ROWS_TOP_PX = 208f // main 964+208=1172; more 222+208=430
private const val EFFORT_ROWS_TOP_PX = 209f // 1229+209=1438
private const val SIDE_PX = 33f
private const val ROW_TEXT_INSET_PX = 34f // row left 33 + 34 = text x 67
private const val MODEL_ROW_PX = 167f
private const val ROW_GAP_PX = 6f
private const val ACTION_ROW_PX = 154f
private const val GROUP_RADIUS_PX = 44f
private const val FOOTNOTE_TOP_PX = 921f // 964+921=1885
private const val FOOTNOTE_HEIGHT_PX = 91f // 1885..1976
private const val EFFORT_ROW_TOP_PX = 1051f // 964+1051=2015
private const val MORE_ROW_TOP_PX = 1237f // 964+1237=2201
private const val MAIN_CONTENT_HEIGHT_PX = 1436f // 2400-964
// The header's touch region ends here (X box 39..169, title 71..137); the scrollable list starts BELOW
// it, so the list can never swallow the sheet's own X / drag touches.
private const val MODEL_HEADER_H_PX = 190f
private const val BOTTOM_FADE_TOP_PX = 1296f // 964+1296=2260
private const val EFFORT_NOTE_TOP_PX = 1051f // below the five effort rows
private const val TICK_W_PX = 50f
private const val TICK_H_PX = 46f

/** ROUND 16 ITEM A: the selected model's light blue (#6CA9EE) for the name, description and tick. */
internal val ModelSelectedBlue = Color(0xFF6CA9EE)
internal const val MODEL_SELECTED_BLUE_ARGB = 0xFF6CA9EE
/** ROUND 16 ITEM A: the small blue pill badge beside a model name. */
private val ModelBadgeFill = Color(0xFF2977D5)
private val ModelBadgeInk = Color(0xFFF5F5F5)
private val EffortWarningFill = Color(0x33E8A33D)
private val EffortWarningInk = Color(0xFFE8A33D)

/** The model row's badge text, published for the tests. */
internal val ModelBadgeTextKey = SemanticsPropertyKey<String>("ModelBadgeText")
/** ROUND 16 ITEM A: the name / description font size in sp and the painted colour (ARGB long). */
internal val ModelTextSizeSpKey = SemanticsPropertyKey<Float>("ModelTextSizeSp")
internal val ModelTextColorKey = SemanticsPropertyKey<Long>("ModelTextColor")

/** A model's stable tag id: '/' and '-' both become '_' (e.g. openai/gpt-4o-mini -> openai_gpt_4o_mini). */
internal fun modelTagId(modelId: String): String = modelId.replace('/', '_').replace('-', '_')

@Composable
internal fun ModelMenuSheet(
    preferences: NativePreferences,
    onDismiss: () -> Unit,
    onSelectionChanged: () -> Unit = {},
) {
    var page by remember { mutableStateOf(ModelPage.MAIN) }
    var currentEffort by remember { mutableStateOf(preferences.effort()) }
    // ROUND 16 ITEM B: the row the owner picked in THIS session (blue at once, tick slides to it).
    val allModels = ProviderCatalog.modelOptions
    val mainModels = allModels.take(4)
    val moreModels = allModels.drop(4)
    var showKeyNote by remember { mutableStateOf(false) }
    // ROUND 16 ITEM B: the picked row (blue at once, tick slides to it, one highlight sweep) and the
    // pill-label callback that runs ~200 ms after the pick.
    var pickSweepToken by remember { mutableStateOf(0) }
    var pickSweepId by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val pageTop = when (page) {
        ModelPage.MAIN -> MODEL_TOP_PX
        ModelPage.EFFORT -> EFFORT_TOP_PX
        ModelPage.MORE -> MORE_TOP_PX
    }

    GratisSheetHost(
        sheetTag = "model_menu_sheet",
        scrimTag = "model_menu_scrim",
        sheetHeightPx = MODEL_SHEET_H_PX,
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
        openMs = MODEL_OPEN_MS,
        openP = MODEL_OPEN_P,
        pageSpec = { from, to -> modelPageSpec(from, to) },
        heightFollowsTop = true,
    ) { controller ->
        SheetPageSwitcher(
            target = page,
            modifier = Modifier.fillMaxSize(),
            fadeOutMs = MODEL_PAGE_FADE_OUT_MS,
            fadeInMs = MODEL_PAGE_FADE_IN_MS,
        ) { shown ->
            // ROUND 16 ITEM B: read the selected model HERE (inside the page content) so the row colours
            // update on the very frame the pick is made (the pick state is read in this same scope).
            val selectedProvider = preferences.selectedProvider()
            val selectedModel = preferences.selectedModel()
            val shownPage = shown as ModelPage
            Box(Modifier.fillMaxSize()) {
                SheetHeader(
                    title = when (shownPage) {
                        ModelPage.MAIN -> "Model"
                        ModelPage.EFFORT -> "Effort"
                        ModelPage.MORE -> "More models"
                    },
                    titleTag = "model_menu_title",
                    back = shownPage != ModelPage.MAIN,
                    leftTag = if (shownPage != ModelPage.MAIN) "model_menu_back" else "model_menu_close",
                    onLeftClick = {
                        if (shownPage != ModelPage.MAIN) page = ModelPage.MAIN else controller.close()
                    },
                    centreOffsetPx = HEADER_CENTRE_OFFSET_PX,
                    inkPx = HEADER_INK_PX,
                )
                when (shownPage) {
                    ModelPage.MAIN -> ModelMainPage(
                        models = mainModels,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        effort = currentEffort,
                        sweepId = pickSweepId,
                        sweepToken = pickSweepToken,
                        onPickModel = { model ->
                            if (pickSweepId.isEmpty()) {
                                pickSweepId = model.id
                                pickSweepToken++
                                preferences.setModel(model.provider, model.id)
                                scope.launch {
                                    delay(PICK_TICK_MS.toLong())
                                    controller.close(PICK_DROP_MS)
                                    delay((CALLBACK_MS - PICK_TICK_MS).toLong())
                                    onSelectionChanged()
                                }
                            }
                        },
                        onOpenEffort = { page = ModelPage.EFFORT },
                        onOpenMore = { page = ModelPage.MORE },
                        onOpenKeyNote = { showKeyNote = true },
                    )
                    ModelPage.EFFORT -> EffortPage(
                        effort = currentEffort,
                        onPick = { level ->
                            preferences.setEffort(level)
                            currentEffort = level
                            // ROUND 16 ITEM B: the effort label in the pill rolls the same way, ~200 ms
                            // after the pick.
                            scope.launch {
                                delay(CALLBACK_MS.toLong())
                                onSelectionChanged()
                            }
                        },
                    )
                    ModelPage.MORE -> MoreModelsPage(
                        models = moreModels,
                        selectedProvider = selectedProvider,
                        selectedModel = selectedModel,
                        sweepId = pickSweepId,
                        sweepToken = pickSweepToken,
                        onPickModel = { model ->
                            if (pickSweepId.isEmpty()) {
                                pickSweepId = model.id
                                pickSweepToken++
                                preferences.setModel(model.provider, model.id)
                                scope.launch {
                                    delay(PICK_TICK_MS.toLong())
                                    controller.close(PICK_DROP_MS)
                                    delay((CALLBACK_MS - PICK_TICK_MS).toLong())
                                    onSelectionChanged()
                                }
                            }
                        },
                    )
                }
                if (showKeyNote) {
                    KeyNoteOverlay(onClose = { showKeyNote = false })
                }
            }
        }
    }
}

/** ROUND 16 ITEM A: the grouped-row shape: ONLY the group's ends are rounded. */
private fun groupShape(index: Int, count: Int) = RoundedCornerShape(
    topStart = sheetDp(if (index == 0) GROUP_RADIUS_PX else 0f),
    topEnd = sheetDp(if (index == 0) GROUP_RADIUS_PX else 0f),
    bottomStart = sheetDp(if (index == count - 1) GROUP_RADIUS_PX else 0f),
    bottomEnd = sheetDp(if (index == count - 1) GROUP_RADIUS_PX else 0f),
)

@Composable
private fun ModelMainPage(
    models: List<ModelOption>,
    selectedProvider: String,
    selectedModel: String,
    effort: String,
    sweepId: String,
    sweepToken: Int,
    onPickModel: (ModelOption) -> Unit,
    onOpenEffort: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenKeyNote: () -> Unit,
) {
    Box(Modifier.fillMaxSize().testTag("model_menu_main_page")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetDp(MODEL_HEADER_H_PX))
                .height(sheetDp(MAIN_CONTENT_HEIGHT_PX - MODEL_HEADER_H_PX))
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(sheetDp(ROWS_TOP_PX - MODEL_HEADER_H_PX)))
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = sheetDp(SIDE_PX)),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    models.forEachIndexed { index, model ->
                        ModelRow(
                            model = model,
                            selected = model.provider == selectedProvider && model.id == selectedModel,
                            shape = groupShape(index, models.size),
                            sweep = if (sweepId == model.id) sweepToken else 0,
                            onClick = { onPickModel(model) },
                        )
                        if (index != models.lastIndex) Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
                    }
                }
                // The floating tick: one element, positioned at the selected row and animated between
                // rows on a pick (the row colours change at once; the tick slides in ~130 ms).
                ModelFloatingTick(
                    models = models,
                    selectedProvider = selectedProvider,
                    selectedModel = selectedModel,
                )
            }
            Spacer(Modifier.height(sheetDp(NOTE_GAP_PX)))
            KeyFootnote(onOpenKeyNote)
            Spacer(Modifier.height(sheetDp(ACTION_GAP_PX)))
            Box(Modifier.padding(horizontal = sheetDp(SIDE_PX))) {
                ActionRow(
                    label = "Effort",
                    value = effort.replaceFirstChar { it.uppercase() },
                    tag = "model_menu_effort_row",
                    onClick = onOpenEffort,
                )
            }
            Spacer(Modifier.height(sheetDp(ACTION_GAP2_PX)))
            Box(Modifier.padding(horizontal = sheetDp(SIDE_PX))) {
                ActionRow(
                    label = "More models",
                    value = null,
                    tag = "model_menu_more_row",
                    onClick = onOpenMore,
                )
            }
            Spacer(Modifier.height(sheetDp(140f)))
        }
        // ROUND 16 ITEM A: the content fades out at the bottom from y~2260 (rel 1296..1436).
        Box(
            Modifier
                .offset(y = sheetDp(BOTTOM_FADE_TOP_PX))
                .fillMaxWidth()
                .height(sheetDp(MAIN_CONTENT_HEIGHT_PX - BOTTOM_FADE_TOP_PX))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x00181818), Color(0xFF181818)),
                    )
                )
                .testTag("model_menu_bottom_fade"),
        )
    }
}

/** ROUND 16 ITEM B: pick timing — tick slide 130 ms, sheet drop 100 ms, pill roll starts at ~200 ms. */
internal const val PICK_TICK_MS = 130
internal const val PICK_DROP_MS = 100
internal const val CALLBACK_MS = 200

// Vertical gaps derived from the owner's numbers (rel, from the sheet top):
//   rows end at 208 + 4*167 + 3*6 = 894; footnote top 921 -> gap 27; footnote ends 1012; effort top
//   1051 -> gap 39; effort ends 1205; more row top 1237 -> gap 32.
private const val NOTE_GAP_PX = 27f
private const val ACTION_GAP_PX = 39f
private const val ACTION_GAP2_PX = 32f

@Composable
private fun KeyFootnote(onOpenKeyNote: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(sheetDp(FOOTNOTE_HEIGHT_PX))
            .padding(horizontal = sheetDp(SIDE_PX + ROW_TEXT_INSET_PX))
            .testTag("model_menu_footnote_box"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Some models need your own key. ",
                color = SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 14.sp,
                lineHeight = 24.sp,
                modifier = Modifier.testTag("model_menu_footnote"),
            )
            Text(
                "Learn more",
                color = SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 14.sp,
                lineHeight = 24.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(onClick = onOpenKeyNote)
                    .testTag("model_learn_more"),
            )
        }
    }
}

/**
 * The one tick that is drawn over the row group: a 50 x 46 px light-blue check at the selected row's
 * position. When the selected model changes it slides from its old y to the new row's y over 130 ms.
 */
@Composable
private fun ModelFloatingTick(
    models: List<ModelOption>,
    selectedProvider: String,
    selectedModel: String,
) {
    val index = models.indexOfFirst { it.provider == selectedProvider && it.id == selectedModel }
    val rowTop = { i: Int -> i * (MODEL_ROW_PX + ROW_GAP_PX) }
    val tickY = remember {
        Animatable(if (index >= 0) rowTop(index) + (MODEL_ROW_PX - TICK_H_PX) / 2f else -1000f)
    }
    var lastIndex by remember { mutableStateOf(index) }
    LaunchedEffect(index) {
        if (index >= 0) {
            val target = rowTop(index) + (MODEL_ROW_PX - TICK_H_PX) / 2f
            if (lastIndex >= 0) {
                tickY.animateTo(target, tween(PICK_TICK_MS, easing = FastOutSlowInEasing))
            } else {
                tickY.snapTo(target)
            }
        }
        lastIndex = index
    }
    if (index >= 0) {
        val model = models[index]
        Box(
            Modifier
                .offset(x = sheetDp(1047f - 34f - TICK_W_PX - SIDE_PX), y = sheetDp(tickY.value))
                .size(width = sheetDp(TICK_W_PX), height = sheetDp(TICK_H_PX))
                .semantics { this[ModelBadgeTextKey] = "tick" }
                .testTag("model_menu_tick_${modelTagId(model.id)}"),
            contentAlignment = Alignment.Center,
        ) {
            ModelTickCanvas(TICK_W_PX, TICK_H_PX)
        }
    }
}

@Composable
private fun ModelTickCanvas(wPx: Float, hPx: Float) {
    androidx.compose.foundation.Canvas(Modifier.size(width = sheetDp(wPx), height = sheetDp(hPx))) {
        val w = size.width
        val h = size.height
        val stroke = h * 0.12f
        val path = Path().apply {
            moveTo(w * 0.06f, h * 0.54f)
            lineTo(w * 0.38f, h * 0.86f)
            lineTo(w * 0.94f, h * 0.14f)
        }
        drawPath(path, ModelSelectedBlue, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
                .padding(top = sheetDp(EFFORT_ROWS_TOP_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            NativePreferences.EFFORT_LEVELS.forEachIndexed { index, level ->
                val selected = level == effort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(sheetDp(ACTION_ROW_PX))
                        .clip(groupShape(index, NativePreferences.EFFORT_LEVELS.size))
                        .background(SheetCard)
                        .sheetRowTap(onClick = { onPick(level) })
                        .padding(start = sheetDp(ROW_TEXT_INSET_PX), end = sheetDp(ROW_TEXT_INSET_PX))
                        .testTag("model_menu_effort_$level"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        level.replaceFirstChar { it.uppercase() },
                        color = SheetBodyInk,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 17.sp,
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
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.testTag("model_effort_recommended"),
                            )
                        }
                    }
                    if (level == "max") {
                        Spacer(Modifier.width(sheetDp(20f)))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(EffortWarningFill)
                                .padding(horizontal = sheetDp(22f), vertical = sheetDp(8f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Uses more of your key",
                                color = EffortWarningInk,
                                fontFamily = InterTight,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.testTag("model_effort_warning"),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (selected) {
                        Box(Modifier.testTag("model_menu_effort_tick_$level")) {
                            ModelTickCanvas(TICK_W_PX, TICK_H_PX)
                        }
                    }
                }
                if (index != NativePreferences.EFFORT_LEVELS.lastIndex) {
                    Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
                }
            }
        }
        Text(
            "Higher effort means more thorough responses, but takes longer and uses your limits faster.",
            color = SheetMutedInk,
            fontFamily = InterTight,
            fontSize = 13.5.sp,
            lineHeight = 21.sp,
            modifier = Modifier
                .offset(x = sheetDp(SIDE_PX + ROW_TEXT_INSET_PX), y = sheetDp(EFFORT_NOTE_TOP_PX))
                .width(sheetDp(1080f - 2 * (SIDE_PX + ROW_TEXT_INSET_PX)))
                .testTag("model_effort_note"),
        )
    }
}

@Composable
private fun MoreModelsPage(
    models: List<ModelOption>,
    selectedProvider: String,
    selectedModel: String,
    sweepId: String,
    sweepToken: Int,
    onPickModel: (ModelOption) -> Unit,
) {
    Box(Modifier.fillMaxSize().testTag("model_menu_more_page")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = sheetDp(ROWS_TOP_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            models.forEachIndexed { index, model ->
                ModelRow(
                    model = model,
                    selected = model.provider == selectedProvider && model.id == selectedModel,
                    shape = groupShape(index, models.size),
                    sweep = if (sweepId == model.id) sweepToken else 0,
                    onClick = { onPickModel(model) },
                )
                if (index != models.lastIndex) Spacer(Modifier.height(sheetDp(ROW_GAP_PX)))
            }
        }
        // The same floating tick on the More models page, in the same padded rows area.
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = sheetDp(ROWS_TOP_PX), start = sheetDp(SIDE_PX), end = sheetDp(SIDE_PX)),
        ) {
            ModelFloatingTick(
                models = models,
                selectedProvider = selectedProvider,
                selectedModel = selectedModel,
            )
        }
    }
}

@Composable
private fun ModelRow(
    model: ModelOption,
    selected: Boolean,
    shape: RoundedCornerShape,
    sweep: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(sheetDp(MODEL_ROW_PX))
            .clip(shape)
            .background(SheetCard)
            .sheetRowTap(sweep = sweep, onClick = onClick)
            .padding(start = sheetDp(ROW_TEXT_INSET_PX), end = sheetDp(ROW_TEXT_INSET_PX))
            .testTag("model_menu_row_${modelTagId(model.id)}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(sheetDp(4f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    model.displayName,
                    color = if (selected) ModelSelectedBlue else SheetBodyInk,
                    fontFamily = InterTight,
                    fontWeight = FontWeight.Medium,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .semantics {
                            this[ModelTextSizeSpKey] = 17f
                            this[ModelTextColorKey] = if (selected) MODEL_SELECTED_BLUE_ARGB else SHEET_BODY_ARGB
                        }
                        .testTag("model_menu_name_${modelTagId(model.id)}"),
                )
                Spacer(Modifier.width(sheetDp(12f)))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ModelBadgeFill)
                        .padding(horizontal = sheetDp(14f), vertical = sheetDp(5f))
                        .semantics { this[ModelBadgeTextKey] = model.badge }
                        .testTag("model_menu_badge_${modelTagId(model.id)}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        model.badge,
                        color = ModelBadgeInk,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }
            Text(
                model.description,
                color = if (selected) ModelSelectedBlue else SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .semantics {
                        this[ModelTextSizeSpKey] = 14f
                        this[ModelTextColorKey] = if (selected) MODEL_SELECTED_BLUE_ARGB else 0xFF9A9A9AL
                    }
                    .testTag("model_menu_desc_${modelTagId(model.id)}"),
            )
        }
        Spacer(Modifier.width(sheetDp(TICK_W_PX)))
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
            .clip(RoundedCornerShape(sheetDp(GROUP_RADIUS_PX)))
            .background(SheetCard)
            .sheetRowTap(onClick = onClick)
            .padding(start = sheetDp(ROW_TEXT_INSET_PX), end = sheetDp(ROW_TEXT_INSET_PX))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = SheetBodyInk,
            fontFamily = InterTight,
            fontWeight = FontWeight.Medium,
            fontSize = 17.sp,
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

/** ROUND 16 ITEM A: "Learn more" opens this short explanation over the sheet (no second window). */
@Composable
private fun KeyNoteOverlay(onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .clickable(onClick = onClose)
            .testTag("model_key_note_scrim"),
    ) {
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = sheetDp(60f))
                .clip(RoundedCornerShape(sheetDp(44f)))
                .background(SheetCard)
                .clickable(enabled = false, onClick = {})
                .padding(sheetDp(44f))
                .testTag("model_key_note"),
            verticalArrangement = Arrangement.spacedBy(sheetDp(22f)),
        ) {
            Text(
                "Your own key",
                color = SheetTitleInk,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp,
            )
            Text(
                "Gratis 1 works on this phone with no key. The other models send your words to the " +
                    "company that makes them, so they need your own key for that company. Add it in " +
                    "Settings and it stays on this phone.",
                color = SheetMutedInk,
                fontFamily = InterTight,
                fontSize = 15.sp,
                lineHeight = 24.sp,
            )
            Box(
                Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(50))
                    .background(ModelBadgeFill)
                    .sheetRowTap(onClick = onClose)
                    .padding(horizontal = sheetDp(34f), vertical = sheetDp(16f))
                    .testTag("model_key_note_close"),
            ) {
                Text("Got it", color = ModelBadgeInk, fontFamily = InterTight, fontSize = 15.sp)
            }
        }
    }
}
