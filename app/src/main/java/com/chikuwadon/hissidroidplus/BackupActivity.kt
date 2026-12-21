package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/** SAF grants a single user-selected URI. No storage permission or file-path conversion. */
class BackupActivity : CheckerActivity() {
    private var themeAtCreation: String? = null
    companion object {
        internal fun open(host: Activity, importing: Boolean) {
            host.startActivity(Intent(host, BackupActivity::class.java).putExtra("import", importing))
        }
    }
    internal class State : ViewModel() {
        var running = false
        var message = ""
        var preview: AppBackup.Snapshot? = null
        var restored = false
        var listener: (() -> Unit)? = null
        private val main = Handler(Looper.getMainLooper())
        fun <T> work(action: () -> T, done: (T) -> Unit = {}) {
            if (running) return
            running = true
            message = "処理中…"
            listener?.invoke()
            SearchHistory.runAsync {
                val outcome = runCatching(action)
                main.post {
                    running = false
                    message = if (outcome.isSuccess) "完了しました" else
                        outcome.exceptionOrNull()?.takeIf { it is IllegalStateException &&
                            it.message?.startsWith("復元") == true }?.message ?: "処理できませんでした。ファイルの形式・容量・アクセス権を確認してください"
                    if (outcome.isSuccess) done(outcome.getOrThrow())
                    listener?.invoke()
                }
            }
        }
    }

    private lateinit var state: State
    private lateinit var status: TextView
    private lateinit var exportButton: View
    private lateinit var importButton: View
    private lateinit var mergeButton: View
    private lateinit var replaceButton: View
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) export(uri)
    }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read(uri)
    }
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppSettings.themeContext(base))
    override fun onResume() {
        super.onResume()
        if (!isFinishing && themeAtCreation != AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)) {
            recreate()
            return
        }
    }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        themeAtCreation = AppSettings.prefs(this).getString(AppSettings.THEME, AppSettings.THEME_DARK)
        state = ViewModelProvider(this)[State::class.java]
        AppSettings.configureBars(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeColors.color(this@BackupActivity, R.color.surface))
        }
        val content = SectionContent(this)
        val body = content.build(root, "バックアップと復元")
        status = TextView(this).apply {
            textSize = 15f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(12, 12, 12, 24)
        }
        body.addView(status)
        exportButton = content.row(body, "バックアップを作成") { selectExport() }
        importButton = content.row(body, "バックアップをインポート") { importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        mergeButton = content.row(body, "統合して復元") { confirmRestore(true) }
        replaceButton = content.row(body, "上書きして復元") { confirmRestore(false) }
        content.row(body, "閉じる") { if (!state.running) finish() }
        setContentView(root)
        applyContentInsets(root)
        registerBackAction { if (!state.running) finish() }
        state.listener = ::render
        render()
        if (saved == null) {
            if (intent.getBooleanExtra("import", false)) importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            else selectExport()
        }
    }

    private fun selectExport() {
        exportFile.launch("HissiCheckerDroidPlus-backup-" + java.time.LocalDate.now() + ".json")
    }

    private fun export(uri: Uri) {
        val app = applicationContext
        state.work({
            require(uri.scheme == "content")
            requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { AppBackup.export(app, it) }
        })
    }

    private fun read(uri: Uri) {
        val app = applicationContext
        val model = state
        model.preview = null
        model.work({
            require(uri.scheme == "content")
            requireNotNull(app.contentResolver.openInputStream(uri)).use(AppBackup::read)
        }) { decoded -> model.preview = decoded }
    }

    private fun confirmRestore(merge: Boolean) {
        val snapshot = state.preview ?: return
        val description = if (merge)
            "既存の履歴・お気に入り・保存板と統合します。同じ設定や保存済み結果はバックアップ側を優先します。"
        else "設定・履歴・お気に入り・保存板・保存済み結果をバックアップの内容で置き換えます。"
        ThemedMenu.confirm(this, "バックアップの復元", description + "\nKyodemoの連携情報は変更しません。",
            "復元", Runnable {
                val app = applicationContext
                val model = state
                model.work({ AppBackup.restore(app, snapshot, merge) }) {
                    model.preview = null
                    model.restored = true
                }
            })
    }

    private fun render() {
        if (isFinishing || isDestroyed) return
        val preview = state.preview
        status.text = if (state.running || preview == null) state.message.ifBlank {
            "設定・履歴・お気に入り・保存した板・保存済み結果をJSONに保存できます。認証Cookieと一時キャッシュは含まれません。ファイルには検索内容が含まれるため、保管先に注意してください。"
        } else getString(R.string.backup_preview, preview.rows.values.sumOf { it.size })
        exportButton.isEnabled = !state.running
        importButton.isEnabled = !state.running
        for (button in listOf(mergeButton, replaceButton)) {
            button.visibility = if (preview == null) View.GONE else View.VISIBLE
            button.isEnabled = !state.running
        }
        if (state.restored) {
            // Recreate the app screen stack so stale UI state cannot overwrite imported values.
            startActivity(Intent(this, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }

    override fun onDestroy() {
        state.listener = null
        super.onDestroy()
    }
}
