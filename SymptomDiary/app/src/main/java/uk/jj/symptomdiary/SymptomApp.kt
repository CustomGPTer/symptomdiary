// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.LocaleList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import uk.jj.symptomdiary.data.Store
import uk.jj.symptomdiary.logic.I18n
import uk.jj.symptomdiary.logic.Library

class SymptomApp : Application() {
    val store: Store by lazy { Store.open(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    override fun onCreate() { super.onCreate(); loadWords(); Library.load(this); uk.jj.symptomdiary.logic.Conditions.load(this); keepUp() }

    /** The widget and the reminders follow the diary: both are looked at again a moment after anything they depend on changes. */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun keepUp() {
        scope.launch { combine(store.logs, store.goodDays, store.settings, store.people) { l, g, s, p -> listOf(l, g, s.lockEnabled, s.active, s.onboarded, p) }.distinctUntilChanged().drop(1).debounce(400).collect { DayWidget.refresh(this@SymptomApp) } }
        scope.launch { combine(store.visits, store.settings) { v, s -> listOf(v, s.remind, s.remindAt, s.remindVisits) }.distinctUntilChanged().debounce(400).collect { Reminders.schedule(this@SymptomApp, store) } }
    }

    /** What was chosen in the app, or empty to follow the phone. Android 13 and later keep this themselves. */
    fun language(): String = if (Build.VERSION.SDK_INT >= 33) getSystemService(android.app.LocaleManager::class.java).applicationLocales.let { if (it.isEmpty) "" else I18n.best(it) } else store.settings.value.language
    fun setLanguage(tag: String) {
        if (Build.VERSION.SDK_INT >= 33) getSystemService(android.app.LocaleManager::class.java).applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        else store.updateSettings { it.copy(language = tag) }
        I18n.load(this, tag.ifEmpty { phones() }); DayWidget.refresh(this)
    }
    /** The phone's own languages, whatever has been chosen for this app. */
    fun phoneLocales(): LocaleList = (if (Build.VERSION.SDK_INT >= 33) runCatching { getSystemService(android.app.LocaleManager::class.java).systemLocales }.getOrNull()?.takeIf { !it.isEmpty } else null) ?: android.content.res.Resources.getSystem().configuration.locales
    /** The first of them that the app has. */
    private fun phones(): String = I18n.best(phoneLocales())
    /** The phone's language can change while only the widget and the reminders are in use. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) { super.onConfigurationChanged(newConfig); val was = I18n.locale; loadWords(); if (I18n.locale != was) DayWidget.refresh(this) }
    fun loadWords() { I18n.load(this, language().ifEmpty { phones() }) }
}

/** Switches the home-screen name and icon by turning one launcher alias on and the rest off. */
object LauncherSwitcher {
    val icons = listOf("dusk", "rose", "apricot", "sage", "slate", "night")
    val iconNames = mapOf("dusk" to "Dusk", "rose" to "Rose", "apricot" to "Apricot", "sage" to "Sage", "slate" to "Slate", "night" to "Night")
    val names = listOf("symptomdiary" to "Symptom Diary", "diary" to "Diary", "journal" to "Journal", "notes" to "Notes", "wellbeing" to "Wellbeing", "daily" to "Daily")

    fun label(name: String) = names.firstOrNull { it.first == name }?.second ?: "Symptom Diary"

    fun apply(context: Context, icon: String, name: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        val chosen = ComponentName(pkg, "uk.jj.symptomdiary.L_${icon}_$name")
        pm.setComponentEnabledSetting(chosen, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (i in icons) for ((n, _) in names) {
            if (i == icon && n == name) continue
            pm.setComponentEnabledSetting(ComponentName(pkg, "uk.jj.symptomdiary.L_${i}_$n"), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
