package com.chikuwadon.hissidroidplus

import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException

/** A worker sees its own most recent request, not another screen's concurrent response. */
internal class HttpRequestDiagnostics {
    private val local = ThreadLocal<String>()
    fun get(): String = local.get() ?: "未取得"
    fun set(value: String) = local.set(value)
}

/** Bounded response buffering; deliberately independent of Android and HTTP connections. */
object HttpResponseReader {
    @JvmStatic
    @Throws(InterruptedIOException::class)
    fun checkInterrupted() {
        if (Thread.currentThread().isInterrupted) throw InterruptedIOException("通信を中断しました")
    }

    @JvmStatic
    @Throws(IOException::class)
    fun read(input: InputStream, limit: Int, expectedLength: Long): ByteArray {
        require(limit > 0)
        if (expectedLength > limit) throw IOException("HTMLが大きすぎます")
        checkInterrupted()
        // Treat Content-Length as a hint. Never allocate a large body on headers alone.
        var data = ByteArray(if (expectedLength > 0) expectedLength.coerceAtMost(65536L).toInt()
            else minOf(8192, limit))
        var used = 0
        while (true) {
            checkInterrupted()
            if (used < data.size) {
                val n = input.read(data, used, minOf(8192, data.size - used))
                checkInterrupted()
                if (n < 0) break
                if (n > 0) {
                    used += n
                    continue
                }
            }
            // Probe before growing, including at the hard limit and on zero-byte reads.
            val single = input.read()
            checkInterrupted()
            if (single < 0) break
            if (used == limit) throw IOException("HTMLが大きすぎます")
            if (used == data.size) {
                val next = minOf(limit.toLong(), maxOf(8192L, used * 2L))
                data = data.copyOf(next.toInt())
            }
            data[used++] = single.toByte()
        }
        return if (used == data.size) data else data.copyOf(used)
    }
}
