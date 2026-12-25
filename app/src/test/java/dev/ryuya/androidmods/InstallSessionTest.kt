package dev.ryuya.androidmods

import dev.ryuya.androidmods.InstallSession.Phase
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class InstallSessionTest {
    private val ready = ReadyStore.Ready(File("release.apk"), 17, "1", "a".repeat(64))
    private val app = AppEntry("Example", "dev.example.app", "Example", "", "", null)
    private val target = InstallSession.Target(app, ready, InstallerPreference.Config())

    @Test
    fun downloadWaitsForItsOwnCompletionAndDoesNotRestartOnCancel() {
        val session = InstallSession()
        session.awaitDownload("detail", "Example", 8)
        session.downloadFinished(7, ready)
        assertEquals(Phase.DOWNLOAD, session.phase)
        assertEquals("Example", session.autoRepo)
        session.downloadFinished(8, null)
        session.downloadFinished(8, ready)
        assertFalse(session.busy)
        assertNull(session.autoRepo)
        assertNull(session.next)
        session.awaitDownload("detail", "Example", 9)
        session.downloadFinished(9, ready)
        assertEquals(Phase.NEXT, session.phase)
        assertEquals(ready, session.expected)
        assertNull(session.autoRepo)
    }

    @Test
    fun unavailableInstallerAndLaunchExceptionsLeaveNoRestorableTarget() {
        for (phase in listOf(Phase.LAUNCH, Phase.EXTERNAL, Phase.SOURCES, Phase.PERMISSION, Phase.VERIFYING)) {
            val session = InstallSession()
            session.begin("detail", listOf("Example", "Other"))
            session.target = target
            session.phase = phase
            session.resetInstallState()
            assertFalse(session.busy)
            assertFalse(session.awaitingResult)
            assertNull(session.installRepo)
            assertNull(session.installCode)
            assertNull(session.next)
            assertNull(session.owner)
            assertNull(session.autoRepo)
        }
    }

    @Test
    fun recreatedScreenResumesRemainingQueueWithManagerLast() {
        val session = InstallSession()
        assertTrue(session.begin("main", listOf("AndroidModsManager", "Example", "Other", "Example")))
        session.target = target
        session.phase = Phase.WORKING
        assertFalse(session.begin("detail", listOf("Other")))
        session.detach("detail")
        assertEquals("Example", session.installRepo)
        session.resetInstallState(true)
        assertNull(session.installRepo)
        assertEquals("main", session.owner)
        assertEquals(Phase.DELAY, session.phase)
        assertEquals(listOf("Other", "AndroidModsManager"), session.pendingRepos())
        session.resetInstallState(true)
        assertEquals("AndroidModsManager", session.next)
        session.resetInstallState(true)
        assertFalse(session.busy)
        assertNull(session.owner)
    }

    @Test
    fun newerSelectionSupersedesPendingRootAndBrokerChecks() {
        val selection = InstallerSelection()
        val root = selection.begin()
        val shizuku = selection.begin()
        val latest = selection.begin()
        assertFalse(selection.isCurrent(root))
        assertFalse(selection.isCurrent(shizuku))
        assertTrue(selection.isCurrent(latest))
    }
}
