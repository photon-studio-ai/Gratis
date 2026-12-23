// Reference measurements: 1080 x 2400 px at 392 x 871 dp (2.7551 px/dp).
// Home header row: 362 x 18 dp; composer: 360 x 52 dp; drawer width: 359 dp.
// The system status/navigation insets are supplied by Android, not fixed dp values.
package com.gratis.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.GratisPalette
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import com.gratis.app.data.ChatMessageRecord
import com.gratis.app.data.ChatRecord
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.ProjectRepository
import com.gratis.app.data.ProjectRecord
import com.gratis.app.ui.theme.LocalGratisColors
import kotlinx.coroutines.launch

private const val CHAT = "chat"
private const val CHATS = "chats"
private const val PROJECTS = "projects"
private const val CODE = "code"
private const val ARTIFACTS = "artifacts"
private const val SETTINGS = "settings"
// Reference 28's Notifications page, reached from the Settings list. It is a sub-page of SETTINGS, so its
// back arrow returns there rather than to the chat.
private const val NOTIFICATIONS = "notifications"

// The screens that own the bottom tab bar. Reference 18 (Chats) and 22 (Projects) show it on the list
// screens; reference 01 (home) and 04 to 09 (an open chat) show no bar at all.
private val TAB_ROUTES = setOf(CHATS, PROJECTS, CODE, ARTIFACTS)

// C3. The header band's height, and the fade drawn along its bottom edge. The fade is inside the band,
// so the band still occupies the same 52 dp it always did.
private val HeaderHeightDp = 52.dp
private val HeaderFadeDp = 28.dp

// MATCHING THE TOP BAR (2026-12-17). The owner installed a build and said the top bar does not match
// Claude, so his two captures (1080x2400, 2.7551 px per dp, the same status bar in both) were measured on
// the SAME element: Claude's header circle/pill band spans y 121..241 px, centred on 181 px = 65.7 dp;
// ours spans 105..225 px, centred on 165 px = 59.9 dp. Our header is 16 px = 5.8 dp too high, and 6 dp is
// the applied value. Every screen body hangs off the one Column below, so this single top padding moves
// the header band, the v2 panel and the screens TOGETHER, by the same 6 dp, and nothing inside them
// drifts. HeaderHeightDp, the panel radius, the pill sizes and the pill insets are deliberately untouched:
// only where the whole shell starts changes, not how tall anything is.
private val HeaderTopShiftDp = 6.dp

// WHERE THE v2 PANEL STARTS. That is its own measurement, not this shift: the owner's captures show the
// panel only 4.0 dp under the header pills where Claude has 10.2 dp, so the panel (and every screen body,
// so none of them paints into the shell-coloured gap) starts at GratisShellSpec.PanelTopInsetDp = 58 dp,
// the 52 dp band plus that 6 dp gap. The arithmetic and both measurement notes live on the constant.


// Reference 21 (delete confirmation), every value measured on 2026-12-09 from
// study/screenshots/21-delete-confirm-dark.jpg at 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// The card is x 45..1034 px and y 971..1487 px; the red pill is x 551..969 and y 1303..1412 px.
private val ConfirmScrim = Color(0x87000000)           // 53 % black. Measured on a PAIR: the drawer reads
                                                       // #111111 undimmed (reference 17) and #080808 here,
                                                       // so alpha = 1 - 8/17 = 0.529. 0x87 = 135/255.
// The card fill is (32,32,30), which is EXACTLY the v2 composer surface - an existing named token - so it is
// reused rather than written as a second literal (rule 23). Same precedent as the chat menu panel.
private val ConfirmCardFill = GratisPalette.ComposerV2Dark
private val ConfirmCardInsetDp = 16.3.dp               // card inset 45 px each side
private val ConfirmCardRadiusDp = 8.dp                 // corner arc 22 px = 8.0 dp (the trace runs from
                                                       // a 22 px top offset at the edge to 0 at 22 px in)
private val ConfirmCardPadDp = 24.dp                   // body ink starts 66 px from the card's left edge
private val ConfirmBottomPadDp = 23.dp                 // 27 dp of visual gap, less the 4 dp of the touch
                                                       // box that hangs below the drawn pill (see below)
private val ConfirmTitleInk = Color(0xFFF0EFEB)        // (240,239,235)
private const val ConfirmTitleSize = 21f               // cap height 42 px = 15.2 dp
private const val ConfirmTitleLine = 28f               // line pitch 77 px = 27.9 dp
private val ConfirmBodyInk = Color(0xFFC1C2BC)         // (193,194,188) - dimmer than the title, as measured
private const val ConfirmBodySize = 15.5f              // cap height 31 px = 11.3 dp
private const val ConfirmBodyLine = 20f
private val ConfirmGapAfterTitleDp = 4.dp
private val ConfirmGapBeforeButtonsDp = 12.dp          // 16 dp of visual gap, less the same 4 dp
private val ConfirmButtonHeightDp = 39.9.dp            // the red pill is 419 x 110 px = 152.1 x 39.9 dp
private val ConfirmTouchDp = 48.dp                     // rule 54: the TAP area is 48 dp while the DRAWN
                                                       // pill stays the reference's 39.9 dp, so the picture
                                                       // matches and the target still clears 48 dp
private val ConfirmButtonGapDp = 8.dp                  // 24 px between the two pills
private val ConfirmOutlinedBorder = Color(0xFF3D3B3A)  // Cancel's border, ~2 px wide
private val ConfirmOutlinedInk = Color(0xFFF9F9F7)     // (249,249,247)
private val ConfirmDestructiveFill = Color(0xFFCF3B3B) // (207,59,59) - 29,660 px, the dominant red
private val ConfirmDestructiveInk = Color(0xFFFFFFFF)  // the Delete label is white on the red fill
private const val ConfirmLabelSize = 18f               // pill label cap height 36 px = 13.1 dp

// C2. Reference 18's search field height and its chat-row pitch.
private val ChatsSearchHeightDp = 39.9.dp
private val ChatRowPitchDp = 61.dp
private val SearchRadiusDp = 11.6.dp
// C3c. The gap reference 18 leaves between the search field's bottom edge and the first row.
private val FirstRowGapDp = 11.25.dp
private val SearchIconGapDp = 16.dp

// C2. One transition for a tab change, inside the owner's 250 to 300 ms window: a fade plus a small
// slide (a 40th of the width, about 10 dp on a 392 dp screen). The body and the header title both use
// this same spec, from the same frame.
internal const val TabFadeMs = 270
private const val TabSlideDivisor = 40

private fun tabTransitionSpec(): ContentTransform =
    (fadeIn(tween(TabFadeMs)) + slideInHorizontally(tween(TabFadeMs)) { it / TabSlideDivisor }) togetherWith
        (fadeOut(tween(TabFadeMs)) + slideOutHorizontally(tween(TabFadeMs)) { -it / TabSlideDivisor })

// One title per screen: the header is the only place a screen's name appears (C2 removed the large
// in-body "Projects", "Workspace" and "Artifacts" headings that repeated it).
private fun screenTitle(route: String, chatTitle: String): String = when (route) {
    CHAT -> chatTitle
    CHATS -> "Chats"
    PROJECTS -> "Projects"
    CODE -> "Code"
    ARTIFACTS -> "Artifacts"
    NOTIFICATIONS -> "Notifications"
    else -> "Settings"
}

