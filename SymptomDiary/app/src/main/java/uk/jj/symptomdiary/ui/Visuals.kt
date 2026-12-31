// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.symptomdiary.logic.Body
import uk.jj.symptomdiary.logic.t
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun ease(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3 - 2 * c) }
private fun part(t: Float, from: Float, to: Float) = ease((t - from) / (to - from))

/** Colours of the sky at an hour of the day. It follows the clock and nothing else: never how someone is feeling. */
data class Sky(val top: Color, val middle: Color, val bottom: Color, val light: Color, val night: Boolean) {
    val ink: Color get() = if (night) Color(0xFFFFF7F4) else Color(0xFF3A2338)
}

/** In dark mode the daytime sky is dimmed as well: bright light hurts for some of the people this is for. */
fun skyAt(hour: Int, dark: Boolean = false): Sky = when {
    dark && hour in 5..8 -> Sky(Color(0xFF2D2140), Color(0xFF5B3A5C), Color(0xFF9A6263), Color(0xFFDDB08F), true)
    dark && hour in 9..16 -> Sky(Color(0xFF34253F), Color(0xFF5F4058), Color(0xFF8C5F66), Color(0xFFD9B79A), true)
    else -> skyAt(hour)
}

private fun skyAt(hour: Int): Sky = when (hour) {
    in 5..8 -> Sky(Color(0xFFD9B8D6), Color(0xFFF5C9C4), Color(0xFFFDE3C8), Color(0xFFFFE9C9), false)
    in 9..16 -> Sky(Color(0xFFF1D3DC), Color(0xFFFADFD6), Color(0xFFFFEEDC), Color(0xFFFFF3D9), false)
    in 17..20 -> Sky(Color(0xFF5A2F5C), Color(0xFFA9506F), Color(0xFFEFA27C), Color(0xFFFFD0A3), true)
    else -> Sky(Color(0xFF1F1430), Color(0xFF3B2148), Color(0xFF6B3A5E), Color(0xFFF5E6D8), true)
}

/** Slow layered waves under a quiet sun or moon. */
@Composable
fun DuskField(hour: Int, modifier: Modifier = Modifier) {
    val s = skyAt(hour, LocalPalette.current.dark)
    val still = LocalReduceMotion.current
    val move = if (still) null else rememberInfiniteTransition(label = "dusk")
    val drift = move?.animateFloat(0f, 1f, infiniteRepeatable(tween(26_000, easing = LinearEasing)), label = "drift")?.value ?: 0.2f
    val breath = move?.animateFloat(0f, 1f, infiniteRepeatable(tween(7_000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")?.value ?: 0.5f
    Canvas(modifier) {
        drawRect(Brush.verticalGradient(listOf(s.top, s.middle, s.bottom)))
        if (hour !in 5..20) {
            val stars = listOf(0.08f to 0.16f, 0.2f to 0.34f, 0.31f to 0.1f, 0.47f to 0.24f, 0.58f to 0.12f, 0.69f to 0.38f, 0.93f to 0.2f, 0.4f to 0.42f)
            stars.forEachIndexed { i, (x, y) -> drawCircle(Color.White.copy(alpha = 0.35f + 0.4f * (0.5f + 0.5f * sin(breath * PI.toFloat() + i * 1.3f))), 1.4.dp.toPx(), Offset(size.width * x, size.height * y)) }
        }
        val c = Offset(size.width * 0.8f, size.height * (if (hour in 5..20) 0.55f else 0.42f)); val r = size.minDimension * 0.13f
        val g = r * (3f + 0.5f * breath)
        drawCircle(Brush.radialGradient(listOf(s.light.copy(alpha = 0.55f), Color.Transparent), c, g), g, c)
        drawCircle(s.light, r, c)
        for (k in 0..2) wave(size.height * (0.66f + k * 0.11f), size.height * (0.055f - k * 0.008f), 1.1f + k * 0.35f, (drift * 2 * PI.toFloat()) * (if (k == 1) -1 else 1) + k * 1.9f,
            lerp(if (s.night) s.middle else s.top, if (s.night) s.top else s.middle, k / 2f).copy(alpha = 0.45f + 0.16f * k))
    }
}

/** A person of soft light with a few places glowing, for the welcome page. */
@Composable
fun GlowFigure(places: List<String>, modifier: Modifier = Modifier) {
    val shape = remember { Figures.shape(Body.front) }; val still = LocalReduceMotion.current
    val beat = if (still) null else rememberInfiniteTransition(label = "beat")
    val b = beat?.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")?.value ?: 0.6f
    Canvas(modifier) {
        val k = size.height / 440f
        withTransform({ translate(size.width / 2 - 100f * k, 0f); scale(k, k, Offset.Zero) }) {
            drawPath(shape, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.16f)), 0f, 440f))
            drawPath(shape, Color.White.copy(alpha = 0.55f), style = Stroke(1.4f))
            places.mapNotNull { Body.area(it) }.forEachIndexed { i, a ->
                val c = Figures.poly(a).getBounds().center; val glow = if (i % 2 == 0) b else 1f - b; val r = 26f + 8f * glow
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE3C4).copy(alpha = 0.95f), Color(0xFFFFB98A).copy(alpha = 0.45f), Color.Transparent), c, r), r, c); drawCircle(Color(0xFFFFFAF2), 4.2f, c)
            }
        }
    }
}

