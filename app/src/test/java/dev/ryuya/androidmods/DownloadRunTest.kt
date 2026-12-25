package dev.ryuya.androidmods

import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class DownloadRunTest {
    @Test
    fun cancellationBeforeVerificationSkipsBothStages() {
        val run = DownloadRun(1)
        run.cancel()
        assertThrows(InterruptedIOException::class.java) {
            run.verifyAndCommit({ fail("Unexpected verification") }, { fail("Unexpected commit") })
        }
    }

    @Test
    fun cancellationDuringVerificationPreventsMoveAndMetadataSave() {
        val run = DownloadRun(2)
        val started = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val worker = Executors.newSingleThreadExecutor()
        try {
            val result = worker.submit<Boolean> {
                var committed = false
                assertThrows(InterruptedIOException::class.java) {
                    run.verifyAndCommit({
                        started.countDown()
                        assertTrue(finish.await(5, TimeUnit.SECONDS))
                    }, { committed = true })
                }
                committed
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            run.cancel()
            finish.countDown()
            assertFalse(result.get(5, TimeUnit.SECONDS))
        } finally {
            finish.countDown()
            worker.shutdownNow()
        }
    }

    @Test
    fun cancellationAndCommitAreMutuallyExclusive() {
        val run = DownloadRun(3)
        val worker = Executors.newSingleThreadExecutor()
        val attempting = CountDownLatch(1)
        try {
            run.verifyAndCommit({ 17 }) { value ->
                assertEquals(17, value)
                assertTrue(Thread.holdsLock(run))
                worker.execute {
                    attempting.countDown()
                    run.cancel()
                }
                assertTrue(attempting.await(5, TimeUnit.SECONDS))
                assertFalse(run.canceled)
            }
            worker.shutdown()
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS))
            assertTrue(run.canceled)
        } finally {
            worker.shutdownNow()
        }
    }

    @Test
    fun timeoutDisconnectsActiveRequestAndRejectsRedirects() {
        val run = DownloadRun(4)
        val disconnected = CountDownLatch(1)
        val connection = object : HttpURLConnection(URL("https://github.com/")) {
            override fun connect() {}
            override fun disconnect() = disconnected.countDown()
            override fun usingProxy() = false
        }
        run.track(connection)
        run.cancel()
        assertTrue(disconnected.await(5, TimeUnit.SECONDS))
        assertThrows(InterruptedIOException::class.java) { run.track(connection) }
    }
}
