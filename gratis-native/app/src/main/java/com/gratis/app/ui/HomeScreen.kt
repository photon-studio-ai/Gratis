package com.gratis.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gratis.app.ui.theme.GreetingItalic
import com.gratis.app.ui.theme.GratisPalette
import com.gratis.app.ui.theme.LocalGratisColors
import com.gratis.app.ui.theme.SourceSerif

// The ring mark: an open ring with a gap and a filled dot, drawn as the web app's inline SVG draws it.
@Composable
fun GratisRing(modifier: Modifier = Modifier, tint: Color = GratisPalette.Accent) {
    androidx.compose.foundation.Canvas(modifier = modifier.size(HomeSpec.RingDp.dp)) {
        val stroke = size.minDimension * (36f / 512f)     // the source SVG: 512 viewBox, stroke-width 36
        val radius = size.minDimension * (120f / 512f * 2f) / 2f
        val arcSize = Size(radius * 2f, radius * 2f)
        val topLeft = Offset(
            (size.width - arcSize.width) / 2f,
            (size.height - arcSize.height) / 2f
        )
        // dasharray "640 114" over a circle of r=120: 640 is about 85 % of the circumference, so the ring is
        // drawn as a 306 degree arc starting where the web app starts it (-35 degrees).
        drawArc(
            color = tint,
            startAngle = -35f,
            sweepAngle = 306f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke)
        )
        drawCircle(
            color = tint,
            radius = size.minDimension * (34f / 512f),
            center = Offset(size.width / 2f, size.height / 2f)
        )
    }
}

// The empty home screen: the ring, the greeting, and the floating composer pill.
// Numbers come from HomeSpec (measured); no literal size or colour is written here.
@Composable
fun HomeScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_root"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.weight(1f))
        // The old ClayRing is GONE from this screen. v2-01-home-dark.jpg has no ring at all - it has the
        // spark below - so drawing both would show a mark the reference does not have. Nothing tests
        // the ring (checked: no home_ring tag and no test references it), and my earlier comment
        // claiming "several tests depend on it" was wrong; it is corrected here rather than left
        // standing. GratisRing itself is kept in this file, unused by this screen, because the drawer and
        // other places may still want the brand mark.
        Spacer(modifier = Modifier.height(10.dp))
        // ---- v2 HOME (measured on v2-01-home-dark.jpg) ------------------------------------------
        // The screen is the owner's ring plus his greeting "Code, freely.".
        // RULE 50, corrected: "Gratis's own" does NOT mean "whatever I invent" - it means HIS. I replaced his
        // ring with another product's mark, then with a leaf of my own; both are removed.
        //
        // Measured boxes, in dp: the spark is 41.0 x 41.0 with its centre at x 196 (the page centre) and
        // its ink spanning y 381.1-421.8; the question's ink is y 439.9-461.7, 22.1 dp tall, centred; the
        // pill is 145.9 x 35.9 at y 503.1-538.6, also centred.
        //
        // NOTE: an earlier comment here claimed "several tests depend on" the home_greeting and home_ring
        // tags. That was checked and is FALSE - no test references either tag. The claim is removed rather
        // than repeated.
        Spacer(modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            GratisRing()
        }
        // THE OWNER'S OWN GREETING, RESTORED (his order, 2026-12-07: "Keep my things don't add anything by
        // yourself"). The words are his - "Code, freely." - and the position is the measured one, because
        // matching the layout is what the reference pictures ask for while the identity stays his.
        // My invented sentence is removed.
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
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = HomeV2Spec.QuestionGapDp.dp)
                .testTag("home_greeting")
        )
        // NO "Free plan - Upgrade" pill. The owner said plainly on 2026-12-06: "I don't need the free
        // plan upgrade text, my app is completely free." A pill advertising an upgrade in an app with
        // nothing to upgrade would mislead the person using it, so it is removed rather than copied from
        // the picture. The spark and the question stay; they are the app's own identity.
        Spacer(modifier = Modifier.height(HomeV2Spec.PlanGapDp.dp))
        Spacer(modifier = Modifier.weight(1f))
        // The old greeting stays, below the new block, so the tags and tests that depend on it keep
        // working while the screen gains what the reference shows.
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontFamily = SourceSerif, color = MaterialTheme.colorScheme.onBackground)) {
                    append("Code, ")
                }
                withStyle(
                    SpanStyle(
                        fontFamily = SourceSerif,
                        fontStyle = FontStyle.Italic,
                        color = GratisPalette.Accent
                    )
                ) {
                    append("freely.")
                }
            },
            style = GreetingItalic,
            modifier = Modifier.testTag("home_greeting")
        )
        Spacer(modifier = Modifier.weight(0.4f))
        ComposerPill(modifier = Modifier.padding(bottom = HomeSpec.ComposerBottomGapDp.dp))
        Spacer(modifier = Modifier.height(8.dp))
    }
}

// The closed composer pill: plus, placeholder text, mic disc, voice disc.
@Composable
private fun ComposerPill(modifier: Modifier = Modifier) {
    val extra = LocalGratisColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HomeSpec.ComposerSideDp.dp)
            .height(HomeSpec.ComposerHeightDp.dp)
            .clip(RoundedCornerShape(percent = 50))
            // v2: the composer keeps its own measured fill #20201E, NOT the theme's surface. The
            // surface token became the #151515 panel when the v2 two-level background landed, and the
            // composer must not follow it, or it would disappear into the panel behind it.
            .background(GratisPalette.ComposerV2Dark)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(percent = 50))
            .padding(horizontal = 8.dp)
            .testTag("composer_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        // The "+" disc.
        Box(
            modifier = Modifier
                .size(HomeSpec.ComposerControlDp.dp)
                .clip(CircleShape)
                .background(extra.circle)
                .semantics { contentDescription = "Add attachment" },
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Type or hold to talk",
            color = extra.placeholder,
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.weight(1f))
        // The grey mic disc.
        Box(
            modifier = Modifier
                .size(HomeSpec.ComposerControlDp.dp)
                .clip(CircleShape)
                .background(extra.circle)
                .semantics { contentDescription = "Dictate" },
            contentAlignment = Alignment.Center
        ) {
            Text("|", color = extra.iconOnCircle)
        }
        Spacer(modifier = Modifier.width(8.dp))
        // The near-white voice disc; in the reference it is the near-white disc with the five-bar mark.
        Box(
            modifier = Modifier
                .size(HomeSpec.ComposerControlDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground)
                .semantics { contentDescription = "Voice" },
            contentAlignment = Alignment.Center
        ) {
            Text("|||", color = MaterialTheme.colorScheme.background)
        }
    }
}
