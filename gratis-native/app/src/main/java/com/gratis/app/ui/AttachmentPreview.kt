// ROUND 5 ITEM 4 (owner, 2026-12-24): THE ATTACHMENT PREVIEW.
//
// Tapping a thumbnail (in the chat box or in a sent message) opens one of three previews; the X in the
// box still removes, only the rest of the tile previews. The box, the files and the typed text are never
// changed by a preview.
//
//   ROUND 6: IMAGE ONLY — full-screen pure-black edge-to-edge window, the whole preview cross-fades as
//          one layer (100 ms in, 130 ms out); name white at x=88 / centre y=165, 17.92 sp; pencil 50 px
//          at (832, 165), X 46 px at (976, 165), both 130 px touch targets; image fit to width, centred
//          at y=1200; a 60 ms grey press circle on the thumbnail before the fade; pinch/double-tap zoom;
//          the pencil shows "Coming soon".
//   VIDEO: a page slides up from the bottom in ~200 ms with rounded top corners; header X / name / share;
//          white ring spinner while loading; centre play/pause circle; "00:00 / 00:25" pill bottom-left;
//          fullscreen bottom-right; an orange (#DB6B4A) seek bar; "Download" at the bottom. It really
//          plays (android.widget.VideoView on the saved bytes, in a temp cache file).
//   FILE:  the same page as the video with the text content (or the name and type) and "Download".
// X or Back closes; video and file slide down in ~100 ms, the image cross-fades out in 130 ms.
//
// Everything is our own drawing (play/pause, ring spinner, fullscreen corners, X, pencil, share) and no
// other product's name or mark is used. All px are the owner's 1080 x 2400 screen px (1 dp = 2.75 px).
package com.gratis.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gratis.app.ui.theme.InterTight
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One attachment to preview, from the box (`ComposerAttachment`) or from a sent message. */
data class PreviewAttachment(
    val id: String,
    val kind: ComposerAttachmentKind,
    val name: String,
    val mimeType: String = "application/octet-stream",
    val bytes: ByteArray? = null,
    val bitmap: ImageBitmap? = null,
    val durationMs: Long? = null,
    val durationLabel: String? = null,
    val typeLabel: String = "",
    val textContent: String? = null,
)

/** The image fade's current alpha, published for the timed test (a Dialog is not pixel-capturable here). */
internal val PreviewAlphaKey = SemanticsPropertyKey<Float>("PreviewAlpha")

/** ROUND 6: the root fill (#000000) and name colour/size, published for the image-header tests. */
internal val PreviewFillArgbKey = SemanticsPropertyKey<Int>("PreviewFillArgb")
internal val PreviewNameArgbKey = SemanticsPropertyKey<Int>("PreviewNameArgb")
internal val PreviewNameSizeSpKey = SemanticsPropertyKey<Float>("PreviewNameSizeSp")

/** Whether the video is playing, published on the play/pause button for the tests. */
internal val PreviewPlayingKey = SemanticsPropertyKey<Boolean>("PreviewPlaying")

/** ROUND 6: one grey press circle on an image thumbnail for ~60 ms before the preview opens. */
internal val ImagePreviewPressGrey = Color(0x99BDBDBD)
private const val IMAGE_PREVIEW_NAME_SIZE_SP = 17.92f

/** The image black backs the preview; the page is #181818 with 100 px top corners, like the sheets. */
private val PreviewPageFill = Color(0xFF181818)
private val PreviewInk = Color(0xFFF0F0EE)
private val PreviewMuted = Color(0xFFA5A5A0)
private val PreviewOrange = Color(0xFFDB6B4A)
private val PreviewChip = Color(0xE6111111)
private val PreviewTrackRest = Color(0xFF3A3A38)

/** 1 dp = 2.75 px on the owner's screen. */
private fun previewDp(px: Float): androidx.compose.ui.unit.Dp = composerDpFromPx(px).dp

/**
 * ROUND 6: the IMAGE preview window is a true full-screen edge-to-edge window.
 *
 * WHY THIS IS A SEPARATE FUNCTION: Round 5 read `LocalView.current` at the top of the overlay, BEFORE the
 * Dialog, so the parent was the activity's view; the DialogWindowProvider cast was null and every window
 * setting below silently never ran. That left the platform Dialog's own exit animation (~200 ms) after
 * our fade, an inset window (the image ~20 px low and grey system-bar strips), and a non-black backdrop.
 * It is called only for an IMAGE preview; the locked video/file pages keep their exact round-5 window.
 */
