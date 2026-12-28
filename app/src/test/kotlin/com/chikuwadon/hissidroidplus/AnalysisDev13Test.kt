package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class AnalysisDev13Test {
    private fun post(body: String, minute: String = "03", title: String = "対象") =
        CheckerResult.Post(title,"name","2026/12/27 12:$minute:00",body,"")

    @Test fun hourDrillDownPreservesQuarter() {
        val scope = PostKeywordFilter.Criteria(quarter = 48)
        val posts = listOf(post("a"),post("b","15"),post("c","59"))
        assertEquals(listOf(0),PostKeywordFilter.search(posts,scope.atHour(12)).map { it.sourceIndex })
        assertTrue(PostKeywordFilter.search(posts,scope.atHour(13)).isEmpty())
    }

    @Test fun exactLinkDrillDownKeepsOriginalFieldAndRanges() {
        val url = "https://example.org/1"
        val posts = listOf(post("$url $url"),post("${url}0"),post(url,title="別"),post("$url?x=1"))
        val scope = PostKeywordFilter.Criteria(text="対象",field=PostKeywordFilter.Field.TITLE)
        val hit = PostKeywordFilter.search(posts,scope.withUrl(url)).single()
        assertEquals(0,hit.sourceIndex)
        assertEquals(2,hit.body.size)
        assertEquals(1,hit.title.size)
        assertEquals(url,posts.first().body.substring(hit.body.last().start,hit.body.last().endExclusive))
        assertTrue(PostKeywordFilter.search(posts,scope.withUrl(url).withUrl("https://example.org/2")).isEmpty())
    }

    @Test fun webAddressesAreNotLaughterOrQuestionMarks() {
        val posts = listOf(post("https://www.example.org/?id=1"),post("草！"))
        val topics = AnalysisTopics.build(PostAnalysis.analyze(posts),
            PostAnalysis.Detail(emptyList(),emptyList(),emptyList(),false,emptyList()),posts)
        for (name in listOf("笑いの表現","感嘆・疑問表現"))
            assertEquals("50.0%",topics.single { it.label==name }.value)
    }

    @Test fun wordRefinementPreservesPriorWord() {
        val scope = PostKeywordFilter.Criteria().withWord("投稿").withWord("分析")
        assertEquals(setOf("投稿"),scope.priorWords)
        assertEquals("分析",scope.analysisWord)
    }
}
