package com.ajmalhussain.deskmode

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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

/**
 * "Dusk glass": the DeskMode look. Deep indigo night, frosted panels, one periwinkle accent, Manrope type.
 * Everything is built in code (no XML layouts).
 */
object Ui {

    // ---- palette ----
    const val INK = 0xFFEEF2F8.toInt()          // primary text
    const val MUTED = 0xFFAEB8CC.toInt()        // secondary text
    const val FAINT = 0xFF8C97AD.toInt()        // hints
    const val ACCENT = 0xFF7C9CFF.toInt()       // periwinkle
    const val ACCENT_SOFT = 0x297C9CFF          // 16% accent fill
    const val ACCENT_INK = 0xFFC9D5FF.toInt()   // text/icons on soft accent
    const val ON_ACCENT = 0xFF0D1324.toInt()    // text on solid accent
    const val AMBER = 0xFFF5B455.toInt()        // badges, charging
    const val DANGER = 0xFFFF8A8F.toInt()
    const val BAR = 0xE6161C2C.toInt()          // taskbar glass
    const val PANEL = 0xF0141A2A.toInt()        // menus and panels
    const val ISLAND = 0xD9080C18.toInt()       // phone island pill
    const val STROKE = 0x1AFFFFFF               // hairline on glass
    const val FILL = 0x14FFFFFF                 // 8% white: inputs, tiles
    const val HOVER = 0x1AFFFFFF
    const val PRESS = 0x2EFFFFFF

    // ---- motion (Material 3 "emphasized" curves) ----
    val EMPHASIZED = PathInterpolator(0.2f, 0f, 0f, 1f)
    val EMPHASIZED_DECEL = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val EMPHASIZED_ACCEL = PathInterpolator(0.3f, 0f, 0.8f, 0.15f)
    const val FAST = 150L
    const val MEDIUM = 260L
    const val SLOW = 380L

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    fun Context.dpf(v: Int): Float = v * resources.displayMetrics.density

    fun Context.icon(name: String, tint: Int = INK): Drawable? {
        val id = resources.getIdentifier(name, "drawable", packageName)
        return if (id != 0) getDrawable(id)?.mutate()?.apply { setTint(tint) } else null
    }

    // ---- type: Manrope (variable font, bundled) ----
    private val fonts = HashMap<Int, Typeface>()

