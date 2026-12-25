package dev.ryuya.androidmods

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AppStatusTest {
    private val app = AppEntry("Example", "dev.example.app", "Example", "", "", null)
    private val release = Release(
        "v2", "2", "Notes", "", "", false,
        Release.Asset("example.apk", "", "", 1024), null, null, 2, "2",
    )
    private val update = AppStatus(app, InstalledApp(1, "1", true), null, release, null, "Update", true, 1, 1)

    @Test
    fun preparedUpdatesRemainVisibleButNeverCountAsPendingDownloads() {
        val ready = update.copy(ready = ReadyStore.Ready(File("example.apk"), 2, "2", "a".repeat(64)))
        val current = update.copy(hasUpdate = false, installed = InstalledApp(2, "2", true))
        assertEquals(0, listOf(ready, current).count { it.pendingDownload })
        assertEquals(1, listOf(update, ready, current).count { it.pendingDownload })
        assertTrue(ready.inUpdates)
        assertFalse(current.inUpdates)
    }

    @Test
    fun sameTagAndLabelDoNotHideChangedNotesCatalogOrInstallState() {
        assertNotEquals(update, update.copy(release = release.copy(notes = "Edited")))
        assertNotEquals(update, update.copy(app = app.copy(title = "Renamed")))
        assertNotEquals(update, update.copy(installed = null))
        assertNotEquals(update, update.copy(catalogGeneration = 2))
        assertNotEquals(update, update.copy(releaseGeneration = 2))
    }
}
