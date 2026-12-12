package com.chikuwadon.hissidroidplus

import android.content.Context
import android.util.AttributeSet
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths

/** Regression for the Android 16 crash in ChMate-launched ResultActivity. */
class HourlyChartInflationContractTest {
    @Test fun chartSupportsXmlInflationSignature() {
        assertNotNull(HourlyChartView::class.java.getConstructor(Context::class.java,AttributeSet::class.java))
        assertNotNull(HourlyChartView::class.java.getConstructor(Context::class.java,AttributeSet::class.java,Int::class.javaPrimitiveType!!))
    }
    @Test fun resultsLayoutInflatesChart() {
        val xml = String(Files.readAllBytes(Paths.get(
                "src/main/res/layout/activity_results.xml")),StandardCharsets.UTF_8)
        assertTrue(xml.contains("com.chikuwadon.hissidroidplus.HourlyChartView"))
    }
}
