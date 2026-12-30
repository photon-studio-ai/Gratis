// Reference canvas: 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// Composer reference 01: 360 x 52 dp; typing reference 03: 360 x 98.5 dp;
// text grows to six lines (144 dp max), with the controls in the bottom row.
package com.gratis.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.gratis.app.ui.theme.UserBubbleText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.gratis.app.ui.theme.GreetingItalic
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.gratis.app.data.ChatMessageRecord
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.NativeSlashCommands
import com.gratis.app.data.AgentPermissions
import com.gratis.app.data.AgentRun
import com.gratis.app.data.NativeAgentLoop
import com.gratis.app.data.WorkspaceStore
import com.gratis.app.data.WorkspaceToolExecutor
import com.gratis.app.data.WorkspaceToolCatalog
import com.gratis.app.data.ProviderCatalog
import com.gratis.app.data.ProviderClient
import com.gratis.app.data.ProviderMessage
import com.gratis.app.data.ProjectRepository
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.SecureKeyStore
import com.gratis.app.data.OfflineStream
import com.gratis.app.data.PhotoDownscaler
import java.io.File
import java.util.UUID
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.LocalImagePreviewHost
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.SourceSerif
import androidx.compose.runtime.DisposableEffect

// C3. The header band is 52 dp, and the list's own 12 dp arrangement gap makes the 64 dp the first
// bubble has always started at, so nothing batch B measured moves.
private val ListTopPadDp = 52.dp

// System picker filters, built by concatenation so the static checker's block-comment glob detector does
// not mistake the MIME wildcards for a nested comment opener.
private const val ANY_FILE_MIME = "*" + "/" + "*"

// The owner's phone keyboard height (px), used only when the greeting needs an "open" reference before
// the keyboard has ever opened (an attachment can make the box taller while the keyboard is down).
private const val GREETING_KEYBOARD_REFERENCE_PX = 832

/**
 * ROUND 5 ITEM 3: WHICH MODELS REALLY RECEIVE THE ATTACHED BYTES.
 *
 *   - Images: the FIRST image only, base64, and only for Gemini (Gratis 2 Fast / 2 Deep) and OpenRouter
 *     (Gratis 3 Chat / 3 Flash): those are the two request builders that put an image part in the body.
 *     NVIDIA (Gratis 4 Lean / 4 Pro) uses the same OpenAI-style body but the two models in this app are
 *     text-only, so the image is NOT sent to them. Gratis 1 is the offline demo: fixed text, no input.
 *   - Videos: no request path here carries video bytes -> no model receives a video.
 *   - Files: no request path here carries file bytes -> no model receives a file.
 * Anything not delivered is named in a system note in the chat, so the app never pretends the model saw it.
 */
internal fun modelImageCapable(providerId: String): Boolean =
    providerId == "gemini" || providerId == "openrouter"

/**
 * ROUND 12 ITEM 1 (owner, 2026-12-27): "Only send bytes if the model really accepts video." No request
 * builder in Gratis carries a video part: Gemini's inline data path here is images only, and the
 * OpenAI-style bodies have no video part either (the NVIDIA models are text-only). So this is false for
 * every provider, and the app NEVER reads a video's bytes to send them. When a provider really accepts
 * video, this one function is where its id is added and the send path reads the referenced URI as a
 * stream. The chat note already tells the truth for every model.
 */
internal fun modelVideoCapable(providerId: String): Boolean = false

/** The sentence added to the chat note when Android refused to keep a picked video's access. */
internal const val VIDEO_ACCESS_REFUSED_SENTENCE =
    "Android did not keep access to this video, so it may not play after the app is closed."

/** The chat note for attachments the selected model will not receive; empty when everything is sent. */
internal fun modelDeliveryNote(providerId: String, modelId: String, images: Int, videos: Int, files: Int): String {
    if (images <= 0 && videos <= 0 && files <= 0) return ""
    val name = ProviderCatalog.displayName(providerId, modelId)
    val sentences = buildList {
        if (images > 0) {
            when {
                !modelImageCapable(providerId) ->
                    add("$name cannot read images, so the image was not sent.")
                images > 1 -> {
                    val rest = images - 1
                    add(
                        if (rest == 1) "Only the first image is sent to $name; the other image stays in the chat but is not sent."
                        else "Only the first image is sent to $name; the other $rest images stay in the chat but are not sent."
                    )
                }
            }
        }
        if (videos > 0) add("$name cannot read video, so the video was not sent.")
        if (files > 0) add("$name cannot read files, so the file was not sent.")
    }
    if (sentences.isEmpty()) return ""
    return "Note from Gratis: " + sentences.joinToString(" ")
}

/**
 * ROUND 10 ITEM 4: the duration + first frame of a picked/recorded video, read off the main thread.
 * `videoInfoOverride` on ChatScreen lets the JVM tests state it (Robolectric has no video decoder); in the
 * app MediaMetadataRetriever reads it.
 */
data class PickedVideoInfo(val durationMs: Long?, val frame: android.graphics.Bitmap?)

private val VIDEO_EXTENSIONS = setOf("mp4", "m4v", "mov", "webm", "mkv", "3gp", "3g2", "avi")
private val VIDEO_MIME_BY_EXT = mapOf(
    "mp4" to "video/mp4", "m4v" to "video/mp4", "mov" to "video/quicktime", "webm" to "video/webm",
    "mkv" to "video/x-matroska", "3gp" to "video/3gpp", "3g2" to "video/3gpp2", "avi" to "video/x-msvideo",
)
private val IMAGE_MIME_BY_EXT = mapOf(
    "png" to "image/png", "webp" to "image/webp", "jpg" to "image/jpeg", "jpeg" to "image/jpeg",
)
private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")

