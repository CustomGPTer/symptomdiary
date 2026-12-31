// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.report

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import uk.jj.symptomdiary.ui.palette
import java.io.OutputStream
import java.time.LocalDate

class Fonts(val serif: Typeface, val sans: Typeface, val medium: Typeface, val bold: Typeface)

/** What goes in. [leaveOut] holds symptoms the person would rather keep to themselves. */
data class ReportChoice(
    val from: Long, val to: Long, val leaveOut: Set<String> = emptySet(), val concern: String = "", val questions: List<String> = emptyList(),
    val detail: Boolean = true, val notes: Boolean = true, val medicines: Boolean = true, val readings: Boolean = true, val days: Boolean = false, val cycle: Boolean = false, val photos: Boolean = false,
)

/** Everything the report is made from: one person's diary. */
class ReportData(
    val name: String, val logs: List<Log>, val good: List<GoodDay>, val meds: List<Med>, val doses: List<Dose>, val readings: List<Reading>, val checkIns: List<CheckIn>, val flow: List<Flow>,
    val custom: List<Custom>, val settings: Settings, val now: Long, val photo: (Long) -> ByteArray? = { null },
)

/**
 * A4 pages for a doctor: one page that says it all, then the detail behind it, oldest day first. It reports what was
 * logged and nothing else: no advice, no opinion on a reading and no guess at a cause. Pages are kept as drawing steps,
 * so the preview on screen and the PDF are the same thing.
 */
class Report(private val f: Fonts, d: ReportData, c: ReportChoice) {
    companion object { const val W = 595; const val H = 842; private const val L = 46f; private const val R = 549f; private const val TOP = 46f; private const val END = 792f }

    private val pages = mutableListOf<MutableList<(Canvas) -> Unit>>()
    private var y = 0f
    val count get() = pages.size
    /** How many pages the summary took. It's made to fit one. */
    var summaryPages = 0; private set
    private val said = StringBuilder()
    /** Every word in the report, so it can be read out and checked. */
    val words: String get() = said.toString()

