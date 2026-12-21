package com.chikuwadon.hissidroidplus

import java.util.concurrent.Executor

/** One running task and at most one pending task per key. Replacing or
 * clearing a pending task releases its captured data immediately. */
internal class LatestTaskQueue<K>(private val executor: Executor) {
    private val pending = LinkedHashMap<K, () -> Unit>()
    private var scheduled = false

    @Synchronized fun submit(key: K, action: () -> Unit) {
        pending[key] = action
        if (!scheduled) {
            scheduled = true
            try {
                executor.execute(::runNext)
            } catch (failure: java.util.concurrent.RejectedExecutionException) {
                scheduled = false
                throw failure
            }
        }
    }

    @Synchronized fun remove(key: K) {
        pending.remove(key)
    }

    private fun runNext() {
        val task = synchronized(this) {
            val next = pending.entries.firstOrNull()
            if (next == null) {
                scheduled = false
                return
            }
            pending.remove(next.key)!!
        }
        // Never hold the queue monitor while invoking an owner callback.
        try {
            task()
        } finally {
            synchronized(this) {
                if (pending.isEmpty()) scheduled = false
                else try {
                    executor.execute(::runNext)
                } catch (failure: java.util.concurrent.RejectedExecutionException) {
                    scheduled = false
                    throw failure
                }
            }
        }
    }
}
