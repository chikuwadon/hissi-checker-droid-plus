package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.List
import java.util.Arrays

class ThreadOpenerTest {
    @Test fun validatedCandidatesRetainPostNumber(){
        val urls = ThreadOpener.chMateUrls(
            EdgeThreadLink.original("https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792741575/555"))
        assertEquals(4,urls.size)
        assertEquals("http://bbs.eddibb.cc/liveedge/1792741575/555",urls.get(0))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/555",urls.get(3))
    }
    @Test fun canonicalUrlIsPassedToExplicitResListActivity(){
        val expected = "https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/555"
        assertEquals(expected,ThreadOpener.validatedThreadUrl(
            "https://www.kyodemo.net/sdemo/r/e_e_liveedge/1792741575/555"))
        assertEquals(expected,ThreadOpener.validatedThreadUrl(
            "https://bbs.eddibb.cc/liveedge/1792741575/555"))
        assertEquals("https://bbs.eddibb.cc/test/read.cgi/liveedge/1792741575/",
            ThreadOpener.validatedThreadUrl(
                "https://bbs.eddibb.cc/liveedge/1792741575"))
    }
    @Test fun unknownHostsAreRejectedFromExplicitChMateLaunch(){
        assertEquals("",ThreadOpener.validatedThreadUrl(
            "https://other.example/test/read.cgi/liveedge/1792741575/"))
        assertEquals("",ThreadOpener.validatedThreadUrl(
            "https://bbs.eddibb.cc/invalid"))
    }
    @Test fun readerSelectionUsesInstalledApplicationsOnly(){
        val mate = "jp.co.airfront.android.a2chMate"
        val haiagaru = "jp.co.airfront.android.a2chMate.haiagaru"
        assertEquals(Arrays.asList(mate,haiagaru),ThreadOpener.readerPackages(true,true))
        assertEquals(Arrays.asList(mate),ThreadOpener.readerPackages(true,false))
        assertEquals(Arrays.asList(haiagaru),ThreadOpener.readerPackages(false,true))
        assertTrue(ThreadOpener.readerPackages(false,false).isEmpty())
    }

    @Test fun androidManifestQueriesBothKnownReaderPackages() {
        val manifest = String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/AndroidManifest.xml")),java.nio.charset.StandardCharsets.UTF_8)
        assertTrue(manifest.contains("jp.co.airfront.android.a2chMate"))
        assertTrue(manifest.contains("jp.co.airfront.android.a2chMate.haiagaru"))
    }

    @Test fun acceptsFiveChThreadAndKeepsResponseNumber(){
        val url = "https://egg.5ch.net/test/read.cgi/wmotenai/1792649855/46"
        assertEquals(url,ThreadOpener.validated5chThreadUrl(url))
        val io = "http://egg.5ch.io/test/read.cgi/android/1792500780/334"
        assertEquals(io,ThreadOpener.validated5chThreadUrl(io))
        val range = "https://egg.5ch.net/test/read.cgi/android/1792500780/l50"
        assertEquals(range,ThreadOpener.validated5chThreadUrl(range))
    }

    @Test fun rejectsUnsafeAndNonThreadFiveChLinks(){
        assertEquals("",ThreadOpener.validated5chThreadUrl("https://hissi.org/read.php/android/20261023/x.html"))
        assertEquals("",ThreadOpener.validated5chThreadUrl("https://www.5ch.net/"))
        assertEquals("",ThreadOpener.validated5chThreadUrl("https://5ch.net.evil.example/test/read.cgi/android/1792500780/3"))
        assertEquals("",ThreadOpener.validated5chThreadUrl("https://someone@egg.5ch.net/test/read.cgi/android/1792500780/3"))
        assertEquals("",ThreadOpener.validated5chThreadUrl("file:///test/read.cgi/android/1792500780/3"))
        assertEquals("",ThreadOpener.validated5chThreadUrl("https://egg.5ch.net/test/read.cgi/android/1792500780/3?x=y"))
    }

    @Test fun threadPreferencesAreSharedAndHaveManualReset() {
        val settings = String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/AppSettings.kt")),
            java.nio.charset.StandardCharsets.UTF_8)
        val opener = String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/ThreadOpener.kt")),
            java.nio.charset.StandardCharsets.UTF_8)
        val screen = String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
            "src/main/java/com/chikuwadon/hissidroidplus/SettingsActivity.kt")),
            java.nio.charset.StandardCharsets.UTF_8)
        assertTrue(settings.contains("THREAD_OPEN_MODE"))
        assertTrue(opener.contains("AppSettings.threadOpenMode(activity)"))
        assertTrue(opener.contains("chooseWithAlways"))
        assertTrue(opener.contains("validated5chThreadUrl(raw)"))
        assertTrue(screen.contains("スレの開き方"))
        assertTrue(screen.contains("リンクの開き方"))
        assertTrue(screen.indexOf("スレの開き方")<screen.indexOf("リンクの開き方"))
        assertTrue(screen.contains("毎回選択"))
        assertTrue(screen.contains("AppSettings.setThreadOpenMode(this, AppSettings.THREAD_MODES[it])"))
    }

    @Test fun validatesWithoutUnknownHost(){
        assertTrue(ThreadOpener.chMateUrls("https://unknown.example/test/read.cgi/liveedge/1792741575/").isEmpty())
        assertTrue(ThreadOpener.chMateUrls("https://hissi.org/read.php/android/20261023/x.html").isEmpty())
        assertTrue(ThreadOpener.chMateUrls("https://bbs.eddibb.cc/other").isEmpty())
    }
}
