package dev.ryuya.androidmods

import java.io.File
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReadyStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val file = File("release.apk")
    private val sha = "a".repeat(64)
    private val asset = Release.Asset("release.apk", "apk", "sha256:$sha", 4096, "12/today")
    private val candidate = Release(
        "v1", "1", "", "", "2026-12-01", false, asset, null, null, 17, "1",
    )
    private val verified = ApkVerifier.Verified(17, null, sha)
    private val saved = ReadyStore.encode(candidate, verified)
    private val app = AppEntry("Example", "dev.example.app", "Example", "", "", null)

    @Test
    fun candidateIdentityMustMatchEvenWithTheSameRepoAndVersionName() {
        val ready = ReadyStore.decode(saved, file, candidate)
        assertEquals(ReadyStore.Ready(file, 17, "", sha), ready)
        assertEquals(ready, ReadyStore.decode(saved, file, candidate.copy(notes = "Changed")))
        for (changed in listOf(
            candidate.copy(tag = "v1-build2"),
            candidate.copy(versionCode = 18),
            candidate.copy(preview = true),
            candidate.copy(apk = asset.copy(digest = "sha256:" + "b".repeat(64))),
            candidate.copy(apk = asset.copy(revision = "13/tomorrow")),
        )) {
            assertFalse(ReadyStore.sameCandidate(candidate, changed))
            assertNull(ReadyStore.decode(saved, file, changed))
        }
        assertTrue(ReadyStore.sameCandidate(candidate, candidate.copy(notes = "New notes")))
        assertFalse(ReadyStore.sameCandidate(candidate, null))
        assertNull(ReadyStore.decode(ReadyStore.encode(candidate, verified.copy(code = 18)), file, candidate))
        assertNull(ReadyStore.decode(ReadyStore.encode(candidate, verified.copy(sha256 = "b".repeat(64))), file, candidate))
    }

    @Test
    fun missingVersionNameIsEmptyButMissingIdentityFailsClosed() {
        val data = JSONObject(saved)
        assertEquals("", data.getString("version"))
        data.remove("version")
        assertEquals("", ReadyStore.decode(data.toString(), file, candidate)?.version)
        for (key in listOf("tag", "versionCode", "prerelease", "sha256", "source")) {
            val incomplete = JSONObject(saved)
            incomplete.remove(key)
            assertNull(ReadyStore.decode(incomplete.toString(), file, candidate))
        }
        assertNull(ReadyStore.decode("""{"code":17,"version":"1","sha256":"$sha"}""", file, candidate))
        assertNull(ReadyStore.decode("{", file, candidate))
    }

    @Test
    fun tagOnlyReleaseTracksChecksumSourceAndVerifiedCode() {
        val sums = Release.Asset("SHA256SUMS", "sums", "", 100, "9/today")
        val fallback = candidate.copy(apk = asset.copy(digest = ""), checksums = sums, versionCode = 0)
        val raw = ReadyStore.encode(fallback, verified)
        assertEquals(17L, ReadyStore.decode(raw, file, fallback)!!.code)
        assertNull(ReadyStore.decode(raw, file, fallback.copy(checksums = sums.copy(revision = "10/tomorrow"))))
    }

    @Test
    fun readsNeverCreateFoldersAndWritesFailCleanly() {
        val root = temporary.root
        assertNull(ReadyStore.existingFile(root, app))
        assertFalse(File(root, "updates").exists())
        temporary.newFile("updates")
        assertNull(ReadyStore.existingFile(root, app))
        assertThrows(IOException::class.java) { ReadyStore.writeFolder(root) }
    }

    @Test
    fun migrationCleanupExcludesEveryCurrentStorageName() {
        val migrated = app.copy(
            packageName = "net.ryuya_dev.test",
            migration = PackageMigration("dev.ryuya.test", "1.0.0"),
        )
        assertEquals(setOf("Example", "dev.ryuya.test"), ReadyStore.obsoleteNames(listOf(migrated)))
        assertEquals(setOf("Example"), ReadyStore.obsoleteNames(listOf(migrated, app.copy(repo = "dev.ryuya.test"))))
    }
}