private fun DrawScope.wave(y: Float, amp: Float, cycles: Float, phase: Float, color: Color) {
    val path = Path().apply {
        moveTo(0f, size.height); lineTo(0f, y + amp * sin(phase))
        var x = 0f; val step = size.width / 60f
        while (x <= size.width + step) { lineTo(x, y + amp * sin(x / size.width * cycles * 2 * PI.toFloat() + phase)); x += step }
        lineTo(size.width, size.height); close()
    }
    drawPath(path, color)
}

private data class Speck(val from: Offset, val body: Offset, val along: Float, val r: Float, val tone: Float, val late: Float)

/**
 * The opening screen. Scattered points of light gather into a person, then let go and settle into one calm wave:
 * loose symptoms becoming a pattern you can see. A tap skips it.
 */
@Composable
fun OpeningScreen(title: String, onDone: () -> Unit) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce) delay(900) else a.animateTo(1f, tween(2300, easing = LinearEasing))
        delay(200)
        onDone()
    }
    val figure = remember { Figures.shape(Body.front) }
    val specks = remember {
        val rnd = java.util.Random(11)
        val m = PathMeasure().apply { setPath(figure, true) }
        List(190) { i ->
            val on = if (i % 5 < 3) m.getPosition(m.length * (i / 190f)) else {
                // Inside the figure: somewhere in one of its areas.
                val ar = Body.front.areas[rnd.nextInt(Body.front.areas.size)]; val xs = ar.poly.filterIndexed { k, _ -> k % 2 == 0 }; val ys = ar.poly.filterIndexed { k, _ -> k % 2 == 1 }
                Offset(xs.average().toFloat() + (rnd.nextFloat() - 0.5f) * 8f, ys.average().toFloat() + (rnd.nextFloat() - 0.5f) * 14f)
            }
            Speck(Offset(rnd.nextFloat() * 1.5f - 0.25f, rnd.nextFloat() * 1.3f - 0.15f), on, rnd.nextFloat(), 1.3f + rnd.nextFloat() * 2.3f, rnd.nextFloat(), rnd.nextFloat())
        }.sortedBy { it.along }
    }
    val time = a.value
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF241433), Color(0xFF5B2B58), Color(0xFFB8587A), Color(0xFFF0A67F))))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = t("Skip")) { onDone() },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val gather = { late: Float -> part(time, 0.02f + late * 0.10f, 0.34f + late * 0.08f) }
            val leave = { late: Float -> part(time, 0.44f + late * 0.10f, 0.72f + late * 0.10f) }
            val k = size.height * 0.56f / 440f; val o = Offset(size.width / 2f - 100f * k, size.height * 0.17f)
            val waveY = size.height * 0.56f; val amp = size.height * 0.045f
            val roll = time * 1.5f
            fun onWave(u: Float) = Offset(size.width * (u * 1.12f - 0.06f), waveY + amp * sin(u * 2.2f * PI.toFloat() + roll) * (0.55f + 0.45f * sin(u * PI.toFloat())))
            // A soft glow behind the person, sinking to the wave.
            val glowY = size.height * (0.40f + 0.16f * part(time, 0.44f, 0.8f)); val gr = size.width * 0.75f
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC9A6).copy(alpha = 0.34f * part(time, 0.1f, 0.5f)), Color.Transparent), Offset(size.width / 2, glowY), gr), gr, Offset(size.width / 2, glowY))
            val bodyAlpha = part(time, 0.16f, 0.36f) * (1f - part(time, 0.44f, 0.62f))
            if (bodyAlpha > 0.01f) withTransform({ translate(o.x, o.y); scale(k, k, Offset.Zero) }) {
                drawPath(figure, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f * bodyAlpha), Color.White.copy(alpha = 0.06f * bodyAlpha)), 0f, 440f))
            }
            val line = part(time, 0.70f, 0.92f)
            if (line > 0.01f) {
                val path = Path().apply { for (i in 0..80) onWave(i / 80f).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                drawPath(path, Color(0xFFFFD9B8).copy(alpha = 0.18f * line), style = Stroke(14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color(0xFFFFF1E2).copy(alpha = 0.85f * line), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            specks.forEach { s ->
                val g = gather(s.late); val l = leave(s.late)
                val start = Offset(s.from.x * size.width, s.from.y * size.height); val mid = Offset(o.x + s.body.x * k, o.y + s.body.y * k); val end = onWave(s.along)
                var at = Offset(start.x + (mid.x - start.x) * g, start.y + (mid.y - start.y) * g)
                // Letting go: a small curl on the way down rather than a straight line.
                if (l > 0f) { val curl = sin(l * PI.toFloat()) * size.width * 0.09f; val ang = s.tone * 2 * PI.toFloat() + l * 2.2f
                    at = Offset(at.x + (end.x - at.x) * l + cos(ang) * curl, at.y + (end.y - at.y) * l + sin(ang) * curl * 0.6f) }
                val c = lerp(Color(0xFFFFB98A), Color(0xFFFFE9F1), s.tone); val al = part(time, 0f, 0.16f) * (0.55f + 0.45f * s.tone); val r = s.r.dp.toPx() * (1f - 0.25f * l)
                drawCircle(c.copy(alpha = al * 0.22f), r * 2.8f, at); drawCircle(c.copy(alpha = al), r, at)
            }
        }
        val words = part(time, 0.74f, 0.92f)
        Column(Modifier.fillMaxWidth().offset(y = maxHeight * 0.30f + ((1 - words) * 16f).dp).alpha(words).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = Type.display.copy(fontSize = Type.display.fontSize * 1.32f, lineHeight = Type.display.lineHeight * 1.25f), color = Color(0xFFFFF8F3), textAlign = TextAlign.Center)
        }
        val tag = part(time, 0.82f, 0.98f)
        Text(
            t("See the pattern."), style = Type.body.copy(fontFamily = Serif, fontSize = Type.body.fontSize * 1.25f), color = Color(0xFFFFEBDD), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().offset(y = maxHeight * 0.66f).alpha(tag).padding(horizontal = 24.dp),
        )
    }
}

