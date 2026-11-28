package com.chikuwadon.hissidroidplus;
import org.junit.Test;
import static org.junit.Assert.*;
public class EdgeArchiveTransportRegressionTest {
    @Test public void timingDoesNotAlterValidatedTransportOrRetry() throws Exception {
        String h=java.nio.file.Files.readString(java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus/HttpTransport.kt"));
        assertTrue(h.contains("connection.setRequestProperty(\"Accept-Encoding\", \"identity\")"));
        assertTrue(h.contains("return request(url, null, charset, 10_000, 15_000, edgeArchiveTiming = true)"));
        assertTrue(h.contains("EDGE_ARCHIVE failedStage="));
        assertFalse(h.contains("edgeArchiveCompression"));
        assertFalse(h.contains("readEncoded("));
        String r=java.nio.file.Files.readString(java.nio.file.Paths.get("src/main/java/com/chikuwadon/hissidroidplus/ArchiveRepository.kt"));
        assertTrue(r.contains("ArchiveProvider.EDGE_ARCHIVE -> HttpTransport.getForEdgeArchive(target, charset)"));
        assertTrue(r.contains("originalUrl = canonical"));
    }
}
