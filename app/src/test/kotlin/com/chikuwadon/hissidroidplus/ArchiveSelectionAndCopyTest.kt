package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.nio.file.*
import java.nio.charset.StandardCharsets

class ArchiveSelectionAndCopyTest {
    private fun source(name: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name), StandardCharsets.UTF_8)
    }
    @Test fun selectionsRestoreByProviderNameAndValidateBoard() {
        assertEquals(ArchiveProvider.FIVECH_NUKO, ArchiveSelectionStore.parseProvider("FIVECH_NUKO"))
        assertEquals(ArchiveProvider.EDGE_ARCHIVE, ArchiveSelectionStore.parseProvider("invalid"))
        val restored =  ArchiveSelectionStore.restoreDraft("livegalileo", "なんでも実況G")
        assertEquals("livegalileo", restored.boardCode)
        assertEquals("なんでも実況G", restored.boardName)
        assertEquals("", restored.keyword)
        assertEquals("", ArchiveSelectionStore.restoreDraft("../bad", "bad").boardCode)
        assertEquals("", ArchiveSelectionStore.restoreDraft("", "").boardCode)
    }
    @Test fun allProviderCopyLinksUseCanonicalThreads() {
        val nuko =  "https://n2ch.net/r/-/livegalileo/1795102868/?guid=ON&rc=2"
        val kyodemo =  "https://www.kyodemo.net/sdemo/r/livegalileo/1795102868/"
        val address =  "https://nova.5ch.io/livegalileo/"
        val original =  "https://nova.5ch.io/test/read.cgi/livegalileo/1795102868/"
        assertEquals("livegalileo", ArchiveOriginalLink.boardCode(nuko))
        assertEquals("livegalileo", ArchiveOriginalLink.boardCode(kyodemo))
        assertEquals(original, ArchiveOriginalLink.nuko5ch(nuko, "livegalileo", address))
        assertEquals(original, ArchiveOriginalLink.kyodemo5ch(kyodemo, "livegalileo", address))
        assertEquals(nuko, ArchiveOriginalLink.nuko5ch(nuko, "livegalileo", "https://evil.example/livegalileo/"))
        assertEquals(nuko, ArchiveOriginalLink.nuko5ch(nuko, "livejupiter", "https://nova.5ch.io/livejupiter/"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1795102868/",
            ThreadOpener.validatedThreadUrl("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1795102868/"))
        assertEquals("", ThreadOpener.validated5chThreadUrl(nuko))
    }
    @Test fun uiPersistsImmediatelyAndNeverCopiesUnresolvedArchiveUrl() {
        val a =  source("ArchiveActivity.kt")
        assertTrue(a.contains("state.provider = ArchiveSelectionStore.provider(host)"))
        assertTrue(a.contains("ArchiveSelectionStore.draft(host, choice)"))
        assertEquals(2, a.split(Regex("ArchiveSelectionStore.save\\(host, state.provider, state.draft\\)")).size - 1)
        assertTrue(a.contains("val original = entry.originalUrl"))
        assertTrue(a.contains("元スレッドURLを確認できませんでした"))
        assertTrue(a.contains("2 -> original"))
        assertTrue(a.contains("entry.copy(originalUrl = original"))
        assertTrue(a.contains("ThreadOpener.open(host, original, false"))
        assertTrue(a.contains("検索サービスのページを外部ブラウザで開きますか？"))
        assertTrue(a.contains("検索サービスのページで開く"))
        assertTrue(a.contains("BrowserLauncher.open(host, target)"))
        assertTrue(a.contains("ArchiveOriginalLink.resolveOther(entry.url)"))
    }
    @Test fun nukoNativeUsesScopedRealBrowserUaAndReportsEmptyBody() {
        val a =  source("ArchiveActivity.kt")
        assertTrue(a.contains("WebSettings.getDefaultUserAgent(host)"))
        assertTrue(a.contains("ArchiveRepository.search(requested, query, page, browserUa)"))
        assertTrue(a.contains("Nuko native success"))
        assertTrue(a.contains("Nuko WebView success"))
        val h =  source("HttpTransport.kt")
        assertTrue(h.contains("val requestUserAgent = nukoUserAgent ?: userAgent"))
        assertTrue(h.contains("Content-Length="))
        assertTrue(h.contains("Content-Encoding="))
        val repo =  source("ArchiveRepository.kt")
        assertTrue(repo.contains("HttpTransport.getForNuko(target, charset, nukoUserAgent)"))
        assertTrue(repo.contains("html.isEmpty()"))
    }
    @Test fun nukoFallbackIsBoundedAndOnlyUsedForNativeParseFailure() {
        val a =  source("ArchiveActivity.kt")
        assertTrue(a.contains("failure is NukoPageFormatException"))
        assertTrue(a.contains("nukoBrowser?.close()"))
        val w =  source("NukoBrowserFallback.kt")
        assertTrue(w.contains("uri.rawPath == \"/q/-/\""))
        assertTrue(w.contains("handler.postDelayed(timeout, 20000)"))
        assertTrue(w.contains("allowFileAccess = false"))
        assertTrue(w.contains("allowContentAccess = false"))
        assertTrue(w.contains("setAcceptThirdPartyCookies(view, false)"))
        assertFalse(w.contains("addJavascriptInterface"))
        assertTrue(w.contains("request.isForMainFrame"))
        val e =  assertThrows(NukoPageFormatException::class.java) { ArchiveProviderParser.nuko("<form><input name='q'></form>", 1) }
        assertTrue(requireNotNull(e.message).contains("検索フォーム=true"))
        assertTrue(requireNotNull(e.message).contains("スレリンク=0"))
    }
}
