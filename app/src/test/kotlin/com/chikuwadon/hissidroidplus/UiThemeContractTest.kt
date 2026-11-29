package com.chikuwadon.hissidroidplus

import org.junit.Test
import org.junit.Assert.*
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets

class UiThemeContractTest {
    private fun read(path: String): String {
        return String(Files.readAllBytes(Paths.get("src/main/" + path)), StandardCharsets.UTF_8)
    }
    private fun source(name: String): String {
        return read("java/com/chikuwadon/hissidroidplus/" + name)
    }
    @Test fun homeTitleIsOutsideScrollAndSubtitleRemoved() {
        val xml =  read("res/layout/activity_home.xml")
        assertTrue(xml.indexOf("@+id/app_title") < xml.indexOf("<ScrollView"))
        assertFalse(xml.contains("@string/search_posts_by_id"))
        assertTrue(xml.contains("android:layout_height=\"56dp\""))
    }
    @Test fun sectionAndHistoryShareToolbarTitle() {
        assertTrue(source("MainSectionActivity.kt").contains("AppBar.title(host, title)"))
        val history =  source("HistoryActivity.kt")
        assertTrue(history.contains("AppBar.title(host, collectionName(), false)"))
        assertTrue(history.contains("private fun collectionName(): String = (if (screenState.archive) \"過去ログ\" else \"ID\")"))
        assertTrue(history.contains("(if (favoritesScreen) \"お気に入り\" else \"履歴\")"))
        assertTrue(history.contains("toolbarTitle.text = if (selection) collectionName() + \"を選択\" else collectionName()"))
        assertTrue(history.contains("toolbarCount.text = \"(\$count)\""))
        assertTrue(history.contains("toolbarCount.visibility = if (selection) View.GONE else View.VISIBLE"))
        assertTrue(history.contains("AppBar.Icon.SWITCH"))
        assertTrue(history.contains("AppBar.Icon.SEARCH"))
        assertTrue(history.contains("AppBar.Icon.SELECT"))
        assertTrue(history.contains("AppBar.Icon.DONE"))
        assertTrue(history.contains("dp(56)"))
    }
    @Test fun historyToolbarReservesSeparateCountAndBoundsLongSortLabels() {
        val history = source("HistoryActivity.kt")
        assertTrue(history.contains("titleGroup.addView(toolbarTitle, LinearLayout.LayoutParams(-1, 0, 1f))"))
        assertTrue(history.contains("titleGroup.addView(toolbarCount, LinearLayout.LayoutParams(-1, dp(18)))"))
        assertTrue(history.contains("toolbar.addView(titleGroup, LinearLayout.LayoutParams(0, dp(52), 1f))"))
        assertTrue(history.contains("maxWidth = dp(88)"))
        assertTrue(history.contains("maxLines = 2"))
        assertTrue(history.contains("ellipsize = null"))
        assertTrue(history.contains("ThemedMenu.showOverflow(host, sortLabel, sorts)"))
        assertFalse(history.contains("collectionName() + \" (\$count)\""))
    }

    @Test fun homeAndHistoryUseSharedThemedCalendar() {
        assertFalse(source("HomeActivity.kt").contains("DatePickerDialog"))
        val history =  source("HistoryActivity.kt")
        assertFalse(history.contains("DatePickerDialog"))
        assertTrue(history.contains("ThemedMenu.showForm(host, panel)"))
        assertTrue(history.contains("CalendarDialog.show(host, day)"))
        val calendar =  source("CalendarDialog.kt")
        assertTrue(calendar.contains("ThemedMenu.formPanel(a)"))
        assertTrue(calendar.contains("R.color.panel_pressed"))
        assertTrue(calendar.contains("onSelected(selected)"))
    }
    @Test fun retentionSliderHasNoRedundantNote() {
        val settings =  source("SettingsActivity.kt")
        assertFalse(settings.contains("100件～10000件（100件単位）、右端：無制限"))
        assertTrue(settings.contains("HistoryRetention.LAST_PROGRESS"))
    }
}
