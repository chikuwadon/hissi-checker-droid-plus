package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.HashSet
import java.util.List
import java.util.Set
import org.junit.jupiter.api.Test

/** The bundled board listing is generated from the official menu, not an original app APK. */
class BoardMenuSourceContractTest {
    @Test fun generatedSnapshotHasDistinctValidatedBoardCodes() {
        assertFalse(Files.exists(Paths.get("src/main/assets/original_boards.tsv")))
        val source =Paths.get("src/main/assets/offline_boards.tsv")
        assertTrue(Files.isRegularFile(source))
        val categories = Files.newBufferedReader(source, StandardCharsets.UTF_8).use { reader ->
            BoardMenu.parseOfflineSnapshot(reader)
        }
        assertTrue(categories.size>=10, "Category count")
        var boards =0
        val unique = HashSet<String>()
        for (c in categories){
            assertFalse(c.name.isEmpty())
            for (b in c.boards){
                assertTrue(b.code.matches(Regex("[A-Za-z0-9_]{1,60}")), "Board ID: "+b.code)
                assertTrue(unique.add(b.code), "Duplicate board: "+b.code)
                assertFalse(b.name.isEmpty())
                boards++
            }
        }
        assertTrue(boards>=100, "Expected useful offline coverage")
        assertTrue(unique.contains("news4vip"), "Known board from official menu")
    }
    @Test fun parserRejectsInvalidAndDuplicateEntries() {
        val sample ="テスト\tnews4vip\tニュー速VIP\n"+
                "テスト\tnews4vip\t重複\n"+
                "テスト\tbad/path\t不正な板\n"+
                "別カテゴリ\tsoftware\tソフトウェア\n"+
                "不完全な行\n"
        val result =BoardMenu.parseOfflineSnapshot(StringReader(sample))
        assertEquals(2,result.size)
        assertEquals(1,result.get(0).boards.size)
        assertEquals("news4vip",result.get(0).boards.get(0).code)
        assertEquals("software",result.get(1).boards.get(0).code)
    }
    @Test fun noLegacyResourceOrDownloaderRemains() {
        val home =String(Files.readAllBytes(Paths.get(
                "src/main/java/com/chikuwadon/hissidroidplus/HomeActivity.kt")),StandardCharsets.UTF_8)
        assertTrue(home.contains("offline_boards.tsv"))
        assertTrue(home.contains("bbsmenu_5ch.json"))
        assertTrue(home.contains("bbsmenu_5ch.html"))
        assertTrue(home.contains("fetchOfficialMenu()"))
        val code =String(Files.readAllBytes(Paths.get(
                "src/main/java/com/chikuwadon/hissidroidplus/BoardMenu.kt")),StandardCharsets.UTF_8)
        assertTrue(code.contains("https://menu.5ch.io/bbsmenu.json"))
        assertTrue(code.contains("https://menu.5ch.io/bbsmenu.html"))
    }
    @Test fun htmlDuplicateCodesRemainScopedToTheirCategory() {
        val html = "<h2>カテゴリA</h2><a href='https://egg.5ch.io/android/'>Android</a>" +
            "<a href='https://egg.5ch.io/android/'>重複</a>" +
            "<h2>カテゴリB</h2><a href='https://egg.5ch.io/android/'>別名</a>" +
            "<a href='https://egg.5ch.io/software/'>ソフトウェア</a>"
        val groups = BoardMenu.parseHtml(html)
        assertEquals(2, groups.size)
        assertEquals("Android", groups[0].boards.single().name)
        assertEquals(listOf("android", "software"), groups[1].boards.map { it.code })
    }

}
