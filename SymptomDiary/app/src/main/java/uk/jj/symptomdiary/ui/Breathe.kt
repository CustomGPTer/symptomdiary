// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Slow breathing over the dusk sky: the sun rises and grows on the way in and sinks on the way out. In rough-day mode it's
 * almost dark, and with reduced motion the sun stays still and only the words and the count change.
 */
@Composable
fun BreatheScreen(store: Store, platform: Platform, nav: Nav) {
    val s by store.settings.collectAsState(); val still = s.reduceMotion; val rough = s.rough
    var pick by rememberSaveable { mutableIntStateOf(0) }; var minutes by rememberSaveable { mutableIntStateOf(1) }
    var going by rememberSaveable { mutableStateOf(false) }; var time by remember { mutableFloatStateOf(0f) }; var done by remember { mutableStateOf(false) }
    val b = Breathing.all[pick]; val total = Breathing.seconds(b, minutes)
    DisposableEffect(going) { platform.awake(going); if (rough) platform.dim(true); onDispose { platform.awake(false); platform.dim(false) } }
    LaunchedEffect(going) {
        if (!going) return@LaunchedEffect
        time = 0f; val from = withFrameNanos { it }
        while (time < total) withFrameNanos { time = (it - from) / 1e9f }
        going = false; done = true
    }
    OnBack(going) { going = false }
    val now = Breathing.at(b, if (going) time else 0f)
    val full = if (going) now.full else 0.35f
    // Before it starts, the sun sits in the space above the choices, however small the phone.
    var top by remember { mutableFloatStateOf(0f) }
    val sky = if (rough) listOf(Color(0xFF070509), Color(0xFF110C15), Color(0xFF1B121C)) else listOf(Color(0xFF241433), Color(0xFF5B2B58), Color(0xFFB8587A), Color(0xFFF0A67F))
    val ink = if (rough) Color(0xFFC9B9C4) else Color(0xFFFFF8F3); val soft = ink.copy(alpha = 0.84f)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(sky))) {
        Canvas(Modifier.fillMaxSize()) {
            val f = if (still) 0.5f else full; val dimmer = if (rough) 0.28f else 1f
            val bar = 72.dp.toPx() + 24.dp.toPx(); val room = (if (top > 0f) top else size.height * 0.55f) - bar
            val c = Offset(size.width / 2, if (going) size.height * (0.44f - 0.07f * f) else bar + room / 2); val r = if (going) minOf(size.width, size.height * 0.6f) * (0.15f + 0.13f * f) else minOf(size.width * 0.19f, room * 0.36f).coerceAtLeast(0f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD2A8).copy(alpha = 0.55f * dimmer), Color(0xFFFFB98A).copy(alpha = 0.18f * dimmer), Color.Transparent), c, r * 2.7f), r * 2.7f, c)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3E2).copy(alpha = 0.96f * dimmer), Color(0xFFFFC79C).copy(alpha = 0.9f * dimmer)), c, r), r, c)
            listOf(Triple(0.60f, 0.030f, 0xFF7E3A66L), Triple(0.68f, 0.026f, 0xFF5B2B58L), Triple(0.77f, 0.022f, 0xFF3A1C40L)).forEachIndexed { i, (y, amp, colour) ->
                val w = Path().apply { moveTo(0f, size.height); for (k in 0..60) { val u = k / 60f; lineTo(size.width * u, size.height * (y - 0.03f * f * (3 - i) / 3f) + size.height * amp * sin(u * (2.6f + i) * PI.toFloat() + i * 1.7f)) }; lineTo(size.width, size.height); close() }
                drawPath(w, Color(colour).copy(alpha = if (rough) 0.35f else 0.82f))
            }
            if (going) { val part = (time / total).coerceIn(0f, 1f); val y = size.height - 3.dp.toPx(); drawLine(ink.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 6.dp.toPx()); drawLine(ink.copy(alpha = 0.85f), Offset(0f, y), Offset(size.width * part, y), 6.dp.toPx(), StrokeCap.Round) }
        }
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).testTag("breathe_close").clickable(role = Role.Button) { if (going) going = false else nav.back() }, contentAlignment = Alignment.Center) { Icon(if (going) Icons.Outlined.Close else Icons.AutoMirrored.Outlined.ArrowBack, if (going) t("Stop") else t("Back"), tint = ink) }
                if (!going) Text(t("Slow breathing"), style = Type.title, color = ink)
            }
            if (going) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t(now.step.word), style = Type.display.copy(fontSize = Type.display.fontSize * 1.1f), color = ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("breath_word"))
                    Text("${now.left}", style = Type.display.copy(fontSize = 40.sp), color = soft)
                }
            } else {
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInRoot().y }.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 14.dp)) {
                    if (done) { Text(t("That's it. Take your time."), style = Type.title, color = ink); Gap(12.dp) }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Breathing.all.forEachIndexed { i, x -> Choice(t(x.name), i == pick, ink, "breath_${x.id}") { pick = i } } }
                    Gap(8.dp); Text(t(b.about), style = Type.body, color = soft); Gap(14.dp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3, 5).forEach { m -> Choice(t("%d min", m), m == minutes, ink, "min_$m") { minutes = m } } }
                    Gap(18.dp)
                    Box(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(29.dp)).background(if (rough) Color(0xFF2B2130) else Color(0xFFFFF3E8)).testTag("breathe_start").clickable(role = Role.Button) { done = false; going = true }.padding(14.dp), contentAlignment = Alignment.Center) { Text(if (done) t("Again") else t("Begin"), style = Type.bodyMedium, color = if (rough) ink else Color(0xFF3A1C40)) }
                    Gap(14.dp); Text(t("Stop if you feel dizzy, and breathe the way that's easy for you. If breathing is hard or hurts, don't use this. Get help instead."), style = Type.small, color = soft)
                    Box(Modifier.heightIn(min = 48.dp).testTag("breath_help").clickable(role = Role.Button) { nav.urgent = UrgentCards.all.first { it.id == "breath" } }, contentAlignment = Alignment.CenterStart) { Text(t("When to get help now"), style = Type.bodyMedium, color = ink) }
                }
            }
        }
    }
}

@Composable
private fun Choice(text: String, on: Boolean, ink: Color, tag: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(if (on) ink.copy(alpha = 0.26f) else Color.Transparent).border(1.dp, ink.copy(alpha = if (on) 0.9f else 0.4f), CircleShape).testTag(tag).clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Text(text, style = Type.bodyMedium, color = ink) }
}
