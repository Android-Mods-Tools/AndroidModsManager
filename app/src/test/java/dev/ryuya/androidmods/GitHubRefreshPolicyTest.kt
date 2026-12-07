package dev.ryuya.androidmods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubRefreshPolicyTest {
    @Test
    fun recentCacheSkipsAutomaticChecksAndRecentAttemptsDeduplicateManualChecks() {
        val now = 3_600_000L
        val checked = now - 500_000
        assertFalse(GitHubRefreshPolicy.shouldCheck(now, checked, checked, cached = true, manual = false))
        assertTrue(GitHubRefreshPolicy.shouldCheck(now, checked, checked, cached = false, manual = false))
        assertTrue(GitHubRefreshPolicy.shouldCheck(now, checked, checked, cached = true, manual = true))
        assertFalse(GitHubRefreshPolicy.shouldCheck(now, checked, now - 1, cached = true, manual = true))
    }

    @Test
    fun rateLimitBackoffHonorsServerDeadlinesAndIgnoresUnrelatedForbiddenErrors() {
        val now = 1_750_000_000_000L
        assertEquals(now + 120_000,
            GitHubRefreshPolicy.retryAt(304, "0", "1750000120", null, false, now))
        assertEquals(now + 90_000,
            GitHubRefreshPolicy.retryAt(403, "22", null, "90", false, now))
        assertEquals(now + 60_000,
            GitHubRefreshPolicy.retryAt(403, "22", null, null, true, now))
        assertEquals(0L, GitHubRefreshPolicy.retryAt(403, "22", null, null, false, now))
        assertEquals(0L, GitHubRefreshPolicy.retryAt(401, null, null, null, false, now))
    }

    @Test
    fun concurrencyUsesBoundedParallelismForBothAuthStates() {
        assertEquals(6, GitHubRefreshPolicy.concurrency(authenticated = true))
        assertEquals(4, GitHubRefreshPolicy.concurrency(authenticated = false))
    }
}
