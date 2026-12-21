package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

/** Source contracts for platform-version dispatch device integration still needs QA. */
class PlatformApiCompatibilityTest {
    private fun source(name: String): String {
        return Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name), StandardCharsets.UTF_8)
    }

    @Test fun packageQueriesUseTypedFlagsWithLegacyFallback() {
        val q =  source("PackageQueries.kt")
        assertEquals(3, q.split("Build.VERSION.SDK_INT >= 33").size - 1)
        assertTrue(q.contains("pm.getPackageInfo(name, PackageManager.PackageInfoFlags.of(0L))"))
        assertTrue(q.contains("pm.getPackageInfo(name, 0)"))
        assertTrue(q.contains("pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))"))
        assertTrue(q.contains("pm.resolveActivity(intent, flags)"))
        assertTrue(q.contains("pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))"))
        assertTrue(q.contains("pm.queryIntentActivities(intent, flags)"))
    }

    @Test fun browserAndReaderDiscoveryKeepExistingMatchFlags() {
        assertTrue(source("ThreadOpener.kt").contains("PackageQueries.packageInfo(pm, pkg)"))
        val browser =  source("BrowserLauncher.kt")
        assertTrue(browser.contains("PackageQueries.resolve(pm, generic, PackageManager.MATCH_DEFAULT_ONLY)"))
        assertTrue(browser.contains("PackageQueries.query(pm, generic, 0)"))
        val external =  source("ExternalThreadApps.kt")
        assertTrue(external.contains("PackageQueries.query(pm, view(url), PackageManager.MATCH_DEFAULT_ONLY)"))
        assertTrue(external.contains("if (!activity.exported) continue"))
        assertTrue(external.contains("Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER"))
    }

    @Test fun systemBarAppearanceUsesCompatControllerWithoutResettingOtherFlags() {
        val settings =  source("AppSettings.kt")
        assertTrue(settings.contains("WindowCompat.getInsetsController(activity.window, activity.window.decorView)"))
        assertTrue(settings.contains("controller.isAppearanceLightStatusBars = light"))
        assertTrue(settings.contains("controller.isAppearanceLightNavigationBars = light"))
        assertFalse(settings.contains("systemUiVisibility"))
        assertTrue(settings.contains("configureBarBackgrounds(activity)"))
        assertTrue(settings.contains("activity.window.statusBarColor = ThemeColors.color(activity, R.color.surface)"))
        assertTrue(settings.contains("activity.window.navigationBarColor = ThemeColors.color(activity, R.color.surface)"))
    }
}
