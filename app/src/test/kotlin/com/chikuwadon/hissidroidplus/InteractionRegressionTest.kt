package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class InteractionRegressionTest {
    private fun source(name: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name), StandardCharsets.UTF_8)
    }

    @Test fun historyRejectsStaleRowAndDestructiveActionsDuringRefresh() {
        val h =  source("HistoryActivity.kt")
        assertTrue(h.contains("if (refreshing || position !in rows.indices) return@setOnItemClickListener"))
        assertTrue(h.contains("if (refreshing || position !in rows.indices) return@setOnItemLongClickListener true"))
        assertTrue(h.contains("if (refreshing || chosen.isEmpty()) return"))
        assertTrue(h.contains("private fun confirmClear() {\n        if (refreshing) return"))
        assertTrue(h.contains("holder.star.isEnabled = !refreshing && !pendingFavorites.containsKey(entry.url)"))
        assertTrue(h.contains("deleteSelected.isEnabled = !refreshing && chosen.isNotEmpty()"))
        assertTrue(h.contains("cancelSelection.setOnClickListener {\n            if (refreshing) return@setOnClickListener"))
    }

    @Test fun supersededHistoryRefreshesSkipReadsAndOnlyNewestResultUnlocksRows() {
        val h =  source("HistoryActivity.kt")
        assertTrue(h.contains("@Volatile private var refreshGeneration"))
        val start =  h.indexOf("private fun refresh()")
        val end =  h.indexOf("private fun changeFavorite(", start)
        assertTrue(start >= 0 && end > start)
        val refresh =  h.substring(start, end)
        assertTrue(refresh.contains("refreshing = true"))
        assertTrue(refresh.indexOf("if (generation != refreshGeneration) return@runAsync") < refresh.indexOf("SearchHistory.screenSnapshot"))
        assertTrue(refresh.contains("if (isFinishing || isDestroyed || generation != refreshGeneration) return@runOnUiThread\n                    refreshing = false"))
        assertTrue(refresh.contains("if (!isFinishing && !isDestroyed && generation == refreshGeneration) {\n                        refreshing = false"))
        assertTrue(refresh.contains("rows.clear()\n                        chosen.clear()\n                        favoriteUrls.clear()"))
    }

    @Test fun switchingToHomeAlsoDismissesOutgoingKeyboardBeforeHidingFragment() {
        val h =  source("HomeActivity.kt")
        val start =  h.indexOf("fun showDestination(")
        val end =  h.indexOf("override fun onSaveInstanceState", start)
        assertTrue(start >= 0 && end > start)
        val navigation =  h.substring(start, end)
        assertTrue(navigation.contains("if (target != activeDestination)"))
        val hide =  navigation.indexOf(".hideSoftInputFromWindow(")
        val commit =  navigation.indexOf("transaction.commitNow()")
        assertTrue(hide >= 0 && commit > hide)
        assertTrue(navigation.contains("ViewCompat.requestApplyInsets"))
        assertFalse(navigation.contains("if (target != MainNavigation.Destination.HOME)"))
    }

    @Test fun archiveBrowserActionIsGuardedWhileQueryIsLoading() {
        val a =  source("ArchiveActivity.kt")
        assertTrue(a.contains("browser.setOnClickListener {\n            if (loading || disposed) return@setOnClickListener"))
        assertTrue(a.contains("browser.isEnabled = !loading"))
        assertTrue(a.contains("BrowserLauncher.open(host, target)"))
    }
    @Test fun homeRequestsRejectCanceledAndSupersededCompletions() {
        val gate = HomeRequestGate()
        val first = gate.begin()
        assertTrue(gate.busy)
        gate.invalidate()
        assertFalse(gate.busy)
        val next = gate.begin()
        assertFalse(gate.finish(first))
        assertTrue(gate.busy)
        assertTrue(gate.finish(next))
        assertFalse(gate.busy)
        assertFalse(gate.finish(next))
        val last = gate.begin()
        gate.invalidate()
        assertFalse(gate.finish(last))
    }

    @Test fun homeWorkIsCanceledAtNavigationIntentAndStop() {
        val home = source("HomeActivity.kt")
        assertTrue(home.contains("pendingHomeWork?.cancel(true)"))
        assertTrue(home.contains("if (!homeRequests.finish(request)) return false"))
        assertTrue(home.contains("if (target != activeDestination) {\n            cancelHomeWork()"))
        assertTrue(home.contains("super.onNewIntent(newIntent)\n        cancelHomeWork()"))
        assertTrue(home.contains("override fun onStop() {\n        cancelHomeWork()"))
        val jobs = home.lineSequence().filter { "worker.submit" in it || "worker.execute" in it }.toList()
        assertEquals(5, jobs.size)
        assertTrue(jobs.all { it.trimStart().startsWith("pendingHomeWork = worker.submit") })
        val picker = home.substringAfter("private fun chooseKyodemoBoard(").substringBefore("private fun openEdgeDirect(")
        assertTrue(picker.contains("!completeHomeWork(request) || revision != KyodemoCookieControl.revision()"))
        assertFalse(home.contains("busy = false"))
    }

    @Test fun historyMutationLocksRowsUntilRefreshedEvenOnFailure() {
        val h = source("HistoryActivity.kt")
        val start = h.indexOf("private fun changeHistory(")
        val end = h.indexOf("private fun showHistoryFilter()", start)
        val mutation = h.substring(start, end)
        assertTrue(mutation.indexOf("refreshing = true") in 0 until mutation.indexOf("SearchHistory.runAsync"))
        assertTrue(mutation.contains("履歴の更新に失敗しました"))
        assertTrue(mutation.contains("Toast.LENGTH_SHORT).show()\n                        refresh()"))
        assertTrue(h.contains("screenState.filter = HistoryFilter(state?.getString"))
        assertTrue(h.contains("screenState.sort = state?.getInt"))
    }

    @Test fun archiveRowActionsRejectLoadingAndObsoleteMenuSelections() {
        val a = source("ArchiveActivity.kt")
        assertTrue(a.contains("list.setOnItemClickListener { _, _, position, _ ->\n            if (loading || disposed) return@setOnItemClickListener"))
        assertTrue(a.contains("list.setOnItemLongClickListener { _, _, position, _ ->\n            if (loading || disposed) return@setOnItemLongClickListener true"))
        val menu = a.substring(a.indexOf("private fun showCopyMenu("), a.indexOf("private fun showPageJump()"))
        assertTrue(menu.contains("val menuPage = state.result ?: return"))
        assertTrue(menu.contains("val menuGeneration = generation"))
        assertTrue(menu.contains("val menuProvider = state.provider"))
        assertTrue(menu.indexOf("state.result !== menuPage || state.provider != menuProvider) return@choose") in 0 until menu.indexOf("if (index == 4)"))
    }

    @Test fun historyMutationsInvalidateEarlierReadsAndObsoleteConfirmations() {
        val h = source("HistoryActivity.kt")
        val mutation = h.substring(h.indexOf("private fun changeHistory("), h.indexOf("private fun showHistoryFilter()"))
        assertTrue(mutation.indexOf("refreshGeneration++") in 0 until mutation.indexOf("SearchHistory.runAsync"))
        assertTrue(h.contains("refreshGeneration != confirmGeneration) return@Runnable"))
        assertTrue(h.contains("entry !in rows) return"))
        assertTrue(h.contains("if (screenState.archive != archive)"))
    }

}
