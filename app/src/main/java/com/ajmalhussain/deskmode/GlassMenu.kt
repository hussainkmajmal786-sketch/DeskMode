package com.ajmalhussain.deskmode

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf

typealias MenuItems = List<Pair<String, () -> Unit>>

/** Right-click menu with the same glass look everywhere. Pops in with a quick scale + fade. */
object GlassMenu {

    private fun content(ctx: Context, items: MenuItems, blurred: Boolean, dismiss: () -> Unit) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.glass(ctx, 14, blurred)
            elevation = ctx.dpf(16)
            setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
            minimumWidth = ctx.dp(200)
            for ((title, action) in items) {
                addView(TextView(ctx).apply {
                    text = title
                    textSize = 13.5f
                    setTextColor(Ui.TEXT)
                    setPadding(ctx.dp(14), ctx.dp(9), ctx.dp(24), ctx.dp(9))
                    background = Ui.hoverBackground(ctx, 9)
                    setOnClickListener { dismiss(); action() }
                })
            }
        }

    private fun popIn(v: View) {
        v.alpha = 0f; v.scaleX = 0.94f; v.scaleY = 0.94f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Ui.FAST).setInterpolator(Ui.EMPHASIZED_DECEL).start()
    }

    /** Inside an activity (the desktop): a PopupWindow at screen position x, y. */
    fun showInActivity(anchor: View, x: Int, y: Int, items: MenuItems) {
        var popup: PopupWindow? = null
        val view = content(anchor.context, items, blurred = false) { popup?.dismiss() }
        popup = PopupWindow(view, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(0))
            isOutsideTouchable = true
            elevation = anchor.context.dpf(16)
            showAtLocation(anchor, Gravity.TOP or Gravity.START, x, y)
        }
        popIn(view)
    }

    /** Above the taskbar (overlay window): opens just above [anchor], kept on screen. */
    fun showAbove(wm: WindowManager, anchor: View, items: MenuItems, blurred: Boolean) {
        val ctx = anchor.context
        var view: View? = null
        val dismiss = { view?.let { v -> view = null; runCatching { wm.removeView(v) } }; Unit }
        val v = content(ctx, items, blurred, dismiss)
        view = v
        v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val loc = IntArray(2).also { anchor.getLocationOnScreen(it) }
        val screenW = ctx.resources.displayMetrics.widthPixels
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = loc[0].coerceAtMost(screenW - v.measuredWidth - ctx.dp(8)).coerceAtLeast(ctx.dp(8))
            y = (loc[1] - v.measuredHeight - ctx.dp(10)).coerceAtLeast(ctx.dp(8))
        }
        v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) dismiss(); false }
        wm.addView(v, lp)
        popIn(v)
    }

    /** The menu for an app icon, wherever it is. */
    fun appItems(ctx: Context, displayId: Int, app: AppEntry): MenuItems {
        val repo = Desk.repo
        val onTaskbar = app.key in repo.taskbarPins()
        val onDesktop = app.key in repo.desktopPins()
        val freeform = repo.freeformWindows
        return buildList {
            add("Open" to { Desk.open(ctx, displayId, app) })
            add((if (freeform) "Open full screen" else "Open in a window") to {
                Desk.open(ctx, displayId, app, fullscreen = freeform)
            })
            add((if (onTaskbar) "Unpin from taskbar" else "Pin to taskbar") to {
                repo.toggleTaskbarPin(app.key); Desk.changed()
            })
            add((if (onDesktop) "Remove from desktop" else "Add to desktop") to {
                repo.toggleDesktopPin(app.key); Desk.changed()
            })
            if (app.key in Desk.running && !onTaskbar) add("Remove from taskbar" to { Desk.forget(app.key) })
            add("App info" to {
                WindowLauncher.launch(ctx, displayId,
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), freeform)
            })
            add("Uninstall" to {
                WindowLauncher.launch(ctx, displayId, Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), false)
            })
        }
    }
}
