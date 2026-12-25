package dev.ryuya.androidmods

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object Io {
    fun read(file: File): String = file.readText(Charsets.UTF_8)

    fun write(file: File, value: String) {
        val temp = File.createTempFile("cache-", ".tmp", file.absoluteFile.parentFile)
        try {
            temp.outputStream().use {
                it.write(value.toByteArray(Charsets.UTF_8))
                it.fd.sync()
            }
            Files.move(
                temp.toPath(), file.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            temp.delete()
        }
    }

    /** 破損した本体に古い ETag を使い続けない。再取得は条件なしの一回に限る。 */
    internal fun <T> refresh(
        cache: File,
        etag: String?,
        saveTag: (String?) -> Unit,
        fetch: (String?) -> Network.Response,
        parse: (String) -> T,
    ): T {
        var response = fetch(etag.takeIf { cache.isFile })
        if (response.unchanged) {
            val cached = runCatching { parse(read(cache)) }
            if (cached.isSuccess) {
                saveTag(response.etag ?: etag)
                return cached.getOrThrow()
            }
            saveTag(null)
            response = fetch(null)
            if (response.unchanged) throw IOException("Unexpected 304 without cache")
        }
        val parsed = try {
            val raw = requireNotNull(response.text)
            parse(raw).also { write(cache, raw) }
        } catch (failure: Exception) {
            saveTag(null)
            throw failure
        }
        saveTag(response.etag)
        return parsed
    }
}
