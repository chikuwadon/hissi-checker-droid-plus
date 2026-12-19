package com.chikuwadon.hissidroidplus

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import java.util.Arrays
import java.util.regex.Pattern
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Lightweight local histogram: six-hour guides and selectable hourly counts. */
class HourlyChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hours = IntArray(24)
    private val ticks = intArrayOf(0, 6, 12, 18, 23)
    private val tickLabels = Array(ticks.size) { ticks[it].toString() }
    private val accent = context.getColor(R.color.accent)
    private val guide = context.getColor(R.color.text_secondary)
    private val primary = context.getColor(R.color.text_primary)
    private var selected = -1
    private var touched = -1
    private var highest = 1
    private var info = ""

    companion object {
        private val TIME = Pattern.compile(
            "(?:\\d{4}/\\d{1,2}/\\d{1,2}\\([^)]*\\)\\s+)?([01]\\d|2[0-3]):[0-5]\\d(?::[0-5]\\d)?"
        )
        /** Exact shared centers for bars, guides and labels. */
        @JvmStatic
        fun hourX(hour: Int, width: Float, margin: Float): Float {
            val safeHour = hour.coerceIn(0, 23)
            return margin + (width - 2 * margin) * safeHour / 23f
        }
    }

    init {
        minimumHeight = dp(74)
        isClickable = true
        isFocusable = true
        contentDescription = "時間帯別投稿数グラフ。時間をタップすると投稿数を確認できます"
    }

    private fun dp(amount: Int): Int = (amount * resources.displayMetrics.density).roundToInt()

    fun setPosts(posts: List<CheckerResult.Post>): Int {
        Arrays.fill(hours, 0)
        var total = 0
        for (post in posts) {
            val matched = TIME.matcher(post.meta)
            if (matched.find()) {
                hours[matched.group(1).toInt()]++
                total++
            }
        }
        refreshCounts()
        return total
    }

    fun setCounts(count: IntArray?) {
        Arrays.fill(hours, 0)
        if (count != null && count.size == 24) count.copyInto(hours, 0, 0, 24)
        refreshCounts()
    }

    private fun refreshCounts() {
        highest = max(1, hours.maxOrNull() ?: 0)
        updateLabel()
    }

    private fun updateLabel() {
        if (selected >= 0) {
            info = "${selected}時台  ${hours[selected]}件"
            contentDescription = "$info。ダブルタップで次の時間帯"
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec,
            MeasureSpec.makeMeasureSpec(resolveSize(minimumHeight, heightMeasureSpec), MeasureSpec.EXACTLY))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val margin = dp(12).toFloat()
                val width = max(1f, this.width - 2 * margin)
                touched = ((event.x - margin) * 23f / width).roundToInt().coerceIn(0, 23)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        selected = if (touched >= 0) touched else (selected + 1) % hours.size
        touched = -1
        updateLabel()
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val width = this.width
        val height = this.height
        if (width <= dp(24) || height <= dp(35)) return
        val top = dp(17)
        val bottom = height - dp(18)
        val margin = dp(12).toFloat()
        val interval = (width - 2 * margin) / 23f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(1f, resources.displayMetrics.density * 0.7f)
        paint.color = Color.argb(38, Color.red(guide), Color.green(guide), Color.blue(guide))
        for (hour in ticks) {
            val x = hourX(hour, width.toFloat(), margin)
            canvas.drawLine(x, top.toFloat(), x, bottom.toFloat(), paint)
        }
        paint.style = Paint.Style.FILL
        val halfBar = max(1f, min(dp(4).toFloat(), interval * 0.38f))
        if (selected >= 0) {
            val x = hourX(selected, width.toFloat(), margin)
            paint.color = accent
            paint.alpha = 40
            canvas.drawRoundRect(x - halfBar, top.toFloat(), x + halfBar, bottom.toFloat(),
                halfBar, halfBar, paint)
        }
        for (hour in hours.indices) {
            if (hours[hour] <= 0) continue
            val bar = (bottom - top).toFloat() * hours[hour] / highest
            val x = hourX(hour, width.toFloat(), margin)
            paint.color = if (hour == selected) primary else accent
            if (selected >= 0 && hour != selected) paint.alpha = 166
            canvas.drawRoundRect(x - halfBar, bottom - max(1f, bar), x + halfBar, bottom.toFloat(),
                halfBar, halfBar, paint)
        }
        paint.color = guide
        paint.textSize = dp(10).toFloat()
        paint.textAlign = Paint.Align.CENTER
        for (index in ticks.indices) {
            canvas.drawText(tickLabels[index], hourX(ticks[index], width.toFloat(), margin),
                (height-dp(3)).toFloat(), paint)
        }
        paint.textAlign = Paint.Align.LEFT
        if (selected >= 0) {
            paint.color = primary
            paint.textSize = dp(12).toFloat()
            val x = hourX(selected, width.toFloat(), margin)
            val labelWidth = paint.measureText(info)
            canvas.drawText(info,
                max(dp(2).toFloat(), min(x - labelWidth / 2f, width - labelWidth - dp(2))),
                dp(12).toFloat(), paint)
        }
    }
}
