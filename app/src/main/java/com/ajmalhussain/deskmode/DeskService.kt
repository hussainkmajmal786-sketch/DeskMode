package com.ajmalhussain.deskmode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.ajmalhussain.deskmode.Ui.dp

/**
 * Floating taskbar, start menu and phone island on the laptop display.
 * They are overlay windows, so they stay above every app window.
 */
class DeskService : Service() {

    private var displayId = -1
    private var winCtx: Context? = null
    private var wm: WindowManager? = null
    private var taskbar: TaskbarView? = null
    private var scrim: View? = null
    private var menu: StartMenuView? = null
    private var islandPanel: IslandPanelView? = null
    private var closedAt = 0L
    private val dm by lazy { getSystemService(DisplayManager::class.java)!! }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        Desk.init(this)
        goForeground()
        dm.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getIntExtra(EXTRA_DISPLAY, -1) ?: -1
        if (id > 0 && (id != displayId || taskbar == null)) attach(id)
        if (intent?.action == ACTION_TOGGLE_START) toggleStart()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        dm.unregisterDisplayListener(displayListener)
        detach()
        super.onDestroy()
    }

    private fun screen(): Point = Point(1920, 1080).also { @Suppress("DEPRECATION") dm.getDisplay(displayId)?.getRealSize(it) }

    // ------------------------------------------------------------------ taskbar

    private fun attach(id: Int) {
        detach()
        val display = dm.getDisplay(id) ?: return
        if (!Settings.canDrawOverlays(this)) return
        val ctx = if (Build.VERSION.SDK_INT >= 30)
            createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        else createDisplayContext(display)
        val w = ctx.getSystemService(WindowManager::class.java)!!
        displayId = id; winCtx = ctx; wm = w

        val bar = TaskbarView(ctx, id,
            onStart = { toggleStart() },
            onIsland = { toggleIsland() },
            onAppMenu = { app, v -> appMenu(app, v) })
        // the bar floats 12dp above the bottom edge and 12dp from the sides
        w.addView(bar, overlay(screen().x - ctx.dp(24), ctx.dp(BAR_DP), focusable = false).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = ctx.dp(12)
            y = ctx.dp(12)
        })
        taskbar = bar
        Desk.toggleStart = { toggleStart() }
    }

    private fun detach() {
        val w = wm ?: return
        listOf(menu, islandPanel, scrim, taskbar).forEach { v -> v?.let { runCatching { w.removeView(it) } } }
        menu = null; islandPanel = null; scrim = null; taskbar = null
        wm = null; winCtx = null; displayId = -1
        Desk.toggleStart = null
    }

    private fun overlay(width: Int, height: Int, focusable: Boolean) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    )

    // ------------------------------------------------------------------ scrim: dims everything above the taskbar while a panel is open

    private fun showScrim() {
        val ctx = winCtx ?: return
        val w = wm ?: return
        if (scrim != null) return
        val s = View(ctx).apply {
            setBackgroundColor(0x47060912)
            alpha = 0f
            setOnClickListener { closePanels() }
        }
        val size = screen()
        w.addView(s, overlay(size.x, size.y - ctx.dp(BAR_DP + 12), focusable = false).apply { gravity = Gravity.TOP or Gravity.START })
        s.animate().alpha(1f).setDuration(Ui.MEDIUM).start()
        scrim = s
    }

    private fun hideScrim() {
        val s = scrim ?: return
        val w = wm ?: return
        scrim = null
        s.animate().alpha(0f).setDuration(Ui.FAST).withEndAction { runCatching { w.removeView(s) } }.start()
    }

    private fun closePanels() { closeStart(); closeIsland() }

    // ------------------------------------------------------------------ start menu

    fun toggleStart() {
        if (menu != null) closeStart()
        else if (SystemClock.uptimeMillis() - closedAt > 200) openStart()
    }

    private fun openStart() {
        val ctx = winCtx ?: return
        val w = wm ?: return
        closeIsland()
        showScrim()
        val size = screen()
        val width = minOf(ctx.dp(660), size.x - ctx.dp(24))
        val height = minOf(ctx.dp(640), size.y - ctx.dp(BAR_DP + 36))
        val m = StartMenuView(ctx, displayId, onClose = { closeStart() }, onAppMenu = { app, v -> appMenu(app, v) })
        w.addView(m, overlay(width, height, focusable = true).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = ctx.dp(12)
            y = ctx.dp(BAR_DP + 24)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        })
        menu = m
        taskbar?.setStartOpen(true)
        m.animateIn()
    }

    private fun closeStart() {
        val m = menu ?: return
        val w = wm ?: return
        menu = null
        closedAt = SystemClock.uptimeMillis()
        taskbar?.setStartOpen(false)
        if (islandPanel == null) hideScrim()
        m.animateOut { runCatching { w.removeView(m) } }
    }

    // ------------------------------------------------------------------ phone island

    private fun toggleIsland() {
        if (islandPanel != null) closeIsland()
        else if (SystemClock.uptimeMillis() - closedAt > 200) openIsland()
    }

    private fun openIsland() {
        val ctx = winCtx ?: return
        val w = wm ?: return
        closeStart()
        showScrim()
        val p = IslandPanelView(ctx, displayId, onClose = { closeIsland() })
        w.addView(p, overlay(ctx.dp(400), WindowManager.LayoutParams.WRAP_CONTENT, focusable = true).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            x = ctx.dp(12)
            y = ctx.dp(BAR_DP + 24)
        })
        islandPanel = p
        taskbar?.setIslandOpen(true)
        p.post { p.animateIn() }
    }

    private fun closeIsland() {
        val p = islandPanel ?: return
        val w = wm ?: return
        islandPanel = null
        closedAt = SystemClock.uptimeMillis()
        taskbar?.setIslandOpen(false)
        if (menu == null) hideScrim()
        p.animateOut { runCatching { w.removeView(p) } }
    }

    // ------------------------------------------------------------------ menus

    private fun appMenu(app: AppEntry, anchor: View) {
        val w = wm ?: return
        GlassMenu.showAbove(w, anchor, GlassMenu.appItems(anchor.context, displayId, app).map { item ->
            MenuItem(item.title, item.danger, item.divider) { closePanels(); item.action() }
        }, header = app)
    }

    // ------------------------------------------------------------------ lifecycle

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayChanged(id: Int) {}
        override fun onDisplayRemoved(id: Int) {
            if (id == displayId) { detach(); stopSelf() }   // laptop disconnected
        }
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)!!
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Desktop", NotificationManager.IMPORTANCE_MIN))
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(resources.getIdentifier("ic_apps", "drawable", packageName))
            .setContentTitle("DeskMode is running")
            .setContentText("Your desktop is on the laptop screen")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, n)
    }

    companion object {
        const val EXTRA_DISPLAY = "display_id"
        const val ACTION_TOGGLE_START = "com.ajmalhussain.deskmode.TOGGLE_START"
        const val BAR_DP = 60
        private const val CHANNEL = "desk"

        fun start(ctx: Context, displayId: Int, toggleStart: Boolean = false) {
            val i = Intent(ctx, DeskService::class.java).putExtra(EXTRA_DISPLAY, displayId)
            if (toggleStart) i.action = ACTION_TOGGLE_START
            ctx.startForegroundService(i)
        }
    }
}
