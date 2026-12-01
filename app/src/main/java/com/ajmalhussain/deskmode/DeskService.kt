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
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import com.ajmalhussain.deskmode.Ui.dp

/**
 * Keeps the taskbar and start menu on top of every app window on the laptop display.
 * They are overlay windows, so they stay visible while apps are open, like DeX.
 */
class DeskService : Service() {

    private var displayId = -1
    private var winCtx: Context? = null
    private var wm: WindowManager? = null
    private var taskbar: TaskbarView? = null
    private var menu: StartMenuView? = null
    private var menuClosedAt = 0L
    private var blurred = false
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

    // ------------------------------------------------------------------ windows

    private fun attach(id: Int) {
        detach()
        val display = dm.getDisplay(id) ?: return
        if (!Settings.canDrawOverlays(this)) return
        val ctx = if (Build.VERSION.SDK_INT >= 30)
            createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        else createDisplayContext(display)
        val w = ctx.getSystemService(WindowManager::class.java)!!
        displayId = id
        winCtx = ctx
        wm = w
        blurred = Build.VERSION.SDK_INT >= 31 && w.isCrossWindowBlurEnabled

        val bar = TaskbarView(ctx, id, blurred, onStart = { toggleStart() }, onAppMenu = { app, v -> appMenu(app, v) })
        w.addView(bar, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, ctx.dp(WindowLauncher.TASKBAR_DP), focusable = false).apply {
            gravity = Gravity.BOTTOM
            if (blurred && Build.VERSION.SDK_INT >= 31) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = ctx.dp(36)
            }
        })
        taskbar = bar
        Desk.toggleStart = { toggleStart() }
    }

    private fun detach() {
        val w = wm ?: return
        menu?.let { runCatching { w.removeView(it) } }
        taskbar?.let { runCatching { w.removeView(it) } }
        menu = null; taskbar = null; wm = null; winCtx = null; displayId = -1
        Desk.toggleStart = null
    }

    private fun overlayParams(width: Int, height: Int, focusable: Boolean) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    )

    // ------------------------------------------------------------------ start menu

    fun toggleStart() {
        if (menu != null) closeStart()
        else if (SystemClock.uptimeMillis() - menuClosedAt > 250) openStart()   // click on Apps while open = close
    }

    private fun openStart() {
        val ctx = winCtx ?: return
        val w = wm ?: return
        val size = Point().also { @Suppress("DEPRECATION") dm.getDisplay(displayId)?.getRealSize(it) }
        val width = minOf(ctx.dp(660), size.x - ctx.dp(20))
        val height = minOf(ctx.dp(600), size.y - ctx.dp(WindowLauncher.TASKBAR_DP + 20))
        val m = StartMenuView(ctx, displayId, blurred, onClose = { closeStart() }, onAppMenu = { app, v -> appMenu(app, v) })
        m.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) closeStart(); false }
        w.addView(m, overlayParams(width, height, focusable = true).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = ctx.dp(10)
            y = ctx.dp(WindowLauncher.TASKBAR_DP + 10)
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        })
        menu = m
        m.animateIn()
    }

    private fun closeStart() {
        val m = menu ?: return
        val w = wm ?: return
        menu = null
        menuClosedAt = SystemClock.uptimeMillis()
        m.animateOut { runCatching { w.removeView(m) } }
    }

    private fun appMenu(app: AppEntry, anchor: View) {
        val w = wm ?: return
        GlassMenu.showAbove(w, anchor, GlassMenu.appItems(anchor.context, displayId, app).map { (t, a) ->
            t to { closeStart(); a() }
        }, blurred)
    }

    // ------------------------------------------------------------------ lifecycle helpers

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
        private const val CHANNEL = "desk"

        fun start(ctx: Context, displayId: Int, toggleStart: Boolean = false) {
            val i = Intent(ctx, DeskService::class.java).putExtra(EXTRA_DISPLAY, displayId)
            if (toggleStart) i.action = ACTION_TOGGLE_START
            ctx.startForegroundService(i)
        }
    }
}
