package com.chikuwadon.hissidroidplus

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import kotlin.math.*

/** Small deterministic graph of the strongest same-post relationships, no network or assets. */
// Programmatic graph: edges and their callback are required.
@Suppress("ViewConstructor")
internal class AnalysisCooccurrenceView(private val activity: ResultActivity,
    edges: List<PostAnalysis.Cooccurrence>) : View(activity) {
    private val links = edges.take(8)
    private val nodes = links.flatMap { listOf(it.first, it.second) }.distinct().take(8)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val points = Array(nodes.size) { FloatArray(2) }
    private fun dp(n: Int) = MainNavigation.dp(activity,n).toFloat()
    init {
        layoutParams = LinearLayout.LayoutParams(-1, dp(220).toInt())
        contentDescription = links.joinToString("、") { "${it.first}と${it.second} ${it.count}投稿" }
    }
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        for (i in nodes.indices) {
            val angle = 2 * PI * i / nodes.size - PI / 2
            points[i][0] = w/2f + cos(angle).toFloat() * (w/2f-dp(53)).coerceAtLeast(0f)
            points[i][1] = h/2f + sin(angle).toFloat() * (h/2f-dp(31)).coerceAtLeast(0f)
        }
    }
    override fun onDraw(canvas: Canvas) {
        val max = links.firstOrNull()?.count?.coerceAtLeast(1) ?: return
        for (edge in links) {
            val a = nodes.indexOf(edge.first); val b = nodes.indexOf(edge.second)
            if (a < 0 || b < 0) continue
            paint.color = activity.getColor(R.color.accent); paint.alpha = 115
            paint.strokeWidth = dp(1) + dp(5) * edge.count / max
            canvas.drawLine(points[a][0], points[a][1], points[b][0], points[b][1], paint)
        }
        paint.alpha = 255
        paint.textSize = dp(12); paint.typeface = Typeface.DEFAULT_BOLD; paint.textAlign = Paint.Align.CENTER
        for (i in nodes.indices) {
            val x = points[i][0]; val y = points[i][1]
            val word = nodes[i].take(7)
            val half = min(dp(50), paint.measureText(word)/2+dp(7))
            paint.color = ThemeColors.color(activity,R.color.panel_pressed)
            canvas.drawRoundRect(x-half,y-dp(13),x+half,y+dp(13),dp(12),dp(12),paint)
            paint.color = activity.getColor(R.color.text_primary)
            canvas.drawText(word,x,y+dp(4),paint)
        }
    }
}
