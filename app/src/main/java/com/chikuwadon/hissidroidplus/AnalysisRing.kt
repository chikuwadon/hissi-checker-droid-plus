package com.chikuwadon.hissidroidplus

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.min

/** Shared ring geometry for local and site analysis. */
internal object AnalysisRing {
    fun radius(width: Int, height: Int, stroke: Float): Float =
        (min(width, height) - stroke * 1.35f) / 2f

    fun selectedRadius(radius: Float, stroke: Float, emphasis: Float): Float =
        radius + stroke * .1f * emphasis

    fun selectedStroke(stroke: Float, emphasis: Float): Float =
        stroke * (1f + .12f * emphasis)

    fun draw(canvas: Canvas, paint: Paint, bounds: RectF, width: Int, height: Int,
        stroke: Float, sweeps: List<Float>, colors: List<Int>, fraction: Float, selected: Int? = null, selection: Float = 1f) {
        val radius = radius(width, height, stroke)
        if (radius <= 0f) return
        val cx = width / 2f
        val cy = height / 2f
        bounds.set(cx-radius, cy-radius, cx+radius, cy+radius)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.BUTT
        var angle = -90f
        sweeps.forEachIndexed { index, sweep ->
            paint.color = colors[index]
            val emphasis = if (selected == index) selection.coerceIn(0f, 1.15f) else 0f
            paint.alpha = if (selected == null || selected == index) 255 else 120
            paint.strokeWidth = selectedStroke(stroke, emphasis)
            val r = selectedRadius(radius, stroke, emphasis)
            bounds.set(cx-r, cy-r, cx+r, cy+r)
            val gap = DistributionPalette.gap(sweep)
            val visible = min(sweep - gap, fraction * 360f - (angle + 90f) - gap / 2f)
            if (visible > 0f) canvas.drawArc(bounds, angle + gap / 2f, visible, false, paint)
            angle += sweep
        }
        paint.alpha = 255
    }
}
