package com.chikuwadon.hissidroidplus

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.Test
import org.junit.Assert.*

class DevelopmentVersionContractTest {
    private fun projectFile(path: String): String {
        return String(Files.readAllBytes(Paths.get("../" + path)),
            StandardCharsets.UTF_8)
    }

    @Test fun releaseVersionIsNewerThanValidatedDev24() {
        val gradle = projectFile("app/build.gradle")
        assertTrue(gradle.contains("versionCode = 121"))
        assertTrue(gradle.contains("versionName = '1.2.1-dev.13'"))
        val menu = projectFile(
            "app/src/main/java/com/chikuwadon/hissidroidplus/ThemedMenu.kt")
        assertTrue(menu.contains("PackageQueries.packageInfo(a.packageManager, a.packageName).versionName"))
        assertTrue(menu.contains("Hissi Checker Droid Plus  /  v"))
    }

    @Test fun artifactContainsVersionedApkFilenameNotAppRelease() {
        val workflow = projectFile(".github/workflows/public-ci.yml")
        val filename = "hissi-checker-droid-plus-v1.2.1-dev.13.apk"
        assertTrue(workflow.contains("name: hissi-checker-droid-plus-v1.2.1-dev.13-signed"))
        assertTrue(workflow.contains("app/build/outputs/apk/release/" + filename))
        assertTrue(workflow.contains("mv app/build/outputs/apk/release/app-release.apk"))
        assertTrue(workflow.contains("apksigner\" verify --verbose"))
    }
}
