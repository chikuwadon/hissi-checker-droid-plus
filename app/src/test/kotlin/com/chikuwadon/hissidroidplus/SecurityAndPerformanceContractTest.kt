package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.jupiter.api.Test

/** Network allowlist, lifecycle and list recycling invariants. */
class SecurityAndPerformanceContractTest {
    private fun checkAllowed(url: String, expected: Boolean) {
        val validate = HttpTransport::class.java.getDeclaredMethod("validate",URL::class.java)
        validate.isAccessible = true
        var accepted = true
        try{validate.invoke(null,URL(url)) }
        catch (error: InvocationTargetException){
            if(error.cause !is IOException)throw error
            accepted=false
        }
        assertEquals(expected,accepted, url)
    }
    @Test fun outboundHttpIsRestrictedToRequiredOrigins() {
        checkAllowed("https://www.kyodemo.net/sdemo/",true)
        checkAllowed("https://kyodemo.net/sdemo/",true)
        checkAllowed("http://hissi.org/read.php/android/20261024/id.html",true)
        checkAllowed("https://hissi.org/read.php/android/20261024/id.html",true)
        checkAllowed("https://menu.5ch.io/bbsmenu.json",true)
        checkAllowed("https://eddiarchive3rd.boy.jp/?keyword=Android",true)
        checkAllowed("https://n2ch.net/q/-/?q=Android",true)
        checkAllowed("http://n2ch.net/q/-/",false)
        checkAllowed("https://n2ch.net/r/-/android/1793641629/",false)
        checkAllowed("https://n2ch.net.evil.example/q/-/",false)
        checkAllowed("http://eddiarchive3rd.boy.jp/",false)
        checkAllowed("https://eddiarchive3rd.boy.jp/other",false)
        checkAllowed("https://eddiarchive3rd.boy.jp.evil.example/",false)
        checkAllowed("https://example.com/",false)
        checkAllowed("https://evilkyodemo.net/sdemo/",false)
        checkAllowed("https://kyodemo.net.evil.example/sdemo/",false)
        checkAllowed("http://kyodemo.net/sdemo/",false)
        checkAllowed("https://menu.5ch.io:444/bbsmenu.json",false)
        checkAllowed("https://user@hissi.org/read.php/a/",false)
        checkAllowed("file:///etc/passwd",false)
    }

