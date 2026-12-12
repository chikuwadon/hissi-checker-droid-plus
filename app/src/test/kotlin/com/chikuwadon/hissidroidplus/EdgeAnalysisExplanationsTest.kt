package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class EdgeAnalysisExplanationsTest {
    @Test fun attachesReasonToItsOwnMetricInsteadOfOneLargeParagraph(){
        val html ="<div id='toggle-w-tawindow'><div class='box d-box'>"+
          "<div class='title'>投稿診断</div><div>文章力:<b>C</b> / 語彙力:<b>B</b>"+
          "<details class='rating-reason'><summary>ⓘ</summary><span class='details-c'>"+
          "<span class='bx-label'>文章力</span><br><span>文章力の説明。</span><br>"+
          "<span class='bx-label'>語彙力</span><br><span>語彙力の説明。</span>"+
          "</span></details></div></div></div>"
        val result =EdgeAnalysis.parse(html)
        assertEquals(1,result.sections.size)
        val section =result.sections.get(0)
        assertEquals("文章力の説明。",section.explanations.get("文章力"))
        assertEquals("語彙力の説明。",section.explanations.get("語彙力"))
        assertFalse(section.notes.contains("文章力の説明。"))
    }
}
