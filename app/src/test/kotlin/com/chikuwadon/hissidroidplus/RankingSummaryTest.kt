package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class RankingSummaryTest {
    @Test fun parsesRankAndHourlyCountsFromSummary(){
        val html = StringBuilder("<h3>書き込み順位＆時間帯一覧</h3>8 位/6274 ID中 時間 ")
        for (i in 0 until 24) html.append(i).append(' ')
        html.append("Total 書き込み数 ")
        for (i in 0 until 24) html.append(if (i == 12) 7 else 0).append(' ')
        html.append("7 使用した名前一覧")
        val result = HissiAdapter.parse(html.toString(),"https://hissi.org/read.php/news/20260614/test.html")
        assertEquals("8位 / 6274 ID中",result.rank)
        assertNotNull(result.hourlyCounts)
        assertEquals(7,requireNotNull(result.hourlyCounts)[12])
        assertEquals(0,requireNotNull(result.hourlyCounts)[0])
    }
}
