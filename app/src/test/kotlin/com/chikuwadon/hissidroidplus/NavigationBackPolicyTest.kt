package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets

class NavigationBackPolicyTest {
    private fun source(file: String): String {
        return String(Files.readAllBytes(Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/" + file)), StandardCharsets.UTF_8)
    }

    @Test fun connectedResultWithoutTabNavigationReturnsToCaller() {
        assertTrue(NavigationBackPolicy.exitConnectedResult(true, false, false))
        assertTrue(NavigationBackPolicy.exitConnectedResult(true, false, true))
    }

    @Test fun explicitPeerNavigationCanReturnToLiveHost() {
        assertFalse(NavigationBackPolicy.exitConnectedResult(true, true, true))
    }

    @Test fun staleNavigationAfterHostDestructionDoesNotReopenHome() {
        assertTrue(NavigationBackPolicy.exitConnectedResult(true, true, false))
    }

    @Test fun internalAndStandaloneResultsKeepTheirExistingBackRoute() {
        for (navigated in booleanArrayOf(false, true)) {
            for (host in booleanArrayOf(false, true)) {
                assertFalse(NavigationBackPolicy.exitConnectedResult(false, navigated, host))
            }
        }
    }

    @Test fun homeBackFinishesRetainedResultBeforeFinishingHome() {
        val nav =  source("MainNavigation.kt")
        val start =  nav.indexOf("fun exitFromHome(a: HomeActivity)")
        val end =  nav.indexOf("private fun result", start)
        assertTrue(start >= 0 && end > start)
        val exit =  nav.substring(start, end)
        assertTrue(exit.contains("val retained = result(a)"))
        assertTrue(exit.contains("results.remove(a.taskId)"))
        val result =  exit.indexOf("retained.finish()")
        val home =  exit.indexOf("a.finish()")
        assertTrue(result >= 0 && home > result)
        assertFalse(exit.contains("navigate("))
        assertFalse(exit.contains("finishAffinity("))
        assertFalse(exit.contains("finishAndRemoveTask("))
        val activity =  source("HomeActivity.kt")
        assertTrue(activity.contains("MainNavigation.registerHome(this)"))
        assertTrue(activity.contains("MainNavigation.unregisterHome(this)"))
        assertTrue(activity.contains("MainNavigation.exitFromHome(this@HomeActivity)"))
        assertTrue(activity.contains("(active as? HistoryFragment)?.handleBack() == true"))
        val resultActivity =  source("ResultActivity.kt")
        assertTrue(resultActivity.contains("MainNavigation.backToPrevious(this, MainNavigation.Destination.RESULT)"))
        assertTrue(resultActivity.contains("MainNavigation.exitFromResult(this)"))
        assertFalse(resultActivity.contains("NavigationBackPolicy.exitConnectedResult("))
        assertTrue(nav.contains("fun exitFromResult(a: ResultActivity)"))
    }

    @Test fun backTraversesActualTabVisitsWithoutAddingReturnVisits() {
        val history =  TabHistory()
        val home =  MainNavigation.Destination.HOME
        val archive =  MainNavigation.Destination.ARCHIVE
        val settings =  MainNavigation.Destination.SETTINGS
        val result =  MainNavigation.Destination.RESULT
        history.visit(home)
        history.visit(archive)
        history.visit(settings)
        history.visit(settings)
        history.visit(result)
        assertEquals(settings, history.previous(result, { _ -> true }))
        history.visit(settings)
        assertEquals(archive, history.previous(settings, { _ -> true }))
        history.visit(archive)
        assertEquals(home, history.previous(archive, { _ -> true }))
        assertNull(history.previous(home, { _ -> true }))
    }
    @Test fun backSkipsUnavailableDestinations() {
        val history =  TabHistory()
        history.visit(MainNavigation.Destination.HOME)
        history.visit(MainNavigation.Destination.RESULT)
        history.visit(MainNavigation.Destination.SETTINGS)
        assertEquals(MainNavigation.Destination.HOME, history.previous(MainNavigation.Destination.SETTINGS,
            { d -> d != MainNavigation.Destination.RESULT }))
    }

    @Test fun externallyLaunchedResultUsesActualVisitsNotInventedHome() {
        val history =  TabHistory()
        val result =  MainNavigation.Destination.RESULT
        val archive =  MainNavigation.Destination.ARCHIVE
        val settings =  MainNavigation.Destination.SETTINGS
        history.visit(result)
        history.visit(archive)
        history.visit(settings)
        assertEquals(archive, history.previous(settings, { _ -> true }))
        history.visit(archive)
        assertEquals(result, history.previous(archive, { _ -> true }))
        history.visit(result)
        assertNull(history.previous(result, { _ -> true }))
    }

    @Test fun resultRootExitFinishesOnlyRetainedCheckerHostAndSelf() {
        val nav =  source("MainNavigation.kt")
        val start =  nav.indexOf("fun exitFromResult(a: ResultActivity)")
        val end =  nav.indexOf("private fun result", start)
        assertTrue(start >= 0 && end > start)
        val exit =  nav.substring(start, end)
        assertTrue(exit.contains("tabHistories.remove(a.taskId)"))
        assertTrue(exit.contains("homes.remove(a.taskId)"))
        assertTrue(exit.indexOf("retained.finish()") >= 0)
        assertTrue(exit.indexOf("retained.finish()") < exit.indexOf("a.finish()"))
        assertFalse(exit.contains("finishAffinity("))
        assertFalse(exit.contains("finishAndRemoveTask("))
    }
}