    private val p = palette(false, 0)
    private fun rgb(x: androidx.compose.ui.graphics.Color) = android.graphics.Color.argb((x.alpha * 255).toInt(), (x.red * 255).toInt(), (x.green * 255).toInt(), (x.blue * 255).toInt())
    private val ink = rgb(p.ink); private val soft = rgb(p.inkSoft); private val line = rgb(p.line); private val plum = rgb(p.accent); private val inset = rgb(p.inset)
    private fun type(face: Typeface, size: Float, colour: Int = ink) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = face; textSize = size; color = colour }
    private fun fill(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }
    private fun stroke(colour: Int, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour; style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val body = type(f.sans, 10f); private val bodySoft = type(f.sans, 9.5f, soft); private val strong = type(f.medium, 10f); private val head = type(f.serif, 14f); private val small = type(f.sans, 8.5f, soft)

    private fun page() { pages.add(mutableListOf()); y = TOP }
    private fun need(h: Float) { if (y + h > END) page() }
    private fun put(x: (Canvas) -> Unit) { pages.last() += x }
    private fun layout(s: CharSequence, pt: TextPaint, w: Float, max: Int = Int.MAX_VALUE, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout {
        said.append(s).append('\n')
        return StaticLayout.Builder.obtain(s, 0, s.length, pt, w.toInt()).setAlignment(align).setLineSpacing(0f, 1.18f).setIncludePad(false).setMaxLines(max).apply { if (max != Int.MAX_VALUE) setEllipsize(android.text.TextUtils.TruncateAt.END) }.build()
    }
    private fun at(l: StaticLayout, x: Float, top: Float) = put { it.save(); it.translate(x, top); l.draw(it); it.restore() }
    /** Text that can run over the end of a page, a line at a time. */
    private fun flow(s: CharSequence, pt: TextPaint, x: Float = L, w: Float = R - L, gap: Float = 0f) {
        val l = layout(s, pt, w)
        for (i in 0 until l.lineCount) {
            val h = (l.getLineBottom(i) - l.getLineTop(i)).toFloat(); need(h); val top = y; val lt = l.getLineTop(i).toFloat()
            put { it.save(); it.translate(x, top - lt); it.clipRect(0f, lt, w, lt + h); l.draw(it); it.restore() }; y += h
        }
        y += gap
    }
    private fun title(s: String, room: Float = 60f) { need(room); y += 8f; val top = y; val l = layout(s, head, R - L); at(l, L, top); y += l.height + 5f }
    private fun one(v: Float) = String.format(I18n.locale, "%.1f", v).removeSuffix(".0").removeSuffix(",0")
    // A report may be read long after it was made, so every date carries its year.
    private fun date(day: Long, pattern: String = "d MMMM yyyy") = Dates.written(LocalDate.ofEpochDay(day), pattern)

    init {
        val logs = d.logs.filter { it.symptom !in c.leaveOut && epochDay(it.time) <= c.to && Stats.lastDay(it, d.now) >= c.from }
        val good = d.good.filter { it.day in c.from..c.to }; val doses = d.doses.filter { epochDay(it.time) in c.from..c.to }; val reads = d.readings.filter { epochDay(it.time) in c.from..c.to }
        fun name(l: Log) = Library.get(l.symptom, d.custom, l.name).name
        fun med(x: Dose) = d.meds.firstOrNull { it.id == x.med }?.name ?: t("Removed medicine")
        val peaks = Stats.peaks(logs, good, d.now).filterKeys { it in c.from..c.to }; val total = (c.to - c.from + 1).toInt()
        var short = false   // something didn't fit in full, so it's given again with the detail
        // ---- The page that says it all. With a lot to say, its lists get shorter until it fits; [cut] is how much shorter.
        fun summary(cut: Int) {
        run {
            val l = layout(if (d.name.isBlank()) t("Symptom summary") else t("Symptom summary for %s", d.name), type(f.serif, 23f), R - L, 2); at(l, L, y); y += l.height + 3f
            val s = layout(date(c.from) + " " + t("to") + " " + date(c.to), type(f.sans, 10.5f, soft), R - L); at(s, L, y); y += s.height + 9f
            val top = y; put { it.drawRect(L, top, L + 54f, top + 2.4f, fill(plum)) }; y += 10f
        }
        if (c.concern.isNotBlank()) {
            val l = layout(c.concern.trim(), type(f.sans, 11f), R - L - 28f, 5 - cut / 2); val label = layout(t("What I'd like help with"), type(f.medium, 9f, plum), R - L - 28f); val h = l.height + label.height + 22f; val top = y
            if (l.lineCount > 0 && l.getEllipsisCount(l.lineCount - 1) > 0) short = true
            put { it.drawRoundRect(RectF(L, top, R, top + h), 10f, 10f, fill(inset)) }; at(label, L + 14f, top + 9f); at(l, L + 14f, top + 12f + label.height); y += h + 8f
        }
        run {
            val bad = peaks.count { it.value > 0 }; val clear = peaks.count { it.value == 0 }; val w = (R - L) / 4; val top = y
            listOf(bad to t("days with symptoms"), clear to t("days with none"), (total - peaks.size).coerceAtLeast(0) to t("days not logged"), (peaks.values.maxOrNull() ?: 0) to t("worst rating, out of 10")).forEachIndexed { i, (n, s) ->
                at(layout("$n", type(f.serif, 24f), w - 8f), L + i * w, top); at(layout(s, small, w - 8f), L + i * w, top + 28f) }
            y += 48f
        }
        if (peaks.isNotEmpty()) chart(peaks, c.from, c.to)
        val top = Stats.top(logs)
        if (top.isNotEmpty()) {
            title(t("Symptoms")); val areas = logs.flatMap { it.areas }; val heat = Body.heat(areas); val wide = if (heat.isEmpty()) R - L else R - L - 150f; val start = y
            val cols = listOf(0f, 0.45f, 0.56f, 0.67f, 0.78f).map { L + it * wide }
            listOf("Symptom", "Times", "Usual", "Worst", "Lasts").forEachIndexed { i, s -> at(layout(t(s), small, 80f), cols[i], start) }; y += 15f
            val shown = (6 - cut).coerceAtLeast(3); top.take(shown).forEach { x ->
                val mine = logs.filter { it.symptom == x.symptom }; val n = layout(Library.get(x.symptom, d.custom, x.name).name, strong, 0.43f * wide, 2); val lt = y; val h = maxOf(n.height.toFloat(), 13f)
                put { it.drawLine(L, lt - 2f, L + wide, lt - 2f, stroke(line, 0.7f)) }; at(n, cols[0], lt + 2f)
                listOf("${x.times}", one(x.average), "${x.worst}", Stats.typicalLength(mine)?.let { Dates.span(it) } ?: "–").forEachIndexed { i, s -> at(layout(s, body, if (i == 3) 0.22f * wide else 60f, 2), cols[i + 1], lt + 2f) }; y += h + 7f
            }
            if (top.size > shown) { at(layout(tn(top.size - shown, "and %d other symptom", "and %d other symptoms"), small, wide), L, y); y += 14f }
            if (heat.isNotEmpty()) {
                val fx = R - 138f; val fw = 64f; val fh = fw * Body.front.h / Body.front.w
                put { cv -> listOf(Body.front, Body.back).forEachIndexed { i, v -> cv.save(); cv.translate(fx + i * 74f, start); uk.jj.symptomdiary.ui.paintFigure(cv, v, fw, heat, p); cv.restore() } }
                val most = areas.groupingBy { it }.eachCount().maxByOrNull { it.value }; if (most != null) at(layout(t("Most often: %s", Body.name(most.key)), small, 140f, 2, Layout.Alignment.ALIGN_CENTER), fx, start + fh + 3f)
                y = maxOf(y, start + fh + 26f)
            }
        }
        // Two short columns side by side: what was taken or tried, and readings.
        run {
            val eased = Stats.helped(logs, if (c.medicines) doses else emptyList()) { id -> d.meds.firstOrNull { it.id == id }?.name }.take((5 - cut).coerceAtLeast(2))
            val kinds = if (c.readings) reads.groupBy { it.kind }.toList().take((5 - cut).coerceAtLeast(2)) else emptyList(); if (eased.isEmpty() && kinds.isEmpty()) return@run
            val rows = maxOf(eased.size, kinds.size); need(34f + rows * 15f); y += 8f; val half = (R - L - 20f) / 2; val t0 = y
            fun column(x: Float, name: String, items: List<Pair<String, String>>) { at(layout(name, head, half), x, t0); items.forEachIndexed { i, (a, b) -> val ry = t0 + 23f + i * 15f; at(layout(a, body, half * 0.52f, 1), x, ry); at(layout(b, bodySoft, half * 0.47f, 1, Layout.Alignment.ALIGN_OPPOSITE), x + half * 0.53f, ry) } }
            if (eased.isNotEmpty()) column(L, t("What was tried"), eased.map { t(it.name) to t("helped %d of %d times", it.lot + it.little, it.times) })
            if (kinds.isNotEmpty()) column(if (eased.isEmpty()) L else L + half + 20f, t("Latest readings"), kinds.map { (k, l) -> t(Readings.find(k).english) to Readings.text(l.first(), d.settings) + ", " + Dates.short(localDate(l.first().time)) })
            y = t0 + 27f + rows * 15f
        }
        if (c.questions.isNotEmpty()) {
            title(t("Questions to ask"), 44f)
            val room = (5 - cut).coerceAtLeast(2); c.questions.take(room).forEach { q -> val l = layout(q, body, R - L - 18f, 2); need(l.height + 5f); val lt = y; put { it.drawRoundRect(RectF(L, lt + 1f, L + 9f, lt + 10f), 2f, 2f, stroke(soft, 0.9f)) }; at(l, L + 18f, lt); y += l.height + 5f }
            if (c.questions.size > room) { short = true; at(layout(tn(c.questions.size - room, "and %d more", "and %d more"), small, 200f), L + 18f, y) }
        }
        }
        for (cut in 0..4) { pages.clear(); said.clear(); short = false; page(); summary(cut); if (pages.size == 1) break }
        summaryPages = pages.size
        // ---- The detail
        if (c.detail) {
            page(); val h = layout(t("Day by day"), type(f.serif, 19f), R - L); at(h, L, y); y += h.height + 4f
            flow(t("Ratings are out of 10, as the person gave them. Days that aren't listed weren't logged."), bodySoft, gap = 6f)
            if (short && c.concern.isNotBlank()) { title(t("What I'd like help with"), 44f); flow(c.concern.trim(), body, gap = 4f) }
            if (short && c.questions.isNotEmpty()) { title(t("Questions to ask"), 44f); c.questions.forEach { flow("•  " + it, body, gap = 3f) }; y += 4f }
            class Row(val time: Long, val draw: () -> Unit)
            val by = java.util.TreeMap<Long, MutableList<Row>>(); fun add(day: Long, time: Long, x: () -> Unit) { if (day in c.from..c.to) by.getOrPut(day) { mutableListOf() } += Row(time, x) }
            fun entry(time: String, bold: String, rest: List<String>) {
                val n = layout(bold, strong, R - L - 54f); need(n.height + (if (rest.isEmpty()) 4f else 16f)); at(layout(time, bodySoft, 50f), L, y); at(n, L + 54f, y); y += n.height + 1f
                rest.filter { it.isNotBlank() }.forEach { flow(it, bodySoft, L + 54f, R - L - 54f) }; y += 5f
            }
            logs.forEach { l -> add(maxOf(epochDay(l.time), c.from), l.time) {
                val lasted = when { l.ongoing -> t("still going when this was made"); l.end != null -> t("lasted %s", Dates.span(l.end - l.time)); else -> "" }
                val rated = if (l.updates.isEmpty()) "" else t("later rated %s", l.updates.sortedBy { it.time }.joinToString { "${it.level}" })
                val asked = Questions.forKind(Library.get(l.symptom, d.custom, l.name).kind)
                entry(Dates.time(l.time), name(l) + "  " + l.level + "/10", listOf(
                    (listOf(if (epochDay(l.time) < c.from) t("began %s", date(epochDay(l.time))) else "", rated, lasted, l.areas.joinToString { Body.name(it) }) + asked.mapNotNull { q -> l.answers[q.id]?.takeIf { it.isNotEmpty() }?.joinToString { t(it) }?.let { s -> if (q.id == "impact") t("got in the way: %s", s.small()) else s } }).filter { it.isNotBlank() }.joinToString(" · "),
                    if (l.triggers.isEmpty()) "" else t("Before it: %s", l.triggers.joinToString { t(it) }),
                    if (l.tried.isEmpty()) "" else t("Tried: %s", l.tried.toSortedMap().entries.joinToString { (k, v) -> t(k) + when (v) { 1 -> " (" + t("didn't help") + ")"; 2 -> " (" + t("helped a little") + ")"; 3 -> " (" + t("helped a lot") + ")"; else -> "" } }),
                    if (c.notes && l.note.isNotBlank()) "“" + l.note.trim() + "”" else ""))
            } }
            if (c.medicines) doses.forEach { x -> add(epochDay(x.time), x.time) { entry(Dates.time(x.time), t("Took %s", med(x)), listOf(listOf(x.amount, when (x.helped) { 1 -> t("didn't help"); 2 -> t("helped a little"); 3 -> t("helped a lot"); else -> "" }).filter { it.isNotBlank() }.joinToString(" · "))) } }
            if (c.readings) reads.forEach { x -> add(epochDay(x.time), x.time) { entry(Dates.time(x.time), t(Readings.find(x.kind).english) + "  " + Readings.text(x, d.settings), emptyList()) } }
            if (c.cycle) d.flow.forEach { x -> add(x.day, Long.MAX_VALUE - 2) { entry("", t("Period") + ": " + t(listOf("None", "Spotting", "Light", "Medium", "Heavy")[x.amount.coerceIn(0, 4)]).small(), emptyList()) } }
            if (c.days) d.checkIns.forEach { x -> add(x.day, Long.MAX_VALUE - 1) { entry("", t("The day") + (if (x.overall > 0) ": " + t(Factors.days[x.overall - 1]).small() else ""), listOf(x.factors.mapNotNull { (k, v) -> Factors.find(k)?.let { t(it.ask) + ": " + t(it.answers[(v - 1).coerceIn(0, 2)]).small() } }.joinToString(" · "), if (c.notes) x.note else "")) } }
            good.filter { (peaks[it.day] ?: 0) == 0 }.forEach { x -> add(x.day, Long.MIN_VALUE) { entry("", t("No symptoms"), emptyList()) } }
            by.forEach { (day, rows) ->
                need(50f); y += 5f; val lt = y; put { it.drawLine(L, lt, R, lt, stroke(line, 0.8f)) }; y += 7f; val l = layout(date(day, "EEEE d MMMM yyyy").replaceFirstChar { it.titlecase(I18n.locale) }, type(f.serif, 12.5f, plum), R - L); at(l, L, y); y += l.height + 5f
                rows.sortedBy { it.time }.forEach { it.draw() }
            }
        }
        if (c.photos) {
            val pics = logs.sortedBy { it.time }.flatMap { l -> l.photos.map { l to it } }
            if (pics.isNotEmpty()) {
                page(); val h = layout(t("Photos"), type(f.serif, 19f), R - L); at(h, L, y); y += h.height + 10f; val w = (R - L - 16f) / 2; val box = 300f
                pics.chunked(2).forEach { row -> need(box + 26f); val lt = y
                    row.forEachIndexed { i, (l, id) -> val x = L + i * (w + 16f); put { cv -> picture(d.photo(id))?.let { b -> val k = minOf(w / b.width, box / b.height); val pw = b.width * k; val ph = b.height * k; cv.drawBitmap(b, null, RectF(x + (w - pw) / 2, lt + (box - ph) / 2, x + (w + pw) / 2, lt + (box + ph) / 2), Paint(Paint.FILTER_BITMAP_FLAG)) } }
                        at(layout(name(l) + ", " + date(epochDay(l.time)) + ", " + Dates.time(l.time), small, w, 2, Layout.Alignment.ALIGN_CENTER), x, lt + box + 4f) }; y += box + 30f }
            }
        }
        val n = pages.size; val made = date(epochDay(d.now)); pages.forEachIndexed { i, pg -> pg.add { cv -> cv.drawText(t("From the person's own diary, kept in Symptom Diary. Made %s.", made), L, 818f, small); val s = t("Page %d of %d", i + 1, n); cv.drawText(s, R - small.measureText(s), 818f, small) } }
    }

    /** At about 200 dots an inch, so a report with photos stays small enough to email. */
    private fun picture(raw: ByteArray?): Bitmap? = raw?.let { b -> val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o); var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 800) s *= 2; BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = s }) }

    /** The worst rating each day: a bar for symptoms, a ring for a clear day and a gap for a day not logged. */
    private fun chart(peaks: Map<Long, Int>, from: Long, to: Long) {
        val l = layout(t("Worst rating each day"), head, R - L); at(l, L, y); y += l.height + 7f; val top = y; val h = 78f; val left = L + 16f; val step = (R - left) / (to - from + 1); val base = top + h
        put { cv ->
            listOf(0, 5, 10).forEach { v -> val gy = base - h * v / 10f; cv.drawLine(left, gy, R, gy, stroke(line, 0.7f)); val s = "$v"; cv.drawText(s, left - 6f - small.measureText(s), gy + 3f, small) }
            peaks.forEach { (d, v) ->
                val x = left + (d - from) * step; val w = (step * 0.72f).coerceAtMost(12f); val cx = x + step / 2
                if (v > 0) { val b = RectF(cx - w / 2, base - h * v / 10f, cx + w / 2, base); val r = minOf(w / 2, 2.4f); cv.drawPath(Path().apply { addRoundRect(b, floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW) }, fill(rgb(p.level(v)))) }
                else if (step > 2.4f) cv.drawCircle(cx, base - 3.4f, minOf(2.4f, step * 0.35f), stroke(plum, 0.9f))
            }
            val a = Dates.short(LocalDate.ofEpochDay(from)); val z = Dates.short(LocalDate.ofEpochDay(to)); cv.drawText(a, left, base + 12f, small); cv.drawText(z, R - small.measureText(z), base + 12f, small)
            val k = t("Ring: a day with no symptoms. Gap: not logged."); cv.drawText(k, left + (R - left - small.measureText(k)) / 2, base + 12f, small)
        }
        y = base + 20f
    }

    /** Draws a page at its real size, 595 by 842. */
    fun draw(page: Int, canvas: Canvas) { canvas.drawColor(android.graphics.Color.WHITE); pages[page].forEach { it(canvas) } }

    fun picture(page: Int, width: Int): Bitmap = Bitmap.createBitmap(width, width * H / W, Bitmap.Config.ARGB_8888).also { b -> draw(page, Canvas(b).apply { scale(width / W.toFloat(), width / W.toFloat()) }) }

    fun write(out: OutputStream) {
        val doc = PdfDocument()
        try { pages.indices.forEach { i -> val pg = doc.startPage(PdfDocument.PageInfo.Builder(W, H, i + 1).create()); draw(i, pg.canvas); doc.finishPage(pg) }; doc.writeTo(out) } finally { doc.close() }
    }
}
