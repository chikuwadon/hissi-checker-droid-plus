package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EdgeAnalysisLayoutTest {
    @Test fun rankFractionSurvivesMetricExtraction() {
        val pattern = java.util.regex.Pattern.compile("([^/:：\\n]{1,30})\\s*[:：]\\s*([SABCDEF][+-]?)(?=\\s|/|$)")
        val html = "<div id='wt'><div class='d-box'><h3>投稿診断</h3><div>文章力: A / 知性: S</div><div>総合順位: 1 / 757 (上位0.1%)</div></div></div>"
        val body = EdgeAnalysis.parse(html).sections.single().body
        assertEquals("総合順位: 1 / 757 (上位0.1%)", EdgeAnalysis.narrativeRemainder(body, pattern))
        assertEquals("総合順位: 25 / 1234 (上位2.0%)", EdgeAnalysis.narrativeRemainder("文章力: B / 総合順位: 25 / 1234 (上位2.0%)", pattern))
    }

    @Test fun detailsAreSeparatedAndAllSectionsPreserved(){
        val html ="<div id='toggle-w-tawindow'><div class='box d-box'>"+
            "<div class='title'>投稿診断</div><div><span>文章力:<b>B</b></span> / "+
            "<span>語彙力:<b>C</b></span><details class='rating-reason'><summary>ⓘ</summary>"+
            "<span class='details-c'>文章力：根拠の説明</span></details></div>"+
            "<div class='title'>投稿分類</div><div>感想:42% / 批判:11%</div>"+
            "<h3>将来追加された項目</h3><div>未知の形式でも全文を表示</div>"+
            "</div></div>"
        val x =EdgeAnalysis.parse(html)
        assertEquals(3,x.sections.size)
        assertEquals("投稿診断",x.sections.get(0).title)
        assertTrue(x.sections.get(0).body.contains("語彙力"))
        assertFalse(x.sections.get(0).body.contains("根拠の説明"))
        assertTrue(x.sections.get(0).notes.contains("根拠の説明"))
        assertTrue(x.sections.get(2).body.contains("全文を表示"))
    }
}
