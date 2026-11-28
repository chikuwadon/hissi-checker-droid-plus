package com.chikuwadon.hissidroidplus

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URI
import org.json.JSONTokener

class KyodemoArchiveFormatException(message: String, cause: Throwable) : IOException(message, cause)

/** Use one browser cookie jar for the entire app-owned session setup and search.
 * Never import another browser's data or inject a script assembled from external values. */
internal class KyodemoArchiveBrowserFallback(private val host: Activity) {
    private enum class Stage(val label: String) {
        HOME("トップ"), SHARE("セッション用URL取得"), APPLY("セッション初期化"),
        MENU("掲示板一覧の確認"), SEARCH("過去ログ検索")
    }
    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var callback: ((Result<String>) -> Unit)? = null
    @Volatile private var stage = Stage.HOME
    @Volatile private var ownShare: String? = null
    private var reading = false
    private var triedShareTab = false
    private var applyOutcome = "未確認"
    private var menuOutcome = "未確認"
    private var initialCookies: String? = null
    private fun diagnostics() = "初期化: " + applyOutcome + " / 板一覧: " + menuOutcome
    private val timeout = Runnable { fail("タイムアウト（" + stage.label + "）") }

    private fun finish(result: Result<String>) {
        val done = callback ?: return
        close()
        done(result)
    }
    private fun fail(message: String) = finish(Result.failure(IOException("Kyodemo / " + stage.label + ": " + message)))
    fun close() {
        callback = null
        handler.removeCallbacks(timeout)
        val view = web
        web = null
        ownShare = null
        initialCookies = null
        view?.stopLoading()
        view?.destroy()
    }

