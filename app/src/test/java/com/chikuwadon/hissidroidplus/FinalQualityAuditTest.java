package com.chikuwadon.hissidroidplus;
import org.junit.Test;
import static org.junit.Assert.*;
public class FinalQualityAuditTest {
    private String source(String file) throws Exception {
        return java.nio.file.Files.readString(java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus",file));
    }
    @Test public void sessionRevisionLivesWithCachedPagesAndRejectsStaleRequests() throws Exception {
        String a=source("ArchiveActivity.kt");
        assertTrue(a.contains("var kyodemoRevision = KyodemoCookieControl.revision()"));
        assertTrue(a.contains("state.kyodemoRevision != current"));
        assertTrue(a.contains("state.pages.clearKyodemo()"));
        assertTrue(a.contains("sessionRevision != KyodemoCookieControl.revision()"));
        ArchivePageCache c=new ArchivePageCache();
        ArchiveQuery q=new ArchiveQuery("test");
        ArchivePage page=new ArchivePage(java.util.Collections.emptyList(),0,1,false);
        c.put(ArchiveProvider.OTHER_KYODEMO,q,page);
        c.put(ArchiveProvider.EDGE_ARCHIVE,q,page);
        c.clearKyodemo();
        assertNull(c.get(ArchiveProvider.OTHER_KYODEMO,q,1));
        assertNotNull(c.get(ArchiveProvider.EDGE_ARCHIVE,q,1));
    }
    @Test public void settingsRefreshAndScopedSecureExpiry() throws Exception {
        assertTrue(source("HostedSections.kt").contains("content?.resume()"));
        assertTrue(source("SettingsActivity.kt").contains("refreshKyodemo?.invoke()"));
        assertTrue(source("KyodemoCookieControl.kt").contains("Secure; Path="));
        assertFalse(source("KyodemoCookieControl.kt").contains(".removeAllCookies("));
    }
}
