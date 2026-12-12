package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Assertions.*
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import org.w3c.dom.NodeList

class ExternalLinkContractTest {
    private val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    @Test fun resultsAreExternallyLaunchableWithoutRouter() {
        val path = java.nio.file.Paths.get("src/main/AndroidManifest.xml")
        val xml = String(Files.readAllBytes(path),StandardCharsets.UTF_8)
        assertFalse(xml.contains("LinkRouterActivity"), "Avoid intermediate trampoline activities")
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
        val doc = factory.newDocumentBuilder().parse(path.toFile())
        val activities = doc.getElementsByTagName("activity")
        var result: Element? = null
        for (i in 0 until activities.length){
            val element = activities.item(i) as Element
            if(".ResultActivity".equals(element.getAttributeNS(ANDROID_NS,"name")))result=element
        }
        assertNotNull(result)
        val resultElement = requireNotNull(result)
        assertEquals("true",resultElement.getAttributeNS(ANDROID_NS,"exported"))
        val signatures = resultElement.textContent
        // Nested <action> tags have no text verify their attributes individually.
        val actions = resultElement.getElementsByTagName("action")
        var view = false
        var send = false
        for (i in 0 until actions.length){
            val name = (actions.item(i) as Element).getAttributeNS(ANDROID_NS,"name")
            view = view or "android.intent.action.VIEW".equals(name)
            send = send or "android.intent.action.SEND".equals(name)
        }
        assertTrue(view, "Must support deep links from ChMate")
        assertTrue(send, "Must support text/plain sharing")
        assertTrue(xml.contains("hissi.org"))
        assertTrue(xml.contains("kyodemo.net"))
        assertTrue(xml.contains("android:mimeType=\"text/*\""), "ChMate uses text/* MIME matching")
    }

    @Test fun parsesChMateUrlVariants() {
        for (url in arrayOf(
            "http://hissi.org/read.php/android/20261022/example.html",
            "https://hissi.org/read.php/android/20261022/example.html",
            "https://www.hissi.org/read.php/android/20261022/example.html")){
            assertEquals(CheckerQuery.Site.HISSI,requireNotNull(CheckerQuery.parseUrl(url)).site)
        }
    }
}
