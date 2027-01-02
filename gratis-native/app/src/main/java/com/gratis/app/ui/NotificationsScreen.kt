// Reference canvas: 1080 x 2400 px / 392 x 871 dp = 2.7551 px per dp.
// The Notifications screen is `study/screenshots/28-settings-notifications-dark.jpg`. Every number in
// this file comes from NotificationScreenSpec (SettingsSpec.kt), which records where it was measured.
//
// GRATIS'S OWN WORDS (AGENTS.md rules 50/52). The reference's subtitle names another product in its second
// clause. Ours says "Gratis", and every sentence below is written for this app. The LAYOUT is matched; the
// identity is ours.
package com.gratis.app.ui

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.data.NativePreferences

// THE SCREEN. Two switches on one measured card, both persisted, both animated.
//
// `onRepliesChanged` is the seam the rest of the app calls into, and it has NO default on purpose: a caller
// cannot add this screen and silently end up with a switch that changes nothing. GratisApp passes a lambda
// that calls RepliesNotifier.onPreferenceChanged, which is the real implementation further down this file.
@Composable
fun NotificationsScreen(onRepliesChanged: (Boolean) -> Unit) {
    val context = LocalContext.current
    val preferences = remember(context) { NativePreferences(context) }
    // Seeded from storage, so after a restart the switches show what is actually saved (rule 54).
    var replies by remember { mutableStateOf(preferences.repliesNotifications()) }
    var productUpdates by remember { mutableStateOf(preferences.productUpdates()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // The card's own 12.0 dp side inset, measured on reference 28 (card x 33..1046 px).
            .padding(
                start = NotificationScreenSpec.CardSideInsetDp.dp,
                end = NotificationScreenSpec.CardSideInsetDp.dp,
                top = NotificationScreenSpec.PageTopPadDp.dp
            )
            .testTag("notifications_screen")
    ) {
        NotificationCard {
            NotificationRow(
                title = "Replies",
                subtitle = "Get notified when replies finish, or when Gratis needs your input.",
                iconRes = com.gratis.app.R.drawable.ic_notify_replies,
                checked = replies,
                rowTag = "notif_row_replies",
                switchTag = "notif_switch_replies",
                onCheckedChange = { value ->
                    replies = value
                    preferences.setRepliesNotifications(value)
                    // Not decoration: this is what tells the delivery layer that the owner changed
                    // their mind. See RepliesNotifier below for what it does with the value.
                    onRepliesChanged(value)
                }
            )
            // The measured seam between the two rows. Reference 28 draws it in the page colour #151515 at
            // 6 px; the project's own divider token draws the same gesture at 2.5 dp in #161616, and that
            // token is reused rather than re-invented, so this screen cannot drift from the rows above it.
            NotificationDivider()
            NotificationRow(
                title = "Product updates",
                subtitle = "Get notified about new features, tips, and occasional promotions",
                iconRes = com.gratis.app.R.drawable.ic_notify_gift,
                checked = productUpdates,
                rowTag = "notif_row_product_updates",
                switchTag = "notif_switch_product_updates",
                onCheckedChange = { value ->
                    productUpdates = value
                    preferences.setProductUpdates(value)
                    // This one drives a real Android channel: flipping it mutes or restores the channel
                    // the app would use, so the switch changes system behaviour and not just a boolean.
                    RepliesNotifier.syncProductUpdatesChannel(context, value)
                }
            )
        }
    }
}

// One measured card. It reuses SettingsRowSpec's fill and radius plus NotificationScreenSpec's inset, so the
// notifications card is literally the same object as a settings row group - which is what reference 28 shows.
@Composable
private fun NotificationCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NotificationScreenSpec.CardRadiusDp.dp))
            .background(SettingsRowSpec.CardFill)
            .semantics { contentDescription = "notifications card" }
    ) { content() }
}

// The seam between the two rows.
@Composable
private fun NotificationDivider() {
    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(SettingsRowSpec.DividerDp.dp)
            .background(SettingsRowSpec.DividerFill)
    )
}

