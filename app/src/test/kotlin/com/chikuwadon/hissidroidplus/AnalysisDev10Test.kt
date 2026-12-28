package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.File

class AnalysisDev10Test {
    @Test fun statusRowIsResolvedFromDetachedHeaderNotActivity() {
        val source=File("src/main/java/com/chikuwadon/hissidroidplus/ResultActivity.kt").readText()
        val restore=source.substringAfter("private fun restoreAnalysisReturn()").substringBefore("private fun sourcePostIndex")
        assertTrue(restore.contains("header.findViewById<View>(R.id.result_status_row)"))
        assertTrue(restore.indexOf("analysisPanel.removeAllViews()") < restore.indexOf("analysisPanel.addView(saved.dashboard.root"))
        assertFalse(restore.contains("\n        findViewById<View>(R.id.result_status_row)"))
    }
    @Test fun missingDatesDoNotGenerateTimeTopics() {
        val posts=listOf(CheckerResult.Post("thread","author","不明","草！",""))
        val s=PostAnalysis.analyze(posts)
        val d=PostAnalysis.Detail(emptyList(),emptyList(),emptyList(),false,emptyList())
        val topics=AnalysisTopics.build(s,d,posts)
        assertFalse(topics.any { it.category==1 })
        assertTrue(topics.any { it.label=="笑いの表現" && it.value=="100.0%" })
        assertEquals(topics.sortedByDescending { it.score },topics)
        assertEquals(emptyList<AnalysisTopics.Topic>(),AnalysisTopics.build(PostAnalysis.analyze(emptyList()),d,emptyList()))
    }
    @Test fun topicsPreserveLongGapAndPeakDenominator() {
        val posts=listOf(
            CheckerResult.Post("thread","author","2026/12/27 00:00:00","hello",""),
            CheckerResult.Post("thread","author","2026/12/27 00:00:08","hello",""),
            CheckerResult.Post("thread","author","2026/12/27 12:33:57","world",""),
            CheckerResult.Post("thread","author","unknown","world",""))
        val s=PostAnalysis.analyze(posts)
        val timeline=posts.mapIndexedNotNull { i,p -> PostAnalysis.parseTime(p.meta)?.let { PostAnalysis.TimelineEntry(i,it) } }
        val d=PostAnalysis.Detail(timeline,emptyList(),emptyList(),false,emptyList(),sessions=PostAnalysis.sessions(timeline))
        val topics=AnalysisTopics.build(s,d,posts)
        assertEquals("12時間33分49秒",topics.first{it.label=="最長の無投稿間隔"}.value)
        assertTrue(topics.first{it.label=="投稿ラッシュ"}.description.contains("66.7%"))
        assertEquals("8秒",topics.first{it.label=="最速投稿"}.value)
    }
}
