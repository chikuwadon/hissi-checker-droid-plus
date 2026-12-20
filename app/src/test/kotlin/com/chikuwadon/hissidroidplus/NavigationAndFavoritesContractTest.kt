package com.chikuwadon.hissidroidplus
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
class NavigationAndFavoritesContractTest {
    private fun source(name: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/" + name)), StandardCharsets.UTF_8)
    }
    @Test fun fastScrollAndStarHaveSeparateTouchLanes() {
        val h =  source("HistoryActivity.kt")
        assertTrue(h.contains("isFastScrollEnabled = false"))
        assertTrue(h.contains("verticalScrollbarPosition = View.SCROLLBAR_POSITION_RIGHT"))
        assertTrue(h.contains("FrameLayout.LayoutParams(dp(12), -1, Gravity.RIGHT)"))
        assertTrue(h.contains("setPadding(dp(10), dp(3), dp(12), dp(3))"))
        assertTrue(h.contains("minimumHeight = dp(54)"))
        assertTrue(h.contains("row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))"))
        val rail =  source("HistoryScrollRail.kt")
        assertTrue(rail.contains("list.setSelectionFromTop"))
        assertTrue(rail.contains("event.x < 0f || event.x >= width"))
        assertTrue(h.contains("row.addView(star, LinearLayout.LayoutParams(dp(48), dp(48)))"))
    }
    @Test fun favoritesHaveNoDirectStarToggle() {
        val h =  source("HistoryActivity.kt")
        assertTrue(h.contains("val showStar = !favoritesScreen && !selection"))
        assertTrue(h.contains("holder.star.visibility = if (showStar) View.VISIBLE else View.GONE"))
        assertTrue(h.contains("if (favoritesScreen || selection || pendingFavorites.containsKey(entry.url)) return"))
        assertTrue(h.contains("holder.star.setOnClickListener(null)"))
    }
    @Test fun favoritesSelectionNeverDeletesNormalHistory() {
        val h =  source("HistoryActivity.kt")
        assertTrue(h.contains("menuButton.visibility = View.VISIBLE"))
        assertTrue(h.contains("if (favorite) SearchHistory.removeFavorites(host, selected)"))
        assertTrue(h.contains("if (favorite) SearchHistory.clearFavorites(host)"))
        val store =  source("SearchHistory.kt")
        assertTrue(store.contains("deleteEntries(context, \"favorites\", urls)"))
        assertTrue(store.contains("deleteEntries(context, \"recent\", urls)"))
        assertTrue(store.contains("db(context).delete(\"favorites\", null, null)"))
    }
    @Test fun onlyOptionalNavigationItemsCanBeHidden() {
        val nav =  source("MainNavigation.kt")
        assertTrue(nav.contains("listOf(Destination.ARCHIVE, Destination.HISTORY, Destination.FAVORITES)"))
        assertTrue(nav.contains("if (destination !in configurable) return"))
        assertTrue(nav.contains("destination !in configurable ||"))
        assertTrue(nav.contains("visibility = if (isVisible(a, destination)) View.VISIBLE else View.GONE"))
        assertTrue(source("SettingsActivity.kt").contains("MainNavigation.refresh(host)"))
    }
    @Test fun retentionValuesShareOneRowAndBrowserLabelIsCompact() {
        val s =  source("SettingsActivity.kt")
        assertTrue(s.contains("limitRow.addView(limitLabel"))
        assertTrue(s.contains("limitRow.addView(currentLabel"))
        val result =  source("ResultActivity.kt")
        assertFalse(result.contains("検索結果を外部ブラウザで開く"))
        assertTrue(source("ResultMenuAction.kt").contains("外部ブラウザで開く"))
    }
}
