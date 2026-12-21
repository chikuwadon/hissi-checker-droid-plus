package com.chikuwadon.hissidroidplus

import java.util.ArrayDeque
import java.util.concurrent.Executor
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class LatestTaskQueueTest {
    private class Manual : Executor {
        val tasks = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { tasks.addLast(command) }
        fun drain() { while (tasks.isNotEmpty()) tasks.removeFirst().run() }
    }
    @Test fun burstRetainsOnlyLatestPerKeyAndOneScheduledRunner() {
        val executor = Manual()
        val queue = LatestTaskQueue<String>(executor)
        val observed = mutableListOf<Pair<String, Int>>()
        repeat(100_000) { i ->
            queue.submit("id") { observed.add("id" to i) }
            queue.submit("archive") { observed.add("archive" to i) }
        }
        assertEquals(1, executor.tasks.size)
        executor.drain()
        assertEquals(listOf("id" to 99999, "archive" to 99999), observed)
    }
    @Test fun removalAndReentrantSubmissionsDoNotLoseNewestTasks() {
        val executor = Manual()
        val queue = LatestTaskQueue<String>(executor)
        val observed = mutableListOf<Int>()
        queue.submit("id") {
            observed.add(1)
            queue.submit("id") { observed.add(2) }
            queue.submit("id") { observed.add(3) }
            queue.remove("archive")
        }
        queue.submit("archive") { observed.add(99) }
        executor.drain()
        assertEquals(listOf(1, 3), observed)
        queue.submit("id") { observed.add(4) }
        executor.drain()
        assertEquals(listOf(1, 3, 4), observed)
    }
    @Test fun rejectedInitialScheduleCanRetry() {
        val manual = Manual()
        var reject = true
        val executor = Executor { task ->
            if (reject) throw java.util.concurrent.RejectedExecutionException("temporary")
            manual.execute(task)
        }
        val queue = LatestTaskQueue<String>(executor)
        val seen = mutableListOf<Int>()
        assertThrows(java.util.concurrent.RejectedExecutionException::class.java) {
            queue.submit("id") { seen.add(1) }
        }
        reject = false
        queue.submit("archive") { seen.add(2) }
        manual.drain()
        assertEquals(listOf(1, 2), seen)
    }

    @Test fun rejectedFollowupScheduleCanRetry() {
        val manual = Manual()
        var reject = false
        val executor = Executor { task ->
            if (reject) throw java.util.concurrent.RejectedExecutionException("temporary")
            manual.execute(task)
        }
        val queue = LatestTaskQueue<String>(executor)
        val seen = mutableListOf<Int>()
        queue.submit("id") { seen.add(1) }
        queue.submit("archive") { seen.add(2) }
        reject = true
        assertThrows(java.util.concurrent.RejectedExecutionException::class.java) {
            manual.tasks.removeFirst().run()
        }
        reject = false
        queue.submit("new") { seen.add(3) }
        manual.drain()
        assertEquals(listOf(1, 2, 3), seen)
    }

    @Test fun exceptionDoesNotStrandOtherKey() {
        val executor = Manual()
        val queue = LatestTaskQueue<String>(executor)
        var ran = false
        queue.submit("id") { error("test failure") }
        queue.submit("archive") { ran = true }
        assertThrows(IllegalStateException::class.java) { executor.tasks.removeFirst().run() }
        executor.drain()
        assertTrue(ran)
    }
}
