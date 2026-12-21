package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Shared lightweight shell for the new independent top-level screens. */
abstract class MainSectionActivity : CheckerActivity() {
    private var themeAtCreation: String? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppSettings.themeContext(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeAtCreation = AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing && themeAtCreation !=
            AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
            return
        }
        MainNavigation.refresh(this)
    }

    protected fun dp(n: Int) = MainNavigation.dp(this, n)

    protected fun screen(title: String?, destination: MainNavigation.Destination): LinearLayout {
        AppSettings.configureBars(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeColors.color(this@MainSectionActivity, R.color.surface))
        }
        val content = SectionContent(this)
        val body = content.build(root, title)
        MainNavigation.attach(this, root, destination)
        setContentView(root)
        applyContentInsets(root)
        return body
    }

}

/** Shared native Views for the standalone compatibility activities and hosted Fragments. */
internal open class SectionContent(protected val host: Activity) {
    protected fun dp(n: Int) = MainNavigation.dp(host, n)

    fun build(root: LinearLayout, title: String?): LinearLayout {
        val scroll = ScrollView(host).apply { isFillViewport = true }
        val body = LinearLayout(host).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(18))
        }
        if (title != null) root.addView(AppBar.title(host, title), LinearLayout.LayoutParams(-1, dp(56)))
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        return body
    }

    protected fun settingValue(label: String): CharSequence {
        val start = label.indexOf('：') + 1
        if (start <= 0 || start == label.length) return label
        return android.text.SpannableString(label).apply {
            setSpan(android.text.style.ForegroundColorSpan(host.getColor(R.color.accent)),
                start, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    fun row(body: LinearLayout, label: CharSequence, action: () -> Unit): TextView {
        val item = TextView(host).apply {
            text = label
            textSize = 15f
            setTextColor(host.getColor(R.color.text_primary))
            minHeight = dp(52)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isFocusable = true
            compoundDrawablePadding = dp(8)
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_setting_next, 0)
            TouchFeedback.foreground(this)
            setOnClickListener { action() }
        }
        body.addView(item, LinearLayout.LayoutParams(-1, -2))
        separator(body)
        return item
    }

    protected fun separator(body: LinearLayout) {
        val line = View(host).apply {
            setBackgroundColor(ThemeColors.color(host, R.color.divider))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        body.addView(line, LinearLayout.LayoutParams(-1,
            host.resources.getDimensionPixelSize(R.dimen.hairline)).apply {
            marginStart = dp(12)
            marginEnd = dp(12)
        })
    }

    fun caption(body: LinearLayout, label: String) {
        body.addView(TextView(host).apply {
            text = label
            textSize = 13f
            androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setLineSpacing(dp(2).toFloat(), 1f)
            setTextColor(host.getColor(R.color.text_secondary))
            setPadding(dp(12), dp(12), dp(12), dp(8))
        })
    }
}
