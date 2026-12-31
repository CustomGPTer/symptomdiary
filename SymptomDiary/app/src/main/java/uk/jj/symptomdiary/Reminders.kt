// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import uk.jj.symptomdiary.data.Store
import uk.jj.symptomdiary.data.Visit
import uk.jj.symptomdiary.logic.epochDay
import uk.jj.symptomdiary.logic.t
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Two quiet reminders, both off until they're turned on: one a day at a time the person picks, and one before an
 * appointment. The words never mention symptoms or health, so they stay private on a lock screen.
 */
object Reminders {
    const val OPEN = "open"
    private const val KIND = "kind"
    enum class Kind { DAY, VISIT }

    fun allowed(c: Context): Boolean = c.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED)

    /** The next time today or tomorrow that the clock reads [minute]. */
    fun next(minute: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate(); val at = LocalTime.of(minute / 60, minute % 60)
        fun ms(x: java.time.LocalDate) = x.atTime(at).atZone(zone).toInstant().toEpochMilli()
        return ms(d).takeIf { it > now } ?: ms(d.plusDays(1))
    }

    /** Six the evening before an appointment, or two hours before one added later than that. Null when there's nothing left to say. */
    fun forVisit(v: Visit, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? { val at = v.time ?: return null; return listOf(evening(at, zone), at - 2 * 3_600_000L).firstOrNull { it > now } }
    private fun evening(at: Long, zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()

    /**
     * Which appointments have been mentioned, so each is only mentioned once. They're kept as codes that say nothing about
     * the appointment, change if it's moved, and are forgotten when it's deleted.
     */
    private fun told(c: Context) = c.getSharedPreferences("symptomdiary_told", Context.MODE_PRIVATE)
    private fun code(v: Visit) = (v.id.toString() + "/" + v.time).hashCode().toString()
    private fun untold(c: Context, store: Store): List<Visit> { val had = told(c).getStringSet("visits", null) ?: emptySet(); return store.visits.value.filter { it.time != null && code(it) !in had } }
    private fun tell(c: Context, store: Store, l: List<Visit>) { val all = store.visits.value.map { code(it) }.toSet(); val had = told(c).getStringSet("visits", null) ?: emptySet(); told(c).edit().putStringSet("visits", (had + l.map { code(it) }).filter { it in all }.toSet()).apply() }

    /** A day with something already in it doesn't need a reminder. */
    fun needed(store: Store, now: Long): Boolean { val d = epochDay(now); return store.logs.value.none { epochDay(it.time) == d } && store.goodDays.value.none { it.day == d } && store.checkIns.value.none { it.day == d } }

    private fun token(c: Context, k: Kind) = PendingIntent.getBroadcast(c, 40 + k.ordinal, Intent(c, ReminderReceiver::class.java).putExtra(KIND, k.name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context, store: Store, now: Long = System.currentTimeMillis()) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return; if (store.openFailed.value) return; val s = store.settings.value
        val at = mapOf(Kind.DAY to if (s.remind) next(s.remindAt.coerceIn(0, 1439), now) else null, Kind.VISIT to if (s.remindVisits) untold(c, store).mapNotNull { forVisit(it, now) }.minOrNull() else null)
        at.forEach { (k, x) -> if (x == null) am.cancel(token(c, k)) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, x, token(c, k)) }
    }

    fun fire(c: Context, store: Store, k: Kind, now: Long = System.currentTimeMillis()): Boolean {
        val s = store.settings.value; val soon = untold(c, store).filter { v -> v.time!! > now && evening(v.time) <= now }
        val on = when (k) { Kind.DAY -> s.remind && needed(store, now); Kind.VISIT -> s.remindVisits && soon.isNotEmpty() }
        if (!on || !allowed(c)) return false
        val nm = c.getSystemService(NotificationManager::class.java); val ch = if (k == Kind.DAY) "daily" else "planned"
        nm.createNotificationChannel(NotificationChannel(ch, if (k == Kind.DAY) t("Daily moment") else t("Something planned"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 60 + k.ordinal, open(c, if (k == Kind.DAY) "day" else "visit"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        nm.notify(70 + k.ordinal, Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_notify).setColor(0xFF8A4470.toInt()).setContentTitle(s.appTitle).setContentText(if (k == Kind.DAY) t("A moment for you. How was today?") else t("You have something planned soon. Tap to get ready.")).setContentIntent(open).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build())
        if (k == Kind.VISIT) tell(c, store, soon)
        return true
    }

    /** Opens the app at a place: "day", "visit" or "log". */
    fun open(c: Context, where: String): Intent = Intent(c, MainActivity::class.java).putExtra(OPEN, where).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    fun kind(i: Intent) = runCatching { Kind.valueOf(i.getStringExtra(KIND) ?: "") }.getOrNull()
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val store = (c.applicationContext as SymptomApp).store; Reminders.kind(i)?.let { Reminders.fire(c, store, it) }; Reminders.schedule(c, store) }
}

/** Alarms are lost when a phone restarts, the app updates or the clock changes, so they're set again. The widget follows the date and the phone's language too. */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED)) { val app = c.applicationContext as SymptomApp; app.loadWords(); Reminders.schedule(c, app.store); DayWidget.refresh(c) } }
}
