package com.chikuwadon.hissidroidplus
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class MainNavigationContractTest {
    private fun source(file: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + file)), StandardCharsets.UTF_8)
    }
    @Test fun resultNavigationRetainsTheLastResultWithinItsTask() {
        val nav =  source("MainNavigation.kt")
        for (name in arrayOf("HOME","RESULT","ARCHIVE","HISTORY","FAVORITES","SETTINGS"))
            assertTrue(nav.contains(name))
        assertTrue(source("HomeActivity.kt").contains("MainNavigation.attach"))
        assertTrue(source("HistoryActivity.kt").contains("MainNavigation.attach"))
        assertTrue(source("ResultActivity.kt").contains("MainNavigation.attach"))
        assertTrue(source("ResultActivity.kt").contains("MainNavigation.registerResult(this)"))
        assertTrue(source("ResultActivity.kt").contains("MainNavigation.unregisterResult(this)"))
        assertFalse(source("EdgeAnalysisActivity.kt").contains("MainNavigation.attach"))
        assertTrue(nav.contains("Intent.FLAG_ACTIVITY_REORDER_TO_FRONT"))
        assertTrue(nav.contains("HashMap<Int, WeakReference<ResultActivity>>()"))
        assertFalse(nav.contains("FLAG_ACTIVITY_CLEAR_TOP"))
        assertTrue(nav.contains("if (previous != null && previous !== a) previous.finish()"))
    }
    @Test fun bottomNavigationDoesNotPlayActivityTransitions() {
        val nav =  source("MainNavigation.kt")
        assertTrue(nav.contains("Intent.FLAG_ACTIVITY_NO_ANIMATION"))
        assertTrue(nav.contains("ActivityOptions.makeCustomAnimation(a, 0, 0)"))
        assertTrue(nav.contains("a.overridePendingTransition(0, 0)"))
        assertFalse(source("ResultActivity.kt").contains("FLAG_ACTIVITY_NO_ANIMATION"))
    }
    @Test fun settingCheckboxIsRightAlignedAndRowIsAccessible() {
        val settings =  source("SettingsActivity.kt")
        val label =  settings.indexOf("animationRow.addView(label, LinearLayout.LayoutParams(0, -2, 1f))")
        val checkbox =  settings.indexOf("animationRow.addView(checkbox, LinearLayout.LayoutParams(dp(40), dp(48)))")
        assertTrue(label >= 0 && checkbox > label)
        assertTrue(settings.contains("animationRow.setOnClickListener { checkbox.isChecked = !checkbox.isChecked }"))
        assertTrue(settings.contains("info.isCheckable = true"))
        assertTrue(settings.contains("info.isChecked = checkbox.isChecked"))
    }
    @Test fun archiveLaunchesOnlyExplicitProviderLinks() {
        val archive =  source("ArchiveRepository.kt")
        assertTrue(archive.contains("https://n2ch.net/q/-/?kako=1&guid=ON"))
        assertTrue(archive.contains("https://eddiarchive3rd.boy.jp/"))
        assertTrue(archive.contains("https://www.kyodemo.net/sdemo/"))
        val activity =  source("ArchiveActivity.kt")
        // The screen may read transport diagnostics, but network requests must stay in the repository.
        assertTrue(activity.contains("HttpTransport.lastDiagnostic()"))
        assertFalse(activity.contains("HttpTransport.get("))
        assertFalse(activity.contains("HttpTransport.getForNuko("))
        assertFalse(activity.contains("HttpTransport.post("))
        assertFalse(activity.contains("HttpTransport.getForVerification("))
        assertTrue(activity.contains("ArchiveRepository.search(requested, query, page, browserUa)"))
        assertTrue(archive.contains("HttpTransport.getForNuko(target, charset, nukoUserAgent)"))
        assertTrue(archive.contains("ArchiveProvider.EDGE_ARCHIVE -> HttpTransport.getForEdgeArchive(target, charset)"))
        assertTrue(archive.contains("ArchiveProvider.FIVECH_NUKO -> HttpTransport.getForNuko(target, charset, nukoUserAgent)"))
        assertTrue(archive.contains("else -> HttpTransport.get(target, charset)"))
        assertFalse(activity.contains("HttpTransport.getForEdgeArchive("))
    }
}
