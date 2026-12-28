package com.chikuwadon.hissidroidplus
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class ResultAndHistoryUiContractTest {
    private fun source(name: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name)), StandardCharsets.UTF_8)
    }
    @Test fun resultMenuIsBesideTabsAndBackRetainsResult() {
        val xml =  String(Files.readAllBytes(Paths.get("src/main/res/layout/activity_results.xml")), StandardCharsets.UTF_8)
        assertFalse(xml.contains("@+id/toolbar_title"))
        assertFalse(xml.contains("@+id/toolbar_back"))
        assertTrue(xml.indexOf("@+id/toolbar_more") > xml.indexOf("@+id/tab_names"))
        assertTrue(xml.indexOf("@+id/toolbar_more") < xml.indexOf("@+id/status"))
        val result =  source("ResultActivity.kt")
        assertTrue(result.contains("registerBackAction { backFromResult() }"))
        assertTrue(source("CheckerActivity.kt").contains("onBackPressedDispatcher.addCallback(this"))
        val start =  result.indexOf("private fun backFromResult()")
        val end =  result.indexOf("private fun exitResults()", start)
        assertTrue(start >= 0 && end > start)
        val back =  result.substring(start, end)
        assertTrue(back.contains("MainNavigation.backToPrevious(this, MainNavigation.Destination.RESULT)"))
        assertTrue(back.contains("MainNavigation.exitFromResult(this)"))
        assertFalse(back.contains("launchedExternally()"))
        assertFalse(back.contains("AppSettings.standalone(this)"))
        assertTrue(back.indexOf("MainNavigation.backToPrevious") < back.indexOf("MainNavigation.exitFromResult"))
    }
    @Test fun starUsesIndependentClickAndExplicitDatabaseState() {
        val history =  source("HistoryActivity.kt")
        assertTrue(history.contains("holder.star.setOnClickListener { changeFavorite(entry) }"))
        assertTrue(history.contains("holder.star.isFocusable = false"))
        assertTrue(history.contains("ViewGroup.FOCUS_BLOCK_DESCENDANTS"))
        assertTrue(history.contains("SearchHistory.setFavorite(host, entry, desired)"))
        assertTrue(history.contains("pendingFavorites[entry.url] ?: favoriteUrls.contains(entry.url)"))
        assertTrue(source("SearchHistory.kt").contains("fun setFavorite(context: Context, entry: Entry, enabled: Boolean)"))
    }
    @Test fun retentionShowsSavedAndProposedValues() {
        val settings =  source("SettingsActivity.kt")
        assertTrue(settings.contains("getString(R.string.saved_limit, HistoryRetention.label(currentLimit))"))
        assertTrue(Files.readString(Paths.get("src/main/res/values/strings.xml")).contains("現在：%1\$s"))
        assertTrue(settings.contains("HistoryRetention.label(currentLimit)"))
        assertTrue(settings.contains("HistoryRetention.label(pendingLimit)"))
        assertTrue(settings.contains("ThemedMenu.formButton(this, \"保存件数を適用\")"))
    }
    @Test fun analysisAndSearchHaveDedicatedSurfacesAndNoRawMaterialDialog() {
        val xml = Files.readString(Paths.get("src/main/res/layout/activity_results.xml"))
        val result = source("ResultActivity.kt")
        assertTrue(xml.contains("@+id/tab_analysis"))
        assertTrue(xml.contains("@+id/analysis_panel"))
        assertTrue(xml.contains("@+id/toolbar_search"))
        assertTrue(xml.contains("@+id/keyword_panel"))
        assertFalse(xml.contains("@+id/edge_analysis_link"))
        assertTrue(result.contains("analysisPanel.isVisible = index == 3"))
        assertTrue(result.contains("analysisTask?.cancel(true)"))
        assertTrue(result.contains("取得済み投稿を端末内で分析中"))
        assertTrue(result.contains("applyPostFilter(it, restoring = true)"))
        assertTrue(result.contains("showTabContents(if (restoring || tab == 3) tab else 0)"))
        assertTrue(result.contains("keyword_current_hit"))
        assertFalse(result.contains("MaterialAlertDialogBuilder(this)"))
        assertFalse(result.contains("MaterialCheckBox(this)"))
        assertFalse(result.contains("ChipGroup(this)"))
        assertFalse(result.contains("MaterialCardView(this)"))
        assertTrue(result.contains("AnalysisDashboard(this, header, controlRows, analysisCategory)"))
        assertTrue(result.contains("val targetId = query?.id.orEmpty()"))
        assertTrue(result.contains("ForegroundColorSpan(getColor(R.color.accent)), 3, length"))
        val identity = result.substringAfter("val identity =").substringBefore("val controlRows =")
        assertTrue(identity.contains("ThemedMenu.information(this@ResultActivity, \"取得範囲\""))
        assertFalse(identity.contains("ThemedMenu.choose"))
        assertFalse(result.contains("取得状況の詳細"))
        assertTrue(result.contains("arrayOf(\"取得済み全投稿\", \"絞り込み中の投稿\")"))
        assertTrue(result.contains("val identityRow = if (narrow)"))
        assertTrue(result.contains("identityRow.addView(identity, 0,"))
        assertTrue(result.contains("identity.gravity = Gravity.START or Gravity.CENTER_VERTICAL"))
        val analysisControls = result.substringAfter("val controls = LinearLayout(this)").substringBefore("// Reparent rather")
        assertFalse(analysisControls.contains("AppBar.Icon.SEARCH"))
        assertFalse(analysisControls.contains("R.id.toolbar_search"))
        assertTrue(result.contains("root.addView(header, 0, LinearLayout.LayoutParams(-1, -2))"))
        assertTrue(result.contains("val position = if (filtered) index else sourceIndex"))
        val dashboard = source("AnalysisDashboard.kt")
        assertTrue(dashboard.contains("SCROLL_FLAG_ENTER_ALWAYS"))
        assertTrue(dashboard.contains("AppBarLayout.ScrollingViewBehavior()"))
        assertTrue(dashboard.contains("TabLayout.MODE_FIXED"))
        assertFalse(dashboard.contains("TabLayout.MODE_AUTO"))
        assertFalse(result.contains("val chips = LinearLayout"))
        assertTrue(result.contains("分析画像を出力"))
        for (activity in listOf(result, source("EdgeAnalysisActivity.kt"))) {
            assertTrue(activity.indexOf("super.onCreate(state)") < activity.indexOf("analysisImages = AnalysisImageExport(this)"))
        }
    }
}

