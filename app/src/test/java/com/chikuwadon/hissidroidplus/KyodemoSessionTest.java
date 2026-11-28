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
        assertFalse(browser.contains("FLAG_SECURE"));
        assertFalse(browser.contains("共有URLには利用者情報が含まれます"));
        assertTrue(browser.contains("setSingleLine(true)"));
        assertTrue(browser.contains("minHeight = dp(host, 48)"));
        assertTrue(browser.contains("visibility = View.GONE"));
        assertTrue(browser.contains("view.loadUrl(KyodemoSession.HOME)"));
        assertTrue(browser.contains("KyodemoSession.shouldRetryLink(number, result.count, result.retryable)"));
        String archive = java.nio.file.Files.readString(root.resolve("ArchiveActivity.kt"));
        assertFalse(archive.contains("kyodemoBrowser?.load"));
        assertTrue(archive.contains("KyodemoSession.unavailableMessage"));
        String cookies = java.nio.file.Files.readString(root.resolve("KyodemoCookieControl.kt"));
        assertFalse(cookies.contains(".removeAllCookies("));
        assertTrue(cookies.contains("Domain=kyodemo.net"));
        String settings = java.nio.file.Files.readString(root.resolve("SettingsActivity.kt"));
        assertTrue(settings.contains("KyodemoのCookieを削除"));
        assertTrue(settings.contains("KyodemoCookieControl.hasCookies(host)"));
        assertTrue(settings.contains("cookieRow.isEnabled = canDelete"));
        assertTrue(settings.contains("cookieRow.isClickable = canDelete"));
        assertTrue(settings.contains("アプリ終了後も検索結果を保持"));
        assertFalse(settings.contains("ID検索と過去ログ検索の直近の結果を端末内に保存"));
    }

    @Test public void retriesOnlyOneEmptySameOriginMenu() {
        assertTrue(KyodemoSession.shouldRetryLink(1,0,true));
        assertFalse(KyodemoSession.shouldRetryLink(2,0,true));
        assertFalse(KyodemoSession.shouldRetryLink(1,0,false));
        assertFalse(KyodemoSession.shouldRetryLink(1,22,true));
        assertTrue(KyodemoSession.isHome(KyodemoSession.HOME));
        assertTrue(KyodemoSession.isMenu(KyodemoSession.MENU + "/"));
        assertFalse(KyodemoSession.isMenu(KyodemoSession.MENU + "?s=secret"));
        assertFalse(KyodemoSession.isMenu("https://evil.example/sdemo/k/e_"));
    }
}
