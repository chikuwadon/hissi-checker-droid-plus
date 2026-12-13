package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class PostFormatterTest {
    private val post = CheckerResult.Post(
        "【専ブラ】5ちゃんねるブラウザ「ChMate」part269",
        "名無しさん＠お腹いっぱい。 (ﾜｯﾁｮｲ be0e-SUQD)[] : 2026/10/22(木) 18:05:17.70 ID:2BwK4lBW0",
        "991", "ゼロからと言うのが流行ってるだけで1からが正しいしわかりやすい",
        "http://egg.5ch.io/test/read.cgi/android/1784035194/991")

    @Test fun fullCopyResponseNumberFirstNoThread(){
        val value = PostFormatter.full(post)
        assertEquals("991 名無しさん＠お腹いっぱい。 (ﾜｯﾁｮｲ be0e-SUQD) 2026/10/22(木) 18:05:17.70 ID:2BwK4lBW0\n"
                +"ゼロからと言うのが流行ってるだけで1からが正しいしわかりやすい",value)
    }
    @Test fun titleAndUrlGoBeforeResponse(){
        val value = PostFormatter.withThread(post)
        assertTrue(value.startsWith(post.title+"\n"+post.link+"\n991 名無しさん＠お腹いっぱい。"))
        assertTrue(value.endsWith(post.body))
    }
    @Test fun appendingKeepsExistingTextWithoutDuplicates(){
        assertEquals("old\n\n"+PostFormatter.full(post),PostFormatter.append("old",PostFormatter.full(post)))
        assertEquals(PostFormatter.withThread(post),PostFormatter.append("",PostFormatter.withThread(post)))
    }
    @Test fun mailBracketsAndColonAreRemoved(){
        assertEquals("名無し sage 2026/10/22",PostFormatter.normalizedInfo("名無し [sage] ：2026/10/22"))
        assertEquals("名無し 2026/10/22",PostFormatter.normalizedInfo("名無し [] ：2026/10/22"))
        assertEquals("名無し 2026/10/22",PostFormatter.normalizedInfo("名無し  ：2026/10/22"))
    }
    @Test fun prefixedIdIsCopied(){assertEquals("ID:2BwK4lBW0",PostFormatter.id(post))}
    @Test fun edgeReferenceCountIsDisplayOnly(){
        val edge = CheckerResult.Post("スレッドA","エッヂの名無し",
                "506(1):エッヂの名無し 2026/10/23(金) 08:38:49.033 ID:3.43FEyAx 506(1):エッヂの名無し",
                ">>495\n本文","https://www.kyodemo.net/sdemo/r/e_e_liveedge/1790000000/506",1)
        val copy = PostFormatter.full(edge)
        assertEquals("506 エッヂの名無し 2026/10/23(金) 08:38:49.033 ID:3.43FEyAx\n>>495\n本文",copy)
        assertFalse(copy.contains("(1)"))
        assertEquals("ID:3.43FEyAx",PostFormatter.id(edge))
    }
    @Test fun edgeSageEmailIsPreserved(){
        val edge = CheckerResult.Post("スレ","エッヂの名無し",
            "331:エッヂの名無し [sage] 2026/10/23(金) 10:42:53.468 ID:3.43FEyAx",
            "本文","https://www.kyodemo.net/sdemo/r/e_e_liveedge/1790000000/331",0)
        assertEquals("331 エッヂの名無し sage 2026/10/23(金) 10:42:53.468 ID:3.43FEyAx\n本文",
                PostFormatter.full(edge))
    }

    @Test fun edgeCopiedPostUsesOriginalUrlAndKeepsResponseNumberAndBody() {
        val edge = CheckerResult.Post("スレ", "名無し", "42", "本文 https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/43",
            "https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/42")
        val expected = "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/42"
        assertEquals(expected, PostFormatter.threadLink(edge.link))
        assertEquals(edge.title + "\n" + expected + "\n" + PostFormatter.full(edge), PostFormatter.withThread(edge))
        assertTrue(PostFormatter.append("既存", PostFormatter.withThread(edge)).startsWith("既存\n\nスレ\n" + expected))
        assertTrue(PostFormatter.withThread(edge).endsWith(edge.body))
    }

    @Test fun threadCopyConvertsEdgeOnlyAndLeavesCheckerAndFivechUrlsIntact() {
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/",
            PostFormatter.threadLink("https://kyodemo.net/sdemo/r/e_e_liveedge/1792726415/"))
        assertEquals(post.link, PostFormatter.threadLink(post.link))
        val checker = "https://www.kyodemo.net/sdemo/b/e_e_liveedge/?bs=hi&k=id%3Aabc"
        assertEquals(checker, PostFormatter.threadLink(checker))
        val other = "https://www.kyodemo.net/sdemo/r/android/1792726415/"
        assertEquals(other, PostFormatter.threadLink(other))
        assertEquals("", PostFormatter.threadLink(""))
    }
}
