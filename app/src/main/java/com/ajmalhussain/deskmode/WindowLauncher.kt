package com.ajmalhussain.deskmode

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.View
import android.widget.Toast

/**
 * Opens apps on the laptop's virtual display as resizable windows,
 * with a zoom-from-icon animation, cascading like a desktop OS.
 */
object WindowLauncher {

    const val WINDOWING_MODE_FULLSCREEN = 1
    const val WINDOWING_MODE_FREEFORM = 5

    private var cascade = 0

    fun launchApp(ctx: Context, displayId: Int, entry: AppEntry, freeform: Boolean, source: View?) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(entry.component)
        launch(ctx, displayId, intent, freeform, source)
    }

    fun launch(ctx: Context, displayId: Int, intent: Intent, freeform: Boolean, source: View? = null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        // Zoom out of the icon that was clicked (falls back to plain options)
        val opts = if (source != null && source.isAttachedToWindow)
            ActivityOptions.makeScaleUpAnimation(source, 0, 0, source.width, source.height)
        else ActivityOptions.makeBasic()

        opts.setLaunchDisplayId(displayId)
        if (freeform) {
            opts.setLaunchBounds(nextWindowBounds(ctx, displayId))
            setWindowingMode(opts, WINDOWING_MODE_FREEFORM)
        } else {
            setWindowingMode(opts, WINDOWING_MODE_FULLSCREEN)
        }

        try {
            ctx.startActivity(intent, opts.toBundle())
        } catch (e: Exception) {
            try {   // some apps refuse windows or other displays: retry plainly
                ctx.startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            } catch (e2: Exception) {
                Toast.makeText(ctx, "Couldn't open: ${e2.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Laptop-sized windows: ~62% x 80% of the screen, cascading down-right, above the taskbar. */
    private fun nextWindowBounds(ctx: Context, displayId: Int): Rect {
        val size = Point(1920, 1080)
        ctx.getSystemService(DisplayManager::class.java)?.getDisplay(displayId)?.let {
            @Suppress("DEPRECATION") it.getRealSize(size)
        }
        val taskbar = (TASKBAR_DP * ctx.resources.displayMetrics.density).toInt()
        val w = size.x
        val h = size.y - taskbar
        val winW = (w * 0.62f).toInt()
        val winH = (h * 0.80f).toInt()
        val step = (minOf(w, h) * 0.035f).toInt()
        val left = (w * 0.12f).toInt() + cascade * step
        val top = (h * 0.05f).toInt() + cascade * step
        cascade = (cascade + 1) % 7
        return Rect(left, top, minOf(left + winW, w), minOf(top + winH, h))
    }

    const val TASKBAR_DP = 84   // 60dp bar + 12dp gap above and below

    /** Hidden API; works on most Android 10+ builds, silently skipped where blocked. */
    fun setWindowingMode(opts: ActivityOptions, mode: Int): Boolean = try {
        ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
            .invoke(opts, mode)
        true
    } catch (t: Throwable) {
        false
    }
}
