// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.widget.RemoteViews
import uk.jj.symptomdiary.data.Store
import uk.jj.symptomdiary.logic.Stats
import uk.jj.symptomdiary.logic.epochDay
import uk.jj.symptomdiary.logic.t
import kotlin.math.sin

/**
 * The home-screen widget: the last 14 days as a wave, a button to log, and one tap for a day with no symptoms. It never
 * names a symptom. With the app lock on, the wave is only a picture and the button for a good day is left off, so the
 * widget says nothing about the person.
 */
class DayWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { ids.forEach { draw(c, m, it) }; midnight(c) }
    override fun onReceive(c: Context, i: Intent) { if (i.action == NEW_DAY) refresh(c) else super.onReceive(c, i) }
    override fun onDisabled(c: Context) { c.getSystemService(android.app.AlarmManager::class.java)?.cancel(newDay(c)) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = draw(c, m, id)

    companion object {
        private const val NEW_DAY = "uk.jj.symptomdiary.NEW_DAY"
        fun refresh(c: Context) { val m = AppWidgetManager.getInstance(c) ?: return; val ids = m.getAppWidgetIds(ComponentName(c, DayWidget::class.java)); ids.forEach { draw(c, m, it) }; if (ids.isNotEmpty()) midnight(c) }
        private fun newDay(c: Context) = PendingIntent.getBroadcast(c, 83, Intent(c, DayWidget::class.java).setAction(NEW_DAY), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        /** Yesterday's wave and tick shouldn't still be there in the morning. This never wakes the phone: it's done the next time it's awake. */
        private fun midnight(c: Context) { val z = java.time.ZoneId.systemDefault(); c.getSystemService(android.app.AlarmManager::class.java)?.set(android.app.AlarmManager.RTC, java.time.LocalDate.now(z).plusDays(1).atStartOfDay(z).toInstant().toEpochMilli() + 5_000, newDay(c)) }

        private fun draw(c: Context, m: AppWidgetManager, id: Int) { val o = m.getAppWidgetOptions(id); m.updateAppWidget(id, views(c, (c.applicationContext as SymptomApp).store, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250).coerceIn(110, 500), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110).coerceIn(50, 300))) }

        fun views(c: Context, store: Store, w: Int, h: Int): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_day); val today = epochDay(System.currentTimeMillis()); val me = store.me.id
            val peaks = Stats.peaks(store.logs.value.filter { it.person == me }, store.goodDays.value.filter { it.person == me }); val clear = peaks[today] == 0 && !store.settings.value.lockEnabled; val sick = (peaks[today] ?: 0) > 0
            v.setImageViewBitmap(R.id.sky, sky(c, w, h, if (store.settings.value.lockEnabled) null else (13 downTo 0).map { peaks[today - it] }))
            v.setTextViewText(R.id.log, t("Log")); v.setContentDescription(R.id.log, t("Log a symptom")); v.setOnClickPendingIntent(R.id.log, PendingIntent.getActivity(c, 80, Reminders.open(c, "log"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            v.setOnClickPendingIntent(R.id.sky, PendingIntent.getActivity(c, 81, Reminders.open(c, ""), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)); v.setContentDescription(R.id.sky, t("Open"))
            // A good day can be marked without opening the app, and taken back the same way. It's hidden once something has been logged, with the lock on, or when there's no room.
            v.setViewVisibility(R.id.good, if (sick || store.settings.value.lockEnabled || w < 200 || !store.settings.value.onboarded) android.view.View.GONE else android.view.View.VISIBLE); v.setTextViewText(R.id.good, if (clear) "✓ " + t("Good day") else t("Good day")); v.setContentDescription(R.id.good, if (clear) t("No symptoms today: saved. Tap to undo.") else t("Save that I've had no symptoms today"))
            v.setOnClickPendingIntent(R.id.good, PendingIntent.getBroadcast(c, 82, Intent(c, GoodDayReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return v
        }

        /** The dusk sky with the wave drawn on it. [days] is null when the shape should mean nothing. */
        fun sky(c: Context, wDp: Int, hDp: Int, days: List<Int?>?): Bitmap {
            val d = c.resources.displayMetrics.density.coerceAtMost(2.5f); val w = (wDp * d).toInt(); val h = (hDp * d).toInt(); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val cv = Canvas(b); val r = 24 * d
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), r, r, Path.Direction.CW) })
            cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w * 0.12f, h.toFloat(), intArrayOf(0xFF3A1C48.toInt(), 0xFF7E3A66.toInt(), 0xFFC4667A.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP) })
            val hill = { base: Float, amp: Float, f: Float, colour: Int -> cv.drawPath(Path().apply { moveTo(0f, h.toFloat()); for (i in 0..40) { val x = w * i / 40f; lineTo(x, h * base + h * amp * sin(i / 40f * f + f)) }; lineTo(w.toFloat(), h.toFloat()); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }) }
            hill(0.78f, 0.05f, 7f, 0x556B2B58); hill(0.9f, 0.04f, 5f, 0x774A2450)
            if (hDp < 84) return b   // only room for the button
            val n = days ?: List(14) { 3 + ((it * 5) % 4) }; val top = h * 0.16f; val low = h * 0.56f; val left = w * 0.07f; val step = w * 0.86f / 13; val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFF3EA.toInt(); style = Paint.Style.STROKE; strokeWidth = 2.2f * d; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
            fun at(i: Int, v: Int) = android.graphics.PointF(left + i * step, low - (low - top) * v / 10f)
            var run = mutableListOf<android.graphics.PointF>(); fun flush() { if (run.size > 1) cv.drawPath(Path().apply { moveTo(run[0].x, run[0].y); for (i in 1 until run.size) { val a = run[i - 1]; val z = run[i]; val mx = (a.x + z.x) / 2; cubicTo(mx, a.y, mx, z.y, z.x, z.y) } }, line); run = mutableListOf() }
            n.forEachIndexed { i, v -> if (v == null) flush() else run += at(i, v) }; flush()
            if (days != null) n.forEachIndexed { i, v -> if (v == null) cv.drawCircle(left + i * step, low, 1.3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FFF3EA.toInt() }) else { val q = at(i, v); cv.drawCircle(q.x, q.y, 3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF3EA.toInt() }) } }
            return b
        }
    }
}

class GoodDayReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val store = (c.applicationContext as SymptomApp).store; if (store.openFailed.value) return; val today = epochDay(System.currentTimeMillis()); val me = store.me.id
        if (Stats.peaks(store.logs.value.filter { it.person == me }, emptyList())[today] == null) store.setGoodDay(today, store.goodDays.value.none { it.day == today && it.person == me }, me)
        store.flush(); DayWidget.refresh(c)
    }
}