    fun font(ctx: Context, weight: Int = 500): Typeface = fonts.getOrPut(weight) {
        runCatching {
            Typeface.Builder(ctx.assets, "fonts/Manrope.ttf").setFontVariationSettings("'wght' $weight").build()
        }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, weight, false)
    }

    fun text(ctx: Context, value: String, sizeSp: Float, weight: Int = 500, color: Int = INK): TextView =
        TextView(ctx).apply {
            text = value
            textSize = sizeSp
            typeface = font(ctx, weight)
            setTextColor(color)
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }

    // ---- surfaces ----
    fun rounded(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0) =
        GradientDrawable().apply {
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    fun panel(ctx: Context, radiusDp: Int, color: Int = PANEL, stroke: Int = STROKE) =
        rounded(color, ctx.dpf(radiusDp), stroke, ctx.dp(1))

    /** Transparent at rest, soft white on hover, brighter on press. */
    fun hoverBackground(ctx: Context, radiusDp: Int = 14, rest: Int = Color.TRANSPARENT): Drawable {
        val r = ctx.dpf(radiusDp)
        return StateListDrawable().apply {
            setEnterFadeDuration(110)
            setExitFadeDuration(170)
            addState(intArrayOf(android.R.attr.state_pressed), rounded(PRESS, r))
            addState(intArrayOf(android.R.attr.state_hovered), rounded(HOVER, r))
            addState(intArrayOf(android.R.attr.state_focused), rounded(HOVER, r))
            addState(intArrayOf(), rounded(rest, r))
        }
    }

    /** Sinks slightly when pressed, grows a touch on hover. Motion answers the user's action only. */
    @SuppressLint("ClickableViewAccessibility")
    fun View.springy(hoverScale: Float = 1.06f) {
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
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f)
                    .setDuration(FAST).setInterpolator(EMPHASIZED_DECEL).start()
            }
            false
        }
    }

    /** App icon above its name: desktop and start-menu tiles. */
    fun iconTile(ctx: Context, icon: Drawable, name: String, iconDp: Int, onWallpaper: Boolean): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ctx.dp(4), ctx.dp(12), ctx.dp(4), ctx.dp(12))
            background = hoverBackground(ctx, 14)
            isFocusable = true
            isClickable = true
            addView(ImageView(ctx).apply { setImageDrawable(icon) }, LinearLayout.LayoutParams(ctx.dp(iconDp), ctx.dp(iconDp)))
            addView(text(ctx, name, 12.5f, 500, if (onWallpaper) INK else 0xFFD5DCE8.toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                if (onWallpaper) setShadowLayer(8f, 0f, 1f, 0xB3000000.toInt())
                setPadding(0, ctx.dp(8), 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

    fun tintList(color: Int) = ColorStateList.valueOf(color)

    // ---- wallpaper: a night gradient lit by two soft glows ----
    class Wallpaper(val name: String, val top: Int, val mid: Int, val bottom: Int, val glowA: Int, val glowB: Int)

    val WALLPAPERS = listOf(
        Wallpaper("Dusk", 0xFF0E1420.toInt(), 0xFF151B3A.toInt(), 0xFF0C1A24.toInt(), 0xFF3B3FA8.toInt(), 0xFF0F5E6E.toInt()),
        Wallpaper("Tide", 0xFF071A1F.toInt(), 0xFF0B2B34.toInt(), 0xFF06141A.toInt(), 0xFF138A8F.toInt(), 0xFF2D3FA0.toInt()),
        Wallpaper("Ember", 0xFF160D10.toInt(), 0xFF2A1420.toInt(), 0xFF120A0C.toInt(), 0xFFB4512E.toInt(), 0xFF5B2A7A.toInt()),
        Wallpaper("Graphite", 0xFF101216.toInt(), 0xFF1B1E25.toInt(), 0xFF0E1013.toInt(), 0xFF3A4152.toInt(), 0xFF26404A.toInt()),
    )

    fun wallpaper(index: Int): Drawable = WallpaperDrawable(WALLPAPERS[Math.floorMod(index, WALLPAPERS.size)])

    private class WallpaperDrawable(private val w: Wallpaper) : Drawable() {
        private val base = Paint()
        private val glowA = Paint(Paint.ANTI_ALIAS_FLAG)
        private val glowB = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onBoundsChange(b: android.graphics.Rect) {
            val wd = b.width().toFloat(); val ht = b.height().toFloat()
            base.shader = LinearGradient(0f, 0f, wd * 0.35f, ht, intArrayOf(w.top, w.mid, w.bottom), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            glowA.shader = RadialGradient(wd * 0.78f, ht * 0.18f, maxOf(wd, ht) * 0.55f, w.glowA, w.glowA and 0x00FFFFFF, Shader.TileMode.CLAMP)
            glowB.shader = RadialGradient(wd * 0.12f, ht * 0.92f, maxOf(wd, ht) * 0.42f, w.glowB, w.glowB and 0x00FFFFFF, Shader.TileMode.CLAMP)
        }

        override fun draw(c: Canvas) {
            c.drawRect(bounds, base)
            c.drawRect(bounds, glowA)
            c.drawRect(bounds, glowB)
        }

        override fun setAlpha(alpha: Int) { base.alpha = alpha; glowA.alpha = alpha; glowB.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.OPAQUE
    }

    /** Battery as a ring around a dark disc: the phone island's mark. */
    class BatteryRing(private val density: Float, private val label: Boolean = false, private val ctx: Context? = null) : Drawable() {
        var percent = 0; set(v) { field = v; invalidateSelf() }
        var charging = false; set(v) { field = v; invalidateSelf() }
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x1FFFFFFF }
        private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ON_ACCENT }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textAlign = Paint.Align.CENTER }
        private val r = RectF()

        override fun draw(c: Canvas) {
            val b = bounds
            val stroke = b.width() * 0.11f
            track.strokeWidth = stroke; arc.strokeWidth = stroke
            arc.color = when { charging -> AMBER; percent <= 15 -> DANGER; else -> ACCENT }
            r.set(b.left + stroke / 2, b.top + stroke / 2, b.right - stroke / 2, b.bottom - stroke / 2)
            c.drawCircle(r.centerX(), r.centerY(), r.width() / 2 - stroke / 2, disc)
            c.drawOval(r, track)
            c.drawArc(r, -90f, 360f * percent.coerceIn(0, 100) / 100f, false, arc)
            if (label && ctx != null) {
                txt.typeface = font(ctx, 700)
                txt.textSize = b.width() * 0.26f
                c.drawText("$percent%", r.centerX(), r.centerY() - (txt.descent() + txt.ascent()) / 2, txt)
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
