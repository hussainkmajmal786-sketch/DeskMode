package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.AnimationSet
import android.view.animation.GridLayoutAnimationController
import android.view.animation.TranslateAnimation
import android.view.inputmethod.EditorInfo
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ajmalhussain.deskmode.Ui.dp
import com.ajmalhussain.deskmode.Ui.dpf
import com.ajmalhussain.deskmode.Ui.icon
import com.ajmalhussain.deskmode.Ui.springy

/** The apps panel: search, all apps, quick toggles. Opens with a lift + fade, closes with a quick drop. */
@SuppressLint("ViewConstructor")
class StartMenuView(
    ctx: Context,
    private val displayId: Int,
    blurred: Boolean,
    private val onClose: () -> Unit,
    private val onAppMenu: (AppEntry, View) -> Unit,
) : LinearLayout(ctx) {

    private val search = EditText(ctx)
    private val adapter = AppGridAdapter(ctx, iconDp = 44, shadow = false,
        onOpen = { app, v -> onClose(); Desk.open(context, displayId, app, source = v) },
        onMenu = { app, v -> onAppMenu(app, v) })
    private val grid = GridView(ctx)
    private lateinit var windowToggle: View
    private val refresh: () -> Unit = { filter(search.text.toString()) }

    init {
        orientation = VERTICAL
        background = Ui.glass(ctx, 22, blurred)
        elevation = context.dpf(28)
        setPadding(context.dp(20), context.dp(20), context.dp(20), context.dp(14))

        // search field with icon
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(0x1FFFFFFF, context.dpf(14), 0x14FFFFFF, context.dp(1))
            setPadding(context.dp(14), 0, context.dp(14), 0)
            addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_search")); alpha = 0.7f },
                LayoutParams(context.dp(20), context.dp(20)))
            addView(search.apply {
                hint = "Search apps"
                setHintTextColor(Ui.TEXT_DIM)
                setTextColor(Ui.TEXT)
                textSize = 15f
                isSingleLine = true
                background = null
                imeOptions = EditorInfo.IME_ACTION_GO
                setPadding(context.dp(10), context.dp(12), 0, context.dp(12))
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
                })
                setOnEditorActionListener { _, _, _ -> openFirst(); true }
            }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        addView(Ui.label(ctx, "All apps", 12f, Ui.TEXT_DIM).apply {
            gravity = Gravity.START
            setPadding(context.dp(4), context.dp(16), 0, context.dp(8))
        })

        grid.apply {
            adapter = this@StartMenuView.adapter
            numColumns = GridView.AUTO_FIT
            columnWidth = context.dp(104)
            verticalSpacing = context.dp(4)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = Ui.rounded(Color.TRANSPARENT, 0f)
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(context.dp(24))
            layoutAnimation = staggeredEntrance()
        }
        addView(grid, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // footer: name on the left, quick toggles on the right
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(12), 0, 0)
            addView(Ui.label(ctx, "DeskMode", 13f, Ui.TEXT).apply { gravity = Gravity.START },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            windowToggle = footerButton("ic_window", "") {
                Desk.repo.freeformWindows = !Desk.repo.freeformWindows
                updateWindowToggle()
            }
            addView(windowToggle)
            addView(footerButton("ic_wallpaper", "Next wallpaper") {
                Desk.repo.wallpaperIndex = Desk.repo.wallpaperIndex + 1
                Desk.changed()
            })
            addView(footerButton("ic_settings", "Phone settings") {
                onClose()
                WindowLauncher.launch(context, displayId, Intent(Settings.ACTION_SETTINGS), Desk.repo.freeformWindows)
            })
        })
        updateWindowToggle()
    }

    private fun footerButton(iconName: String, tip: String, onClick: () -> Unit) = FrameLayout(context).apply {
        background = Ui.hoverBackground(context)
        tooltipText = tip
        layoutParams = LayoutParams(context.dp(40), context.dp(40)).apply { marginStart = context.dp(4) }
        addView(ImageView(context).apply { setImageDrawable(context.icon(iconName)) },
            FrameLayout.LayoutParams(context.dp(20), context.dp(20), Gravity.CENTER))
        setOnClickListener { onClick() }
        springy(1.1f)
    }

    private fun updateWindowToggle() {
        val on = Desk.repo.freeformWindows
        windowToggle.tooltipText = if (on) "Apps open in windows (click for full screen)" else "Apps open full screen (click for windows)"
        windowToggle.alpha = if (on) 1f else 0.45f
    }

    /** Each tile fades and rises in, one after another. */
    private fun staggeredEntrance(): GridLayoutAnimationController {
        val anim = AnimationSet(true).apply {
            addAnimation(AlphaAnimation(0f, 1f))
            addAnimation(TranslateAnimation(0f, 0f, context.dpf(14), 0f))
            duration = 240
            interpolator = Ui.EMPHASIZED_DECEL
        }
        return GridLayoutAnimationController(anim, 0.08f, 0.12f).apply {
            direction = GridLayoutAnimationController.DIRECTION_TOP_TO_BOTTOM or GridLayoutAnimationController.DIRECTION_LEFT_TO_RIGHT
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Desk.observe(refresh)
    }

    override fun onDetachedFromWindow() {
        Desk.unobserve(refresh)
        super.onDetachedFromWindow()
    }

    fun animateIn() {
        search.setText("")
        filter("")
        alpha = 0f
        translationY = context.dpf(28)
        scaleX = 0.96f; scaleY = 0.96f
        pivotX = 0f; pivotY = context.dpf(560)
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(Ui.MEDIUM).setInterpolator(Ui.EMPHASIZED_DECEL).withLayer().start()
        grid.scheduleLayoutAnimation()
        search.requestFocus()
    }

    fun animateOut(end: () -> Unit) {
        animate().alpha(0f).translationY(context.dpf(16)).scaleX(0.98f).scaleY(0.98f)
            .setDuration(Ui.FAST).setInterpolator(Ui.EMPHASIZED_ACCEL).withLayer()
            .withEndAction(end).start()
    }

    private fun filter(query: String) {
        val q = query.trim().lowercase()
        adapter.items = if (q.isEmpty()) Desk.apps else Desk.apps
            .filter { it.label.lowercase().contains(q) || it.packageName.contains(q) }
            .sortedBy { if (it.label.lowercase().startsWith(q)) 0 else 1 }
    }

    private fun openFirst() {
        adapter.items.firstOrNull()?.let { onClose(); Desk.open(context, displayId, it) }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_UP) when (e.keyCode) {
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_META_RIGHT -> { onClose(); return true }
            KeyEvent.KEYCODE_ENTER -> { openFirst(); return true }
        }
        return super.dispatchKeyEvent(e)
    }
}

/** Grid of app tiles shared by the desktop and start menu. Click opens; right-click / long-press shows the menu. */
class AppGridAdapter(
    private val ctx: Context,
    private val iconDp: Int,
    private val shadow: Boolean,
    private val onOpen: (AppEntry, View) -> Unit,
    private val onMenu: (AppEntry, View) -> Unit,
) : BaseAdapter() {
    var items: List<AppEntry> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = items[position].key.hashCode().toLong()
    override fun hasStableIds() = true

    override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
        val app = items[position]
        val tile = (convertView as? LinearLayout)?.also {
            (it.getChildAt(0) as ImageView).setImageDrawable(app.icon)
            (it.getChildAt(1) as TextView).text = app.label
        } ?: Ui.iconTile(ctx, app.icon, app.label, iconDp, shadow).also { it.springy(1.05f) }
        tile.tooltipText = app.label
        tile.setOnClickListener { onOpen(app, it) }
        tile.setOnContextClickListener { onMenu(app, it); true }
        tile.setOnLongClickListener { onMenu(app, it); true }
        return tile
    }
}
