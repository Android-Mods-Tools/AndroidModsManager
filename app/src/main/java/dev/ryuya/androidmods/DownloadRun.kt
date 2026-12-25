package dev.ryuya.androidmods

import java.io.InterruptedIOException
import java.net.HttpURLConnection

/** 取消と保存の確定を直列化する。通信と APK 検証の間はロックを保持しない。 */
internal class DownloadRun(val id: Long) {
    @Volatile var canceled = false
        private set
    private var connection: HttpURLConnection? = null

    fun checkActive() {
        if (canceled) throw InterruptedIOException("Canceled")
    }

    @Synchronized
    fun track(active: HttpURLConnection) {
        checkActive()
        connection = active
    }

    fun cancel() {
        val active = synchronized(this) {
            canceled = true
            connection.also { connection = null }
        }
        if (active != null) {
            // 一部の実装では切断が読み取り終了を待つため、サービス停止を妨げないようにする。
            Thread({ runCatching { active.disconnect() } }, "DownloadDisconnect").start()
        }
    }

    fun <T> verifyAndCommit(verify: () -> T, commit: (T) -> Unit) {
        checkActive()
        val verified = verify()
        checkActive()
        synchronized(this) {
            checkActive()
            commit(verified)
        }
    }
}
