package com.chikuwadon.hissidroidplus;
import org.junit.Test;
import static org.junit.Assert.*;

public class KyodemoSessionTest {
    private static final String SELF = "https://www.kyodemo.net/sdemo/c/s?s=synthetic_session_for_test_123";
    @Test public void strictShareUrlAndLanding() {
        assertTrue(KyodemoSession.validShareUrl(SELF));
        assertEquals(SELF, KyodemoSession.shareUrl(KyodemoSession.shareToken(SELF)));
        for (String bad : new String[]{SELF+"&x=1", SELF+"#copy", SELF.replace("https:", "http:"),
            SELF.replace("www.kyodemo.net","www.kyodemo.net.evil.example"),
            SELF.replace("www.kyodemo.net","user@www.kyodemo.net"),SELF.replace("synthetic_session_for_test_123","short")}) {
            assertFalse(KyodemoSession.validShareUrl(bad));
        }
        assertTrue(KyodemoSession.allowedLanding(KyodemoSession.HOME));
        assertTrue(KyodemoSession.allowedLanding(KyodemoSession.SETTINGS_PAGE+"#tab-c-u"));
        assertFalse(KyodemoSession.allowedLanding(SELF));
        assertFalse(KyodemoSession.allowedLanding("https://evil.example/sdemo/"));
    }
    @Test public void affectedGroupsAndMessagesAreExplicit() {
        for (String board : new String[]{"e_p_vaporeon","e_o_poverty","e_j_vyoutuber2"})
            assertTrue(KyodemoSession.restrictedBoard(board));
        assertFalse(KyodemoSession.restrictedBoard("s_computer_45040"));
        assertFalse(KyodemoSession.restrictedBoard("e_e_liveedge"));
        assertTrue(KyodemoSession.unavailableMessage(false).contains("利用できる場合があります"));
        assertTrue(KyodemoSession.unavailableMessage(true).contains("再連携"));
    }
    @Test public void cookieNameParsingNeverReturnsValues() {
        assertEquals(java.util.Set.of("sid","pref"), KyodemoCookieControl.cookieNames("sid=secret; pref=private"));
        assertFalse(KyodemoCookieControl.cookieNames("sid=secret").contains("secret"));
        assertTrue(KyodemoCookieControl.cookieNames(null).isEmpty());
    }
    @Test public void manualOnlyAndScopedDeletion() throws Exception {
        java.nio.file.Path root = java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus");
        String browser = java.nio.file.Files.readString(root.resolve("KyodemoLinkDialog.kt"));
        assertTrue(browser.contains("KyodemoSession.shareToken(input.text.toString().trim())"));
        assertTrue(browser.contains("KyodemoOtherBoards.parse(it, it.root, html)"));
        assertFalse(browser.contains("evaluateJavascript(script)"));
        assertFalse(browser.contains("addJavascriptInterface"));
        assertTrue(browser.contains("FLAG_SECURE"));
        String archive = java.nio.file.Files.readString(root.resolve("ArchiveActivity.kt"));
        assertFalse(archive.contains("kyodemoBrowser?.load"));
        assertTrue(archive.contains("KyodemoSession.unavailableMessage"));
        String cookies = java.nio.file.Files.readString(root.resolve("KyodemoCookieControl.kt"));
        assertFalse(cookies.contains(".removeAllCookies("));
        assertTrue(cookies.contains("Domain=kyodemo.net"));
        String settings = java.nio.file.Files.readString(root.resolve("SettingsActivity.kt"));
        assertTrue(settings.contains("KyodemoのCookieを削除"));
        assertTrue(settings.contains("アプリ終了後も検索結果を保持"));
        assertFalse(settings.contains("ID検索と過去ログ検索の直近の結果を端末内に保存"));
    }
}