@Composable
fun GratisApp(
    modifier: Modifier = Modifier,
    appearance: String = "system",
    onAppearanceChange: (String) -> Unit = {}
) {
    val context = LocalContext.current
    // The chat header's first right-hand pill copies the whole conversation. The clipboard manager is read
    // here, once, for the same reason the chat's own copy actions do it that way.
    val headerClipboard = LocalClipboardManager.current
    val repository = remember(context) { ChatRepository(context) }
    val projectRepository = remember(context) { ProjectRepository(context) }
    var revision by remember { mutableStateOf(0) }
    val chats = remember(revision) { repository.list() }
    var route by remember { mutableStateOf(CHAT) }
    var selectedChatId by remember { mutableStateOf<String?>(null) }
    var chatMenuExpanded by remember { mutableStateOf(false) }
    var confirmDeleteCurrentChat by remember { mutableStateOf(false) }
    // C2. The Chats list's filter is hoisted here because the funnel that switches it lives in the
    // header band (reference 18), not in the list body.
    var chatsPinnedOnly by remember { mutableStateOf(false) }
    // C5. Bumped ONLY when the owner opens an existing chat from a list, so a deleted chat cannot leave
    // its messages on screen; sending the first message of a new chat must NOT bump it, because that
    // would throw away the reply that is still arriving.
    var chatSession by remember { mutableStateOf(0) }
    // One-shot: a brand-new chat takes focus and opens the keyboard, as the owner's new-chat recording
    // shows. ChatScreen clears it through onComposerAutoFocused so returning to the chat later does not
    // steal focus again.
    var autoFocusComposer by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val recents = chats.take(8).map { RecentChat(it.id, it.title) }
    val selectedChatTitle = chats.firstOrNull { it.id == selectedChatId }?.title ?: "New chat"

    fun newChat() {
        selectedChatId = repository.create().id
        revision++
        route = CHAT
        autoFocusComposer = true
        scope.launch { drawerState.close() }
    }

    fun navigate(destination: String) {
        route = destination
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        modifier = Modifier.testTag("gratis_app_root"),
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerShape = RoundedCornerShape(0.dp),
                drawerContainerColor = LocalGratisColors.current.drawerSurface,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                DrawerScreen(
                    recents = recents,
                    openRecentIndex = recents.indexOfFirst { it.id == selectedChatId },
                    onRowClick = { name ->
                        navigate(when (name) {
                            "chats" -> CHATS
                            "projects" -> PROJECTS
                            "code" -> CODE
                            else -> ARTIFACTS
                        })
                    },
                    onRecentClick = { index ->
                        selectedChatId = recents.getOrNull(index)?.id
                        chatSession++
                        navigate(CHAT)
                    },
                    onAvatarClick = { navigate(SETTINGS) },
                    onNewChatClick = { newChat() }
                )
            }
        }
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            // C1. The IME inset is NOT carried here. safeDrawing includes the keyboard, and the composer
            // also padded itself with the keyboard, so one keyboard event used to move the composer
            // twice and land it about one keyboard too high. Each bottom inset now has exactly one
            // owner: the composer (ComposerBar.kt: the larger of keyboard and gesture bar) and the tab
            // bar (BottomNavigation.kt: the gesture bar). A keyboard is a MOVE now, not a resize. The
            // Settings screen, which has neither a composer nor a bar, takes the gesture bar itself.
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Top
            )
        ) { innerPadding ->
            // THE CHAT SHRINKS AND SLIDES AS THE DRAWER OPENS. The owner described this exactly, and the
            // reference video confirms it: as the drawer comes in, the whole page scales down slightly and
            // slides right, so it reads as one sheet moving aside rather than a panel appearing over an
            // unchanged screen.
            //
            // HOW THE PROGRESS IS READ: ModalNavigationDrawer anchors its drawer at -width in PIXELS when closed
            // and 0 when open, so the live offset is a PIXEL value, not dp - dividing it by a dp constant
            // would have been a unit bug that still compiled. The drawer's own width is converted to pixels
            // here with the current density and the closed offset is added back, which turns -width..0 into a
            // clean 0..1 at whatever speed the finger is dragging. That is the difference between following a
            // gesture and playing an animation at it.
            //
            // MEASURED from the reference video (1080x2400 px at 2.7551 px per dp, frames at 10 fps): at full
            // open the page is visibly narrower and sits right of where it started, and it eases rather than
            // snapping. The scale is applied with graphicsLayer, a DRAW-time transform, so layout does not
            // move by a pixel and every measured bounds test is unaffected.
            val drawerDensity = LocalDensity.current
            val drawerWidthPx = with(drawerDensity) { DrawerSpec.WidthDp.dp.toPx() }
            // NO SECOND ANIMATION HERE, and the reason is both correctness and feel:
            //  - DrawerState.currentOffset is NaN until the drawer has been laid out (it is the
            //    anchored-draggable offset, and before the anchors exist there is no value). Feeding that
            //    NaN into animateFloatAsState crashed CI with "AnimationVector cannot contain a NaN".
            //  - The drawer's offset is ALREADY animated by its own anchored-draggable spring as it opens
            //    and follows the finger exactly while dragging. Wrapping it in another 90 ms tween would
            //    make the page lag behind the drawer it is supposed to be attached to.
            // So the page's scale and shift are derived DIRECTLY from the offset, guarded for the
            // not-yet-laid-out (NaN) and zero-width cases.
            val rawFraction = if (drawerWidthPx > 0f) {
                (drawerState.currentOffset + drawerWidthPx) / drawerWidthPx
            } else {
                0f
            }
            val drawerFraction = if (rawFraction.isFinite()) rawFraction.coerceIn(0f, 1f) else 0f
            val pageScale = 1f - (GratisShellSpec.DrawerPageShrink * drawerFraction)
            val pageShift = GratisShellSpec.DrawerPageShiftDp * drawerFraction
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = pageScale
                        scaleY = pageScale
                        translationX = pageShift * density
                        // The shrink must hold still where it is, not creep up: the transform origin sits at
                        // the page's own centre, which is what makes the effect read as the page receding.
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                    }
                    .padding(innerPadding)
                    // The measured 5.8 dp the whole shell sits too high is applied HERE, after the
                    // window insets and before they are consumed, so it moves the header band, the v2
                    // panel and every screen body by the same 6 dp and nothing inside them drifts.
                    .padding(top = HeaderTopShiftDp)
                    .consumeWindowInsets(innerPadding)
            ) {
                // C3 and C2. One Box holds the whole screen area. The body is drawn first and fills it,
                // so the message list runs UNDER the header, and the header band is drawn on top of it
                // with its fade. The title animates with the same spec as the body, started in the same
                // frame, so a tab change can never move the header before the body.
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // THE TOP BAND IS ONE SOLID COLOUR. This fill is the status bar's own #0B0B0B
                    // continued down to the panel's top edge, so nothing can show through in between -
                    // the owner measured a lighter strip and a gradient there and neither is allowed.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(GratisShellSpec.PanelTopInsetDp.dp)
                            .background(GratisPalette.ShellDark)
                            .testTag("shell_band_fill")
                    )
                    // v2 PANEL. The new references have two background levels: a darker shell behind and
                    // one large #151515 panel in front, with a 27.6 dp top corner (circle fit, rmse
                    // 2.69 px). It is drawn with matchParentSize, which sizes a child to its parent
                    // WITHOUT the child affecting the parent's size, so not one measured position moves.
                    //
                    // OFFSET, measured properly this time. I got this wrong twice, so it is written
                    // out in full.
                    //
                    // The v2 reference pictures INCLUDE a status bar; our CI captures do not. Measured
                    // on the same element in both - the hamburger glyph, x 80..130 px - the reference
                    // has it at y 60.98-70.78 dp and ours at 18.51-33.39 dp: a real offset of
                    // **42.47 dp**, about one status bar.
                    //
                    // My first note said 39 dp (repeating another agent's figure for a different pair of
                    // captures). My second note "corrected" it to 1.45 dp, which was worse: that figure
                    // compared the reference's CLOCK to our HAMBURGER, two different elements. Both are
                    // wrong and both are recorded here rather than quietly deleted.
                    //
                    // Consequence for this panel, re-measured on the owner's own two captures
                    // (2026-12-17) rather than through that old 42.47 dp status-bar correction, which no
                    // longer describes this layout: in the picture Claude's pills end at 87.5 dp and its
                    // panel begins at 97.6 dp, a 10.2 dp gap, and ours began 4.0 dp under them. Our band
                    // now ends at 91.9 dp on the device, so the panel's top edge must sit 6 dp below it,
                    // which is exactly what PanelTopInsetDp = 58 dp (52 band + 6) gives: 97.9 dp. So the
                    // panel is no longer drawn flush with the band's bottom edge (the old 52 dp).
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            // The panel starts BELOW the header band, so the shell colour and the header
                            // pills show above it exactly as the reference has them: its pills sit at
                            // 43.9..87.5 dp and its panel starts 10.2 dp under their bottom edge, at
                            // 97.6 dp. matchParentSize keeps the layer's own size out of the parent's
                            // layout; the panel is drawn by THIS box with a top padding so the fill
                            // begins under the band.
                            .padding(top = GratisShellSpec.PanelTopInsetDp.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                // Tagged so the panel's measured top edge can be asserted, not
                                // assumed: it is the node that PAINTS the fill, so its top is the
                                // 97.6 dp line of the reference picture.
                                .testTag("shell_panel")
                                .background(
                                    GratisPalette.PanelDark,
                                    RoundedCornerShape(
                                        topStart = GratisShellSpec.PanelRadiusDp.dp,
                                        topEnd = GratisShellSpec.PanelRadiusDp.dp
                                    )
                                )
                        )
                    }
                    AnimatedContent(
                        targetState = route,
                        transitionSpec = { tabTransitionSpec() },
                        label = "screen"
                    ) { screen ->
                        if (screen == CHAT) {
                            // C5. A brand new ChatScreen per chat id, so deleting a chat and opening
                            // the next one reads the next chat's messages at once instead of showing
                            // the old ones for a frame.
                            key(chatSession) {
                                ChatScreen(
                                    initialChatId = selectedChatId,
                                    repository = repository,
                                    onChatCreated = { selectedChatId = it; revision++ },
                                    onChanged = { revision++ },
                                    autoFocusComposer = autoFocusComposer,
                                    onComposerAutoFocused = { autoFocusComposer = false },
                                    // E: the bottom dock's icons open the same screens the drawer rows do.
                                    onOpenDestination = { destination -> navigate(destination) }
                                )
                            }
                        } else {
                            // Every other screen starts on the panel's own top edge (PanelTopInsetDp), not on
                            // the band's bottom edge, so it can never paint over the 6 dp shell gap
                            // between the header band and the panel.
                            Box(modifier = Modifier.fillMaxSize().padding(top = GratisShellSpec.PanelTopInsetDp.dp)) {
                                when (screen) {
                                    CHATS -> ChatsListScreen(
                                        chats = chats,
                                        onOpen = { chat ->
                                            selectedChatId = chat.id
                                            chatSession++
                                            route = CHAT
                                        },
                                        onRename = { id, title -> repository.rename(id, title); revision++ },
                                        onPin = { id, pinned -> repository.setPinned(id, pinned); revision++ },
                                        onDelete = { id -> repository.delete(id); if (selectedChatId == id) selectedChatId = null; revision++ },
                                        projects = projectRepository.list(),
                                        onAssignProject = { id, projectId -> repository.assignProject(id, projectId); revision++ },
                                        pinnedOnly = chatsPinnedOnly,
                                        onTogglePinned = { chatsPinnedOnly = !chatsPinnedOnly }
                                    )
                                    PROJECTS -> ProjectsScreen(onNewChat = { projectId ->
                                        val chat = repository.create()
                                        repository.assignProject(chat.id, projectId)
                                        selectedChatId = chat.id
                                        chatSession++
                                        revision++
                                        route = CHAT
                                        autoFocusComposer = true
                                    })
                                    CODE -> WorkspaceScreen()
                                    ARTIFACTS -> ArtifactsScreen()
                                    SETTINGS -> Box(modifier = Modifier.navigationBarsPadding()) {
                                        SettingsScreen(
                                            appearance = appearance,
                                            onAppearanceChange = onAppearanceChange,
                                            onOpenNotifications = { navigate(NOTIFICATIONS) }
                                        )
                                    }
                                    NOTIFICATIONS -> Box(modifier = Modifier.navigationBarsPadding()) {
                                        // The screen saves the preference itself (NativePreferences), and
                                        // RepliesNotifier.onReplyFinished is the delivery side the chat
                                        // calls when a reply finishes off-screen. So this hook has nothing
                                        // else to do yet, and an empty lambda is honest about that - better
                                        // than inventing a second code path that would fight the first.
                                        NotificationsScreen(onRepliesChanged = { })
                                    }
                                    else -> HomeScreen(modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }

                    // B1. The header is one 52 dp band: the menu button flush to the left edge, the
                    // action buttons flush to the right edge, the title centred on the SCREEN centre.
                    // Reference 05 measures the hamburger ink at x 14.88..32.67 dp, the pencil at
                    // 311.06..328.84 dp and the three dots at 366.59..369.13 dp, with the title ink
                    // 140.83..250.81 dp - centre 195.82 dp, the middle of a 392 dp screen (196.0).
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HeaderHeightDp)
                            .testTag("header_band")
                    ) {
                        // ROUND 2 ITEM 4 (owner, 2026-12-23): THE CHAT HEADER IS ITS OWN COMPOSABLE.
                        // Every other route keeps the old header (below) untouched. The chat route now
                        // has: the left circle (hamburger) in every state; one joined pill whose two
                        // halves are search+ghost in an empty/sending chat and new-chat+dots once the
                        // reply has started - the same size and place for both, 122 px halves with a
                        // 6 px gap; and the short topic title, which fades in left to right AFTER the
                        // pill swap. The old file button (copy conversation) is gone from the bar and
                        // lives in the three-dot menu instead. The phase is derived from the chat's own
                        // messages: EMPTY (none), SENDING (its last message is the blank assistant
                        // placeholder that send() creates), MESSAGE (a reply has started or exists).
                        val selectedMessages = remember(revision, selectedChatId) {
                            selectedChatId?.let { repository.get(it)?.messages }.orEmpty()
                        }
                        if (route == CHAT) {
                            ChatHeader(
                                title = selectedChatTitle,
                                phase = chatHeaderPhase(selectedMessages),
                                onOpenMenu = { scope.launch { drawerState.open() } },
                                onNewChat = { newChat() },
                                onCopyConversation = {
                                    val chat = selectedChatId?.let { repository.get(it) }
                                    val transcript = chat?.messages.orEmpty().joinToString("\n\n") { m ->
                                        val who = if (m.role == "user") "You" else "Gratis"
                                        "$who: ${m.text}"
                                    }
                                    if (transcript.isNotBlank()) {
                                        headerClipboard.setText(AnnotatedString(transcript))
                                    }
                                },
                                onDeleteChat = { confirmDeleteCurrentChat = true },
                            )
                        } else {
                        when (route) {
                            // The Notifications sub-page wears the same back pill as Settings, but it
                            // returns to SETTINGS, which is the page it was opened from.
                            NOTIFICATIONS -> HeaderPill(modifier = Modifier.align(Alignment.CenterStart).padding(start = GratisShellSpec.HeaderPillInsetDp.dp)) {
                                IconButton(
                                    onClick = { navigate(SETTINGS) },
                                    modifier = Modifier
                                        .semantics { contentDescription = "Back" }
                                        .testTag("notifications_back")
                                ) {
                                    Icon(painterResource(com.gratis.app.R.drawable.ic_back), contentDescription = "Back")
                                }
                            }
                            SETTINGS -> HeaderPill(modifier = Modifier.align(Alignment.CenterStart).padding(start = GratisShellSpec.HeaderPillInsetDp.dp)) {
                                IconButton(
                                    onClick = { navigate(CHAT) },
                                    modifier = Modifier
                                        .semantics { contentDescription = "Back" }
                                        .testTag("settings_back")
                                ) {
                                    Icon(painterResource(com.gratis.app.R.drawable.ic_back), contentDescription = "Back")
                                }
                            }
                            // Reference 18 gives the Chats list a back arrow where the other screens
                            // have the drawer button, so it goes back to the screen it came from.
                            CHATS -> HeaderPill(modifier = Modifier.align(Alignment.CenterStart).padding(start = GratisShellSpec.HeaderPillInsetDp.dp)) {
                                IconButton(
                                    onClick = { navigate(CHAT) },
                                    modifier = Modifier
                                        .semantics { contentDescription = "Back" }
                                        .testTag("chats_back")
                                ) {
                                    Icon(painterResource(com.gratis.app.R.drawable.ic_back), contentDescription = "Back")
                                }
                            }
                            else -> HeaderPill(modifier = Modifier.align(Alignment.CenterStart).padding(start = GratisShellSpec.HeaderPillInsetDp.dp)) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier
                                        .semantics { contentDescription = "Open menu" }
                                        .testTag("menu_button")
                                ) {
                                    Icon(
                                        // Claude's menu is a TWO-line mark; ours was the stock three lines.
                                        painterResource(com.gratis.app.R.drawable.ic_menu_two),
                                        contentDescription = "Open menu",
                                        modifier = Modifier.testTag("header_menu_icon")
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.align(Alignment.CenterEnd).padding(end = GratisShellSpec.HeaderPillInsetDp.dp)) {
                            // NO explicit spacing between the pills: each one's IconButton carries a 48 dp
                            // minimum touch target around the 43.9 dp pill, so the drawn pill backgrounds
                            // already sit about 4 dp apart. Adding a gap ON TOP of that pushed the group
                            // about 8 dp too far left; measured, not guessed - the reference group is
                            // 237.4..374.9 dp and the 48 dp boxes land it at 234..374 dp.
                            when {
                                // References 18 and 22 put a funnel at the right of a list header. The
                                // only filter the Chats list has is pinned only, so the funnel is it.
                                route == CHATS -> HeaderPill {
                                    IconButton(
                                        onClick = { chatsPinnedOnly = !chatsPinnedOnly },
                                        modifier = Modifier.testTag("chats_filter")
                                    ) {
                                        Icon(
                                            painterResource(com.gratis.app.R.drawable.ic_filter),
                                            contentDescription = "Filter chats",
                                            tint = if (chatsPinnedOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                        }
                        // align(Center) is what puts the title on the icon line: without it a Box child
                        // is placed at the parent's TopStart, which is why the ink measured y
                        // 5.44..17.42 dp while the pencil measured 16.70..34.48 dp (reference 05
                        // centres both on 65.5 dp).
                        // v2-03-chat and the owner's own Claude recording both put the CHAT header's title LEFT-aligned right
                        // after the hamburger, ink starting at x 73.3 dp - not centred. List and settings
                        // screens keep their centred title, because that is what their own pictures show.
                        val chatHeaderTitle = false // non-chat routes only; ChatHeader owns the chat title
                        Box(
                            modifier = Modifier
                                .align(if (chatHeaderTitle) Alignment.CenterStart else Alignment.Center)
                                .fillMaxWidth()
                                .padding(
                                    start = if (chatHeaderTitle) GratisShellSpec.ChatTitleStartDp.dp else 56.dp,
                                    end = if (chatHeaderTitle) GratisShellSpec.ChatTitleEndPadDp.dp else 56.dp
                                ),
                            contentAlignment = if (chatHeaderTitle) Alignment.CenterStart else Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = screenTitle(route, selectedChatTitle),
                                transitionSpec = { tabTransitionSpec() },
                                label = "title"
                            ) { shownTitle ->
                                Text(
                                    text = shownTitle,
                                    style = if (route == CHATS) {
                                        com.gratis.app.ui.theme.HeaderTitleLarge
                                    } else {
                                        com.gratis.app.ui.theme.HeaderTitle
                                    },
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("screen_title")
                                )
                            }
                        }
                        }
                    }
                }
                // v2. THERE IS NO BOTTOM TAB BAR ANY MORE. None of the five v2 references
                // (study/screenshots-v2/) has one: they reach Chats, Projects, Code and Artifacts
                // through the drawer, which already navigates to exactly those routes. Removing it is
                // also the only change in this file that the v2 pictures require; the two background
                // levels are painted by the theme for now, because a restructure here moved the
                // header and every body down and broke five geometry checks at once.
            }
        }
    }

    // R21. THE DELETE CONFIRMATION, rebuilt to reference 21 (measured 2026-12-09).
    //
    // It is NOT an AlertDialog any more, and that is the whole point. AlertDialog puts the card in its own
    // window, so the dialog could only be photographed by compositing every root window - which is why this
    // reference sat at 4 matched elements for days. It also made the DIM unmeasurable from inside the app.
    // Drawing it in-page over a scrim fixes both: the scrim is real pixels in the app's own window, and the
    // capture now contains the dialog. It also keeps the two test tags working, because they are on our own
    // composables rather than on a library's buttons.
    //
    // The dim is 53 % black, measured on a PAIR across two references rather than one: the drawer reads
    // #111111 in reference 17 (drawer open, no dialog) and #080808 here, so alpha = 1 - 8/17 = 0.529.
    // Our own capture showed the chat at FULL brightness, which is the single biggest difference.
    if (confirmDeleteCurrentChat) {
        // The chat's OWN title, from the id that is being deleted - never a copied one (rule 50).
        val confirmTitle = chats.firstOrNull { it.id == selectedChatId }?.title?.takeIf { it.isNotBlank() }
        // AlertDialog answered the system Back press by dismissing; an in-page overlay has to ask for that
        // itself, or cancelling by Back would silently stop working.
        BackHandler {
            DebugLog.add("BACK pressed")
            confirmDeleteCurrentChat = false
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ConfirmScrim)
                // Taps on the dim dismiss, like AlertDialog's dismissOnClickOutside. No tag: it is the
                // backdrop, not a control, and a tagged no-op would be a drawn-but-dead control. It has
                // NO press scale of its own - the whole screen shrinking would read as a glitch - so it
                // is a plain clickable rather than the shared tap modifier.
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { confirmDeleteCurrentChat = false },
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = ConfirmCardInsetDp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ConfirmCardRadiusDp))
                    .background(ConfirmCardFill)
                    // Swallow taps so a press on the card itself does not reach the dismissing backdrop.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(
                        start = ConfirmCardPadDp,
                        end = ConfirmCardPadDp,
                        top = ConfirmCardPadDp,
                        bottom = ConfirmBottomPadDp
                    )
            ) {
                Text(
                    // "Delete "Python calculator program"?" in the reference: the SAME shape, with our own
                    // chat's title in the quotation marks. Our data has no title yet, so it falls back to a
                    // plain question rather than printing a pair of empty quotes.
                    text = if (confirmTitle != null) "Delete \u201C$confirmTitle\u201D?" else "Delete this chat?",
                    color = ConfirmTitleInk,
                    fontSize = ConfirmTitleSize.sp,
                    lineHeight = ConfirmTitleLine.sp,
                    fontFamily = InterTight,
                    // Long titles ellipsize instead of overflowing (rule 54).
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(ConfirmGapAfterTitleDp))
                Text(
                    // One short line, as the reference has: "This can't be undone."
                    text = "This can't be undone.",
                    color = ConfirmBodyInk,
                    fontSize = ConfirmBodySize.sp,
                    lineHeight = ConfirmBodyLine.sp,
                    fontFamily = InterTight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(ConfirmGapBeforeButtonsDp))
                // Equal-width pills, side by side, each carrying half the row (the reference's red pill is
                // 152.1 dp in a 311.3 dp content width, so the two share it evenly with an 8 dp gap).
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(ConfirmButtonGapDp)
                ) {
                    ConfirmPillButton(
                        label = "Cancel",
                        outlined = true,
                        onClick = { confirmDeleteCurrentChat = false },
                        // The tag stays a LITERAL at the call site (not a parameter the helper passes on),
                        // because scripts/tag-audit.py can only see literal tags in main code and would
                        // otherwise report this one as never declared.
                        modifier = Modifier.weight(1f).testTag("cancel_delete_current_chat")
                    )
                    ConfirmPillButton(
                        label = "Delete",
                        outlined = false,
                        // The delete really deletes: the same three statements the AlertDialog ran.
                        onClick = {
                            selectedChatId?.let { repository.delete(it) }
                            selectedChatId = null
                            confirmDeleteCurrentChat = false
                            revision++
                        },
                        modifier = Modifier.weight(1f).testTag("confirm_delete_current_chat")
                    )
                }
            }
        }
    }
}

