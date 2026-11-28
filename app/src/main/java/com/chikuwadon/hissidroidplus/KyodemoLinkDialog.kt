package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.Toast
import java.io.ByteArrayInputStream
import org.json.JSONTokener

/** Explicit, optional linking. A URL is never retained in preferences or written to logs. */
internal object KyodemoLinkDialog {
    private fun dp(host: Activity, value: Int) = MainNavigation.dp(host, value)
    private var busy = false
    fun isBusy(): Boolean = busy

    fun show(host: Activity, changed: () -> Unit) {
        if (busy || host.isFinishing || host.isDestroyed) return
        val panel = ThemedMenu.formPanel(host)
        panel.addView(ThemedMenu.formTitle(host, "Kyodemo連携"))
        panel.addView(ThemedMenu.formLabel(host, "Kyodemoの設定 → 共有URLでコピーしたURLを入力してください。利用者情報をアプリ内に引き継ぎます。"))
        val input = ThemedMenu.formInput(host, "").apply {
            hint = "共有URLを入力"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            isSaveEnabled = false
            setSingleLine(false)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 4
            gravity = android.view.Gravity.TOP or android.view.Gravity.START
            setPadding(dp(host, 12), dp(host, 10), dp(host, 12), dp(host, 10))
            minHeight = dp(host, 96)
        }
        panel.addView(input, LinearLayout.LayoutParams(-1, -2))
        panel.addView(ThemedMenu.formLabel(host, "共有URLには利用者情報が含まれます。他人に公開しないでください。"))
        val paste = ThemedMenu.formAction(host, "貼り付け")
        panel.addView(paste, LinearLayout.LayoutParams(-1, dp(host, 44)))
        paste.setOnClickListener {
            val clipboard = host.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val item = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
            val value = item?.text?.toString().orEmpty()
            if (value.length <= 256) input.setText(value)
        }
        val status = ThemedMenu.formLabel(host, "")
        panel.addView(status)
        val buttons = LinearLayout(host)
        val close = ThemedMenu.formAction(host, "閉じる")
        val apply = ThemedMenu.formAction(host, "連携する")
        buttons.addView(close, LinearLayout.LayoutParams(0, dp(host, 48), 1f))
        buttons.addView(apply, LinearLayout.LayoutParams(0, dp(host, 48), 1f))
        panel.addView(buttons)
        val dialog = ThemedMenu.showForm(host, panel)
        // Screenshots are allowed; the sensitive URL is erased on submission/dismissal.
        var browser: LinkBrowser? = null
        close.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener {
            input.setText("")
            browser?.close()
            if (browser != null) busy = false
            browser = null
        }
        apply.setOnClickListener {
            if (busy) return@setOnClickListener
            val token = KyodemoSession.shareToken(input.text.toString().trim())
            if (token.isEmpty()) {
                status.text = "Kyodemoの正しい共有URLを入力してください"
                return@setOnClickListener
            }
            busy = true
            input.setText("")
            input.isEnabled = false
            paste.isEnabled = false
            apply.isEnabled = false
            dialog.setCancelable(false)
            dialog.setCanceledOnTouchOutside(false)
            close.isEnabled = false
            status.text = "連携中…"
            KyodemoCookieControl.initialize(host)
            KyodemoCookieControl.setLinked(host, false)
            changed()
            fun attempt(number: Int) {
                browser = LinkBrowser(host)
                browser?.start(token) { result ->
                    browser = null
                    if (host.isFinishing || host.isDestroyed || !dialog.isShowing) {
                        busy = false
                        return@start
                    }
                    if (KyodemoSession.shouldRetryLink(number, result.count, result.retryable)) {
                        status.text = "連携状態を再確認中…"
                        attempt(number + 1)
                        return@start
                    }
                    val count = result.count
                busy = false
                KyodemoCookieControl.setLinked(host, count > 0)
                changed()
                status.text = if (count > 0) "連携しました（対象板 " + count + "板）"
                    else "連携を確認できませんでした。共有URLとKyodemoの利用状態を確認してください。"
                input.isEnabled = count <= 0
                paste.isEnabled = count <= 0
                apply.isEnabled = count <= 0
                close.isEnabled = true
                dialog.setCancelable(true)
                dialog.setCanceledOnTouchOutside(true)
                }
            }
            attempt(1)
        }
    }

