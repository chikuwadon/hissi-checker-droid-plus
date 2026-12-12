package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class ArchiveCleanupTest {
    private fun source(file: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + file), StandardCharsets.UTF_8)
    }

    @Test fun searchIsAlwaysNativeAndExplicitBrowserActionRemains() {
        val activity =  source("ArchiveActivity.kt")
        assertFalse(activity.contains("nativeSearch"))
        val start =  activity.indexOf("private fun startSearch()")
        val end =  activity.indexOf("private fun load(", start)
        assertTrue(start >= 0 && end > start)
        val search =  activity.substring(start, end)
        assertTrue(search.contains("load(query, 1, fresh = true)"))
        assertFalse(search.contains("BrowserLauncher"))
        assertTrue(activity.contains("BrowserLauncher.open(host, target)"))
        assertTrue(activity.contains("外部ブラウザ"))
        assertTrue(activity.contains("state.pages.get(requested, query, page)"))
        assertTrue(activity.contains("ArchiveKeywordHistory.record(host, query.keyword)"))
    }

    @Test fun bothKyodemoChoicesRequireBoardScopedParsing() {
        val parser =  source("ArchiveProviderParser.kt")
        val repository =  source("ArchiveRepository.kt")
        assertFalse(parser.contains("fun kyodemo(html:"))
        assertTrue(parser.contains("path.groupValues[1] != code"))
        assertTrue(repository.contains("ArchiveProvider.EDGE_KYODEMO -> ArchiveProviderParser.kyodemoEdge"))
        assertTrue(repository.contains("ArchiveProvider.FIVECH_KYODEMO -> ArchiveProviderParser.kyodemoBoard"))
    }
}
