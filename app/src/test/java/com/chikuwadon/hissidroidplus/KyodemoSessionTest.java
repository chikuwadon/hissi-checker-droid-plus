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

    @Test public void settingsCaptureAndRedactedRedirectDiagnostics() {
        assertEquals("https://www.kyodemo.net/sdemo/c", KyodemoSession.SETTINGS_PAGE);
        assertTrue(KyodemoSession.isSettingsPage(KyodemoSession.SETTINGS_PAGE));
        assertTrue(KyodemoSession.validSetupUrl(KyodemoSession.SETTINGS_PAGE + "#tab"));
        assertTrue(KyodemoSession.validSetupUrl(KyodemoSession.SETTINGS_PAGE + "#tab-c-u"));
        assertTrue(KyodemoSession.validSetupUrl(KyodemoSession.SETTINGS_PAGE + "#copy"));
        assertFalse(KyodemoSession.validSetupUrl(KyodemoSession.SETTINGS_PAGE + "#unknown"));
        assertFalse(KyodemoSession.validSetupUrl(KyodemoSession.SETTINGS_PAGE + "?x=1"));
        assertFalse(KyodemoSession.validSetupUrl(SELF + "#copy"));
        assertFalse(KyodemoSession.isSettingsPage(KyodemoSession.HOME));
        assertEquals("/sdemo/c/s (クエリあり)", KyodemoSession.routeDiagnostic(SELF));
        assertEquals("/sdemo/c (フラグメントあり)", KyodemoSession.routeDiagnostic(KyodemoSession.SETTINGS_PAGE + "#tab-c-u"));
        assertEquals("未許可のパス", KyodemoSession.routeDiagnostic("https://www.kyodemo.net/secret_identifier"));
        assertEquals("別オリジンまたは不正なURL", KyodemoSession.routeDiagnostic("https://evil.example/sdemo/c"));
        assertEquals(SELF, KyodemoSession.ownShareUrl("<div id='tab-c-u'><textarea id='copy-url'>" + SELF + "</textarea></div>"));
    }

    @Test public void completedSelfShareDoesNotRequireRedirect() {
        assertEquals(KyodemoSession.ApplyCompletion.SAME_URL, KyodemoSession.applyCompletion(SELF, SELF));
        assertEquals(KyodemoSession.ApplyCompletion.RETURNED_TO_SITE, KyodemoSession.applyCompletion(KyodemoSession.HOME, SELF));
        assertEquals(KyodemoSession.ApplyCompletion.RETURNED_TO_SITE, KyodemoSession.applyCompletion(KyodemoSession.SETTINGS_PAGE, SELF));
        assertEquals(KyodemoSession.ApplyCompletion.REJECTED, KyodemoSession.applyCompletion(SELF.replace("synthetic_session_for_test_123", "different_session_for_test_123"), SELF));
        assertEquals(KyodemoSession.ApplyCompletion.REJECTED, KyodemoSession.applyCompletion("https://evil.example/sdemo/", SELF));
        assertEquals(KyodemoSession.ApplyCompletion.REJECTED, KyodemoSession.applyCompletion(KyodemoSession.HOME, ""));
    }
    @Test public void completionStillRequiresLiveBoardAndSearchValidation() throws Exception {
        String source = java.nio.file.Files.readString(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/KyodemoArchiveBrowserFallback.kt"));
        assertFalse(source.contains("セッション用URLの適用後に画面が遷移しません"));
        assertTrue(source.contains("KyodemoSession.applyCompletion(finishedUrl, ownShare.orEmpty())"));
        assertTrue(source.contains("if (needsMenu) navigate(view, Stage.MENU, menuUrl)"));
        assertTrue(source.contains("menu.boards.any { it.code == boardCode }"));
        assertTrue(source.contains("Menu contents are advisory only"));
        assertTrue(source.contains("KyodemoSession.responseShape(body)"));
        assertTrue(source.contains("if (!matchesSearch(finishedUrl, url))"));
    }

    @Test public void responseShapeDoesNotExposeSessionData() {
        String secret = "synthetic_private_value";
        String result = KyodemoSession.responseShape("<title>"+secret+"</title><form action='/"+secret+"'><input value='"+secret+"'></form><a href='/"+secret+"'>"+secret+"</a><meta http-equiv='refresh' content='0;url=/"+secret+"'><div id='k'><div class='d-buttons'></div></div>");
        assertTrue(result.contains("フォーム=1"));
        assertTrue(result.contains("リンク=1"));
        assertTrue(result.contains("自動転送=あり"));
        assertTrue(result.contains("板一覧要素=1"));
        assertFalse(result.contains(secret));
    }
}
