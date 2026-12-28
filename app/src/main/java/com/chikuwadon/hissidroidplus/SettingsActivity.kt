package com.chikuwadon.hissidroidplus

import androidx.core.content.edit
import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.SeekBar
import android.widget.Toast

/** Settings previously accessible only through the home overflow menu. */
class SettingsActivity : MainSectionActivity() {
    private var content: SettingsContent? = null
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val body = screen(null, MainNavigation.Destination.SETTINGS)
        content = SettingsContent(this).also { it.populate(body) }
    }
    override fun onResume() {
        super.onResume()
        content?.resume()
    }
    override fun onDestroy() {
        content = null
        super.onDestroy()
    }
}

/** One implementation for the hosted SettingsFragment and compatibility activity. */
internal class SettingsContent(host: Activity) : SectionContent(host) {
    private var refreshReader: (() -> Unit)? = null
    private var refreshKyodemo: (() -> Unit)? = null
    fun resume() { refreshKyodemo?.invoke(); refreshReader?.invoke() }
    fun populate(body: LinearLayout) = with(host) {
        caption(body, "外観")
        val themes = arrayOf(AppSettings.THEME_DARK, AppSettings.THEME_AMOLED, AppSettings.THEME_LIGHT, AppSettings.THEME_SYSTEM)
        val themeLabels = arrayOf("ダーク", "AMOLEDダーク", "ライト", "端末の設定に合わせる")
        val currentTheme = themes.indexOf(AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)).coerceAtLeast(0)
        row(body, settingValue("テーマ：" + themeLabels[currentTheme])) {
            ThemedMenu.choose(this, "テーマ", themeLabels, currentTheme) {
                if (it != currentTheme) {
                    AppSettings.prefs(this).edit { putString(AppSettings.THEME, themes[it]) }
                    recreate()
                }
            }
        }
        caption(body, "操作")
        val toggleTint = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(getColor(R.color.accent), getColor(R.color.text_secondary))
        )
        val animationLabel = "タブ切替アニメーション"
        val animationRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(12), 0, dp(4), 0)
            isFocusable = true
            contentDescription = animationLabel
            TouchFeedback.foreground(this)
        }
        val label = TextView(this).apply {
            text = animationLabel
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val checkbox = Expressive.check(this).apply {
            buttonTintList = toggleTint
            isChecked = AppSettings.tabAnimations(host)
            minimumWidth = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnCheckedChangeListener { _, enabled ->
                AppSettings.setTabAnimations(host, enabled)
            }
        }
        animationRow.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        animationRow.addView(checkbox, LinearLayout.LayoutParams(dp(40), dp(48)))
        animationRow.setOnClickListener { checkbox.isChecked = !checkbox.isChecked }
        animationRow.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = CheckBox::class.java.name
                info.isCheckable = true
                info.isChecked = checkbox.isChecked
            }
        }
        body.addView(animationRow, LinearLayout.LayoutParams(-1, -2))
        separator(body)
        val retainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(12), 0, dp(4), 0)
            isFocusable = true
            contentDescription = "アプリ終了後も検索結果を保持"
            TouchFeedback.foreground(this)
        }
        val retainLabel = TextView(this).apply {
            text = "アプリ終了後も検索結果を保持"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
        }
        val retain = Expressive.check(this).apply {
            buttonTintList = toggleTint
            isChecked = AppSettings.keepSearchResults(host)
            minimumWidth = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnCheckedChangeListener { _, enabled ->
                AppSettings.setKeepSearchResults(host, enabled)
                MainNavigation.refresh(host)
            }
        }
        retainRow.addView(retainLabel, LinearLayout.LayoutParams(0, -2, 1f))
        retainRow.addView(retain, LinearLayout.LayoutParams(dp(40), dp(48)))
        retainRow.setOnClickListener { retain.isChecked = !retain.isChecked }
        retainRow.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = CheckBox::class.java.name
                info.isCheckable = true
                info.isChecked = retain.isChecked
            }
        }
        body.addView(retainRow, LinearLayout.LayoutParams(-1, -2))
        separator(body)
        caption(body, "過去ログ検索")
        val placementLabels = arrayOf("画面上部", "画面下部")
        fun placementText(): String = "検索欄の位置：" + placementLabels[if (AppSettings.archiveSearchAtBottom(host)) 1 else 0]
        lateinit var placementRow: TextView
        placementRow = row(body, settingValue(placementText())) {
            ThemedMenu.choose(this, "検索欄の位置", placementLabels,
                if (AppSettings.archiveSearchAtBottom(host)) 1 else 0) { index ->
                AppSettings.setArchiveSearchAtBottom(host, index == 1)
                placementRow.text = settingValue(placementText())
            }
        }
        KyodemoCookieControl.initialize(host)
        fun linkLabel() = "ビュアデモ連携：" + if (KyodemoCookieControl.linked(host)) "連携済み" else "未連携"
        lateinit var linkRow: TextView
        lateinit var cookieRow: TextView
        fun updateKyodemoRows() {
            linkRow.text = settingValue(linkLabel())
            val idle = !KyodemoLinkDialog.isBusy()
            linkRow.isEnabled = idle
            val canDelete = idle && KyodemoCookieControl.hasCookies(host)
            cookieRow.isEnabled = canDelete
            cookieRow.isClickable = canDelete
            cookieRow.isFocusable = canDelete
            cookieRow.setTextColor(getColor(if (canDelete) R.color.text_primary else R.color.text_secondary))
            cookieRow.alpha = if (canDelete) 1f else 0.5f
        }
        linkRow = row(body, settingValue(linkLabel())) {
            KyodemoLinkDialog.show(host, ::updateKyodemoRows)
        }
        cookieRow = row(body, "ビュアデモのCookieを削除") {
            if (KyodemoLinkDialog.isBusy() || !KyodemoCookieControl.hasCookies(host)) {
                updateKyodemoRows()
            } else ThemedMenu.confirm(host, "ビュアデモのCookieを削除",
                "ビュアデモの利用者情報が初期化されます。連携状態や一部の掲示板へのアクセスが失われる場合があります。検索履歴やお気に入りは削除されません。",
                "削除", Runnable {
                    KyodemoLinkDialog.clear(host, ::updateKyodemoRows)
                })
        }
        refreshKyodemo = ::updateKyodemoRows
        updateKyodemoRows()
        body.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = updateKyodemoRows()
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
        caption(body, "ナビゲーションバー")
        for (destination in MainNavigation.configurable) {
            val navRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(52)
                setPadding(dp(12), 0, dp(4), 0)
                isFocusable = true
                contentDescription = destination.label
                TouchFeedback.foreground(this)
            }
            val navLabel = TextView(this).apply {
                text = destination.label
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val navCheck = Expressive.check(this).apply {
                buttonTintList = toggleTint
                isChecked = MainNavigation.isVisible(host, destination)
                minimumWidth = 0
                minimumHeight = 0
                setPadding(0, 0, 0, 0)
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setOnCheckedChangeListener { _, enabled ->
                    MainNavigation.setVisible(host, destination, enabled)
                    MainNavigation.refresh(host)
                }
            }
            navRow.addView(navLabel, LinearLayout.LayoutParams(0, -2, 1f))
            navRow.addView(navCheck, LinearLayout.LayoutParams(dp(40), dp(48)))
            navRow.setOnClickListener { navCheck.isChecked = !navCheck.isChecked }
            navRow.accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = CheckBox::class.java.name
                    info.isCheckable = true
                    info.isChecked = navCheck.isChecked
                }
            }
            body.addView(navRow, LinearLayout.LayoutParams(-1, -2))
            separator(body)
        }
        caption(body, "検索設定")
        val providerLabels = arrayOf("必死チェッカー（hissi.org）", "ビュアデモ（kyodemo.net）")
        fun providerIndex() = if (AppSettings.fiveChKyodemo(host)) 1 else 0
        fun providerTitle() = "5chの検索サービス：" + providerLabels[providerIndex()]
        lateinit var providerRow: TextView
        providerRow = row(body, settingValue(providerTitle())) {
            ThemedMenu.choose(this, "5chの検索サービス", providerLabels, providerIndex()) {
                AppSettings.setFiveChKyodemo(host, it == 1)
                providerRow.text = settingValue(providerTitle())
            }
        }
        caption(body, "外部アプリ連携")
        val readerLabels = arrayOf("毎回選択", "ChMateで開く", "Haiagaruで開く",
                "他のアプリで開く", "外部ブラウザで開く")
        fun readerTitle() = "スレの開き方：" + readerLabels[AppSettings.THREAD_MODES.indexOf(AppSettings.threadOpenMode(host))]
        lateinit var readerRow: TextView
        readerRow = row(body, settingValue(readerTitle())) {
            ThemedMenu.choose(this, "スレの開き方", readerLabels,
                AppSettings.THREAD_MODES.indexOf(AppSettings.threadOpenMode(this))) {
                AppSettings.setThreadOpenMode(this, AppSettings.THREAD_MODES[it])
                readerRow.text = settingValue(readerTitle())
            }
        }
        fun inboundTitle() = "リンクの開き方：" + if (AppSettings.standalone(host)) "単独アプリ" else "元の画面へ戻る"
        lateinit var inboundRow: TextView
        inboundRow = row(body, settingValue(inboundTitle())) {
            val labels = arrayOf("ChMate連携（元の画面へ戻る）", "単独アプリ（別タスクで開く）")
            ThemedMenu.choose(this, "リンクの開き方", labels, if (AppSettings.standalone(this)) 1 else 0) {
                AppSettings.prefs(this).edit {
                    putString(AppSettings.LINK_MODE, if (it == 1) AppSettings.MODE_STANDALONE else AppSettings.MODE_CONNECTED)
                }
                inboundRow.text = settingValue(inboundTitle())
            }
        }
        refreshReader = {
            if (readerRow.text.toString() != readerTitle()) readerRow.text = settingValue(readerTitle())
            if (inboundRow.text.toString() != inboundTitle()) inboundRow.text = settingValue(inboundTitle())
        }
        caption(body, "履歴管理")
        fun retentionControls(archive: Boolean) {
        val historyName = if (archive) "過去ログ履歴" else "ID履歴"
        fun readLimit() = if (archive) ArchiveHistory.limit(host) else SearchHistory.limit(host)
        var currentLimit = readLimit()
        var pendingLimit = currentLimit
        var saving = false
        val limitLabel = TextView(this).apply {
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(12), 0, 0, 0)
            fontFeatureSettings = "tnum"
        }
        val limitRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), dp(12), 0)
        }
        limitRow.addView(limitLabel, LinearLayout.LayoutParams(0, -2, 1f))
        val currentLabel = TextView(this).apply {
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(4), 0, 0, 0)
        }
        limitRow.addView(currentLabel, LinearLayout.LayoutParams(-2, -2))
        body.addView(limitRow, LinearLayout.LayoutParams(-1, -2))
        val slider = SeekBar(this).apply {
            max = HistoryRetention.LAST_PROGRESS
            progress = HistoryRetention.toProgress(currentLimit)
            progressTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.accent))
            thumbTintList = progressTintList
            contentDescription = historyName + "の保存件数"
        }
        body.addView(slider, LinearLayout.LayoutParams(-1, dp(48)))
        val applyLimit = ThemedMenu.formButton(this, "保存件数を適用").apply {
            foreground = null
            setBackgroundResource(R.drawable.action_background)
            setTextColor(getColor(R.color.on_accent))
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        body.addView(applyLimit, LinearLayout.LayoutParams(-1, dp(48)).apply {
            setMargins(dp(12), dp(6), dp(12), dp(12))
        })
        fun updateLimitUi() {
            currentLabel.text = settingValue(getString(R.string.saved_limit, HistoryRetention.label(currentLimit)))
            limitLabel.text = settingValue(getString(R.string.proposed_limit, historyName, HistoryRetention.label(pendingLimit)))
            applyLimit.isEnabled = !saving && pendingLimit != currentLimit
            applyLimit.alpha = if (applyLimit.isEnabled) 1f else 0.4f
            slider.isEnabled = !saving
        }
        applyLimit.setOnClickListener {
            if (saving || pendingLimit == currentLimit) return@setOnClickListener
            val requested = pendingLimit
            val apply = Runnable {
                saving = true
                updateLimitUi()
                val completed: (Boolean) -> Unit = { success ->
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        currentLimit = readLimit()
                        pendingLimit = currentLimit
                        saving = false
                        slider.progress = HistoryRetention.toProgress(currentLimit)
                        updateLimitUi()
                        Toast.makeText(this, if (success) "保存件数を更新しました" else "保存件数の更新に失敗しました", Toast.LENGTH_SHORT).show()
                    }
                }
                if (archive) ArchiveHistory.updateLimit(host, requested, completed)
                else SearchHistory.updateLimit(host, requested, completed)
            }
            if (HistoryRetention.reduced(currentLimit, requested)) {
                ThemedMenu.confirm(this, historyName + "の保存件数",
                    "上限を超える古い履歴は削除されます。お気に入りは削除されません。", "適用", apply)
            } else apply.run()
        }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                pendingLimit = HistoryRetention.fromProgress(progress)
                updateLimitUi()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
        updateLimitUi()
        }
        retentionControls(false)
        retentionControls(true)
        caption(body, "バックアップと復元")
        row(body, "バックアップを作成") { BackupActivity.open(host, false) }
        row(body, "バックアップをインポート") { BackupActivity.open(host, true) }
        caption(body, "アプリ情報")
        row(body, "このアプリについて") { ThemedMenu.showAbout(this) }
    }
}
