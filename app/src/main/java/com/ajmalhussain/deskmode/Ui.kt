package com.ajmalhussain.deskmode

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Small helpers so the whole UI can be built in code (no XML layouts, no R class). */
object Ui {

    fun dp(ctx: Context, v: Float): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()
    fun Context.dp(v: Int): Int = dp(this, v.toFloat())

    fun rounded(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }

    /** Transparent normally, light highlight on mouse hover / focus / press. */
    fun hoverBackground(ctx: Context, radiusDp: Int = 8): Drawable {
        val r = ctx.dp(radiusDp).toFloat()
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rounded(0x44FFFFFF, r))
            addState(intArrayOf(android.R.attr.state_hovered), rounded(0x2EFFFFFF, r))
            addState(intArrayOf(android.R.attr.state_focused), rounded(0x22FFFFFF, r))
            addState(intArrayOf(), rounded(Color.TRANSPARENT, r))
        }
    }

    fun label(ctx: Context, text: String, sizeSp: Float = 13f, color: Int = Color.WHITE): TextView =
        TextView(ctx).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(color)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = Gravity.CENTER_HORIZONTAL
        }

    /** Icon above a label: used on the desktop and in the start menu. */
    fun iconTile(ctx: Context, icon: Drawable, text: String, iconDp: Int, shadow: Boolean): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = ctx.dp(6)
            setPadding(pad, pad, pad, pad)
            background = hoverBackground(ctx)
            isFocusable = true
            isClickable = true
            addView(ImageView(ctx).apply { setImageDrawable(icon) },
                LinearLayout.LayoutParams(ctx.dp(iconDp), ctx.dp(iconDp)))
            addView(label(ctx, text, 12f).apply {
                if (shadow) setShadowLayer(4f, 0f, 1f, 0xCC000000.toInt())
                setPadding(0, ctx.dp(4), 0, 0)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }

    fun hide(v: View) { v.visibility = View.GONE }
    fun show(v: View) { v.visibility = View.VISIBLE }

    /** Desktop wallpapers (top colour, bottom colour). */
    val WALLPAPERS = listOf(
        intArrayOf(0xFF0F172A.toInt(), 0xFF1E3A8A.toInt(), 0xFF7C3AED.toInt()),
        intArrayOf(0xFF042F2E.toInt(), 0xFF0F766E.toInt(), 0xFF22D3EE.toInt()),
        intArrayOf(0xFF1C1917.toInt(), 0xFF7C2D12.toInt(), 0xFFF59E0B.toInt()),
        intArrayOf(0xFF111827.toInt(), 0xFF374151.toInt(), 0xFF6B7280.toInt()),
        intArrayOf(0xFF2E1065.toInt(), 0xFFBE185D.toInt(), 0xFFFB7185.toInt()),
    )

    fun wallpaper(index: Int): Drawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, WALLPAPERS[index % WALLPAPERS.size])
}