@Suppress("DEPRECATION")
private fun configureImagePreviewWindow(window: Window) {
    runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
    runCatching { window.setDimAmount(0f) }
    runCatching { window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT)) }
    runCatching {
        window.addFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
        )
    }
    // Pre-API-30 edge-to-edge: these are View.SYSTEM_UI_* flags, not WindowManager flags.
    runCatching {
        window.decorView.systemUiVisibility =
            window.decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
    runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS) }
    runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION) }
    runCatching {
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    runCatching { window.setGravity(Gravity.TOP or Gravity.START) }
    runCatching { window.setWindowAnimations(0) }
    runCatching {
        window.attributes = window.attributes.apply {
            windowAnimations = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
    // The keyboard may be closing underneath while the preview fades in. It must not resize or pan the
    // preview window; the chat below is frozen separately by ChatScreen.
    runCatching { window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING) }
    runCatching { WindowCompat.setDecorFitsSystemWindows(window, false) }
    // Transparent bars + no contrast scrim: the only pixels behind the bars are our #000000 root.
    runCatching { window.statusBarColor = android.graphics.Color.TRANSPARENT }
    runCatching { window.navigationBarColor = android.graphics.Color.TRANSPARENT }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        runCatching { window.isStatusBarContrastEnforced = false }
        runCatching { window.isNavigationBarContrastEnforced = false }
    }
    runCatching { window.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT) }
    runCatching {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }
}

