package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.Settings
import android.text.format.DateUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf
import com.ajmalhussain.deskmode.Ui.icon

/** The phone island, opened: battery, quick tiles, volume and the phone's notifications. */
@SuppressLint("ViewConstructor")
class IslandPanelView(
    ctx: Context,
    private val displayId: Int,
    private val onClose: () -> Unit,
) : LinearLayout(ctx) {

    private val ring = Ui.BatteryRing(resources.displayMetrics.density, label = true, ctx = ctx)
    private val batteryLine = Ui.text(ctx, "", 12.5f, 500, Ui.MUTED)
    private val list = LinearLayout(ctx).apply { orientation = VERTICAL }
    private val clearAll = Ui.text(ctx, "Clear all", 12.5f, 600, Ui.ACCENT_INK)
    private val audio = ctx.getSystemService(AudioManager::class.java)!!
    private val refresh: () -> Unit = { rebuildNotifications() }

    init {
        orientation = VERTICAL
        background = Ui.panel(ctx, 24, Ui.PANEL, 0x4D7C9CFF)
        elevation = context.dpf(30)
        setPadding(context.dp(20), context.dp(20), context.dp(20), context.dp(20))

        // header
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(ctx).apply { setImageDrawable(ring) }, LayoutParams(context.dp(52), context.dp(52)))
            addView(LinearLayout(ctx).apply {
                orientation = VERTICAL
                setPadding(context.dp(14), 0, 0, 0)
                addView(Ui.text(ctx, Desk.deviceName(ctx), 16f, 700))
                addView(batteryLine.apply { setPadding(0, context.dp(4), 0, 0) })
            })
        })

        // quick tiles
        val tiles = LinearLayout(ctx).apply { orientation = HORIZONTAL }
        val online = isOnline()
        tiles.addView(tile("Wi-Fi", if (online) "Connected" else "Not connected", "ic_wifi", active = online) {
            WindowLauncher.launch(context, displayId, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY), false)
        }, LayoutParams(0, context.dp(64), 1f))
        tiles.addView(tile("Bluetooth", "Devices", "ic_bluetooth", active = false) {
            WindowLauncher.launch(context, displayId, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), Desk.repo.freeformWindows)
        }, LayoutParams(0, context.dp(64), 1f).apply { marginStart = context.dp(8) })
        tiles.addView(tile("Settings", "Phone", "ic_settings", active = false) {
            WindowLauncher.launch(context, displayId, Intent(Settings.ACTION_SETTINGS), Desk.repo.freeformWindows)
        }, LayoutParams(0, context.dp(64), 1f).apply { marginStart = context.dp(8) })
        addView(tiles, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(16) })

        // volume
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_volume", Ui.MUTED)) }, LayoutParams(context.dp(18), context.dp(18)))
            addView(SeekBar(ctx).apply {
                max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                progress = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                progressTintList = Ui.tintList(Ui.ACCENT)
                progressBackgroundTintList = Ui.tintList(0x33FFFFFF)
                thumbTintList = Ui.tintList(Ui.INK)
                contentDescription = "Volume"
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0) }
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(14) })

        // notifications
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.text(ctx, "Notifications", 13f, 600, Ui.MUTED), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(clearAll.apply {
                setPadding(context.dp(8), context.dp(6), context.dp(8), context.dp(6))
                background = Ui.hoverBackground(context, 8)
                isClickable = true
                setOnClickListener { Desk.notifListener?.dismissAll() }
            })
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(12) })
        addView(list, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(4) })
    }

    private fun tile(title: String, sub: String, iconName: String, active: Boolean, onClick: () -> Unit) = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(14), 0, context.dp(10), 0)
        background = Ui.hoverBackground(context, 16, if (active) Ui.ACCENT else Ui.FILL)
        val ink = if (active) Ui.ON_ACCENT else Ui.INK
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply { setImageDrawable(context.icon(iconName, ink)) }, LayoutParams(context.dp(15), context.dp(15)))
            addView(Ui.text(context, title, 13f, 700, ink).apply { setPadding(context.dp(7), 0, 0, 0) })
        })
        addView(Ui.text(context, sub, 11.5f, 500, if (active) ink else Ui.MUTED).apply { setPadding(0, context.dp(4), 0, 0) })
        isClickable = true
        setOnClickListener { onClose(); onClick() }
    }

    private fun isOnline(): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)!!
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)

    private fun rebuildNotifications() {
        list.removeAllViews()
        clearAll.visibility = if (Desk.notifications.isNotEmpty()) VISIBLE else GONE
        if (!Desk.notifAccess) {
            list.addView(message("Turn on notification access to see your phone's notifications here.", "Turn on") {
                WindowLauncher.launch(context, displayId, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), Desk.repo.freeformWindows)
            })
            return
        }
        if (Desk.notifications.isEmpty()) {
            list.addView(message("No new notifications.", null, null))
            return
        }
        for (n in Desk.notifications.take(4)) list.addView(row(n),
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(8) })
    }

    private fun row(n: Notif) = LinearLayout(context).apply {
        orientation = HORIZONTAL
        setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
        background = Ui.hoverBackground(context, 14, 0x0FFFFFFF)
        addView(ImageView(context).apply { setImageDrawable(n.icon) }, LayoutParams(context.dp(32), context.dp(32)))
        addView(LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(context.dp(12), 0, context.dp(8), 0)
            addView(Ui.text(context, n.title, 13f, 600))
            if (n.text.isNotBlank()) addView(Ui.text(context, n.text, 12.5f, 500, 0xFFC3CBDA.toInt()).apply {
                maxLines = 2
                setPadding(0, context.dp(3), 0, 0)
                setLineSpacing(0f, 1.2f)
            })
        }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(Ui.text(context, DateUtils.getRelativeTimeSpanString(n.postTime, System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(), 11.5f, 500, Ui.FAINT))
        isClickable = true
        setOnClickListener {
            onClose()
            val opts = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
            runCatching { n.intent?.send(context, 0, null, null, null, null, opts.toBundle()) }
            Desk.notifListener?.dismiss(n.key)
        }
    }

    private fun message(text: String, action: String?, onAction: (() -> Unit)?) = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(context.dp(12), context.dp(12), context.dp(12), context.dp(12))
        background = Ui.rounded(0x0FFFFFFF, context.dpf(14))
        addView(Ui.text(context, text, 12.5f, 500, 0xFFC3CBDA.toInt()).apply { maxLines = 3; setLineSpacing(0f, 1.2f) })
        if (action != null && onAction != null) addView(Ui.text(context, action, 12.5f, 700, Ui.ON_ACCENT).apply {
            background = Ui.rounded(Ui.ACCENT, context.dpf(9))
            setPadding(context.dp(14), context.dp(7), context.dp(14), context.dp(7))
            isClickable = true
            setOnClickListener { onClose(); onAction() }
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = context.dp(10) })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Desk.observe(refresh)
        rebuildNotifications()
        context.applicationContext.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onDetachedFromWindow() {
        Desk.unobserve(refresh)
        runCatching { context.applicationContext.unregisterReceiver(batteryReceiver) }
        super.onDetachedFromWindow()
    }

    fun animateIn() {
        alpha = 0f
        translationY = context.dpf(20)
        scaleX = 0.97f; scaleY = 0.97f
        pivotX = width.toFloat().takeIf { it > 0 } ?: context.dpf(400)
        pivotY = height.toFloat().takeIf { it > 0 } ?: context.dpf(460)
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(Ui.MEDIUM).setInterpolator(Ui.EMPHASIZED_DECEL).withLayer().start()
    }

    fun animateOut(end: () -> Unit) {
        animate().alpha(0f).translationY(context.dpf(12)).setDuration(Ui.FAST)
            .setInterpolator(Ui.EMPHASIZED_ACCEL).withLayer().withEndAction(end).start()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP && (e.keyCode == KeyEvent.KEYCODE_ESCAPE || e.keyCode == KeyEvent.KEYCODE_BACK)) {
            onClose(); return true
        }
        return super.dispatchKeyEvent(e)
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            if (level < 0) return
            ring.percent = level * 100 / scale
            ring.charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val source = when (plugged) {
                BatteryManager.BATTERY_PLUGGED_USB -> "over USB"
                BatteryManager.BATTERY_PLUGGED_AC -> "from the wall"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wirelessly"
                else -> ""
            }
            val left = c.getSystemService(BatteryManager::class.java)?.computeChargeTimeRemaining() ?: -1
            batteryLine.text = when {
                status == BatteryManager.BATTERY_STATUS_FULL -> "Fully charged"
                ring.charging && left > 0 -> "Charging $source, full in ${left / 60000} min".replace("  ", " ")
                ring.charging -> "Charging $source".trim()
                else -> "On battery"
            }
        }
    }

}
