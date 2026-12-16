// Measured from reference 17 at 1080 x 2400 px (2.7551 px/dp):
// drawer width 359 dp; nav row pitch 56.1 dp; recent row pitch 42.8 dp;
// icon 20 dp; avatar 44 dp; new-chat pill 126 x 44 dp.
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.LocalGratisColors
import com.gratis.app.ui.theme.SourceSerif
import com.gratis.app.ui.theme.TypeSizes

// The four rows, in the reference's order.
val DrawerRows = listOf(
    "chats" to "Chats",
    "projects" to "Projects",
    "code" to "Code",
    "artifacts" to "Artifacts"
)

// One recent chat, as the drawer shows it: a title and nothing else.
data class RecentChat(val id: String, val title: String)

// The drawer, measured from study/screenshots/17-sidebar-open-dark.jpg and identical in structure to the web
// app's rebuilt drawer: serif wordmark, four plain rows, a divider, the "Recents" label, one-line rows, then
// the clay avatar and the inverted "+ New chat" pill.
//
// The callbacks are parameters so the UI tests can click a real node and assert what happened.
@Composable
fun DrawerScreen(
    recents: List<RecentChat>,
    openRecentIndex: Int,
    onRowClick: (String) -> Unit,
    onRecentClick: (Int) -> Unit,
    onAvatarClick: () -> Unit,
    onNewChatClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extra = LocalGratisColors.current
    Column(
        modifier = modifier
            .width(DrawerSpec.WidthDp.dp)
            .fillMaxHeight()
            .background(extra.drawerSurface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("drawer")
    ) {
        Text(
            text = "Gratis",
            color = MaterialTheme.colorScheme.onBackground,
            fontFamily = SourceSerif,
            fontWeight = FontWeight.Normal,
            fontSize = TypeSizes.Wordmark.sp,
            modifier = Modifier
                .padding(start = DrawerSpec.WordmarkLeftDp.dp, top = DrawerSpec.WordmarkTopDp.dp)
                .testTag("drawer_wordmark")
        )

        // The four rows: no highlight, no bold, muted ink.
        Column(modifier = Modifier.padding(top = DrawerSpec.NavTopDp.dp)) {
            DrawerRows.forEach { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(DrawerSpec.NavPitchDp.dp)
                        .clickable { onRowClick(row.first) }
                        .padding(start = DrawerSpec.NavIconLeftDp.dp)
                        .testTag("drawer_row_${row.first}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val iconRes = when (row.first) {
                        "chats" -> com.gratis.app.R.drawable.ic_chat
                        "projects" -> com.gratis.app.R.drawable.ic_projects
                        "code" -> com.gratis.app.R.drawable.ic_code
                        else -> com.gratis.app.R.drawable.ic_artifacts
                    }
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = "${row.second} section",
                        tint = extra.note,
                        modifier = Modifier.size(DrawerSpec.NavIconDp.dp)
                    )
                    Spacer(modifier = Modifier.width(10.5.dp))
                    Text(
                        text = row.second,
                        color = extra.note,
                        style = MaterialTheme.typography.labelLarge,
                        fontSize = TypeSizes.NavLabel.sp,
                        fontWeight = FontWeight.Normal,
                        modifier = Modifier.padding(start = 0.dp)
                    )
                }
            }
        }

        // The divider, then the section label in sentence case.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DrawerSpec.DividerInsetDp.dp, vertical = 8.dp)
                .height(1.dp)
                .background(extra.drawerDivider)
                .testTag("drawer_divider")
        )
        Text(
            text = "Recents",
            color = extra.quiet,
            style = MaterialTheme.typography.labelSmall,
            fontSize = TypeSizes.SectionLabel.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier
                .padding(start = 25.dp, top = DrawerSpec.SectionLabelTopDp.dp, bottom = 8.dp)
                .testTag("drawer_section_label")
        )

        // C5. The recents scroll inside whatever height is left, so a long list can never push the
        // avatar and the "+ New chat" pill off the drawer and under the gesture bar. The drawer column
        // itself carries navigationBarsPadding(), which is what keeps the bottom block clear of it.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .testTag("drawer_recents")
        ) {
            recents.forEachIndexed { index, chat ->
                val highlighted = index == openRecentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DrawerSpec.HighlightInsetDp.dp)
                        // heightIn, not height. The title is TypeSizes.RecentTitle = 16.3 sp with a
                        // labelMedium lineHeight of 16.3 * 1.4 = 22.82 sp, which is 22.82 dp at the
                        // default font scale and leaves 19.98 dp of slack inside this 42.8 dp row.
                        // A FIXED height would clip that ink once the system font scale passed
                        // 42.8 / 22.82 = 1.8755 (at font scale 2.0 the line box is 45.64 dp). The
                        // clip() below is rounded, so the truncated halves would be visibly cut.
                        // A minimum keeps the reference's 42.8 dp pill at every normal font scale
                        // (a 22.82 dp line cannot exceed the 42.8 dp minimum) and lets the row grow
                        // instead of clipping when the reader asks for bigger text.
                        .heightIn(min = DrawerSpec.RowPitchDp.dp)
                        .clip(RoundedCornerShape(DrawerSpec.HighlightRadiusDp.dp))
                        .background(if (highlighted) extra.drawerActive else Color.Transparent)
                        .clickable { onRecentClick(index) }
                        .padding(start = (DrawerSpec.RowIconLeftDp - DrawerSpec.HighlightInsetDp).dp)
                        .testTag("drawer_recent_$index"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(com.gratis.app.R.drawable.ic_chat),
                        contentDescription = "Chat",
                        tint = extra.note,
                        modifier = Modifier.size(DrawerSpec.RowIconDp.dp)
                    )
                    Spacer(modifier = Modifier.width((DrawerSpec.RowTextLeftDp - DrawerSpec.RowIconLeftDp - DrawerSpec.RowIconDp).dp))
                    Text(
                        text = chat.title,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = TypeSizes.RecentTitle.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // The bottom row: the clay avatar, then the inverted pill.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = DrawerSpec.AvatarLeftDp.dp, end = (DrawerSpec.WidthDp - DrawerSpec.PillRightEdgeDp).dp, bottom = DrawerSpec.BottomRowBottomDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(DrawerSpec.AvatarDp.dp)
                    .clip(CircleShape)
                    .background(GratisPalette.Accent)
                    .clickable { onAvatarClick() }
                    .semantics { contentDescription = "Settings" }
                    .testTag("drawer_avatar"),
                contentAlignment = Alignment.Center
            ) {
                Text("G", color = GratisPalette.IconOnAccent)
            }
            Surface(
                color = extra.pillFill,
                shape = RoundedCornerShape(percent = 50),
                modifier = Modifier
                    .width(DrawerSpec.PillWidthDp.dp)
                    .height(DrawerSpec.PillHeightDp.dp)
                    .clickable { onNewChatClick() }
                    .testTag("drawer_new_chat")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("+ New chat", color = extra.pillInk)
                }
            }
        }
    }
}
