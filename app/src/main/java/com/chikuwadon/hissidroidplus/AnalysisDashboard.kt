package com.chikuwadon.hissidroidplus

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.widget.NestedScrollView
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.tabs.TabLayout
import java.util.Locale
import kotlin.math.roundToLong

/** The result header is temporarily hosted here; only category navigation stays pinned. */
internal class AnalysisDashboard(private val activity: ResultActivity, header: View,
    controls: View, initialCategory: Int, private val onCategory: (Int) -> Unit) {
    private fun dp(n: Int) = MainNavigation.dp(activity, n)
    private val themed = activity.expressiveContext
    val root = CoordinatorLayout(themed)
    private val bar = AppBarLayout(themed).apply {
        setBackgroundColor(ThemeColors.color(activity, R.color.surface))
        elevation = 0f
    }
    private val tabs = TabLayout(themed).apply {
        tabMode = TabLayout.MODE_AUTO
        tabGravity = TabLayout.GRAVITY_FILL
        setTabTextColors(activity.getColor(R.color.text_secondary), activity.getColor(R.color.accent))
        setSelectedTabIndicatorColor(activity.getColor(R.color.accent))
        tabRippleColor = ColorStateList.valueOf(activity.getColor(R.color.ripple))
        minimumHeight = dp(48)
        setBackgroundColor(ThemeColors.color(activity, R.color.surface))
    }
    val content = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(16))
    }
    private val scroll = object : NestedScrollView(activity) {
        private var downX = 0f
        private var downY = 0f
        private var direction = 0 // 0 undecided, 1 horizontal, 2 vertical/multitouch
        private val slop = android.view.ViewConfiguration.get(activity).scaledTouchSlop
        override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y; direction = 0
                }
                android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                    if (direction == 1) { direction = 3; return true }
                    direction = 2
                }
                android.view.MotionEvent.ACTION_MOVE -> if (direction == 0) {
                    val dx = kotlin.math.abs(ev.x - downX)
                    val dy = kotlin.math.abs(ev.y - downY)
                    if (dx > slop * 2 && dx > dy * 1.5f) {
                        direction = 1
                        val cancel = android.view.MotionEvent.obtain(ev)
                        cancel.action = android.view.MotionEvent.ACTION_CANCEL
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                        parent.requestDisallowInterceptTouchEvent(true)
                    } else if (dy > slop) direction = 2
                }
            }
            if (direction == 1 || direction == 3) {
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP ||
                    ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                    val dx = ev.x - downX
                    val next = selected + if (dx < 0) 1 else -1
                    if (direction == 1 && ev.actionMasked == android.view.MotionEvent.ACTION_UP &&
                        kotlin.math.abs(dx) >= dp(64) && next in CATEGORIES.indices) navigate(next)
                    direction = 0
                    parent.requestDisallowInterceptTouchEvent(false)
                }
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
    }.apply {
        isFillViewport = true
        // Cap content width on tablets and unfolded devices.
        addView(FrameLayout(activity).apply {
            addView(content, FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
                if (r - l != oldR - oldL) {
                    val target = minOf(r - l, dp(760))
                    if (content.layoutParams.width != target) {
                        content.layoutParams = content.layoutParams.apply { width = target }
                    }
                }
            }
        }, ViewGroup.LayoutParams(-1, -2))
    }
    private val positions = IntArray(CATEGORIES.size)
    private var selected = initialCategory.coerceIn(CATEGORIES.indices)
    private var render: ((Int) -> Unit)? = null

    init {
        val collapsing = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(header, LinearLayout.LayoutParams(-1, -2))
            addView(controls, LinearLayout.LayoutParams(-1, -2))
        }
        bar.addView(collapsing, AppBarLayout.LayoutParams(-1, -2).apply {
            scrollFlags = AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL or
                AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS
        })
        bar.addView(tabs, AppBarLayout.LayoutParams(-1, -2))
        root.addView(bar, CoordinatorLayout.LayoutParams(-1, -2))
        root.addView(scroll, CoordinatorLayout.LayoutParams(-1, -1).apply {
            behavior = AppBarLayout.ScrollingViewBehavior()
        })
        CATEGORIES.forEach { tabs.addTab(tabs.newTab().setText(it)) }
        tabs.getTabAt(selected)?.select()
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                positions[selected] = scroll.scrollY
                selected = tab.position
                onCategory(selected)
                show()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) {
                bar.setExpanded(true, android.animation.ValueAnimator.areAnimatorsEnabled())
                scroll.smoothScrollTo(0, 0)
            }
        })
    }

    fun ready(renderer: (Int) -> Unit) {
        render = renderer
        show()
    }

    fun navigate(category: Int) { tabs.getTabAt(category)?.select() }

    private fun show() {
        val draw = render ?: return
        content.removeAllViews()
        draw(selected)
        val category = selected
        val target = positions[category]
        scroll.post { if (selected == category) scroll.scrollTo(0, target) }
        if (AppSettings.tabAnimations(activity)) Expressive.enter(content)
    }

    companion object {
        val CATEGORIES = listOf("概要", "投稿活動", "文章", "スレッド", "リンク")
    }
}