/** ROUND 9 ITEM 3: the one snapshot the chat list's bottom-follow reads (layout, max scroll, content). */
private data class ChatListSnapshot(
    val laidOut: Boolean,
    val max: Int,
    val messageCount: Int,
    val lastLength: Int,
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    initialChatId: String?,
    repository: ChatRepository,
    onChatCreated: (String) -> Unit,
    onChanged: () -> Unit,
    // A brand-new chat takes focus and opens the keyboard, as the owner's new-chat recording shows.
    // One-shot flags, cleared through onComposerAutoFocused so re-entering the chat does not steal focus.
    autoFocusComposer: Boolean = false,
    onComposerAutoFocused: () -> Unit = {},
    // E (2026-12-23): the bottom dock's four icons open what the same side-menu (drawer) rows open.
    onOpenDestination: (String) -> Unit = {},
    // ROUND 3 (owner, 2026-12-23): THE KEYBOARD SEAM. The app reads the keyboard's live inset from
    // WindowInsets.ime (the SAME value the box's imePadding reads). A JVM test has no real keyboard,
    // so a test may STATE the inset (and the inset the animation is heading to); null - the default
    // everywhere in the app - means the live keyboard decides. Nothing else changes: the box, the
    // page gap and the greeting all read this one value.
    imeOverridePx: Int? = null,
    imeTargetOverridePx: Int? = null,
    // ROUND 4 (owner, 2026-12-24): TEST SEAMS for the attachment row, the same kind as imeOverridePx.
    // initialAttachments lets a JVM test open the screen with 0, 1 or 2 items already present (they are
    // "settled": no add fly). attachmentStateOverride hands the whole list to a test so it can add or
    // remove items at a chosen frame and read the real box / greeting / animation; null everywhere in
    // the app means ChatScreen owns the list itself.
    initialAttachments: List<ComposerAttachment> = emptyList(),
    attachmentStateOverride: MutableState<List<ComposerAttachment>>? = null,
    // ROUND 10 ITEM 4: test seam for a picked/recorded video's duration + first frame. Null in the app
    // means the real MediaMetadataRetriever; the JVM tests state the metadata (Robolectric has no decoder).
    // ROUND 11 ITEM 2: the seam is called twice per video (duration phase, frame phase); it is a pure lookup.
    videoInfoOverride: ((Uri) -> PickedVideoInfo?)? = null,
    // ROUND 21 ITEM 1 (owner, 2026-12-30): test seam for the keyboard hide requested when a preview is
    // tapped. Null in the app means the real platform hide; a JVM test can count the request without a
    // real IME (Robolectric has none).
    previewKeyboardHideOverride: (() -> Unit)? = null,
) {
        // G1: the greeting block is moved ONLY by translationY, computed from the card's current top
        // edge every time it is reported - it has no animator and no timer of its own.
        var contentTopPx by remember { mutableStateOf(0f) }
        // The keyboard's FULL height (the largest inset seen / the animation's target), so the greeting
        // knows the open end of the box's travel while the keyboard is still on its way up or down.
        var keyboardFullImePx by remember { mutableStateOf(0) }
        val g1Density = androidx.compose.ui.platform.LocalDensity.current
        // ROUND 3 (owner, 2026-12-23): THE GREETING READS THE BOX'S OWN LIVE PROGRESS - no animator,
        // no delay, no target state, no LaunchedEffect for the keyboard. The composer reports its own
        // open morph (0 closed .. 1 open) and its live top from the layout pass; the greeting's draw
        // phase reads them in the SAME frame together with the live keyboard inset, and computes the
        // logo's y from the box's own top-edge progress (see composerBoxTopProgress). The old
        // cardPosition Animatable and the 17/51/71/86/93/96/98/100 + CLOSE_Q greeting clocks are gone.
        var cardProgress by remember { mutableStateOf(0f) }
        var textLines by remember { mutableStateOf(1) }
        // ITEM 2: whether the box holds text. A closed box with text keeps its full height, so the greeting
        // steps 66 px per extra line instead of 33 px while it is down.
        var composerHasText by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // The ACTIVITY's real lifecycle, so "is the owner looking at this screen" is answered by Android
    // instead of assumed. A finished reply posts a notification only when this is NOT resumed.
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val keyStore = remember(context) { SecureKeyStore(context) }
    val provider = remember(context) { ProviderClient(keyStore) }
    val attachmentStore = remember(context) { ChatAttachmentStore(context) }
    val agent = remember(context, provider) { NativeAgentLoop(provider, WorkspaceToolExecutor(WorkspaceStore(context), AgentPermissions(NativePreferences(context)))) }
    val preferences = remember(context) { NativePreferences(context) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // Item 5 (owner, 2026-12-23): SENDING closes the keyboard. Clearing the text field's focus is what
    // hides the IME (the field's input session ends), so the box rests on its small size while the reply
    // streams and the keyboard can never sit under the "Sending..." box.
    val focusManager = LocalFocusManager.current
    val softwareKeyboard = LocalSoftwareKeyboardController.current
    // ROUND 21 ITEM 1 (owner, 2026-12-30): THE PREVIEW WAITS FOR THE KEYBOARD. Cause: openPreview set
    // the sheet at once and only cleared focus, so the in-window sheet slid UNDER a keyboard that was
    // still animating down, and keyboard pixels covered the preview. FIX: the keyboard is hidden FIRST
    // (focus cleared + keyboard.hide in the same tap), the preview is held in `pendingPreview` until
    // the live IME inset and its animation target are both 0, and only then is the sheet composed - it
    // is the last child of the activity window, so nothing (keyboard included) can paint over it.
    var pendingPreview by remember { mutableStateOf<PreviewAttachment?>(null) }
    // E (2026-12-23): the live insets in px that the page's bottom gap and the dock's slide are read
    // from, every frame - the resting box and the dock are positioned by these, not by a boolean.
    val liveImeNowPx = imeOverridePx ?: WindowInsets.ime.getBottom(g1Density)
    val liveImeTargetNowPx = imeTargetOverridePx ?: WindowInsets.imeAnimationTarget.getBottom(g1Density)
    val imeNowPx = liveImeNowPx
    val imeTargetNowPx = liveImeTargetNowPx
    val navNowPx = WindowInsets.navigationBars.getBottom(g1Density)
    val projectRepository = remember(context) { ProjectRepository(context) }
    val voice = remember(context) { VoiceController(context) }
    DisposableEffect(voice) { onDispose { voice.release() } }
    var chatId by remember { mutableStateOf(initialChatId) }
    var messages by remember {
        mutableStateOf(initialChatId?.let { repository.get(it)?.messages }.orEmpty())
    }
    var draft by remember { mutableStateOf("") }
    // ROUND 4: the pending attachments, the one lift value that makes the box taller, and the last
    // remove event (the strip animates its ghost from it). All of it lives here so the greeting and the
    // box read the same lift in the same frame.
    val attachmentState = attachmentStateOverride ?: remember { mutableStateOf(initialAttachments) }
    val attachments = attachmentState.value
    val attachmentLift = remember {
        Animatable(if (attachmentState.value.isNotEmpty()) AttachmentMotion.EXTRA_HEIGHT_PX else 0f)
    }
    var attachmentRemoval by remember { mutableStateOf<AttachmentRemovalEvent?>(null) }
    var attachmentRemovalToken by remember { mutableStateOf(0L) }
    // ROUND 5 ITEM 1: after a picker returns, the field takes focus and the keyboard opens. Bumping this
    // token is the one request; the composer's default token 0 makes no focus/keyboard call at all.
    var focusRequestToken by remember { mutableStateOf(0) }
    // ROUND 5 ITEM 4: the attachment currently being previewed (null = none). Opening a preview closes
    // the keyboard; closing it changes nothing else (the box, the files and the typed text stay).
    var previewItem by remember { mutableStateOf<PreviewAttachment?>(null) }
    // ROUND 8: the image preview is hosted at the top of the activity window (MainActivity) so it covers
    // the tab bar, composer, header and system bars. If a test renders ChatScreen alone, use a local host.
    val externalImagePreviewHost = LocalImagePreviewHost.current
    val localImagePreviewHost = remember { ImagePreviewHostState() }
    val imagePreviewHost = externalImagePreviewHost ?: localImagePreviewHost
    var attachmentPreviousIds by remember { mutableStateOf(attachmentState.value.map { it.id }) }
    val attachmentScope = rememberCoroutineScope()
    var streaming by remember { mutableStateOf(false) }
    // Item 3 (owner, 2026-12-23): THE BOTTOM BAR IS ONLY FOR THE EMPTY NEW CHAT. The moment a chat holds
    // any message (the user's own message included - so while sending and after the reply) the bar is
    // gone, and the page's own bottom gap falls back to the old resting 46 px so the small box sits at
    // 2157..2310 like the reference.
    val showDock = messages.isEmpty() && !streaming
    LaunchedEffect(streaming) {
        if (streaming) focusManager.clearFocus(force = true)
    }
    var request by remember { mutableStateOf<AgentRun?>(null) }
    var approvalMessage by remember { mutableStateOf("") }
    var approvalAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    // ROUND 12 ITEM 2 (owner, 2026-12-27): TWO ERRORS, NOT ONE.
    //   `error`       - a provider/key failure from the send path. ONLY this one shows the
    //                   "Add or check a provider key in Settings." line and the Try again button.
    //   `fileError`   - a file/pick problem (its own line, naming the file problem). It never shows the
    //                   provider-key line, and it clears on the next pick or as soon as the user types.
    var error by remember { mutableStateOf("") }
    var fileError by remember { mutableStateOf("") }
    // ROUND 12 ITEM 1: ids of picked videos whose persistable access Android refused (logged + reported).
    var persistRefusedIds by remember { mutableStateOf(emptySet<String>()) }
    var projectTick by remember { mutableStateOf(0) }
    // ROUND 4: a project chosen from "Add to chat" before the first message exists is remembered here
    // and assigned to the chat the moment it is created.
    var pendingProjectId by remember { mutableStateOf<String?>(null) }
    val projectChoices = remember(projectTick) { projectRepository.list().map { ProjectChoice(it.id, it.name) } }
    val currentProjectName = remember(chatId, projectTick, pendingProjectId, messages) {
        val projectId = chatId?.let { id -> repository.get(id)?.projectId } ?: pendingProjectId
        projectId?.let { projectRepository.get(it)?.name } ?: "None"
    }
    // ROUND 4: the attachment pipeline. System pickers/camera only - no broad storage permission:
    //   Camera  -> TakePicture into a private cache file (FileProvider URI)
    //   Photos  -> PickMultipleVisualMedia(ImageAndVideo): system Photo Picker, images AND videos
    //   Files   -> OpenDocument for any type, kept as a private copy
    //   Video   -> CaptureVideo into a private cache file, then its duration/frame is read off the main thread
    var webSearchEnabled by remember { mutableStateOf(preferences.webSearchEnabled()) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingVideoFile by remember { mutableStateOf<File?>(null) }
    // ROUND 16 ITEM C: the FILE just returned by the picker (its card animates its entrance + X fade).
    var enteringFileId by remember { mutableStateOf<String?>(null) }
    fun addPickedAttachment(attachment: ComposerAttachment, focusComposer: Boolean = true) {
        attachmentRemoval = null
        if (attachment.kind == ComposerAttachmentKind.FILE) enteringFileId = attachment.id
        // ROUND 12 ITEM 2: a new pick clears the previous file error (and a stale provider error from
        // an earlier failed send, since a new attachment starts a new attempt).
        fileError = ""
        error = ""
        attachmentState.value = attachmentState.value + attachment
        // ROUND 21 ITEM 2 (owner, 2026-12-30): AFTER THE CAMERA / RECORDED VIDEO, DO NOT FOCUS THE FIELD
        // OR OPEN THE KEYBOARD. Cause: this incremented focusRequestToken for EVERY returned pick, so the
        // camera return focused the field and raised the IME on its own; the box was under the rising
        // keyboard for ~0.2 s and then jumped up. Camera and recorded video pass focusComposer = false;
        // the gallery pickers keep the old focus behaviour.
        if (focusComposer) focusRequestToken += 1
    }

    fun removeAttachment(attachment: ComposerAttachment) {
        val current = attachmentState.value
        val index = current.indexOfFirst { it.id == attachment.id }
        if (index < 0) return
        val wasLast = current.size == 1
        attachmentRemovalToken += 1
        attachmentRemoval = AttachmentRemovalEvent(attachmentRemovalToken, attachment, index, wasLast)
        // ROUND 12 ITEM 1: a photo removed before sending leaves no staged original behind.
        attachment.originalFile?.let { staged -> runCatching { staged.delete() } }
        attachmentState.value = current.filterNot { it.id == attachment.id }
    }

    // ROUND 21 ITEM 1: the preview host callbacks. There is no keyboard freeze any more: the keyboard
    // is hidden BEFORE the preview is composed, and nothing reopens it on close.
    fun onPreviewDismissed() {
        previewItem = null
        imagePreviewHost.item = null
        pendingPreview = null
        // ROUND 10 ITEM 3: never leave the chrome hidden for the next preview or the chat.
        imagePreviewHost.chromeHidden = false
    }

    fun showPreviewNow(item: PreviewAttachment) {
        pendingPreview = null
        previewItem = item
        imagePreviewHost.item = item
    }

    // ROUND 21 ITEM 1 (owner, 2026-12-30): TAPPING A FILE/VIDEO/IMAGE CARD HIDES THE KEYBOARD FIRST AND
    // SHOWS THE SHEET ONLY WHEN NO KEYBOARD PIXEL CAN COVER IT. Cause: the sheet was composed at once and
    // only cleared focus, so it slid UNDER a keyboard that was still leaving. FIX: request the keyboard
    // down immediately (focus clear + hide), hold the request in pendingPreview, and compose the sheet
    // when the live IME inset and its animation target are both 0. The host is the last child of the
    // activity window, above the chat, dock, composer and header. Closing never asks for focus again.
    fun openPreview(item: PreviewAttachment) {
        pendingPreview = item
        previewKeyboardHideOverride?.invoke()
        focusManager.clearFocus(force = true)
        softwareKeyboard?.hide()
        if (liveImeNowPx == 0 && liveImeTargetNowPx == 0) {
            showPreviewNow(item)
        }
    }

    LaunchedEffect(pendingPreview, liveImeNowPx, liveImeTargetNowPx) {
        val item = pendingPreview ?: return@LaunchedEffect
        if (liveImeNowPx == 0 && liveImeTargetNowPx == 0) {
            showPreviewNow(item)
        }
    }

    // ROUND 8: refresh the host callbacks on EVERY composition. The image open/close callbacks are kept
    // as no-ops for the host's signature; only dismissal clears the host.
    SideEffect {
        imagePreviewHost.onDismiss = { onPreviewDismissed() }
        imagePreviewHost.onOpened = { }
        imagePreviewHost.onCloseStart = { }
    }

    fun boxPreview(attachment: ComposerAttachment): PreviewAttachment = PreviewAttachment(
        id = attachment.id,
        kind = attachment.kind,
        name = attachment.name,
        mimeType = attachment.mimeType,
        bytes = attachment.bytes,
        bitmap = attachment.bitmap,
        durationMs = attachment.durationMs,
        durationLabel = attachment.durationLabel,
        typeLabel = attachment.typeLabel,
        textContent = attachment.textContent,
        uri = attachment.uri,
    )

    fun messagePreview(attachment: com.gratis.app.data.ChatMessageAttachment): PreviewAttachment {
        // ROUND 12 ITEM 1: a sent IMAGE is the kept ORIGINAL (its whole file may be 12 MB+), decoded
        // SAMPLED off the file, not read into a byte array; a sent VIDEO keeps its URI and is never
        // copied; a FILE is still read (it is small and its whole text is shown).
        val kind = when (attachment.kind) {
            com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE -> ComposerAttachmentKind.IMAGE
            com.gratis.app.data.ChatMessageAttachment.KIND_VIDEO -> ComposerAttachmentKind.VIDEO
            else -> ComposerAttachmentKind.FILE
        }
        val textTypes = setOf(
            "txt", "md", "json", "csv", "kt", "kts", "java", "js", "jsx", "ts", "tsx", "html", "htm",
            "css", "xml", "py", "yaml", "yml", "log", "ini", "sql", "sh", "gradle", "properties", "toml",
        )
        val ext = attachment.name.substringAfterLast('.', "").lowercase()
        val isText = attachment.mimeType.startsWith("text/") || ext in textTypes
        val bytes = when {
            kind == ComposerAttachmentKind.FILE -> attachmentStore.readAny(attachment.path, ChatAttachmentStore.MAX_ATTACHMENT_BYTES)
            kind == ComposerAttachmentKind.VIDEO && attachment.uri.isNullOrBlank() ->
                attachmentStore.readAny(attachment.path, ChatAttachmentStore.MAX_ATTACHMENT_BYTES)
            else -> null
        }
        return PreviewAttachment(
            id = if (attachment.path.isNotBlank()) attachment.path else attachment.uri.orEmpty(),
            kind = kind,
            name = attachment.name,
            mimeType = attachment.mimeType,
            bytes = bytes,
            bitmap = if (kind == ComposerAttachmentKind.IMAGE) {
                runCatching { attachmentStore.readBitmap(attachment.path)?.asImageBitmap() }.getOrNull()
            } else null,
            durationMs = attachment.durationMs,
            durationLabel = attachment.durationMs?.let { AttachmentMotion.formatDuration(it) },
            typeLabel = ext.uppercase().take(5).ifBlank { attachment.mimeType.substringAfter('/', "FILE").uppercase().take(5) },
            textContent = if (isText) bytes?.let { String(it, Charsets.UTF_8).take(200_000) } else null,
            uri = attachment.uri?.let { runCatching { Uri.parse(it) }.getOrNull() },
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCameraFile
        pendingCameraFile = null
        fileError = ""
        if (ok && file != null) {
            // ROUND 12 ITEM 1 (owner, 2026-12-27): A CAMERA PHOTO IS NEVER REJECTED AT 5 MB and is never
            // read as one huge byte array. The original is stream-copied into private staging (kept for
            // the preview), then decoded SAMPLED and downscaled to the 2048 px JPEG that a model receives,
            // both off the main thread. The old `file.readBytes()` + 5 MB throw is gone.
            val id = UUID.randomUUID().toString()
            attachmentScope.launch {
                val prepared = withContext(Dispatchers.IO) {
                    runCatching {
                        val staged = attachmentStore.stageFromFile(file, id, "jpg")
                            ?: throw IllegalArgumentException("Could not read that photo.")
                        val preview = attachmentStore.decodeSampled(staged)
                        val jpeg = PhotoDownscaler.downscaleFile(staged)?.jpeg
                        Triple(staged, preview, jpeg)
                    }
                }
                file.delete()
                val result = prepared.getOrNull()
                if (result == null) {
                    fileError = prepared.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        ?: "Could not read that photo."
                } else {
                    val (staged, preview, jpeg) = result
                    addPickedAttachment(
                        focusComposer = false,
                        attachment = ComposerAttachment(
                            id = id,
                            kind = ComposerAttachmentKind.IMAGE,
                            name = "Camera photo",
                            mimeType = "image/jpeg",
                            bytes = jpeg,
                            bitmap = preview?.asImageBitmap(),
                            typeLabel = "Image",
                            originalFile = staged,
                        )
                    )
                    if (jpeg == null || preview == null) {
                        fileError = "That photo could not be prepared. Remove it and take it again."
                    }
                }
            }
        } else {
            file?.delete()
        }
    }
    // ROUND 10 ITEM 4: ONE metadata reader for a picked video uri and a recorded video file. The probe
    // seam (tests only) returns the duration/frame; otherwise MediaMetadataRetriever reads them.
    // ROUND 11 ITEM 2: the duration is read FIRST in readVideoDurationMs below, so the loading tile can
    // already show its duration chip while the first frame is still being decoded. The seam is called
    // twice per video (once for the duration phase, once for the frame phase); it is a pure lookup.
    fun readVideoInfo(uri: Uri, file: File?): PickedVideoInfo? {
        videoInfoOverride?.let { return it(uri) }
        return runCatching {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                if (file != null) {
                    retriever.setDataSource(file.absolutePath)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val duration = retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull()
                val frame = retriever.getFrameAtTime(
                    0L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
                PickedVideoInfo(duration, frame)
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    // ROUND 11 ITEM 2: the video's duration alone (a fast metadata read; no frame decode), so a loading
    // tile can show its duration chip while its first frame is still being prepared.
    fun readVideoDurationMs(uri: Uri, file: File?): Long? {
        videoInfoOverride?.let { return it(uri)?.durationMs }
        return runCatching {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                if (file != null) {
                    retriever.setDataSource(file.absolutePath)
                } else {
                    retriever.setDataSource(context, uri)
                }
                retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull()
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    // ROUND 11 ITEM 3: how a SENT video's first frame is read for the message row. The JVM tests state
    // the frame through videoInfoOverride (Robolectric has no decoder); the app reads the stored private
    // file with MediaMetadataRetriever through readVideoInfo. The row calls this on the IO dispatcher.
    val sentVideoFrameLoader: (com.gratis.app.data.ChatMessageAttachment) -> ImageBitmap? = { attachment ->
        // ROUND 12 ITEM 1: a sent video keeps its URI (or, for an old record, its private file); its first
        // frame is read from that reference. The row checks readability first and shows
        // "Video no longer available" when the original is gone.
        val uri = attachment.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val file = if (attachment.path.isNotBlank()) attachmentStore.fileFor(attachment.path) else null
        val source = uri ?: file?.let { Uri.fromFile(it) }
        if (source == null) {
            null
        } else {
            readVideoInfo(source, if (uri == null) file else null)?.frame?.asImageBitmap()
        }
    }

    // ROUND 12 ITEM 1: the recorded clip is attached BY REFERENCE. This is the one recorded-clip handler;
    // the camera result callback below only checks the file and calls it.
    fun attachRecordedVideo(file: File) {
        // ROUND 12 ITEM 1 (owner, 2026-12-27): the recorded clip lives in filesDir/chat_recordings (the
        // camera wrote it straight there through our FileProvider), is NEVER copied and NEVER read as
        // bytes, and is attached BY REFERENCE. No 20 MB limit, no "Videos must be 20 MB or smaller."
        val id = UUID.randomUUID().toString()
        val clipUri = runCatching {
            FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        }.getOrNull()
        if (clipUri == null) {
            fileError = "Could not attach that video."
            return
        }
        addPickedAttachment(
            focusComposer = false,
            attachment = ComposerAttachment(
                id = id,
                kind = ComposerAttachmentKind.VIDEO,
                // ROUND 21 ITEM 6 (owner, 2026-12-30): a recorded clip is titled with its REAL file name
                // (e.g. 20261230_114031.mp4), not the placeholder "Video". launchVideo names the output file
                // with the same timestamp pattern, so the name shown in the preview is the real one.
                name = file.name,
                mimeType = "video/mp4",
                typeLabel = "Video",
                videoLoading = true,
                uri = clipUri,
            )
        )
        attachmentScope.launch {
            // ROUND 11 ITEM 2: duration FIRST (chip), then the first frame; then the tile is done.
            // ROUND 12 ITEM 1: there is no third "read the bytes" phase any more.
            val duration = withContext(Dispatchers.IO) { readVideoDurationMs(Uri.fromFile(file), file) }
            if (duration != null && attachmentState.value.any { it.id == id }) {
                attachmentState.value = attachmentState.value.map { item ->
                    if (item.id != id) item else item.copy(
                        durationMs = duration,
                        durationLabel = AttachmentMotion.formatDuration(duration),
                    )
                }
            }
            val info = withContext(Dispatchers.IO) { readVideoInfo(Uri.fromFile(file), file) }
            val frame = info?.frame
            val stillThere = attachmentState.value.any { it.id == id }
            if (stillThere) {
                attachmentState.value = attachmentState.value.map { item ->
                    if (item.id != id) item else item.copy(
                        bitmap = frame?.asImageBitmap() ?: item.bitmap,
                        durationMs = item.durationMs ?: info?.durationMs,
                        durationLabel = item.durationLabel
                            ?: info?.durationMs?.let { AttachmentMotion.formatDuration(it) },
                        videoLoading = false,
                    )
                }
                // A recorded clip that cannot be read stays attached (never silently dropped) and
                // the file problem is named.
                if (duration == null && frame == null) {
                    fileError = "Could not read that video. It is still attached."
                }
            }
        }
    }
    val recordVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val file = pendingVideoFile
        pendingVideoFile = null
        fileError = ""
        if (ok && file != null && file.isFile && file.length() > 0L) {
            attachRecordedVideo(file)
        } else {
            file?.delete()
            if (ok) fileError = "The recording was not saved."
        }
    }

    fun launchCamera() {
        fileError = ""
        // ROUND 21 ITEM 2: do not leave the field focused while the camera is away - otherwise Android
        // restores focus to it when the camera returns and opens the keyboard by itself.
        focusManager.clearFocus(force = true)
        softwareKeyboard?.hide()
        try {
            // The camera's own output is a temporary cache file; it is stream-copied to private staging
            // the moment the camera returns, so the photo's original never depends on the cache.
            val file = File(context.cacheDir, "gratis_camera_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            pendingCameraFile = file
            cameraLauncher.launch(uri)
        } catch (_: Exception) {
            fileError = "Could not open the camera."
        }
    }

    fun launchVideo() {
        fileError = ""
        // ROUND 21 ITEM 2: same as launchCamera - drop focus before the capture activity opens.
        focusManager.clearFocus(force = true)
        softwareKeyboard?.hide()
        try {
            // ROUND 12 ITEM 1 (owner, 2026-12-27): CAMERA RECORDINGS ARE PERMANENT. The clip is written
            // into filesDir/chat_recordings (not the cache), so it survives the cache being cleared and
            // the sent message keeps playing.
            val dir = File(context.filesDir, "chat_recordings").apply { mkdirs() }
            // ROUND 21 ITEM 6: the recorded clip gets the owner's real-file-name shape
            // yyyyMMdd_HHmmss.mp4 (e.g. 20261230_114031.mp4); it is the name the preview shows.
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date())
            var candidate = File(dir, "$stamp.mp4")
            if (candidate.exists()) candidate = File(dir, "$stamp-${System.currentTimeMillis() % 1000}.mp4")
            val file = candidate
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            pendingVideoFile = file
            recordVideoLauncher.launch(uri)
        } catch (_: Exception) {
            fileError = "Could not open the video camera."
        }
    }

    fun uriDisplayName(uri: Uri, fallback: String): String {
        var name = fallback
        runCatching {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (column >= 0) {
                        cursor.getString(column)?.takeIf { it.isNotBlank() }?.let { name = it.take(120) }
                    }
                }
            }
        }
        return name
    }

    fun readUriBytes(uri: Uri, limit: Int): ByteArray? {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > limit) throw IllegalArgumentException("That file is too large.")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    // ROUND 12 ITEM 1 (owner, 2026-12-27): PICKING NEVER REJECTS OR DROPS A NORMAL PHOTO OR VIDEO.
    //   PHOTO: the ORIGINAL is stream-copied into private staging (kept for the preview, never into a byte
    //          array); a sampled decode is the preview, and a long-side-2048 JPEG with the photo's
    //          rotation applied is the copy a model that accepts images receives. No size limit exists.
    //   VIDEO: kept BY REFERENCE. takePersistableUriPermission is requested (a refusal is logged and noted
    //          to the owner); the duration and first frame are read straight from the URI; the bytes are
    //          NEVER read. Whatever happens, the tile stays attached.
    //   The old code read the image with a 5 MB cap and the video with a 20 MB cap and REMOVED the video
    //   tile when the read failed; both are gone.
    fun addPickedUris(uris: List<Uri>) {
        fileError = ""
        uris.forEach { uri ->
            // ROUND 10 ITEM 4: fall back to the URI's own file name when the provider gives no display
            // name (some pickers/providers return none, and a plain file URI has none), so the extension
            // can still classify the media and the composer shows a real name instead of "Media".
            val fallbackName = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Media"
            val name = uriDisplayName(uri, fallbackName)
            val rawMime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
            val ext = name.substringAfterLast('.', "").lowercase()
            val isVideo = when {
                rawMime.startsWith("video/") -> true
                rawMime.startsWith("image/") -> false
                else -> ext in VIDEO_EXTENSIONS
            }
            val id = UUID.randomUUID().toString()
            if (isVideo) {
                val mime = if (rawMime.startsWith("video/")) rawMime else VIDEO_MIME_BY_EXT[ext] ?: "video/mp4"
                addPickedAttachment(
                    ComposerAttachment(
                        id = id,
                        kind = ComposerAttachmentKind.VIDEO,
                        name = name,
                        mimeType = mime,
                        typeLabel = "Video",
                        videoLoading = true,
                        uri = uri,
                    )
                )
                attachmentScope.launch {
                    // ROUND 12 ITEM 1: ask Android to keep read access across restarts. A test-only
                    // file:// URI is not a provider grant (nothing to persist); a content URI that is
                    // refused is LOGGED and reported to the owner in the chat note when the video is sent,
                    // and the video still attaches.
                    if (uri.scheme != "file") {
                        val kept = withContext(Dispatchers.IO) { attachmentStore.takePersistableRead(uri) }
                        if (!kept) {
                            DebugLog.add("VIDEO access", "takePersistableUriPermission refused for $name")
                            persistRefusedIds = persistRefusedIds + id
                        }
                    }
                    // ROUND 11 ITEM 2: duration FIRST (chip), then the first frame. ROUND 12 ITEM 1: there
                    // is no byte-reading phase; the tile is done after the frame.
                    val duration = withContext(Dispatchers.IO) { readVideoDurationMs(uri, null) }
                    if (duration != null && attachmentState.value.any { it.id == id }) {
                        attachmentState.value = attachmentState.value.map { item ->
                            if (item.id != id) item else item.copy(
                                durationMs = duration,
                                durationLabel = AttachmentMotion.formatDuration(duration),
                            )
                        }
                    }
                    val info = withContext(Dispatchers.IO) { readVideoInfo(uri, null) }
                    val frame = info?.frame
                    if (attachmentState.value.any { it.id == id }) {
                        attachmentState.value = attachmentState.value.map { item ->
                            if (item.id != id) item else item.copy(
                                bitmap = frame?.asImageBitmap() ?: item.bitmap,
                                durationMs = item.durationMs ?: info?.durationMs,
                                durationLabel = item.durationLabel
                                    ?: info?.durationMs?.let { AttachmentMotion.formatDuration(it) },
                                videoLoading = false,
                            )
                        }
                        // A video whose metadata cannot be read is STILL ATTACHED (never silently dropped
                        // and never hit by a size cap); the file problem is named.
                        if (duration == null && frame == null) {
                            fileError = "Could not read that video. It is still attached."
                        }
                    }
                }
            } else {
                val mime = if (rawMime.startsWith("image/")) rawMime else IMAGE_MIME_BY_EXT[ext] ?: "image/jpeg"
                val photoExt = when {
                    rawMime.contains("png") -> "png"
                    rawMime.contains("webp") -> "webp"
                    rawMime.contains("heic") -> "heic"
                    rawMime.contains("heif") -> "heif"
                    rawMime.contains("gif") -> "gif"
                    ext in setOf("png", "webp", "heic", "heif", "gif") -> ext
                    else -> "jpg"
                }
                addPickedAttachment(
                    ComposerAttachment(
                        id = id,
                        kind = ComposerAttachmentKind.IMAGE,
                        name = name,
                        mimeType = mime,
                        typeLabel = "Image",
                    )
                )
                attachmentScope.launch {
                    val prepared = withContext(Dispatchers.IO) {
                        runCatching {
                            val staged = attachmentStore.stageFromUri(
                                context.contentResolver, uri, id, photoExt,
                            ) ?: throw IllegalArgumentException("Could not read that photo.")
                            val preview = attachmentStore.decodeSampled(staged)
                            val jpeg = PhotoDownscaler.downscaleFile(staged)?.jpeg
                            Triple(staged, preview, jpeg)
                        }
                    }
                    val result = prepared.getOrNull()
                    if (result == null) {
                        // Genuinely unreadable (not too large): name the file problem and do not pretend.
                        attachmentState.value = attachmentState.value.filterNot { it.id == id }
                        fileError = prepared.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                            ?: "Could not read that photo."
                    } else {
                        val (staged, preview, jpeg) = result
                        attachmentState.value = attachmentState.value.map { item ->
                            if (item.id != id) item else item.copy(
                                bytes = jpeg,
                                bitmap = preview?.asImageBitmap(),
                                originalFile = staged,
                            )
                        }
                        fileError = if (jpeg == null || preview == null) {
                            "That photo could not be prepared. Remove it and pick it again."
                        } else ""
                    }
                }
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            fileError = ""
            try {
                val name = uriDisplayName(uri, uri.lastPathSegment?.substringAfterLast('/')?.take(100) ?: "File")
                val mime = context.contentResolver.getType(uri)?.lowercase()
                    ?: android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                    ?: "application/octet-stream"
                val extRaw = name.substringAfterLast('.', "").lowercase()
                // ROUND 12 ITEM 1: the Files tile can also return a PHOTO or a VIDEO (it accepts any type).
                // A photo/video goes through the SAME no-limit, reference-keeping path as the Photos
                // picker, so a large video chosen from Files is neither read into memory nor rejected.
                if (mime.startsWith("video/") || mime.startsWith("image/") ||
                    extRaw in VIDEO_EXTENSIONS || extRaw in IMAGE_EXTENSIONS
                ) {
                    addPickedUris(listOf(uri))
                    return@rememberLauncherForActivityResult
                }
                val bytes = readUriBytes(uri, ChatAttachmentStore.MAX_ATTACHMENT_BYTES)
                    ?: throw IllegalArgumentException("Could not open that file.")
                val ext = extRaw.uppercase().take(5)
                val typeLabel = ext.ifBlank { mime.substringAfter('/', "FILE").uppercase().take(5) }
                val textTypes = setOf(
                    "txt", "md", "json", "csv", "kt", "kts", "java", "js", "jsx", "ts", "tsx", "html", "htm",
                    "css", "xml", "py", "yaml", "yml", "log", "ini", "sql", "sh", "gradle", "properties", "toml"
                )
                val isText = mime.startsWith("text/") || ext.lowercase() in textTypes
                val textContent = if (isText) String(bytes, Charsets.UTF_8).take(200_000) else null
                addPickedAttachment(
                    ComposerAttachment(
                        id = UUID.randomUUID().toString(),
                        kind = ComposerAttachmentKind.FILE,
                        name = name,
                        mimeType = mime,
                        bytes = bytes,
                        typeLabel = typeLabel,
                        textContent = textContent,
                    )
                )
            } catch (e: Exception) {
                fileError = e.message ?: "Could not read that file."
            }
        }
    }
    // ROUND 10 ITEM 4: the system Photo Picker, IMAGES AND VIDEOS, multiple selection. (The old GetContent
    // with an image-only mime type is why videos could never be picked.) The callback hands every returned
    // URI to addPickedUris above.
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) addPickedUris(uris)
    }

    // ROUND 4: the ONE lift value. Adding the first item grows it 0 -> 270 px in the same frames the
    // thumbnails fly up-right; removing the last shrinks it on the owner's 7..100 % table; sending
    // resets it instantly because the box becomes the small "Sending..." bar. The greeting reads this
    // same value in the same frame (see the composerBoxTopProgress call below).
    LaunchedEffect(attachmentState.value.map { it.id }, streaming) {
        val ids = attachmentState.value.map { it.id }
        val previous = attachmentPreviousIds
        if (ids.isNotEmpty()) {
            if (attachmentLift.value < AttachmentMotion.EXTRA_HEIGHT_PX - 0.5f) {
                attachmentLift.animateTo(AttachmentMotion.EXTRA_HEIGHT_PX, AttachmentMotion.addBoxSpec())
            }
        } else if (previous.isNotEmpty()) {
            // ROUND 21 ITEM 3 (owner, 2026-12-30): the box height, text and buttons do NOT start moving
            // with the card. The card and its X take 0..130 ms; then the box animates in ONE smooth
            // motion over 140 ms (finished by 270 ms). The old 300 ms clock started at 0 ms, which made
            // the box appear to freeze while the card vanished and then jump.
            if (streaming) {
                attachmentLift.snapTo(0f)
            } else {
                delay(AttachmentMotion.REMOVE_BOX_START_MS.toLong())
                if (attachmentState.value.isEmpty() && !streaming) {
                    attachmentLift.animateTo(0f, AttachmentMotion.lastBoxSpec())
                }
            }
        }
        attachmentPreviousIds = ids
    }

    // ROUND 21 ITEM 3: the removal ghost (card + X) lives for exactly its 130 ms beat. Clearing the event
    // here (not leaving it for ever) means the strip/ghost state cannot stick around after the cards are
    // gone; a new removal replaces the token and restarts the clock.
    LaunchedEffect(attachmentRemoval?.token) {
        val token = attachmentRemoval?.token ?: return@LaunchedEffect
        // ROUND 21: release-build frame timing for this removal (130 ms card/X beat + box motion).
        if (FrameTiming.enabled(context)) {
            attachmentScope.launch { FrameTiming.trace("removal", 1200) }
        }
        // Keep the removal EVENT until the survivors' 170..380 ms slide has finished: the strip uses
        // `removal.index` to place survivors at their OLD slots and to run their shift. The ghost itself
        // is already invisible at 130 ms (scale and alpha 0), so nothing is drawn during this wait.
        delay(AttachmentMotion.REMOVE_EVENT_CLEAR_MS.toLong())
        if (attachmentRemoval?.token == token) attachmentRemoval = null
    }

    LaunchedEffect(initialChatId) {
        if (initialChatId != chatId) {
            request?.cancel()
            request = null
            approvalMessage = ""
            approvalAction = null
            chatId = initialChatId
            messages = initialChatId?.let { repository.get(it)?.messages }.orEmpty()
            draft = ""
            attachmentRemoval = null
            // ROUND 12 ITEM 1: a pending photo's staged original is dropped when the chat changes, so no
            // orphan copy is left in private storage.
            attachmentState.value.forEach { att -> att.originalFile?.let { runCatching { it.delete() } } }
            attachmentState.value = emptyList()
            pendingProjectId = null
            attachmentScope.launch { attachmentLift.snapTo(0f) }
            streaming = false
            error = ""
            fileError = ""
            persistRefusedIds = emptySet()
        }
    }

    fun send(reuseLastUser: Boolean = false) {
        val existingUser = if (reuseLastUser) messages.lastOrNull { it.role == "user" } else null
        val typedPrompt = existingUser?.text ?: draft.trim()
        // ROUND 4: the pending attachments (photo/video/file) go with the user's message. Text files
        // carry their content in the prompt exactly as before; images travel as image data; videos and
        // binary files are named in the prompt and stored with the message. With no text and at least
        // one attachment, the message is still sendable - that is the "send arrow with no text" case.
        val pending = if (existingUser == null) attachments else emptyList()
        // ROUND 5 ITEM 3 (owner, 2026-12-24): SEND EXACTLY WHAT THE USER TYPED. The user's message text
        // is the typed text as it is - empty allowed. No "Please analyze this image", no
        // "Attached file: ...", no "[Attached video: ...]" and no other automatic prompt is ever built.
        // The bytes travel as attachments, and what the selected model can really read is decided in
        // `modelDeliveryNote` and said in the chat.
        val prompt = typedPrompt
        if (streaming) return
        if (existingUser == null && pending.isEmpty() && prompt.isEmpty()) return
        // A slash command is a text-only gesture: with attachments pending the ordinary send path runs.
        if (existingUser == null && pending.isEmpty()) {
            val command = NativeSlashCommands.execute(typedPrompt, preferences) { providerId -> keyStore.has(providerId) }
            if (command != null) {
                if (command.action == "clear-chat") {
                    val freshChat = repository.create()
                    chatId = freshChat.id
                    messages = emptyList()
                    draft = ""
                    error = ""
                    onChatCreated(freshChat.id)
                    onChanged()
                    return
                }
                val commandChatId = chatId ?: repository.create().id.also {
                    chatId = it
                    onChatCreated(it)
                }
                draft = ""
                repository.addMessage(commandChatId, "user", typedPrompt)
                repository.addMessage(commandChatId, "assistant", command.text)
                messages = repository.get(commandChatId)?.messages.orEmpty()
                onChanged()
                return
            }
        }
        val id = chatId ?: repository.create().id.also {
            chatId = it
            if (pendingProjectId != null) {
                repository.assignProject(it, pendingProjectId)
                pendingProjectId = null
                projectTick++
            }
            onChatCreated(it)
        }
        draft = ""
        error = ""
        fileError = ""
        if (existingUser == null) {
            // Save every attachment privately and record it with the message. The repository mirrors the
            // first image into the legacy attachmentPath/MimeType fields, so the provider and the old
            // single-image bubble path keep working.
            val records = mutableListOf<com.gratis.app.data.ChatMessageAttachment>()
            for (att in pending) {
                val kind = when (att.kind) {
                    ComposerAttachmentKind.IMAGE -> com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE
                    ComposerAttachmentKind.VIDEO -> com.gratis.app.data.ChatMessageAttachment.KIND_VIDEO
                    ComposerAttachmentKind.FILE -> com.gratis.app.data.ChatMessageAttachment.KIND_FILE
                }
                // ROUND 12 ITEM 1 (owner, 2026-12-27): A VIDEO GOES BY REFERENCE. Nothing is copied, no
                // byte is read, and the message keeps the SAME URI - so it still plays after the app is
                // restarted. Only if a provider really accepted video (modelVideoCapable) would its bytes
                // ever be streamed, and no provider here does.
                val referenceUri = if (att.kind == ComposerAttachmentKind.VIDEO) att.uri else null
                if (referenceUri != null) {
                    records += com.gratis.app.data.ChatMessageAttachment(
                        path = "",
                        mimeType = att.mimeType,
                        kind = kind,
                        name = att.name,
                        sizeBytes = runCatching { attachmentStore.uriSizeBytes(referenceUri) }.getOrDefault(0L),
                        durationMs = att.durationMs,
                        uri = referenceUri.toString(),
                    )
                    continue
                }
                // ROUND 12 ITEM 1: A PHOTO KEEPS ITS ORIGINAL FOR THE PREVIEW and sends the 2048 px JPEG
                // to a model that accepts images. The original moves from staging into the chat folder
                // (stream move, no byte array); the JPEG is the only copy encoded in memory.
                if (att.kind == ComposerAttachmentKind.IMAGE && att.originalFile != null) {
                    val staged = att.originalFile ?: error("the photo's original vanished from the composer")
                    val originalSize = runCatching { staged.length() }.getOrDefault(0L)
                    val jpeg = att.bytes ?: runCatching { PhotoDownscaler.downscaleFile(staged)?.jpeg }.getOrNull()
                    if (jpeg == null || jpeg.isEmpty()) {
                        fileError = "That photo could not be read. Remove it and pick it again."
                        return
                    }
                    val originalPath = runCatching {
                        attachmentStore.importStaged(
                            staged, id, UUID.randomUUID().toString(),
                            staged.extension.ifBlank { "jpg" },
                        )
                    }.getOrElse {
                        fileError = it.message ?: "Could not save the photo."
                        return
                    }
                    // The 2048 px model copy is REQUIRED here: the ORIGINAL must never be the thing a
                    // model receives. If it cannot be saved, the send stops with a file error and the
                    // attachment stays in the composer (nothing is lost and nothing oversized is sent).
                    val modelPath = runCatching {
                        attachmentStore.saveAny(
                            id, UUID.randomUUID().toString(), jpeg, "image/jpeg", "photo.jpg",
                            ChatAttachmentStore.MAX_ATTACHMENT_BYTES,
                        )
                    }.getOrNull()
                    if (modelPath == null) {
                        fileError = "Could not prepare that photo for sending. Try again."
                        return
                    }
                    records += com.gratis.app.data.ChatMessageAttachment(
                        path = originalPath,
                        mimeType = att.mimeType,
                        kind = kind,
                        name = att.name,
                        sizeBytes = originalSize,
                        durationMs = null,
                        modelPath = modelPath,
                    )
                    continue
                }
                val bytes = att.bytes
                if (bytes == null || bytes.isEmpty()) {
                    if (att.kind == ComposerAttachmentKind.VIDEO && att.videoLoading && att.uri == null) {
                        fileError = "The video is still being prepared. Try again in a moment."
                        return
                    }
                    continue
                }
                val saved = runCatching {
                    attachmentStore.saveAny(
                        id, UUID.randomUUID().toString(), bytes, att.mimeType, att.name,
                        ChatAttachmentStore.MAX_ATTACHMENT_BYTES,
                    )
                }.getOrElse {
                    fileError = it.message ?: "Could not save the attachment."
                    return
                }
                records += com.gratis.app.data.ChatMessageAttachment(
                    path = saved,
                    mimeType = att.mimeType,
                    kind = kind,
                    name = att.name,
                    sizeBytes = bytes.size.toLong(),
                    durationMs = att.durationMs,
                )
            }
            val firstImage = records.firstOrNull { it.kind == com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE }
            repository.addMessage(id, "user", prompt, firstImage?.path, firstImage?.mimeType, records)
            // The row is gone and the box becomes the small "Sending..." bar: clear the pending list and
            // drop the attachment height at once (no shrink animation on send).
            attachmentRemoval = null
            attachmentState.value = emptyList()
            persistRefusedIds = emptySet()
            attachmentScope.launch { attachmentLift.snapTo(0f) }
            // ROUND 5 ITEM 3: say in the chat exactly which attached bytes the selected model will
            // really receive. A system message (not the model's words) lists what is NOT sent.
            var note = modelDeliveryNote(
                providerId = preferences.selectedProvider(),
                modelId = preferences.selectedModel(),
                images = records.count { it.kind == com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE },
                videos = records.count { it.kind == com.gratis.app.data.ChatMessageAttachment.KIND_VIDEO },
                files = records.count { it.kind == com.gratis.app.data.ChatMessageAttachment.KIND_FILE },
            )
            // ROUND 12 ITEM 1: if Android refused to keep a picked video's access, say so in the chat
            // (the refusal is also written to the debug log at pick time). Nothing is hidden.
            val refused = pending.count { it.id in persistRefusedIds && it.kind == ComposerAttachmentKind.VIDEO }
            if (refused > 0) {
                note = when {
                    note.isBlank() -> "Note from Gratis: $VIDEO_ACCESS_REFUSED_SENTENCE"
                    else -> "$note $VIDEO_ACCESS_REFUSED_SENTENCE"
                }
            }
            if (note.isNotBlank()) {
                repository.addMessage(id, "system", note)
            }
        }
        val assistant = repository.addMessage(id, "assistant", "")
        messages = repository.get(id)?.messages.orEmpty()
        onChanged()
        streaming = true
        val history = buildList {
            val projectId = repository.get(id)?.projectId
            val projectInstructions = projectId?.let { projectRepository.get(it)?.instructions }.orEmpty()
            val savedContext = listOf(projectInstructions, preferences.projectMemory(), preferences.instructions())
                .map(String::trim).filter(String::isNotBlank)
            if (savedContext.isNotEmpty()) {
                add(ProviderMessage("system", savedContext.joinToString("\n\n")))
            }
            // ROUND 5 ITEM 3: only a provider whose request really carries an image gets the first
            // image's bytes. Gemini and OpenRouter put an image part in the request; NVIDIA's OpenAI-style
            // request would carry it too, but the two NVIDIA models here are text-only, so the image is
            // NOT sent to them and the chat note says so. Gratis 1 is the offline demo (fixed text).
            val imageCapable = modelImageCapable(preferences.selectedProvider())
            addAll(messages.filter { it.id != assistant.id }.map { message ->
                ProviderMessage(
                    role = message.role,
                    content = message.text,
                    // ROUND 12 ITEM 1: the model gets the downscaled JPEG (the first image attachment's
                    // modelPath); the stored original is for the preview only. Old records without a
                    // modelPath - and tests that state bytes in the legacy field - keep the old behaviour.
                    imageBase64 = if (imageCapable) {
                        val modelPath = message.attachments
                            .firstOrNull { it.kind == com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE }
                            ?.modelPath
                        attachmentStore.readBase64(modelPath ?: message.attachmentPath)
                    } else null,
                    imageMimeType = if (imageCapable) message.attachmentMimeType else null
                )
            })
        }
        val selected = ProviderCatalog.find(preferences.selectedProvider()) ?: ProviderCatalog.providers.first()
        // Only the offline demo answers from fixed text. A keyed provider with no saved key is NOT routed
        // here: ProviderClient refuses it with "No key is saved for ..." before opening a connection, which
        // is the honest answer and keeps the retry-on-failure control reachable.
        val offline = selected.id == ProviderCatalog.OFFLINE_PROVIDER
        request = if (offline) {
            OfflineStream().start(
                prompt = prompt,
                onWord = { text ->
                    val current = repository.get(id)?.messages?.firstOrNull { it.id == assistant.id }?.text
                    if (current == null) {
                        // The message this stream was writing into is gone: the user restarted the
                        // conversation from an earlier point (edit or retry) while the reply was still
                        // streaming. Cancel and stop; nothing is written and nothing is shown as an error.
                        request?.cancel()
                        request = null
                        streaming = false
                        approvalMessage = ""
                        approvalAction = null
                        messages = repository.get(id)?.messages.orEmpty()
                        onChanged()
                    } else {
                        repository.updateMessageText(id, assistant.id, current + text)
                        messages = repository.get(id)?.messages.orEmpty()
                        onChanged()
                    }
                },
                onComplete = {
                    streaming = false
                    request = null
                    approvalMessage = ""
                    approvalAction = null
                    messages = repository.get(id)?.messages.orEmpty()
                    onChanged()
                    // THE DELIVERY SIDE, which was built and never called. With the Replies switch on, a
                    // reply that finishes while the owner is NOT looking at this screen posts an Android
                    // notification. RepliesNotifier re-checks both halves itself (Gratis's own preference
                    // AND the system permission), so this is safe to call unconditionally.
                    //
                    // isChatVisible is decided by the ACTIVITY's real lifecycle state, not assumed. The
                    // first version of this call passed a hardcoded false, which would have fired a
                    // notification while the owner sat watching the reply arrive - the one case where a
                    // notification is pure noise. A short reply finishing on screen is exactly when the
                    // app must stay quiet, so the check has to be real even though it costs this line.
                    com.gratis.app.ui.RepliesNotifier.onReplyFinished(
                        context = context,
                        chatTitle = repository.get(id)?.title.orEmpty(),
                        isChatVisible = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                    )
                }
            )
        } else {
            val selectedModel = selected.models.firstOrNull { it == preferences.selectedModel() } ?: selected.models.first()
            agent.run(
                providerId = selected.id,
                model = selectedModel,
                history = history,
                onText = { text ->
                    val current = repository.get(id)?.messages?.firstOrNull { it.id == assistant.id }?.text.orEmpty()
                    repository.updateMessageText(id, assistant.id, current + text)
                    messages = repository.get(id)?.messages.orEmpty()
                    onChanged()
                },
                onApprovalRequired = { call, description, decide ->
                    approvalMessage = WorkspaceToolCatalog.approvalDescription(call) + "\n\n" + description
                    approvalAction = decide
                },
                onFinished = {
                    streaming = false
                    request = null
                    approvalMessage = ""
                    approvalAction = null
                    messages = repository.get(id)?.messages.orEmpty()
                    onChanged()
                },
                onFailure = { message ->
                    streaming = false
                    request = null
                    approvalMessage = ""
                    approvalAction = null
                    val failedReply = repository.get(id)?.messages?.firstOrNull { it.id == assistant.id }?.text
                    if (failedReply.isNullOrBlank()) runCatching { repository.removeFromMessage(id, assistant.id) }
                    error = message
                    messages = repository.get(id)?.messages.orEmpty()
                    onChanged()
                }
            )
        }
    }

    if (approvalMessage.isNotBlank()) {
        AlertDialog(
            onDismissRequest = {
                approvalAction?.invoke(false)
                approvalAction = null
                approvalMessage = ""
            },
            title = { Text("Allow workspace action?") },
            text = { Text(approvalMessage) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val decide = approvalAction
                    approvalAction = null
                    approvalMessage = ""
                    decide?.invoke(true)
                }, modifier = Modifier.testTag("approve_workspace_action")) { Text("Allow once") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val decide = approvalAction
                    approvalAction = null
                    approvalMessage = ""
                    decide?.invoke(false)
                }, modifier = Modifier.testTag("deny_workspace_action")) { Text("Deny") }
            }
        )
    }

    // E: one Box holds the page and the bottom dock, so the dock can sit in the 232 px below the
    // resting box and slide with the keyboard without moving a single measured page bound.
    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        // C3: the screen starts at the very top of the content area, because the message list has to
        // run under the header band; the band is 52 dp and the list carries that as its first spacer.
        // The page the composer sits on is #191919 (the owner's own number): one value lighter than the
        // panel behind it, so the card's #1F1F1F and its thin border read as a separate surface.
        // Item 0: the card's OUTER edges are the owner's two numbers, converted once and named - never a
        // literal here. 44 px side margin = exactly 16 dp; 47 px of clearance under the card (the owner
        // gives 46 in item 0 and 48 in item 3, and 47 is the one value inside both). The page padding is
        // what produces the gap, because the composer's bottom edge is this Column's bottom edge.
        modifier = Modifier.fillMaxSize()
            // C (2026-12-23): THE CHAT FRAME. #0A0A0A from the top of the screen down to the page's top
            // edge (GratisShellSpec.PanelTopInsetDp = 58 dp below the content top; on the owner's phone
            // that is status bar 34 dp + 6 dp shift + 58 dp = 98 dp = 269.5 px = his y 270), then the page
            // #181818 with a 65 px rounded top and a faint 1 px edge. Before this the whole chat painted
            // #191919 over the shell band and the panel, which is why the recording shows 0..269 px as
            // #0A0A0A only by accident of the status bar and then a flat #171717 page.
            .drawBehind {
                // Rounded to the pixel row: a 159.5 px boundary put the edge on a half pixel and the
                // renderer painted it at 25 % coverage (CI 51279296501 measured 27 instead of 36).
                val pageTopPx = GratisShellSpec.PanelTopInsetDp.dp.roundToPx().toFloat()
                drawRect(
                    GratisPalette.ShellDark,
                    topLeft = Offset.Zero,
                    size = Size(size.width, pageTopPx)
                )
                val radiusPx = CHAT_PAGE_RADIUS_DP.dp.toPx()
                val pagePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = pageTopPx,
                            right = size.width,
                            bottom = size.height,
                            topLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                            topRightCornerRadius = CornerRadius(radiusPx, radiusPx),
                            bottomRightCornerRadius = CornerRadius.Zero,
                            bottomLeftCornerRadius = CornerRadius.Zero,
                        )
                    )
                }
                drawPath(pagePath, GratisPalette.PanelDark)
                // The faint 1 px edge, drawn fully INSIDE the page: the stroke path sits half an edge in
                // from the page's own boundary, so the stroke's 1 px lands on rows pageTop..pageTop+1 and
                // the band above stays exactly #0A0A0A. (A stroke centred ON the boundary was clipped in
                // half by the page - CI 51278021142 measured 27 instead of the edge's 36.)
                val edgePx = CHAT_PAGE_EDGE_DP.dp.toPx()
                val edgeRadius = (radiusPx - edgePx / 2f).coerceAtLeast(0f)
                val edgePath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = edgePx / 2f,
                            top = pageTopPx + edgePx / 2f,
                            right = size.width - edgePx / 2f,
                            bottom = size.height,
                            topLeftCornerRadius = CornerRadius(edgeRadius, edgeRadius),
                            topRightCornerRadius = CornerRadius(edgeRadius, edgeRadius),
                            bottomRightCornerRadius = CornerRadius.Zero,
                            bottomLeftCornerRadius = CornerRadius.Zero,
                        )
                    )
                }
                drawPath(edgePath, ChatPageEdge, style = Stroke(width = edgePx))
                // The straight top edge as one crisp full-coverage pixel row; the stroke above covers the
                // two rounded corners and the sides. (A stroked horizontal line at a .5 boundary is
                // antialiased to 25-50 %, which is why the row is filled here.)
                drawRect(
                    ChatPageEdge,
                    topLeft = Offset(radiusPx, pageTopPx),
                    size = Size((size.width - radiusPx * 2f).coerceAtLeast(0f), edgePx)
                )
            }
            // ITEM 1 (owner, 2026-12-23): THE CHAT TEXT IS CLIPPED INSIDE THE PAGE. Everything the chat
            // draws (the greeting, the message list, the floating jump-to-end disc, errors) is cut to the
            // page's own rounded outline: top at the panel line (owner y 270), 65 px rounded top corners.
            // The frame above is drawn BEHIND this clip, so the #0A0A0A band and the page fill/edge are
            // untouched; only the CONTENT is clipped. A message scrolled up therefore stops at the page
            // edge and can never appear in the dark top area or over the corner arcs.
            .clip(ChatPageClipShape)
            .onGloballyPositioned { contentTopPx = it.boundsInRoot().top }
            .padding(horizontal = composerDpFromPx(COMPOSER_SIDE_INSET_PX).dp)
            // E4: the page's bottom gap follows ONE rule - the open card's own constant while the keyboard
            // is up, and the resting bar's unchanged constant while it is down - so the open card and the
            // closed bar can never be moved by the same number again. The open value is the owner's 46 px
            // (16.73 dp, his rounded 17.0 dp); the closed one is untouched.
            // E: the resting box now sits on y 2168 above the bottom dock; the live rule keeps the open
            // card exactly where it was (46 px + keyboard) and is continuous as the keyboard rises.
            .padding(top = 0.dp, bottom = composerPageBottomGapDpFor(imeNowPx, navNowPx, showDock).dp)
            .testTag("home_root"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (messages.isEmpty()) {
            // G1: greetingCentreY = (contentTop + cardTop) / 2 - 65 px, applied as translationY only.
            // The idle centre is remembered once when the keyboard is down, so the offset is a pure
            // difference from where the block naturally sits.
            val densityPx = g1Density.density
            // THE KEYBOARD'S FULL HEIGHT, known from the first animated frame: imeAnimationTarget is
            // what the running keyboard animation is heading to (Compose sets it from
            // onApplyWindowInsets before the animated frames), and the largest height seen is kept so
            // the "fully open" reference stays put while the keyboard travels back down.
            val fullImeNowPx = maxOf(imeNowPx, imeTargetNowPx, keyboardFullImePx)
            LaunchedEffect(imeNowPx, imeTargetNowPx) {
                if (fullImeNowPx > keyboardFullImePx) keyboardFullImePx = fullImeNowPx
            }
            // ROUND 4: while the keyboard is down the greeting still has to know how far the box has
            // moved because of attachments (270 px = 135 px of greeting travel at the owner's 390/778
            // ratio). Before any keyboard has opened there is no measured full height, so the owner's
            // 832 px keyboard is the reference; once the real keyboard is known that value is used.
            val greetingLiftPx = attachmentLift.value
            val greetingFullImePx = when {
                fullImeNowPx > 0 -> fullImeNowPx
                greetingLiftPx > 0f || attachments.isNotEmpty() -> GREETING_KEYBOARD_REFERENCE_PX
                else -> 0
            }
            // G1: THE SERIES AND WHERE IT COMES FROM. The idle INK top is 980 px and the open one-line
            // INK top is 590 px, so the travel is 390 px; the open step stays 33 px per extra line and the
            // closed step stays 66. The idle target is reached by the layout pad: the placement helper's
            // 844 px plus GREETING_IDLE_EXTRA_PAD_DP, and then the box sits GREETING_RING_INK_INSET_PX
            // below its own top so the INK - not the box - lands on the owner's y. Every other frame is a
            // pure translation from there.
            val contentTopDp = if (contentTopPx > 0f) contentTopPx / densityPx else 0f
            val greetingTopPadDp = com.gratis.app.ui.greetingTopPadDp(contentTopDp)
            val greetingPadDp = greetingTopPadDp + GREETING_IDLE_EXTRA_PAD_DP
            // THE LINE GLIDE (kept - the ONLY animation left in the greeting): adding or removing a
            // text line, or typing the first character, still glides on the owner's G2 curve. The two
            // floats are (lines - 1) and (has text ? lines - 1 : 0); the keyboard path below does not
            // involve them at all.
            val extraLinesFloat = (textLines - 1).coerceIn(0, COMPOSER_MAX_LINES - 1).toFloat()
            val textLineH = if (composerHasText) extraLinesFloat else 0f
            val lineGlideExtra = remember { Animatable(0f) }
            val lineGlideText = remember { Animatable(0f) }
            LaunchedEffect(extraLinesFloat) {
                if (lineGlideExtra.value != extraLinesFloat) {
                    lineGlideExtra.animateTo(
                        extraLinesFloat,
                        greetingLineMoveSpec(lineGlideExtra.value, extraLinesFloat),
                    )
                }
            }
            LaunchedEffect(textLineH) {
                if (lineGlideText.value != textLineH) {
                    lineGlideText.animateTo(textLineH, greetingLineMoveSpec(lineGlideText.value, textLineH))
                }
            }
            Column(
                // 52 dp of header band plus the 12 dp the empty state always cleared.
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = greetingPadDp.dp)
                    // L1: THE LOGO MUST NEVER BE SQUEEZED BY THE REMAINING HEIGHT. This Column is `weight(1f)`, so its
                    // height is the space the composer leaves; the ring is a `Canvas` with `size(76.06.dp)`, which
                    // respects the incoming max height, so as the card grew the ring was measured shorter and drew
                    // smaller in both directions. `unbounded = true` measures the ring and the greeting text at their own
                    // full size; the content is placed at the top and the translation below keeps it above the card.
                    .wrapContentHeight(align = androidx.compose.ui.Alignment.Top, unbounded = true)
                    // ROUND 3 (owner, 2026-12-23): ONE SOURCE OF TRUTH. The greeting's y is computed
                    // HERE, in the draw-time layer block, from the SAME live values that position the
                    // box in this frame: the live keyboard inset (the state imePadding reads in its
                    // layout pass), the height its animation is heading to, and the box's own morph
                    // progress the composer reported from this frame's layout. The draw pass runs
                    // after the box's layout, so the value is this frame's, and the box top and the
                    // greeting move together. No Animatable, no delay, no target state, no
                    // LaunchedEffect for the keyboard. (The only Animatable left is the line glide.)
                    .graphicsLayer {
                        val p = composerBoxTopProgress(
                            imePx = imeNowPx.toFloat(),
                            navPx = navNowPx.toFloat(),
                            fullImePx = greetingFullImePx.toFloat(),
                            morph = cardProgress,
                            lines = textLines,
                            hasText = composerHasText,
                            // ROUND 4: the SAME attachment lift that makes the box taller. 0 with no
                            // attachments, so the locked 980 / 590 keyboard series is unchanged.
                            attachmentLiftPx = greetingLiftPx,
                        )
                        val liftPx = greetingLiveLiftPx(p, lineGlideExtra.value, lineGlideText.value)
                        translationY = liftPx
                        // The floor fade is a safety net only: 1..7 lines never reach the 330 px floor.
                        val logoTopScreenDp = com.gratis.app.ui.GREETING_IDLE_LOGO_DP +
                            GREETING_IDLE_EXTRA_PAD_DP + liftPx / densityPx
                        alpha = com.gratis.app.ui.greetingSafetyAlpha(logoTopScreenDp)
                    },
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
            ) {
                // ---- v2 HOME, measured on v2-01-home-dark.jpg -----------------------------------
                // THIS is the home screen the app actually shows: the chat route renders ChatScreen,
                // and ChatScreen owns the empty state. The v2 reference has no ring and no "Code,
                // freely." - it has a clay mark, a question line, and a
                // "Free plan - Upgrade" pill, all centred.
                //
                // Measured, in dp: spark ink 41.0 x 41.4; question ink 22.1 tall; pill 145.9 x 35.9 at
                // y 503.1-538.6.
                //
                // (I edited HomeScreen.kt for two rounds before finding that nothing renders it on this
                // route - see the note there. The measurements were right; the file was not the one on
                // screen.)
                // THE OWNER'S OWN MARK AND GREETING, RESTORED (owner's order 2026-12-07).
                //
                // His words: "Keep my things don't add anything by yourself... put my things back into place
                // and remove yours."
                //
                // What belongs here, and what is here again: GratisRing() - HIS mark, an open ring with a gap
                // and a filled dot, written before I touched this project - and his greeting "Code, freely.".
                //
                // What I had put here instead, and have removed: first another product's eight-spoke mark and
                // their greeting, then a leaf I invented. Neither was his. His ring was in this file the whole
                // time, orphaned by me, and putting it back is the fix.
                GratisRing(
                    modifier = Modifier.testTag("greeting_logo")
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontFamily = SourceSerif, color = MaterialTheme.colorScheme.onBackground)) {
                            append("Code, ")
                        }
                        withStyle(SpanStyle(fontFamily = SourceSerif, fontStyle = FontStyle.Italic, color = GratisPalette.Accent)) {
                            append("freely.")
                        }
                    },
                    style = GreetingItalic,
                    modifier = Modifier
                        // G1: THE 49 px GAP. The spacer above stays exactly as it was; the letters move
                        // up by GREETING_LETTERS_LIFT_PX (94 - 49 = 45 px) so the visible gap from the
                        // ring's ink bottom to the glyph top comes out at the owner's 161 - 112.75 =
                        // 48.25 px. No ascent of the italic serif is guessed anywhere: today's measured
                        // 94 px is the whole baseline, and the delta is applied to it.
                        .offset(y = -GREETING_LETTERS_LIFT_DP.dp)
                        .testTag("home_greeting")
                )
                // NO "Free plan - Upgrade" PILL. The owner said plainly on 2026-12-06: "I don't need
                // the free plan upgrade text, my app is completely free." Quite right - a pill offering
                // an upgrade in an app with nothing to upgrade would be telling the person a lie about
                // their own app, which is worse than any missing pixel.
                //
                // The reference picture HAS that pill, so this screen will keep scoring lower than the
                // picture on that one element. That is the correct trade: the app must not advertise a
                // paid tier it does not have. The clay spark and the question above stay, because those
                // are the app's own identity.
                // The old "Code, freely." greeting is GONE, for two measured reasons and one honest one.
                //
                // MEASURED: v2-01-home-dark.jpg has no greeting. Between the question (ending 461.7 dp)
                // and the composer (starting 793.1 dp) the reference shows only the plan pill. And this
                // block is CENTRED, so the greeting's extra height pushed the whole block UP: our spark
                // measured y 349.2 dp against the reference's 381.1 - 31.9 dp too high - because the
                // greeting below it added height to a centred column.
                //
                // HONEST: an earlier comment here claimed "several tests depend on" the greeting tag.
                // I checked: no test references home_greeting. The claim was wrong and the greeting was
                // kept for a reason that did not exist.
                //
                // Removing it also means the empty state is now the v2 design honestly: a spark and a
                // question, with no pill (Gratis is free) and no greeting (the new design has none).
            }
        } else {
            // B6. The list keeps one scroll state so the screen knows whether it is at its end. Reference
            // 06 shows a 40 dp disc with a white arrow floating 24 dp above the composer card while the
            // list is not at its end, so the disc is drawn whenever the list can still scroll forward.
            val listScroll = rememberScrollState()
            // ROUND 9 ITEM 3 (owner, 2026-12-25): STAY AT THE BOTTOM WHEN THE BOX OR KEYBOARD GROWS.
            // The old follow effect was keyed only on message size/text/streaming, so the list followed
            // new words but NOT a taller composer (photo added) or the keyboard rising. Both shrink the
            // list viewport and raise maxValue; the old scroll position stayed put, the last reply slid
            // under the composer, and the arrow appeared. We now track the reader's intent (`followBottom`)
            // and react to maxValue changes too: a viewport change while following snaps to the new end
            // (so the last reply stays above the box on every height frame), while streamed content still
            // glides with animateScrollTo. A reader who scrolled up is never moved, and the arrow is shown
            // only when the reader is genuinely away from the end.
            val followDensity = LocalDensity.current
            val followSlackPx = with(followDensity) { 48.dp.toPx() }
            var followBottom by remember { mutableStateOf(false) }
            var autoFollowing by remember { mutableStateOf(false) }
            var listInitialized by remember { mutableStateOf(false) }
            var listLaidOut by remember { mutableStateOf(false) }
            var listMaxValue by remember { mutableStateOf(0) }
            var listContentKey by remember { mutableStateOf(0L) }
            // Position tracking: only a real value change updates "was the reader at the bottom?". A
            // viewport-only maxValue jump does not change value, so it cannot erase the intent before the
            // layout follower below has read it. Our own scrollTo/animateScrollTo is skipped via
            // `autoFollowing`, so a glide is never mistaken for a finger drag.
            LaunchedEffect(listScroll) {
                snapshotFlow { listScroll.value }.collect { value ->
                    if (!autoFollowing) {
                        followBottom = listScroll.maxValue == 0 ||
                            value >= listScroll.maxValue - followSlackPx
                    }
                }
            }
            // Layout + content follower. It waits for the first real layout (onGloballyPositioned) so an
            // existing chat opens at its top, exactly as before (B6's jump disc is still there); a chat
            // that already fits, or one the reader has scrolled to the end of, follows every later growth.
            LaunchedEffect(listScroll) {
                snapshotFlow {
                    ChatListSnapshot(
                        laidOut = listLaidOut,
                        max = listScroll.maxValue,
                        messageCount = messages.size,
                        lastLength = messages.lastOrNull()?.text?.length ?: 0,
                    )
                }.collect { snap ->
                    if (!snap.laidOut) return@collect
                    val contentKey = (snap.messageCount.toLong() shl 32) or snap.lastLength.toLong()
                    if (!listInitialized) {
                        listInitialized = true
                        listMaxValue = snap.max
                        listContentKey = contentKey
                        followBottom = snap.max == 0 || listScroll.value >= snap.max - followSlackPx
                        return@collect
                    }
                    val contentChanged = contentKey != listContentKey
                    // A streamed-content growth keeps the OLD follow rule (only when the list was already
                    // taller than the window and at its end), so a new/short chat does not start yanking
                    // its list during a reply; a layout growth (composer/photo/keyboard) follows whenever
                    // the reader was at the bottom, including a short list that fit before.
                    val wasAtEnd = if (contentChanged) {
                        followBottom && listMaxValue > 0 &&
                            listScroll.value >= listMaxValue - followSlackPx
                    } else {
                        followBottom
                    }
                    if (snap.max > listMaxValue && wasAtEnd) {
                        autoFollowing = true
                        var completed = false
                        try {
                            if (contentChanged) {
                                // GLIDE, DO NOT SNAP. This is the streamed-reply case: each new word
                                // nudges the list and it eases after it. A long animation would fall behind
                                // a fast stream and fight the next chunk, so it is kept short (rule 56).
                                listScroll.animateScrollTo(snap.max)
                            } else {
                                // A height change (photo added, composer growing, keyboard opening or
                                // closing) is not new text; snap to the new end so the last reply is never
                                // left behind the composer for a whole frame.
                                listScroll.scrollTo(snap.max)
                            }
                            completed = true
                        } catch (cancelled: CancellationException) {
                            // A finger drag wins over the follow: keep where the reader actually is.
                            followBottom = listScroll.value >= listScroll.maxValue - followSlackPx
                        } finally {
                            autoFollowing = false
                            if (completed) followBottom = true
                        }
                    } else if (snap.max > listMaxValue) {
                        // The list was not followed (scrolled up, or streamed content in a chat that was
                        // not already at its end). Refresh the intent from the real geometry so a later
                        // layout change cannot mistake the old position for "at the bottom".
                        followBottom = listScroll.value >= snap.max - followSlackPx
                    }
                    listMaxValue = snap.max
                    listContentKey = contentKey
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { listLaidOut = true }
            ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(listScroll).testTag("chat_list"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // C3: the header band is 52 dp and the 12 dp gap the first bubble always had, so the
                // first message still starts where it used to while everything scrolled passes under
                // the band and through its fade.
                Spacer(modifier = Modifier.height(ListTopPadDp))
                messages.forEachIndexed { index, message ->
                    MessageBubble(
                        message = message,
                        attachmentStore = attachmentStore,
                        isLastMessage = index == messages.lastIndex,
                        replyStillStreaming = streaming,
                        onReadAloud = { voice.speak(message.text) },
                        onCopy = { clipboard.setText(AnnotatedString(message.text)) },
                        onCopyCode = { clipboard.setText(AnnotatedString(it)) },
                        onShare = {
                            val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, message.text)
                            }
                            context.startActivity(android.content.Intent.createChooser(share, "Share message"))
                        },
                        onEdit = {
                            // Editing restarts the conversation at this message, which deletes the
                            // reply that may still be streaming. Stop that stream first so it cannot
                            // keep writing into a message that no longer exists.
                            request?.cancel()
                            request = null
                            streaming = false
                            chatId?.let { currentId ->
                                repository.removeFromMessage(currentId, message.id)
                                messages = repository.get(currentId)?.messages.orEmpty()
                                draft = message.text
                                onChanged()
                            }
                        },
                        onRetry = {
                            // Retry also deletes the replies after the last user message, so the live
                            // stream is stopped here for the same reason as in onEdit above.
                            request?.cancel()
                            request = null
                            streaming = false
                            chatId?.let { currentId ->
                                val messageIndex = messages.indexOfFirst { it.id == message.id }
                                val lastUser = messages.take(messageIndex.coerceAtLeast(0)).lastOrNull { it.role == "user" }
                                if (lastUser != null) {
                                    repository.removeMessagesAfter(currentId, lastUser.id)
                                    messages = repository.get(currentId)?.messages.orEmpty()
                                    send(reuseLastUser = true)
                                }
                            }
                        },
                        onFeedback = { value ->
                            chatId?.let { currentId ->
                                repository.setMessageFeedback(currentId, message.id, value)
                                messages = repository.get(currentId)?.messages.orEmpty()
                                onChanged()
                            }
                        },
                        onPreviewAttachment = { attachment -> openPreview(messagePreview(attachment)) },
                        videoFrameLoader = sentVideoFrameLoader,
                    )
                }
                // Reference 32 puts the offline notice directly under the last message, inside the
                // scrolling list, so it scrolls with the conversation rather than floating over it. The
                // component decides for itself whether to draw: it reads Android's real network state and
                // renders nothing while the device is online.
                OfflineBanner(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)
                )
            }
            if (!followBottom && listScroll.canScrollForward) {
                ScrollToBottomButton(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    onClick = { listScroll.dispatchRawDelta((listScroll.maxValue - listScroll.value).toFloat()) }
                )
            }
            }
        }
        // ROUND 12 ITEM 2 (owner, 2026-12-27): A FILE ERROR IS ITS OWN LINE.
        // It names the file problem, it never shows "Add or check a provider key in Settings.", it has no
        // Try again button (the message was never sent), and it clears on the next pick or when the user
        // types (see the onTextChanged callback on VoiceComposer and addPickedUris / the picker callbacks).
        if (fileError.isNotBlank()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(
                    fileError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("file_error"),
                )
            }
        }
        // The provider/key error keeps its exact old look: the error line, the "Add or check a provider key
        // in Settings." line and Try again. ONLY this block (a real key or provider failure from the send
        // path) can draw the provider-key line.
        if (error.isNotBlank()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Add or check a provider key in Settings.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("provider_key_hint"),
                    )
                }
                if (messages.any { it.role == "user" }) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            chatId?.let { currentId ->
                                val lastUser = messages.lastOrNull { it.role == "user" }
                                if (lastUser != null) {
                                    repository.removeMessagesAfter(currentId, lastUser.id)
                                    messages = repository.get(currentId)?.messages.orEmpty()
                                    error = ""
                                    send(reuseLastUser = true)
                                }
                            }
                        },
                        modifier = Modifier.testTag("retry_failed_send")
                    ) { Text("Try again") }
                }
            }
        }
        // ROUND 4: the model pill and the + open the NEW shared sheets (ModelMenuSheet / AddToChatMenu,
        // both fresh files; the old legacy ModelPickerSheet stays with the dead legacy composer and its
        // old tests). Opening either sheet closes the keyboard first: the field lets go of focus and the
        // IME hides, while the sheet slides up over a 60 percent black scrim.
        var showModelMenu by remember { mutableStateOf(false) }
        var showAddMenu by remember { mutableStateOf(false) }
        var modelMenuRevision by remember { mutableStateOf(0) }
        val modelOption = com.gratis.app.data.ProviderCatalog.modelOption(
            preferences.selectedProvider(), preferences.selectedModel()
        )
        val modelLabel = remember(modelMenuRevision) {
            (modelOption?.displayName ?: preferences.selectedModel()) + " " +
                preferences.effort().replaceFirstChar { it.uppercase() }
        }
        VoiceComposer(
            modelLabel = modelLabel,
            onModelClick = {
                focusManager.clearFocus(force = true)
                showModelMenu = true
            },
            onProgress = { cardProgress = it },
            onTextLines = { textLines = it },
            onHasText = { composerHasText = it },
            // ROUND 12 ITEM 2: typing clears a file error (and a stale provider-key error) at once,
            // even if the field already had text.
            onTextChanged = { if (fileError.isNotBlank() || error.isNotBlank()) { fileError = ""; error = "" } },
            // THE KEYBOARD MUST LIFT THE BOX. The app draws edge to edge (targetSdk 35), so the window is
            // not resized when the keyboard opens: without this padding the bar stayed behind it.
            // The bar must sit ABOVE the gesture bar (edge-to-edge) and above the keyboard.
            // NOTHING HERE. The composer owns the one bottom offset (max of the keyboard and the
            // gesture bar) inside VoiceComposer; a second padding here is what made the two fight.
            modifier = Modifier,
            streaming = streaming,
            onStop = {
                request?.cancel()
                request = null
                approvalAction = null
                approvalMessage = ""
                streaming = false
            },
            onSend = { text ->
                // The composer owns its own field; the chat's send path still reads the draft state.
                draft = text
                send()
            },
            // ROUND 21 ITEM 2: the composer reads the SAME live per-frame IME inset as the page/greeting
            // (WindowInsets.ime current value; a test may state it) instead of a separate imePadding()
            // path, so the box follows the keyboard on every frame and cannot lag then jump.
            imeOverridePx = liveImeNowPx,
            // ROUND 4: the attachment row and its one lift value.
            attachments = attachments,
            enteringFileId = enteringFileId,
            attachmentLiftPx = attachmentLift.value,
            attachmentRemoval = attachmentRemoval,
            onAddClick = {
                focusManager.clearFocus(force = true)
                showAddMenu = true
            },
            onRemoveAttachment = { removeAttachment(it) },
            onPreviewAttachment = { openPreview(boxPreview(it)) },
            focusRequestToken = focusRequestToken,
        )
        if (showModelMenu) {
            ModelMenuSheet(
                preferences = preferences,
                onDismiss = { showModelMenu = false },
                onSelectionChanged = { modelMenuRevision++ },
            )
        }
        if (showAddMenu) {
            AddToChatMenu(
                webSearchEnabled = webSearchEnabled,
                onWebSearchChange = { enabled ->
                    webSearchEnabled = enabled
                    preferences.setWebSearchEnabled(enabled)
                },
                projectName = currentProjectName,
                projects = projectChoices,
                onSelectProject = { chosen ->
                    val current = chatId
                    if (current != null) {
                        repository.assignProject(current, chosen)
                    } else {
                        pendingProjectId = chosen
                    }
                    projectTick++
                    onChanged()
                },
                onDismiss = { showAddMenu = false },
                // ROUND 16 ITEM D: "+ New project" created the project; also make it this chat's project
                // so the "Add to project" row shows its name when the main page comes back.
                onCreateProject = { name ->
                    runCatching {
                        val created = projectRepository.create(name)
                        val current = chatId
                        if (current != null) repository.assignProject(current, created.id) else pendingProjectId = created.id
                        projectTick++
                        onChanged()
                    }
                },
                onTakePhoto = { launchCamera() },
                onPickImage = {
                    // ROUND 10 ITEM 4: the Photos tile opens the system picker for images AND videos,
                    // multiple selection. ROUND 12 ITEM 2: a new pick clears the previous file error.
                    fileError = ""
                    mediaPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                onPickFile = { filePicker.launch(arrayOf(ANY_FILE_MIME)) },
                onRecordVideo = { launchVideo() },
            )
        }

    }
    // E (2026-12-23): THE BOTTOM DOCK. It sits in the 232 px below the resting box (its top is the box's
    // bottom, 2168 px), slides down with the keyboard by the box's own lift and is off-screen while the
    // keyboard is open. "Chats" is the selected row on the chat screen.
    if (showDock) {
        val dockLiftPx = composerDockLiftPx(imeNowPx, navNowPx)
        ChatBottomDock(
            selected = "chats",
            onSelect = onOpenDestination,
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .graphicsLayer { translationY = dockLiftPx },
        )
    }
    // ROUND 8: only when there is no activity-level image host (tests rendering ChatScreen alone) does
    // this screen draw its own top-of-screen fallback overlay, above the dock and composer.
    if (externalImagePreviewHost == null) {
        ImagePreviewHostOverlay(localImagePreviewHost)
    }
    }
}

