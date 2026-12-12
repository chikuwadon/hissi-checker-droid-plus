package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.List
import java.util.HashSet

class ExternalThreadAppsTest {
    @Test fun canonicalBeforeAlternates(){
        val target = "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/"
        val urls = ExternalThreadApps.urlVariants(target)
        assertEquals(target,urls.get(0))
        assertTrue(urls.contains("https://bbs.eddibb.cc/liveedge/1792741575"))
        assertTrue(urls.contains("http://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/"))
        assertEquals(4,urls.size)
        assertEquals(urls.size,HashSet(urls).size)
    }
    @Test fun responsePositionRetained(){
        val target = "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/555"
        val urls = ExternalThreadApps.urlVariants(target)
        assertEquals(target,urls.get(0))
        assertTrue(urls.contains("http://bbs.eddibb.cc/liveedge/1792741575/555"))
    }
}
