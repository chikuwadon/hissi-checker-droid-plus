package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView

/** Shared native analysis presentation; theme roles work in light, dark and AMOLED. */
internal object AnalysisUi {
    fun panel(context: Activity) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val inset = MainNavigation.dp(context, 12)
        val vertical = MainNavigation.dp(context, 10)
        setPadding(inset, vertical, inset, vertical)
        background = GradientDrawable().apply {
            setColor(ThemeColors.color(context, R.color.panel))
            cornerRadius = MainNavigation.dp(context, 20).toFloat()
            setStroke(MainNavigation.dp(context, 1), ThemeColors.color(context, R.color.divider))
        }
    }
    fun heading(context: Activity, value: String) = TextView(context).apply {
        text = value
        textSize = 16f
        setTextColor(context.getColor(R.color.accent))
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setPadding(0, 0, 0, MainNavigation.dp(context, 6))
        androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
    }
}