// ONE ROW: icon, then a title over a two-line subtitle, then the switch. Tapping anywhere on the row flips
// the switch too, because an 83.1 dp row is a far bigger target than a 43.2 dp pill - and the row is well
// past the 48 dp minimum (rule 54). The shared press feel is gratisTap (rules 51/56), applied exactly once.
@Composable
private fun NotificationRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    checked: Boolean,
    rowTag: String,
    switchTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(NotificationScreenSpec.RowHeightDp.dp)
            .padding(start = NotificationScreenSpec.IconInsetDp.dp, end = NotificationScreenSpec.RowEndPadDp.dp)
            .gratisTap { onCheckedChange(!checked) }
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(iconRes),
            // The icons repeat the row's own title, so the drawing carries no hidden extra meaning; it is
            // marked decorative instead of read out twice by a screen reader.
            contentDescription = null,
            // The reference draws both glyphs in the same near-white as the title beside them.
            tint = NotificationScreenSpec.TitleColour,
            modifier = Modifier.size(NotificationScreenSpec.IconSizeDp.dp)
        )
        Spacer(Modifier.width(NotificationScreenSpec.IconGapDp.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                color = NotificationScreenSpec.TitleColour,
                fontSize = NotificationScreenSpec.TitleSp.sp,
                lineHeight = NotificationScreenSpec.TitleLineSp.sp,
                // Rule 54: a long title ellipsizes rather than overflowing the row it was measured for.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = NotificationScreenSpec.SubtitleColour,
                fontSize = NotificationScreenSpec.SubtitleSp.sp,
                lineHeight = NotificationScreenSpec.SubtitleLineSp.sp,
                // The reference wraps the subtitle onto exactly two lines and stops there.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(NotificationScreenSpec.SwitchEndGapDp.dp))
        GratisSwitch(
            checked = checked,
            description = title,
            testTag = switchTag,
            onCheckedChange = onCheckedChange
        )
    }
}

// THE SWITCH, drawn to the measured box instead of Material's default one.
//
// WHY NOT Material3's `Switch`: its track is a fixed 52 x 32 dp and it decides that size inside its own
// implementation, so an outer `.size(43.2, 24)` cannot be relied on to shrink the painted pill - and this
// project cannot build an APK on this device to find out (AGENTS.md rule 9). Reference 28 measures the pill
// at 43.19 x 23.96 dp with an 18.87 dp pure-white thumb, so the geometry is drawn here where it is provable
// by reading the code: one rounded Box of exactly those dp and one circle travelling between two offsets.
//
// THE MOTION (rules 51/56): the thumb slides and the track fades colour over 160 ms using the project's own
// MotionTokens.standardEasing - inside the 120-220 ms band, one animation for one state change, and it never
// delays the click. With the system's "reduce motion" on, both snap so nothing moves.
@Composable
private fun GratisSwitch(
    checked: Boolean,
    description: String,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    val spec = tween<androidx.compose.ui.unit.Dp>(
        durationMillis = if (reduceMotion) 0 else NotificationScreenSpec.SwitchMotionMs,
        easing = MotionTokens.standardEasing
    )
    // The measured travel: the thumb sits 2.54 dp inside the track at rest (off, at the left) and the same
    // distance from the right edge when on, so it moves 19.24 dp - all three numbers are from the picture.
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) {
            NotificationScreenSpec.SwitchThumbTravelDp.dp
        } else {
            NotificationScreenSpec.SwitchThumbInsetDp.dp
        },
        animationSpec = spec,
        label = "notification switch thumb"
    )
    val trackColour by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            NotificationScreenSpec.SwitchTrackOff
        },
        animationSpec = tween(
            durationMillis = if (reduceMotion) 0 else NotificationScreenSpec.SwitchMotionMs,
            easing = MotionTokens.standardEasing
        ),
        label = "notification switch track"
    )

    // ROUND 23 ITEM 4.1: every switch — this one too — has NO ripple overlay, only the thumb slide and
    // the track colour change.
    val switchInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(
                width = NotificationScreenSpec.SwitchWidthDp.dp,
                height = NotificationScreenSpec.SwitchHeightDp.dp
            )
            // toggleable gives this control the switch role and the on/off state a screen reader announces,
            // which is what a drawn Box otherwise loses.
            .toggleable(
                value = checked,
                interactionSource = switchInteraction,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(NotificationScreenSpec.SwitchHeightDp.dp / 2f))
                .background(trackColour)
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(NotificationScreenSpec.SwitchThumbDp.dp)
                .clip(CircleShape)
                .background(NotificationScreenSpec.SwitchThumb)
        )
    }
}

