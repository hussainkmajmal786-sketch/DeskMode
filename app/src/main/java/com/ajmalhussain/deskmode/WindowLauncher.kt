package com.ajmalhussain.deskmode

import android.app.Activity
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Rect
import android.widget.Toast

/**
 * Opens apps on the same display the desktop is on (the laptop screen),
 * as resizable freeform windows when the phone supports them.
 */
class WindowLauncher(private val activity: Activity, private val taskbarHeightPx: () -> Int) {

    private var cascade = 0

    fun launch(intent: Intent, freeform: Boolean) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        val opts = ActivityOptions.makeBasic()
        opts.setLaunchDisplayId(currentDisplayId(activity))

        if (freeform) {
            opts.setLaunchBounds(nextWindowBounds())
            setWindowingMode(opts, WINDOWING_MODE_FREEFORM)
        } else {
            setWindowingMode(opts, WINDOWING_MODE_FULLSCREEN)
        }

        try {
            activity.startActivity(intent, opts.toBundle())
        } catch (e: Exception) {
            // Some apps refuse other displays or windows: retry with plain options.
            try {
                activity.startActivity(intent, ActivityOptions.makeBasic()
                    .setLaunchDisplayId(currentDisplayId(activity)).toBundle())
            } catch (e2: Exception) {
                Toast.makeText(activity, "Couldn't open: ${e2.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** New windows cascade down-right like on Windows, wrapping after 8. */
    private fun nextWindowBounds(): Rect {
        val root = activity.window.decorView
        val w = root.width.takeIf { it > 0 } ?: 1920
        val h = (root.height.takeIf { it > 0 } ?: 1080) - taskbarHeightPx()
        val winW = (w * 0.62f).toInt()
        val winH = (h * 0.78f).toInt()
        val step = (w * 0.022f).toInt()
        val left = (w * 0.10f).toInt() + cascade * step
        val top = (h * 0.06f).toInt() + cascade * step
        cascade = (cascade + 1) % 8
        return Rect(left, top, minOf(left + winW, w), minOf(top + winH, h))
    }

    companion object {
        const val WINDOWING_MODE_FULLSCREEN = 1
        const val WINDOWING_MODE_FREEFORM = 5

        @Suppress("DEPRECATION")
        fun currentDisplayId(activity: Activity): Int = activity.windowManager.defaultDisplay.displayId

        /** Hidden API; works on most Android 10+ builds, silently skipped where blocked. */
        fun setWindowingMode(opts: ActivityOptions, mode: Int): Boolean = try {
            ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(opts, mode)
            true
        } catch (t: Throwable) {
            false
        }
    }
}