/**
 * ROUND 5 ITEM 3/4: the attachments that went with a sent user message. They are read back from the
 * private store on the device (the bytes live only there). The row is the same 264 px square tiles as the
 * box (radius 44 px, 33 px gaps) and scrolls sideways; it is drawn RIGHT-ALIGNED ABOVE the text bubble
 * and, when the message has no text, there is no bubble at all. Old single-image messages keep their old
 * in-bubble image (message.attachments is empty for them).
 */
@Composable
private fun MessageAttachmentsRow(
    attachments: List<com.gratis.app.data.ChatMessageAttachment>,
    attachmentStore: ChatAttachmentStore,
    modifier: Modifier = Modifier,
    onPreview: (com.gratis.app.data.ChatMessageAttachment) -> Unit = {},
    // ROUND 11 ITEM 3: reads a sent video's first frame (the real MediaMetadataRetriever in the app, the
    // JVM test seam in tests). Called off the main thread below.
    videoFrameLoader: ((com.gratis.app.data.ChatMessageAttachment) -> ImageBitmap?)? = null,
) {
    val tileDp = composerDpFromPx(AttachmentMotion.TILE_PX).dp
    val gapDp = composerDpFromPx(AttachmentMotion.TILE_GAP_PX).dp
    val radiusDp = composerDpFromPx(AttachmentMotion.TILE_RADIUS_PX).dp
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .testTag("message_attachments_row"),
        horizontalArrangement = Arrangement.spacedBy(gapDp),
    ) {
        attachments.forEachIndexed { index, attachment ->
            val isImage = attachment.kind == com.gratis.app.data.ChatMessageAttachment.KIND_IMAGE
            val isVideo = attachment.kind == com.gratis.app.data.ChatMessageAttachment.KIND_VIDEO
            // ROUND 12 ITEM 1: a sent image is the kept ORIGINAL (which may be 12 MB+). It is decoded
            // SAMPLED from its private file, so the old 5 MB read cap cannot hide a normal photo.
            val imageBitmap = remember(attachment.path, isImage) {
                if (!isImage) null else attachmentStore.readBitmap(attachment.path)?.asImageBitmap()
            }
            // ROUND 11 ITEM 3: THE SENT VIDEO'S FIRST FRAME. It is read off the main thread (the JVM
            // tests state it through the seam). While it is read a thin spinner shows; if it cannot be
            // decoded, our own muted play glyph is drawn — never the old grey "Video 0:20" card.
            // ROUND 12 ITEM 1: the video is kept BY REFERENCE. If its original is deleted or the access
            // grant is gone, the message STAYS and the tile says "Video no longer available"; never a
            // crash and never a silent removal.
            var videoFrame by remember(attachment.uri, attachment.path, isVideo) { mutableStateOf<ImageBitmap?>(null) }
            var videoFrameLoading by remember(attachment.uri, attachment.path, isVideo) { mutableStateOf(isVideo) }
            var videoUnavailable by remember(attachment.uri, attachment.path, isVideo) { mutableStateOf(false) }
            LaunchedEffect(attachment.uri, attachment.path, isVideo) {
                if (isVideo) {
                    val readable = withContext(Dispatchers.IO) {
                        val ref = attachment.uri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        when {
                            ref != null -> attachmentStore.uriAccessible(ref)
                            attachment.path.isNotBlank() -> attachmentStore.fileFor(attachment.path) != null
                            else -> false
                        }
                    }
                    if (!readable) {
                        videoUnavailable = true
                        videoFrameLoading = false
                    } else {
                        videoFrame = withContext(Dispatchers.IO) { videoFrameLoader?.invoke(attachment) }
                        videoFrameLoading = false
                    }
                }
            }
            val bitmap = if (isVideo) videoFrame else imageBitmap
            val durationLabel = if (isVideo && !videoUnavailable) {
                attachment.durationMs?.let { AttachmentMotion.formatDuration(it) }
            } else null
            // ROUND 6: an IMAGE thumbnail shows a short grey press circle for ~60 ms, then the preview
            // cross-fades in. Video and file previews open at once.
            var pressCircle by remember(attachment.path) { mutableStateOf(false) }
            // ROUND 18 ITEM 2: pressing a sent FILE card lights it grey (same as the composer's card).
            val fileInteraction = remember { MutableInteractionSource() }
            val filePressed by fileInteraction.collectIsPressedAsState()
            val tapScope = rememberCoroutineScope()
            fun previewTap() {
                if (pressCircle) return
                // A video that is no longer available stays a message; tapping it does nothing (the tile
                // itself says why). It never opens an empty preview and never removes the message.
                if (isVideo && videoUnavailable) return
                if (isImage) {
                    pressCircle = true
                    tapScope.launch {
                        delay(60)
                        pressCircle = false
                        onPreview(attachment)
                    }
                } else {
                    onPreview(attachment)
                }
            }
            // ROUND 18 ITEM 2: the sent FILE card is transparent behind (its own face draws the 2 px
            // border and the press-grey); image and video tiles keep their grey backing.
            val isFile = attachment.kind == com.gratis.app.data.ChatMessageAttachment.KIND_FILE
            Box(
                modifier = Modifier
                    .size(tileDp)
                    .then(if (isFile) Modifier else Modifier.clip(RoundedCornerShape(radiusDp)).background(Color(0xFF2A2A2A)))
                    // ROUND 5 ITEM 4: a sent thumbnail previews on tap; a video opens the video preview.
                    .then(
                        if (isFile) {
                            Modifier.clickable(
                                interactionSource = fileInteraction,
                                indication = null,
                                onClick = { previewTap() },
                            )
                        } else {
                            Modifier.gratisTap(onClick = { previewTap() })
                        }
                    )
                    .testTag("message_attachment_$index"),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    // ROUND 12 ITEM 1: the original is gone or its access was lost - keep the message and
                    // say exactly that, in the same tile.
                    isVideo && videoUnavailable -> Text(
                        "Video no longer available",
                        color = Color(0xFFA5A5A0),
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("message_attachment_unavailable_$index"),
                    )
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = attachment.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("message_attachment_frame_$index"),
                    )
                    isVideo && videoFrameLoading -> SentVideoSpinner(
                        Modifier
                            .size(composerDpFromPx(44f).dp)
                            .testTag("message_attachment_spinner_$index"),
                    )
                    isVideo -> {
                        // Decode failed: our own muted play glyph only (no text fallback card).
                        Canvas(Modifier.size(30.dp)) {
                            val w = size.width
                            val h = size.height
                            val path = Path().apply {
                                moveTo(w * 0.20f, h * 0.10f)
                                lineTo(w * 0.86f, h * 0.50f)
                                lineTo(w * 0.20f, h * 0.90f)
                                close()
                            }
                            drawPath(path, Color(0xFFF0F0EE).copy(alpha = 0.85f))
                        }
                    }
                    // ROUND 18 ITEM 2 (owner, 2026-12-28): THE SENT FILE CARD IS THE COMPOSER'S FILE CARD
                    // WITHOUT THE X - same 264 x 264 face, 48 px corners, 2 px #555 border, no fill (grey
                    // while pressed), the 83 x 59 rounded-rectangle type badge at 21/20 and the LEFT
                    // aligned 13.5 sp name at 22 px / y=90 (3 lines, no extension). The type badge now
                    // reads the file's EXTENSION ("MD" for notes.md) - the old mime-derived label showed
                    // "MARKDO" for text/markdown.
                    else -> {
                        val type = attachment.name.substringAfterLast('.', "").uppercase().take(5)
                            .ifBlank { attachment.mimeType.substringAfter('/', "").uppercase().take(5) }
                        FileCardFace(
                            name = attachment.name,
                            type = type,
                            badgeTag = "message_attachment_badge_$index",
                            nameTag = "message_attachment_name_$index",
                            pressed = filePressed,
                        )
                    }
                }
                // ROUND 11 ITEM 3: the duration chip bottom-left, the SAME 86 x 52 chip, 16 px corners and
                // 22 px insets as the composer's video tile.
                if (isVideo && durationLabel != null && !videoUnavailable) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset(
                                x = composerDpFromPx(AttachmentMotion.DURATION_CHIP_INSET_PX).dp,
                                y = composerDpFromPx(-AttachmentMotion.DURATION_CHIP_INSET_PX).dp,
                            )
                            .size(
                                width = composerDpFromPx(AttachmentMotion.DURATION_CHIP_W_PX).dp,
                                height = composerDpFromPx(AttachmentMotion.DURATION_CHIP_H_PX).dp,
                            )
                            .clip(RoundedCornerShape(composerDpFromPx(16f).dp))
                            .background(Color(0xCC111111))
                            .testTag("message_attachment_duration_$index"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            durationLabel,
                            color = Color(0xFFF0F0EE),
                            fontFamily = InterTight,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            maxLines = 1,
                            modifier = Modifier.testTag("message_attachment_duration_text_$index"),
                        )
                    }
                }
                if (pressCircle) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(composerDpFromPx(96f).dp)
                                .background(ImagePreviewPressGrey, CircleShape)
                                .testTag("preview_press_circle"),
                        )
                    }
                }
            }
        }
    }
}

