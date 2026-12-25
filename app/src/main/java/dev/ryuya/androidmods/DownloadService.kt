package dev.ryuya.androidmods

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import java.io.File
import java.nio.file.Files
import java.util.regex.Pattern

/** ユーザーが開始したダウンロードをフォアグラウンドで実行する。 */
class DownloadService : Service() {
    private val worker = BackgroundExecutors.serial("ApkDownloads")
    private lateinit var state: ManagerState
    private var active: DownloadRun? = null
    private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        state = ManagerState.get(this)!!
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        latestStartId = id
        val run = state.downloadRun
        if (intent == null || run == null || intent.getLongExtra("request", -1L) != run.id) {
            if (active == null) stopSelf(id)
            return START_NOT_STICKY
        }
        if (intent.action == "cancel") {
            run.cancel()
            state.installs.downloadFinished(run.id, null)
            if (active == null) {
                state.finishDownload(run, "canceled")
                stopSelf(id)
            }
            return START_NOT_STICKY
        }
        if (active != null) return START_NOT_STICKY
        active = run
        val repos = intent.getStringArrayListExtra("repos").orEmpty().distinct()
        try {
            startForeground(
                NOTICE, notification(run, getString(R.string.preparing), 0),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
            worker.execute {
                var prepared: ReadyStore.Ready? = null
                val error = try {
                    for (repo in repos) {
                        run.checkActive()
                        val app = state.find(repo) ?: continue
                        val release = state.release(app) ?: continue
                        val ready = ReadyStore.read(this, app, release)
                        if (ready == null) {
                            progress(run, app, 0)
                            download(run, app, release)
                        }
                        if (repos.size == 1) prepared = ready ?: ReadyStore.read(this, app, release)
                    }
                    ""
                } catch (_: ReadyStore.StorageFailure) {
                    "storage"
                } catch (failure: ApkVerifier.Rejected) {
                    failure.reason
                } catch (_: Exception) {
                    "network"
                }
                state.main.post { finishRun(run, error, prepared) }
            }
        } catch (_: RuntimeException) {
            finishRun(run, "network")
        }
        return START_NOT_STICKY
    }

    /** 通知と共有状態の変更は、まだ有効な実行分だけメインスレッドで反映する。 */
    private fun progress(run: DownloadRun, app: AppEntry, percent: Int) {
        state.main.post {
            if (active !== run || run.canceled) return@post
            val changedRepo = state.downloadRepo != app.repo
            state.downloadRepo = requireNotNull(app.repo)
            state.downloadPercent = percent
            state.notifyChanged(if (changedRepo) ManagerState.Change.READY else ManagerState.Change.PROGRESS)
            getSystemService(NotificationManager::class.java)?.notify(NOTICE, notification(run, app.title, percent))
        }
    }

    private fun finishRun(run: DownloadRun, error: String, prepared: ReadyStore.Ready? = null) {
        if (active !== run) return
        active = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(latestStartId)
        state.finishDownload(run, error, prepared)
    }

    private fun interruptRun() {
        val run = active
        active = null
        if (run != null) {
            run.cancel()
            state.finishDownload(run, "canceled")
        }
        worker.shutdownNow()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        interruptRun()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun download(run: DownloadRun, app: AppEntry, release: Release) {
        val apk = requireNotNull(release.apk)
        var expected = apk.digest.orEmpty().removePrefix("sha256:")
        if (!expected.matches("[a-fA-F0-9]{64}".toRegex())) {
            val checksums = release.checksums ?: throw ApkVerifier.Rejected("missing_hash")
            if (!ReleasePolicy.downloadUrl(app.repo, checksums.url)) throw ApkVerifier.Rejected("origin")
            val sums = Network.text(checksums.url, null, 128000, onConnect = run::track)!!.text
            val line = Pattern.compile(
                "(?m)^([a-fA-F0-9]{64})[ \t]+\\*?" + Pattern.quote(apk.name) + "[ \t]*$",
            )
            val match = line.matcher(sums)
            if (!match.find()) throw ApkVerifier.Rejected("missing_hash")
            expected = requireNotNull(match.group(1))
        }
        if (!ReleasePolicy.downloadUrl(app.repo, apk.url)) throw ApkVerifier.Rejected("origin")
        if (apk.size < 1024 || apk.size > 256L * 1024 * 1024) throw ApkVerifier.Rejected("size")
        run.checkActive()
        val partial = try {
            File.createTempFile("download-", ".part.apk", ReadyStore.writeFolder(filesDir))
        } catch (failure: Exception) {
            throw ReadyStore.StorageFailure(failure)
        }
        try {
            val connection = Network.open(apk.url, "application/octet-stream", null, run::track)
            try {
                connection.inputStream.use { input ->
                    Files.newOutputStream(partial.toPath()).use { output ->
                        val bytes = ByteArray(65536)
                        var total = 0L
                        var last = 0L
                        while (true) {
                            run.checkActive()
                            val count = input.read(bytes)
                            if (count == -1) break
                            total += count
                            if (total > apk.size) throw ApkVerifier.Rejected("size")
                            output.write(bytes, 0, count)
                            val now = SystemClock.elapsedRealtime()
                            if (now - last > 250) {
                                last = now
                                progress(run, app, (total * 100 / apk.size).toInt())
                            }
                        }
                        if (total != apk.size) throw ApkVerifier.Rejected("size")
                    }
                }
            } finally {
                connection.disconnect()
            }
            run.verifyAndCommit(
                verify = { ApkVerifier.verify(this, app, partial, expected, release.versionCode)!! },
                commit = { verified ->
                    if (state.find(app.repo) != app || !ReadyStore.sameCandidate(release, state.release(app)))
                        throw ApkVerifier.Rejected("version")
                    try {
                        ReadyStore.save(this, app, release, verified, partial)
                    } catch (failure: Exception) {
                        throw ReadyStore.StorageFailure(failure)
                    }
                },
            )
            state.main.post {
                if (active === run && !run.canceled) state.notifyChanged(ManagerState.Change.READY)
            }
        } finally {
            partial.delete()
        }
    }

    private fun notification(run: DownloadRun, title: String?, progress: Int): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val cancel =
            PendingIntent.getService(
                this,
                run.id.toInt(),
                Intent(this, DownloadService::class.java).setAction("cancel").putExtra("request", run.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return android.app.Notification.Builder(this, DownloadService.CHANNEL)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(getString(R.string.downloading))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, false)
            .addAction(
                android.app.Notification.Action.Builder(null, getString(R.string.cancel), cancel)
                    .build(),
            )
            .build()
    }

    override fun onDestroy() {
        interruptRun()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTICE = 4
    }
}
