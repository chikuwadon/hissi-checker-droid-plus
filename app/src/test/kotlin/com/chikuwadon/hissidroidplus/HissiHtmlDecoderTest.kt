package com.chikuwadon.hissidroidplus
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class HissiHtmlDecoderTest {
    @Test fun mislabeledShiftJisCanBeRecovered(){
        val original = "<html>書き込みレス一覧 本文 テスト</html>"
        val shiftJis = original.toByteArray(Charset.forName("Shift_JIS"))
        val decoded = HissiHtmlDecoder.decode(shiftJis,StandardCharsets.UTF_8,true)
        assertTrue(decoded.endsWith(original))
        assertTrue(decoded.startsWith(HissiHtmlDecoder.FALLBACK_MARKER))
    }
    @Test fun validUtf8AndExistingReplacementStayUnchanged(){
        val original = "<html>書き込み�レス 本文</html>"
        val utf8 = original.toByteArray(StandardCharsets.UTF_8)
        assertEquals(original,HissiHtmlDecoder.decode(utf8,StandardCharsets.UTF_8,true))
        assertEquals(original,HissiHtmlDecoder.decode(utf8,StandardCharsets.UTF_8,false))
    }
}
