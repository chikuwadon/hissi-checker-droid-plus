package com.chikuwadon.hissidroidplus

import android.content.Context
import android.util.TypedValue

/** Resolves shared surface tokens from the active app theme. */
internal object ThemeColors {
    fun color(context: Context, colorResource: Int): Int {
        val attribute = when (colorResource) {
            R.color.surface -> R.attr.hissiSurface
            R.color.panel -> R.attr.hissiPanel
            R.color.input_surface -> R.attr.hissiInputSurface
            R.color.button_surface -> R.attr.hissiButtonSurface
            R.color.divider -> R.attr.hissiDivider
            R.color.border -> R.attr.hissiBorder
            R.color.panel_pressed -> R.attr.hissiPanelPressed
            R.color.glass_top -> R.attr.hissiGlassTop
            R.color.glass_bottom -> R.attr.hissiGlassBottom
            else -> 0
        }
        if (attribute == 0) return context.getColor(colorResource)

        val value = TypedValue()
        if (!context.theme.resolveAttribute(attribute, value, true)) {
            return context.getColor(colorResource)
        }
        return if (value.resourceId != 0) context.getColor(value.resourceId) else value.data
    }
}
