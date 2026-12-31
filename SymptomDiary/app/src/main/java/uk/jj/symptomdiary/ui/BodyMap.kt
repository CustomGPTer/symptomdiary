// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Constraints
import uk.jj.symptomdiary.logic.Body
import uk.jj.symptomdiary.logic.BodyArea
import uk.jj.symptomdiary.logic.BodyView
import uk.jj.symptomdiary.logic.t
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** The drawn figures: one outline and a few soft inner lines for each view. */
object Figures {
    private const val HALF = "M100,10 C112,10 120,20 120,35 C120,49 114,60 109.5,65 C109,70 109.5,74 111,77 C115,83 127,85 138,89 C149,93 154,102 155.5,115 " +
        "C157,132 160,148 163,163 C168,183 171,201 172.5,219 C176,226 180,234 180.5,243 C181,253 177,263 172.5,263 C167.5,263 163.5,255 162.5,247 " +
        "C161.5,250 158.5,250.5 157,247 C155.5,242 158,235 160.5,229 L161,220 C156,201 150,185 147.5,169 C143.5,151 139,137 134.5,123 C133.5,141 129.5,158 129,174 " +
        "C129,190 136.5,201 137.5,218 C139,250 131.5,285 126,318 C129,334 129.5,352 125.5,370 C121.5,388 118.5,397 118.5,406 C119.5,414 128,421 126,427 " +
        "C123,431.5 108,431.5 105.5,427 C104,420 107.5,412 107.5,404 C105.5,385 103,365 104,345 C105,335 106,328 106,318 C104,290 102.5,260 100,234 Z"

    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()
    private fun flip(p: Path, w: Float): Path = Path().apply { addPath(p); transform(Matrix().apply { translate(w, 0f); scale(-1f, 1f) }) }
    private fun union(a: Path, b: Path): Path = Path().apply { op(a, b, PathOperation.Union) }
    private fun capsule(x0: Float, y0: Float, x1: Float, y1: Float, w: Float): Path {
        val r = w / 2; val a = kotlin.math.atan2(y1 - y0, x1 - x0); val nx = -sin(a) * r; val ny = cos(a) * r
        val body = Path().apply { moveTo(x0 + nx, y0 + ny); lineTo(x1 + nx, y1 + ny); lineTo(x1 - nx, y1 - ny); lineTo(x0 - nx, y0 - ny); close() }
        val ends = Path().apply { addOval(Rect(Offset(x0, y0), r)); }
        val other = Path().apply { addOval(Rect(Offset(x1, y1), r)) }
        return if (hypot(x1 - x0, y1 - y0) < 0.5f) ends else union(union(body, ends), other)
    }
    private fun both(half: Path, w: Float = 200f) = union(half, flip(half, w))
    private fun lines(vararg d: String): List<Path> = d.map { parse(it) }
    private fun pairs(vararg d: String): List<Path> = lines(*d).flatMap { listOf(it, flip(it, 200f)) }

    private val body by lazy { both(parse(HALF)) }
    private val headShape by lazy {
        val half = parse("M100,8 C138,8 156,38 156,76 C156,112 152,140 142,160 C134,176 122,190 112,193 C114,206 122,214 146,222 C158,226 164,232 166,240 L100,240 Z")
        val ear = parse("M153,92 C162,86 172,92 171,106 C170,120 162,134 152,130 Z")
        both(union(half, ear))
    }
    private val bellyShape by lazy { both(parse("M100,8 L160,8 C160,40 152,66 150,92 C149,122 168,146 174,176 C177,196 178,210 178,220 L100,220 Z")) }
    private val handShape by lazy {
        listOf(capsule(72f, 116f, 65f, 46f, 20f), capsule(91f, 112f, 89f, 32f, 21f), capsule(110f, 114f, 112f, 42f, 20f), capsule(128f, 122f, 136f, 66f, 17f), capsule(70f, 164f, 34f, 116f, 23f))
            .fold(parse("M62,120 C62,106 74,104 84,104 L122,106 C134,108 138,116 137,130 C136,156 130,170 128,190 L128,240 L72,240 L72,190 C64,176 61,150 62,120 Z")) { a, b -> union(a, b) }
    }
    private val footShape by lazy {
        listOf(capsule(78f, 36f, 78f, 58f, 30f), capsule(106f, 40f, 104f, 62f, 20f), capsule(124f, 48f, 121f, 68f, 18f), capsule(140f, 59f, 136f, 76f, 17f), capsule(154f, 73f, 149f, 88f, 15f))
            .fold(parse("M62,62 C58,88 64,110 70,132 C75,155 70,180 70,200 C70,224 86,235 104,235 C122,235 137,222 137,198 C137,170 146,142 156,112 C161,94 158,82 146,78 L78,52 Z")) { a, b -> union(a, b) }
    }

