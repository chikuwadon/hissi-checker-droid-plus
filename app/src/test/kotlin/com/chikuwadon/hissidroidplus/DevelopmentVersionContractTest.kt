package com.chikuwadon.hissidroidplus

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class DevelopmentVersionContractTest {
    private fun projectFile(path: String): String {
        return String(Files.readAllBytes(Paths.get("../" + path)),
            StandardCharsets.UTF_8)
    }

    @Test fun developmentVersionMatches140Rc1() {
        val gradle = projectFile("app/build.gradle")
        assertTrue(gradle.contains("debuggable = false"))
        assertTrue(gradle.contains("minifyEnabled = true"))
        assertTrue(gradle.contains("shrinkResources = true"))
        assertTrue(gradle.contains("versionCode = 149"))
        assertTrue(gradle.contains("versionName = '1.4.0-rc.1'"))
        assertTrue(gradle.contains("testImplementation 'org.json:json:20261213'"))
        assertFalse(gradle.contains("implementation 'org.json:json:20261213'"))
        assertTrue(projectFile("settings.gradle").contains("includeGroup('org.json')"))
        val menu = projectFile(
            "app/src/main/java/com/chikuwadon/hissidroidplus/ThemedMenu.kt")
        assertTrue(menu.contains("PackageQueries.packageInfo(a.packageManager, a.packageName).versionName"))
        assertTrue(menu.contains("Hissi Checker Droid Plus  /  v"))
    }

    @Test fun artifactContainsVersionedApkFilenameNotAppRelease() {
        val workflow = projectFile(".github/workflows/public-ci.yml")
        val filename = "HissiCheckerDroidPlus-v1.4.0-rc.1.apk"
        assertTrue(workflow.contains("name: hissi-checker-droid-plus-v1.4.0-rc.1-signed"))
        assertTrue(workflow.contains("app/build/outputs/apk/release/" + filename))
        assertTrue(workflow.contains("mv app/build/outputs/apk/release/app-release.apk"))
        assertTrue(workflow.contains("apksigner\" verify --verbose"))
        assertTrue(workflow.contains("/certificate SHA-256 digest:/"))
        assertFalse(workflow.contains("(Signer #1|V2 Signer): certificate SHA-256 digest:"))
        assertTrue(workflow.contains("gh release download v1.3.2"))
        assertFalse(workflow.contains("publish-v1-3-0:"))
        assertFalse(workflow.contains("gh release create v1.3.2"))
    }
}
