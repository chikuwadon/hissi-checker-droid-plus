package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EdgeAnalysisSiteStructureTest {
    @Test fun rankingAndTopicsFromSiteMarkupRemainSeparate() {
        val html = """
            <div id="toggle-w-tawindow"><div class="box d-box">
              <div class="title">投稿診断</div>
              <div class="rating"><span>文章力:<b>C</b></span></div>
              <div class="ranking">総合ランキング:<b>961</b> / 1,522 (上位63.1%)</div><br>
              <div class="title">周囲の反応</div>
              <div><span>好意的:<b>0%</b></span> / <span>中立的:<b>50%</b></span> /
                <span>否定的:<b>50%</b></span></div>
              <div class="title">投稿テーマ</div>
              <div><span class="un-label">話題A</span><br>説明A<br>
                <span class="un-label">話題B</span><br><b>説明B</b><br></div>
              <div class="title">ひとこと</div><div>補足</div>
            </div></div>
        """.trimIndent()
        val sections = EdgeAnalysis.parse(html).sections
        assertEquals(4, sections.size)
        assertEquals(EdgeAnalysis.Ranking("総合ランキング", "961", "1,522", "上位63.1%"), sections[0].rankings.single())
        assertFalse(sections[0].body.contains("961"))
        assertEquals(listOf(EdgeAnalysis.Topic("話題A", "説明A"), EdgeAnalysis.Topic("話題B", "説明B")), sections[2].topics)
        assertEquals("補足", sections[3].body)
    }

    @Test fun nestedHeadingsAndUnknownRankingFormatsRemainVisible() {
        val html = "<div id='wt'><div class='d-box'><article><h3>新項目</h3>" +
            "<div class='ranking'>順位は集計中</div></article></div></div>"
        val section = EdgeAnalysis.parse(html).sections.single()
        assertEquals("新項目", section.title)
        assertEquals("順位は集計中", section.body)
        assertTrue(section.rankings.isEmpty())
    }
    @Test fun emptyPreferredRootFallsBackToAlternateResult() {
        val html = "<div id='toggle-w-tawindow'></div><div id='wt'><div class='d-box'>" +
            "<h3>新項目</h3><div>説明</div></div></div>"
        assertEquals("説明", EdgeAnalysis.parse(html).sections.single().body)
    }

    @Test fun fullWidthRankingSeparatorIsRecognized() {
        val html = "<div id='wt'><h3>順位</h3><div class='ranking'>総合:1／10</div></div>"
        assertEquals("10", EdgeAnalysis.parse(html).sections.single().rankings.single().total)
    }
    @Test fun directTextAfterNestedHeadingIsPreserved() {
        val html = "<div id='wt'><article><h3>新項目</h3>直接の説明<div>補足</div></article></div>"
        val section = EdgeAnalysis.parse(html).sections.single()
        assertEquals("直接の説明\n補足", section.body)
    }

    @Test fun nestedDetailsAreNotDuplicated() {
        val html = "<div id='wt'><h3>新項目</h3><div><details><summary>外側</summary>" +
            "外側の説明<details><summary>内側</summary>内側の説明</details></details></div></div>"
        val section = EdgeAnalysis.parse(html).sections.single()
        assertEquals("外側の説明\n内側の説明", section.notes)
    }
}
