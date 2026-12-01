package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf
import com.ajmalhussain.deskmode.Ui.icon
import com.ajmalhussain.deskmode.Ui.springy

/**
 * Bottom bar, always on top of app windows:
 * [apps] | pinned + running apps ............ wifi  volume  battery  clock
 */
@SuppressLint("ViewConstructor")
class TaskbarView(
    ctx: Context,
    private val displayId: Int,
    blurred: Boolean,
    private val onStart: () -> Unit,
    private val onAppMenu: (AppEntry, View) -> Unit,
) : LinearLayout(ctx) {

    private val appsRow = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val battery = Ui.BatteryDrawable(resources.displayMetrics.density)
    private val batteryText = Ui.label(ctx, "", 12f)
    private var shownKeys = emptyList<String>()
    private val refresh: () -> Unit = { rebuildApps() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(8), 0, context.dp(10), 0)
        background = GradientDrawable().apply {
            setColor(if (blurred) Ui.GLASS else Ui.GLASS_SOLID)
            setStroke(context.dp(1), Ui.STROKE)
        }

        addView(trayButton("ic_apps", "Apps  (Win)") { onStart() }, LayoutParams(context.dp(46), context.dp(46)))
        addView(View(ctx).apply { setBackgroundColor(0x26FFFFFF) },
            LayoutParams(context.dp(1), context.dp(26)).apply { setMargins(context.dp(6), 0, context.dp(6), 0) })
        addView(appsRow, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        addView(trayButton("ic_wifi", "Internet") {
            WindowLauncher.launch(context, displayId, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), false)
        }, LayoutParams(context.dp(40), context.dp(40)))
        addView(trayButton("ic_volume", "Volume") {
            WindowLauncher.launch(context, displayId, Intent(Settings.Panel.ACTION_VOLUME), false)
        }, LayoutParams(context.dp(40), context.dp(40)))

        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(8), 0, context.dp(6), 0)
            addView(ImageView(ctx).apply { setImageDrawable(battery) }, LayoutParams(context.dp(24), context.dp(18)))
            addView(batteryText.apply { setPadding(context.dp(5), 0, 0, 0) })
        })

        addView(LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(context.dp(10), context.dp(4), context.dp(10), context.dp(4))
            background = Ui.hoverBackground(ctx)
            setOnClickListener {
                WindowLauncher.launch(context, displayId,
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), true)
            }
            addView(TextClock(ctx).apply {
                format12Hour = "h:mm a"; format24Hour = "HH:mm"
                setTextColor(Ui.TEXT); textSize = 13f; gravity = Gravity.END
            })
            addView(TextClock(ctx).apply {
                format12Hour = "EEE, d MMM"; format24Hour = "EEE, d MMM"
                setTextColor(Ui.TEXT_DIM); textSize = 11f; gravity = Gravity.END
            })
        })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Desk.observe(refresh)
        context.applicationContext.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        // slide up into place
        translationY = context.dpf(WindowLauncher.TASKBAR_DP)
        alpha = 0f
        animate().translationY(0f).alpha(1f).setDuration(Ui.SLOW).setInterpolator(Ui.EMPHASIZED_DECEL).start()
    }

    override fun onDetachedFromWindow() {
        Desk.unobserve(refresh)
        runCatching { context.applicationContext.unregisterReceiver(batteryReceiver) }
        super.onDetachedFromWindow()
    }

    private fun trayButton(iconName: String, tip: String, onClick: () -> Unit) = FrameLayout(context).apply {
        background = Ui.hoverBackground(context)
        tooltipText = tip
        addView(ImageView(context).apply { setImageDrawable(context.icon(iconName)) },
            FrameLayout.LayoutParams(context.dp(22), context.dp(22), Gravity.CENTER))
        setOnClickListener { onClick() }
        springy(1.06f)
    }

    /** Pinned apps first, then other apps opened this session. New icons pop in. */
    private fun rebuildApps() {
        val pins = Desk.repo.taskbarPins()
        val keys = (pins + Desk.running.filter { it !in pins }).filter { Desk.byKey.containsKey(it) }
        val latest = Desk.running.lastOrNull()
        val previous = shownKeys.toSet()
        shownKeys = keys
        appsRow.removeAllViews()
        for (key in keys) {
            val entry = Desk.byKey[key] ?: continue
            val button = appButton(entry, key in Desk.running, key == latest)
            appsRow.addView(button, LayoutParams(context.dp(48), context.dp(48)).apply { marginEnd = context.dp(2) })
            if (key !in previous && previous.isNotEmpty()) {
                button.scaleX = 0.5f; button.scaleY = 0.5f; button.alpha = 0f
                button.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Ui.MEDIUM).setInterpolator(Ui.EMPHASIZED_DECEL).start()
            }
        }
    }

    private fun appButton(entry: AppEntry, running: Boolean, latest: Boolean) = FrameLayout(context).apply {
        background = Ui.hoverBackground(context)
        tooltipText = entry.label
        addView(ImageView(context).apply { setImageDrawable(entry.icon) },
            FrameLayout.LayoutParams(context.dp(30), context.dp(30), Gravity.CENTER))
        if (running) {
            val dot = View(context).apply { background = Ui.rounded(if (latest) Ui.ACCENT else 0xB3FFFFFF.toInt(), context.dpf(2)) }
            addView(dot, FrameLayout.LayoutParams(context.dp(if (latest) 16 else 6), context.dp(3),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = context.dp(3) })
        }
        setOnClickListener { Desk.open(context, displayId, entry, source = this) }
        setOnContextClickListener { onAppMenu(entry, this); true }
        setOnLongClickListener { onAppMenu(entry, this); true }
        springy()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (level < 0) return
            battery.percent = level * 100 / scale
            battery.charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            batteryText.text = "${battery.percent}%"
        }
    }

}
