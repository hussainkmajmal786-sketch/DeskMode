package com.ajmalhussain.deskmode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.View
import java.util.concurrent.Executors

/**
 * Process-wide state shared by the desktop (activity) and the taskbar/start menu (service):
 * installed apps, pins, which apps were opened this session, and a few cross-window events.
 */
object Desk {
    lateinit var app: Context; private set
    lateinit var repo: AppRepository; private set

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = LinkedHashSet<() -> Unit>()

    var apps: List<AppEntry> = emptyList(); private set
    var byKey: Map<String, AppEntry> = emptyMap(); private set

    /** Apps opened from DeskMode in this session (shown on the taskbar with a dot). */
    val running = LinkedHashSet<String>()

    /** Set by DeskService so the desktop's Win key can open the start menu. */
    var toggleStart: (() -> Unit)? = null

    /** Phone notifications for the phone island (filled by NotifListener when access is on). */
    var notifications: List<Notif> = emptyList(); private set
    var notifAccess = false; private set
    var notifListener: NotifListener? = null

    fun setNotifications(list: List<Notif>, access: Boolean) {
        main.post { notifications = list; notifAccess = access; changed() }
    }

    /** The phone's name as the user set it ("Vivo V60"), else its model. */
    fun deviceName(ctx: Context): String =
        android.provider.Settings.Global.getString(ctx.contentResolver, android.provider.Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        repo = AppRepository(app)
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = reload()
        }, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        reload()
    }

    fun reload() {
        io.execute {
            val loaded = repo.loadApps()
            repo.seedDefaultsIfNeeded(loaded)
            main.post {
                apps = loaded
                byKey = loaded.associateBy { it.key }
                changed()
            }
        }
    }

    fun observe(l: () -> Unit) { listeners += l; if (apps.isNotEmpty()) l() }
    fun unobserve(l: () -> Unit) { listeners -= l }
    fun changed() = listeners.toList().forEach { it() }

    fun open(ctx: Context, displayId: Int, entry: AppEntry, fullscreen: Boolean = false, source: View? = null) {
        running.remove(entry.key)
        running.add(entry.key)            // most recent last
        changed()
        WindowLauncher.launchApp(ctx, displayId, entry, !fullscreen && repo.freeformWindows, source)
    }

    fun forget(key: String) {
        if (running.remove(key)) changed()
    }
}
