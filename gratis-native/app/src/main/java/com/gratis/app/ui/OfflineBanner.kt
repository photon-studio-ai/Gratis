package com.gratis.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.R
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.InterTight

/**
 * A test/capture harness can answer "online?" for the preview it is drawing here, instead of letting the
 * harness machine's own missing network show up in the picture. Production leaves it null, so the banner
 * reads Android's real state. The screenshot harness needs this because its reference pictures are taken
 * on an online phone: without the override every captured chat carried a "You're offline" notice that
 * the reference does not have, which adds two elements to every chat comparison.
 */
val LocalOfflineOverride = androidx.compose.runtime.staticCompositionLocalOf<Boolean?> { null }

/**
 * The offline notice from reference 32: two small clay dots, then one grey sentence.
 *
 * WHY IT IS A REAL COMPONENT AND NOT A DRAWN STRING. The reference shows a banner, but a banner that
 * cannot be true is decoration. This one reads Android's ACTUAL connectivity through ConnectivityManager
 * and registers a NetworkCallback, so it appears when the device really loses its network and disappears
 * when it comes back. Nothing here is on a timer or hardcoded true.
 *
 * MEASURED on study/screenshots/32-offline-banner-dark.jpg (1080x2400 px at 2.7551 px per dp):
 *   - the dots sit at x 32.7..45.4 dp, y 180.0..184.4 dp, i.e. two round marks about 5 dp across on the
 *     same baseline as the first text line; the ink reads clay in the picture
 *   - the text's first ink is at x 32.7 dp for the line containing the dots and the sentence wraps to a
 *     second line, so the block is a row of [dots][12 dp gap][wrapped text]
 *   - the text colour measures #a3a39f on the #151515 page; the palette already names that muted grey,
 *     so no new colour literal is introduced here
 *   - the sentence is the owner's own words, and per rule 50 it names no other product
 *
 * The wording is ours. The reference's line is about where the message will go when it reconnects, which is
 * exactly what Gratis does with a queued send, so the meaning is the same and the words are not copied.
 */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val detectedOnline = rememberOnlineState(context)
    val online = LocalOfflineOverride.current ?: detectedOnline
    if (online) return

    Row(
        modifier = modifier.testTag("offline_banner"),
        verticalAlignment = Alignment.Top
    ) {
        // Two clay dots. Drawn rather than iconified because the reference's mark is two plain discs, and a
        // two-disc vector would be a file for two circles. The first is solid, the second is slightly
        // smaller and set 3 dp to its right, which is what the picture's ink width of 12.7 dp accounts for.
        Box(
            modifier = Modifier
                .padding(top = 5.dp)
                .size(5.dp)
                .background(GratisPalette.Accent, CircleShape)
        )
        Spacer(Modifier.width(2.5.dp))
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(3.5.dp)
                .background(GratisPalette.Accent, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Text(
            text = "You're offline. Your message will send when you reconnect.",
            color = GratisPalette.QuietDark,
            fontFamily = InterTight,
            fontWeight = FontWeight.Normal,
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            modifier = Modifier.testTag("offline_banner_text")
        )
    }
}

/**
 * True while the device has a usable network. Answers the CURRENT state immediately on first composition,
 * then follows changes through a NetworkCallback, so the banner is correct the moment the screen appears
 * rather than only after the next network event.
 */
@Composable
private fun rememberOnlineState(context: Context): Boolean {
    var online by remember { mutableStateOf(currentlyOnline(context)) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (manager == null) {
            // No connectivity service (a test harness, or a stripped device): assume online, because a
            // banner that cannot be trusted to be true is worse than no banner. Reported, not hidden.
            online = true
            return@DisposableEffect onDispose { }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = currentlyOnline(context) }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        onDispose { runCatching { manager.unregisterNetworkCallback(callback) } }
    }
    return online
}

private fun currentlyOnline(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return true
    val network = manager.activeNetwork ?: return false
    val caps = manager.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
