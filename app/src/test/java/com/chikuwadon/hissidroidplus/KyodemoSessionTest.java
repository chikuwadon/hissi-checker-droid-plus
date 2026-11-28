package com.chikuwadon.hissidroidplus;

import org.junit.Test;
import static org.junit.Assert.*;

public class KyodemoSessionTest {
    private static final String SELF = "https://www.kyodemo.net/sdemo/c/s?s=synthetic_session_for_test_123";
    @Test public void extractsOnlyOwnShareFieldFromCapturedMarkupShape() {
        assertEquals(SELF, KyodemoSession.ownShareUrl("<form action='/sdemo/c/c?p=tb_u'><textarea id='copy-url' rows='2'>" + SELF + "</textarea></form>"));
        assertEquals("", KyodemoSession.ownShareUrl("<a href='"+SELF+"'>share</a>"));
        assertEquals("", KyodemoSession.ownShareUrl("<textarea id='copy-url'>"+SELF+"</textarea><textarea id='copy-url'>"+SELF+"</textarea>"));
        assertEquals("", KyodemoSession.ownShareUrl("<textarea id='copy-url'>https://evil.example/sdemo/c/s?s=synthetic_session_for_test_123</textarea>"));
    }
    @Test public void validatesOnlySameOriginSetupRoutes() {
        assertTrue(KyodemoSession.validShareUrl(SELF));
        assertTrue(KyodemoSession.validSetupUrl("https://www.kyodemo.net/sdemo/"));
        assertTrue(KyodemoSession.validSetupUrl("https://www.kyodemo.net/sdemo/c/r"));
        assertFalse(KyodemoSession.validSetupUrl("https://www.kyodemo.net/sdemo/b/e_p_vaporeon/"));
        assertFalse(KyodemoSession.validShareUrl(SELF+"&f=m"));
        assertFalse(KyodemoSession.validShareUrl(SELF+"#frag"));
        assertFalse(KyodemoSession.validShareUrl(SELF.replace("https:", "http:")));
        assertFalse(KyodemoSession.validShareUrl(SELF.replace("www.kyodemo.net", "www.kyodemo.net.evil.example")));
        assertFalse(KyodemoSession.validShareUrl(SELF.replace("www.kyodemo.net", "user@www.kyodemo.net")));
        assertFalse(KyodemoSession.validShareUrl(SELF.replace("synthetic_session_for_test_123", "short")));
    }
}
