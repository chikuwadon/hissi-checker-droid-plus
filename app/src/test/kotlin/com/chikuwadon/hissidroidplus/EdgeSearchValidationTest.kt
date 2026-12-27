package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EdgeSearchValidationTest {
    private val LINK = "https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/"
    private fun post(meta: String, body: String): CheckerResult.Post{
        return CheckerResult.Post("テストスレ","エッヂの名無し",meta,body,LINK)
    }
    @Test fun requestedDateAndIdMustBePresentInActualPostHeader(){
        val source = CheckerResult()
        source.reportedPostCount=4
        source.reportedThreadCount=2
        source.threads[LINK] = "テストスレ"
        source.posts.add(post("1 エッヂの名無し 2026/10/22(木) 22:09:00 ID:AbC123","別の日"))
        source.posts.add(post("2 エッヂの名無し 2026/10/23(金) 00:01:00 ID:Wrong","IDが違う"))
        source.posts.add(post("3 エッヂの名無し 2026/10/23(金) 10:05:33.451 ID:AbC123","一致"))
        source.posts.add(post("4 エッヂの名無し ID:AbC123","日付が不明"))
        val result = EdgeSearchValidation.matchingPosts(source,"20261023","AbC123")
        assertEquals(1,result.posts.size)
        assertEquals("一致",result.posts.get(0).body)
        assertEquals(-1,result.reportedPostCount)
        assertEquals(-1,result.reportedThreadCount)
        assertEquals(1,result.posts.size)
        assertEquals(1,result.threads.size)
        assertEquals(1,result.threads.size)
        assertEquals(1,result.names.size)
    }
    @Test fun wrongDayWithSameIdNeverCountsAsAHit(){
        val data = CheckerResult()
        data.posts.add(post("1 名無し 2026/10/22(木) 13:22:00 ID:SameID","今日ではない"))
        assertEquals(0,EdgeSearchValidation.matchingPosts(data,"20261024","SameID").posts.size)
    }
    @Test fun actualIdAndDateAreCaseSensitiveAndNotDerivedFromBody(){
        val data = CheckerResult()
        data.posts.add(post("2026/10/23 12:00:00 ID:AbC123",""))
        assertEquals(0,EdgeSearchValidation.matchingPosts(data,"20261023","abc123").posts.size)
        data.posts.add(post("2026/10/23 12:00:00","本文ID:AbC123"))
        assertEquals(1,EdgeSearchValidation.matchingPosts(data,"20261023","AbC123").posts.size)
    }
    @Test fun kyodemoStructuredPostDatesAreVerified(){
        val q = CheckerQuery.parseUrl(
            "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=AbC123&key=1792726415&date=20261023")
        val html = "<main><div class='box content'><h2><a href='"+LINK+"'>テスト</a></h2>"+
            "<div class='post'><div class='r-head'><a href='"+LINK+"9'>9</a>"+
            ":エッヂの名無し 2026/10/22(木) 22:01:00 ID:AbC123</div>古い投稿</div>"+
            "<div class='post'><div class='r-head'><a href='"+LINK+"10'>10</a>"+
            ":エッヂの名無し 2026/10/23(金) 08:00:00 ID:AbC123</div>当日投稿</div></div></main>"
        val parsed = EdgeAdapter.parse(html,q)
        assertEquals(2,parsed.posts.size)
        val filtered = EdgeSearchValidation.matchingPosts(parsed,q.date,q.id)
        assertEquals(1,filtered.posts.size)
        assertEquals("当日投稿",filtered.posts.get(0).body)
    }
    @Test fun numericDateComparisonPreservesSingleDigitMonthAndDay() {
        val p = CheckerResult.Post("thread", "name", "1 2026/2/3 08:00:00 ID:ABC", "body", "link")
        assertTrue(EdgeSearchValidation.matches(p, "20260203", "ABC"))
        assertFalse(EdgeSearchValidation.matches(p, "20260204", "ABC"))
        assertFalse(EdgeSearchValidation.matches(p, "202623", "ABC"))
        assertFalse(EdgeSearchValidation.matches(p, "20260203", "abc"))
    }

    @Test fun checkerPageIdentityIgnoresAliasesAndQueryOrderButNotSearchIdentity() {
        val q = CheckerQuery.parseUrl("https://www.kyodemo.net/sdemo/b/e_e_liveedge/?hi=ABC&key=1792726415&date=20261023")
        assertTrue(EdgeSearchValidation.sameCheckerPage(q, "https://kyodemo.net/sdemo/b/e_e_liveedge/?date=20261023&key=1792726415&hi=ABC#wt"))
        for (other in listOf(q.url.replace("ABC", "DEF"), q.url.replace("liveedge", "other"),
            q.url.replace("1792726415", "1792726416"), q.url.replace("20261023", "20261024"),
            "https://www.kyodemo.net/sdemo/", q.url.replace("www.kyodemo.net", "evil.example"))) {
            assertFalse(EdgeSearchValidation.sameCheckerPage(q, other), other)
        }
    }

}
