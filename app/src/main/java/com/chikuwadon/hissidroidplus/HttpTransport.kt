package com.chikuwadon.hissidroidplus

import android.webkit.CookieManager
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.regex.Pattern

/** Size-limited, origin-validated HTTP transport, only invoked from worker threads. */
object HttpTransport {
    private const val LIMIT = 4 * 1024 * 1024
    private val diagnostics = HttpRequestDiagnostics()
    private val finalUrl = ThreadLocal<String>()
    @JvmStatic fun lastFinalUrl(): String = finalUrl.get().orEmpty()
    @Volatile private var userAgent = ""
    private val CHARSET = Pattern.compile("(?i)charset\\s*=\\s*[\"' ]*([A-Za-z0-9_-]+)")

    private val TRANSPORT_PATTERN_1 = Regex("^/sdemo/b/[A-Za-z0-9_]{1,60}/(?:[0-9]+)?$")
    private val TRANSPORT_PATTERN_2 = Regex("^/sdemo/b/[A-Za-z0-9_]{1,60}$")
    private val TRANSPORT_PATTERN_3 = Regex("[\r\n]")
    private val TRANSPORT_PATTERN_4 = Regex("[\\r\\n]")
    private val TRANSPORT_PATTERN_5 = Regex("[^A-Za-z0-9_/.-]")
    private val ROUTE_KEYS = setOf("bs","kt","fr","to","k","j","r","rf","o1","o2","o3")

    interface CookieJar {
        fun read(url: String): String?
        fun save(url: String, cookie: String)
    }

    private val WEBVIEW_COOKIES: CookieJar = object : CookieJar {
        override fun read(url: String): String? = CookieManager.getInstance().getCookie(url)
        override fun save(url: String, cookie: String) {
            CookieManager.getInstance().setCookie(url, cookie)
        }
    }
    @Volatile private var cookieJar: CookieJar? = null

    /** Cookie bridge has no Activity reference and imports no external-app cookies. */
    @JvmStatic fun enableWebViewCookies() { cookieJar = WEBVIEW_COOKIES }

    @JvmStatic
    fun setUserAgent(ua: String?) {
        if (!ua.isNullOrBlank()) userAgent = ua
    }

    @JvmStatic
    fun lastDiagnostic(): String = diagnostics.get()

    @JvmStatic
    @Throws(IOException::class)
    fun get(url: String, charset: Charset): String = request(url, null, charset, 10_000, 15_000)

    /** Preserve the previously validated identity transport; collect timing only. */
    @JvmStatic
    @Throws(IOException::class)
    fun getForEdgeArchive(url: String, charset: Charset): String {
        val target = URL(url)
        require(target.protocol == "https" && target.host.equals("eddiarchive3rd.boy.jp", true) &&
            target.path == "/" && target.userInfo == null && target.port == -1)
        return request(url, null, charset, 10_000, 15_000, edgeArchiveTiming = true)
    }

    /** Use the device's real WebView UA for this provider only; no global UA change. */
    @JvmStatic
    @Throws(IOException::class)
    fun getForNuko(url: String, charset: Charset, browserUserAgent: String): String {
        val target = URL(url)
        require(target.protocol == "https" && target.host.equals("n2ch.net", true) && target.path == "/q/-/")
        return request(url, null, charset, 10_000, 15_000, browserUserAgent)
    }

    /** Use the real browser UA and app cookie jar only for scoped Kyodemo archive GETs. */
    @JvmStatic
    @Throws(IOException::class)
    fun getForKyodemoArchive(url: String, charset: Charset, browserUserAgent: String): String {
        val target = URL(url)
        require(target.protocol == "https" && target.host.equals("www.kyodemo.net", true) &&
            target.path.matches(TRANSPORT_PATTERN_1))
        return request(url, null, charset, 10_000, 15_000, browserUserAgent, true)
    }

    @JvmStatic
    @Throws(IOException::class)
    fun post(url: String, data: String, charset: Charset): String =
        request(url, data, charset, 10_000, 15_000)

    /** Short, bounded per-connection wait for checking a search candidate. */
    @JvmStatic
    @Throws(IOException::class)
    fun getForVerification(url: String, charset: Charset): String =
        request(url, null, charset, 3_000, 4_000)

