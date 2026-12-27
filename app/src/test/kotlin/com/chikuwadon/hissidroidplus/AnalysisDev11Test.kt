package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AnalysisDev11Test {
    @Test fun topicsAreDistinctAndUseRealDenominators() {
        val posts = (0..7).map { i ->
            CheckerResult.Post("thread $i","author","2026/12/27 00:0$i:00",
                if(i<2) "草！ >>1 https://example.org/a.jpg\nhello" else "text $i!",
                "https://egg.5ch.net/test/read.cgi/test/${1234567890+i}/1")
        }
        val s=PostAnalysis.analyze(posts)
        val timeline=posts.mapIndexed { i,p -> PostAnalysis.TimelineEntry(i,PostAnalysis.parseTime(p.meta)!!) }
        val d=PostAnalysis.Detail(timeline,emptyList(),emptyList(),false,emptyList(),
            wordPosts=listOf("hello" to 2),phrases=listOf("hello world" to 2),
            repeated=PostAnalysis.repeatedPosts(posts),uniqueUrls=1,linkKinds=listOf(0,2,0,0,0),
            repeatedUrls=1,crossThreadUrls=1,sessions=PostAnalysis.sessions(timeline),names=listOf("author" to 8))
        val topics=AnalysisTopics.build(s,d,posts)
        assertTrue(topics.size>=50, "candidate count: ${topics.size}")
        assertEquals(topics.size, topics.map { it.label }.distinct().size)
        fun value(label:String)=topics.single { it.label==label }.value
        assertEquals("25.0%",value("複数行投稿"))
        assertEquals("8件",value("単発スレッド"))
        assertEquals("100.0%",value("間隔: 1～5分未満"))
        assertEquals("1種類",value("スレッド横断URL"))
        assertEquals("25.0%",value("リンク共有率"))
        assertEquals(8,AnalysisTopics.highlights(topics).size)
        assertEquals(setOf(1,2,3,4),AnalysisTopics.highlights(topics).map { it.category }.toSet())
    }
    @Test fun stableCategoryIdsFollowVisualOrder() {
        assertEquals(listOf(0,5,1,2,3,4),AnalysisDashboard.CATEGORY_ORDER)
        assertEquals(AnalysisDashboard.CATEGORIES.indices.toSet(), AnalysisDashboard.CATEGORY_ORDER.toSet())
        assertEquals("トピックス", AnalysisDashboard.CATEGORIES[1])
        assertEquals(2,AnalysisDashboard.CATEGORY_ORDER.indexOf(1))
    }
}
