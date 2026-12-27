// ROUND 14 (owner, 2026-12-28): THE ON-SCREEN DEBUG BOX — THIS BUILD ONLY (BuildConfig.DIAG_BUILD).
//
// Drawn by MainActivity as the LAST child of its root Box, i.e. above the chat AND above the preview
// overlay, so it stays on screen when the preview closes and after the app restarts (its data is loaded
// from the persisted diagnostic file by VideoPreviewDiag.install on every launch).
//
// It shows what the owner asked for after a failure:
//   * what closed the preview (X / BACK / STATE_RESET-blocked / PLAYER_ERROR / CRASH / PROCESS_END),
//   * the exception name and message, and (in the expanded view) the top 5 stack lines,
//   * the URI type (content / file / none, with authority),
//   * the build commit hash,
//   * a Copy button that puts all of the above plus the last events on the clipboard.
// The text area takes no taps (no pointer input), so it never blocks the preview's own controls.
package com.gratis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val DiagPanel = Color(0xF0121212)
private val DiagInk = Color(0xFFFFD479)
private val DiagText = Color(0xFFEDEDEA)
private val DiagMuted = Color(0xFFB9B9B4)
private val DiagButton = Color(0xFF2E2E2C)

@Composable
fun PreviewDiagBox(modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    var expanded by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600)
            copied = false
        }
    }
    Column(
        modifier
            .widthIn(max = 372.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(DiagPanel)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("preview_diag_box")
    ) {
        Text(
            "DIAG ${VideoPreviewDiag.buildCommit}",
            color = DiagInk,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            modifier = Modifier.testTag("preview_diag_title"),
        )
        DiagLine(VideoPreviewDiag.stateLine, "preview_diag_state")
        DiagLine(VideoPreviewDiag.closeLine, "preview_diag_closed")
        DiagLine(VideoPreviewDiag.exceptionLine, "preview_diag_exception")
        DiagLine(VideoPreviewDiag.uriLine, "preview_diag_uri")
        DiagLine(VideoPreviewDiag.playerLine, "preview_diag_player")
        Row(modifier = Modifier.padding(top = 2.dp)) {
            DiagButton(if (copied) "Copied" else "Copy", "preview_diag_copy") {
                clipboard.setText(AnnotatedString(VideoPreviewDiag.copyText()))
                copied = true
            }
            DiagButton(if (expanded) "Less" else "More", "preview_diag_more") {
                expanded = !expanded
            }
            if (VideoPreviewDiag.crashShown) {
                DiagButton("Clear", "preview_diag_clear") { VideoPreviewDiag.clearCrash() }
            }
        }
        if (expanded) {
            DiagLine("build: ${VideoPreviewDiag.buildCommit}", "preview_diag_build")
            if (VideoPreviewDiag.crashBlock.isNotBlank()) {
                Text(
                    VideoPreviewDiag.crashBlock.trim(),
                    color = DiagText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    modifier = Modifier.padding(top = 4.dp).testTag("preview_diag_crash"),
                )
            }
            Text(
                "---- last events ----",
                color = DiagMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                VideoPreviewDiag.lines.takeLast(16).joinToString("\n"),
                color = DiagMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                modifier = Modifier.testTag("preview_diag_events"),
            )
        }
    }
}

@Composable
private fun DiagLine(text: String, tag: String) {
    Text(
        text,
        color = DiagText,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun DiagButton(label: String, tag: String, onClick: () -> Unit) {
    Text(
        label,
        color = DiagInk,
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        modifier = Modifier
            .padding(end = 6.dp, top = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(DiagButton)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag(tag),
    )
}
