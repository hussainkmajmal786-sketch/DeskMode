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

/** Start menu: search, pinned row, all apps, and a footer with the phone and quick toggles. */
@SuppressLint("ViewConstructor")
class StartMenuView(
    ctx: Context,
    private val displayId: Int,
    private val onClose: () -> Unit,
    private val onAppMenu: (AppEntry, View) -> Unit,
) : LinearLayout(ctx) {

    private val search = EditText(ctx)
    private val searchBox = LinearLayout(ctx)
    private val pinnedTitle = Ui.text(ctx, "Pinned", 13f, 600, Ui.MUTED)
    private val allTitle = Ui.text(ctx, "All apps", 13f, 600, Ui.MUTED)
    private val pinnedRow = LinearLayout(ctx).apply { orientation = HORIZONTAL }
    private val adapter = AppGridAdapter(ctx, iconDp = 42, onWallpaper = false,
        onOpen = { app, v -> onClose(); Desk.open(context, displayId, app, source = v) },
        onMenu = { app, v -> onAppMenu(app, v) })
    private val grid = GridView(ctx)
    private lateinit var windowChip: TextView
    private val refresh: () -> Unit = { rebuildPinned(); filter(search.text.toString()) }

    init {
        orientation = VERTICAL
        background = Ui.panel(ctx, 24, Ui.PANEL, 0x1AFFFFFF)
        elevation = context.dpf(30)
        setPadding(context.dp(22), context.dp(22), context.dp(22), context.dp(14))

        // search
        searchBox.apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(16), 0, context.dp(12), 0)
            addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_search", Ui.MUTED)) },
                LayoutParams(context.dp(18), context.dp(18)))
            addView(search.apply {
                hint = "Search apps"
                setHintTextColor(Ui.FAINT)
                setTextColor(Ui.INK)
                typeface = Ui.font(ctx, 500)
                textSize = 15f
                isSingleLine = true
                background = null
                imeOptions = EditorInfo.IME_ACTION_GO
                setPadding(context.dp(12), 0, 0, 0)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) = filter(s?.toString().orEmpty())
                })
                setOnEditorActionListener { _, _, _ -> openFirst(); true }
                setOnFocusChangeListener { _, has -> styleSearch(has) }
            }, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            addView(Ui.text(ctx, "Win", 11.5f, 600, Ui.FAINT).apply {
                background = Ui.rounded(0, context.dpf(6), 0x29FFFFFF, context.dp(1))
                setPadding(context.dp(7), context.dp(3), context.dp(7), context.dp(3))
            })
        }
        styleSearch(false)
        addView(searchBox, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(48)))

        // pinned
        addView(pinnedTitle, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = context.dp(18); bottomMargin = context.dp(6) })
        addView(pinnedRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // all apps
        addView(allTitle, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = context.dp(18); bottomMargin = context.dp(6) })
        grid.apply {
            adapter = this@StartMenuView.adapter
            numColumns = 6
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            horizontalSpacing = context.dp(4)
            verticalSpacing = context.dp(2)
            selector = Ui.rounded(Color.TRANSPARENT, 0f)
            isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(context.dp(28))
            layoutAnimation = GridLayoutAnimationController(AnimationSet(true).apply {
                addAnimation(AlphaAnimation(0f, 1f))
                addAnimation(TranslateAnimation(0f, 0f, context.dpf(12), 0f))
                duration = 220
                interpolator = Ui.EMPHASIZED_DECEL
            }, 0.06f, 0.10f)
        }
        addView(grid, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // footer
        addView(View(ctx).apply { setBackgroundColor(Ui.STROKE) },
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, context.dp(1)).apply { topMargin = context.dp(6) })
        addView(LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(12), 0, 0)
            addView(FrameLayout(ctx).apply {
                background = Ui.rounded(Ui.ACCENT, context.dpf(17))
                addView(ImageView(ctx).apply { setImageDrawable(context.icon("ic_phone", Ui.ON_ACCENT)) },
                    FrameLayout.LayoutParams(context.dp(16), context.dp(16), Gravity.CENTER))
            }, LayoutParams(context.dp(34), context.dp(34)))
            addView(Ui.text(ctx, Desk.deviceName(ctx), 13.5f, 600).apply { setPadding(context.dp(10), 0, 0, 0) },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            windowChip = Ui.text(ctx, "", 12.5f, 600, Ui.ACCENT_INK).apply {
                gravity = Gravity.CENTER_VERTICAL
                compoundDrawablePadding = context.dp(8)
                setPadding(context.dp(12), 0, context.dp(14), 0)
                isClickable = true
                setOnClickListener { Desk.repo.freeformWindows = !Desk.repo.freeformWindows; updateWindowChip() }
            }
            updateWindowChip()
            addView(windowChip, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, context.dp(36)))
            addView(iconButton("ic_wallpaper", "Change wallpaper") {
                Desk.repo.wallpaperIndex = Desk.repo.wallpaperIndex + 1
                Desk.changed()
            })
            addView(iconButton("ic_settings", "Phone settings") {
                onClose()
                WindowLauncher.launch(context, displayId, Intent(Settings.ACTION_SETTINGS), Desk.repo.freeformWindows)
            })
        })
    }

    private fun styleSearch(focused: Boolean) {
        searchBox.background = Ui.rounded(Ui.FILL, context.dpf(15), if (focused) Ui.ACCENT else 0x1AFFFFFF, context.dp(if (focused) 2 else 1))
    }

    private fun iconButton(iconName: String, tip: String, onClick: () -> Unit) = FrameLayout(context).apply {
        background = Ui.hoverBackground(context, 11)
        tooltipText = tip
        contentDescription = tip
        layoutParams = LayoutParams(context.dp(36), context.dp(36)).apply { marginStart = context.dp(4) }
        addView(ImageView(context).apply { setImageDrawable(context.icon(iconName)) },
            FrameLayout.LayoutParams(context.dp(18), context.dp(18), Gravity.CENTER))
        setOnClickListener { onClick() }
        springy(1.08f)
    }

    private fun updateWindowChip() {
        val on = Desk.repo.freeformWindows
        windowChip.text = if (on) "Windows" else "Full screen"
        windowChip.tooltipText = if (on) "Apps open in windows. Click for full screen." else "Apps open full screen. Click for windows."
        windowChip.background = Ui.rounded(if (on) Ui.ACCENT_SOFT else Ui.FILL, context.dpf(11))
        val ic = context.icon("ic_window", Ui.ACCENT_INK)?.apply { setBounds(0, 0, context.dp(16), context.dp(16)) }
        windowChip.setCompoundDrawables(ic, null, null, null)
    }

    private fun rebuildPinned() {
        pinnedRow.removeAllViews()
        val pins = Desk.repo.taskbarPins().mapNotNull { Desk.byKey[it] }.take(6)
        pinnedTitle.visibility = if (pins.isEmpty()) GONE else VISIBLE
        pinnedRow.visibility = pinnedTitle.visibility
        for (app in pins) {
            val tile = Ui.iconTile(context, app.icon, app.label, 46, onWallpaper = false).apply {
                tooltipText = app.label
                setOnClickListener { onClose(); Desk.open(context, displayId, app, source = this) }
                setOnContextClickListener { onAppMenu(app, this); true }
                setOnLongClickListener { onAppMenu(app, this); true }
                springy(1.05f)
            }
            pinnedRow.addView(tile, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = context.dp(4) })
        }
        repeat(6 - pins.size) { pinnedRow.addView(View(context), LayoutParams(0, 1, 1f)) }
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
        translationY = context.dpf(24)
        scaleX = 0.97f; scaleY = 0.97f
        pivotX = 0f; pivotY = height.takeIf { it > 0 }?.toFloat() ?: context.dpf(640)
        animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
            .setDuration(Ui.MEDIUM).setInterpolator(Ui.EMPHASIZED_DECEL).withLayer().start()
        grid.scheduleLayoutAnimation()
        search.requestFocus()
    }

    fun animateOut(end: () -> Unit) {
        animate().alpha(0f).translationY(context.dpf(14)).scaleX(0.985f).scaleY(0.985f)
            .setDuration(Ui.FAST).setInterpolator(Ui.EMPHASIZED_ACCEL).withLayer()
            .withEndAction(end).start()
    }

    private fun filter(query: String) {
        val q = query.trim().lowercase()
        val searching = q.isNotEmpty()
        pinnedTitle.visibility = if (searching || Desk.repo.taskbarPins().isEmpty()) GONE else VISIBLE
        pinnedRow.visibility = pinnedTitle.visibility
        allTitle.text = if (searching) "Results" else "All apps"
        adapter.items = if (!searching) Desk.apps else Desk.apps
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
    private val onWallpaper: Boolean,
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
        } ?: Ui.iconTile(ctx, app.icon, app.label, iconDp, onWallpaper).also { it.springy(1.05f) }
        tile.tooltipText = app.label
        tile.setOnClickListener { onOpen(app, it) }
        tile.setOnContextClickListener { onMenu(app, it); true }
        tile.setOnLongClickListener { onMenu(app, it); true }
        return tile
    }
}
