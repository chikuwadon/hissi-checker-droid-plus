package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class FinalQualityAuditTest {
    private fun source(file: String): String {
        return java.nio.file.Files.readString(java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus",file))
    }
    @Test fun sessionRevisionLivesWithCachedPagesAndRejectsStaleRequests() {
        val a = source("ArchiveActivity.kt")
        assertTrue(a.contains("var kyodemoRevision = KyodemoCookieControl.revision()"))
        assertTrue(a.contains("state.kyodemoRevision != current"))
        assertTrue(a.contains("state.pages.clearKyodemo()"))
        assertTrue(a.contains("sessionRevision != KyodemoCookieControl.revision()"))
        val c = ArchivePageCache()
        val q = ArchiveQuery("test")
        val page = ArchivePage(emptyList(),0,1,false)
        c.put(ArchiveProvider.OTHER_KYODEMO,q,page)
        c.put(ArchiveProvider.EDGE_ARCHIVE,q,page)
        c.clearKyodemo()
        assertNull(c.get(ArchiveProvider.OTHER_KYODEMO,q,1))
        assertNotNull(c.get(ArchiveProvider.EDGE_ARCHIVE,q,1))
    }
    @Test fun settingsRefreshAndScopedSecureExpiry() {
        assertTrue(source("HostedSections.kt").contains("content?.resume()"))
        assertTrue(source("SettingsActivity.kt").contains("refreshKyodemo?.invoke()"))
        assertTrue(source("KyodemoCookieControl.kt").contains("Secure; Path="))
        assertFalse(source("KyodemoCookieControl.kt").contains(".removeAllCookies("))
    }
    @Test fun cookieRevisionGuardsRestoreAndLinkResolutionAndChangesAtDeletionEnd() {
        val a = source("ArchiveActivity.kt")
        val restore = a.substring(a.indexOf("private fun restoreSavedPage()"), a.indexOf("private fun displayPage("))
        val link = a.substring(a.indexOf("private fun withOtherOriginal("), a.indexOf("private fun showCopyMenu("))
        assertTrue(restore.contains("sessionRevision == KyodemoCookieControl.revision()"))
        assertTrue(link.contains("if (sessionRevision != KyodemoCookieControl.revision()) return@runOnUiThread"))
        val c = source("KyodemoCookieControl.kt")
        assertTrue(c.contains("@Synchronized fun setLinked"))
        assertTrue(c.substring(c.indexOf("fun clear(context")).contains("} finally {"))
        assertTrue(c.substring(c.indexOf("} finally {", c.indexOf("fun clear(context"))).contains("generation.incrementAndGet()"))
    }

    @Test fun nativeAndWebFallbackUseOriginalSessionAtPublication() {
        val result = source("ResultActivity.kt")
        assertTrue(result.contains("repository.load(initial, verifyDate, transfer, sessionRevision)"))
        assertTrue(result.contains("loadEdgeWithWebView(outcome.reason, sessionRevision)"))
        assertTrue(result.contains("if (stopIfSessionChanged() || capturedUrl != view.url) return@runOnUiThread"))
        assertTrue(result.contains("EdgeSearchValidation.sameCheckerPage(request, capturedUrl)"))
        val repository = source("ResultRepository.kt")
        assertTrue(repository.contains("checkSession()\n            val resolved"))
        assertTrue(repository.contains("val parsed = resolved?.result ?: transport.load(target)\n            checkSession()"))
    }

}