/**
 * ROUND 11 ITEM 3: a thin white ring spinner while a sent video's first frame is being read off the
 * main thread. Same ring language as the composer's loading spinner.
 */
@Composable
private fun SentVideoSpinner(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "sent video spinner")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "sent video spinner angle",
    )
    Canvas(modifier) {
        val stroke = size.minDimension * 0.10f
        drawArc(
            color = Color.White,
            startAngle = angle,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * The small clay bar that blinks after the last word while a reply is still arriving.
 *
 * WHY THIS EXISTS: a streamed answer that simply grows is hard to read as "in progress" - it looks like a
 * paragraph that changed. The reference shows the same trick and it is the cheapest, clearest signal that
 * the app is still working, so the owner is never left wondering whether the reply has finished.
 *
 * MOTION (rules 51/56): a smooth alpha fade rather than a hard on/off blink, cycling inside the 120-220 ms
 * family the rest of the app uses, and it is skipped entirely when the system asks for reduced motion -
 * a flashing mark is exactly the kind of thing that setting exists for.
 *
 * It is deliberately tiny: 2.5 dp wide by 15 dp tall, clay, aligned to the baseline of the text it follows,
 * so it reads as a caret rather than a block.
 */
@Composable
private fun StreamingCursor() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val alpha = if (reduceMotion) {
        1f
    } else {
        val infinite = rememberInfiniteTransition(label = "streaming cursor")
        val animated by infinite.animateFloat(
            initialValue = 1f,
            targetValue = 0.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "streaming cursor alpha"
        )
        animated
    }
    Box(
        modifier = Modifier
            .padding(start = 2.dp, top = 3.dp)
            .size(width = 2.5.dp, height = 15.dp)
            .alpha(alpha)
            .background(GratisPalette.Accent, androidx.compose.foundation.shape.RoundedCornerShape(1.dp))
            .testTag("streaming_cursor")
    )
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun MessageBubble(
    message: ChatMessageRecord,
    attachmentStore: ChatAttachmentStore,
    isLastMessage: Boolean,
    replyStillStreaming: Boolean,
    onReadAloud: () -> Unit,
    onCopy: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onRetry: () -> Unit,
    onFeedback: (String) -> Unit,
    onPreviewAttachment: (com.gratis.app.data.ChatMessageAttachment) -> Unit = {},
    // ROUND 11 ITEM 3: reads a sent video's first frame (real decoder in the app; the JVM test seam).
    videoFrameLoader: ((com.gratis.app.data.ChatMessageAttachment) -> ImageBitmap?)? = null,
) {
    val user = message.role == "user"
    var actionsExpanded by remember(message.id) { mutableStateOf(false) }
    // B4. Reference 04 is a reply that is still arriving: it carries NO action row. Reference 05 is a
    // finished reply: it carries the six grey glyphs and, under the LAST reply only, the small line that
    // says the model can be wrong. Both facts are decided here rather than by the text being non-blank,
    // which is what showed a row over a half-written answer before.
    val replyFinished = !user && !(isLastMessage && replyStillStreaming)
    Column(modifier = Modifier.fillMaxWidth()) {
      // ROUND 5 ITEM 3: a sent message's attachments sit right-aligned ABOVE the text bubble; with no
      // text there is no bubble at all (the attachments are the whole message).
      if (user && message.attachments.isNotEmpty()) {
          Row(
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
              horizontalArrangement = Arrangement.End
          ) {
              MessageAttachmentsRow(
                  attachments = message.attachments,
                  attachmentStore = attachmentStore,
                  onPreview = onPreviewAttachment,
                  modifier = Modifier.widthIn(max = 360.dp),
                  videoFrameLoader = videoFrameLoader,
              )
          }
      }
      if (message.text.isNotEmpty() || message.attachments.isEmpty()) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = if (user) Arrangement.End else Arrangement.Start
      ) {
        Column(
            modifier = Modifier
                // B2. Reference 05: the bubble is 186.21 dp wide, 49.37 dp tall, wraps its text instead of
                // filling the screen (the old 0.85 of the 360 dp column is 306 dp), and its RIGHT edge sits
                // 8.07 dp from the screen edge while this column is inset 16 dp, so it is nudged 8 dp out.
                // MEASURED 2026-12-06 with card-box.mjs, both sides the same way. The 190 dp cap came
                // from the older 05 picture's 186.21 dp bubble, but NO reference bubble is that narrow:
                //   05-reply-done   bubble 203.3 dp (short line, content-driven)
                //   v2-03-chat      bubble 319.4 dp (longer line, content-driven)
                // A cap below both cuts every real message short. 352 dp is the column's own available
                // width (392 - 16 - 16 padding - 4 - 4 reply inset), so it only stops a bubble overflowing
                // and never narrows a short one: widthIn caps, it does not stretch.
                // ITEM 6 (owner, 2026-12-23): the user's bubble right edge is x = 1035 px, the same
                // 16 dp inset the header's right pill uses (1080 - 44 = 1036 px, last painted column
                // 1035). The page's own 16 dp inset is this screen's horizontal padding, so the user
                // bubble carries NO extra end padding; the reply keeps its 4 dp reply inset. The cap is
                // the whole 16..376 dp column (360 dp) so a full-width user bubble also ends on 1035.
                .then(if (user) Modifier.widthIn(max = 360.dp) else Modifier.fillMaxWidth())
                // A reply is inset 4 dp inside the screen's own 16 dp column, which puts reply TEXT at
                // the measured 20.0 dp. But the CODE CARD inherited only the left side of that, so its
                // fill ran x 20.0-375.7 - a 16.0 dp right inset against the reference's 20.0. MEASURED on
                // 06-code-block-dark.jpg at three separate rows: the card fill is x 20.0-371.7, i.e. 20.0
                // dp on BOTH sides. The end padding makes both sides agree.
                .then(
                    // DECIDED 2026-12-06 (AGENTS.md rule 45): the bubble's RIGHT margin follows the
                    // NEWEST picture. The two references disagree here:
                    //   05-reply-done : bubble right edge leaves 8.7 dp to the screen edge
                    //   v2-03-chat    : bubble right edge leaves 20.3 dp
                    // Ours reproduced the older behaviour with an 8 dp outward offset (16 - 8 = 8.7-ish).
                    // The newest design pulls the bubble in to the same 20 dp margin every other element
                    // in that picture uses. Removing the offset gives 16 + 4 = 20 dp, and the bubble stays
                    // right-aligned with its width driven by its own text.
                    //
                    // The same 4 dp inset is applied to BOTH sides, which is also what fixed the code
                    // card: MEASURED on 06 at three separate rows, the card fill is x 20.0-371.7, i.e.
                    // 20.0 dp on both sides.
                    Modifier.padding(start = 4.dp, end = if (user) 0.dp else 4.dp)
                )
                .then(
                    if (user) {
                        // ITEM 6 (owner, 2026-12-23): the user's own bubble is DARK BLUE #1C2B40 and
                        // FULLY ROUNDED (a pill: the corner radius is half the bubble's height, so a
                        // one-word bubble is a 132 px circle). See COMPOSER_DONE.md, round 2 item 6 -
                        // the owner's own two numbers replace the old grey #2C2C2A and 11 dp radius.
                        Modifier
                            .defaultMinSize(
                                minWidth = UserBubbleMinSizeDp.dp,
                                minHeight = UserBubbleMinSizeDp.dp,
                            )
                            .background(GratisPalette.UserBubbleBlue, RoundedCornerShape(percent = 50))
                    } else {
                        Modifier
                    }
                )
                // Rule 51: animated like every other tap. This used indication = null, so pressing a
                // message bubble showed nothing.
                .gratisCombinedTap(
                    onClick = { if (user) actionsExpanded = !actionsExpanded },
                    onLongClick = { actionsExpanded = true }
                )
                // B2. The horizontal 12.5 dp is the reference's 12.80 dp text inset. The vertical 15.5 dp is
                // solved from the reference's 49.37 dp height: one line of this token occupies 18.19 dp, so
                // 2 x 15.5 + 18.19 = 49.19 dp, and the ink then sits 18.6 dp below the top, where reference 05
                // measures 18.96 dp.
                // ITEM 6: the user bubble's inner padding. `defaultMinSize` (48 dp = 132 px) plus these
                // 14.5 dp pads make a one-line bubble exactly 48 dp tall - the owner's 132 px circle -
                // while the horizontal 12.5 dp keeps the reply's 12.5 dp text inset unchanged.
                .padding(
                    start = if (user) 12.5.dp else 0.dp,
                    end = if (user) 12.5.dp else 0.dp,
                    top = if (user) 14.5.dp else 0.dp,
                    bottom = if (user) 14.5.dp else 0.dp
                )
                .testTag("message_${message.role}")
        ) {
            // ROUND 5 ITEM 3: new messages draw their attachments in the right-aligned row above the
            // bubble, so the bubble holds ONLY the text. Old single-image messages (empty attachments)
            // keep this exact in-bubble image path.
            val image = remember(message.attachmentPath, message.attachments.isEmpty()) {
                if (message.attachments.isNotEmpty()) null
                else attachmentStore.readBitmap(message.attachmentPath)?.asImageBitmap()
            }
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = "Attached image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).testTag("message_attachment_image")
                )
            }
            if (message.text.isNotEmpty()) {
                if (user) {
                    // Reference 05: the user's own words are SANS inside the bubble, unlike the serif reply.
                    Text(
                        text = message.text,
                        style = UserBubbleText,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("message_user_text")
                    )
                } else {
                    // Reference 07: the reply text is selectable, so a reader can take PART of it instead of
                    // the whole message. This wraps ONLY the reply text, never the bubble: the attachment, the
                    // action row and the disclaimer sit outside it and keep their own gestures untouched.
                    //
                    // THE GESTURE LAYERING IS THE WHOLE RISK HERE, so it is written down rather than left to
                    // chance. The bubble opens the action bar through gratisCombinedTap(onLongClick = ...),
                    // and SelectionContainer ALSO arms a long-press timer, so both see the same finger down.
                    // What follows was read out of Compose 1.7.5's own sources, not assumed:
                    //   - Main-pass dispatch is DESCENDANT first, so each of the two arms its own long-press
                    //     timeout without the other having consumed anything yet.
                    //   - A STILL press consumes nothing. SelectionContainer consumes only inside its drag,
                    //     once past touch slop; the bubble consumes only on up. So both timers stay armed and
                    //     both are expected to fire, which is exactly reference 07: the clay band over the
                    //     reply and the floating bar above it, on screen at the same time.
                    //   - A press that holds and then DRAGS past slop is the one case the selection takes
                    //     from the bar: the drag consumes, and the bar treats a consumed change as a
                    //     cancellation. That is the intended trade - the drag is the selection gesture - and
                    //     it costs nothing, because a still long press still opens the bar.
                    // The bar is ALSO reachable where there is no selectable at all: the action row, the
                    // disclaimer, an attachment, and the user bubble's own padding. Those are outside this
                    // container by construction, so no later change to the text gestures can strand them.
                    // ALL OF THE ABOVE IS UNPROVEN HERE: there is no JDK on this device, so the arbitration
                    // cannot be run, only read. CI settles it - PhoneScreenshotTest and ChatScreenshotTest
                    // long-press the REPLY with real pointer input and assert the bar is displayed, so if the
                    // selection ever does swallow the bar, CI fails loudly instead of shipping a dead bar
                    // that would break the whole of screen 07.
                    //
                    // THE COLOURS ARE MEASURED, NOT LEFT AT COMPOSE'S DEFAULT. Stock selection is #4286F4
                    // blue; reference 07 measures a clay-brown band #643C2F with #DA7853 handles, and both
                    // are already named tokens in the palette, so no colour number is written here.
                    //
                    // WHY THE HANDLE TOKEN AT 40 % AND NOT THE WASH TOKEN OPAQUE, measured both ways rather
                    // than picked: #DA7853 at 40 % over the reference's own #151515 page composites to
                    // #643D2E, which is the measured #643C2F within JPEG noise (1/255 on two channels). So
                    // the alpha reproduces the dark reference exactly. The alternative - the #643C2F token
                    // painted opaque - is ALSO exact on dark, but collapses in the LIGHT theme: it would
                    // paint #643C2F behind the light theme's #121210 reply ink, a contrast of 1.99, i.e.
                    // selected text nobody can read. At 40 % over the light #F9F9F7 page it becomes
                    // #EDC5B5 and the same ink reads at 11.84. Two candidates fit the dark picture; only one
                    // survives the light one, so it wins (AGENTS.md rule 45). Compose's own TextSelectionColors
                    // KDoc asks for "typically 0.4f" for this reason.
                    // WHERE THE PROVIDER SITS MATTERS, and reading SelectionContainer.kt is what showed it:
                    // the two SelectionHandle composables are siblings of the `children` lambda, composed
                    // inside SelectionContainer's own SimpleLayout. A provider placed INSIDE the lambda
                    // would recolour the text wash but leave the handles at Compose's default blue. So the
                    // provider wraps SelectionContainer from the OUTSIDE, which is the only placement that
                    // reaches both the wash (read by Text via LocalTextSelectionColors) and the handles
                    // (read by SelectionHandle via the same composition local).
                    CompositionLocalProvider(
                        LocalTextSelectionColors provides TextSelectionColors(
                            handleColor = GratisPalette.SelectionHandle,
                            backgroundColor = GratisPalette.SelectionHandle.copy(alpha = 0.4f)
                        )
                    ) {
                        // MEASURED ON THE OWNER'S 2026-12-17 PICTURE (1080x2400, 2.7551 px/dp):
                        // a normal reply paragraph starts at x 115 px = 41.7 dp, while the action row
                        // stays at 63 px = 22.9 dp and the disclaimer at 58 px = 21.1 dp. So the TEXT
                        // column is inset an extra 21 dp on the left and ~7 dp on the right (wrap edge
                        // ~370 dp); the row and the notice below it are NOT part of that inset. The
                        // existing 4 dp bubble inset plus 21 = 41 dp, and 4 + 7 = 11 from the 392 edge
                        // leaves the text ending at 371 dp.
                        SelectionContainer(
                            modifier = Modifier
                                .padding(start = 21.dp, end = 7.dp)
                                .testTag("reply_selectable")
                        ) {
                            MarkdownContent(message.text, onCopyCode = onCopyCode)
                        }
                    }
                    // THE TYPING CURSOR. While the reply is still arriving, a small clay bar blinks after
                    // the last word - this is the single detail that makes a streaming answer read as
                    // "being written" rather than "a paragraph that grew". It is drawn OUTSIDE the
                    // SelectionContainer so it is never selectable text and never enters a copy.
                    //
                    // It fades rather than snaps (rule 51/56): an infinite, smooth alpha cycle at the
                    // reference's own rhythm, and it is skipped entirely when the system asks for reduced
                    // motion, so nobody gets a flashing mark they asked not to see.
                    if (message.text.isNotBlank() && isLastMessage && replyStillStreaming) {
                        StreamingCursor()
                    }
                }
                if (message.text.isNotBlank()) {
                    if (user) {
                        if (actionsExpanded) {
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                ActionGlyph("message_copy", com.gratis.app.R.drawable.ic_copy, "Copy message", onCopy)
                                ActionGlyph("message_edit", com.gratis.app.R.drawable.ic_edit, "Edit message", onEdit)
                            }
                        }
                    } else if (replyFinished) {
                        ReplyActionRow(
                            message = message,
                            onCopy = onCopy,
                            onReadAloud = onReadAloud,
                            onShare = onShare,
                            onRetry = onRetry,
                            onFeedback = onFeedback
                        )
                        if (isLastMessage) {
                            // Reference 05: the ink sits 35.87 dp below the action row's ink, at the same 20.69 dp left
                            // edge as the reply, in #7E7D79 with 10.89 dp of ink, which is 13 sp.
                            // MEASURED on our own capture: 33 dp of padding produced a 38.11 dp ink gap, so
                            // this Text's line box puts the glyph ink 5.1 dp lower than the padding does. 31
                            // dp of padding lands the ink gap on the reference's 35.9 dp.
                            Text(
                                text = "Gratis is AI and can make mistakes.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = com.gratis.app.ui.theme.InterTight,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                ),
                                color = GratisPalette.DisclaimerInk,
                                modifier = Modifier.padding(top = 31.dp).testTag("reply_disclaimer")
                            )
                        }
                    }
                }
            } else if (!user) {
                Text("Thinking...", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
      }
      }
        // Reference 07: a long press opens a FLOATING BAR, not a dropdown menu. Measured in
        // study/measure/chat-menus.md: a #424242 rounded rect 336.8 x 48.3 dp with a 2.3 dp radius
        // (the odd one out in this design, where every other surface is 11-24 dp), inset 16 dp from
        // the screen edge, holding four plain labels at 15.6 sp in white and a trailing kebab. There
        // is NO scrim: that report proves the page behind stays at #151515, so nothing is dimmed.
        // The order is Copy, Select all, Reply, Read aloud - measured left to right, not guessed.
        if (actionsExpanded) {
            Row(
                modifier = Modifier
                    // MEASURED, twice corrected. The reference's bar is NOT centred and NOT full width:
                    // it is 336.8 dp wide, left edge x 16.0 dp, right edge x 352.4 dp, leaving 39.2 dp on
                    // the right. This Row already sits inside the screen's own 16 dp inset, so adding the
                    // bar's inset a second time put it at x 31.9 with a width of 328.1 - a real 16 dp
                    // error that the style score caught as "inset 16.0 vs 31.9".
                    .width(ChatSpec.ActionBarWidthDp.dp)
                    .height(ChatSpec.ActionBarHeightDp.dp)
                    .background(
                        GratisPalette.ActionBarFill,
                        RoundedCornerShape(ChatSpec.ActionBarRadiusDp.dp)
                    )
                    .testTag("message_action_bar"),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                BarLabel("Copy", "message_bar_copy") { actionsExpanded = false; onCopy() }
                // CHANGED 2026-12-07. The old comment here said "This build has no partial text selection",
                // and it was true when it was written. It is not any more: the reply text above is inside a
                // SelectionContainer, so a reader can now drag out any part of it and use Android's own
                // Copy on the selection. This label stays honest by copying the WHOLE message, which is the
                // one thing a bar label can do with no selection to read - the partial copy is the
                // selection's job, and the two no longer overlap in meaning.
                BarLabel("Select all", "message_bar_select_all") { actionsExpanded = false; onCopy() }
                BarLabel("Reply", "message_bar_reply") { actionsExpanded = false; onReadAloud() }
                BarLabel("Read aloud", "message_bar_read_aloud") { actionsExpanded = false; onReadAloud() }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { actionsExpanded = false },
                    modifier = Modifier.testTag("message_bar_more")
                ) {
                    Icon(
                        painterResource(com.gratis.app.R.drawable.ic_more_vertical),
                        contentDescription = "More actions",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// One label inside reference 07's floating action bar. 15.6 sp, regular, white, no pill and no ripple
// beyond the Material default: the reference's bar is four plain words.
@Composable
private fun androidx.compose.foundation.layout.RowScope.BarLabel(
    text: String,
    tag: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
    ) {
        Text(
            text = text,
            color = androidx.compose.ui.graphics.Color.White,
            fontSize = ChatSpec.ActionBarLabelSp.sp,
            maxLines = 1
        )
    }
}

// B4. The six glyphs under a finished reply, in the reference order and at the reference pitch.
// Measured on 05: the first ink starts at 22.87 dp, the ink heights are 14.16 dp, the pitch is
// 35.93 dp, the last ink ends at 217.05 dp and every glyph is #918F8A. A 16 dp glyph inside a 16 dp box
// with 20 dp between boxes gives the 35.93 dp pitch, and 2 dp of row padding puts the first ink at
// 22.9 dp because the reply itself starts at the 20.7 dp left margin.
@Composable
private fun ReplyActionRow(
    message: ChatMessageRecord,
    onCopy: () -> Unit,
    onReadAloud: () -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onFeedback: (String) -> Unit
) {
    Row(
        modifier = Modifier.padding(top = 14.dp, start = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        ActionGlyph("message_copy", com.gratis.app.R.drawable.ic_copy, "Copy message", onCopy)
        ActionGlyph("message_share", com.gratis.app.R.drawable.ic_share, "Share message", onShare)
        ActionGlyph("read_aloud", com.gratis.app.R.drawable.ic_read, "Read aloud", onReadAloud)
        ActionGlyph(
            "message_feedback_up",
            com.gratis.app.R.drawable.ic_thumb_up,
            "Good response",
            { onFeedback(if (message.feedback == "up") "" else "up") },
            tint = if (message.feedback == "up") GratisPalette.Accent else GratisPalette.ActionInk
        )
        ActionGlyph(
            "message_feedback_down",
            com.gratis.app.R.drawable.ic_thumb_down,
            "Bad response",
            { onFeedback(if (message.feedback == "down") "" else "down") },
            tint = if (message.feedback == "down") GratisPalette.Accent else GratisPalette.ActionInk
        )
        ActionGlyph("message_retry", com.gratis.app.R.drawable.ic_retry, "Retry response", onRetry)
    }
}

@Composable
private fun ActionGlyph(
    tag: String,
    icon: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color = GratisPalette.ActionInk
) {
    Box(
        modifier = Modifier.size(16.dp).gratisTap(onClick = onClick).testTag(tag),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

// B6. Reference 06: a 40 dp disc centred on the 196 dp screen centre, its bottom 24.3 dp above the
// composer card, fill #20201E, a #3C3C3A ring and a white arrow. The list is spaced 12 dp above the
// composer, so the disc takes 12 dp of its own padding to sit 24 dp above the card.
@Composable
private fun ScrollToBottomButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(GratisPalette.ScrollButtonFill)
            .border(0.7.dp, GratisPalette.ScrollButtonRing, CircleShape)
            .gratisTap(onClick = onClick)
            .testTag("scroll_to_bottom"),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        Icon(
            painterResource(com.gratis.app.R.drawable.ic_arrow_down),
            contentDescription = "Scroll to the end",
            tint = GratisPalette.ScrollButtonArrow,
            modifier = Modifier.size(24.dp)
        )
    }
}

// G1: THE GREETING LOGO'S POSITION, as one pure function of the card's position (0 = closed, 1 = open)
// and the number of text lines. The owner's numbers are px on his 1080 px screen; composerDpFromPx turns
// them into dp with the phone's real 2.75 px/dp so the rendered px match exactly. The size is a constant,
// never a function of the line count: the logo is always drawn at full idle size and full alpha for 1..7
// lines, and only its TOP moves:
//   idle, keyboard CLOSED and an empty box .............. 980 px
//   open, 1..7 lines ......... 590 - 33*(N-1) px (590, 557, 524, 491, 458, 425, 392)
//   closed WITH text, 1..7 lines .. 980 - 66*(N-1) px (980, 914, 848, 782, 716, 650, 584)
//   never above the 330 px floor (that floor is the only fade case and 1..7 lines never reach it)
// The G1 series supersedes the L1 one (560 open / 844 idle) and moves the whole block 136 px down idle
// and 30 px up open; the travel between them is 980 - 590 = 390 px.
internal const val GREETING_LOGO_IDLE_TOP_PX = 980f
internal const val GREETING_LOGO_OPEN_TOP_PX = 590f
internal const val GREETING_LOGO_FLOOR_TOP_PX = 330f
internal val GREETING_LOGO_OPEN_TRAVEL_DP = composerDpFromPx(GREETING_LOGO_IDLE_TOP_PX - GREETING_LOGO_OPEN_TOP_PX)
internal val GREETING_LOGO_OPEN_STEP_DP = composerDpFromPx(33f)
internal val GREETING_LOGO_CLOSED_STEP_DP = composerDpFromPx(66f)
internal val GREETING_LOGO_IDLE_TOP_DP = composerDpFromPx(GREETING_LOGO_IDLE_TOP_PX)
internal val GREETING_LOGO_FLOOR_TOP_DP = composerDpFromPx(GREETING_LOGO_FLOOR_TOP_PX)
internal val GREETING_LOGO_SIZE_DP = HomeSpec.RingDp

// G1: THE FRAME OF EVERY "y" IN THIS SERIES - read this before changing a number.
// THE OWNER'S y VALUES ARE TOPS OF THE RING'S VISIBLE INK, not of the 76.06 dp box that draws it. The
// proof is his own letter gap: 161 - 49 = 112 px of ring sits between the letters' glyph top and the ring's
// ink bottom, and the ink that GratisRing draws is HomeSpec.RingDp * 276/512 = 41.0 dp = 112.75 px at the
// phone's 2.75 px/dp - his 112 to the pixel. The box is 209.17 px, so it carries 48.21 px (17.53 dp) of
// empty box above and below the ink; 161 px below a BOX top would put the letters 48 px INSIDE the ink and
// 49 px ABOVE the box bottom, which is the opposite of a gap.
// So: the box's top is the ink top minus GREETING_RING_INK_INSET_PX, and the box's SIZE never changes.
// G1: THE LETTERS, in the owner's two numbers: the greeting's glyph top sits 161 px below the ring's ink
// TOP, and the visible gap from the ring's ink BOTTOM up to those letters is 49 px.
internal const val GREETING_LETTERS_TOP_GAP_PX = 161f
internal const val GREETING_LETTERS_GAP_PX = 49f
/** The gap the owner measures today, from the ring's ink bottom to the letters: 94 px. */
internal const val GREETING_LETTERS_GAP_TODAY_PX = 94f
/** So the letters rise by exactly the difference, 94 - 49 = 45 px - no ascent guess anywhere. */
internal const val GREETING_LETTERS_LIFT_PX = GREETING_LETTERS_GAP_TODAY_PX - GREETING_LETTERS_GAP_PX
internal val GREETING_LETTERS_LIFT_DP = composerDpFromPx(GREETING_LETTERS_LIFT_PX)
/** The ink/box ratio of GratisRing's geometry: (2 * 120 + 36) / 512. */
internal const val GREETING_RING_INK_RATIO = 276f / 512f
/** The ring's visible ink height in the owner's px: 76.06 dp * 276/512 * 2.75 = 112.75 px. */
internal val GREETING_RING_INK_PX = GREETING_LOGO_SIZE_DP * GREETING_RING_INK_RATIO * COMPOSER_PX_PER_DP
/** The box's own height in the owner's px: 76.06 dp * 2.75 = 209.17 px (NOT 112 - see the note). */
internal val GREETING_LOGO_BOX_PX = GREETING_LOGO_SIZE_DP * COMPOSER_PX_PER_DP
/**
 * The empty box above (and below) the ink: (209.17 - 112.75) / 2 = 48.21 px = 17.53 dp. The owner's y
 * values are INK tops, so the box that draws the ink has to start 48.21 px above them.
 */
internal val GREETING_RING_INK_INSET_PX = (GREETING_LOGO_BOX_PX - GREETING_RING_INK_PX) / 2f

/**
 * B (owner's recording 2026-12-23): THE BOX TOP IS PLACED DIRECTLY, NOT THROUGH THE 844 px NOTE.
 *
 * The recording measured the ring's INK top at 933/934 px closed and 543 px open (owner: 980 and 590).
 * Why: `greetingTopPadDp` places the block at `GREETING_IDLE_LOGO_DP - trim + extraPad` dp, and with the
 * old pad that was (844/2.7 - 23 + 31.925) x 2.75 = 884.2 px of BOX top, so the ink landed 48.21 px lower
 * at 932.4 - the recording's 933/934. The earlier note's "47.6 px block offset" was never applied; the
 * only thing that matters is the box top, which is the ink top minus the ink inset.
 *
 * Fix: the box top is `GREETING_LOGO_IDLE_TOP_PX - GREETING_RING_INK_INSET_PX` = 980 - 48.21 = 931.79 px
 * = 338.833 dp at the phone's 2.75 px/dp, so the extra pad is that minus what the unchanged helper
 * already gives: (844/2.7 - 23) = 289.593 dp. Extra pad = 49.240 dp. Rendering it: 931.79 px of box top,
 * 48.21 px of ink inset, ink top 980.0 px, and the open one-line target 980 - 390 = 590.0 px.
 * The old helper constant is kept only as a named reference for the legacy `greetingLiftPx` tests.
 */
internal const val GREETING_PLACEMENT_HELPER_TOP_PX = 844f

internal val GREETING_IDLE_EXTRA_PAD_DP =
    composerDpFromPx(GREETING_LOGO_IDLE_TOP_PX - GREETING_RING_INK_INSET_PX) -
        (GREETING_IDLE_LOGO_DP - GREETING_TOP_TRIM_DP)

// G2: THE GLIDE. When the greeting's target offset changes, the offset covers 0.30 / 0.75 / 0.94 / 1.00
// of the distance in 41 / 82 / 124 / 165 ms - monotonically, with no overshoot and no re-start, because
// an Animatable retargeted while moving continues from the value it has reached. The stops live in these
// two arrays and nothing else, so the map below, the keyframes spec and the unit test cannot disagree.
internal val GREETING_MOVE_STOP_MS = longArrayOf(0L, 41L, 82L, 124L, 165L)
internal val GREETING_MOVE_STOP_FRACTION = floatArrayOf(0f, 0.30f, 0.75f, 0.94f, 1f)

/** The glide as a pure map from elapsed ms to the fraction of the distance already covered. */
internal fun greetingMoveFraction(elapsedMs: Long): Float {
    val last = GREETING_MOVE_STOP_MS.lastIndex
    if (elapsedMs <= GREETING_MOVE_STOP_MS[0]) return GREETING_MOVE_STOP_FRACTION[0]
    if (elapsedMs >= GREETING_MOVE_STOP_MS[last]) return GREETING_MOVE_STOP_FRACTION[last]
    for (i in 1..last) {
        val t1 = GREETING_MOVE_STOP_MS[i]
        if (elapsedMs <= t1) {
            val t0 = GREETING_MOVE_STOP_MS[i - 1]
            val f0 = GREETING_MOVE_STOP_FRACTION[i - 1]
            val f1 = GREETING_MOVE_STOP_FRACTION[i]
            val t = (elapsedMs - t0).toFloat() / (t1 - t0).toFloat()
            return f0 + (f1 - f0) * t
        }
    }
    return GREETING_MOVE_STOP_FRACTION[last]
}

/**
 * THE ABSOLUTE VALUE AT A FRACTION OF THE WAY FROM [startPx] TO [targetPx]. This is the one line the
 * old bug was missing: the spec used to put the bare fraction (0.30, 0.75, ...) into the keyframes as if
 * it were a position, so an Animatable holding roughly -390 px only ever reached 1.0 px.
 */
internal fun greetingOffsetAtFraction(startPx: Float, targetPx: Float, fraction: Float): Float =
    startPx + (targetPx - startPx) * fraction.coerceIn(0f, 1f)

/** Line-count / text-presence changes: the G2 glide, written as ABSOLUTE keyframes from the same triple. */
internal fun greetingLineMoveSpec(startPx: Float, targetPx: Float): KeyframesSpec<Float> {
    return keyframes {
        durationMillis = GREETING_MOVE_STOP_MS.last().toInt()
        for (i in GREETING_MOVE_STOP_MS.indices) {
            greetingOffsetAtFraction(startPx, targetPx, GREETING_MOVE_STOP_FRACTION[i]) at
                GREETING_MOVE_STOP_MS[i].toInt()
        }
    }
}

internal fun greetingLogoLiftPx(position: Float, lines: Int, density: Float, hasText: Boolean): Float {
    val p = position.coerceIn(0f, 1f)
    val extra = (lines - 1).coerceIn(0, COMPOSER_MAX_LINES - 1).toFloat()
    val stepDp = if (hasText) {
        GREETING_LOGO_CLOSED_STEP_DP + (GREETING_LOGO_OPEN_STEP_DP - GREETING_LOGO_CLOSED_STEP_DP) * p
    } else {
        GREETING_LOGO_OPEN_STEP_DP
    }
    val liftPx = (GREETING_LOGO_OPEN_TRAVEL_DP * p + stepDp * extra) * density
    val floorLiftPx = (GREETING_LOGO_IDLE_TOP_DP - GREETING_LOGO_FLOOR_TOP_DP) * density
    return -minOf(liftPx, floorLiftPx)
}

internal fun greetingLogoTopDp(lines: Int, position: Float, hasText: Boolean): Float =
    GREETING_LOGO_IDLE_TOP_DP + greetingLogoLiftPx(position, lines, 1f, hasText)

// ROUND 3 (owner, 2026-12-23): THE GREETING'S LIFT (px, negative = up) AT THE BOX'S OWN PROGRESS.
// [p] is the composer box's top-edge progress (0 closed at rest .. 1 open on the full keyboard) - the
// SAME live number the box is positioned by (composerBoxTopProgress), read in the greeting's draw
// phase, so there is no animator in the keyboard path. [extraLines] and [textProgress] are the float
// forms of (lines - 1) and (has text ? lines - 1 : 0): the only two inputs that still glide (a line
// added or removed, the first character typed), on the G2 curve. With integer inputs this is the
// locked series to the pixel: 980 -> 590 over 390 px, 33 px per extra line open, 66 px per extra line
// closed with text, never above the 330 px floor (lift <= 650 px).
internal const val GREETING_LOGO_TRAVEL_PX = GREETING_LOGO_IDLE_TOP_PX - GREETING_LOGO_OPEN_TOP_PX
internal val GREETING_LOGO_OPEN_STEP_PX = GREETING_LOGO_OPEN_STEP_DP * COMPOSER_PX_PER_DP
internal val GREETING_LOGO_CLOSED_STEP_PX = GREETING_LOGO_CLOSED_STEP_DP * COMPOSER_PX_PER_DP
internal const val GREETING_LOGO_FLOOR_LIFT_PX = GREETING_LOGO_IDLE_TOP_PX - GREETING_LOGO_FLOOR_TOP_PX

internal fun greetingLiveLiftPx(p: Float, extraLines: Float, textProgress: Float): Float {
    // ROUND 4: p may pass 1 when attachments make the box taller than its attachment-free open place
    // (270 px of extra height = +0.347 of the 778 px keyboard travel). The greeting keeps moving with the
    // box and the 330 px floor is the only stop; the keyboard-only range 0..1 is unchanged. The per-line
    // step still uses the clamped keyboard progress, so 33 px open / 66 px closed are untouched.
    val q = p.coerceIn(0f, 2.5f)
    val qStep = q.coerceIn(0f, 1f)
    val extra = extraLines.coerceIn(0f, (COMPOSER_MAX_LINES - 1).toFloat())
    val h = textProgress.coerceIn(0f, 1f)
    // per extra line: 33 px open, up to 66 px closed with text (66 + (33 - 66) * p)
    val stepPx = GREETING_LOGO_OPEN_STEP_PX + (GREETING_LOGO_CLOSED_STEP_PX - GREETING_LOGO_OPEN_STEP_PX) * h * (1f - qStep)
    val liftPx = GREETING_LOGO_TRAVEL_PX * q + stepPx * extra
    return -minOf(liftPx, GREETING_LOGO_FLOOR_LIFT_PX)
}

// ---- C (2026-12-23): THE CHAT SCREEN'S OWN FRAME, in the owner's px --------------------------------
// #0A0A0A from the screen top to y = 270 px (the shell band: PanelTopInsetDp 58 dp below the content
// top, i.e. 34 dp status bar + 6 dp shift + 58 dp = 98 dp = 269.5 px on the phone), then the page at
// #181818 (GratisPalette.PanelDark) with 65 px rounded TOP corners and a faint 1 px edge. The page's
// radius is the owner's px converted once, so it renders as 65.0 px at the phone's 2.75 px/dp.
/**
 * ITEM 1: THE PAGE'S OWN OUTLINE AS A CLIP SHAPE. Same geometry the frame paints: top at the integer
 * panel line (58 dp rounded to px, the owner's y 270 on the phone) and the 65 px rounded TOP corners.
 * Used by `Modifier.clip(...)` on the chat content, so no message, greeting or floating disc can ever
 * draw in the dark top area or over the corner arcs.
 */
internal val ChatPageClipShape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val pageTopPx = with(density) { GratisShellSpec.PanelTopInsetDp.dp.roundToPx().toFloat() }
        val radiusPx = with(density) { CHAT_PAGE_RADIUS_DP.dp.toPx() }
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = pageTopPx,
                    right = size.width,
                    bottom = size.height + radiusPx,
                    topLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                    topRightCornerRadius = CornerRadius(radiusPx, radiusPx),
                    bottomRightCornerRadius = CornerRadius.Zero,
                    bottomLeftCornerRadius = CornerRadius.Zero,
                )
            )
        }
        return Outline.Generic(path)
    }
}

/** ITEM 6: the one-word bubble is a 132 px circle, so the minimum bubble size is 48 dp = 132 px. */
internal const val USER_BUBBLE_MIN_PX = 132f
internal val UserBubbleMinSizeDp = composerDpFromPx(USER_BUBBLE_MIN_PX)

internal const val CHAT_PAGE_RADIUS_PX = 65f
internal val CHAT_PAGE_RADIUS_DP = composerDpFromPx(CHAT_PAGE_RADIUS_PX)
internal const val CHAT_PAGE_EDGE_PX = 1f
internal val CHAT_PAGE_EDGE_DP = composerDpFromPx(CHAT_PAGE_EDGE_PX)
/** The faint edge: one step above #181818 so it reads as a line, not as a border. */
internal val ChatPageEdge = Color(0xFF242424)
/** The page fill: #181818, the same surface the shell panel uses. */
internal val ChatPageFill = Color(0xFF181818)
