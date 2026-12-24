package srv.scrtvwr.media.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class HttpDirectoryDownloadTest {
    @Test
    fun outputDestinationReceivesBytesAndProgressAndIsClosed() = runBlocking {
        val payload = ByteArray(180_000) { (it % 251).toByte() }
        TestHttpServer(mapOf("file.bin" to payload)).use { server ->
            val output = TrackingOutput()
            var progress = 0L to -1L
            HttpDirectoryClient.download(server.url("file.bin"), { output }) { bytes, total -> progress = bytes to total }

            assertArrayEquals(payload, output.toByteArray())
            assertEquals(payload.size.toLong() to payload.size.toLong(), progress)
            assertTrue(output.closed)
        }
    }

    @Test
    fun httpFailureDoesNotOpenDestination() = runBlocking {
        TestHttpServer(emptyMap()).use { server ->
            var opened = false
            val result = runCatching {
                HttpDirectoryClient.download(server.url("missing.bin"), {
                    opened = true
                    TrackingOutput()
                })
            }

            assertTrue(result.exceptionOrNull() is IOException)
            assertFalse(opened)
        }
    }

    @Test
    fun truncatedResponseFailsAndClosesDestination() = runBlocking {
        TestHttpServer(mapOf("file.bin" to byteArrayOf(1, 2, 3)), declaredFileLength = 10).use { server ->
            val output = TrackingOutput()
            val result = runCatching { HttpDirectoryClient.download(server.url("file.bin"), { output }) }

            assertTrue(result.exceptionOrNull() is IOException)
            assertTrue(output.closed)
        }
    }

    @Test
    fun cancellationClosesOutputAndPropagates() = runBlocking {
        TestHttpServer(mapOf("file.bin" to ByteArray(180_000))).use { server ->
            val output = TrackingOutput()
            val result = runCatching {
                HttpDirectoryClient.download(server.url("file.bin"), { output }) { bytes, _ ->
                    if (bytes > 0) throw CancellationException("User cancelled")
                }
            }

            assertTrue(result.exceptionOrNull() is CancellationException)
            assertTrue(output.closed)
        }
    }

    @Test
    fun cancellingFolderScanDisconnectsWhileWaitingForHeaders() = runBlocking {
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val requested = CountDownLatch(1)
            val release = CountDownLatch(1)
            thread(isDaemon = true) {
                server.accept().use { socket ->
                    socket.getInputStream().bufferedReader().readLine()
                    requested.countDown()
                    release.await(5, TimeUnit.SECONDS)
                }
            }
            val scan = async(Dispatchers.IO) { HttpDirectoryClient.listForDownload("http://127.0.0.1:${server.localPort}/") }
            try {
                assertTrue(withContext(Dispatchers.IO) { requested.await(3, TimeUnit.SECONDS) })
                withTimeout(3_000) { scan.cancelAndJoin() }
                assertTrue(scan.isCancelled)
            } finally {
                release.countDown()
                scan.cancelAndJoin()
            }
        }
    }

    private class TrackingOutput : ByteArrayOutputStream() {
        var closed = false
        override fun close() {
            closed = true
            super.close()
        }
    }
}
