package dev.ryuya.androidmods

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal object GitHubRefreshPolicy {
    const val AUTO_INTERVAL = 6 * 60 * 60 * 1000L
    const val MIN_INTERVAL = 60 * 1000L
    const val CONCURRENCY_AUTHENTICATED = 6
    const val CONCURRENCY_ANONYMOUS = 4

    /** 認証状態に応じた安全な最大同時リクエスト数を返す。 */
    fun concurrency(authenticated: Boolean): Int =
        if (authenticated) CONCURRENCY_AUTHENTICATED else CONCURRENCY_ANONYMOUS

    fun recent(now: Long, stamp: Long, interval: Long): Boolean =
        stamp > 0 && stamp <= now && now - stamp < interval

    fun shouldCheck(now: Long, checked: Long, attempted: Long, cached: Boolean, manual: Boolean): Boolean =
        !recent(now, attempted, MIN_INTERVAL) &&
            (manual || !cached || !recent(now, checked, AUTO_INTERVAL))

    fun retryAt(
        status: Int,
        remaining: String?,
        reset: String?,
        retryAfter: String?,
        secondaryLimit: Boolean,
        now: Long,
    ): Long {
        val exhausted = remaining == "0"
        if (status != 429 && !(status == 403 && (exhausted || retryAfter != null || secondaryLimit)) &&
            !((status == 200 || status == 304) && exhausted)) return 0
        val deadline = if (exhausted) epochMillis(reset) else 0
        val serverDelay = retryAfter?.let {
            val delay = epochMillis(it)
            if (delay > 0) now + delay.coerceAtMost(Long.MAX_VALUE - now)
            else runCatching {
                ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
            }.getOrDefault(0)
        } ?: 0
        return maxOf(deadline, serverDelay).takeIf { it > now } ?: now + MIN_INTERVAL
    }

    private fun epochMillis(seconds: String?): Long =
        seconds?.trim()?.toLongOrNull()?.takeIf { it in 0..Long.MAX_VALUE / 1000 }?.times(1000) ?: 0
}
