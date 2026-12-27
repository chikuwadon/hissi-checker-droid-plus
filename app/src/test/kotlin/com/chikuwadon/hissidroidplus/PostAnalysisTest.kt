package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PostAnalysisTest {
    private fun post(meta: String, body: String, link: String = "") =
        CheckerResult.Post("thread", "author", meta, body, link)

    @Test fun validatesDatesAndSortsIntervalsAcrossMidnight() {
        val summary = PostAnalysis.analyze(listOf(
            post("2026/12/27(日) 00:00:10 ID:x", "same"),
            post("2026/12/26(土) 23:59:50 ID:x", "same"),
            post("2026/02/30 12:00:00 ID:x", "other")
        ))
        assertEquals(3, summary.acquired)
        assertEquals(2, summary.dated)
        assertEquals(1, summary.hourly[0])
        assertEquals(1, summary.hourly[23])
        assertEquals(20L, summary.shortestIntervalSeconds)
        assertEquals(20L, summary.longestIntervalSeconds)
        assertEquals(20.0, summary.averageIntervalSeconds)
        assertEquals(1, summary.duplicateBodies)
        assertEquals(3, summary.unknownThread)
    }

    @Test fun countsUnicodeAndAnchorsWithoutInventingMissingTimes() {
        val summary = PostAnalysis.analyze(listOf(post("unknown", "😀>>12")))
        assertEquals(5L, summary.characters)
        assertEquals(1L, summary.anchors)
        assertEquals(0, summary.dated)
        assertNull(summary.first)
        assertNull(summary.averageIntervalSeconds)
    }

    @Test fun computesBoundedWindowsAndMedianWithoutCountingMissingTime() {
        val data = listOf(
            post("2026/12/27 00:00:00", "a"),
            post("2026/12/27 00:00:00", "abc"),
            post("2026/12/27 00:05:00", "abc"),
            post("missing", ">>1 https://example.org")
        )
        val summary = PostAnalysis.analyze(data)
        assertEquals(150.0, summary.medianIntervalSeconds)
        assertEquals(3.0, summary.medianCharacters)
        assertEquals(listOf(2, 3, 3, 3), summary.maximumWindowCounts)
        assertEquals(3, summary.quarterHourCounts[0])
        assertEquals(1, summary.anchorPosts)
        assertEquals(1, summary.linkPosts)
        assertEquals(1L, summary.linkCount)
        assertEquals(4, summary.nonblankBodies)
    }

    @Test fun threadChartSeparatesKnownRemainderFromMissingAssociation() {
        assertEquals(listOf(2, 1, 1, 1, 1, 178, 0), PostAnalysis.threadSegments(listOf(2) + List(182) { 1 }, 0))
        assertEquals(listOf(3, 0, 0, 0, 0, 0, 2), PostAnalysis.threadSegments(listOf(3), 2))
        assertEquals(5, PostAnalysis.threadSegments(listOf(3), 2).sum())
    }

    @Test fun repeatedGroupsDistinguishExcessFromAllMatchingPostsAndKnownThreads() {
        val one = "https://egg.5ch.net/test/read.cgi/test/1234567890/1"
        val two = "https://egg.5ch.net/test/read.cgi/test/1234567891/2"
        val data = listOf(post("", "same", one), post("", "same", two),
            post("", "same"), post("", "different", one), post("", ""))
        val repeats = PostAnalysis.repeatedPosts(data)
        assertEquals(1, repeats.groupCount)
        assertEquals(3, repeats.repeatedPosts)
        assertEquals(1, repeats.crossThreadGroups)
        assertEquals(listOf(0, 1, 2), repeats.groups.single().indexes)
        assertEquals(2, PostAnalysis.analyze(data).duplicateBodies)
    }

    @Test fun similarPostsExcludeExactCopiesAndRespectCandidateBounds() {
        val body = "abcdefghijklmnopqrstuvwxyz0123456789"
        val data = listOf(post("", body), post("", body), post("", body + "x"),
            post("", "completely unrelated content here"), post("", "a".repeat(513)))
        val repeats = PostAnalysis.repeatedPosts(data)
        assertEquals(3, repeats.inspected)
        assertEquals(1, repeats.similar.size)
        assertEquals(0, repeats.similar.single().first)
        assertEquals(2, repeats.similar.single().second)
        assertTrue(repeats.similar.single().percent >= 80)
        assertTrue(repeats.limited)
    }

    @Test fun activitySessionsAndIntervalsHaveIndependentDenominators() {
        val times = listOf("2026-12-27T12:00:00", "2026-12-27T12:00:20",
            "2026-12-27T12:01:20", "2026-12-27T12:31:20")
            .mapIndexed { i, value -> PostAnalysis.TimelineEntry(i, java.time.LocalDateTime.parse(value)) }
        assertEquals(listOf(3, 1), PostAnalysis.sessions(times).map { it.size })
        assertEquals(listOf(1, 0, 1, 0, 1), PostAnalysis.intervalDistribution(times))
        assertEquals(0, PostAnalysis.intervalDistribution(emptyList()).sum())
    }

    @Test fun linkClassificationUsesParsedHostAndPath() {
        assertEquals(1, PostAnalysis.linkKind("https://i.example.org/a.JPG?x=2"))
        assertEquals(2, PostAnalysis.linkKind("https://video.twimg.com/a"))
        assertEquals(0, PostAnalysis.linkKind("https://youtube.com.evil.example/a"))
        assertEquals(3, PostAnalysis.linkKind("https://example.org/a.pdf"))
        assertEquals(4, PostAnalysis.linkKind("invalid"))
    }

    @Test fun emptyInputHasNoInventedStatistics() {
        val summary = PostAnalysis.analyze(emptyList())
        assertEquals(0, summary.acquired)
        assertEquals(0, summary.hourly.sum())
        assertNull(summary.shortestIntervalSeconds)
        assertTrue(summary.threadCounts.isEmpty())
    }

    @Test fun normalizedDuplicateCountsAndDomainAggregationRemainSeparate() {
        val data = listOf(post("2026/12/27 00:00:00", "a b"),
            post("2026/12/27 00:00:10", "a\nb"),
            post("2026/12/27 00:00:40", "https://example.org/a https://example.org/b"))
        val summary = PostAnalysis.analyze(data)
        assertEquals(0, summary.duplicateBodies)
        assertEquals(1, summary.normalizedDuplicateBodies)
        assertEquals(4L, summary.totalLines)
        assertEquals(3, summary.characterHistogram.sum())
        assertEquals(2, summary.linkDomains["example.org"])
        assertEquals(15.0, summary.firstIntervalQuartile)
        assertEquals(25.0, summary.thirdIntervalQuartile)
    }
}