@Composable
internal fun AttachmentPreviewOverlay(
    item: PreviewAttachment,
    onDismiss: () -> Unit,
    // ROUND 6: the image preview labels the frames of its open / close cross-fade so ChatScreen can hold
    // the page behind still, then settle it while the black is opaque. Video/file previews ignore these.
    onOpened: () -> Unit = {},
    onCloseStart: () -> Unit = {},
) {
    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = false,
        ),
    ) {
        // ROUND 6: LocalView is read INSIDE the Dialog content, where it is the dialog's own view. Only
        // the image preview reconfigures the window; the locked video/file pages change nothing.
        if (item.kind == ComposerAttachmentKind.IMAGE) {
            val dialogView = LocalView.current
            SideEffect {
                runCatching {
                    val window = (dialogView.parent as? DialogWindowProvider)?.window
                        ?: return@runCatching
                    configureImagePreviewWindow(window)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screenH = if (constraints.maxHeight > 0) constraints.maxHeight.toFloat() else 2400f
            when (item.kind) {
                ComposerAttachmentKind.IMAGE ->
                    ImagePreview(item, onDismiss, onOpened, onCloseStart)
                ComposerAttachmentKind.VIDEO -> PagePreview(item, screenH, onDismiss, isVideo = true)
                ComposerAttachmentKind.FILE -> PagePreview(item, screenH, onDismiss, isVideo = false)
            }
        }
    }
}

// ---- IMAGE -----------------------------------------------------------------------------------------

@Composable
private fun ImagePreview(
    item: PreviewAttachment,
    onDismiss: () -> Unit,
    onOpened: () -> Unit,
    onCloseStart: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // ROUND 6: ONE alpha for the WHOLE image preview (black, image, header, icons). It is linear so the
    // owner's 100 ms open / 130 ms close are the real visible durations, not an eased early finish.
    val fade = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var showComingSoon by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val bitmap = remember(item.id, item.bitmap, item.bytes) {
        item.bitmap ?: item.bytes?.let { bmp ->
            runCatching { BitmapFactory.decodeByteArray(bmp, 0, bmp.size)?.asImageBitmap() }.getOrNull()
        }
    }
    fun close() {
        if (closing) return
        closing = true
        // The page behind must already be in its final place before this fade starts.
        onCloseStart()
        scope.launch {
            fade.animateTo(0f, tween(130, easing = LinearEasing))
            onDismiss()
        }
    }
    BackHandler { close() }
    LaunchedEffect(Unit) {
        fade.animateTo(1f, tween(100, easing = LinearEasing))
        if (!closing) onOpened()
    }
    // Read the animated alpha in composition as well as in the draw layer: the test (and the screen's
    // own state) reads it through semantics, and a state read only inside graphicsLayer would never
    // invalidate the semantics node.
    val currentAlpha = fade.value
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .graphicsLayer { alpha = currentAlpha }
            .semantics {
                this[PreviewAlphaKey] = currentAlpha
                this[PreviewFillArgbKey] = android.graphics.Color.BLACK
            }
            .testTag("preview_overlay")
    ) {
        if (bitmap != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .pointerInput(item.id) {
                        detectTransformGestures { _, panChange, zoomChange, _ ->
                            val next = (zoom * zoomChange).coerceIn(1f, 4f)
                            zoom = next
                            pan = if (next <= 1f) Offset.Zero else {
                                val maxX = (next - 1f) * size.width / 2f
                                val maxY = (next - 1f) * size.height / 2f
                                Offset(
                                    (pan.x + panChange.x).coerceIn(-maxX, maxX),
                                    (pan.y + panChange.y).coerceIn(-maxY, maxY),
                                )
                            }
                        }
                    }
                    .pointerInput(item.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                zoom = if (zoom > 1.01f) 1f else 2f
                                pan = Offset.Zero
                            }
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Image(
                    bitmap = bitmap,
                    contentDescription = item.name,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = pan.x
                            translationY = pan.y
                        }
                        .testTag("preview_image"),
                )
            }
        } else {
            Text(
                item.name,
                color = Color.White,
                fontFamily = InterTight,
                fontSize = IMAGE_PREVIEW_NAME_SIZE_SP.sp,
                modifier = Modifier.align(Alignment.Center).testTag("preview_no_image"),
            )
        }

        // ROUND 6 HEADER, measured in the owner's 1080 x 2400 px:
        //   name    white, left edge x=88, centre y=165, 17.92 sp (12 % bigger than the old 16 sp)
        //   pencil  ~50 px, centre (832, 165), touch target 130 px
        //   X       ~46 px, centre (976, 165), touch target 130 px
        // The header is its own 330 px band so the centre y is exact and the image below can stay centred
        // on the full screen at y=1200.
        Box(
            Modifier
                .fillMaxWidth()
                .height(previewDp(330f))
                .align(Alignment.TopCenter)
        ) {
            Text(
                item.name,
                color = Color.White,
                fontFamily = InterTight,
                fontWeight = FontWeight.Medium,
                fontSize = IMAGE_PREVIEW_NAME_SIZE_SP.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = previewDp(88f))
                    .widthIn(max = previewDp(660f))
                    .semantics {
                        this[PreviewNameArgbKey] = Color.White.toArgb()
                        this[PreviewNameSizeSpKey] = IMAGE_PREVIEW_NAME_SIZE_SP
                    }
                    .testTag("preview_name"),
            )
            // Pencil: our own drawing, 50 px, centred on (832, 165).
            PreviewIconButton(
                tag = "preview_edit",
                description = "Edit",
                onClick = { showComingSoon = true },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = previewDp(832f - 65f), y = previewDp(165f - 65f)),
                sizePx = 130f,
                glyphPx = 50f,
                tint = Color.White,
                glyphTag = "preview_edit_glyph",
            ) { tint, sz ->
                PreviewPencilGlyph(tint, sz)
            }
            // X: our own drawing, 46 px, centred on (976, 165).
            PreviewIconButton(
                tag = "preview_close",
                description = "Close",
                onClick = { close() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = previewDp(976f - 65f), y = previewDp(165f - 65f)),
                sizePx = 130f,
                glyphPx = 46f,
                tint = Color.White,
                glyphTag = "preview_close_glyph",
            ) { tint, sz ->
                PreviewXGlyph(tint, sz)
            }
        }
        if (showComingSoon) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = previewDp(260f))
                    .clip(RoundedCornerShape(50))
                    .background(PreviewChip)
                    .padding(horizontal = previewDp(30f), vertical = previewDp(16f))
                    .testTag("preview_coming_soon"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Coming soon", color = PreviewInk, fontFamily = InterTight, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

// ---- VIDEO / FILE PAGE -----------------------------------------------------------------------------

@Composable
private fun PagePreview(item: PreviewAttachment, screenH: Float, onDismiss: () -> Unit, isVideo: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // slide: 1 = fully below the screen, 0 = at its place (60 px from the top).
    val slide = remember { Animatable(1f) }
    var closing by remember { mutableStateOf(false) }
    val pageTopPx = 60f
    val pageHeight = (screenH - pageTopPx).coerceAtLeast(1f)
    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            slide.animateTo(1f, tween(100, easing = FastOutSlowInEasing))
            onDismiss()
        }
    }
    BackHandler { close() }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }

    // Download: the system "save a copy" picker (no storage permission), then write the bytes.
    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(item.bytes ?: ByteArray(0))
                }
            }
        }
    }
    fun download() {
        if (item.bytes == null) return
        runCatching { downloadLauncher.launch(item.name.ifBlank { "attachment" }) }
    }
    fun share() {
        val bytes = item.bytes ?: return
        runCatching {
            val ext = item.name.substringAfterLast('.', "bin").take(8).ifBlank { "bin" }
            val file = File(context.cacheDir, "share_${item.id}.$ext")
            file.writeBytes(bytes)
            val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType.ifBlank { "*" + "/" + "*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share"))
        }
    }

    var fullscreen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * (1f - slide.value)))
            .testTag("preview_overlay")
    ) {
        val top = if (fullscreen) 0f else pageTopPx
        val height = if (fullscreen) screenH else pageHeight
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(previewDp(height))
                .offset { IntOffset(0, (slide.value * height).roundToInt()) }
                .clip(
                    if (fullscreen) RoundedCornerShape(0.dp)
                    else RoundedCornerShape(topStart = previewDp(100f), topEnd = previewDp(100f))
                )
                .background(PreviewPageFill)
                // The tag is on the SLIDING page, so a test can read its top edge as it moves.
                .testTag(if (isVideo) "preview_video_page" else "preview_file_page"),
        ) {
            Column(Modifier.fillMaxSize()) {
                if (!fullscreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(previewDp(150f))
                            .padding(horizontal = previewDp(20f)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PreviewIconButton(tag = "preview_close", description = "Close", onClick = { close() }) { tint, sz ->
                            PreviewXGlyph(tint, sz)
                        }
                        Text(
                            item.name,
                            color = PreviewInk,
                            fontFamily = InterTight,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f).testTag("preview_name"),
                        )
                        PreviewIconButton(tag = "preview_share", description = "Share", onClick = { share() }) { tint, sz ->
                            // Our own share glyph: three dots joined by two lines.
                            Canvas(Modifier.size(previewDp(sz))) {
                                val w = size.width
                                val stroke = w * 0.10f
                                val r = w * 0.11f
                                val left = Offset(w * 0.24f, w * 0.50f)
                                val topRight = Offset(w * 0.74f, w * 0.24f)
                                val bottomRight = Offset(w * 0.74f, w * 0.76f)
                                drawLine(tint, left, topRight, strokeWidth = stroke, cap = StrokeCap.Round)
                                drawLine(tint, left, bottomRight, strokeWidth = stroke, cap = StrokeCap.Round)
                                drawCircle(tint, radius = r, center = left)
                                drawCircle(tint, radius = r, center = topRight)
                                drawCircle(tint, radius = r, center = bottomRight)
                            }
                        }
                    }
                }
                if (isVideo) {
                    VideoBody(
                        item = item,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        fullscreen = fullscreen,
                        onFullscreenToggle = { fullscreen = !fullscreen },
                        onDownload = { download() },
                    )
                } else {
                    FileBody(
                        item = item,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        fullscreen = fullscreen,
                        onFullscreenToggle = { fullscreen = !fullscreen },
                        onDownload = { download() },
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoBody(
    item: PreviewAttachment,
    modifier: Modifier,
    fullscreen: Boolean,
    onFullscreenToggle: () -> Unit,
    onDownload: () -> Unit,
) {
    val context = LocalContext.current
    var prepared by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(item.durationMs ?: 0L) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    val videoFile = remember(item.id) {
        item.bytes?.let { bytes ->
            runCatching {
                File(context.cacheDir, "preview_${item.id}.mp4").also { it.writeBytes(bytes) }
            }.getOrNull()
        }
    }
    DisposableEffect(item.id) {
        onDispose {
            runCatching { player?.stopPlayback() }
            if (videoFile != null) runCatching { videoFile.delete() }
        }
    }
    // Poll the real player's position while it plays (the only source of the time label / seek bar).
    LaunchedEffect(playing) {
        while (playing) {
            runCatching { player?.currentPosition?.toLong()?.let { if (it >= 0) positionMs = it } }
            delay(100)
        }
    }
    fun togglePlay() {
        if (prepared) {
            playing = !playing
            runCatching { if (playing) player?.start() else player?.pause() }
        } else {
            // Not ready yet (e.g. a test sandbox with no decoder): the button still reflects a state.
            playing = !playing
        }
    }
    fun seekTo(ms: Long) {
        positionMs = ms.coerceIn(0L, if (durationMs > 0) durationMs else Long.MAX_VALUE)
        runCatching { player?.seekTo(positionMs.toInt()) }
    }

    Column(modifier) {
        // The video area: black, with the real player, the spinner, the play/pause circle and (when
        // fullscreen) the time pill / fullscreen / seek bar overlaid on it.
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setOnPreparedListener { mp ->
                            prepared = true
                            failed = false
                            if (mp.duration > 0) durationMs = mp.duration.toLong()
                            runCatching { start() }
                            playing = true
                        }
                        setOnCompletionListener {
                            playing = false
                            positionMs = if (durationMs > 0) durationMs else positionMs
                        }
                        setOnErrorListener { _, _, _ ->
                            failed = true
                            prepared = true
                            playing = false
                            true
                        }
                    }
                },
                update = { vv ->
                    player = vv
                    val file = videoFile
                    if (file != null && vv.tag != file.absolutePath) {
                        vv.tag = file.absolutePath
                        runCatching { vv.setVideoPath(file.absolutePath) }
                    }
                },
            )
            if (!prepared && !failed) {
                PreviewRingSpinner(Modifier.size(previewDp(96f)).testTag("preview_spinner"))
            } else if (failed) {
                Text(
                    "This video cannot be played here.",
                    color = PreviewInk,
                    fontFamily = InterTight,
                    fontSize = 14.sp,
                    modifier = Modifier.testTag("preview_video_error"),
                )
            }
            // The centre play/pause circle (our own drawing; the state is in the content description).
            Box(
                modifier = Modifier
                    .size(previewDp(160f))
                    .clip(CircleShape)
                    .background(Color(0xB3000000))
                    .pointerInput(playing) { detectTapGestures { togglePlay() } }
                    .semantics { this[PreviewPlayingKey] = playing }
                    .testTag("preview_play"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(previewDp(64f))) {
                    val w = size.width
                    if (playing) {
                        val barW = w * 0.26f
                        val barH = w * 0.86f
                        drawRoundRect(
                            color = PreviewInk,
                            topLeft = Offset(w * 0.14f, w * 0.07f),
                            size = Size(barW, barH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW * 0.25f),
                        )
                        drawRoundRect(
                            color = PreviewInk,
                            topLeft = Offset(w * 0.60f, w * 0.07f),
                            size = Size(barW, barH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW * 0.25f),
                        )
                    } else {
                        val path = Path().apply {
                            moveTo(w * 0.22f, w * 0.08f)
                            lineTo(w * 0.86f, w * 0.50f)
                            lineTo(w * 0.22f, w * 0.92f)
                            close()
                        }
                        drawPath(path, PreviewInk)
                    }
                }
            }
        }
        // Bottom controls: time pill (left), fullscreen (right), the orange seek bar, Download.
        Column(
            Modifier
                .fillMaxWidth()
                .background(PreviewPageFill)
                .padding(horizontal = previewDp(28f), vertical = previewDp(18f)),
            verticalArrangement = Arrangement.spacedBy(previewDp(12f)),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(PreviewChip)
                        .padding(horizontal = previewDp(24f), vertical = previewDp(12f))
                        .testTag("preview_time"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${formatClock(positionMs)} / ${formatTotal(durationMs, item.durationLabel)}",
                        color = PreviewInk,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.weight(1f))
                PreviewIconButton(
                    tag = "preview_fullscreen",
                    description = if (fullscreen) "Exit full screen" else "Full screen",
                    onClick = onFullscreenToggle,
                ) { tint, sz ->
                    // Our own four corner brackets.
                    Canvas(Modifier.size(previewDp(sz))) {
                        val w = size.width
                        val s = w * 0.10f
                        val a = w * 0.10f
                        val b = w * 0.90f
                        val arm = w * 0.28f
                        drawLine(tint, Offset(a, a), Offset(a + arm, a), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, a), Offset(a, a + arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, a), Offset(b - arm, a), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, a), Offset(b, a + arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, b), Offset(a + arm, b), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, b), Offset(a, b - arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, b), Offset(b - arm, b), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, b), Offset(b, b - arm), strokeWidth = s, cap = StrokeCap.Round)
                    }
                }
            }
            SeekBar(
                positionMs = positionMs,
                durationMs = durationMs,
                onSeek = { seekTo(it) },
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(previewDp(99f))
                    .clip(RoundedCornerShape(50))
                    .background(if (item.bytes != null) Color(0xFF2A2A2A) else Color(0xFF222222))
                    .pointerInput(item.bytes) {
                        if (item.bytes != null) detectTapGestures { onDownload() }
                    }
                    .testTag("preview_download"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Download", color = if (item.bytes != null) PreviewInk else PreviewMuted, fontFamily = InterTight, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun FileBody(
    item: PreviewAttachment,
    modifier: Modifier,
    fullscreen: Boolean,
    onFullscreenToggle: () -> Unit,
    onDownload: () -> Unit,
) {
    val text: String? = remember(item.id, item.textContent, item.bytes) {
        item.textContent ?: run {
            val isText = item.mimeType.startsWith("text/") ||
                item.typeLabel.uppercase() in setOf(
                    "TXT", "MD", "JSON", "CSV", "LOG", "KT", "JAVA", "JS", "TS", "HTML", "CSS", "XML",
                    "YAML", "YML", "INI", "SQL", "SH", "PY", "TOML", "PROPERTIES",
                )
            if (!isText) null else item.bytes?.let { bytes ->
                runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
            }
        }
    }
    Column(modifier) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = previewDp(33f), vertical = previewDp(24f)),
        ) {
            if (text != null) {
                Text(
                    text,
                    color = PreviewInk,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .testTag("preview_file_content"),
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(previewDp(14f)),
                ) {
                    Text(
                        item.name,
                        color = PreviewInk,
                        fontFamily = InterTight,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("preview_file_name"),
                    )
                    if (item.typeLabel.isNotBlank()) {
                        Text(
                            item.typeLabel,
                            color = PreviewMuted,
                            fontFamily = InterTight,
                            fontSize = 14.sp,
                            letterSpacing = 1.5.sp,
                            modifier = Modifier.testTag("preview_file_type"),
                        )
                    }
                    item.bytes?.let { bytes ->
                        Text(
                            formatSize(bytes.size.toLong()),
                            color = PreviewMuted,
                            fontFamily = InterTight,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(PreviewPageFill)
                .padding(horizontal = previewDp(28f), vertical = previewDp(18f)),
            verticalArrangement = Arrangement.spacedBy(previewDp(12f)),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                PreviewIconButton(
                    tag = "preview_fullscreen",
                    description = if (fullscreen) "Exit full screen" else "Full screen",
                    onClick = onFullscreenToggle,
                ) { tint, sz ->
                    Canvas(Modifier.size(previewDp(sz))) {
                        val w = size.width
                        val s = w * 0.10f
                        val a = w * 0.10f
                        val b = w * 0.90f
                        val arm = w * 0.28f
                        drawLine(tint, Offset(a, a), Offset(a + arm, a), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, a), Offset(a, a + arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, a), Offset(b - arm, a), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, a), Offset(b, a + arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, b), Offset(a + arm, b), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(a, b), Offset(a, b - arm), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, b), Offset(b - arm, b), strokeWidth = s, cap = StrokeCap.Round)
                        drawLine(tint, Offset(b, b), Offset(b, b - arm), strokeWidth = s, cap = StrokeCap.Round)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(previewDp(99f))
                    .clip(RoundedCornerShape(50))
                    .background(if (item.bytes != null) Color(0xFF2A2A2A) else Color(0xFF222222))
                    .pointerInput(item.bytes) {
                        if (item.bytes != null) detectTapGestures { onDownload() }
                    }
                    .testTag("preview_download"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Download", color = if (item.bytes != null) PreviewInk else PreviewMuted, fontFamily = InterTight, fontSize = 16.sp)
            }
        }
    }
}

// ---- SMALL SHARED PIECES ---------------------------------------------------------------------------

@Composable
private fun PreviewIconButton(
    tag: String,
    description: String,
    onClick: () -> Unit,
    // ROUND 6: the image header uses its own 130 px touch target, 50 px pencil / 46 px X and white ink;
    // the locked video/file pages keep these defaults (99 px target, 41 px glyph, PreviewInk).
    modifier: Modifier = Modifier,
    sizePx: Float = 99f,
    glyphPx: Float = 41f,
    tint: Color = PreviewInk,
    glyphTag: String? = null,
    glyph: @Composable (Color, Float) -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier
            .size(previewDp(sizePx))
            .clip(CircleShape)
            .gratisTap(onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        val glyphContent: @Composable () -> Unit = {
            glyph(tint, with(density) { previewDp(glyphPx).toPx() })
        }
        if (glyphTag != null) {
            Box(Modifier.testTag(glyphTag)) { glyphContent() }
        } else {
            glyphContent()
        }
    }
}

/** ROUND 6: our own pencil — eraser, shaft and a pointed tip, tilted 45°, about 50 px in the image header. */
@Composable
private fun PreviewPencilGlyph(tint: Color, glyphPx: Float) {
    Canvas(Modifier.size(previewDp(glyphPx))) {
        val w = size.width
        val h = size.height
        rotate(45f, pivot = Offset(w / 2f, h / 2f)) {
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.38f, h * 0.10f),
                size = Size(w * 0.24f, h * 0.16f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
            )
            drawRoundRect(
                color = tint,
                topLeft = Offset(w * 0.38f, h * 0.33f),
                size = Size(w * 0.24f, h * 0.37f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
            )
            val tip = Path().apply {
                moveTo(w * 0.38f, h * 0.71f)
                lineTo(w * 0.62f, h * 0.71f)
                lineTo(w * 0.50f, h * 0.93f)
                close()
            }
            drawPath(tip, tint)
        }
    }
}

@Composable
private fun PreviewXGlyph(tint: Color, glyphPx: Float) {
    Canvas(Modifier.size(previewDp(glyphPx))) {
        val w = size.width
        val stroke = w * 0.11f
        val inset = w * 0.14f
        drawLine(tint, Offset(inset, inset), Offset(w - inset, w - inset), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w - inset, inset), Offset(inset, w - inset), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** A white ring spinner: a thick arc with round ends; it does not fill the middle. */
@Composable
private fun PreviewRingSpinner(modifier: Modifier = Modifier) {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            angle.snapTo(0f)
            angle.animateTo(360f, tween(900, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    Canvas(modifier) {
        val stroke = size.minDimension * 0.11f
        drawArc(
            color = Color.White,
            startAngle = angle.value,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(size.width - stroke, size.height - stroke),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/** The orange seek bar: played part orange, the rest dark; tap or drag to seek. */
@Composable
private fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    val total = if (durationMs > 0) durationMs else 1L
    val fraction = (positionMs.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(previewDp(44f))
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset -> onSeek((offset.x / size.width * total.toFloat()).toLong()) },
                    onDrag = { change, _ ->
                        change.consume()
                        onSeek((change.position.x / size.width * total.toFloat()).toLong())
                    },
                )
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset -> onSeek((offset.x / size.width * total.toFloat()).toLong()) }
            }
            .testTag("preview_seek"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxWidth().height(previewDp(8f))) {
            val h = size.height
            drawRoundRect(
                color = PreviewTrackRest,
                topLeft = Offset(0f, 0f),
                size = Size(size.width, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
            )
            if (fraction > 0f) {
                drawRoundRect(
                    color = PreviewOrange,
                    topLeft = Offset(0f, 0f),
                    size = Size((size.width * fraction).coerceAtLeast(h), h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                )
            }
            drawCircle(
                color = PreviewOrange,
                radius = previewDp(16f).toPx(),
                center = Offset((size.width * fraction).coerceIn(0f, size.width), size.height / 2f),
            )
        }
    }
}

/**
 * "00:25" style total: from the millis when the player has reported a duration, otherwise from the
 * owner's "0:25" label, normalised to the same mm:ss clock so the pill always reads "00:00 / 00:25".
 */
internal fun formatTotal(durationMs: Long, label: String?): String {
    if (durationMs > 0) return formatClock(durationMs)
    val clean = label?.trim().orEmpty()
    if (clean.isEmpty()) return "00:00"
    val parts = clean.split(":")
    return if (parts.size == 2 && parts[0].toLongOrNull() != null && parts[1].toLongOrNull() != null) {
        "%02d:%02d".format(parts[0].toLong(), parts[1].toLong())
    } else clean
}

/** "00:00" style clock for the video time pill. */
internal fun formatClock(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
