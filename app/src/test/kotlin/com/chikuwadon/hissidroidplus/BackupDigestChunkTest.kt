package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals
import java.security.MessageDigest

class BackupDigestChunkTest {
    @Test fun chunkedDigestMatchesOriginalUtf8Encoding() {
        val cases = listOf("", "日本語", "a".repeat(8191) + "😀" + "日本語".repeat(9000),
            "a".repeat(8191) + '\uD800' + "x", "a".repeat(8192) + '\uDC00',
            "x".repeat(1024 * 1024))
        for (value in cases) {
            val expected = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals(expected, BackupIntegrity.digest(value))
        }
    }
}
