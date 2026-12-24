package com.chikuwadon.hissidroidplus

import android.animation.*
import android.content.Context
import android.graphics.*
import android.view.*
import android.view.animation.*
import android.widget.*
import androidx.lifecycle.*
import com.google.android.material.loadingindicator.LoadingIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.checkbox.MaterialCheckBox
import kotlin.math.roundToInt

internal object Expressive {
    fun themed(c: Context) = ContextThemeWrapper(c,
        com.google.android.material.R.style.Theme_Material3Expressive_DayNight_NoActionBar)

    fun check(c: Context) = MaterialCheckBox(themed(c))

    fun press(v: View) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        fun scale(to: Float, ms: Long) = ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat(View.SCALE_X, to),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, to)).apply {
            duration = ms
            interpolator = if (to == 1f) OvershootInterpolator(1.6f) else DecelerateInterpolator()
        }
        v.stateListAnimator = StateListAnimator().apply {
            addState(intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled), scale(.955f, 105L))
            addState(intArrayOf(), scale(1f, 215L))
        }
    }

    fun enter(v: View, delay: Long = 0) {
        if (!ValueAnimator.areAnimatorsEnabled()) return
        v.startAnimation(AnimationSet(true).apply {
            addAnimation(AlphaAnimation(.25f, 1f))
            addAnimation(TranslateAnimation(0f, 0f, 10f * v.resources.displayMetrics.density, 0f))
            addAnimation(ScaleAnimation(.98f, 1f, .98f, 1f, Animation.RELATIVE_TO_SELF, .5f,
                Animation.RELATIVE_TO_SELF, .5f))
            duration = 245
            startOffset = delay
            interpolator = DecelerateInterpolator()
        })
    }

    fun selected(v: View) {
        if (v.isLaidOut && AppSettings.tabAnimations(v.context) && ValueAnimator.areAnimatorsEnabled()) {
            v.startAnimation(ScaleAnimation(.91f, 1f, .91f, 1f, Animation.RELATIVE_TO_SELF, .5f,
                Animation.RELATIVE_TO_SELF, .5f).apply {
                duration = 230
                interpolator = OvershootInterpolator(1.8f)
            })
        }
    }
}

/** Only attached, foreground work owns an animated drawable. */
internal class WorkIndicator(c: Context, private val large: Boolean = false,
    private val morph: Boolean = false) : LinearLayout(c), DefaultLifecycleObserver {
    private fun px(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    private val accent = c.getColor(R.color.accent)
    private val orbit = object : View(c) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            alpha = 150
            style = Paint.Style.STROKE
            strokeWidth = px(2).toFloat()
            pathEffect = DashPathEffect(floatArrayOf(px(5).toFloat(), px(6).toFloat()), 0f)
        }
        override fun onDraw(canvas: Canvas) {
            canvas.drawCircle(width / 2f, height / 2f, width / 2f - px(3), brush)
        }
    }
    private var owner: LifecycleOwner? = null
    private var requested = false
    private val reveal = Runnable { visibility = VISIBLE }
    private val headline = TextView(c)
    init {
        visibility = GONE
        orientation = VERTICAL
        gravity = Gravity.CENTER
        val theme = Expressive.themed(c)
        if (large || morph) {
            val size = px(if (large) 88 else 38)
            val frame = FrameLayout(c)
            if (large) frame.addView(orbit, -1, -1)
            frame.addView(LoadingIndicator(theme).apply {
                setIndicatorSize(size)
                setContainerWidth(size)
                setContainerHeight(size)
                setIndicatorColor(accent)
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
            val side = if (large) px(116) else px(46)
            addView(frame, side, side)
        }
        if (large) {
            setPadding(px(18), px(20), px(18), px(20))
            headline.setTextColor(c.getColor(R.color.text_primary))
            headline.textSize = 20f
            headline.gravity = Gravity.CENTER
            headline.accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
            addView(headline, LayoutParams(-1, -2).apply { topMargin = px(22) })
            addView(TextView(c).apply {
                text = "サイト側の分析結果を待っています"
                gravity = Gravity.CENTER
                textSize = 13f
                setTextColor(c.getColor(R.color.text_secondary))
            }, LayoutParams(-1, -2).apply { topMargin = px(8) })
        }
        if (!morph || large) {
            addView(LinearProgressIndicator(theme).apply {
                setIndicatorColor(accent)
                setTrackColor(ThemeColors.color(c, R.color.panel_pressed))
                setTrackThickness(px(if (large) 4 else 3))
                setTrackCornerRadius(px(2))
                setWaveAmplitude(px(if (large) 5 else 2))
                setWavelength(px(28))
                setWaveSpeed(px(54))
                isIndeterminate = true
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LayoutParams(if (large) px(210) else -1, px(if (large) 22 else 10)).apply {
                if (large) topMargin = px(18)
            })
        }
        if (large) addView(TextView(c).apply {
            text = "取得でき次第、自動で表示します"
            gravity = Gravity.CENTER
            textSize = 12f
            setTextColor(c.getColor(R.color.text_secondary))
        }, LayoutParams(-1, -2).apply { topMargin = px(12) })
    }

    fun show(active: Boolean, title: String = "") {
        if (large) headline.text = title
        requested = active
        sync()
    }
    private fun sync() {
        removeCallbacks(reveal)
        if (!requested || owner?.lifecycle?.currentState != Lifecycle.State.RESUMED) visibility = GONE
        else if (visibility != VISIBLE) postDelayed(reveal, if (large) 0L else 180L)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        owner = findViewTreeLifecycleOwner()
        owner?.lifecycle?.addObserver(this)
        sync()
    }
    override fun onResume(owner: LifecycleOwner) = sync()
    override fun onPause(owner: LifecycleOwner) {
        removeCallbacks(reveal)
        visibility = GONE
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!large) return
        orbit.clearAnimation()
        if (isVisible && ValueAnimator.areAnimatorsEnabled()) {
            orbit.startAnimation(RotateAnimation(0f, -360f, Animation.RELATIVE_TO_SELF, .5f,
                Animation.RELATIVE_TO_SELF, .5f).apply {
                duration = 11000L
                repeatCount = Animation.INFINITE
                interpolator = LinearInterpolator()
            })
        }
    }
    override fun onDetachedFromWindow() {
        removeCallbacks(reveal)
        owner?.lifecycle?.removeObserver(this)
        owner = null
        visibility = GONE
        orbit.clearAnimation()
        super.onDetachedFromWindow()
    }
}
