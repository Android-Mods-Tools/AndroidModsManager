package dev.ryuya.androidmods

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.jvm.JvmField
import kotlin.jvm.JvmRecord
import kotlin.jvm.JvmStatic

object Network {
    @JvmStatic
    @Throws(IOException::class)
    fun open(
        address: String?, accept: String?, etag: String?,
        onConnect: (HttpURLConnection) -> Unit = {},
    ): HttpURLConnection =
        openWithFactory(address, accept, etag, onConnect = onConnect) { it.openConnection() as HttpURLConnection }

    internal fun openWithFactory(
        initialAddress: String?,
        accept: String?,
        etag: String?,
        token: String? = null,
        onConnect: (HttpURLConnection) -> Unit = {},
        create: (URL) -> HttpURLConnection,
    ): HttpURLConnection {
        val origin = URL(initialAddress)
        var url = origin
        var authorize = token != null && origin.host == "api.github.com"
        for (redirects in 0..5) {
            val host = url.host
            val api = host == "api.github.com"
            if (url.protocol != "https" || url.userInfo != null || url.port !in listOf(-1, 443) ||
                !(api || host == "github.com" || host.endsWith(".githubusercontent.com"))
            ) throw IOException("Unsupported download origin")
            val connection = create(url)
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 20000
                connection.setRequestProperty("User-Agent", "AndroidModsManager/" + BuildConfig.VERSION_NAME)
                connection.setRequestProperty("Accept", accept)
                if (api) {
                    connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    if (authorize) {
                        connection.useCaches = false
                        connection.setRequestProperty("Authorization", "Bearer $token")
                    }
                }
                if (host == origin.host && !etag.isNullOrEmpty())
                    connection.setRequestProperty("If-None-Match", etag)
                onConnect(connection)
                val status = connection.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Missing redirect")
                    connection.disconnect()
                    url = URL(url, location)
                    authorize = authorize && url.host == "api.github.com"
                    continue
                }
                if (status == 200 || status == 304) return connection
                throw Failure(status, if (api) retryAt(connection, status) else 0)
            } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
        }
        throw IOException("Too many redirects")
    }

    private fun retryAt(connection: HttpURLConnection, status: Int): Long {
        val remaining = connection.getHeaderField("X-RateLimit-Remaining")
        val retryAfter = connection.getHeaderField("Retry-After")
        val secondary = status == 403 && remaining != "0" && retryAfter == null &&
            runCatching {
                connection.errorStream?.use { input ->
                    String(input.readNBytes(2048), StandardCharsets.UTF_8)
                        .contains("secondary rate limit", ignoreCase = true)
                } ?: false
            }.getOrDefault(false)
        return GitHubRefreshPolicy.retryAt(
            status, remaining, connection.getHeaderField("X-RateLimit-Reset"),
            retryAfter, secondary, System.currentTimeMillis(),
        )
    }

    @JvmStatic
    @Throws(IOException::class)
    fun text(
        url: String?, etag: String?, limit: Int, token: String? = null,
        onConnect: (HttpURLConnection) -> Unit = {},
    ): Response? {
        val c = openWithFactory(url, "application/vnd.github+json", etag, token, onConnect) {
            it.openConnection() as HttpURLConnection
        }
        try {
            val status = c.responseCode
            val retryAt = if (c.url.host == "api.github.com") retryAt(c, status) else 0
            if (status == 304) return Response("", c.getHeaderField("ETag") ?: etag, true, retryAt)
            c.inputStream.use { input ->
                ByteArrayOutputStream().use { out ->
                    val bytes = ByteArray(8192)
                    while (true) {
                        val size = input.read(bytes)
                        if (size == -1) break
                        if (out.size() + size > limit) throw IOException("Response too large")
                        out.write(bytes, 0, size)
                    }
                    return Response(out.toString(StandardCharsets.UTF_8), c.getHeaderField("ETag"), false, retryAt)
                }
            }
        } finally {
            c.disconnect()
        }
    }

    @JvmRecord
    data class Response(val text: String?, val etag: String?, val unchanged: Boolean, val retryAt: Long = 0)

    class Failure(@JvmField val status: Int, @JvmField val retryAt: Long) : IOException("HTTP $status")
}
