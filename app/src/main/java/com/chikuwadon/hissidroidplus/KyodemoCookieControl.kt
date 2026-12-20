package com.chikuwadon.hissidroidplus

import androidx.core.content.edit
import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/** Only Kyodemo cookie scopes are recorded; values and share URLs are never stored here. */
object KyodemoCookieControl {
    private val generation = AtomicInteger()
    private var prefs: SharedPreferences? = null
    private val scopes = linkedSetOf("/", "/sdemo", "/sdemo/", "/sdemo/c", "/sdemo/c/",
        "/sdemo/c/s", "/sdemo/c/r", "/sdemo/k", "/sdemo/k/", "/sdemo/k/e_", "/sdemo/b", "/sdemo/b/", "/sdemo/r", "/sdemo/r/")
    private val namePattern = Regex("[A-Za-z0-9!#$%&'*+.^_\u0060|~-]{1,128}")
    private val pathPattern = Regex("/[A-Za-z0-9_./-]{0,180}")
    @JvmStatic fun revision(): Int = generation.get()
    @JvmStatic @Synchronized fun initialize(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("kyodemo_cookie_scopes", Context.MODE_PRIVATE)
        scopes.addAll(prefs?.getStringSet("paths", emptySet()).orEmpty().filter { pathPattern.matches(it) }.take(512))
    }
    private val hosts = listOf("www.kyodemo.net", "kyodemo.net")

    /** Use the same scopes as deletion; do not confuse other providers' cookies with Kyodemo. */
    @JvmStatic @Synchronized fun hasCookies(context: Context): Boolean {
        initialize(context)
        val manager = CookieManager.getInstance()
        return hosts.any { host -> scopes.any { path ->
            !manager.getCookie("https://" + host + path).isNullOrBlank()
        } }
    }

    @JvmStatic fun linked(context: Context): Boolean =
        AppSettings.prefs(context).getBoolean("kyodemo_linked", false) &&
            !CookieManager.getInstance().getCookie(KyodemoSession.HOME).isNullOrBlank()
    @JvmStatic @Synchronized fun setLinked(context: Context, value: Boolean) {
        AppSettings.prefs(context).edit { putBoolean("kyodemo_linked", value) }
        generation.incrementAndGet()
    }
    internal fun requireCurrent(revision: Int) {
        if (revision != generation.get()) throw KyodemoSessionChangedException()
    }

    @Synchronized internal fun readIfCurrent(revision: Int, read: () -> String?): String? {
        requireCurrent(revision)
        return read()
    }

    @JvmStatic @Synchronized fun saveIfCurrent(revision: Int, target: URL, header: String, save: () -> Unit) {
        if (revision != generation.get()) return
        val path = header.split(';').drop(1).firstOrNull { it.trim().startsWith("path=", true) }
            ?.trim()?.substringAfter('=') ?: target.path.substringBeforeLast('/').ifEmpty { "/" }
        if (pathPattern.matches(path) && scopes.size < 512 && scopes.add(path))
            prefs?.edit { putStringSet("paths", scopes.toSet()) }
        save()
    }
    @JvmStatic fun cookieNames(header: String?): Set<String> = header.orEmpty().split(';')
        .map { it.substringBefore('=').trim() }.filter { namePattern.matches(it) }.toSet()
    /** Android CookieManager cannot enumerate arbitrary cookie paths. Delete host-only and
     * domain cookies at the known roots plus paths observed in Set-Cookie; verify probes.
     * Never call removeAllCookies, which would erase unrelated services. */
    @JvmStatic @Synchronized fun clear(context: Context): Boolean {
        initialize(context)
        setLinked(context, false)
        try {
            val manager = CookieManager.getInstance()
            val paths = scopes.toList().sortedByDescending { it.length }
            for (host in hosts) for (path in paths) {
                val url = "https://" + host + path
                for (name in cookieNames(manager.getCookie(url))) {
                    val expired = name + "=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure; Path=" + path
                    manager.setCookie(url, expired)
                    manager.setCookie(url, expired + "; Domain=kyodemo.net")
                    if (host == "www.kyodemo.net") manager.setCookie(url, expired + "; Domain=www.kyodemo.net")
                }
            }
            manager.flush()
            return hosts.all { host -> paths.all { path ->
                manager.getCookie("https://" + host + path).isNullOrBlank()
            } }
        } finally {
            // Requests started during deletion must not repopulate the cleared jar.
            generation.incrementAndGet()
        }
    }
}

/** Never retry an old request against a newly linked or cleared session. */
internal class KyodemoSessionChangedException : java.io.IOException("Kyodemoの連携状態が変更されました。再度検索してください")
