package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import java.util.Arrays
import java.util.List
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class ArchiveSearchUiTest {
    private fun source(file: String): String {
        return String(Files.readAllBytes(Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/" + file)), StandardCharsets.UTF_8)
    }

    @Test fun boardSearchMatchesNamesCodesCategoriesAndNormalizesWidth() {
        val g = BoardMenu.Category("実況")
        g.boards.add(BoardCatalog.Board("livegalileo", "なんでも実況G"))
        g.boards.add(BoardCatalog.Board("news4vip", "ニュー速VIP"))
        val a = BoardMenu.Category("家電")
        a.boards.add(BoardCatalog.Board("android", "Android"))
        a.boards.add(BoardCatalog.Board("news4vip", "ニュー速VIP"))
        val index = BoardPickerSearch.index(Arrays.asList(g, a))
        assertEquals(3, index.size)
        assertEquals("livegalileo", BoardPickerSearch.filter(index, "なんでも実況Ｇ").get(0).code)
        assertEquals("android", BoardPickerSearch.filter(index, "ＡＮＤＲＯＩＤ").get(0).code)
        assertEquals("news4vip", BoardPickerSearch.filter(index, "実況 VIP").get(0).code)
        assertTrue(BoardPickerSearch.filter(index, "no-match").isEmpty())
        assertEquals(3, BoardPickerSearch.filter(index, " ").size)
    }

    @Test fun overlappingImeAndSystemInsetsAreNotAddedTwice() {
        assertEquals(24, ImeInsets.bottom(24, 0))
        assertEquals(320, ImeInsets.bottom(24, 320))
        assertEquals(24, ImeInsets.bottom(24, 12))
        assertEquals(0, ImeInsets.bottom(0, 0))
    }

    @Test fun archiveControlsAreBorderlessButInputsRetainTheirBackground() {
        val archive = source("ArchiveActivity.kt")
        val menu = source("ThemedMenu.kt")
        assertTrue(archive.contains("ThemedMenu.formButton(host, label, outlined = false)"))
        assertTrue(archive.contains("keyword = ThemedMenu.formInput(host, state.draft.keyword)"))
        assertTrue(menu.contains("setBackgroundResource(R.drawable.input_background)"))
        assertTrue(menu.contains("outlined: Boolean = true"))
        assertTrue(archive.contains("setPadding(dp(4), dp(8), dp(4), dp(4))"))
        assertTrue(archive.contains("search = { showBoardSearch(groups) }"))
        assertTrue(archive.contains("heading.addView(it, LinearLayout.LayoutParams(dp(48), dp(48)))"))
    }

    @Test fun imeHandlingIsAppliedToBothArchiveHostsAndNavigationRestores() {
        val base = source("CheckerActivity.kt")
        val home = source("HomeActivity.kt")
        val archive = source("ArchiveActivity.kt")
        val nav = source("MainNavigation.kt")
        assertTrue(base.contains("insets.getInsets(WindowInsetsCompat.Type.ime()).bottom"))
        assertTrue(base.contains("bottom + ImeInsets.bottom(bars.bottom, ime)"))
        assertTrue(home.contains("resizeForIme = true"))
        assertTrue(archive.contains("resizeForIme = true"))
        assertTrue(base.contains("archive && AppSettings.archiveSearchAtBottom(this) && insets.isVisible"))
        assertTrue(nav.contains("if (selected != Destination.ARCHIVE) setArchiveImeVisible(a, false)"))
        assertTrue(nav.contains("findViewWithTag<View>(DIVIDER_TAG)?.visibility = visibility"))
        val manifest = String(Files.readAllBytes(Paths.get("src/main/AndroidManifest.xml")), StandardCharsets.UTF_8)
        assertTrue(manifest.contains("android:name=\".HomeActivity\" android:exported=\"true\" android:windowSoftInputMode=\"adjustResize\""))
        assertTrue(manifest.contains("android:name=\".ArchiveActivity\" android:exported=\"false\" android:windowSoftInputMode=\"adjustResize\""))
    }
}
