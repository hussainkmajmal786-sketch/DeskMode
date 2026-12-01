package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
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
 * Floating taskbar, always above app windows:
 * [apps] | pinned + open apps ............ [phone island] clock
 */
@SuppressLint("ViewConstructor")
class TaskbarView(
    ctx: Context,
    private val displayId: Int,
    private val onStart: () -> Unit,
    private val onIsland: () -> Unit,
    private val onAppMenu: (AppEntry, View) -> Unit,
) : LinearLayout(ctx) {

    private val appsButton = FrameLayout(ctx)
    private val appsIcon = ImageView(ctx)
    private val appsRow = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val island = LinearLayout(ctx)
    private val ring = Ui.BatteryRing(resources.displayMetrics.density)
    private val islandSub = Ui.text(ctx, "", 11f, 500, Ui.MUTED)
    private val badge = Ui.text(ctx, "", 10f, 700, 0xFF2A1A00.toInt())
    private var shownKeys = emptyList<String>()
    private val refresh: () -> Unit = { rebuildApps(); updateBadge() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Ui.panel(ctx, 20, Ui.BAR, 0x17FFFFFF)
        elevation = context.dpf(12)
        setPadding(context.dp(7), 0, context.dp(4), 0)

        // Apps button
        appsButton.apply {
            tooltipText = "Apps (Win)"
            addView(appsIcon.apply { setImageDrawable(context.icon("ic_apps", Ui.ACCENT_INK)) },
                FrameLayout.LayoutParams(context.dp(22), context.dp(22), Gravity.CENTER))
            setOnClickListener { onStart() }
            springy()
        }
        setStartOpen(false)
        addView(appsButton, LayoutParams(context.dp(46), context.dp(46)))
        addView(View(ctx).apply { setBackgroundColor(0x1FFFFFFF) },
            LayoutParams(context.dp(1), context.dp(28)).apply { setMargins(context.dp(10), 0, context.dp(8), 0) })
        addView(appsRow, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        // Phone island: the phone powering this desktop
        island.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(7), 0, context.dp(16), 0)
            isClickable = true
            tooltipText = "Phone"
            addView(ImageView(ctx).apply { setImageDrawable(ring) }, LayoutParams(context.dp(30), context.dp(30)))
            addView(LinearLayout(ctx).apply {
                orientation = VERTICAL
                setPadding(context.dp(10), 0, context.dp(14), 0)
                addView(Ui.text(ctx, Desk.deviceName(ctx), 13f, 600))
                addView(islandSub.apply { setPadding(0, context.dp(2), 0, 0) })
            })
            addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_wifi")) }, LayoutParams(context.dp(18), context.dp(18)))
            addView(FrameLayout(ctx).apply {
                clipChildren = false
                addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_bell")) },
                    FrameLayout.LayoutParams(context.dp(18), context.dp(18), Gravity.CENTER))
                addView(badge.apply {
                    gravity = Gravity.CENTER
                    minWidth = context.dp(16)
                    setPadding(context.dp(4), 0, context.dp(4), 0)
                    background = Ui.rounded(Ui.AMBER, context.dpf(8))
                    visibility = GONE
                }, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(16), Gravity.TOP or Gravity.END)
                    .apply { topMargin = -context.dp(2); marginEnd = -context.dp(6) })
            }, LayoutParams(context.dp(28), context.dp(28)).apply { marginStart = context.dp(8) })
            setOnClickListener { onIsland() }
        }
        clipChildren = false
        setIslandOpen(false)
        addView(island, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(44)))

        // Clock
        addView(LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(context.dp(14), context.dp(6), context.dp(12), context.dp(6))
            background = Ui.hoverBackground(ctx, 12)
            setOnClickListener {
                WindowLauncher.launch(context, displayId,
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), Desk.repo.freeformWindows)
            }
            addView(clock("h:mm a", "HH:mm", 14f, 600, Ui.INK))
            addView(clock("EEE, d MMM", "EEE, d MMM", 11.5f, 500, Ui.MUTED).apply { setPadding(0, context.dp(3), 0, 0) })
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(4) })
    }

    private fun clock(f12: String, f24: String, size: Float, weight: Int, color: Int) = TextClock(context).apply {
        format12Hour = f12; format24Hour = f24
        textSize = size; typeface = Ui.font(context, weight); setTextColor(color)
        gravity = Gravity.END; includeFontPadding = false
    }

    fun setStartOpen(open: Boolean) {
        appsButton.background = if (open) Ui.rounded(Ui.ACCENT, context.dpf(14)) else Ui.hoverBackground(context, 14, Ui.ACCENT_SOFT)
        appsIcon.setImageDrawable(context.icon("ic_apps", if (open) Ui.ON_ACCENT else Ui.ACCENT_INK))
    }

    fun setIslandOpen(open: Boolean) {
        island.background = if (open) Ui.rounded(0x387C9CFF, context.dpf(22), Ui.ACCENT, context.dp(1))
        else Ui.rounded(Ui.ISLAND, context.dpf(22), 0x597C9CFF, context.dp(1))
        islandSub.setTextColor(if (open) Ui.ACCENT_INK else Ui.MUTED)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Desk.observe(refresh)
        context.applicationContext.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        // the one orchestrated entrance: the bar rises into place
        translationY = context.dpf(80)
        alpha = 0f
        animate().translationY(0f).alpha(1f).setDuration(Ui.SLOW + 60).setInterpolator(Ui.EMPHASIZED_DECEL).start()
    }

    override fun onDetachedFromWindow() {
        Desk.unobserve(refresh)
        runCatching { context.applicationContext.unregisterReceiver(batteryReceiver) }
        super.onDetachedFromWindow()
    }

    private fun updateBadge() {
        val n = Desk.notifications.size
        badge.visibility = if (n > 0) VISIBLE else GONE
        badge.text = if (n > 9) "9+" else n.toString()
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
            appsRow.addView(button, LayoutParams(context.dp(50), context.dp(50)).apply { marginEnd = context.dp(4) })
            if (key !in previous && previous.isNotEmpty()) {
                button.scaleX = 0.5f; button.scaleY = 0.5f; button.alpha = 0f
                button.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Ui.MEDIUM).setInterpolator(Ui.EMPHASIZED_DECEL).start()
            }
        }
    }

    private fun appButton(entry: AppEntry, running: Boolean, latest: Boolean) = FrameLayout(context).apply {
        background = Ui.hoverBackground(context, 14, if (latest) 0x14FFFFFF else 0)
        tooltipText = entry.label
        addView(ImageView(context).apply { setImageDrawable(entry.icon) },
            FrameLayout.LayoutParams(context.dp(32), context.dp(32), Gravity.CENTER))
        if (running) addView(View(context).apply {
            background = Ui.rounded(if (latest) Ui.ACCENT else 0xB3EEF2F8.toInt(), context.dpf(2))
        }, FrameLayout.LayoutParams(context.dp(if (latest) 18 else 6), context.dp(3),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = context.dp(4) })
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
            ring.percent = level * 100 / scale
            ring.charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            islandSub.text = if (ring.charging) "${ring.percent}%, charging" else "${ring.percent}%"
        }
    }

}
