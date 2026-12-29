package com.smolkat.osrscompanion.worlds.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

class PopulationBarView(context: Context) : View(context) {
    private var ratio: Float = 0f
    private var trackColor: Int = 0xFF232838.toInt()
    private var fillColor: Int = 0xFF34D399.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun bind(players: Int, maxPlayers: Int, track: Int, fill: Int) {
        ratio = if (players <= 0 || maxPlayers <= 0) 0f else (players.toFloat() / maxPlayers.toFloat()).coerceIn(0f, 1f)
        trackColor = track
        fillColor = fill
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h / 2f
        paint.color = trackColor
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, paint)

        if (ratio > 0f) {
            paint.color = fillColor
            val fillW = (w * ratio).coerceAtLeast(h.coerceAtMost(w))
            rect.set(0f, 0f, fillW, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }
    }
}

class LatencyBarView(context: Context) : View(context) {
    private var ratio: Float = 0f
    private var trackColor: Int = 0xFF232838.toInt()
    private var barColor: Int = 0xFF34D399.toInt()
    private var avgRatio: Float? = null
    private var avgColor: Int = 0xFFFFFFFF.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun bind(bestMs: Int?, avgMs: Int?, maxScaleMs: Int, track: Int, bar: Int, avgMarker: Int) {
        val scale = maxScaleMs.coerceAtLeast(50).toFloat()
        ratio = if (bestMs == null) 0f else (bestMs.toFloat() / scale).coerceIn(0.03f, 1f)
        avgRatio = avgMs?.let { (it.toFloat() / scale).coerceIn(0.03f, 1f) }
        trackColor = track
        barColor = bar
        avgColor = avgMarker
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = h / 2f
        paint.color = trackColor
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, paint)

        if (ratio > 0f) {
            paint.color = barColor
            val fw = (w * ratio).coerceAtLeast(h.coerceAtMost(w))
            rect.set(0f, 0f, fw, h)
            canvas.drawRoundRect(rect, r, r, paint)
        }

        val marker = avgRatio
        if (marker != null) {
            val x = (w * marker).coerceIn(2f, w - 2f)
            paint.color = avgColor
            paint.strokeWidth = UiTheme.dp(context, 2f).toFloat().coerceAtLeast(2f)
            canvas.drawLine(x, 0f, x, h, paint)
        }
    }
}

class PingSparklineView(context: Context) : View(context) {
    private var samples: List<Int> = emptyList()
    private var lineColor: Int = 0xFF34D399.toInt()
    private var gridColor: Int = 0xFF2A3042.toInt()
    private var textColor: Int = 0xFF7A849C.toInt()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val fillPath = Path()

    fun bind(samples: List<Int>, palette: Palette, color: Int) {
        this.samples = samples
        this.lineColor = color
        this.gridColor = palette.border
        this.textColor = palette.textMuted
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padL = UiTheme.dp(context, 8f).toFloat()
        val padR = UiTheme.dp(context, 8f).toFloat()
        val padT = UiTheme.dp(context, 12f).toFloat()
        val padB = UiTheme.dp(context, 14f).toFloat()
        val cw = (w - padL - padR).coerceAtLeast(1f)
        val ch = (h - padT - padB).coerceAtLeast(1f)

        gridPaint.color = gridColor
        gridPaint.strokeWidth = 1f
        gridPaint.pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        canvas.drawLine(padL, padT, w - padR, padT, gridPaint)
        canvas.drawLine(padL, padT + ch / 2f, w - padR, padT + ch / 2f, gridPaint)
        canvas.drawLine(padL, padT + ch, w - padR, padT + ch, gridPaint)
        gridPaint.pathEffect = null

        if (samples.isEmpty()) {
            labelPaint.color = textColor
            labelPaint.textSize = UiTheme.dp(context, 12f).toFloat()
            labelPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Tap Ping Now to sample latency", w / 2f, h / 2f + 4f, labelPaint)
            return
        }

        val minV = samples.minOrNull() ?: 0
        val maxV = samples.maxOrNull() ?: 1
        val span = (maxV - minV).coerceAtLeast(10).toFloat()
        val baseMin = (minV - span * 0.15f).coerceAtLeast(0f)
        val baseMax = baseMin + span * 1.3f

        fun yFor(v: Int): Float {
            val norm = ((v - baseMin) / (baseMax - baseMin)).coerceIn(0f, 1f)
            return padT + ch * (1f - norm)
        }

        path.reset()
        fillPath.reset()
        val lastIdx = (samples.size - 1).coerceAtLeast(1)

        if (samples.size == 1) {
            val y = yFor(samples[0])
            linePaint.color = lineColor
            linePaint.strokeWidth = UiTheme.dp(context, 2.2f).toFloat()
            canvas.drawLine(padL, y, w - padR, y, linePaint)
            dotPaint.color = lineColor
            canvas.drawCircle(w / 2f, y, UiTheme.dp(context, 4.5f).toFloat(), dotPaint)
            return
        }

        for (i in samples.indices) {
            val x = padL + (cw * i / lastIdx)
            val y = yFor(samples[i])
            if (i == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, padT + ch)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(padL + cw, padT + ch)
        fillPath.close()

        fillPaint.shader = LinearGradient(
            0f, padT, 0f, padT + ch,
            UiTheme.withAlpha(lineColor, 72),
            UiTheme.withAlpha(lineColor, 4),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        linePaint.color = lineColor
        linePaint.strokeWidth = UiTheme.dp(context, 2.4f).toFloat()
        canvas.drawPath(path, linePaint)

        dotPaint.color = lineColor
        val dotR = UiTheme.dp(context, 3.2f).toFloat()
        for (i in samples.indices) {
            val x = padL + (cw * i / lastIdx)
            val y = yFor(samples[i])
            canvas.drawCircle(x, y, if (i == samples.lastIndex) dotR * 1.4f else dotR, dotPaint)
        }
    }
}
