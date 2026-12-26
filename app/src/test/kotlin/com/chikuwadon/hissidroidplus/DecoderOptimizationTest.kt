package com.chikuwadon.hissidroidplus

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets.UTF_8
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals

class DecoderOptimizationTest {
    @Test fun validUtf8IncludingLiteralReplacementIsPreserved() {
        for (value in listOf("", "日本語😀", "文字\uFFFD列", "ASCII")) {
            assertEquals(value, HissiHtmlDecoder.decode(value.toByteArray(UTF_8), UTF_8, true))
        }
    }
    @Test fun shiftJisFallbackIsPreserved() {
        val value = "日本語の検索結果"
        val bytes = value.toByteArray(Charset.forName("Shift_JIS"))
        assertEquals(HissiHtmlDecoder.FALLBACK_MARKER + value, HissiHtmlDecoder.decode(bytes, UTF_8, true))
    }
    @Test fun nukoDeclaredAndFallbackEncodings() {
        val value = "検索結果：１０件"
        for (charset in listOf(UTF_8, Charset.forName("windows-31j"), Charset.forName("EUC-JP"))) {
            assertEquals(value, NukoResponseDecoder.decode(value.toByteArray(charset), charset))
        }
        assertEquals(value, NukoResponseDecoder.decode(value.toByteArray(UTF_8), Charset.forName("EUC-JP")))
    }
}
