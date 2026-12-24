package com.chikuwadon.hissidroidplus

internal object PullDistance {
    fun fraction(dy: Float, slop: Int, density: Float) =
        ((dy - slop) / (88f * density)).coerceIn(0f, 1f)
}
