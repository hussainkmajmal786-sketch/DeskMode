package com.ajmalhussain.deskmode

import android.app.Activity
import android.app.ActivityOptions
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import com.ajmalhussain.deskmode.Ui.dp
import java.util.concurrent.Executors

/**
 * The desktop: wallpaper + desktop icons + taskbar + start menu.
 * scrcpy starts this on the virtual display that is shown on the laptop.
 */
class DesktopActivity : Activity() {

    private lateinit var repo: AppRepository
    private lateinit var windows: WindowLauncher
    private val io = Executors.newSingleThreadExecutor()

    private var apps: List<AppEntry> = emptyList()
    private var appsByKey: Map<String, AppEntry> = emptyMap()

    private lateinit var root: FrameLayout
    private lateinit var anchor: View
    private lateinit var desktopAdapter: AppGridAdapter
    private lateinit var menuAdapter: AppGridAdapter
    private lateinit var taskbar: LinearLayout
    private lateinit var pinnedBar: LinearLayout
    private lateinit var batteryText: TextView
    private lateinit var startMenu: LinearLayout
    private lateinit var search: EditText
    private lateinit var windowModeButton: TextView

    private var lastX = 0f
    private var lastY = 0f
    private val startOpen get() = startMenu.visibility == View.VISIBLE
    private val taskbarHeight get() = dp(52)

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (relaunchFullscreenIfWindowed()) return

        repo = AppRepository(this)
        windows = WindowLauncher(this) { taskbarHeight }

        buildUi()
        setContentView(root)
        hideSystemBars()

        registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        reloadApps()
        warnIfFreeformOff()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeStart()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        if (::repo.isInitialized) {
            unregisterReceiver(packageReceiver)
            unregisterReceiver(batteryReceiver)
        }
        io.shutdownNow()
        super.onDestroy()
    }

    /** The desktop must never close: Back only closes the start menu. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (startOpen) closeStart()
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi() {
        root = FrameLayout(this).apply {
            background = Ui.wallpaper(repo.wallpaperIndex)
            setOnClickListener { closeStart() }
            setOnContextClickListener { showDesktopMenu(); true }
            setOnLongClickListener { showDesktopMenu(); true }
        }

        // Invisible 1px view moved to the mouse position so menus open where you click.
        anchor = View(this)
        root.addView(anchor, FrameLayout.LayoutParams(1, 1))

        // Desktop icons
        desktopAdapter = AppGridAdapter(iconDp = 46, shadow = true)
        val desktopGrid = GridView(this).apply {
            adapter = desktopAdapter
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(96)
            verticalSpacing = dp(8)
            stretchMode = GridView.NO_STRETCH
            setPadding(dp(16), dp(16), dp(16), dp(16))
            clipToPadding = false
            selector = Ui.rounded(Color.TRANSPARENT, 0f)
            setOnContextClickListener { showDesktopMenu(); true }
            setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_DOWN) closeStart(); false }
        }
        root.addView(desktopGrid, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ).apply { bottomMargin = taskbarHeight })

        buildStartMenu()
        root.addView(startMenu, FrameLayout.LayoutParams(dp(620), dp(560)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            leftMargin = dp(8)
            bottomMargin = taskbarHeight + dp(8)
        })
        // Keep the start menu inside small screens (e.g. if opened on the phone itself)
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val lp = startMenu.layoutParams
            val w = minOf(dp(620), (r - l) - dp(16))
            val h = minOf(dp(560), (b - t) - taskbarHeight - dp(16))
            if (lp.width != w || lp.height != h) {
                lp.width = w; lp.height = h
                startMenu.post { startMenu.layoutParams = lp }
            }
        }

        buildTaskbar()
        root.addView(taskbar, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, taskbarHeight, Gravity.BOTTOM))
    }

    private fun buildTaskbar() {
        taskbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xE60B1220.toInt())
            setPadding(dp(6), 0, dp(10), 0)
            elevation = dp(8).toFloat()
            isClickable = true // don't let clicks fall through to the desktop
        }

        val startButton = ImageView(this).apply {
            setImageDrawable(packageManager.getApplicationIcon(applicationInfo))
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = Ui.hoverBackground(this@DesktopActivity)
            tooltipText = "Start (Win key)"
            setOnClickListener { toggleStart() }
        }
        taskbar.addView(startButton, LinearLayout.LayoutParams(dp(44), dp(44)))

        taskbar.addView(View(this).apply { setBackgroundColor(0x33FFFFFF) },
            LinearLayout.LayoutParams(dp(1), dp(28)).apply { setMargins(dp(6), 0, dp(6), 0) })

        pinnedBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        taskbar.addView(pinnedBar, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        batteryText = Ui.label(this, "", 13f).apply { setPadding(dp(10), 0, dp(14), 0) }
        taskbar.addView(batteryText)

        val clock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = Ui.hoverBackground(this@DesktopActivity)
            setOnClickListener {
                launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), true)
            }
            addView(TextClock(context).apply {
                format12Hour = "h:mm a"; format24Hour = "HH:mm"
                setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.END
            })
            addView(TextClock(context).apply {
                format12Hour = "EEE, d MMM"; format24Hour = "EEE, d MMM"
                setTextColor(0xFFCBD5E1.toInt()); textSize = 11f; gravity = Gravity.END
            })
        }
        taskbar.addView(clock)
    }

    private fun buildStartMenu() {
        startMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(0xF2111827.toInt(), dp(16).toFloat(), 0x33FFFFFF, dp(1))
            elevation = dp(24).toFloat()
            setPadding(dp(18), dp(18), dp(18), dp(12))
            visibility = View.GONE
            isClickable = true
        }

        search = EditText(this).apply {
            hint = "Type to search apps"
            setHintTextColor(0xFF94A3B8.toInt())
            setTextColor(Color.WHITE)
            textSize = 15f
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_GO
            background = Ui.rounded(0x22FFFFFF, dp(10).toFloat())
            setPadding(dp(14), dp(10), dp(14), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) = filterMenu(s?.toString().orEmpty())
            })
            setOnEditorActionListener { _, _, _ -> openFirstResult(); true }
            setOnKeyListener { _, code, e ->
                if (code == KeyEvent.KEYCODE_ENTER && e.action == KeyEvent.ACTION_UP) { openFirstResult(); true } else false
            }
        }
        startMenu.addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        startMenu.addView(Ui.label(this, "All apps", 12f, 0xFF94A3B8.toInt()).apply {
            gravity = Gravity.START; setPadding(dp(4), dp(14), 0, dp(6))
        })

        menuAdapter = AppGridAdapter(iconDp = 40, shadow = false)
        startMenu.addView(GridView(this).apply {
            adapter = menuAdapter
            numColumns = GridView.AUTO_FIT
            columnWidth = dp(104)
            verticalSpacing = dp(4)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = Ui.rounded(Color.TRANSPARENT, 0f)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        footer.addView(footerButton("⚙  Settings") { launch(Intent(Settings.ACTION_SETTINGS), true) })
        windowModeButton = footerButton("") {
            repo.freeformWindows = !repo.freeformWindows
            updateWindowModeButton()
        }
        updateWindowModeButton()
        footer.addView(windowModeButton)
        footer.addView(footerButton("🖼  Wallpaper") { nextWallpaper() })
        footer.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        footer.addView(Ui.label(this, "DeskMode", 11f, 0xFF64748B.toInt()))
        startMenu.addView(footer)
    }

    private fun footerButton(text: String, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(Color.WHITE)
        setPadding(dp(12), dp(8), dp(12), dp(8))
        background = Ui.hoverBackground(this@DesktopActivity)
        setOnClickListener { onClick() }
    }

    private fun updateWindowModeButton() {
        windowModeButton.text = if (repo.freeformWindows) "▣  Windows: ON" else "▢  Windows: OFF"
    }

    private fun rebuildTaskbarPins() {
        pinnedBar.removeAllViews()
        for (key in repo.taskbarPins()) {
            val app = appsByKey[key] ?: continue
            pinnedBar.addView(ImageView(this).apply {
                setImageDrawable(app.icon)
                setPadding(dp(7), dp(7), dp(7), dp(7))
                background = Ui.hoverBackground(this@DesktopActivity)
                tooltipText = app.label
                setOnClickListener { closeStart(); openApp(app) }
                setOnContextClickListener { showAppMenu(app); true }
                setOnLongClickListener { showAppMenu(app); true }
            }, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(2) })
        }
    }

    // ------------------------------------------------------------------ data

    private fun reloadApps() {
        io.execute {
            val loaded = repo.loadApps()
            repo.seedDefaultsIfNeeded(loaded)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                appsByKey = loaded.associateBy { it.key }
                refreshAll()
            }
        }
    }

    private fun refreshAll() {
        desktopAdapter.items = repo.desktopPins().mapNotNull { appsByKey[it] }
        filterMenu(search.text.toString())
        rebuildTaskbarPins()
    }

    private fun filterMenu(query: String) {
        val q = query.trim().lowercase()
        menuAdapter.items = if (q.isEmpty()) apps else apps
            .filter { it.label.lowercase().contains(q) || it.packageName.contains(q) }
            .sortedBy { if (it.label.lowercase().startsWith(q)) 0 else 1 }
    }

    // ------------------------------------------------------------------ actions

    private fun openApp(app: AppEntry, forceFullscreen: Boolean = false) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app.component)
        launch(intent, !forceFullscreen)
    }

    private fun launch(intent: Intent, allowWindow: Boolean) {
        windows.launch(intent, allowWindow && repo.freeformWindows)
    }

    private fun openFirstResult() {
        menuAdapter.items.firstOrNull()?.let { closeStart(); openApp(it) }
    }

    private fun toggleStart() = if (startOpen) closeStart() else openStart()

    private fun openStart() {
        Ui.show(startMenu)
        search.requestFocus()
    }

    private fun closeStart() {
        if (!::startMenu.isInitialized || !startOpen) return
        Ui.hide(startMenu)
        search.setText("")
        root.requestFocus()
    }

    private fun nextWallpaper() {
        repo.wallpaperIndex = (repo.wallpaperIndex + 1) % Ui.WALLPAPERS.size
        root.background = Ui.wallpaper(repo.wallpaperIndex)
    }

    private fun showDesktopMenu() {
        closeStart()
        popup(listOf(
            "Change wallpaper" to { nextWallpaper() },
            "Display settings" to { launch(Intent(Settings.ACTION_DISPLAY_SETTINGS), true) },
            "Refresh apps" to { reloadApps() },
        ))
    }

    private fun showAppMenu(app: AppEntry) {
        val onTaskbar = app.key in repo.taskbarPins()
        val onDesktop = app.key in repo.desktopPins()
        popup(listOf(
            "Open" to { closeStart(); openApp(app) },
            "Open full screen" to { closeStart(); openApp(app, forceFullscreen = true) },
            (if (onTaskbar) "Unpin from taskbar" else "Pin to taskbar") to {
                repo.toggleTaskbarPin(app.key); rebuildTaskbarPins()
            },
            (if (onDesktop) "Remove from desktop" else "Add to desktop") to {
                repo.toggleDesktopPin(app.key); refreshAll()
            },
            "App info" to {
                launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.packageName}")), true)
            },
            "Uninstall" to {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ActivityOptions.makeBasic().setLaunchDisplayId(WindowLauncher.currentDisplayId(this)).toBundle())
            },
        ))
    }

    private fun popup(items: List<Pair<String, () -> Unit>>) {
        anchor.x = lastX
        anchor.y = lastY
        val menu = PopupMenu(this, anchor)
        items.forEachIndexed { i, (title, _) -> menu.menu.add(0, i, i, title) }
        menu.setOnMenuItemClickListener { items[it.itemId].second(); true }
        menu.show()
    }

    // ------------------------------------------------------------------ input

    /** Remember the pointer so context menus open at the cursor. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lastX = ev.x; lastY = ev.y
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        lastX = ev.x; lastY = ev.y
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        when (e.keyCode) {
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> {
                if (e.action == KeyEvent.ACTION_UP) toggleStart()
                return true
            }
            KeyEvent.KEYCODE_ESCAPE -> if (startOpen) {
                if (e.action == KeyEvent.ACTION_UP) closeStart()
                return true
            }
        }
        // Start typing anywhere on the desktop = search apps (like Windows)
        if (!startOpen && e.action == KeyEvent.ACTION_DOWN && e.isPrintingKey &&
            !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed) {
            openStart()
        }
        return super.dispatchKeyEvent(e)
    }

    // ------------------------------------------------------------------ system

    /**
     * Some phones open every app as a window on the virtual display, including
     * this desktop. If that happens, reopen ourselves full screen once.
     */
    private fun relaunchFullscreenIfWindowed(): Boolean {
        if (!isInMultiWindowMode || intent.getBooleanExtra(EXTRA_RELAUNCHED, false)) return false
        val opts = ActivityOptions.makeBasic().setLaunchDisplayId(WindowLauncher.currentDisplayId(this))
        if (!WindowLauncher.setWindowingMode(opts, WindowLauncher.WINDOWING_MODE_FULLSCREEN)) return false
        val again = Intent(this, DesktopActivity::class.java)
            .putExtra(EXTRA_RELAUNCHED, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        finishAndRemoveTask()
        applicationContext.startActivity(again, opts.toBundle())
        return true
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
    }

    private fun warnIfFreeformOff() {
        val on = Settings.Global.getInt(contentResolver, "enable_freeform_support", 0) == 1 ||
            Settings.Global.getInt(contentResolver, "force_resizable_activities", 0) == 1
        if (!on && repo.freeformWindows) {
            Toast.makeText(this, "Resizable windows are off on this phone. Run the laptop script once to turn them on.",
                Toast.LENGTH_LONG).show()
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = reloadApps()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            if (level >= 0) batteryText.text = "${if (charging) "⚡" else "🔋"} ${level * 100 / scale}%"
        }
    }

    // ------------------------------------------------------------------ adapter

    /** Grid of app tiles; click opens, right-click / long-press shows the menu. */
    private inner class AppGridAdapter(private val iconDp: Int, private val shadow: Boolean) : BaseAdapter() {
        var items: List<AppEntry> = emptyList()
            set(v) { field = v; notifyDataSetChanged() }

        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val app = items[position]
            val tile = (convertView as? LinearLayout)?.also {
                (it.getChildAt(0) as ImageView).setImageDrawable(app.icon)
                (it.getChildAt(1) as TextView).text = app.label
            } ?: Ui.iconTile(this@DesktopActivity, app.icon, app.label, iconDp, shadow)
            tile.tooltipText = app.label
            tile.setOnClickListener { closeStart(); openApp(app) }
            tile.setOnContextClickListener { showAppMenu(app); true }
            tile.setOnLongClickListener { showAppMenu(app); true }
            return tile
        }
    }

    companion object {
        private const val EXTRA_RELAUNCHED = "relaunched_fullscreen"
    }
}
