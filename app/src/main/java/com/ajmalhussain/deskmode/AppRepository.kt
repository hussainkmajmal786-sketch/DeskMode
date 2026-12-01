package com.ajmalhussain.deskmode

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process

data class AppEntry(val label: String, val component: ComponentName, val icon: Drawable) {
    val key: String get() = component.flattenToString()
    val packageName: String get() = component.packageName
}

/** Loads installed apps and stores the user's pins and settings. */
class AppRepository(private val ctx: Context) {

    private val prefs = ctx.getSharedPreferences("deskmode", Context.MODE_PRIVATE)
    private val launcherApps = ctx.getSystemService(LauncherApps::class.java)!!

    /** Slow (loads icons): call off the main thread. */
    fun loadApps(): List<AppEntry> =
        launcherApps.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != ctx.packageName }
            .map { AppEntry(it.label.toString(), it.componentName, it.getBadgedIcon(0)) }
            .sortedBy { it.label.lowercase() }

    // ---- pins (ordered lists, stored as "a|b|c") ----

    fun taskbarPins(): List<String> = readList(KEY_TASKBAR)
    fun desktopPins(): List<String> = readList(KEY_DESKTOP)

    fun toggleTaskbarPin(key: String) = toggle(KEY_TASKBAR, key)
    fun toggleDesktopPin(key: String) = toggle(KEY_DESKTOP, key)

    /** First run: pin the common apps that exist on this phone. */
    fun seedDefaultsIfNeeded(apps: List<AppEntry>) {
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        val byPkg = apps.groupBy { it.packageName }
        fun pick(pkgs: List<String>) = pkgs.mapNotNull { byPkg[it]?.firstOrNull()?.key }
        writeList(KEY_TASKBAR, pick(DEFAULT_TASKBAR))
        writeList(KEY_DESKTOP, pick(DEFAULT_DESKTOP))
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
    }

    var freeformWindows: Boolean
        get() = prefs.getBoolean(KEY_FREEFORM, true)
        set(v) { prefs.edit().putBoolean(KEY_FREEFORM, v).apply() }

    var wallpaperIndex: Int
        get() = prefs.getInt(KEY_WALLPAPER, 0)
        set(v) { prefs.edit().putInt(KEY_WALLPAPER, v).apply() }

    private fun readList(key: String): List<String> =
        prefs.getString(key, "").orEmpty().split('|').filter { it.isNotBlank() }

    private fun writeList(key: String, list: List<String>) {
        prefs.edit().putString(key, list.joinToString("|")).apply()
    }

    private fun toggle(key: String, item: String) {
        val list = readList(key).toMutableList()
        if (!list.remove(item)) list.add(item)
        writeList(key, list)
    }

    companion object {
        private const val KEY_TASKBAR = "taskbar"
        private const val KEY_DESKTOP = "desktop"
        private const val KEY_SEEDED = "seeded"
        private const val KEY_FREEFORM = "freeform"
        private const val KEY_WALLPAPER = "wallpaper"

        private val FILES = listOf("com.google.android.apps.nbu.files", "com.google.android.documentsui",
            "com.android.documentsui", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer")
        private val BROWSER = listOf("com.android.chrome", "org.mozilla.firefox", "com.brave.browser",
            "com.microsoft.emmx", "com.sec.android.app.sbrowser")
        private val DEFAULT_TASKBAR = BROWSER.take(1) + FILES + listOf(
            "com.google.android.gm", "com.whatsapp", "com.google.android.youtube", "com.android.settings")
        private val DEFAULT_DESKTOP = FILES + BROWSER + listOf(
            "com.google.android.apps.docs", "com.google.android.calculator", "com.android.settings")
    }
}
