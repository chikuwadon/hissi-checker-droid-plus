package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import java.nio.charset.StandardCharsets
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class AboutAndDocumentationTest {
    private fun read(path: String): String {
        return Files.readString(Paths.get(path), StandardCharsets.UTF_8)
    }
    @Test fun aboutUsesRuntimeVersionAndProviderLabels() {
        val menu = read("src/main/java/com/chikuwadon/hissidroidplus/ThemedMenu.kt")
        assertTrue(menu.contains("PackageQueries.packageInfo(a.packageManager, a.packageName).versionName"))
        assertTrue(menu.contains("ArchiveProvider.entries.joinToString"))
        assertFalse(menu.contains("\uFF0F"))
        assertFalse(read("src/main/java/com/chikuwadon/hissidroidplus/ResultActivity.kt").contains("\uFF0F"))
        assertTrue(menu.contains("日付指定あり / なし"))
        assertTrue(menu.contains("Kotlin / AndroidX"))
        assertTrue(menu.contains("履歴保存件数（100～10,000件・無制限）"))
        assertTrue(menu.contains("過去ログ検索欄の上下配置"))
        assertTrue(menu.contains("Android 8.0以降"))
        assertTrue(menu.contains("/blob/main/PRIVACY.md"))
        assertTrue(menu.contains("/blob/main/CHANGELOG.md"))
    }
    @Test fun docsMatchOfficialRelease() {
        val readme = read("../README.md")
        val changelog = read("../CHANGELOG.md")
        val privacy = read("../PRIVACY.md")
        // A development heading is not a published version. Use the newest exact
        // release heading so the test stays valid on subsequent development branches.
        val published = java.util.regex.Pattern
            .compile("(?m)^## (v[0-9]+\\.[0-9]+\\.[0-9]+)\\r?$").matcher(changelog)
        assertTrue(published.find(), "CHANGELOG must contain an official release heading")
        val release = published.group(1)
        assertTrue(readme.contains("/releases/tag/" + release))
        assertFalse(readme.contains("開発中の" + release))
        assertTrue(readme.contains("最新正式版：" + release))
        assertTrue(readme.contains("/releases/download/" + release + "/HissiCheckerDroidPlus-" + release + ".apk"))
        val buildVersion = java.util.regex.Pattern
            .compile("versionName\\s*=\\s*'([^']+)'").matcher(read("build.gradle"))
        assertTrue(buildVersion.find(), "Gradle must declare versionName")
        if (buildVersion.group(1).matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) {
            assertEquals("v" + buildVersion.group(1), release, "Official build and documentation must match")
        }
        assertTrue(readme.contains("100～10,000件"))
        assertTrue(privacy.contains("100～10,000件"))
        assertTrue(privacy.contains("eddiarchive3rd.boy.jp"))
        assertTrue(privacy.contains("n2ch.net"))
        for (provider in ArchiveProvider.entries)
            assertTrue(readme.contains(provider.label.replace("Kyodemo", "ビュアデモ")), provider.label)
    }
}
