package com.chikuwadon.hissidroidplus
import org.junit.Assert.*
import org.junit.Test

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
}
