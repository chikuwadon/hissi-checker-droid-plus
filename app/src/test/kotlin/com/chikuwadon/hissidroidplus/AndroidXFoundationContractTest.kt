package com.chikuwadon.hissidroidplus
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class AndroidXFoundationContractTest {
    private fun source(name: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name)), StandardCharsets.UTF_8)
    }
    @Test fun screensUseSharedLifecycleAndInsets() {
        val base = source("CheckerActivity.kt")
        assertTrue(base.contains("FragmentActivity()"))
        assertTrue(base.contains("onBackPressedDispatcher.addCallback(this"))
        assertTrue(base.contains("ViewCompat.setOnApplyWindowInsetsListener"))
        assertTrue(base.contains("if (Build.VERSION.SDK_INT < 30) return"))
        for (screen in arrayOf("HomeActivity.kt","ResultActivity.kt","HistoryActivity.kt","MainSectionActivity.kt","EdgeAnalysisActivity.kt")) {
            val s = source(screen)
            assertTrue(s.contains(": CheckerActivity()"), screen)
            assertTrue(s.contains("applyContentInsets("), screen)
            assertFalse(s.contains("onBackInvokedDispatcher.registerOnBackInvokedCallback"), screen)
        }
    }
    @Test fun historyViewModelIsIndependentOfActivityAndPreservesSelection() {
        val state = HistoryScreenState()
        state.selection = true
        state.chosen.add("test-url")
        state.sort = 2
        assertTrue(state.selection)
        assertTrue(state.chosen.contains("test-url"))
        assertEquals(2, state.sort)
        assertTrue(source("HistoryActivity.kt").contains("ViewModelProvider(this)[HistoryScreenState::class.java]"))
        assertFalse(source("HistoryScreenState.kt").contains("import android.app.Activity"))
    }
}
