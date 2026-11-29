package com.chikuwadon.hissidroidplus

import org.junit.Test
import org.junit.Assert.*
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets

class ResultStateContractTest {
    private fun source(name: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name)), StandardCharsets.UTF_8)
    }

    @Test fun retainedModelKeepsPaginationWithoutActivityReferences() {
        val state =  ResultScreenState()
        val query =  CheckerQuery.hissi("news4vip", "20261126", "example")
        val result =  CheckerResult()
        result.posts.add(CheckerResult.Post("title", "name", "meta", "body", "link"))
        state.snapshot = ResultScreenState.Snapshot(query, result, 3, false, "ok")
        val snapshot = requireNotNull(state.snapshot)
        assertSame(query, snapshot.query)
        assertSame(result, snapshot.result)
        assertEquals(3, snapshot.nextPage)
        assertFalse(snapshot.noMorePages)
        val vm =  source("ResultScreenState.kt")
        assertFalse(vm.contains("import android.app.Activity"))
        assertFalse(vm.contains("import android.view."))
    }

    @Test fun restoreOnlySmallUiStateAndReuseModelBeforeNetwork() {
        val code =  source("ResultActivity.kt")
        assertTrue(code.contains("ViewModelProvider(this)[ResultScreenState::class.java]"))
        assertTrue(code.contains("val retained = if (state != null) screenState.snapshot else null"))
        val start =  code.indexOf("if (retained != null)")
        val end =  code.indexOf("status.text = if (initial.site", start)
        assertTrue(start >= 0 && end > start)
        val reuse =  code.substring(start, end)
        assertTrue(reuse.contains("result = retained.result"))
        assertTrue(reuse.contains("showTabContents(tab)"))
        assertTrue(reuse.contains("return"))
        assertFalse(reuse.contains("SearchHistory.record"))
        assertTrue(code.contains("outState.putIntArray(\"result_positions\", positions.copyOf())"))
        assertTrue(code.contains("outState.putIntArray(\"result_offsets\", offsets.copyOf())"))
        assertTrue(code.contains("restoreNavigationState(state)"))
        assertTrue(code.contains("if (MainNavigation.backToPrevious(this, MainNavigation.Destination.RESULT)) return"))
        assertTrue(code.contains("MainNavigation.exitFromResult(this)"))
        assertTrue(code.contains("state == null && routeStandaloneLinkToOwnTask()"))
    }
}