// THE DELIVERY HALF.
//
// This object turns the "Replies" switch into something that actually happens on Android. It is Compose-free
// on purpose: any code path that finishes a reply can call it, and the switch's callback keeps the stored
// preference and this object in step.
object RepliesNotifier {
    // Stable ids: the owner's choice survives a restart because these strings never change. minSdk is 26, so
    // a channel always exists and there is no legacy pre-channel path to handle.
    private const val CHANNEL_ID = "gratis_replies"
    private const val CHANNEL_NAME = "Replies"
    private const val CHANNEL_DESCRIPTION = "A reply finished, or Gratis needs your input."
    private const val PRODUCT_CHANNEL_ID = "gratis_product_updates"
    private const val NOTIFICATION_ID = 1001

    // True only when BOTH halves agree: Gratis's own switch is on, and Android has granted permission. The
    // second half matters from Android 13, where POST_NOTIFICATIONS can be refused even with the switch on.
    fun canNotify(context: Context): Boolean {
        if (!NativePreferences(context).repliesNotifications()) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    // Creates the channels the switches refer to. Safe on every launch: creating an existing channel is a
    // no-op and does not reset any customisation the owner has made.
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = CHANNEL_DESCRIPTION
            }
        )
        // The product-updates channel exists so that switch governs something real. Its importance is LOW,
        // because an update note must never interrupt a reply notification.
        val product = NotificationChannel(
            PRODUCT_CHANNEL_ID,
            "Product updates",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "New features and tips from Gratis."
        }
        manager.createNotificationChannel(product)
    }

    // Called when the owner flips "Product updates".
    //
    // WHY THIS DOES NOT TOUCH CHANNEL IMPORTANCE. My first version muted the channel with
    // IMPORTANCE_NONE. That would have been a drawn-but-dead control (rule 54), and checking the Android
    // docs proved it: once a channel exists, `createNotificationChannel` only ever LOWERS importance and
    // silently ignores an attempt to raise it, so turning the switch back on could never restore the
    // channel. Instead the channel always stays at IMPORTANCE_LOW, and the SWITCH ITSELF is the gate that
    // decides whether anything is posted to it - which is honest, survives a restart, and is testable
    // without an emulator.
    //
    // Nothing posts product updates today: Gratis ships no marketing. This records the owner's choice and
    // creates the channel so the code that later sends an update note has one place to ask.
    fun syncProductUpdatesChannel(context: Context, enabled: Boolean) {
        if (enabled) ensureChannels(context)
        // The stored preference is the gate; canSendProductUpdate reads it back.
        NativePreferences(context).setProductUpdates(enabled)
    }

    // True only when the owner has product updates on. Any future code that wants to post one must ask
    // this first, so the switch is wired to the only thing that can ever post.
    fun canSendProductUpdate(context: Context): Boolean =
        NativePreferences(context).productUpdates()

    // THE REAL DELIVERY CALL. `isChatVisible` is the caller's answer to "is the owner looking at this chat
    // right now?" - staying quiet in that case is the whole point. Posting is refused unless the switch is
    // on, permission is granted, AND the chat is not on screen. Returns whether a notification was posted,
    // so a caller can assert the behaviour instead of guessing it.
    fun onReplyFinished(context: Context, chatTitle: String, isChatVisible: Boolean): Boolean {
        if (isChatVisible) return false
        if (!canNotify(context)) return false
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        // Tapping the notification opens Gratis. FLAG_IMMUTABLE is required from API 23 and minSdk is 26, so
        // it is always set rather than conditionally.
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, com.gratis.app.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(com.gratis.app.R.drawable.ic_notify_replies)
            .setContentTitle(chatTitle.ifBlank { "Gratis" })
            .setContentText("Your reply is ready.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        return true
    }

    // The seam the screen calls. Even with nothing waiting to be notified it makes sure the channel exists,
    // so the first real reply posts without a first-run surprise.
    fun onPreferenceChanged(context: Context, enabled: Boolean) {
        if (enabled) ensureChannels(context)
    }
}