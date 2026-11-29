package com.chikuwadon.hissidroidplus

/** Main-thread request ownership; a stale completion cannot unlock a newer request. */
internal class HomeRequestGate {
    private var generation = 0L
    var busy = false
        private set

    fun begin(): Long {
        check(!busy)
        busy = true
        return ++generation
    }

    fun finish(request: Long): Boolean {
        if (!busy || request != generation) return false
        busy = false
        return true
    }

    fun invalidate() {
        generation++
        busy = false
    }
}
