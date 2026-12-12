package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class SharedBoardSearchAndSettingsTest {
    private fun source(file: String): String {
        return String(Files.readAllBytes(Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/" + file)), StandardCharsets.UTF_8)
    }

    @Test fun homeSearchIconIsNextToRefreshAndSelectsBoardCode() {
        val home = source("HomeActivity.kt")
        assertTrue(home.contains("search = { showBoardSearch(groups, source) }"))
        val search = home.indexOf("titleRow.addView(icon,")
        val update = home.indexOf("titleRow.addView(update,")
        assertTrue(search >= 0 && update > search)
        assertTrue(home.contains("BoardSearchDialog.show(this, groups"))
        assertTrue(home.contains("board.setText(entry.code)"))
        assertTrue(home.contains("refreshBoards()"))
    }

    @Test fun bothHostsUseTheSameSearchUiAndCatalog() {
        val shared = source("BoardSearchDialog.kt")
        val archive = source("ArchiveActivity.kt")
        assertTrue(shared.contains("BoardPickerSearch.index(groups)"))
        assertTrue(shared.contains("BoardPickerSearch.filter(index, input.text.toString())"))
        assertTrue(shared.contains("pick(entry)"))
        assertTrue(shared.contains("contentDescription = \"板を検索\""))
        assertTrue(archive.contains("BoardSearchDialog.icon(host)"))
        assertTrue(archive.contains("BoardSearchDialog.show(host, groups"))
        assertFalse(archive.contains("BoardPickerSearch.filter("))
    }

    @Test fun settingsTitleIsOmittedInBothHostsWithoutRemovingNavigation() {
        val shell = source("MainSectionActivity.kt")
        val settings = source("SettingsActivity.kt")
        val hosted = source("HostedSections.kt")
        assertTrue(shell.contains("if (title != null) root.addView(AppBar.title(host, title)"))
        assertTrue(settings.contains("screen(null, MainNavigation.Destination.SETTINGS)"))
        val settingsFragment = hosted.substring(hosted.indexOf("class SettingsFragment"), hosted.indexOf("open class HistoryFragment"))
        assertTrue(settingsFragment.contains("val screen = SettingsContent(host)"))
        assertTrue(settingsFragment.contains("content = screen"))
        assertTrue(settingsFragment.contains("screen.populate(screen.build(root, null))"))
        assertTrue(settingsFragment.contains("content?.resume()"))
        assertTrue(settings.contains("content?.resume()"))
        assertTrue(shell.contains("MainNavigation.attach(this, root, destination)"))
        assertTrue(settings.contains("caption(body, \"外観\")"))
    }
    @Test fun boardIndexDeduplicatesBeforeNormalizationAndPreservesFirstOccurrence() {
        val first = BoardMenu.Category("最初")
        first.boards.add(BoardCatalog.Board("android", "Ａｎｄｒｏｉｄ"))
        val second = BoardMenu.Category("別カテゴリ")
        second.boards.add(BoardCatalog.Board("android", "重複"))
        second.boards.add(BoardCatalog.Board("software", "ソフトウェア"))
        val result = BoardPickerSearch.index(listOf(first, second))
        assertEquals(listOf("android", "software"), result.map { it.code })
        assertEquals("最初", result.first().category)
        assertEquals(listOf("android"), BoardPickerSearch.filter(result, "ａｎｄｒｏｉｄ 最初").map { it.code })
        assertTrue(BoardPickerSearch.filter(result, "重複").isEmpty())
    }

}
