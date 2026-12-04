package dev.ryuya.androidmods

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.*
import org.junit.Test

class NetworkCleanupTest {
    private class Connection(
        url: URL,
        val status: Int,
        val failure: Boolean = false,
        val headers: Map<String, String> = emptyMap(),
    ) : HttpURLConnection(url) {
        var closed = false

        override fun disconnect() {
            closed = true
        }

        override fun usingProxy() = false

        override fun connect() {}

        override fun getResponseCode(): Int {
            if (failure) throw IOException("network lost while connecting")
            return status
        }

        override fun getHeaderField(name: String?): String? = headers[name]
    }

    @Test
    fun connectingFailureClosesTheCreatedConnection() {
        val c = Connection(URL("https://api.github.com/test"), 200, true)
        try {
            Network.openWithFactory(c.url.toString(), "application/json", null) { c }
            fail("I/O error required")
        } catch (_: IOException) {}
        assertTrue(c.closed)
    }

    @Test
    fun aRateLimitWithoutResetMetadataKeepsTheHttpFailureAndCloses() {
        val c = Connection(URL("https://api.github.com/test"), 429)
        try {
            Network.openWithFactory(c.url.toString(), "application/json", null) { c }
            fail("Rate limit required")
        } catch (error: Network.Failure) {
            assertEquals(429, error.status)
            assertTrue(error.retryAt > System.currentTimeMillis())
        }
        assertTrue(c.closed)
    }

    @Test
    fun redirectWithoutLocationClosesTheConnection() {
        val c = Connection(URL("https://api.github.com/test"), 302)
        try {
            Network.openWithFactory(c.url.toString(), "application/json", null) { c }
            fail("Missing redirect required")
        } catch (_: IOException) {}
        assertTrue(c.closed)
    }

    @Test
    fun successfulConnectionRemainsOwnedByTheCaller() {
        val c = Connection(URL("https://api.github.com/test"), 200)
        assertSame(c, Network.openWithFactory(c.url.toString(), "application/json", null) { c })
        assertFalse(c.closed)
        assertEquals(15000, c.connectTimeout)
        assertEquals(20000, c.readTimeout)
        c.disconnect()
    }
    @Test
    fun credentialsDoNotFollowCrossHostRedirects() {
        val api = URL("https://api.github.com/start")
        val assets = URL("https://release-assets.githubusercontent.com/file")
        val next = URL("https://api.github.com/next")
        val start = Connection(api, 302, headers = mapOf("Location" to assets.toString()))
        val crossHost = Connection(assets, 302, headers = mapOf("Location" to next.toString()))
        val done = Connection(next, 200)
        val hops = mapOf(api.toString() to start, assets.toString() to crossHost, next.toString() to done)

        assertSame(done, Network.openWithFactory(api.toString(), "application/json", "etag", "test-token") {
            hops.getValue(it.toString())
        })
        assertEquals("Bearer test-token", start.getRequestProperty("Authorization"))
        assertEquals("etag", start.getRequestProperty("If-None-Match"))
        assertNull(crossHost.getRequestProperty("Authorization"))
        assertNull(crossHost.getRequestProperty("If-None-Match"))
        assertNull(done.getRequestProperty("Authorization"))
        assertTrue(start.closed)
        assertTrue(crossHost.closed)
    }
}
