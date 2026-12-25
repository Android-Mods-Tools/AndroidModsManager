package dev.ryuya.androidmods

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.HexFormat
import kotlin.jvm.JvmStatic
import org.json.JSONObject

/** APK 由来の任意のリリース情報。新しい版のためのカタログ編集は不要。 */
object ReleaseMetadata {
    @JvmStatic
    fun apply(
        app: AppEntry,
        release: Release,
        pkg: String?,
        apk: String?,
        code: Long,
        version: String,
        sha: String,
    ): Release {
        val asset = requireNotNull(release.apk)
        require(
            app.packageName == pkg && asset.name == apk && code > 0 &&
                !TextCompatibility.isBlank(version) && version.length <= 200 &&
                sha.matches(Regex("[a-fA-F0-9]{64}"))
        ) { "Metadata does not match the release APK" }
        val apiDigest = requireNotNull(asset.digest)
        require(!apiDigest.startsWith("sha256:") || apiDigest.substring(7).equals(sha, ignoreCase = true)) {
            "APK digest mismatch"
        }
        return release.copy(
            apk = asset.copy(digest = "sha256:$sha"),
            versionCode = code,
            versionName = version,
        )
    }

    internal data class Feed(val releases: List<Release>, val metadataPending: Boolean)

    internal fun load(
        context: Context,
        app: AppEntry,
        releases: List<Release?>,
        online: Boolean,
    ): Feed = enrich(releases) { read(context, app, it, online) }

    /** 一覧の取得成否と個々のメタデータの欠落を分け、次回の 304 でも補完する。 */
    internal fun enrich(releases: List<Release?>, read: (Release) -> Release): Feed {
        val candidates = ReleasePolicy.metadataCandidates(releases)
        var pending = false
        val result = releases.filterNotNull().map { release ->
            if (release.metadata == null || release !in candidates) return@map release
            try {
                read(release)
            } catch (_: Exception) {
                pending = true
                release
            }
        }
        return Feed(result, pending)
    }

    private fun cacheName(asset: Release.Asset): String {
        val key = hash((asset.url + "\n" + asset.digest).toByteArray(StandardCharsets.UTF_8))
        return "metadata-$key.json"
    }

    /** 全リポジトリの読み書きが終了してから、参照外の古いファイルだけを整理する。 */
    internal fun prune(folder: File, active: Sequence<Release>, keepUnused: Int = 16) {
        val referenced = active.mapNotNull { it.metadata?.let(::cacheName) }.toSet()
        val pattern = Regex("metadata-[0-9a-f]{64}[.]json")
        folder.listFiles().orEmpty()
            .filter { it.isFile && pattern.matches(it.name) && it.name !in referenced }
            .sortedByDescending { it.lastModified() }
            .drop(keepUnused)
            .forEach { it.delete() }
    }

    @JvmStatic
    @Throws(Exception::class)
    private fun read(context: Context, app: AppEntry, release: Release, online: Boolean): Release {
        val asset = requireNotNull(release.metadata)
        require(ReleasePolicy.downloadUrl(app.repo, asset.url) && asset.size in 1L..16384L) {
            "Invalid metadata asset"
        }
        val cache = File(context.filesDir, cacheName(asset))
        if (cache.isFile && (!online || asset.digest.orEmpty().startsWith("sha256:"))) {
            try {
                return ReleaseMetadata.parse(app, release, Io.read(cache))
            } catch (invalidCache: Exception) {
                if (!online) throw invalidCache
            }
        }
        check(online) { "No cached release metadata" }
        val raw = requireNotNull(Network.text(asset.url, null, 16384)?.text)
        val parsed = parse(app, release, raw)
        Io.write(cache, raw)
        return parsed
    }

    @JvmStatic
    @Throws(Exception::class)
    private fun parse(app: AppEntry, release: Release, raw: String): Release {
        val bytes = raw.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= 16384) { "Metadata too large" }
        val digest = requireNotNull(release.metadata?.digest)
        require(!digest.startsWith("sha256:") || hash(bytes).equals(digest.substring(7), ignoreCase = true)) {
            "Metadata digest mismatch"
        }
        val value = JSONObject(raw)
        require(value.getInt("schema") == 1) { "Unknown metadata schema" }
        val code = value.get("versionCode").toString()
        require(code.matches("[1-9][0-9]{0,18}".toRegex())) { "Invalid APK build number" }
        return ReleaseMetadata.apply(
            app,
            release,
            value.getString("packageName"),
            value.getString("apk"),
            code.toLong(),
            value.getString("versionName"),
            value.getString("sha256"),
        )
    }

    @JvmStatic
    @Throws(Exception::class)
    private fun hash(data: ByteArray): String {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))
    }
}
