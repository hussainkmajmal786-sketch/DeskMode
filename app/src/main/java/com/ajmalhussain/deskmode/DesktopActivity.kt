package com.ajmalhussain.deskmode

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.TransitionDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.AnimationSet
import android.view.animation.GridLayoutAnimationController
import android.view.animation.ScaleAnimation
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf

/**
 * The desktop surface on the laptop screen: wallpaper and desktop icons.
 * The taskbar and start menu live in DeskService so they stay above app windows.
 */
class DesktopActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var grid: GridView
    private lateinit var adapter: AppGridAdapter
    private var notice: View? = null
    private var wallpaperIndex = -1
    private var wallpaper: Drawable? = null
    private var lastX = 0f
    private var lastY = 0f
    private var firstLoad = true
    private val refresh: () -> Unit = { onDeskChanged() }

    private val deskDisplay get() = @Suppress("DEPRECATION") windowManager.defaultDisplay.displayId
    private val onLaptop get() = deskDisplay != Display.DEFAULT_DISPLAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Desk.init(this)
        window.setBackgroundDrawable(null)     // the root draws the wallpaper; avoid double drawing
        buildUi()
        setContentView(root)
        hideSystemBars()
        Desk.observe(refresh)
    }

    override fun onResume() {
        super.onResume()
        updateNotice()
        if (onLaptop && Settings.canDrawOverlays(this)) DeskService.start(this, deskDisplay)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onDestroy() {
        Desk.unobserve(refresh)
        super.onDestroy()
    }

    /** The desktop never closes on Back. */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    // ------------------------------------------------------------------ UI

    private fun buildUi() {
        root = FrameLayout(this).apply {
            setOnContextClickListener { showDesktopMenu(); true }
            setOnLongClickListener { showDesktopMenu(); true }
        }
        applyWallpaper(Desk.repo.wallpaperIndex, animate = false)

        adapter = AppGridAdapter(this, iconDp = 52, onWallpaper = true,
            onOpen = { app, v -> Desk.open(this, deskDisplay, app, source = v) },
            onMenu = { app, _ -> GlassMenu.showInActivity(root, lastX.toInt(), lastY.toInt(), GlassMenu.appItems(this, deskDisplay, app), header = app) })

        grid = GridView(this).apply {
            adapter = this@DesktopActivity.adapter
            numColumns = 1
            verticalSpacing = dp(6)
            setPadding(dp(24), dp(24), dp(24), dp(24))
            clipToPadding = false
            selector = Ui.rounded(Color.TRANSPARENT, 0f)
            isVerticalScrollBarEnabled = false
            setOnContextClickListener { showDesktopMenu(); true }
            layoutAnimation = GridLayoutAnimationController(AnimationSet(true).apply {
                addAnimation(AlphaAnimation(0f, 1f))
                addAnimation(ScaleAnimation(0.85f, 1f, 0.85f, 1f,
                    ScaleAnimation.RELATIVE_TO_SELF, 0.5f, ScaleAnimation.RELATIVE_TO_SELF, 0.5f))
                duration = Ui.SLOW
                interpolator = Ui.EMPHASIZED_DECEL
            }, 0.1f, 0.15f)
        }
        // desktop icons stand in one column down the left edge
        root.addView(grid, FrameLayout.LayoutParams(dp(140), ViewGroup.LayoutParams.MATCH_PARENT)
            .apply { bottomMargin = dp(WindowLauncher.TASKBAR_DP) })
    }

    private fun onDeskChanged() {
        adapter.items = Desk.repo.desktopPins().mapNotNull { Desk.byKey[it] }
        if (firstLoad && adapter.items.isNotEmpty()) { firstLoad = false; grid.scheduleLayoutAnimation() }
        if (Desk.repo.wallpaperIndex != wallpaperIndex) applyWallpaper(Desk.repo.wallpaperIndex, animate = true)
    }

    /** Wallpapers crossfade instead of snapping. */
    private fun applyWallpaper(index: Int, animate: Boolean) {
        val next = Ui.wallpaper(index)
        val prev = wallpaper
        wallpaperIndex = index
        wallpaper = next
        if (animate && prev != null) {
            val t = TransitionDrawable(arrayOf(prev, next)).apply { isCrossFadeEnabled = true }
            root.background = t
            t.startTransition(Ui.SLOW.toInt() + 120)
        } else root.background = next
    }

    private fun showDesktopMenu() {
        val next = Ui.WALLPAPERS[Math.floorMod(Desk.repo.wallpaperIndex + 1, Ui.WALLPAPERS.size)].name
        GlassMenu.showInActivity(root, lastX.toInt(), lastY.toInt(), listOf(
            MenuItem("Change wallpaper to $next") { Desk.repo.wallpaperIndex = Desk.repo.wallpaperIndex + 1; Desk.changed() },
            MenuItem("Refresh apps") { Desk.reload() },
            MenuItem("Display settings", divider = true) { WindowLauncher.launch(this, deskDisplay, Intent(Settings.ACTION_DISPLAY_SETTINGS), Desk.repo.freeformWindows) },
        ))
    }

    /** A glass card shown when DeskMode can't draw its taskbar, or when opened on the phone itself. */
    private fun updateNotice() {
        notice?.let { root.removeView(it) }
        notice = null
        val message = when {
            !onLaptop -> "DeskMode runs on your laptop screen.\nPlug your phone into the laptop and run DeskMode.bat."
            !Settings.canDrawOverlays(this) -> "Allow DeskMode to show its taskbar over other apps."
            else -> return
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = Ui.panel(this@DesktopActivity, 20)
            elevation = dpf(20)
            setPadding(dp(28), dp(24), dp(28), dp(22))
            addView(Ui.text(this@DesktopActivity, message, 15f, 500).apply { maxLines = 4; gravity = Gravity.CENTER; setLineSpacing(0f, 1.25f) })
            if (onLaptop) addView(Ui.text(this@DesktopActivity, "Allow", 14f, 700, Ui.ON_ACCENT).apply {
                gravity = Gravity.CENTER
                background = Ui.rounded(Ui.ACCENT, dpf(12))
                setPadding(dp(28), dp(10), dp(28), dp(10))
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(16) })
        }
        root.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        card.alpha = 0f; card.translationY = dpf(16)
        card.animate().alpha(1f).translationY(0f).setDuration(Ui.SLOW).setInterpolator(Ui.EMPHASIZED_DECEL).start()
        notice = card
    }

    // ------------------------------------------------------------------ input

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lastX = ev.rawX; lastY = ev.rawY
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        lastX = ev.rawX; lastY = ev.rawY
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val isWin = e.keyCode == KeyEvent.KEYCODE_META_LEFT || e.keyCode == KeyEvent.KEYCODE_META_RIGHT
        val typing = e.action == KeyEvent.ACTION_DOWN && e.isPrintingKey && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed
        if ((isWin && e.action == KeyEvent.ACTION_UP) || typing) {
            Desk.toggleStart?.invoke() ?: DeskService.start(this, deskDisplay, toggleStart = true)
            return true
        }
        if (isWin) return true
        return super.dispatchKeyEvent(e)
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
}