    fun clear(host: Activity, changed: () -> Unit) {
        if (busy) return
        busy = true
        changed()
        Thread {
            val success = runCatching { KyodemoCookieControl.clear(host.applicationContext) }.getOrDefault(false)
            Handler(Looper.getMainLooper()).post {
                busy = false
                if (!host.isFinishing && !host.isDestroyed) {
                    changed()
                    Toast.makeText(host, if (success) "KyodemoのCookieを削除しました"
                        else "一部のCookieを削除できませんでした", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private data class LinkResult(val count: Int, val retryable: Boolean)

    private class LinkBrowser(private val host: Activity) {
        private val handler = Handler(Looper.getMainLooper())
        private var web: WebView? = null
        @Volatile private var share: String? = null
        @Volatile private var checkingMenu = false
        private var done: ((LinkResult) -> Unit)? = null
        @Volatile private var warming = true
        private var reading = false
        private val timeout = Runnable { finish(0) }

        fun close() {
            done = null
            share = null
            handler.removeCallbacks(timeout)
            val view = web
            web = null
            view?.stopLoading()
            view?.destroy()
        }
        private fun finish(count: Int, retryable: Boolean = false) {
            val callback = done ?: return
            close()
            callback(LinkResult(count, retryable))
        }
        private fun permitted(raw: String): Boolean =
            if (warming) KyodemoSession.allowedLanding(raw)
            else if (checkingMenu) KyodemoSession.isMenuOrHome(raw)
            else raw == share || KyodemoSession.allowedLanding(raw)

        fun start(token: String, callback: (LinkResult) -> Unit) {
            done = callback
            try {
                val target = KyodemoSession.shareUrl(token)
                share = target
                val view = WebView(host)
                web = view
                view.settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    safeBrowsingEnabled = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
                view.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (permitted(request.url.toString())) return false
                        if (request.isForMainFrame) handler.post { if (web === view) finish(0) }
                        return true
                    }
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val raw = request.url.toString()
                        val allowed = if (request.isForMainFrame) permitted(raw)
                            else ExternalUrlPolicy.isCheckerWebOrigin(raw)
                        return if (allowed) null else WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                        if (web === view && request.isForMainFrame) finish(0)
                    }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (web === view && request.isForMainFrame) finish(0)
                    }
                    override fun onPageFinished(view: WebView, url: String) {
                        if (web !== view || view.url != url || reading) return
                        if (!permitted(url)) { finish(0); return }
                        if (warming) {
                            if (!KyodemoSession.isHome(url)) { finish(0); return }
                            warming = false
                            val target = share ?: run { finish(0); return }
                            view.loadUrl(target)
                            return
                        }
                        if (!checkingMenu) {
                            share = null
                            CookieManager.getInstance().flush()
                            checkingMenu = true
                            view.loadUrl(KyodemoSession.MENU)
                            return
                        }
                        if (!KyodemoSession.isMenu(url)) { finish(0, retryable = true); return }
                        reading = true
                        view.evaluateJavascript("(function(){var h=document.documentElement.outerHTML;return h.length<=4194304?h:null;})()") { raw ->
                            if (web !== view) return@evaluateJavascript
                            val count = runCatching {
                                if (!KyodemoSession.isMenu(view.url.orEmpty()) || raw == null || raw.length > 16 * 1024 * 1024) 0
                                else {
                                    val html = JSONTokener(raw).nextValue() as? String ?: ""
                                    if (html.length > 4194304) 0 else KyodemoOtherBoards.services
                                        .filter { it.root in setOf("e_j_", "e_p_", "e_o_") }
                                        .sumOf { KyodemoOtherBoards.parse(it, it.root, html).boards.size }
                                }
                            }.getOrDefault(0)
                            CookieManager.getInstance().flush()
                            finish(count, retryable = count == 0 && KyodemoSession.isMenu(view.url.orEmpty()))
                        }
                    }
                }
                handler.postDelayed(timeout, 30000)
                view.loadUrl(KyodemoSession.HOME)
            } catch (_: RuntimeException) { finish(0) }
        }
    }
}
