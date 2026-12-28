package com.chikuwadon.hissidroidplus

import android.animation.ValueAnimator
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/** Measured whole-word packing. No external assets, random placement, or work during scrolling. */
// Programmatic view: words and selection callback are required.
@Suppress("ViewConstructor")
internal class AnalysisWordCloud(private val activity: Activity,
    private val words: List<Pair<String, Int>>, private val onWord: (Int) -> Unit) : View(activity) {
    private data class Word(val index: Int, val bounds: RectF, val baseline: Float, val size: Float)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val placed = ArrayList<Word>()
    private val density = resources.displayMetrics.density
    private val fontScale = resources.configuration.fontScale
    private var selected = -1
    private var pressedWord = -1
    private var fraction = 1f
    private var animation: ValueAnimator? = null
    private var animationStarted = false

    init {
        isClickable = true
        isFocusable = true
        contentDescription = "ワードクラウド。タップで選択一覧。 " +
            words.joinToString("、") { "${it.first} ${it.second}" }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (max(220f * density, min(w * .78f, 360f * density)) * max(1f, fontScale * .8f)).toInt()
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        placed.clear()
        if (w <= 0 || h <= 0 || words.isEmpty()) return
        val peak = words.first().second.coerceAtLeast(1)
        val gap = density * 3
        val pad = density * 4
        words.forEachIndexed { index, (word, count) ->
            val ratio = sqrt(count.toFloat() / peak)
            var size = (12f + 30f * ratio) * density * fontScale
            paint.typeface = if (index < 4) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            var found = false
            for (attempt in 0..4) {
                paint.textSize = size
                val width = paint.measureText(word) + gap * 2
                val height = paint.descent() - paint.ascent() + gap * 2
                if (width <= w - pad * 2 && height <= h - pad * 2) {
                    val rect = RectF()
                    for (step in 0..420) {
                        val angle = step * .39f + index * 2.4f
                        val radius = sqrt(step.toFloat()) * density * 8f
                        val x = w / 2f + cos(angle) * radius * 1.3f
                        val y = h / 2f + sin(angle) * radius
                        rect.set(x-width/2, y-height/2, x+width/2, y+height/2)
                        if (rect.left < pad || rect.top < pad || rect.right > w-pad || rect.bottom > h-pad) continue
                        if (placed.any { RectF.intersects(it.bounds, rect) }) continue
                        placed.add(Word(index, RectF(rect), rect.top + gap - paint.ascent(), size))
                        found = true
                        break
                    }
                }
                if (found || size <= density * 12 * fontScale) break
                size = max(size * .80f, density * 12 * fontScale)
            }
        }
        if (!animationStarted && isAttachedToWindow && ValueAnimator.areAnimatorsEnabled() &&
            AppSettings.tabAnimations(activity)) {
            animationStarted = true
            animation = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 550
                addUpdateListener { fraction = it.animatedValue as Float; invalidate() }
                start()
            }
        }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        placed.forEachIndexed { i, item ->
            val progress = (fraction * 1.6f - i.toFloat() / max(1, placed.size) * .6f).coerceIn(0f, 1f)
            paint.color = AnalysisChart.palette(activity, item.index % 5)
            paint.alpha = (progress * 255).toInt()
            if (item.index == selected) {
                paint.alpha = 50
                canvas.drawRoundRect(item.bounds, 10*density, 10*density, paint)
                paint.alpha = 255
            }
            paint.typeface = if (item.index < 4) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textSize = item.size
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(words[item.index].first, item.bounds.centerX(), item.baseline, paint)
        }
        paint.alpha = 255
    }
    // The superclass invokes performClick after a valid tap and preserves long-press behavior.
    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            pressedWord = placed.firstOrNull { it.bounds.contains(event.x, event.y) }?.index ?: -1
            invalidate()
        } else if (event.actionMasked == MotionEvent.ACTION_CANCEL) {
            pressedWord = -1; invalidate()
        } else if (event.actionMasked == MotionEvent.ACTION_UP &&
            placed.none { it.index == pressedWord && it.bounds.contains(event.x, event.y) }) pressedWord = -1
        return super.onTouchEvent(event)
    }
    override fun performClick(): Boolean {
        super.performClick()
        val index = pressedWord
        pressedWord = -1
        selected = index
        invalidate()
        if (index in words.indices) onWord(index)
        else ThemedMenu.choose(activity, "頻出単語", words.map { "${it.first} · ${it.second}" }.toTypedArray(), -1) { selected = it; invalidate(); onWord(it) }
        return true
    }
    override fun onDetachedFromWindow() {
        animation?.cancel()
        fraction = 1f
        super.onDetachedFromWindow()
    }
}
