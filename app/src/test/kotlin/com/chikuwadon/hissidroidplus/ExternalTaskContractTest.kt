package com.chikuwadon.hissidroidplus

import java.nio.file.Files
import java.nio.file.Paths
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ExternalTaskContractTest {
    private fun source(name: String) =
        Files.readString(Paths.get("src/main/java/com/chikuwadon/hissidroidplus/$name.kt"))

    @Test fun allOutboundLaunchesUseReaderTaskWithoutClearingHistory() {
        val task = source("ExternalTask")
        assertTrue(task.contains("addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)"))
        assertTrue(task.contains("startActivity(intent.forExternalTask())"))
        for (name in listOf("ThreadOpener", "ExternalThreadApps", "BrowserLauncher", "ThemedMenu")) {
            val route = source(name)
            assertTrue(route.contains(".startExternal("), name)
            assertFalse(route.contains(".startActivity("), name)
            for (flag in listOf("CLEAR_TASK", "CLEAR_TOP", "MULTIPLE_TASK", "NEW_DOCUMENT"))
                assertFalse((task + route).contains("FLAG_ACTIVITY_$flag"), name)
        }
    }

    @Test fun chooserTargetsAlsoCarryTaskFlag() {
        assertTrue(source("BrowserLauncher").contains("createChooser(base.forExternalTask()"))
        assertTrue(source("ExternalThreadApps").contains("handler.activityName)).forExternalTask()"))
        assertFalse(source("MainNavigation").contains("startExternal("))
    }

    @Test fun settingsActionsUseOneFlatSurfaceAndKeepFeedback() {
        val row = source("MainSectionActivity").substringAfter("fun row(").substringBefore("return item")
        assertTrue(row.contains("R.drawable.ic_setting_next"))
        assertTrue(row.contains("TouchFeedback.foreground"))
        assertFalse(row.contains("sub_action_background"))
        assertTrue(row.contains("separator(body)"))
        assertEquals(3, source("SettingsActivity").split("separator(body)").size - 1)
    }
}