    fun shape(v: BodyView): Path = when (v.id) {
        "front", "back" -> body
        "head" -> headShape
        "belly" -> bellyShape
        "hand_r" -> handShape; "hand_l" -> flip(handShape, 200f)
        "foot_r" -> footShape; else -> flip(footShape, 200f)
    }

    fun detail(v: BodyView): List<Path> = when (v.id) {
        "front" -> pairs("M122,91 C114,95 106,96 102,95", "M124,120 C118,130 106,130 101,124", "M120,212 C114,222 106,230 101,233", "M121,314 C117,321 111,321 108,314") + lines("M100,134 L100,164", "M100,176 L100,180")
        "back" -> pairs("M126,104 C122,118 116,128 108,130", "M134,231 C124,241 108,240 102,233", "M122,320 C117,323 112,323 108,320") + lines("M100,78 L100,196", "M100,202 L100,234")
        "head" -> pairs("M112,82 C120,76 132,77 140,83", "M111,96 C118,89 132,89 139,97 C131,103 119,103 111,96", "M122,96 A3.4,3.4 0 1,1 128.8,96 A3.4,3.4 0 1,1 122,96", "M100,150 C108,146 114,148 122,151", "M100,151 C108,159 116,158 122,151") + lines("M96,96 C94,110 90,120 90,126 C92,132 108,132 110,126 C110,120 106,110 104,96")
        "belly" -> pairs("M106,30 C122,34 136,48 140,66", "M158,170 C146,190 126,206 112,212") + lines("M100,40 L100,96", "M96,112 C96,106 104,106 104,112 C104,118 96,118 96,112")
        else -> {
            val l = if (v.id.startsWith("hand")) lines("M82,118 C96,112 116,116 128,126", "M70,142 C90,136 112,140 132,150", "M76,196 C92,200 108,200 124,196")
            else lines("M66,96 C90,108 128,112 154,104", "M84,150 C98,160 116,162 136,154")
            if (v.id.endsWith("_l")) l.map { flip(it, 200f) } else l
        }
    }

    fun poly(a: BodyArea): Path = Path().apply { for (i in a.poly.indices step 2) if (i == 0) moveTo(a.poly[0], a.poly[1]) else lineTo(a.poly[i], a.poly[i + 1]); close() }
}

/**
 * A figure to tap. Chosen places fill with colour and glow softly. With [heat], places logged often show stronger.
 * With a screen reader each place is an item of its own, where it is on the figure, so it can be found by touch.
 */
