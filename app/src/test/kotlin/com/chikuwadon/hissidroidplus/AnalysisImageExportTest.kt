package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnalysisImageExportTest {
    @Test fun respectsPixelLimitAndLongArithmetic() {
        val cap = 24L * 1024 * 1024
        assertEquals(4096, AnalysisImageExport.pageHeight(1080, cap))
        val height = AnalysisImageExport.pageHeight(2000, cap)
        assertTrue(2000L * height * 4 <= cap)
        assertTrue(2000L * (height + 1) * 4 > cap)
        assertEquals(0, AnalysisImageExport.pageHeight(Int.MAX_VALUE, cap))
        assertEquals(0, AnalysisImageExport.pageHeight(0, cap))
    }
}
