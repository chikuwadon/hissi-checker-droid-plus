package com.chikuwadon.hissidroidplus

internal object AnalysisSelectionMotion {
    const val DURATION = 360L
    fun interpolator() = android.view.animation.OvershootInterpolator(0.8f)
    fun start(context: android.app.Activity, selected: Boolean, update: (Float) -> Unit): android.animation.ValueAnimator? {
        update(1f)
        if (!selected || !AppSettings.tabAnimations(context) || !android.animation.ValueAnimator.areAnimatorsEnabled()) return null
        return android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DURATION
            interpolator = AnalysisSelectionMotion.interpolator()
            addUpdateListener { update(it.animatedValue as Float) }
            start()
        }
    }
}