/** Compact native charts: axes and labels do not need a second full text table. */
internal class AnalysisChart(
    private val activity: ResultActivity,
    private val values: List<Int>,
    private val type: Type
) : View(activity) {
    enum class Type { HOURLY, CUMULATIVE, HEATMAP, DONUT }
    private fun dp(n: Int) = MainNavigation.dp(activity, n).toFloat()
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent = activity.getColor(R.color.accent)
    private val muted = activity.getColor(R.color.text_secondary)
    private val grid = ThemeColors.color(activity, R.color.divider)
    private val ringBounds = android.graphics.RectF()
    private val ringTotal = if (type == Type.DONUT) values.sum() else 0
    private val sweeps = if (type == Type.DONUT) values.map { if (ringTotal == 0) 0f else 360f * it / ringTotal } else emptyList()
    private val ringColors = if (type == Type.DONUT) values.indices.map { palette(activity, it) } else emptyList()
    private val maximum = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    init {
        layoutParams = LinearLayout.LayoutParams(-1, dp(if (type == Type.HEATMAP) 116 else 148).toInt())
    }
    private var selectedBin: Int? = null
    fun consumeSelectedBin(): Int? = selectedBin.also { selectedBin = null }
    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        when (event.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_CANCEL -> selectedBin = null
            android.view.MotionEvent.ACTION_UP -> {
                val span = width - dp(44)
                val vertical = height - dp(34)
                if (isClickable && span > 0 && vertical > 0 && event.x >= dp(34) && event.x < width - dp(10) &&
                    event.y >= dp(10) && event.y < height - dp(24)) {
                    val hour = ((event.x - dp(34)) * 24 / span).toInt().coerceIn(0, 23)
                    selectedBin = if (type == Type.HEATMAP) hour * 4 +
                        ((event.y - dp(10)) * 4 / vertical).toInt().coerceIn(0, 3) else hour
                }
            }
        }
        return super.onTouchEvent(event)
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width < dp(60) || height < dp(40)) return
        pen.style = Paint.Style.FILL
        pen.alpha = 255
        pen.textSize = dp(10)
        pen.typeface = Typeface.DEFAULT
        pen.textAlign = Paint.Align.CENTER
        val left = dp(34)
        val right = width - dp(10)
        val top = dp(10)
        val bottom = height - dp(24)
        val span = right - left
        when (type) {
            Type.HOURLY, Type.CUMULATIVE -> {
                val step = span / 24f
                val tick = ((maximum.toLong() + 3) / 4).coerceAtLeast(1)
                val ceiling = tick * 4
                for (i in 0..4) {
                    val y = bottom - (bottom - top) * i / 4f
                    pen.color = grid
                    canvas.drawLine(left, y, right, y, pen)
                    pen.color = muted
                    pen.textAlign = Paint.Align.RIGHT
                    canvas.drawText((i * tick).toString(), left - dp(4), y + dp(3), pen)
                }
                pen.color = accent
                pen.strokeWidth = dp(2)
                var oldX = left
                var oldY = bottom
                values.forEachIndexed { i, n ->
                    val y = bottom - (bottom - top) * (n.toDouble() / ceiling).toFloat()
                    if (type == Type.CUMULATIVE) {
                        val x = left + (i + 1) * step
                        canvas.drawLine(oldX, oldY, x, y, pen)
                        oldX = x; oldY = y
                    } else if (n > 0) {
                        val x = left + i * step + step * .15f
                        canvas.drawRoundRect(x, y, x + step * .7f, bottom, dp(2), dp(2), pen)
                    }
                }
                hourLabels(canvas, left, step, bottom + dp(16))
            }
            Type.HEATMAP -> {
                val step = span / 24f
                val cell = (bottom - top) / 4
                for (minute in 0..3) {
                    pen.textAlign = Paint.Align.RIGHT
                    pen.color = muted
                    canvas.drawText(":%02d".format(Locale.ROOT, minute * 15), left - dp(4),
                        top + (minute + .65f) * cell, pen)
                }
                values.forEachIndexed { index, count ->
                    pen.color = if (count == 0) grid else accent
                    pen.alpha = if (count == 0) 255 else (64 + 191L * count / maximum).toInt()
                    val x = left + index / 4 * step
                    val y = top + index % 4 * cell
                    canvas.drawRoundRect(x + 1, y + 1, x + step - 1, y + cell - 1, dp(1), dp(1), pen)
                }
                pen.alpha = 255
                hourLabels(canvas, left, step, bottom + dp(15))
            }
            Type.DONUT -> {
                val total = ringTotal
                val cx = width / 2f
                val cy = height / 2f
                AnalysisRing.draw(canvas, pen, ringBounds, width, height, dp(14), sweeps, ringColors, 1f)
                pen.style = Paint.Style.FILL
                pen.color = activity.getColor(R.color.text_primary)
                pen.textSize = dp(24)
                canvas.drawText(total.toString(), cx, cy + dp(12), pen)
                pen.color = muted
                pen.textSize = dp(11)
                canvas.drawText("総投稿数", cx, cy - dp(10), pen)
            }
        }
    }
    private fun hourLabels(canvas: Canvas, left: Float, step: Float, y: Float) {
        pen.color = muted
        pen.textAlign = Paint.Align.CENTER
        for (hour in listOf(0, 6, 12, 18, 23))
            canvas.drawText("${hour}時", left + (hour + .5f) * step, y, pen)
    }
    companion object {
        fun palette(activity: android.content.Context, index: Int): Int {
            val colors = intArrayOf(R.color.accent, R.color.analysis_blue, R.color.analysis_gold,
                R.color.analysis_green, R.color.analysis_orange, R.color.text_secondary, R.color.text_primary)
            return activity.getColor(colors[index.coerceIn(colors.indices)])
        }
    }
}

internal object AnalysisFormat {
    fun percent(count: Int, total: Int): String = if (total == 0) "—" else
        "%.1f%%".format(Locale.ROOT, 100.0 * count / total)
    fun decimal(value: Double?): String = value?.let { "%.1f".format(Locale.ROOT, it) } ?: "不明"
    fun duration(seconds: Number?): String {
        val n = seconds?.toDouble()?.roundToLong() ?: return "不明"
        return buildString {
            if (n >= 3600) append("${n / 3600}時間")
            if (n >= 60) append("${n % 3600 / 60}分")
            if (n % 60 != 0L || n < 60) append("${n % 60}秒")
        }
    }
}