@Composable
fun BodyFigure(view: BodyView, selected: Set<String>, modifier: Modifier = Modifier, heat: Map<String, Float> = emptyMap(), onTap: ((BodyArea) -> Unit)? = null) {
    val p = LocalPalette.current
    val reduce = LocalReduceMotion.current
    val pulse = if (reduce || selected.isEmpty()) 0.6f else rememberInfiniteTransition(label = "glow")
        .animateFloat(0.35f, 1f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g").value
    val tap by rememberUpdatedState(onTap)
    val shape = remember(view.id) { Figures.shape(view) }
    val detail = remember(view.id) { Figures.detail(view) }
    val polys = remember(view.id) { view.areas.associate { it.id to Figures.poly(it) } }
    // A place chosen close up also shows on the area it belongs to.
    val lit = remember(selected) { selected + selected.mapNotNull { Body.area(it)?.up?.takeIf { u -> u.isNotEmpty() } } }
    val said = t("Body picture.") + " " + (if (selected.isEmpty()) t("Nothing chosen yet.") else t("Chosen: %s", selected.joinToString { Body.name(it) }))
    Box(modifier.aspectRatio(view.w / view.h).testTag("body_${view.id}").semantics { contentDescription = said }) {
        Canvas(Modifier.fillMaxSize().then(if (onTap != null) Modifier.pointerInput(view.id) {
            detectTapGestures { o -> Body.hit(view, o.x / size.width * view.w, o.y / size.height * view.h)?.let { tap?.invoke(it) } }
        } else Modifier)) {
            scale(size.width / view.w, size.height / view.h, Offset.Zero) { figure(view, shape, detail, polys, lit, heat, p, pulse) }
        }
        if (onTap != null) Places(view, polys, selected) { tap?.invoke(it) }
    }
}

/** What a screen reader finds on the figure. Nothing here is drawn, and ordinary touches go straight through to the picture. */
@Composable
private fun Places(view: BodyView, polys: Map<String, Path>, selected: Set<String>, onChoose: (BodyArea) -> Unit) = Layout(
    content = {
        view.areas.forEach { a ->
            Box(Modifier.semantics { contentDescription = a.name; role = Role.Checkbox; toggleableState = ToggleableState(a.id in selected); onClick { onChoose(a); true } })
        }
    },
    modifier = Modifier.fillMaxSize(),
) { items, room ->
    val x = room.maxWidth / view.w; val y = room.maxHeight / view.h
    val at = view.areas.map { polys.getValue(it.id).getBounds() }
    val laid = items.mapIndexed { i, m -> m.measure(Constraints.fixed((at[i].width * x).toInt(), (at[i].height * y).toInt())) }
    layout(room.maxWidth, room.maxHeight) { laid.forEachIndexed { i, m -> m.place((at[i].left * x).toInt(), (at[i].top * y).toInt()) } }
}

/** The same figure on a plain canvas, for the report. */
fun paintFigure(canvas: android.graphics.Canvas, view: BodyView, width: Float, heat: Map<String, Float>, p: Palette) {
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), androidx.compose.ui.geometry.Size(width, width * view.h / view.w)) {
        scale(width / view.w, width / view.w, Offset.Zero) { figure(view, Figures.shape(view), Figures.detail(view), view.areas.associate { it.id to Figures.poly(it) }, emptySet(), heat, p, 0f) }
    }
}

/** A filled area with softened corners. */
private fun DrawScope.patch(path: Path, color: Color, round: Float) = drawIntoCanvas { c ->
    c.drawPath(path, androidx.compose.ui.graphics.Paint().apply { this.color = color; isAntiAlias = true; pathEffect = androidx.compose.ui.graphics.PathEffect.cornerPathEffect(round) })
}

private fun DrawScope.figure(view: BodyView, shape: Path, detail: List<Path>, polys: Map<String, Path>, lit: Set<String>, heat: Map<String, Float>, p: Palette, pulse: Float) {
    val top = if (p.dark) Color(0xFF4A3947) else Color(0xFFF4DFE4)
    val low = if (p.dark) Color(0xFF382B3A) else Color(0xFFE6C9D5)
    drawPath(shape, Brush.verticalGradient(listOf(top, low), 0f, view.h))
    clipPath(shape) {
        // Light from the upper left gives the flat outline some depth.
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = if (p.dark) 0.08f else 0.55f), Color.Transparent), Offset(view.w * 0.36f, view.h * 0.2f), view.w * 0.6f), view.w * 0.6f, Offset(view.w * 0.36f, view.h * 0.2f))
        view.areas.forEach { a ->
            val path = polys.getValue(a.id)
            val h = heat[a.id] ?: 0f
            if (h > 0f) patch(path, p.heat(h), view.w * 0.05f)
            if (a.id in lit) {
                val c = path.getBounds().center; val r = maxOf(path.getBounds().width, path.getBounds().height) * 0.85f
                patch(path, p.accent.copy(alpha = 0.82f), view.w * 0.05f)
                drawCircle(Brush.radialGradient(listOf(lerp(p.accent, Color.White, 0.55f).copy(alpha = 0.6f * pulse), Color.Transparent), c, r), r, c)
            }
            drawPath(path, (if (p.dark) Color.Black else Color.White).copy(alpha = if (p.dark) 0.18f else 0.38f), style = Stroke(view.w * 0.004f))
        }
    }
    val line = lerp(p.accent, p.inkFaint, 0.55f)
    detail.forEach { drawPath(it, line.copy(alpha = 0.55f), style = Stroke(view.w * 0.0055f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    drawPath(shape, line.copy(alpha = 0.5f), style = Stroke(view.w * 0.005f, join = StrokeJoin.Round))
}