    private fun code(filename: String): String {
        return String(Files.readAllBytes(Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/"+filename)),
            StandardCharsets.UTF_8)
    }
    @Test fun httpCookieBridgeDoesNotCaptureAnActivity() {
        val transport = code("HttpTransport.kt")
        assertTrue(transport.contains("private val WEBVIEW_COOKIES: CookieJar"))
        assertTrue(transport.contains("enableWebViewCookies()"))
        for (file in arrayOf("ResultActivity.kt")){
            val source = code(file)
            assertTrue(source.contains("HttpTransport.enableWebViewCookies()"))
            assertFalse(source.contains("HttpTransport.setCookieJar(new"))
        }
    }
    @Test fun historyAvoidsRecreatingRowsAndFavoriteReads() {
        val history = code("HistoryActivity.kt")
        assertTrue(history.contains("convert.tag is HistoryRow"))
        assertTrue(history.contains("favoriteUrls.contains(entry.url)"))
        assertTrue(history.contains("favoriteUrls.clear()"))
        assertTrue(history.contains("SearchHistory.screenSnapshot(host, requestedTab != 0, requestedFilter, requestedSort)"))
        assertTrue(code("SearchHistory.kt").contains("database.query(\"favorites\", arrayOf(\"url\")"))
        assertFalse(history.contains("SearchHistory.isFavorite(HistoryActivity.this,entry.url)"))
    }
    @Test fun postReadsRequestHeadersBeforeConnecting() {
        val transport =  code("HttpTransport.kt")
        val headerRead =  transport.indexOf("val hadCookie = connection.getRequestProperty")
        val output =  transport.indexOf("connection.outputStream.use")
        assertTrue(headerRead >= 0 && output > headerRead)
        assertEquals(1, transport.split(Regex("getRequestProperty")).size - 1)
    }
    @Test fun historySelectionDoesNotReloadOrSortStoredHistory() {
        val history =  code("HistoryActivity.kt")
        val start =  history.indexOf("private fun toggleSelection")
        val end =  history.indexOf("private fun confirmSelected", start)
        assertTrue(start >= 0 && end > start)
        val toggle =  history.substring(start, end)
        assertTrue(toggle.contains("updateSelectionUi()"))
        assertFalse(toggle.contains("refresh()"))
        assertFalse(history.contains("holder.root.background = RippleDrawable("))
    }
    @Test fun multitouchDoesNotTriggerResultTapOrLongPress() {
        val selectable =  code("SelectableResultTextView.kt")
        val start =  selectable.indexOf("MotionEvent.ACTION_POINTER_DOWN ->")
        val end =  selectable.indexOf("MotionEvent.ACTION_UP ->", start)
        assertTrue(start >= 0 && end > start)
        val pointer =  selectable.substring(start, end)
        assertTrue(pointer.contains("moved = true"))
        assertTrue(pointer.contains("clearPending()"))
    }
    @Test fun analysisHtmlParsingUsesWorkerAndDropsStaleResponses() {
        val source = code("EdgeAnalysisActivity.kt")
        assertTrue(source.contains("parserWorker.execute {"))
        assertTrue(source.contains("EdgeAnalysis.parse(html)"))
        assertTrue(source.contains("requestedCycle != cycle"))
        assertTrue(source.contains("parserWorker.shutdownNow()"))
    }
    @Test fun manifestDeclaresOnlyInternetPermission() {
        val manifest = String(Files.readAllBytes(Paths.get(
                "src/main/AndroidManifest.xml")),StandardCharsets.UTF_8)
        assertEquals(1,manifest.split(Regex("<uses-permission ")).size-1)
        assertTrue(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("android:debuggable=\"true\""))
    }
    @Test fun fallbackHtmlParsingDoesNotBlockMainThread() {
        val activity = code("ResultActivity.kt")
        assertTrue(activity.contains("worker.execute {"))
        assertTrue(activity.contains("EdgeAdapter.parse(html, request)"))
        assertTrue(activity.contains("parsing[0] = true"))
        assertTrue(activity.contains("json.length > 12 * 1024 * 1024"))
        assertTrue(activity.contains("runOnUiThread {"))
    }
    @Test fun postBodyRedirectsCannotCrossOriginsOrDowngradeTransport() {
        val from = URL("https://www.kyodemo.net/sdemo/")
        assertTrue(HttpTransport.samePostOrigin(from, URL("https://www.kyodemo.net/sdemo/b/android/")))
        assertFalse(HttpTransport.samePostOrigin(from, URL("https://kyodemo.net/sdemo/")))
        assertFalse(HttpTransport.samePostOrigin(from, URL("http://www.kyodemo.net/sdemo/")))
        assertFalse(HttpTransport.samePostOrigin(from, URL("https://www.kyodemo.net:8443/sdemo/")))
        assertFalse(HttpTransport.samePostOrigin(from, URL("https://menu.5ch.io/bbsmenu.json")))
        assertTrue(code("HttpTransport.kt").contains("!samePostOrigin(target, next)"))
    }

    @Test fun analysisInvalidatesPreviousCycleBeforeStartingSiteAction() {
        val a = code("EdgeAnalysisActivity.kt")
        val start = a.substring(a.indexOf("private fun startSiteAnalysis()"), a.indexOf("private fun showRefreshAvailable("))
        assertTrue(start.indexOf("cycle++") in 0 until start.indexOf("currentWeb.evaluateJavascript(script)"))
        assertTrue(start.contains("mark != cycle) return@evaluateJavascript"))
        val parserFailure = a.substringAfter("private fun inspectPage()").substringAfter("} catch (_: Exception) {").substringBefore("} catch (_: RejectedExecutionException)")
        val staleGuard = parserFailure.indexOf("if (requestedCycle != cycle) return@runOnUiThread")
        val activeGuard = parserFailure.indexOf("!started && !refreshInProgress")
        assertTrue(staleGuard >= 0 && activeGuard > staleGuard)
        assertTrue(a.contains("mark == cycle && checkingSite"))
        assertTrue(a.contains("showInitialRetry("))
        assertTrue(a.contains("web === view && !isFinishing && !isDestroyed && request.isForMainFrame"))
    }

    @Test fun redirectsCannotSwitchBetweenDifferentAllowedProviders() {
        val kyodemo = URL("https://www.kyodemo.net/sdemo/")
        assertTrue(HttpTransport.sameProvider(kyodemo, URL("https://kyodemo.net/sdemo/b/android/")))
        assertTrue(HttpTransport.sameProvider(URL("http://hissi.org/read.php/android/"), URL("https://www.hissi.org/read.php/android/")))
        for (other in listOf("https://menu.5ch.io/bbsmenu.json", "https://n2ch.net/q/-/", "https://eddiarchive3rd.boy.jp/", "https://hissi.org/")) {
            assertFalse(HttpTransport.sameProvider(kyodemo, URL(other)))
        }
        assertTrue(code("HttpTransport.kt").contains("if (!sameProvider(target, next)) throw IOException"))
    }

}

