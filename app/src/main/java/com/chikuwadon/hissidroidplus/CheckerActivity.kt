package com.chikuwadon.hissidroidplus

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

/** Shared AndroidX foundation. Existing native Views and task routing are retained. */
abstract class CheckerActivity : FragmentActivity() {
    internal val expressiveContext by lazy(LazyThreadSafetyMode.NONE) { Expressive.wrap(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (AppSettings.isAmoled(this)) {
            theme.applyStyle(R.style.HissiAmoledOverlay, true)
        }
        super.onCreate(savedInstanceState)
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (savedInstanceState == null && !isFinishing) {
            findViewById<android.view.ViewGroup>(android.R.id.content)?.getChildAt(0)?.let { Expressive.enter(it) }
        }
    }

    protected fun registerBackAction(action: () -> Unit) {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = action()
        })
    }

    protected fun applyContentInsets(root: View, resizeForIme: Boolean = false) {
        // Preserve platform fitting on API 26–29 in this migration.
        if (Build.VERSION.SDK_INT < 30) return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val left = root.paddingLeft
        val top = root.paddingTop
        val right = root.paddingRight
        val bottom = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = if (resizeForIme) insets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
            val archive = this is ArchiveActivity ||
                (this is HomeActivity && activeDestination == MainNavigation.Destination.ARCHIVE)
            if (resizeForIme) MainNavigation.setArchiveImeVisible(this,
                archive && AppSettings.archiveSearchAtBottom(this) && insets.isVisible(WindowInsetsCompat.Type.ime()))
            view.setPadding(left + bars.left, top + bars.top, right + bars.right,
                bottom + ImeInsets.bottom(bars.bottom, ime))
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)
    }
}
