package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EdgeThreadLinkTest {
    @Test fun convertsArchiveToOriginalThreadAndPost(){
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/42",
            EdgeThreadLink.original("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/42"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/",
            EdgeThreadLink.original("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/"))
    }
    @Test fun convertsShortEdgeUrlsToChMateFormat(){
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/",
            EdgeThreadLink.original("https://bbs.eddibb.cc/liveedge/1792741575"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/321",
            EdgeThreadLink.original("http://bbs.eddibb.cc/liveedge/1792741575/321"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/",
            EdgeThreadLink.original("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/321",
            EdgeThreadLink.original("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792741575/321"))
    }
    @Test fun leavesUnknownSourcesAlone(){
        val src = "https://evil.example/sdemo/r/e_e_liveedge/1792726415"
        assertEquals(src,EdgeThreadLink.original(src))
        assertEquals("https://www.kyodemo.net/sdemo/b/e_e_liveedge/",
          EdgeThreadLink.original("https://www.kyodemo.net/sdemo/b/e_e_liveedge/"))
    }
    @Test fun rejectsSpoofedOriginsSchemesAndEncodedPathSeparators() {
        val invalid = listOf(
            "https://evil.example/sdemo/r/e_e_liveedge/1792726415/3",
            "https://bbs.eddibb.cc.evil.example/test/read.cgi/liveedge/1792726415/3",
            "https://evil.example/?next=https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/",
            "ftp://bbs.eddibb.cc/liveedge/1792726415/3",
            "https://user@bbs.eddibb.cc/liveedge/1792726415/3",
            "https://bbs.eddibb.cc:443/liveedge/1792726415/3",
            "https://bbs.eddibb.cc/liveedge%2f1792726415/3",
            "https://bbs.eddibb.cc/liveedge/1792726415/3/extra"
        )
        for (url in invalid) {
            assertNull(EdgeThreadLink.parse(url), url)
            assertFalse(EdgeAdapter.isThreadLink(url), url)
            assertEquals(url, EdgeThreadLink.original(url))
            assertEquals("", EdgeSearchLink.checkerFromThread("liveedge", "20261023", "ABC", url))
        }
    }
    @Test fun acceptsKnownThreadAndResponseFormatsWithQueryOrFragment() {
        assertTrue(EdgeAdapter.isThreadLink("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792726415/42?x=1#r"))
        assertTrue(EdgeAdapter.isThreadLink("http://bbs.eddibb.cc/liveedge/1792726415"))
        assertEquals("42", EdgeThreadLink.parse("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792726415/42")?.response)
        assertNull(EdgeThreadLink.parse("https://bbs.eddibb.cc/liveedge/1792726415")?.response)
    }

}