// R21. One pill of the delete confirmation. Cancel is OUTLINED (a #3D3B3A border, transparent fill, light
// label); Delete is FILLED red (#CF3B3B) with a white label. Both are 39.9 dp TALL as drawn - the measured
// pill height - inside a 48 dp touch box, so the picture matches the reference and the target still clears
// rule 54's 48 dp. That extra height is split above and below, so the drawn pill stays centred on the
// finger and the measured gaps in the card are reduced by 4 dp to keep the VISUAL spacing correct.
@Composable
private fun ConfirmPillButton(
    label: String,
    outlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(ConfirmButtonHeightDp / 2)
    Box(
        modifier = modifier
            .height(ConfirmTouchDp)
            // Rule 51/56: the SAME press feel as every other tap in Gratis, from the project's one
            // shared motion helper, so this button does not invent a second motion language. The
            // helper also honours the system reduce-motion setting.
            .gratisTap(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ConfirmButtonHeightDp)
                .clip(shape)
                .then(
                    if (outlined) {
                        Modifier.border(1.5.dp, ConfirmOutlinedBorder, shape)
                    } else {
                        Modifier.background(ConfirmDestructiveFill)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (outlined) ConfirmOutlinedInk else ConfirmDestructiveInk,
                fontSize = ConfirmLabelSize.sp,
                fontFamily = InterTight
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsListScreen(
    chats: List<ChatRecord>,
    onOpen: (ChatRecord) -> Unit,
    onRename: (String, String) -> Unit,
    onPin: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    projects: List<ProjectRecord>,
    onAssignProject: (String, String?) -> Unit,
    pinnedOnly: Boolean,
    onTogglePinned: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ChatRecord?>(null) }
    var deleting by remember { mutableStateOf<ChatRecord?>(null) }
    var assigning by remember { mutableStateOf<ChatRecord?>(null) }
    val visible = chats.filter {
        (!pinnedOnly || it.pinned) && it.title.contains(query, ignoreCase = true)
    }

    // C2. Reference 18-chats-list-search-dark.jpg, measured: a rounded search field 38.1 dp tall and
    // 12 dp in from each edge, a 1 px #3A3A38 border over a #1A1A18 fill, a magnifier, and the single
    // word "Search"; then one row per chat on a 61 dp pitch - the chat glyph at 26.13 dp, the title at
    // 48.27 dp in the bright ink and, under it, when the chat was last used in #93928E. The reference
    // has no "Your chats" heading, no "New chat" link and no "Show pinned only" link in the body, so
    // none of the three is here any more: the funnel in the header is the pinned filter.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("chats_list_screen")
    ) {
        // Measured on 18-chats-list-search-dark.jpg: 368 x 39.9 dp at 11.98 dp from each edge, a 3 px
        // (1.09 dp) #484848 border over the #1A1A18 fill, and a fitted corner radius of 11.6 dp.
        val searchShape = RoundedCornerShape(SearchRadiusDp)
        Row(
            modifier = Modifier
                // MEASURED, and the same coordinate-space trap as the Projects field. Reference 18 puts
                // this field's outer box at y 109.6 dp IN THE PICTURE, and the picture includes a status
                // bar. Our body starts below the status bar AND the 52 dp header band - at 94.5 dp - so
                // the padding INSIDE the body must be 109.6 - 94.5 = 15.1 dp. This field had none, so it
                // sat at 94.4 dp, about 15 dp above where the reference has it.
                .padding(start = 12.dp, end = 12.dp, top = 15.1.dp)
                .fillMaxWidth()
                .height(ChatsSearchHeightDp)
                .clip(searchShape)
                .background(GratisPalette.ChatsSearchFill)
                .border(1.09.dp, GratisPalette.ChatsSearchBorder, searchShape)
                .padding(start = 14.88.dp, end = 14.dp)
                .testTag("chats_search_box"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(com.gratis.app.R.drawable.ic_search),
                contentDescription = null,
                tint = GratisPalette.ChatsSearchInk,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(SearchIconGapDp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f).testTag("chats_search"),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                "Search",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = GratisPalette.ChatsSearchInk,
                                modifier = Modifier.testTag("chats_search_placeholder")
                            )
                        }
                        field()
                    }
                }
            )
        }
        // C3c. Reference 18 puts the first row's title ink 25.77 dp under the field's bottom edge.
        Spacer(modifier = Modifier.height(FirstRowGapDp))
        if (visible.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (chats.isEmpty()) "No chats yet" else "No matching chats", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (chats.isEmpty()) "Start a new chat and it will appear here." else "Try a different search or filter.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                visible.forEach { chat ->
                    var expanded by remember(chat.id) { mutableStateOf(false) }
                    // C3a and C3b. Reference 18 has NO right-hand column, so the three-dot menu is gone
                    // and rename/delete/pin/assign moved to a long press on the row. Its icon ink starts
                    // at 26.13 dp and its title ink at 48.86 dp; the drawable's own 0.7 dp margin is why
                    // the boxes sit at 25.4 dp and 48.1 dp.
                    Row(
                        modifier = Modifier
                            .padding(start = 25.4.dp, end = 12.dp)
                            .fillMaxWidth()
                            .height(ChatRowPitchDp)
                            // Rule 51: animated like every other tap; was indication = null.
                            .gratisCombinedTap(
                                onClick = { onOpen(chat) },
                                onLongClick = { expanded = true }
                            )
                            .testTag("chat_row_${chat.id}"),
                        // MEASURED on 18-chats-list-search-dark.jpg: the row's icon ink is 12.3 dp and
                        // spans y 174.9-186.9, i.e. it sits ON THE TITLE LINE only. CentreVertically
                        // centred it across BOTH lines, so its ink bridged the 6.2 dp gap between the
                        // title and the time and the whole row read as one 37 dp band. Our text column
                        // was already right (two lines, 6.9 dp apart); only the icon merged them.
                        // Top alignment puts the icon on the title line, as the reference has it.
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            painterResource(com.gratis.app.R.drawable.ic_chat),
                            contentDescription = null,
                            tint = GratisPalette.ChatRowNoteInk,
                            modifier = Modifier.padding(top = 4.dp).size(12.3.dp).testTag("chat_row_icon_${chat.id}")
                        )
                        Spacer(modifier = Modifier.width(9.7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                chat.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 21.sp),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("chat_row_title_${chat.id}")
                            )
                            // MEASURED on reference 18: the title's ink ends at y 191.6 dp and the time's
                            // ink begins at 198.2 dp, a 6.6 dp ink gap. With the two Texts stacked and no
                            // gap at all their ink merged into ONE 34.8 dp band, so the row read as a
                            // single block - and a scorer that pairs line to line saw half the elements
                            // this row has. Row spacing of 2 dp plus the two line boxes separates the ink
                            // to the reference's gap.
                            Text(
                                relativeChatTime(chat.updatedAt),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 19.sp),
                                color = GratisPalette.ChatRowNoteInk,
                                modifier = Modifier
                                    .padding(top = ChatRowSpec.TitleTimeGapDp.dp)
                                    .testTag("chat_row_time_${chat.id}")
                            )
                        }
                        if (chat.pinned) Text("Pinned", style = MaterialTheme.typography.labelSmall)
                        Box {
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Rename") },
                                    modifier = Modifier.testTag("chat_rename_${chat.id}"),
                                    onClick = { expanded = false; editing = chat }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to project") },
                                    modifier = Modifier.testTag("chat_assign_project_${chat.id}"),
                                    onClick = { expanded = false; assigning = chat }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (chat.pinned) "Unpin" else "Pin") },
                                    modifier = Modifier.testTag("chat_pin_${chat.id}"),
                                    onClick = { expanded = false; onPin(chat.id, !chat.pinned) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    modifier = Modifier.testTag("chat_delete_${chat.id}"),
                                    onClick = { expanded = false; deleting = chat }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { chat ->
        var title by remember(chat.id) { mutableStateOf(chat.title) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Rename chat") },
            text = {
                OutlinedTextField(value = title, onValueChange = { title = it }, modifier = Modifier.testTag("chat_rename_field"), singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) onRename(chat.id, title)
                    editing = null
                }, modifier = Modifier.testTag("chat_rename_save")) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }, modifier = Modifier.testTag("chat_rename_cancel")) { Text("Cancel") } }
        )
    }
    assigning?.let { chat ->
        AlertDialog(
            onDismissRequest = { assigning = null },
            title = { Text("Add to project") },
            text = {
                Column {
                    if (projects.isEmpty()) Text("Create a project first.")
                    projects.forEach { project ->
                        TextButton(onClick = {
                            onAssignProject(chat.id, project.id)
                            assigning = null
                        }, modifier = Modifier.testTag("chat_assign_${project.id}")) { Text(project.name) }
                    }
                    if (chat.projectId != null) {
                        TextButton(onClick = {
                            onAssignProject(chat.id, null)
                            assigning = null
                        }, modifier = Modifier.testTag("chat_remove_project")) { Text("Remove from project") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assigning = null }, modifier = Modifier.testTag("chat_assign_close")) { Text("Close") } }
        )
    }

    deleting?.let { chat ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete chat?") },
            text = { Text("This permanently deletes \"${chat.title}\" from this device.") },
            confirmButton = {
                TextButton(onClick = { onDelete(chat.id); deleting = null }, modifier = Modifier.testTag("chat_confirm_delete_${chat.id}")) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }, modifier = Modifier.testTag("chat_cancel_delete")) { Text("Cancel") } }
        )
    }
}