/** The calm wave on its own, for empty screens and headings. */
@Composable
fun WaveMark(modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val still = LocalReduceMotion.current
    val phase = if (still) 0.8f else rememberInfiniteTransition(label = "mark").animateFloat(0f, 2 * PI.toFloat(), infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "m").value
    Canvas(modifier) {
        val pts = List(15) { i -> val u = i / 14f; Offset(size.width * (0.04f + 0.92f * u), size.height / 2 + size.height * 0.3f * sin(u * 2 * PI.toFloat() + phase) * (0.35f + 0.65f * sin(u * PI.toFloat()))) }
        val path = smooth(pts)
        drawPath(path, p.accent.copy(alpha = 0.16f), style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path, Brush.horizontalGradient(listOf(p.mid.copy(alpha = 0.5f), p.accent)), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        pts.forEachIndexed { i, o -> if (i % 2 == 1) { drawCircle(p.surface, 5.dp.toPx(), o); drawCircle(p.level(2 + i / 2), 3.4.dp.toPx(), o) } }
    }
}

/** A smooth line through points, without overshooting them. */
fun smooth(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) { val a = pts[i - 1]; val b = pts[i]; val mx = (a.x + b.x) / 2; cubicTo(mx, a.y, mx, b.y, b.x, b.y) }
}

/** A severity number in its colour. */
@Composable
fun LevelDisc(level: Int, size: Dp = 44.dp, simple: Boolean = false) {
    val p = LocalPalette.current
    val c = p.level(level)
    Box(Modifier.size(size).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
        if (simple) Canvas(Modifier.size(size * 0.5f)) { val n = when { level <= 0 -> 0; level <= 3 -> 1; level <= 6 -> 2; else -> 3 }
            for (i in 0 until 3) drawCircle(readableOn(c).copy(alpha = if (i < n) 1f else 0.28f), this.size.width * 0.12f, Offset(this.size.width * (0.14f + i * 0.36f), this.size.height / 2)) }
        else Text("$level", style = Type.heading.copy(fontSize = Type.heading.fontSize * (size.value / 48f).coerceAtMost(1.2f)), color = readableOn(c))
    }
}

/** Plain words for a severity. */
fun levelWord(level: Int): String = t(when (level) { 0 -> "None"; in 1..3 -> "Mild"; in 4..6 -> "Moderate"; in 7..9 -> "Severe"; else -> "Worst imaginable" })
fun levelHint(level: Int): String = t(when (level) {
    0 -> "Not there at all"; 1, 2 -> "There, but easy to ignore"; 3 -> "Noticeable, and I can carry on"; 4, 5 -> "Hard to ignore"; 6 -> "Gets in the way of what I'm doing"
    7, 8 -> "Stops me doing most things"; 9 -> "I can't do anything else"; else -> "As bad as I can imagine" })

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        WaveMark(Modifier.fillMaxWidth(0.6f).height(70.dp))
        Gap(14.dp)
        Text(title, style = Type.heading, color = p.ink, textAlign = TextAlign.Center)
        Gap(6.dp)
        Text(body, style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
    }
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val p = LocalPalette.current
    Box(modifier.height(height).background(p.inset, CircleShape)) { Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color, CircleShape)) }
}
