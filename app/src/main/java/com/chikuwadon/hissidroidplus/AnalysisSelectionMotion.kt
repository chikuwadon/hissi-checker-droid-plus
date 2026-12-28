package com.chikuwadon.hissidroidplus

internal object AnalysisSelectionMotion {
    const val DURATION = 360L
    fun interpolator() = android.view.animation.OvershootInterpolator(0.8f)
}
