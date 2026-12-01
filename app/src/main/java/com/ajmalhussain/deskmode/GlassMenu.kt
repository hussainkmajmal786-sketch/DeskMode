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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf

class MenuItem(val title: String, val danger: Boolean = false, val divider: Boolean = false, val action: () -> Unit)

/** Right-click menu: optional app header, items, a divider before system actions. Pops in from its corner. */
object GlassMenu {

    private fun content(ctx: Context, header: AppEntry?, items: List<MenuItem>, dismiss: () -> Unit) =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.panel(ctx, 16)
            elevation = ctx.dpf(18)
            setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
            minimumWidth = ctx.dp(240)
            if (header != null) addView(LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(12), ctx.dp(12))
                addView(ImageView(ctx).apply { setImageDrawable(header.icon) }, LinearLayout.LayoutParams(ctx.dp(28), ctx.dp(28)))
                addView(Ui.text(ctx, header.label, 13.5f, 600).apply { setPadding(ctx.dp(10), 0, 0, 0) })
            })
            for (item in items) {
                if (item.divider) addView(View(ctx).apply { setBackgroundColor(Ui.STROKE) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(1)).apply {
                        setMargins(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4))
                    })
                addView(Ui.text(ctx, item.title, 13.5f, 500, if (item.danger) Ui.DANGER else Ui.INK).apply {
                    setPadding(ctx.dp(12), ctx.dp(10), ctx.dp(24), ctx.dp(10))
                    background = Ui.hoverBackground(ctx, 10)
                    isClickable = true
                    setOnClickListener { dismiss(); item.action() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
        }

    private fun popIn(v: View, fromBottom: Boolean) {
        v.pivotX = 0f
        v.pivotY = if (fromBottom) v.measuredHeight.toFloat() else 0f
        v.alpha = 0f; v.scaleX = 0.94f; v.scaleY = 0.94f
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Ui.FAST).setInterpolator(Ui.EMPHASIZED_DECEL).start()
    }

    /** In the desktop activity: at the pointer (screen x, y). */
    fun showInActivity(anchor: View, x: Int, y: Int, items: List<MenuItem>, header: AppEntry? = null) {
        var popup: PopupWindow? = null
        val view = content(anchor.context, header, items) { popup?.dismiss() }
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val screen = anchor.rootView
        val px = x.coerceAtMost(screen.width - view.measuredWidth - anchor.context.dp(8))
        val py = y.coerceAtMost(screen.height - view.measuredHeight - anchor.context.dp(WindowLauncher.TASKBAR_DP))
        popup = PopupWindow(view, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(0))
            isOutsideTouchable = true
            showAtLocation(anchor, Gravity.TOP or Gravity.START, px, py)
        }
        popIn(view, fromBottom = false)
    }

    /** Above a taskbar item (overlay window), kept on screen. */
    fun showAbove(wm: WindowManager, anchor: View, items: List<MenuItem>, header: AppEntry? = null) {
        val ctx = anchor.context
        var view: View? = null
        val dismiss = { view?.let { v -> view = null; runCatching { wm.removeView(v) } }; Unit }
        val v = content(ctx, header, items, dismiss)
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
            x = loc[0].coerceAtMost(screenW - v.measuredWidth - ctx.dp(12)).coerceAtLeast(ctx.dp(12))
            y = (loc[1] - v.measuredHeight - ctx.dp(14)).coerceAtLeast(ctx.dp(12))
        }
        v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) dismiss(); false }
        wm.addView(v, lp)
        popIn(v, fromBottom = true)
    }

    /** The menu for an app icon, wherever it is. */
    fun appItems(ctx: Context, displayId: Int, app: AppEntry): List<MenuItem> {
        val repo = Desk.repo
        val onTaskbar = app.key in repo.taskbarPins()
        val onDesktop = app.key in repo.desktopPins()
        val freeform = repo.freeformWindows
        return buildList {
            add(MenuItem("Open new window") { Desk.open(ctx, displayId, app) })
            add(MenuItem(if (freeform) "Open full screen" else "Open in a window") { Desk.open(ctx, displayId, app, fullscreen = freeform) })
            add(MenuItem(if (onTaskbar) "Unpin from taskbar" else "Pin to taskbar") { repo.toggleTaskbarPin(app.key); Desk.changed() })
            add(MenuItem(if (onDesktop) "Remove from desktop" else "Add to desktop") { repo.toggleDesktopPin(app.key); Desk.changed() })
            if (app.key in Desk.running && !onTaskbar) add(MenuItem("Remove from taskbar") { Desk.forget(app.key) })
            add(MenuItem("App info", divider = true) {
                WindowLauncher.launch(ctx, displayId,
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), freeform)
            })
            add(MenuItem("Uninstall", danger = true) {
                WindowLauncher.launch(ctx, displayId, Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}")), false)
            })
        }
    }
}