    @Throws(IOException::class)
    private fun request(
        url: String, payload: String?, charset: Charset, connectMs: Int, readMs: Int,
        nukoUserAgent: String? = null, archiveNoCache: Boolean = false,
        edgeArchiveTiming: Boolean = false
    ): String {
        val started = System.nanoTime()
        diagnostics.set("HTTP応答未取得")
        finalUrl.remove()
        val redirectTrace = ArrayList<String>()
        val requestUserAgent = nukoUserAgent ?: userAgent
        val requestCookies = cookieJar
        val cookieRevision = KyodemoCookieControl.revision()
        var current = url
        var form = payload
        for (redirects in 0..3) {
            HttpResponseReader.checkInterrupted()
            val target = URL(current)
            validate(target)
            val connection = target.openConnection() as HttpURLConnection
            var stage = "headers"
            try {
                connection.connectTimeout = connectMs
                connection.readTimeout = readMs
                connection.instanceFollowRedirects = false
                if (archiveNoCache) {
                    connection.useCaches = false
                    connection.setRequestProperty("Cache-Control", "no-cache")
                }
                if (requestUserAgent.isNotEmpty()) connection.setRequestProperty("User-Agent", requestUserAgent)
                connection.setRequestProperty("Accept-Language", "ja-JP,ja;q=0.9,en-US;q=0.5")
                connection.setRequestProperty(
                    "Accept", "text/html,application/xhtml+xml,application/json;q=0.8,*/*;q=0.6"
                )
                connection.setRequestProperty("Accept-Encoding", "identity")
                val isKyodemo = target.host.equals("kyodemo.net", true) ||
                    target.host.equals("www.kyodemo.net", true)
                if (isKyodemo) {
                    val cookie = try {
                        KyodemoCookieControl.readIfCurrent(cookieRevision) {
                            requestCookies?.read(target.toExternalForm())
                        }
                    } catch (_: RuntimeException) { null }
                    if (!cookie.isNullOrEmpty()) connection.setRequestProperty("Cookie", cookie)
                    val boardPage = target.path.substringBeforeLast('/').takeIf {
                        it.matches(TRANSPORT_PATTERN_2)
                    }
                    connection.setRequestProperty("Referer", if (boardPage != null)
                        "https://www.kyodemo.net$boardPage/" else "https://www.kyodemo.net/sdemo/")
                }
                // Request properties must be read before outputStream connects a POST.
                val hadCookie = connection.getRequestProperty("Cookie") != null
                HttpResponseReader.checkInterrupted()
                if (isKyodemo) KyodemoCookieControl.requireCurrent(cookieRevision)
                if (form != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty(
                        "Content-Type", "application/x-www-form-urlencoded; charset=UTF-8"
                    )
                    connection.outputStream.use {
                        it.write(form.toByteArray(StandardCharsets.UTF_8))
                    }
                }
                val status = connection.responseCode
                val headersAt = System.nanoTime()
                finalUrl.set(target.toExternalForm())
                val contentType = connection.contentType
                diagnostics.set("HTTP=" + status + " / 形式=" +
                    (contentType?.replace(TRANSPORT_PATTERN_3, " ") ?: "未指定") +
                    " / リダイレクト=" + redirects + " / Cookie送信=" +
                    (if (hadCookie) "あり" else "なし") +
                    " / UA=" + (if (requestUserAgent.isNotEmpty()) "Android WebView" else "標準HTTP") +
                    (if (isKyodemo)
                        " / 最終経路=" + archiveRoute(target) +
                            (if (redirectTrace.isEmpty()) "" else " / 遷移=" + redirectTrace.joinToString(" → ")) else "") +
                    " / Content-Length=" + connection.contentLengthLong +
                    " / Content-Encoding=" + (connection.contentEncoding?.replace(TRANSPORT_PATTERN_4, " ") ?: "未指定"))
                if (isKyodemo) {
                    for ((header, values) in connection.headerFields) {
                        if (!header.equals("Set-Cookie", ignoreCase = true)) continue
                        for (value in values) {
                            try {
                                KyodemoCookieControl.saveIfCurrent(cookieRevision, target, value) {
                                    requestCookies?.save(target.toExternalForm(), value)
                                }
                            } catch (_: RuntimeException) {
                                // A cookie bridge failure must not hide a valid HTTP response.
                            }
                        }
                    }
                }
                if (status == 301 || status == 302 || status == 303 ||
                    status == 307 || status == 308
                ) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location")
                    val next = URL(target, location)
                    validate(next)
                    if (!sameProvider(target, next)) throw IOException("別サービスへのリダイレクトを拒否しました")
                    if (isKyodemo) KyodemoCookieControl.requireCurrent(cookieRevision)
                    if (form != null && (status == 307 || status == 308) &&
                        !samePostOrigin(target, next)) throw IOException("POSTリダイレクト先が不正です")
                    if (isKyodemo) redirectTrace.add(status.toString() + ":" + archiveRoute(next))
                    current = next.toExternalForm()
                    if (status == 301 || status == 302 || status == 303) form = null
                    continue
                }
                if (status != 200) throw IOException("HTTP " + status)
                if (connection.contentLengthLong > LIMIT) throw IOException("HTMLが大きすぎます")
                stage = "body"
                val data = connection.inputStream.use { input ->
                    HttpResponseReader.read(input, LIMIT, connection.contentLengthLong)
                }
                val bodyAt = System.nanoTime()
                stage = "decode"
                var chosen = charset
                val headerCharset = contentType?.let { CHARSET.matcher(it) }
                val hasHeaderCharset = headerCharset?.find() == true
                if (hasHeaderCharset) {
                    try { chosen = Charset.forName(headerCharset!!.group(1)) }
                    catch (_: Exception) { /* fall back to caller's encoding */ }
                } else {
                    val head = String(
                        data, 0, data.size.coerceAtMost(3072), StandardCharsets.ISO_8859_1
                    )
                    val match = CHARSET.matcher(head)
                    if (match.find()) {
                        try { chosen = Charset.forName(match.group(1)) }
                        catch (_: Exception) { /* keep selected encoding */ }
                    }
                }
                HttpResponseReader.checkInterrupted()
                var decoded = if (target.host.equals("n2ch.net", true)) {
                    NukoResponseDecoder.decode(data, chosen)
                } else {
                    HissiHtmlDecoder.decode(data, chosen, target.host.equals("hissi.org", true) ||
                        target.host.equals("www.hissi.org", true))
                }
                HttpResponseReader.checkInterrupted()
                diagnostics.set(diagnostics.get() + " / 文字コード=" + chosen.name() +
                    (if (decoded.startsWith(HissiHtmlDecoder.FALLBACK_MARKER))
                        "(Shift_JIS再判定)" else "") + " / 受信=" + data.size + "B")
                if (decoded.startsWith(HissiHtmlDecoder.FALLBACK_MARKER)) {
                    decoded = decoded.substring(HissiHtmlDecoder.FALLBACK_MARKER.length)
                }
                if (edgeArchiveTiming) android.util.Log.i("HissiArchiveTiming",
                    "EDGE_ARCHIVE headersMs=" + (headersAt - started) / 1_000_000 +
                        " bodyMs=" + (bodyAt - headersAt) / 1_000_000 +
                        " decodeMs=" + (System.nanoTime() - bodyAt) / 1_000_000 +
                        " gzip=false" +
                        " decodedBytes=" + data.size + " redirects=" + redirects)
                if (isKyodemo) KyodemoCookieControl.requireCurrent(cookieRevision)
                return decoded
            } catch (error: IOException) {
                diagnostics.set(diagnostics.get() + " / 通信失敗")
                if (edgeArchiveTiming) android.util.Log.w("HissiArchiveTiming",
                    "EDGE_ARCHIVE failedStage=" + stage +
                        " elapsedMs=" + (System.nanoTime() - started) / 1_000_000 +
                        " error=" + error.javaClass.simpleName)
                throw error
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Redirectが多すぎます")
    }

    /** Redacted diagnostics: no keyword, cookies, tokens, or raw query values. */
    private fun archiveRoute(target: URL): String {
        val path = target.path.take(120).replace(TRANSPORT_PATTERN_5, "?")
        val keys = target.query.orEmpty().split('&').map { it.substringBefore('=') }
            .filter { it in ROUTE_KEYS }.distinct()
        return target.host + path + (if (keys.isEmpty()) " (検索条件なし)" else " (" + keys.joinToString(",") + ")")
    }

    /** Redirects may use the provider's known alias, not another allowed service. */
    internal fun sameProvider(from: URL, to: URL): Boolean {
        fun group(host: String): String = when (val h = host.lowercase(java.util.Locale.ROOT)) {
            "www.kyodemo.net" -> "kyodemo.net"
            "www.hissi.org" -> "hissi.org"
            else -> h
        }
        return group(from.host) == group(to.host)
    }

    /** A method-preserving redirect must not transfer a form body to another origin. */
    internal fun samePostOrigin(from: URL, to: URL): Boolean =
        from.protocol.equals(to.protocol, true) && from.host.equals(to.host, true) &&
            (if (from.port == -1) from.defaultPort else from.port) ==
            (if (to.port == -1) to.defaultPort else to.port)

    /** Visible for reflection-backed allowlist tests, never allows arbitrary hosts. */
    @JvmStatic
    @Throws(IOException::class)
    fun validate(target: URL) {
        val host = target.host
        val proto = target.protocol
        if (target.userInfo != null || target.port != -1) throw IOException("不正なURLです")
        if ((host.equals("kyodemo.net", true) || host.equals("www.kyodemo.net", true)) &&
            proto == "https") return
        if ((host.equals("hissi.org", true) || host.equals("www.hissi.org", true)) &&
            (proto == "http" || proto == "https")) return
        if (host.equals("menu.5ch.io", true) && proto == "https") return
        if (host.equals("n2ch.net", true) && proto == "https" && target.path == "/q/-/") return
        if (host.equals("eddiarchive3rd.boy.jp", true) && proto == "https" && target.path == "/") return
        throw IOException("通信先が許可されていません")
    }
}
