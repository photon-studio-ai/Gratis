// Reference canvas: 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// Composer reference 01: 360 x 52 dp; typing reference 03: 360 x 98.5 dp;
// text grows to six lines (144 dp max), with the controls in the bottom row.
package com.gratis.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.KeyframesSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalClipboardManager
import com.gratis.app.ui.theme.GreetingItalic
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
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
import java.util.UUID
import com.gratis.app.data.VoiceController
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.SourceSerif
import androidx.compose.runtime.DisposableEffect

// C3. The header band is 52 dp, and the list's own 12 dp arrangement gap makes the 64 dp the first
// bubble has always started at, so nothing batch B measured moves.
private val ListTopPadDp = 52.dp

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
    // so a test may STATE the inset; null - the default everywhere in the app - means the live
    // keyboard decides. Nothing else changes: the box, the page gap and the greeting all read this
    // one value. (imeTargetOverridePx states the inset the keyboard animation is heading to; the
    // round 3 greeting fix reads it.)
    imeOverridePx: Int? = null,
    imeTargetOverridePx: Int? = null,
) {
        // G1: the greeting block is moved ONLY by translationY, computed from the card's current top
        // edge every time it is reported - it has no animator and no timer of its own.
        var cardTopPx by remember { mutableStateOf(0f) }
        var contentTopPx by remember { mutableStateOf(0f) }
        var greetingCentrePx by remember { mutableStateOf(0f) }
        var idleGreetingCentrePx by remember { mutableStateOf(0f) }
        val g1Density = androidx.compose.ui.platform.LocalDensity.current
        // B3: the greeting block's own top and bottom (ring top .. text bottom), measured while the
        // keyboard is down and the block is untranslated, so the rule uses real edges rather than the
        // container's centre.
        var greetingTopPx by remember { mutableStateOf(0f) }
        var greetingBottomPx by remember { mutableStateOf(0f) }
        var idleTopPx by remember { mutableStateOf(0f) }
        var idleBottomPx by remember { mutableStateOf(0f) }
        var cardProgress by remember { mutableStateOf(0f) }
        // E1: the card's POSITION fraction (0 idle, 1 open), reported every frame the card moves.
        var cardPosition by remember { mutableStateOf(0f) }
        // D1: the card top of the ONE-LINE open state, measured once while the keyboard is up and the
        // text is a single line. Anything higher than this means the card is taller than one line.
        var oneLineOpenCardTopPx by remember { mutableStateOf(0f) }
        // F1: the greeting is placed against the owner's measured target, so the idle logo top is
        // learned once and every later frame is a pure offset from it.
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
    // E (2026-12-23): the live insets in px that the page's bottom gap and the dock's slide are read
    // from, every frame - the resting box and the dock are positioned by these, not by a boolean.
    val imeNowPx = imeOverridePx ?: WindowInsets.ime.getBottom(g1Density)
    val navNowPx = WindowInsets.navigationBars.getBottom(g1Density)
    val projectRepository = remember(context) { ProjectRepository(context) }
    val voice = remember(context) { VoiceController(context) }
    DisposableEffect(voice) { onDispose { voice.release() } }
    var chatId by remember { mutableStateOf(initialChatId) }
    var messages by remember {
        mutableStateOf(initialChatId?.let { repository.get(it)?.messages }.orEmpty())
    }
    var draft by remember { mutableStateOf("") }
    var attachmentName by remember { mutableStateOf("") }
    var attachmentText by remember { mutableStateOf("") }
    var attachmentImage by remember { mutableStateOf<ByteArray?>(null) }
    var attachmentImageMime by remember { mutableStateOf<String?>(null) }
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
    var error by remember { mutableStateOf("") }
    var projectTick by remember { mutableStateOf(0) }
    val projectChoices = remember(projectTick) { projectRepository.list().map { ProjectChoice(it.id, it.name) } }
    val currentProjectName = remember(chatId, projectTick, messages) {
        chatId?.let { id -> repository.get(id)?.projectId }
            ?.let { projectId -> projectRepository.get(projectId)?.name }
            ?: "None"
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > 1_000_000) throw IllegalArgumentException("File too large")
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                when {
                    bytes == null -> error = "Could not open that file."
                    else -> {
                        attachmentName = uri.lastPathSegment?.substringAfterLast('/')?.take(100) ?: "Attached file"
                        attachmentText = String(bytes, Charsets.UTF_8)
                        attachmentImage = null
                        attachmentImageMime = null
                        error = ""
                    }
                }
            } catch (e: IllegalArgumentException) {
                error = "Files must be 1 MB or smaller."
            } catch (_: Exception) {
                error = "Could not read that file. Choose a text or code file."
            }
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val mime = context.contentResolver.getType(uri)?.lowercase()
                val normalizedMime = when (mime) {
                    "image/jpg", "image/jpeg" -> "image/jpeg"
                    "image/png" -> "image/png"
                    "image/webp" -> "image/webp"
                    else -> throw IllegalArgumentException("Choose a JPEG, PNG, or WebP image.")
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > ChatAttachmentStore.MAX_IMAGE_BYTES) {
                            throw IllegalArgumentException("Images must be 5 MB or smaller.")
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: throw IllegalArgumentException("Could not open that image.")
                attachmentName = uri.lastPathSegment?.substringAfterLast('/')?.take(80) ?: "Photo"
                attachmentText = ""
                attachmentImage = bytes
                attachmentImageMime = normalizedMime
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "Could not attach that image."
            }
        }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            try {
                val output = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)
                val bytes = output.toByteArray()
                require(bytes.size <= ChatAttachmentStore.MAX_IMAGE_BYTES) { "Images must be 5 MB or smaller." }
                attachmentName = "Camera photo"
                attachmentText = ""
                attachmentImage = bytes
                attachmentImageMime = "image/jpeg"
                error = ""
            } catch (e: Exception) {
                error = e.message ?: "Could not attach that photo."
            }
        }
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
            attachmentName = ""
            attachmentText = ""
            attachmentImage = null
            attachmentImageMime = null
            streaming = false
            error = ""
        }
    }

    fun send(reuseLastUser: Boolean = false) {
        val existingUser = if (reuseLastUser) messages.lastOrNull { it.role == "user" } else null
        val typedPrompt = existingUser?.text ?: draft.trim()
        val imageBytes = if (existingUser == null) attachmentImage else null
        val imageMime = if (existingUser == null) attachmentImageMime else null
        val prompt = when {
            existingUser == null && attachmentText.isNotBlank() ->
                listOf(typedPrompt, "Attached file: $attachmentName\n\n$attachmentText").filter { it.isNotBlank() }.joinToString("\n\n")
            existingUser == null && imageBytes != null -> typedPrompt.ifBlank { "Please analyze this image." }
            else -> typedPrompt
        }
        if (prompt.isEmpty() || streaming) return
        if (existingUser == null) {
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
            onChatCreated(it)
        }
        draft = ""
        error = ""
        if (existingUser == null) {
            val attachmentPath = imageBytes?.let { bytes ->
                runCatching { attachmentStore.save(id, UUID.randomUUID().toString(), bytes, imageMime ?: "image/jpeg") }
                    .getOrElse { error = it.message ?: "Could not save the attached image."; return }
            }
            repository.addMessage(id, "user", prompt, attachmentPath, imageMime)
            attachmentName = ""
            attachmentText = ""
            attachmentImage = null
            attachmentImageMime = null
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
            addAll(messages.filter { it.id != assistant.id }.map { message ->
                ProviderMessage(
                    role = message.role,
                    content = message.text,
                    imageBase64 = attachmentStore.readBase64(message.attachmentPath),
                    imageMimeType = message.attachmentMimeType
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
            val imeNowPx = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(g1Density)
            val densityPx = g1Density.density
            if (imeNowPx == 0 && greetingCentrePx > 0f) idleGreetingCentrePx = greetingCentrePx
            if (cardProgress > 0.99f && cardTopPx > 0f && oneLineOpenCardTopPx == 0f) {
                oneLineOpenCardTopPx = cardTopPx
            }
            // C1: THE ONE-LINE RULE IS PURE TRAVEL, NOT A CENTRE FORMULA. With a one-line input the
            // greeting slides up by exactly 311 px (measured: text top 1066 -> 755) and keeps alpha 1
            // for every state; the fade only exists for a TALL card, further down.
            // E1: travel is 285 px (105 dp) from the locked idle position, driven by the card's
            // POSITION fraction - the same number that moves the card's bottom edge - so idle is
            // exactly the locked logo top and every open/close frame matches the card.
            val travelDp = 285f / 2.7f
            // G1: THE SERIES AND WHERE IT COMES FROM. The idle INK top is 980 px and the open one-line
            // INK top is 590 px, so the travel is 390 px; the open step stays 33 px per extra line and the
            // closed step stays 66. The idle target is reached by the layout pad: the placement helper's
            // 844 px plus GREETING_IDLE_EXTRA_PAD_DP, and then the box sits GREETING_RING_INK_INSET_PX
            // below its own top so the INK - not the box - lands on the owner's y. Every other frame is a
            // pure translation from there.
            val contentTopDp = if (contentTopPx > 0f) contentTopPx / densityPx else 0f
            val greetingTopPadDp = com.gratis.app.ui.greetingTopPadDp(contentTopDp)
            val greetingPadDp = greetingTopPadDp + GREETING_IDLE_EXTRA_PAD_DP
            // G2: the TARGET is the pure series; the offset that is actually drawn moves towards it.
            // A (2026-12-23): THE MOVEMENT FOLLOWS THE BOX. What changed the target decides the clock:
            //  - the keyboard (the box's own position fraction changed): the BOX'S OWN CLOCKS. OPEN uses
            //    the owner's 8 frames (17/51/71/86/93/96/98/100 % of the distance, one per 41.7 ms); CLOSE
            //    uses the box's close clock (CLOSE_Q, 42/83/124/165/206/247/330/412 ms). Same frames as the
            //    typing box, so logo and text never arrive before or after it.
            //  - a text line or the text presence changed: the G2 glide (41/82/124/165 ms, 0.30/0.75/0.94/1).
            // EVERY keyframe is an ABSOLUTE value built from (start, target, fraction). The old spec wrote
            // the fractions themselves as values (0.30f at 41), so the Animatable sat within 1 px of zero
            // and the real move happened in one step at the end - the owner's recording's 934 -> 542.
            // An Animatable retargeted mid-move continues from the value it has reached.
            val greetingTargetOffsetPx =
                greetingLogoLiftPx(cardPosition, textLines, densityPx, composerHasText)
            val greetingOffsetPx = remember { Animatable(greetingTargetOffsetPx) }
            var greetingLastPosition by remember { mutableStateOf(cardPosition) }
            var greetingLastLines by remember { mutableStateOf(textLines) }
            var greetingLastHasText by remember { mutableStateOf(composerHasText) }
            LaunchedEffect(greetingTargetOffsetPx) {
                val startPx = greetingOffsetPx.value
                val boxMoved = cardPosition != greetingLastPosition
                val textChanged = textLines != greetingLastLines || composerHasText != greetingLastHasText
                greetingLastPosition = cardPosition
                greetingLastLines = textLines
                greetingLastHasText = composerHasText
                if (greetingTargetOffsetPx == startPx) return@LaunchedEffect
                val opening = greetingTargetOffsetPx < startPx
                val spec = if (boxMoved && !textChanged) {
                    greetingBoxMoveSpec(startPx, greetingTargetOffsetPx, opening)
                } else {
                    greetingLineMoveSpec(startPx, greetingTargetOffsetPx)
                }
                greetingOffsetPx.animateTo(greetingTargetOffsetPx, spec)
            }
            val greetingOffsetNowPx = greetingOffsetPx.value
            // Screen position of the logo after the layout pad AND the travel, expressed in dp so the
            // safety net can never compare the wrong unit. The pad already puts the logo on its 980 px
            // ink target, so the travel is the only offset.
            val logoTopScreenDp = com.gratis.app.ui.GREETING_IDLE_LOGO_DP + GREETING_IDLE_EXTRA_PAD_DP +
                greetingOffsetNowPx / densityPx
            val greetingAlpha = com.gratis.app.ui.greetingSafetyAlpha(logoTopScreenDp)
            LaunchedEffect(greetingAlpha, greetingOffsetNowPx, cardTopPx) {
                // G1: THE LOGGED y IS THE INK TOP, because every number the owner quotes (980 closed,
                // 590 open, ...) is the top of the ring's visible ink, while the box he is drawn in sits
                // GREETING_RING_INK_INSET_PX = 48.21 px ABOVE it. greetsTopPx is the box edge that Compose
                // measures, so the inset is added here - one number in the log, the one he compares.
                android.util.Log.d(
                    "GratisGreeting",
                    "greetTop=${(greetingTopPx + greetingOffsetNowPx + GREETING_RING_INK_INSET_PX).toInt()} " +
                        "greetTY=${greetingOffsetNowPx.toInt()} " +
                        "greetAlpha=$greetingAlpha cardTop=${cardTopPx.toInt()} contentTop=${contentTopPx.toInt()}"
                )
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
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        greetingCentrePx = (b.top + b.bottom) / 2f
                    }
                    .graphicsLayer { translationY = greetingOffsetNowPx; alpha = greetingAlpha },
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
                    modifier = Modifier.testTag("greeting_logo").onGloballyPositioned { coords ->
                        greetingTopPx = coords.boundsInRoot().top
                    }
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
                        .onGloballyPositioned { coords ->
                            greetingBottomPx = coords.boundsInRoot().bottom
                        }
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
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // C5. The list follows a new reply while the reader is at its end, and never yanks the
            // view away from a reader who has scrolled up into the history. Two frames are allowed
            // before the end is read, because the new words have to be measured first.
            val lastLength = messages.lastOrNull()?.text?.length ?: 0
            // The end of the list as it was before this change arrived, so "was the reader at the end"
            // is answered by the OLD geometry, not by the geometry the new words just grew.
            var lastMaxValue by remember { mutableStateOf(0) }
            val followSlack = 48.dp
            val followDensity = LocalDensity.current
            LaunchedEffect(messages.size, lastLength, streaming) {
                val slack = with(followDensity) { followSlack.toPx() }
                val wasAtEnd = lastMaxValue > 0 && listScroll.value >= lastMaxValue - slack
                // GLIDE, DO NOT SNAP. This used scrollTo, which TELEPORTS the list to the bottom on every
                // streamed chunk - so a reply appeared to stutter downwards in jumps rather than flow, and
                // that is the single biggest reason the chatting felt mechanical next to the reference.
                // animateScrollTo is the smooth version: each new word nudges the list and it eases after
                // it. The duration is short on purpose (rule 56 band): a long animation would fall behind
                // a fast stream and fight the next chunk. `wasAtEnd` still gates it, so a reader who has
                // scrolled up is never yanked back down.
                if (wasAtEnd && listScroll.maxValue > 0) {
                    listScroll.animateScrollTo(listScroll.maxValue)
                }
                lastMaxValue = listScroll.maxValue
            }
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
                        }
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
            if (listScroll.canScrollForward) {
                ScrollToBottomButton(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    onClick = { listScroll.dispatchRawDelta((listScroll.maxValue - listScroll.value).toFloat()) }
                )
            }
            }
        }
        if (error.isNotBlank()) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Add or check a provider key in Settings.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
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
        if (attachmentName.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Attached: $attachmentName", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.TextButton(onClick = {
                    attachmentName = ""
                    attachmentText = ""
                    attachmentImage = null
                    attachmentImageMime = null
                }, modifier = Modifier.testTag("remove_attachment")) {
                    Text("Remove")
                }
            }
        }
        val modelOption = com.gratis.app.data.ProviderCatalog.modelOption(
            preferences.selectedProvider(), preferences.selectedModel()
        )
        val modelLabel = (modelOption?.displayName ?: preferences.selectedModel()) + " " +
            preferences.effort().replaceFirstChar { it.uppercase() }
        var showModelSheet by remember { mutableStateOf(false) }
        VoiceComposer(
            modelLabel = modelLabel,
            onModelClick = { showModelSheet = true },
            onCardTop = { cardTopPx = it },
            onProgress = { cardProgress = it },
            onPosition = { cardPosition = it },
            onTextLines = { textLines = it },
            onHasText = { composerHasText = it },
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
            imeOverridePx = imeOverridePx,
        )
        if (showModelSheet) {
            com.gratis.app.ui.ModelPickerSheet(
                preferences = preferences,
                onDismiss = { showModelSheet = false }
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
    onFeedback: (String) -> Unit
) {
    val user = message.role == "user"
    var actionsExpanded by remember(message.id) { mutableStateOf(false) }
    // B4. Reference 04 is a reply that is still arriving: it carries NO action row. Reference 05 is a
    // finished reply: it carries the six grey glyphs and, under the LAST reply only, the small line that
    // says the model can be wrong. Both facts are decided here rather than by the text being non-blank,
    // which is what showed a row over a half-written answer before.
    val replyFinished = !user && !(isLastMessage && replyStillStreaming)
    Column(modifier = Modifier.fillMaxWidth()) {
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
            val image = remember(message.attachmentPath) { attachmentStore.readBitmap(message.attachmentPath)?.asImageBitmap() }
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

// A (2026-12-23): THE BOX-SYNCED CLOCKS. On keyboard open the logo follows the owner's measured frames,
// ONE VALUE PER 41.7 ms, as fractions of the distance: 17, 51, 71, 86, 93, 96, 98, 100 %. On close it
// follows the box's own close clock (VoiceComposer's CLOSE_Q: 0.22/0.52/0.74/0.87/0.92/0.96/0.99/1 at
// 42/83/124/165/206/247/330/412 ms) - "same timing as the box". Line-count changes keep the G2 stops
// above (GREETING_MOVE_STOP_MS / GREETING_MOVE_STOP_FRACTION).
internal const val GREETING_OPEN_FRAME_MS = 41.7f
internal val GREETING_OPEN_STOP_MS = longArrayOf(0L, 42L, 83L, 125L, 167L, 208L, 250L, 292L, 334L)
internal val GREETING_OPEN_STOP_FRACTION =
    floatArrayOf(0f, 0.17f, 0.51f, 0.71f, 0.86f, 0.93f, 0.96f, 0.98f, 1f)
/** The box's own close clock stops (CLOSE_MS / CLOSE_Q): the fraction of the distance already covered. */
internal val GREETING_CLOSE_STOP_MS = longArrayOf(0L, 42L, 83L, 124L, 165L, 206L, 247L, 330L, 412L)
internal val GREETING_CLOSE_STOP_FRACTION =
    floatArrayOf(0f, 0.22f, 0.52f, 0.74f, 0.87f, 0.92f, 0.96f, 0.99f, 1f)

/** Linear lookup in a (ms, fraction) stop table; clamped outside it. */
private fun greetingStopFraction(ms: LongArray, fractions: FloatArray, elapsedMs: Long): Float {
    val last = ms.lastIndex
    if (elapsedMs <= ms[0]) return fractions[0]
    if (elapsedMs >= ms[last]) return fractions[last]
    for (i in 1..last) {
        if (elapsedMs <= ms[i]) {
            val t0 = ms[i - 1]
            val t1 = ms[i]
            val t = (elapsedMs - t0).toFloat() / (t1 - t0).toFloat()
            return fractions[i - 1] + (fractions[i] - fractions[i - 1]) * t
        }
    }
    return fractions[last]
}

internal fun greetingOpenFractionAt(elapsedMs: Long): Float =
    greetingStopFraction(GREETING_OPEN_STOP_MS, GREETING_OPEN_STOP_FRACTION, elapsedMs)

internal fun greetingCloseFractionAt(elapsedMs: Long): Float =
    greetingStopFraction(GREETING_CLOSE_STOP_MS, GREETING_CLOSE_STOP_FRACTION, elapsedMs)

/**
 * THE ABSOLUTE VALUE AT A FRACTION OF THE WAY FROM [startPx] TO [targetPx]. This is the one line the
 * old bug was missing: the spec used to put the bare fraction (0.30, 0.75, ...) into the keyframes as if
 * it were a position, so an Animatable holding roughly -390 px only ever reached 1.0 px.
 */
internal fun greetingOffsetAtFraction(startPx: Float, targetPx: Float, fraction: Float): Float =
    startPx + (targetPx - startPx) * fraction.coerceIn(0f, 1f)

/** Keyboard open/close: the box's clocks, written as ABSOLUTE keyframes from (start, target, fraction). */
internal fun greetingBoxMoveSpec(startPx: Float, targetPx: Float, opening: Boolean): KeyframesSpec<Float> {
    val ms = if (opening) GREETING_OPEN_STOP_MS else GREETING_CLOSE_STOP_MS
    val fraction = if (opening) GREETING_OPEN_STOP_FRACTION else GREETING_CLOSE_STOP_FRACTION
    return keyframes {
        durationMillis = ms.last().toInt()
        for (i in ms.indices) {
            greetingOffsetAtFraction(startPx, targetPx, fraction[i]) at ms[i].toInt()
        }
    }
}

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
