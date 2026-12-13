package com.chikuwadon.hissidroidplus

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class HttpResponseReaderTest {
    @Test fun exactLimitAndEmptyResponseAreAccepted() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(bytes, HttpResponseReader.read(ByteArrayInputStream(bytes), 4, 4))
        assertArrayEquals(bytes, HttpResponseReader.read(ByteArrayInputStream(bytes), 4, -1))
        assertEquals(0, HttpResponseReader.read(ByteArrayInputStream(ByteArray(0)), 4, 0).size)
    }

    @Test fun declaredOversizeIsRejectedBeforeRead() {
        val stream =  object : InputStream() {
            override fun read(): Int { throw AssertionError("unexpected read") }
        }
        try {
            HttpResponseReader.read(stream, 4, 5)
            fail("oversized response accepted")
        } catch (expected: IOException) {
            assertEquals("HTMLが大きすぎます", expected.message)
        }
    }

    @Test fun streamedOversizeIsRejectedEvenWithoutContentLength() {
        try {
            HttpResponseReader.read(ByteArrayInputStream(ByteArray(5)), 4, -1)
            fail("oversized response accepted")
        } catch (expected: IOException) {
            assertEquals("HTMLが大きすぎます", expected.message)
        }
    }

    @Test fun zeroLengthReadMakesProgress() {
        val stream =  object : InputStream() {
            var position = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int { return 0 }
            override fun read(): Int { return if (position < 3) ++position else -1 }
        }
        assertArrayEquals(byteArrayOf(1, 2, 3), HttpResponseReader.read(stream, 3, -1))
    }

    @Test fun interruptedThreadStopsWithoutClearingFlag() {
        Thread.currentThread().interrupt()
        try {
            HttpResponseReader.read(ByteArrayInputStream(byteArrayOf(1)), 4, 1)
            fail("interruption ignored")
        } catch (expected: InterruptedIOException) {
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    @Test fun interruptionDuringReadStopsBeforeAppending() {
        val stream =  object : InputStream() {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                Thread.currentThread().interrupt()
                b[off] = 7
                return 1
            }
            override fun read(): Int { return 7 }
        }
        try {
            HttpResponseReader.read(stream, 4, -1)
            fail("interruption ignored")
        } catch (expected: InterruptedIOException) {
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

    @Test fun diagnosticsRemainSeparateAcrossWorkers() {
        val diagnostics =  HttpRequestDiagnostics()
        val first =  CountDownLatch(1)
        val second =  CountDownLatch(1)
        val a = AtomicReference<String>()
        val b = AtomicReference<String>()
        val one =  Thread {
            diagnostics.set("HTTP=200")
            first.countDown()
            try {
                if (second.await(3, TimeUnit.SECONDS)) a.set(diagnostics.get())
            } catch (e: InterruptedException) { Thread.currentThread().interrupt() }
        }
        val two =  Thread {
            try {
                if (first.await(3, TimeUnit.SECONDS)) {
                    diagnostics.set("HTTP=503")
                    b.set(diagnostics.get())
                }
            } catch (e: InterruptedException) { Thread.currentThread().interrupt() }
            finally { second.countDown() }
        }
        one.start()
        two.start()
        one.join(4000)
        two.join(4000)
        assertFalse(one.isAlive)
        assertFalse(two.isAlive)
        assertEquals("HTTP=200", a.get())
        assertEquals("HTTP=503", b.get())
        assertEquals("未取得", diagnostics.get())
    }
}
