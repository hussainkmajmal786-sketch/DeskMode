package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Shared look and motion for the whole desktop. Everything is built in code (no XML layouts). */
object Ui {

    // ---- palette (dark glass, DeX-like) ----
    const val ACCENT = 0xFF4CC2FF.toInt()
    const val TEXT = 0xFFF1F5F9.toInt()
    const val TEXT_DIM = 0xFF94A3B8.toInt()
    const val GLASS = 0xCC161B26.toInt()          // used when the phone supports blur
    const val GLASS_SOLID = 0xF2161B26.toInt()    // used when it doesn't
    const val STROKE = 0x1FFFFFFF

    // ---- motion (Material 3 "emphasized" curves) ----
    val EMPHASIZED = PathInterpolator(0.2f, 0f, 0f, 1f)
    val EMPHASIZED_DECEL = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val EMPHASIZED_ACCEL = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)
    const val FAST = 150L
    const val MEDIUM = 260L
    const val SLOW = 380L

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    fun Context.dpf(v: Int): Float = v * resources.displayMetrics.density

    fun Context.icon(name: String): Drawable? {
        val id = resources.getIdentifier(name, "drawable", packageName)
        return if (id != 0) getDrawable(id) else null
    }

    fun rounded(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0) =
        GradientDrawable().apply {
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun glass(ctx: Context, radiusDp: Int, blurred: Boolean) =
        rounded(if (blurred) GLASS else GLASS_SOLID, ctx.dpf(radiusDp), STROKE, ctx.dp(1))

    /** Soft highlight on hover, stronger on press: the "glass button" look. */
    fun hoverBackground(ctx: Context, radiusDp: Int = 10): Drawable {
        val r = ctx.dpf(radiusDp)
        return StateListDrawable().apply {
            setEnterFadeDuration(120)
            setExitFadeDuration(180)
            addState(intArrayOf(android.R.attr.state_pressed), rounded(0x38FFFFFF, r))
            addState(intArrayOf(android.R.attr.state_hovered), rounded(0x24FFFFFF, r))
            addState(intArrayOf(android.R.attr.state_focused), rounded(0x1AFFFFFF, r))
            addState(intArrayOf(), rounded(Color.TRANSPARENT, r))
        }
    }

    /** Grow a little on mouse hover and sink a little when pressed. */
    @SuppressLint("ClickableViewAccessibility")
    fun View.springy(hoverScale: Float = 1.08f) {
        setOnHoverListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_HOVER_ENTER -> v.animate().scaleX(hoverScale).scaleY(hoverScale)
                    .setDuration(FAST).setInterpolator(EMPHASIZED_DECEL).start()
                MotionEvent.ACTION_HOVER_EXIT -> v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(FAST).setInterpolator(EMPHASIZED).start()
            }
            false
        }
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(FAST).setInterpolator(EMPHASIZED_DECEL).start()
            }
            false
        }
    }

    fun label(ctx: Context, text: String, sizeSp: Float = 13f, color: Int = TEXT): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
            includeFontPadding = false
        }

    /** Icon above a label: desktop and start-menu tiles. */
    fun iconTile(ctx: Context, icon: Drawable, text: String, iconDp: Int, shadow: Boolean): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = ctx.dp(8)
            setPadding(pad, pad, pad, pad)
            background = hoverBackground(ctx, 12)
            isFocusable = true
            isClickable = true
            addView(ImageView(ctx).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(ctx.dp(iconDp), ctx.dp(iconDp)))
            addView(label(ctx, text, 12f).apply {
                if (shadow) setShadowLayer(6f, 0f, 1f, 0xE6000000.toInt())
                setPadding(0, ctx.dp(6), 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

    /** Desktop wallpapers: three-stop diagonal gradients. */
    val WALLPAPERS = listOf(
        intArrayOf(0xFF0B1026.toInt(), 0xFF1B2A6B.toInt(), 0xFF5B3FD6.toInt()),   // Midnight
        intArrayOf(0xFF02161A.toInt(), 0xFF0B4F5C.toInt(), 0xFF1FB5C9.toInt()),   // Lagoon
        intArrayOf(0xFF190E0A.toInt(), 0xFF6B2412.toInt(), 0xFFE58A2B.toInt()),   // Ember
        intArrayOf(0xFF0E0F13.toInt(), 0xFF262A33.toInt(), 0xFF4A5160.toInt()),   // Graphite
        intArrayOf(0xFF1A0B2E.toInt(), 0xFF8A1E63.toInt(), 0xFFFF7A8A.toInt()),   // Bloom
    )

    fun wallpaper(index: Int): Drawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, WALLPAPERS[Math.floorMod(index, WALLPAPERS.size)])

    /** Battery glyph drawn in code: outline, cap, and a fill that turns red when low. */
    class BatteryDrawable(private val density: Float) : Drawable() {
        var percent = 100; set(v) { field = v; invalidateSelf() }
        var charging = false; set(v) { field = v; invalidateSelf() }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.4f * density; color = TEXT }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val r = RectF()

        override fun draw(c: Canvas) {
            val b = bounds
            val cap = 2f * density
            r.set(b.left + stroke.strokeWidth, b.top + 3 * density, b.right - cap - stroke.strokeWidth, b.bottom - 3 * density)
            c.drawRoundRect(r, 2.5f * density, 2.5f * density, stroke)
            fill.color = TEXT
            c.drawRect(r.right + 0.5f * density, r.centerY() - 2.5f * density, r.right + cap, r.centerY() + 2.5f * density, fill)
            fill.color = when {
                charging -> 0xFF4ADE80.toInt()
                percent <= 15 -> 0xFFF87171.toInt()
                else -> TEXT
            }
            val inset = 2f * density
            val w = (r.width() - 2 * inset) * percent.coerceIn(0, 100) / 100f
            c.drawRoundRect(r.left + inset, r.top + inset, r.left + inset + w, r.bottom - inset, 1.2f * density, 1.2f * density, fill)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
