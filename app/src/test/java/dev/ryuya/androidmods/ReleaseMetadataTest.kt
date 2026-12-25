package dev.ryuya.androidmods

import java.nio.file.Files
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Set
import org.junit.Assert.*
import org.junit.Test

class ReleaseMetadataTest {
    private val sha: String? = "a".repeat(64)
    private val app: AppEntry =
        AppEntry(
            "Example",
            "dev.example.app",
            "Example",
            "",
            "device",
            Set.of<String?>("b".repeat(64)),
        )
    private val release: Release =
        Release(
            "v1.0.0-build.2",
            "1.0.0",
            "",
            "",
            "2026-10-25",
            false,
            Release.Asset("app-release.apk", "", "sha256:" + sha, 4096),
            null,
            null,
            0,
            "1.0.0-build.2",
        )

    @Test
    fun apkMetadataDetectsAnotherBuildWithoutCatalogVersionMapping() {
        val parsed =
            ReleaseMetadata.apply(
                app,
                release,
                app.packageName,
                release.apk!!.name,
                3,
                "1.0.0",
                sha!!,
            )
        assertTrue(ReleasePolicy.update(2, "1.0.0", parsed))
        assertFalse(ReleasePolicy.update(3, "1.0.0", parsed))
        assertEquals(3, parsed!!.versionCode)
    }

    @Test
    fun rejectsMetadataForAnotherPackageOrAsset() {
        assertThrows(
            IllegalArgumentException::class.java,
            {
                ReleaseMetadata.apply(
                    app,
                    release,
                    "dev.other.app",
                    release.apk!!.name,
                    3,
                    "1.0.0",
                    sha!!,
                )
            },
        )
        assertThrows(
            IllegalArgumentException::class.java,
            {
                ReleaseMetadata.apply(app, release, app.packageName, "other.apk", 3, "1.0.0", sha!!)
            },
        )
    }

    @Test
    fun rejectsInvalidBuildsAndHashes() {
        assertThrows(
            IllegalArgumentException::class.java,
            {
                ReleaseMetadata.apply(
                    app,
                    release,
                    app.packageName,
                    release.apk!!.name,
                    0,
                    "1.0.0",
                    sha!!,
                )
            },
        )
        assertThrows(
            IllegalArgumentException::class.java,
            {
                ReleaseMetadata.apply(
                    app,
                    release,
                    app.packageName,
                    release.apk!!.name,
                    3,
                    "",
                    sha!!,
                )
            },
        )
        assertThrows(
            IllegalArgumentException::class.java,
            {
                ReleaseMetadata.apply(
                    app,
                    release,
                    app.packageName,
                    release.apk!!.name,
                    3,
                    "1.0.0",
                    "b".repeat(64),
                )
            },
        )
    }

    @Test
    fun ordinaryNewReleasesWorkWithoutOptionalMetadata() {
        assertTrue(ReleasePolicy.update(1, "0.9.0", release))
        assertFalse(ReleasePolicy.update(3, "1.1.0", release))
    }

    @Test
    fun metadataIncludesEqualNumericTagsAndRecentReleasesBeforeChoosingByCode() {
        val metadata = Release.Asset("release-metadata.json", "meta", "", 120)
        val stable = release.copy(tag = "v1.0.0", versionName = "1.0.0", metadata = metadata)
        val rebuild = release.copy(metadata = metadata, published = "2026-10-01")
        val recent = stable.copy(tag = "v0.9.0", versionName = "0.9.0", published = "2026-10-28")
        val backport = recent.copy(tag = "v0.8.0", versionName = "0.8.0", published = "2026-10-27")
        val old = backport.copy(tag = "v0.7.0", versionName = "0.7.0", published = "2025-10-24")
        val preview = stable.copy(tag = "v2.0.0-beta", versionName = "2.0.0-beta", preview = true)
        val visited = mutableSetOf<Release>()
        val feed = ReleaseMetadata.enrich(listOf(stable, old, recent, backport, rebuild, preview)) {
            visited.add(it)
            when (it) {
                preview -> it.copy(versionCode = 19)
                rebuild -> it.copy(versionCode = 18, versionName = "1.0.0")
                stable -> it.copy(versionCode = 17)
                else -> it.copy(versionCode = 16)
            }
        }
        assertEquals(setOf(stable, recent, backport, rebuild, preview), visited)
        assertEquals(rebuild.tag, ReleasePolicy.choose(feed.releases, false)?.tag)
        assertEquals(preview.tag, ReleasePolicy.choose(feed.releases, true)?.tag)
        assertFalse(feed.metadataPending)
    }

    @Test
    fun notModifiedListingRetriesFailedMetadataAndPreservesValidCache() {
        val directory = Files.createTempDirectory("release-feed").toFile()
        try {
            val cache = File(directory, "release.json")
            val url = "https://github.com/Android-Mods-Tools/Example/releases/download/v1"
            val listing = """[{"tag_name":"v1","assets":[
                {"name":"app-release.apk","id":7,"updated_at":"today","size":4096,"digest":"sha256:$sha",
                 "browser_download_url":"$url/app-release.apk"},
                {"name":"release-metadata.json","size":120,"browser_download_url":"$url/release-metadata.json"}
            ]}]"""
            var requests = 0
            var etag: String? = null
            fun refresh(): ReleaseMetadata.Feed {
                val raw = Io.refresh(cache, etag, { etag = it }, { tag ->
                    if (tag == null) Network.Response(listing, "ok", false)
                    else Network.Response("", "ok", true)
                }) {
                    GitHubReleases.parse(app, it) { tag -> tag }
                }
                return ReleaseMetadata.enrich(raw) {
                    requests++
                    if (requests == 1) error("Offline")
                    ReleaseMetadata.apply(app, it, app.packageName, it.apk!!.name, 18, "1", sha!!)
                }
            }
            assertTrue(refresh().metadataPending)
            assertEquals("ok", etag)
            val next = refresh()
            assertEquals(2, requests)
            assertFalse(next.metadataPending)
            assertEquals(18L, next.releases.single().versionCode)
            assertEquals("7/today", next.releases.single().apk?.revision)
            assertEquals(listing, Io.read(cache))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun metadataCleanupRetainsReferencedFilesAndUnrelatedJson() {
        val directory = Files.createTempDirectory("metadata-cache").toFile()
        try {
            val asset = Release.Asset("release-metadata.json", "meta", "sha256:$sha", 120)
            val bytes = (asset.url + "\n" + asset.digest).toByteArray()
            val key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
            val current = File(directory, "metadata-$key.json")
            val unrelated = File(directory, "catalog.json")
            val old = File(directory, "metadata-$sha.json")
            for (file in listOf(current, unrelated, old)) file.writeText("{}")
            ReleaseMetadata.prune(directory, sequenceOf(release.copy(metadata = asset)), keepUnused = 0)
            assertTrue(current.isFile)
            assertTrue(unrelated.isFile)
            assertFalse(old.exists())
        } finally {
            directory.deleteRecursively()
        }
    }
}
