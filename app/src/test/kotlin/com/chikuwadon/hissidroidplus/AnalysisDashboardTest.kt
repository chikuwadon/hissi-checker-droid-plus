package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AnalysisDashboardTest {
    @Test fun formattingKeepsZeroDistinctFromUnknownAndUsesReadableIntervals() {
        assertEquals("不明", AnalysisFormat.duration(null))
        assertEquals("0秒", AnalysisFormat.duration(0))
        assertEquals("6分10秒", AnalysisFormat.duration(369.5))
        assertEquals("8時間18分24秒", AnalysisFormat.duration(29904))
        assertEquals("—", AnalysisFormat.percent(0, 0))
        assertEquals("43.6%", AnalysisFormat.percent(24, 55))
        assertEquals("0.0%", AnalysisFormat.percent(0, 55))
    }

    @Test fun wordNormalizationDropsParticlesAndNoiseWithoutNewDependencies() {
        for (token in listOf("は", "が", "ん", "a", "1", "です", "ない", "こと", "。", "でも", "だから", "やつ", "やら", "じゃ", "すぎ", "ちゃん", "ちょっと", "なが", "たん", "てる", "ちゃう", "やん"))
            assertNull(PostAnalysis.normalizeWord(token), token)
        assertEquals("www", PostAnalysis.normalizeWord("ＷＷＷＷ"))
        assertEquals("android", PostAnalysis.normalizeWord("Ａｎｄｒｏｉｄ"))
        assertEquals("分析", PostAnalysis.normalizeWord("分析"))
        assertEquals("草", PostAnalysis.normalizeWord("草"))
    }

    @Test fun cooccurrenceCountsSharedPostsRatherThanAdjacentTokens() {
        val index = mapOf("分析" to listOf(0, 2, 4), "投稿" to listOf(0, 1, 4), "草" to listOf(3))
        assertEquals(listOf(PostAnalysis.Cooccurrence("分析", "投稿", 2)),
            PostAnalysis.cooccurrences(index, listOf("分析", "投稿", "草")))
    }

    @Test fun histogramAndTemporalCountsRemainConsistentWithAcquiredCorpus() {
        val posts = listOf(
            CheckerResult.Post("a", "", "2026/12/27 12:00:00", "abc", ""),
            CheckerResult.Post("b", "", "2026/12/27 12:15:00", "abc", ""),
            CheckerResult.Post("c", "", "unknown", "分析", "")
        )
        val summary = PostAnalysis.analyze(posts)
        assertEquals(3, summary.characterHistogram.sum())
        assertEquals(2, summary.hourly.sum())
        assertEquals(2, summary.quarterHourCounts.sum())
        assertEquals(1, summary.duplicateBodies)
        assertEquals(1, summary.quarterHourCounts[48])
        assertEquals(1, summary.quarterHourCounts[49])
    }
}
