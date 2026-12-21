package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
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
        assertTrue(history.contains("toolbarTitle.text = if (selection) collectionName() + \"を選択\" else collectionName() + \" (\$count)\""))
        assertTrue(history.contains("AppBar.Icon.SWITCH"))
        assertTrue(history.contains("AppBar.Icon.SEARCH"))
        assertTrue(history.contains("AppBar.Icon.SELECT"))
        assertTrue(history.contains("AppBar.Icon.DONE"))
        assertTrue(history.contains("dp(56)"))
    }
    @Test fun historyToolbarFitsTitleCountAndSortOnOneLine() {
        val history = source("HistoryActivity.kt")
        val titleStart = history.indexOf("toolbarTitle = AppBar.title")
        val sortStart = history.indexOf("sortLabel = text", titleStart)
        val sortEnd = history.indexOf("TouchFeedback.foreground(sortLabel)", sortStart)
        assertTrue(titleStart >= 0 && sortStart > titleStart && sortEnd > sortStart)
        val title = history.substring(titleStart, sortStart)
        val sort = history.substring(sortStart, sortEnd)
        for (part in listOf(title, sort)) {
            assertTrue(part.contains("isSingleLine = true"))
            assertTrue(part.contains("maxLines = 1"))
            assertTrue(part.contains("setHorizontallyScrolling(false)"))
            assertTrue(part.contains("ellipsize = null"))
            assertFalse(part.contains("maxLines = 2"))
        }
        assertTrue(title.contains("setAutoSizeTextTypeUniformWithConfiguration(6, 20, 1"))
        assertTrue(title.contains("toolbar.addView(toolbarTitle, LinearLayout.LayoutParams(0, dp(48), 1f))"))
        assertTrue(sort.contains("maxWidth = dp(104)"))
        assertTrue(sort.contains("setAutoSizeTextTypeUniformWithConfiguration(8, 13, 1"))
        assertTrue(history.contains("ThemedMenu.showOverflow(host, sortLabel, sorts)"))
        assertFalse(history.contains("toolbarCount"))
        assertFalse(history.contains("titleGroup"))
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

    @Test fun amoledThemeUsesSharedSurfaceTokensAcrossUiAndBackup() {
        val appTheme = read("res/values/styles.xml")
        val nightTheme = read("res/values-night/styles.xml")
        val colors = read("res/values/colors.xml")
        val checker = source("CheckerActivity.kt")
        val themeColors = source("ThemeColors.kt")
        for (token in listOf("hissiSurface", "hissiPanel", "hissiInputSurface",
            "hissiButtonSurface", "hissiDivider", "hissiBorder", "hissiPanelPressed",
            "hissiGlassTop", "hissiGlassBottom")) {
            assertTrue(appTheme.contains("<item name=\"$token\">"), "light theme token $token")
            assertTrue(nightTheme.contains("<item name=\"$token\">"), "dark theme token $token")
            assertTrue(appTheme.substringAfter("<style name=\"HissiAmoledOverlay\">").contains("<item name=\"$token\">"),
                "AMOLED override $token")
        }
        assertTrue(colors.contains("<color name=\"amoled_surface\">#000000</color>"))
        assertTrue(checker.contains("theme.applyStyle(R.style.HissiAmoledOverlay, true)"))
        assertFalse(checker.contains("override fun getColor"))
        assertTrue(themeColors.contains("context.theme.resolveAttribute(attribute, value, true)"))
        assertTrue(source("AppSettings.kt").contains("fun isAmoled(context: Context)"))
    }

    @Test fun modalAndNavigationSurfacesAreBorderlessAndSearchTabUsesUnderline() {
        val dialog = read("res/drawable/dialog_background.xml")
        val navigation = read("res/drawable/navigation_bar_background.xml")
        val section = read("res/drawable/section_background.xml")
        val tabs = read("res/drawable/tab_background.xml")
        assertTrue(dialog.contains("?attr/hissiPanel"))
        assertFalse(dialog.contains("<stroke"))
        assertFalse(navigation.contains("<stroke"))
        assertTrue(section.contains("<stroke"), "ordinary section cards retain their outline")
        assertTrue(tabs.contains("android:state_selected=\"true\""))
        assertTrue(tabs.contains("android:gravity=\"bottom\""))
        assertTrue(tabs.contains("@color/accent"))
        assertFalse(tabs.contains("@color/panel_pressed"))
        assertTrue(source("ThemedMenu.kt").contains("panel.setBackgroundResource(R.drawable.dialog_background)"))
        assertTrue(source("ThemedMenu.kt").contains("setBackgroundResource(R.drawable.dialog_background)"))
        assertTrue(source("MainSectionActivity.kt").contains("themeAtCreation !="))
        assertFalse(source("ResultActivity.kt").contains("setStroke(dp(1), getColor(R.color.divider))"))
    }
}
