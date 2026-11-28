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

    @Test public void shareNavigationReconstructsOnlyValidatedToken() {
        assertEquals(SELF, KyodemoSession.shareUrl(KyodemoSession.shareToken(SELF)));
        assertEquals("", KyodemoSession.shareToken(SELF + "&other=value"));
        assertThrows(IllegalArgumentException.class, () -> KyodemoSession.shareUrl("https://evil.example/"));
    }
    @Test public void fallbackUsesSameBrowserAndFixedJavascript() throws Exception {
        String source = java.nio.file.Files.readString(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/KyodemoArchiveBrowserFallback.kt"));
        assertTrue(source.contains("Stage.SHARE"));
        assertTrue(source.contains("Stage.APPLY"));
        assertTrue(source.contains("Stage.MENU"));
        assertTrue(source.contains("WebSettings.LOAD_NO_CACHE"));
        assertTrue(source.contains("CookieManager.getInstance().flush()"));
        assertFalse(source.contains("evaluateJavascript(script)"));
        assertFalse(source.contains("JSONObject.quote"));
        assertFalse(source.contains("addJavascriptInterface"));
        assertFalse(source.contains("HttpTransport.getForKyodemoSession"));
        String settings = java.nio.file.Files.readString(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/SettingsActivity.kt"));
        assertTrue(settings.contains("アプリ終了後も検索結果を保持"));
        assertFalse(settings.contains("ID検索と過去ログ検索の直近の結果を端末内に保存"));
        assertTrue(settings.contains("retainRow.addView(retain,"));
    }
}