    fun load(url: String, done: (Result<String>) -> Unit) {
        callback = done
        val expected = runCatching { URI.create(url) }.getOrNull()
        if (expected == null || !allowed(url, url) || !matchesSearch(url, url)) {
            fail("検索条件が不正です")
            return
        }
        val boardCode = boardRoot(expected).trimEnd('/').substringAfterLast('/')
        val service = KyodemoOtherBoards.serviceFor(boardCode)
        if (service == null) { fail("掲示板が不正です"); return }
        val menuUrl = "https://www.kyodemo.net/sdemo/k/" + KyodemoOtherBoards.menuRoot(service)
        val needsMenu = service.root.startsWith("e_")
        fun setupPage(raw: String?): Boolean {
            if (raw == null || !KyodemoSession.validSetupUrl(raw)) return false
            return !KyodemoSession.validShareUrl(raw) || (stage == Stage.APPLY && raw == ownShare)
        }
        fun permitted(raw: String?): Boolean = when (stage) {
            Stage.HOME, Stage.SHARE, Stage.APPLY -> setupPage(raw)
            Stage.MENU -> isMenuRoute(raw, menuUrl)
            Stage.SEARCH -> allowed(raw, url) || isMenuRoute(raw, menuUrl)
        }
        fun navigate(view: WebView, next: Stage, target: String) {
            if (web !== view) return
            stage = next
            reading = false
            view.loadUrl(target)
        }
        fun html(view: WebView, consume: (String) -> Unit) {
            if (reading) return
            reading = true
            // Fixed script: never concatenate a URL, token, keyword, or other remote value.
            view.evaluateJavascript("(function(){var h=document.documentElement.outerHTML;return h.length<=4194304?h:null;})()") { raw ->
                if (web !== view) return@evaluateJavascript
                reading = false
                val body = runCatching {
                    if (raw == null || raw.length > 16 * 1024 * 1024) throw IOException()
                    val value = JSONTokener(raw).nextValue() as? String ?: throw IOException()
                    if (value.length > 4194304) throw IOException()
                    value
                }.getOrNull()
                if (body == null) fail("HTMLを取得できませんでした")
                else consume(body)
            }
        }
        try {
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
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (permitted(request.url.toString())) return false
                    if (request.isForMainFrame && web === view)
                        handler.post { if (web === view) fail("対象外のリダイレクト / " +
                            KyodemoSession.routeDiagnostic(request.url.toString())) }
                    return true
                }
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val raw = request.url.toString()
                    val permittedRequest = if (request.isForMainFrame) permitted(raw)
                        else ExternalUrlPolicy.isCheckerWebOrigin(raw)
                    return if (permittedRequest) null else WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                    if (web === view && request.isForMainFrame) fail("HTTP " + response.statusCode)
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (web === view && request.isForMainFrame) fail("通信エラー " + error.errorCode)
                }
                override fun onPageFinished(view: WebView, finishedUrl: String) {
                    if (web !== view || view.url != finishedUrl || reading) return
                    if (!permitted(finishedUrl)) {
                        fail("対象外のページ / " + KyodemoSession.routeDiagnostic(finishedUrl))
                        return
                    }
                    when (stage) {
                        Stage.HOME -> navigate(view, Stage.SHARE, KyodemoSession.SETTINGS_PAGE)
                        Stage.SHARE -> {
                            if (!KyodemoSession.isSettingsPage(finishedUrl)) {
                                fail("設定ページに到達できません / " + KyodemoSession.routeDiagnostic(finishedUrl))
                                return
                            }
                            html(view) { body ->
                                if (!KyodemoSession.isSettingsPage(view.url.orEmpty())) {
                                    fail("設定ページが変化しました")
                                    return@html
                                }
                                val own = KyodemoSession.ownShareUrl(body)
                                if (own.isEmpty()) {
                                    if (!triedShareTab) {
                                        triedShareTab = true
                                        navigate(view, Stage.SHARE, KyodemoSession.SHARE_PAGE)
                                    } else fail("自分のセッション用URLが見つかりません")
                                    return@html
                                }
                                ownShare = own
                                initialCookies = CookieManager.getInstance().getCookie(KyodemoSession.HOME)
                                navigate(view, Stage.APPLY, own)
                            }
                        }
                        Stage.APPLY -> {
                            // Chromium handles all Set-Cookie processing and redirects in
                            // this same WebView. Do not transfer a raw token to HttpTransport.
                            // A completed HTTP 200 at the app's own share URL may also
                            // set cookies. A changed address is not evidence of success,
                            // and an unchanged address is not evidence of failure.
                            val completion = KyodemoSession.applyCompletion(finishedUrl, ownShare.orEmpty())
                            if (completion == KyodemoSession.ApplyCompletion.REJECTED) {
                                fail("初期化ページが不正です")
                                return
                            }
                            applyOutcome = if (completion == KyodemoSession.ApplyCompletion.SAME_URL)
                                "同一URLで読込完了" else "読込後に画面遷移"
                            // Inspect only structural properties; never expose page text,
                            // cookie values, or a session identifier in diagnostics.
                            html(view) { body ->
                                if (KyodemoSession.applyCompletion(view.url.orEmpty(), ownShare.orEmpty()) ==
                                    KyodemoSession.ApplyCompletion.REJECTED) {
                                    fail("初期化ページが変化しました")
                                    return@html
                                }
                                val changed = initialCookies != CookieManager.getInstance().getCookie(KyodemoSession.HOME)
                                initialCookies = null
                                applyOutcome += " / Cookie変化=" + (if (changed) "あり" else "なし") +
                                    " / " + KyodemoSession.responseShape(body)
                                ownShare = null
                                CookieManager.getInstance().flush()
                                if (needsMenu) navigate(view, Stage.MENU, menuUrl)
                                else navigate(view, Stage.SEARCH, url)
                            }
                        }
                        Stage.MENU -> {
                            val current = URI.create(finishedUrl)
                            if (current.rawPath.trimEnd('/') == "/sdemo") {
                                menuOutcome = "トップに転送"
                                navigate(view, Stage.SEARCH, url)
                                return
                            }
                            html(view) { body ->
                                val menu = KyodemoOtherBoards.parse(service, service.root, body)
                                val hasBoard = menu.boards.any { it.code == boardCode }
                                menuOutcome = "取得板数=" + menu.boards.size +
                                    " / 対象板=" + (if (hasBoard) "あり" else "なし") +
                                    " / " + KyodemoSession.responseShape(body)
                                // Menu contents are advisory only. A missing listing is
                                // not a reason to suppress the actual search request.
                                navigate(view, Stage.SEARCH, url)
                            }
                        }
                        Stage.SEARCH -> {
                            if (!matchesSearch(finishedUrl, url)) {
                                fail("初期化後も検索条件が失われました（" + diagnostics() + "）"); return
                            }
                            html(view) { body ->
                                if (!matchesSearch(view.url, url)) { fail("検索条件が変化しました"); return@html }
                                CookieManager.getInstance().flush()
                                finish(Result.success(body))
                            }
                        }
                    }
                }
            }
            handler.postDelayed(timeout, 35000)
            view.loadUrl(KyodemoSession.HOME)
        } catch (_: RuntimeException) {
            fail("ブラウザ方式を開始できませんでした")
        }
    }

    companion object {
        private val pathPattern = Regex("^(/sdemo/b/[A-Za-z0-9_]{1,60})(?:/([0-9]+))?/?$")
        private fun boardRoot(uri: URI): String =
            pathPattern.matchEntire(uri.rawPath.orEmpty())?.groupValues?.get(1)?.plus("/").orEmpty()
        private fun pageNumber(uri: URI): Int {
            val m = pathPattern.matchEntire(uri.rawPath.orEmpty()) ?: return -1
            val raw = m.groupValues[2]
            if (raw.isEmpty()) return 1
            val offset = raw.toLongOrNull() ?: return -1
            if (offset < 1 || (offset - 1) % 50 != 0L) return -1
            return ((offset - 1) / 50 + 1).takeIf { it <= ArchiveRepository.MAX_PAGE }?.toInt() ?: -1
        }
        private fun fields(uri: URI): Map<String, String> = runCatching {
            uri.rawQuery.orEmpty().split('&').filter { '=' in it }.associate {
                it.substringBefore('=') to ArchiveExternalSearch.decodeKyodemoField(it.substringAfter('='))
            }
        }.getOrDefault(emptyMap())
        @JvmStatic fun isMenuRoute(raw: String?, menu: String): Boolean = runCatching {
            val uri = URI.create(raw.orEmpty())
            val target = URI.create(menu)
            ExternalUrlPolicy.isCheckerWebOrigin(raw) && uri.rawQuery == null && uri.rawFragment == null &&
                (uri.rawPath.trimEnd('/') == "/sdemo" ||
                    uri.rawPath.trimEnd('/') == target.rawPath.trimEnd('/'))
        }.getOrDefault(false)
        @JvmStatic fun allowed(raw: String?, requested: String): Boolean = runCatching {
            val uri = URI.create(raw.orEmpty())
            val expected = URI.create(requested)
            ExternalUrlPolicy.isCheckerWebOrigin(raw) && uri.rawFragment == null &&
                boardRoot(uri).isNotEmpty() && boardRoot(uri) == boardRoot(expected) &&
                pageNumber(uri) > 0 && (pageNumber(uri) == pageNumber(expected) || pageNumber(uri) == 1)
        }.getOrDefault(false)
        @JvmStatic fun matchesSearch(raw: String?, requested: String): Boolean = runCatching {
            if (!allowed(raw, requested)) return false
            val uri = URI.create(raw.orEmpty())
            val expected = URI.create(requested)
            val actual = fields(uri)
            val wanted = fields(expected)
            pageNumber(uri) == pageNumber(expected) && !wanted["k"].isNullOrEmpty() &&
                wanted.all { (key, value) -> actual[key].orEmpty() == value } &&
                actual.none { (key, value) -> key in setOf("bs","kt","fr","to","j","r","o1","o2","o3") &&
                    key !in wanted && value.isNotEmpty() && !(key == "j" && value == "1") }
        }.getOrDefault(false)
    }
}
