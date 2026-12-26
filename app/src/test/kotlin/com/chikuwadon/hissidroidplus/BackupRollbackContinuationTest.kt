package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class BackupRollbackContinuationTest {
    @Test fun rollbackContinuesAfterIndependentStoreFailure() {
        val events = mutableListOf<String>()
        val original = IllegalArgumentException("apply")
        val rollbackFailure = IllegalStateException("store")
        val error = assertThrows(IllegalStateException::class.java) {
            BackupIntegrity.applyWithRollback({
                events.add("apply")
                throw original
            }, listOf<() -> Unit>(
                { events.add("history") },
                { events.add("preferences"); throw rollbackFailure },
                { events.add("results") }
            ))
        }
        assertEquals(listOf("apply", "history", "preferences", "results"), events)
        assertSame(original, error.cause)
        assertSame(rollbackFailure, original.suppressed.single())
    }
}