private fun relativeChatTime(timestamp: Long): String {
    val elapsed = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = elapsed / 60_000L
    return when {
        minutes < 1 -> "just now"
        minutes == 1L -> "1 minute ago"
        minutes < 60 -> "$minutes minutes ago"
        minutes < 120 -> "1 hour ago"
        minutes < 24 * 60 -> "${minutes / 60} hours ago"
        minutes < 48 * 60 -> "yesterday"
        else -> "${minutes / (24 * 60)} days ago"
    }
}

@Composable
private fun EmptySectionScreen(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp)
            .testTag("section_$title"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/** ROUND 2 ITEM 4: WHICH HEADER A CHAT SHOWS, decided from the chat's own messages. */
internal enum class ChatHeaderPhase { EMPTY, SENDING, MESSAGE }

/**
 * EMPTY: no messages at all - the new chat's empty bar: left circle + joined search/ghost pill, no title.
 * SENDING: the user's message is sent and the reply has NOT started. send() adds the blank assistant
 *          placeholder, so the last message is that blank assistant one: the bar is still search+ghost,
 *          with the ghost at 40 % and not tappable.
 * MESSAGE: the reply has started (its first words landed) or an earlier conversation is on screen - the
 *          joined new-chat + three-dot pill, and the short topic title fading in left to right.
 */
internal fun chatHeaderPhase(messages: List<ChatMessageRecord>): ChatHeaderPhase {
    if (messages.isEmpty()) return ChatHeaderPhase.EMPTY
    val last = messages.last()
    return if (last.role == "assistant" && last.text.isBlank()) ChatHeaderPhase.SENDING
    else ChatHeaderPhase.MESSAGE
}

/** ITEM 4 timing: search+ghost fade out, then new-chat+dots fade and grow in - about 150 ms each. */
internal const val CHAT_HEADER_FADE_MS = 150
internal const val CHAT_HEADER_GROW_FROM = 0.85f
/** ITEM 4: on send the ghost dims to 40 %. */
internal const val CHAT_GHOST_SENDING_ALPHA = 0.4f
/** ITEM 4: the title appears AFTER the pill swap, then fades in left to right. */
internal const val CHAT_TITLE_REVEAL_DELAY_MS = 300
internal const val CHAT_TITLE_REVEAL_MS = 200

/**
 * ITEM 4: THE TITLE'S LEFT-TO-RIGHT FADE. [progress] 0 = invisible, 0.5 = the left part is in while
 * the right part has not arrived, 1 = whole. Implemented with the platform's own drawing primitives
 * only, so it cannot depend on colour resolution or blend modes:
 *   - the ink is the header white at alpha = progress (the title brightens as it comes in);
 *   - the text is clipped to a reveal edge that travels from left to right slightly ahead of the
 *     brightness (right = width * progress * 1.25), so each word is uncovered in turn from the left.
 * At progress 0 nothing is drawn at all; at progress 1 the clip is skipped and the text is the full
 * opaque header white. The node stays an ordinary Text: its semantics, its measured layout and
 * `GetTextLayoutResult` (used by the header tests) all work as before.
 */
@Composable
internal fun TitleFadeInLeftToRight(text: String, progress: Float, modifier: Modifier = Modifier) {
    val p = progress.coerceIn(0f, 1f)
    Text(
        text = text,
        color = ChatTopBarInk.copy(alpha = p),
        style = com.gratis.app.ui.theme.HeaderTitle,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier
            .drawWithContent {
                if (p >= 1f) {
                    drawContent()
                } else if (p > 0f) {
                    val reveal = size.width * (p * 1.25f).coerceAtMost(1f)
                    // clipRect's lambda is a plain DrawScope, so the content draw is called through the
                    // outer ContentDrawScope receiver explicitly (an implicit drawContent() there does
                    // not compile: CI 51340398186).
                    val content = this
                    clipRect(left = 0f, top = 0f, right = reveal, bottom = size.height) {
                        content.drawContent()
                    }
                }
            }
            .testTag("screen_title"),
    )
}

/**
 * ROUND 2 ITEM 4 (owner, 2026-12-23): THE CHAT HEADER, in every state.
 *
 * Only the chat route uses this composable; the other screens keep the old header untouched. The left
 * circle (the two-line hamburger) is the same in every state and still opens the drawer. On the right
 * ONE joined pill - the owner's U3 shape: two 122 px halves, a 6 px gap, 60 px outer / 22 px inner
 * corners, ending 16 dp from the right edge:
 *   EMPTY / SENDING -> search half + ghost half (the ghost dims to 40 % while sending);
 *   MESSAGE         -> new-chat half + three-dot half, the SAME size and place, fading+growing in about
 *                      150 ms after search+ghost have faded out (150 ms).
 * The three-dot menu carries "Copy conversation" (moved out of the bar - the file button is gone) and
 * "Delete chat". The title (a short topic) is composed once the reply has started and fades in left to
 * right 300 ms later, over 200 ms.
 */
@Composable
internal fun ChatHeader(
    title: String,
    phase: ChatHeaderPhase,
    onOpenMenu: () -> Unit,
    onNewChat: () -> Unit,
    onCopyConversation: () -> Unit,
    onDeleteChat: () -> Unit,
) {
    val circleDp = composerDpFromPx(GratisShellSpec.TopBarCirclePx).dp
    val halfDp = composerDpFromPx(GratisShellSpec.TopBarPillHalvesPx).dp
    val gapDp = composerDpFromPx(GratisShellSpec.TopBarPillGapPx).dp
    val outerDp = composerDpFromPx(GratisShellSpec.TopBarPillOuterRadiusPx).dp
    val innerDp = composerDpFromPx(GratisShellSpec.TopBarPillInnerRadiusPx).dp
    val glyphDp = composerDpFromPx(GratisShellSpec.TopBarGlyphPx).dp
    val leftShape = RoundedCornerShape(
        topStart = outerDp, bottomStart = outerDp, topEnd = innerDp, bottomEnd = innerDp,
    )
    val rightShape = RoundedCornerShape(
        topStart = innerDp, bottomStart = innerDp, topEnd = outerDp, bottomEnd = outerDp,
    )
    val messageMode = phase == ChatHeaderPhase.MESSAGE
    var chatMenuExpanded by remember { mutableStateOf(false) }
    val ghostAlpha by animateFloatAsState(
        targetValue = if (phase == ChatHeaderPhase.SENDING) CHAT_GHOST_SENDING_ALPHA else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "ghost dim",
    )
    val titleReveal = remember { Animatable(0f) }
    LaunchedEffect(phase, title) {
        if (phase == ChatHeaderPhase.MESSAGE) {
            titleReveal.snapTo(0f)
            titleReveal.animateTo(
                1f,
                tween(durationMillis = CHAT_TITLE_REVEAL_MS, delayMillis = CHAT_TITLE_REVEAL_DELAY_MS),
            )
        } else {
            titleReveal.snapTo(0f)
        }
    }
    Box(modifier = Modifier.fillMaxSize().testTag("chat_top_bar")) {
        // ---- the LEFT CIRCLE: the hamburger, the same in every state -----------------------------
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = GratisShellSpec.HeaderPillInsetDp.dp)
                .size(circleDp)
                .clip(CircleShape)
                .background(ChatTopBarFill)
                .clickable(onClick = onOpenMenu)
                .semantics { contentDescription = "Open menu" }
                .testTag("menu_button"),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().testTag("chat_top_circle"))
            // The two lines of the mark, drawn in the owner's 49 x 28 px ink box (36..85 and 30 px wide
            // at y 47..51 / 71..75 inside the 119 px circle). The node's own bounds are that ink box, so
            // a test measures the ink's left edge at 44 + 36 = 80 px = 29.1 dp, as the old bar did.
            Canvas(
                Modifier
                    .size(width = composerDpFromPx(49f).dp, height = composerDpFromPx(28f).dp)
                    .testTag("header_menu_icon")
            ) {
                val s = size.width / 49f
                val ink = ChatTopBarInk
                val thin = 4f * s
                drawRoundRect(ink, Offset(0f, 0f), Size(49f * s, thin), CornerRadius(thin / 2f))
                drawRoundRect(ink, Offset(0f, 24f * s), Size(30f * s, thin), CornerRadius(thin / 2f))
            }
        }
        // ---- the RIGHT JOINED PILL: search+ghost, or new-chat+dots, at the same size and place -----
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = GratisShellSpec.HeaderPillInsetDp.dp)
                .testTag("chat_top_pill"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = messageMode,
                // AnimatedContent's `togetherWith` is EnterTransition (the INCOMING pill) on the left
                // and ExitTransition (the outgoing one) on the right - the opposite order of
                // AnimatedVisibility. The incoming new-chat+dots fades and grows in AFTER the outgoing
                // search+ghost has faded for 150 ms (on the animation clock, so the test can drive it).
                transitionSpec = {
                    (fadeIn(
                        tween(
                            durationMillis = CHAT_HEADER_FADE_MS,
                            delayMillis = CHAT_HEADER_FADE_MS,
                        )
                    ) + scaleIn(
                        tween(
                            durationMillis = CHAT_HEADER_FADE_MS,
                            delayMillis = CHAT_HEADER_FADE_MS,
                        ),
                        initialScale = CHAT_HEADER_GROW_FROM,
                    )) togetherWith (fadeOut(tween(durationMillis = CHAT_HEADER_FADE_MS)) +
                        scaleOut(tween(durationMillis = CHAT_HEADER_FADE_MS), targetScale = 0.92f))
                },
                label = "chat header pill",
            ) { message ->
                if (!message) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(halfDp, circleDp)
                                .background(ChatTopBarFill, leftShape)
                                .testTag("chat_top_search"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(glyphDp).testTag("chat_top_search_glyph")) {
                                // D (2026-12-23): drawn by us, in the owner's 50 px box, with a 5 px
                                // rounded white stroke: a circle and a handle.
                                val s = size.width / GratisShellSpec.TopBarGlyphPx
                                val stroke = GratisShellSpec.TopBarGlyphStrokePx * s
                                val c = Offset(19f * s, 19f * s)
                                val r = 15.5f * s
                                drawCircle(
                                    ChatTopBarInk,
                                    radius = r,
                                    center = c,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                                )
                                drawLine(
                                    ChatTopBarInk,
                                    start = Offset(c.x + r * 0.7071f, c.y + r * 0.7071f),
                                    end = Offset(46.5f * s, 46.5f * s),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        Spacer(Modifier.width(gapDp))
                        Box(
                            modifier = Modifier
                                .size(halfDp, circleDp)
                                .background(ChatTopBarFill, rightShape)
                                .testTag("chat_top_ghost"),
                            contentAlignment = Alignment.Center,
                        ) {
                            // ITEM 4: on send the GHOST GLYPH dims to 40 % (the pill behind it stays
                            // #2E2E2E, as the owner's reference shows); the ghost has no click action in
                            // this app, so it also cannot be tapped while sending.
                            Canvas(
                                Modifier
                                    .size(glyphDp)
                                    .graphicsLayer { alpha = ghostAlpha }
                                    .testTag("chat_top_ghost_glyph")
                            ) {
                                // D (2026-12-23): our own ghost in the owner's 50 px box: a 5 px rounded
                                // white stroke, a domed head, two small eyes, and a WAVY bottom.
                                val s = size.width / GratisShellSpec.TopBarGlyphPx
                                val stroke = GratisShellSpec.TopBarGlyphStrokePx * s
                                val w = 40f * s
                                val h = 34f * s
                                val left = (size.width - w) / 2f
                                val top = 3f * s
                                val bottom = top + h
                                val path = Path().apply {
                                    moveTo(left, bottom)
                                    lineTo(left, top + h * 0.42f)
                                    cubicTo(left, top + h * 0.14f, left + w * 0.22f, top, left + w * 0.5f, top)
                                    cubicTo(left + w * 0.78f, top, left + w, top + h * 0.14f, left + w, top + h * 0.42f)
                                    lineTo(left + w, bottom)
                                    quadraticBezierTo(left + w * 0.875f, bottom + 16f * s, left + w * 0.75f, bottom)
                                    quadraticBezierTo(left + w * 0.625f, bottom + 16f * s, left + w * 0.5f, bottom)
                                    quadraticBezierTo(left + w * 0.375f, bottom + 16f * s, left + w * 0.25f, bottom)
                                    quadraticBezierTo(left + w * 0.125f, bottom + 16f * s, left, bottom)
                                    close()
                                }
                                drawPath(
                                    path,
                                    ChatTopBarInk,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                                drawCircle(ChatTopBarInk, radius = 2.5f * s, center = Offset(left + w * 0.32f, top + h * 0.38f))
                                drawCircle(ChatTopBarInk, radius = 2.5f * s, center = Offset(left + w * 0.68f, top + h * 0.38f))
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(halfDp, circleDp)
                                .background(ChatTopBarFill, leftShape)
                                .testTag("chat_top_new_chat"),
                            contentAlignment = Alignment.Center,
                        ) {
                            IconButton(onClick = onNewChat, modifier = Modifier.testTag("header_new_chat")) {
                                Icon(
                                    painterResource(com.gratis.app.R.drawable.ic_edit_thin),
                                    contentDescription = "New chat",
                                    tint = Color(0xFFECECEC),
                                    modifier = Modifier.size(22.dp).testTag("header_edit_icon"),
                                )
                            }
                        }
                        Spacer(Modifier.width(gapDp))
                        Box(
                            modifier = Modifier
                                .size(halfDp, circleDp)
                                .background(ChatTopBarFill, rightShape)
                                .testTag("chat_top_menu"),
                            contentAlignment = Alignment.Center,
                        ) {
                            IconButton(
                                onClick = { chatMenuExpanded = true },
                                modifier = Modifier.testTag("header_chat_menu"),
                            ) {
                                Icon(
                                    painterResource(com.gratis.app.R.drawable.ic_more_vertical_thin),
                                    contentDescription = "Chat menu",
                                    tint = Color(0xFFECECEC),
                                    modifier = Modifier.size(22.dp).testTag("header_more_icon"),
                                )
                            }
                            // ITEM 4: the file button is GONE from the bar; its action - copy the whole
                            // conversation - has moved in here, above Delete chat.
                            Box {
                                DropdownMenu(
                                    expanded = chatMenuExpanded,
                                    onDismissRequest = { chatMenuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Copy conversation") },
                                        modifier = Modifier.testTag("header_copy_chat"),
                                        onClick = {
                                            chatMenuExpanded = false
                                            onCopyConversation()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete chat") },
                                        modifier = Modifier.testTag("header_delete_chat"),
                                        onClick = {
                                            chatMenuExpanded = false
                                            onDeleteChat()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // ---- the TITLE: only when the reply has started; fades in left to right after the pill -------
        if (messageMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .padding(
                        start = GratisShellSpec.ChatTitleStartDp.dp,
                        end = GratisShellSpec.ChatTitleEndPadDp.dp,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                TitleFadeInLeftToRight(text = title, progress = titleReveal.value)
            }
        }
    }
}

/** U2/U3 colours: the owner's #2E2E2E fill and a white line ink. */
private val ChatTopBarFill = Color(0xFF2E2E2E)
private val ChatTopBarInk = Color(0xFFF4F3EE)

/**
 * One v2 header pill: a plain circle, 43.6 dp across, filled #2F2F2F, holding a single icon.
 *
 * MEASURED on all five v2 references (study/screenshots-v2). The left pill sits at x 16.3 and the
 * right-hand pills end at x 375.3, each 43.6-44.6 dp wide and 43.9 dp tall, and the corner fits a
 * radius of 21.69 dp (rmse 0.33 px over 44 rows) against half the height's 21.96 dp - so they are true
 * circles, not rounded squares.
 *
 * The wrapper keeps whatever was inside it clickable and test-tagged, so no existing header test has to
 * change: it only paints the surface behind the icon.
 */
@Composable
private fun HeaderPill(
    modifier: Modifier = Modifier,
    // The LEFT pill (hamburger) is a TRUE CIRCLE: measured row widths on the owner's Claude recording grow
    // as a circle (16 px at the top row, 60 px 8 px down, 120 px at the middle). The THREE RIGHT-HAND pills
    // are ROUNDED SQUARES instead: the same measurement gives 53 px at the top row and 123 px at the middle,
    // which is a corner radius of about 12.7 dp, not half the height. They used CircleShape before, so the
    // right pills read as bullets rather than Claude's squarer buttons.
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
    content: @Composable () -> Unit
) {
    // The circle is drawn with wrapContentSize + a fixed-size BACKGROUND, and the content keeps its own
    // layout. An earlier version put `.size(pill)` on the Box itself, which forced a Material
    // IconButton's 48 dp touch target into a 43.6 dp square and pushed the hamburger's ink from 12.0 dp
    // to 26.0 dp - a real regression that ChatBatchBTest caught.
    Box(
        modifier = modifier.wrapContentSize(align = Alignment.Center),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(GratisShellSpec.HeaderPillDp.dp)
                .background(LocalGratisColors.current.headerPill, shape)
        )
        content()
    }
}
