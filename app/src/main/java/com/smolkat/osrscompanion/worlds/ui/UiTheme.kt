package com.smolkat.osrscompanion.worlds.ui

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.smolkat.osrscompanion.worlds.core.PingQuality
import com.smolkat.osrscompanion.worlds.core.PingStats
import com.smolkat.osrscompanion.worlds.core.WorldFormat
import com.smolkat.osrscompanion.worlds.core.WorldRegion
import com.smolkat.osrscompanion.worlds.data.AccentPalette
import com.smolkat.osrscompanion.worlds.data.AppSettings
import com.smolkat.osrscompanion.worlds.data.ThemeMode

data class Palette(
    val isLight: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val accent: Int,
    val accentSoft: Int,
    val onAccent: Int,
    val good: Int,
    val fair: Int,
    val high: Int,
    val bad: Int,
    val info: Int,
    val membersGold: Int,
    val freeSilver: Int,
    val pvpRed: Int
) {
    fun pingColor(stats: PingStats, settings: AppSettings): Int = when (
        WorldFormat.pingQuality(stats, settings.goodPingMaxMs, settings.fairPingMaxMs, settings.highPingMaxMs)
    ) {
        PingQuality.GOOD -> good
        PingQuality.FAIR -> fair
        PingQuality.HIGH -> high
        PingQuality.POOR -> bad
        PingQuality.TIMEOUT -> bad
        PingQuality.NONE -> textMuted
    }

    fun regionColor(region: WorldRegion): Int = when (region) {
        WorldRegion.US -> 0xFF60A5FA.toInt()
        WorldRegion.UK -> 0xFF818CF8.toInt()
        WorldRegion.DE -> 0xFFF59E0B.toInt()
        WorldRegion.AU -> 0xFF34D399.toInt()
        WorldRegion.BR -> 0xFF4ADE80.toInt()
        WorldRegion.JP -> 0xFFFB7185.toInt()
        WorldRegion.SG -> 0xFF22D3EE.toInt()
        WorldRegion.ZA -> 0xFFC084FC.toInt()
        WorldRegion.UNKNOWN -> textMuted
    }
}

object UiTheme {

    fun resolve(context: Context, mode: ThemeMode, accent: AccentPalette): Palette {
        val sysDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val useLight = when (mode) {
            ThemeMode.LIGHT -> true
            ThemeMode.DARK, ThemeMode.AMOLED -> false
            ThemeMode.SYSTEM -> !sysDark
        }
        val acc = accent.hex.toInt()
        val accSoft = withAlpha(acc, if (useLight) 34 else 40)
        val onAcc = if (luminance(acc) > 0.54) 0xFF111318.toInt() else Color.WHITE

        return if (useLight) {
            val resolvedAcc = if (accent == AccentPalette.GOLD) 0xFFB87609.toInt() else acc
            Palette(
                isLight = true,
                bg = 0xFFF3F5F8.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                surfaceAlt = 0xFFEBEEF4.toInt(),
                border = 0xFFD8DEE9.toInt(),
                textPrimary = 0xFF141824.toInt(),
                textSecondary = 0xFF465066.toInt(),
                textMuted = 0xFF727D94.toInt(),
                accent = resolvedAcc,
                accentSoft = withAlpha(resolvedAcc, 28),
                onAccent = if (accent == AccentPalette.GOLD) Color.WHITE else onAcc,
                good = 0xFF0E9F6E.toInt(),
                fair = 0xFFB47800.toInt(),
                high = 0xFFC95A10.toInt(),
                bad = 0xFFC93030.toInt(),
                info = 0xFF2563EB.toInt(),
                membersGold = 0xFFB47206.toInt(),
                freeSilver = 0xFF64748B.toInt(),
                pvpRed = 0xFFC93030.toInt()
            )
        } else {
            val amoled = mode == ThemeMode.AMOLED
            Palette(
                isLight = false,
                bg = if (amoled) 0xFF000000.toInt() else 0xFF0D1017.toInt(),
                surface = if (amoled) 0xFF0C0E13.toInt() else 0xFF151923.toInt(),
                surfaceAlt = if (amoled) 0xFF151822.toInt() else 0xFF1E2331.toInt(),
                border = if (amoled) 0xFF222634.toInt() else 0xFF293042.toInt(),
                textPrimary = 0xFFF2F4F8.toInt(),
                textSecondary = 0xFFAEB7CA.toInt(),
                textMuted = 0xFF737E96.toInt(),
                accent = acc,
                accentSoft = accSoft,
                onAccent = onAcc,
                good = 0xFF34D399.toInt(),
                fair = 0xFFFBBF24.toInt(),
                high = 0xFFFB923C.toInt(),
                bad = 0xFFF87171.toInt(),
                info = 0xFF60A5FA.toInt(),
                membersGold = 0xFFF5B942.toInt(),
                freeSilver = 0xFF94A3B8.toInt(),
                pvpRed = 0xFFF87171.toInt()
            )
        }
    }

    private fun luminance(color: Int): Double =
        0.2126 * (Color.red(color) / 255.0) +
            0.7152 * (Color.green(color) / 255.0) +
            0.0722 * (Color.blue(color) / 255.0)

    fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun roundedBg(color: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(color)
            if (strokePx > 0 && strokeColor != 0) setStroke(strokePx, strokeColor)
        }

    fun rippleBg(
        fillColor: Int,
        rippleColor: Int,
        radiusPx: Float,
        strokeColor: Int = 0,
        strokePx: Int = 0
    ): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(rippleColor),
        roundedBg(fillColor, radiusPx, strokeColor, strokePx),
        roundedBg(Color.WHITE, radiusPx)
    )

    fun label(
        context: Context,
        text: String,
        sizeSp: Float = 14f,
        color: Int,
        bold: Boolean = false,
        tabular: Boolean = false,
        maxLines: Int = 0
    ): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        if (tabular) fontFeatureSettings = "tnum"
        if (maxLines > 0) {
            this.maxLines = maxLines
            ellipsize = TextUtils.TruncateAt.END
        }
    }

    fun badge(
        context: Context,
        text: String,
        fg: Int,
        bg: Int,
        sizeSp: Float = 10f,
        padH: Float = 6f,
        padV: Float = 2f
    ): TextView = label(context, text, sizeSp, fg, bold = true, maxLines = 1).apply {
        background = roundedBg(bg, dp(context, 6f).toFloat())
        setPadding(dp(context, padH), dp(context, padV), dp(context, padH), dp(context, padV))
        gravity = Gravity.CENTER
    }

    fun chip(
        context: Context,
        text: String,
        selected: Boolean,
        palette: Palette,
        sizeSp: Float = 12f,
        padH: Float = 11f,
        padV: Float = 6f,
        onClick: () -> Unit
    ): TextView = label(
        context,
        text,
        sizeSp = sizeSp,
        color = if (selected) palette.onAccent else palette.textSecondary,
        bold = selected,
        maxLines = 1
    ).apply {
        gravity = Gravity.CENTER
        background = rippleBg(
            fillColor = if (selected) palette.accent else palette.surfaceAlt,
            rippleColor = withAlpha(palette.accent, 64),
            radiusPx = dp(context, 18f).toFloat(),
            strokeColor = if (selected) 0 else palette.border,
            strokePx = if (selected) 0 else dp(context, 1f).coerceAtLeast(1)
        )
        setPadding(dp(context, padH), dp(context, padV), dp(context, padH), dp(context, padV))
        attachPressScale(this)
        setOnClickListener { onClick() }
    }

    fun pillButton(
        context: Context,
        text: String,
        palette: Palette,
        primary: Boolean = true,
        sizeSp: Float = 13f,
        padH: Float = 14f,
        padV: Float = 9f,
        onClick: () -> Unit
    ): TextView = label(
        context,
        text,
        sizeSp = sizeSp,
        color = if (primary) palette.onAccent else palette.textPrimary,
        bold = true,
        maxLines = 1
    ).apply {
        gravity = Gravity.CENTER
        background = rippleBg(
            fillColor = if (primary) palette.accent else palette.surfaceAlt,
            rippleColor = withAlpha(if (primary) Color.WHITE else palette.accent, 64),
            radiusPx = dp(context, 20f).toFloat(),
            strokeColor = if (primary) 0 else palette.border,
            strokePx = if (primary) 0 else dp(context, 1f).coerceAtLeast(1)
        )
        setPadding(dp(context, padH), dp(context, padV), dp(context, padH), dp(context, padV))
        attachPressScale(this)
        setOnClickListener { onClick() }
    }

    fun iconButton(
        context: Context,
        iconRes: Int,
        tint: Int,
        fillColor: Int,
        borderColor: Int,
        sizeDp: Float = 38f,
        contentDesc: String,
        onClick: () -> Unit
    ): ImageView = ImageView(context).apply {
        setImageResource(iconRes)
        imageTintList = ColorStateList.valueOf(tint)
        contentDescription = contentDesc
        val pad = dp(context, 9f)
        setPadding(pad, pad, pad, pad)
        background = rippleBg(
            fillColor = fillColor,
            rippleColor = withAlpha(tint, 60),
            radiusPx = dp(context, 12f).toFloat(),
            strokeColor = borderColor,
            strokePx = if (borderColor != 0) dp(context, 1f).coerceAtLeast(1) else 0
        )
        val sz = dp(context, sizeDp)
        layoutParams = LinearLayout.LayoutParams(sz, sz)
        attachPressScale(this)
        setOnClickListener { onClick() }
    }

    fun card(context: Context, palette: Palette, padDp: Float = 14f, radiusDp: Float = 16f): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(
                color = palette.surface,
                radiusPx = dp(context, radiusDp).toFloat(),
                strokeColor = palette.border,
                strokePx = dp(context, 1f).coerceAtLeast(1)
            )
            val p = dp(context, padDp)
            setPadding(p, p, p, p)
        }

    fun divider(context: Context, palette: Palette): View = View(context).apply {
        setBackgroundColor(palette.border)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(context, 1f).coerceAtLeast(1)
        )
    }

    fun attachPressScale(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(75).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
            }
            false
        }
    }
}
