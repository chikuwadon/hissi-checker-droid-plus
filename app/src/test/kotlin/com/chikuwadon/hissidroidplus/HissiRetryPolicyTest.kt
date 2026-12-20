package com.chikuwadon.hissidroidplus
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class HissiRetryPolicyTest {
    private val URL = "http://hissi.org/read.php/android/20261023/ABC.html"
    @Test fun httpStatusDoesNotRetry(){
        for (status in intArrayOf(403,404,429,500,503))
            assertFalse(HissiRetryPolicy.shouldRetry(URL,IOException("HTTP "+status)))
    }
    @Test fun actualTransportErrorsRetry(){
        assertTrue(HissiRetryPolicy.shouldRetry(URL,SocketTimeoutException()))
        assertTrue(HissiRetryPolicy.shouldRetry(URL,IOException("wrapped",ConnectException())))
        assertTrue(HissiRetryPolicy.shouldRetry(URL,NoRouteToHostException()))
        assertFalse(HissiRetryPolicy.shouldRetry(URL,IOException("Unexpected EOF")))
    }
    @Test fun noRetryOnOtherHosts(){
        assertFalse(HissiRetryPolicy.shouldRetry("https://hissi.org/read.php/android/20261023/x.html",ConnectException()))
        assertFalse(HissiRetryPolicy.shouldRetry("http://hissi.org.evil.test/read.php/android/20261023/x.html",ConnectException()))
    }
    @Test fun interruptedWorkerNeverRetriesEvenAfterSocketFailure() {
        Thread.currentThread().interrupt()
        try {
            assertFalse(HissiRetryPolicy.shouldRetry(URL, SocketTimeoutException()))
            assertTrue(Thread.currentThread().isInterrupted)
        } finally {
            Thread.interrupted()
        }
    }

}
