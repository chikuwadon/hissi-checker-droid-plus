package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class AnalysisIsolationTest {
    @Test fun rootTopicLabelCannotConsumeFollowingSection() {
        val parsed = EdgeAnalysis.parse("""
            <div id="toggle-w-tawindow"><div class="box d-box">
            <h3>First</h3><div class="un-label">Standalone</div>
            <h3>Unknown section</h3><div>Preserved content</div>
            </div></div>
        """.trimIndent())
        assertEquals(listOf("First", "Unknown section"), parsed.sections.map { it.title })
        assertEquals("Standalone", parsed.sections.first().body)
        assertEquals("Preserved content", parsed.sections.last().body)
    }
    @Test fun nestedWrappersAndUnknownSectionsRemainSupported() {
        val parsed = EdgeAnalysis.parse("""
            <div id="toggle-w-tawindow"><div class="box d-box">
            <section><h3>New metric</h3><div>Value<br>Second line</div></section>
            <section><h4>Another metric</h4><div>Other value</div></section>
            </div></div>
        """.trimIndent())
        assertEquals(listOf("New metric", "Another metric"), parsed.sections.map { it.title })
        assertEquals("Value\nSecond line", parsed.sections.first().body)
        assertEquals("Other value", parsed.sections.last().body)
    }
}
