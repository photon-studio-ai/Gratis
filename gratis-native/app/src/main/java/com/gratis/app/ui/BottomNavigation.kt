// Reference canvas: 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// The tab bar appears on reference 18 (Chats list); its individual geometry has
// not yet been recorded in study/measure, so no additional reference dimensions
// are claimed here. System navigation inset is applied from WindowInsets.
package com.gratis.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gratis.app.ui.theme.GratisPalette

// Monochrome, Claude-reference-inspired capsule navigation.
// The selected state is a neutral grey pill; the brand accent is intentionally not used here.
@Composable
internal fun BottomNavigation(selected: String, onSelect: (String) -> Unit) {
    val dark = MaterialTheme.colorScheme.background == GratisPalette.PageDark
    val container = if (dark) GratisPalette.SurfaceDark else GratisPalette.CardLight
    val outline = if (dark) ColorTokens.NavOutlineDark else ColorTokens.NavOutlineLight
    val selectedFill = if (dark) GratisPalette.DrawerActiveDark else GratisPalette.ActiveLight
    val activeInk = if (dark) GratisPalette.TextDark else GratisPalette.TextLight
    val inactiveInk = if (dark) androidx.compose.ui.graphics.Color(0xFFE0E0E0) else GratisPalette.QuietLight
    val items = listOf(
        Triple("chat", "Chat", com.gratis.app.R.drawable.ic_chat),
        Triple("projects", "Projects", com.gratis.app.R.drawable.ic_projects),
        Triple("code", "Code", com.gratis.app.R.drawable.ic_code),
        Triple("artifacts", "Artifacts", com.gratis.app.R.drawable.ic_artifacts)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .height(62.dp)
            .clip(CircleShape)
            .background(container, CircleShape)
            .border(1.dp, outline, CircleShape)
            .testTag("bottom_navigation"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (destination, label, iconRes) ->
            val active = selected == destination || (destination == "chat" && selected == "chats")
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 3.dp, vertical = 3.dp)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .then(if (active) Modifier.background(selectedFill) else Modifier)
                    .gratisTap { onSelect(destination) }   // rule 51: was indication = null, so a tab press showed nothing
                    .semantics { contentDescription = "$label tab"; this.selected = active }
                    .testTag("tab_$destination"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (active) activeInk else inactiveInk
                )
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) activeInk else inactiveInk
                )
            }
        }
    }
}

private object ColorTokens {
    val NavOutlineDark = androidx.compose.ui.graphics.Color(0xFF484848)
    val NavOutlineLight = androidx.compose.ui.graphics.Color(0xFFD5D5D5)
}

// THE BAR'S HIDE AND SHOW MOTION (owner's order, 2026-12-19): while a reply streams the conversation takes
// the full height, so the bar slides out of the bottom; when the stream ends it slides back in.
//
// THE SPEC IS NOT NEW. 220 ms and MotionTokens.tabPillEasing are the project's own tab-bar spec
// (Motion.kt), the same clock the bar's active pill already moves on, so this does not invent a second
// motion language (rule 56) and stays inside the owner's 120-220 ms band.
//
// BOTH THE HEIGHT AND THE SLIDE ANIMATE, ON ONE CLOCK. The bar is a layout child of the shell, so the
// screen above it has to get the height back as the bar leaves; animating only the slide would hold the
// layout at full height for 220 ms and then drop it in one frame - the jump the owner forbade. So
// shrinkVertically rides with slideOutVertically (and expandVertically with slideInVertically on the way
// back): the bar slides down while its space closes by the same amount at the same speed, which means the
// chat area grows smoothly and nothing is shortened twice.
private const val BottomBarSlideMs = MotionTokens.tabPillMs

@Composable
internal fun AnimatedBottomNavigation(
    visible: Boolean,
    selected: String,
    onSelect: (String) -> Unit
) {
    // REDUCE MOTION, read exactly the way GratisMotion.kt reads it for every tap: Android publishes the
    // system animator scale, and 0 means the person asked for no animation. The bar still leaves (that is
    // information, not decoration); it just gets there in one frame instead of 220 ms.
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val durationMs = if (reduceMotion) 0 else BottomBarSlideMs
    val slide = tween<IntOffset>(durationMillis = durationMs, easing = MotionTokens.tabPillEasing)
    val fade = tween<Float>(durationMillis = durationMs, easing = MotionTokens.tabPillEasing)
    val size = tween<IntSize>(durationMillis = durationMs, easing = MotionTokens.tabPillEasing)
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(slide) { it } + fadeIn(fade) + expandVertically(size),
        exit = slideOutVertically(slide) { it } + fadeOut(fade) + shrinkVertically(size),
        label = "bottom navigation"
    ) {
        BottomNavigation(selected = selected, onSelect = onSelect)
    }
}
