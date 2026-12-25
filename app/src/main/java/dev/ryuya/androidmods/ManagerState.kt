package dev.ryuya.androidmods

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.function.Consumer
import java.util.function.Function
import kotlin.concurrent.Volatile
import javax.net.ssl.SSLException
import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic
import kotlin.jvm.Synchronized

/** アプリ共通の状態。画面の参照は表示中のリスナーだけに限定する。 */
class ManagerState private constructor(c: Context) {
    @JvmField val context: Context
    @JvmField val preferences: SharedPreferences
    @JvmField val main: Handler = Handler(Looper.getMainLooper())
    private val updates = BackgroundExecutors.updates()
    internal val operations = BackgroundExecutors.operations()
    internal val installs = InstallSession()
    internal val selection = InstallerSelection()
    internal val permissions by lazy { InstallerPermissions(this) }
    private val feeds = ConcurrentHashMap<String, ReleaseMetadata.Feed>()
    private val generations = ConcurrentHashMap<String, Long>()
    private val revision = AtomicLong()
    @Volatile var catalogGeneration = 0L
        private set
    @Volatile var cacheLoaded = false
        private set
    val errors = ConcurrentHashMap<String, String>()

    enum class Change { PROGRESS, RELEASES, INSTALLED, READY, SETTINGS }

    private val listeners = mutableSetOf<(Set<Change>) -> Unit>()
    private val changes = mutableSetOf<Change>()
    private val uiUpdate = CoalescedUpdate({ main.post(it) }) {
        val pending = synchronized(changes) { changes.toSet().also { changes.clear() } }
        if (pending.isNotEmpty()) listeners.toList().forEach { it(pending) }
    }
    @JvmField @Volatile var apps: MutableList<AppEntry?>? = java.util.List.of<AppEntry?>()
    @JvmField @Volatile var checking: Boolean = false
    @JvmField @Volatile var completed: Int = 0
    @JvmField @Volatile var downloadRepo: String = ""
    @JvmField @Volatile var downloadPercent: Int = 0
    @Volatile internal var downloadRun: DownloadRun? = null
        private set
    val downloading: Boolean get() = downloadRun != null
    @JvmField @Volatile var downloadError: String = ""
    @JvmField @Volatile var retryAt: Long = 0
    private val credentials: GitHubCredentialStore
    @Volatile private var credentialUnreadable = false

    init {
        context = c.getApplicationContext()
        preferences = context.getSharedPreferences("manager", 0)
        credentials = GitHubCredentialStore(context)
        retryAt = preferences.getLong(GITHUB_RETRY_AT, 0)
        try {
            apps = Catalog.load(context)
        } catch (e: Exception) {
            throw IllegalStateException("Bundled catalog is invalid", e)
        }
        updates.execute {
            try {
                for (app in apps.orEmpty().filterNotNull()) loadCached(app)
                cleanup()
            } finally {
                cacheLoaded = true
                notifyChanged(Change.RELEASES)
            }
        }
    }

    fun add(listener: (Set<Change>) -> Unit) {
        listeners.add(listener)
    }

    fun remove(listener: (Set<Change>) -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged(change: Change = Change.SETTINGS) {
        synchronized(changes) { changes.add(change) }
        uiUpdate.request()
    }

    fun releaseGeneration(app: AppEntry): Long = generations[app.repo.orEmpty()] ?: 0L

    /** サービス起動前に予約し、対応する要求の終了だけで自動インストールを進める。 */
    internal fun beginDownload(owner: String, automaticRepo: String?): DownloadRun? {
        if (downloading || (automaticRepo != null && installs.busy)) return null
        val run = DownloadRun(revision.incrementAndGet())
        if (automaticRepo != null) installs.awaitDownload(owner, automaticRepo, run.id)
        downloadRun = run
        downloadError = ""
        downloadRepo = ""
        downloadPercent = 0
        notifyChanged(Change.READY)
        return run
    }

    internal fun finishDownload(run: DownloadRun, error: String, prepared: ReadyStore.Ready? = null) {
        if (downloadRun !== run) return
        downloadRun = null
        downloadRepo = ""
        downloadError = if (run.canceled) "canceled" else error
        installs.downloadFinished(run.id, prepared.takeIf { downloadError.isEmpty() })
        notifyChanged(Change.READY)
    }

    fun previews(): Boolean {
        return preferences.getBoolean("previews", true)
    }

    fun release(app: AppEntry): Release? {
        val releases = feeds[app.repo.orEmpty()]?.releases ?: return null
        val compatible = app.migration?.let { migration ->
            releases.filter(migration::includes)
        } ?: releases
        return ReleasePolicy.choose(compatible, previews())
    }

    fun find(repo: String?): AppEntry? {
        for (app in apps!!) if (app!!.repo.equals(repo)) return app
        return null
    }

    fun gitHubTokenStatus(): Int = when {
        credentialUnreadable -> R.string.github_token_unavailable
        preferences.getBoolean(GITHUB_REJECTED, false) -> R.string.github_token_rejected
        credentials.configured() -> R.string.github_token_saved
        else -> R.string.github_token_anonymous
    }

    fun hasGitHubToken(): Boolean = credentials.configured()

    fun saveGitHubToken(token: String?, onComplete: (Boolean) -> Unit) {
        if (token != null && !GitHubCredentialStore.valid(token)) {
            onComplete(false)
            return
        }
        updates.execute {
            val saved = runCatching {
                val previous = runCatching { credentials.read() }
                if (previous.isFailure || previous.getOrNull() != token) {
                    credentials.save(token)
                    credentialUnreadable = false
                    val edit = preferences.edit()
                        .remove(GITHUB_REJECTED)
                        .remove(LAST_ATTEMPT)
                        .remove("last_check")
                    for (key in preferences.all.keys) {
                        if (key.startsWith("etag_") || key.startsWith("checked_") || key.startsWith("attempted_"))
                            edit.remove(key)
                    }
                    edit.apply()
                }
            }.isSuccess
            main.post {
                onComplete(saved)
                if (saved) {
                    notifyChanged()
                    refresh(true)
                }
            }
        }
    }

    @Synchronized
    fun refresh(force: Boolean) {
        if (!cacheLoaded) {
            updates.execute { main.post { refresh(force) } }
            return
        }
        val now = System.currentTimeMillis()
        if (checking || retryAt > now ||
            (credentials.configured() && preferences.getBoolean(GITHUB_REJECTED, false)) ||
            GitHubRefreshPolicy.recent(now, preferences.getLong(LAST_ATTEMPT, 0), GitHubRefreshPolicy.MIN_INTERVAL) ||
            (!force && GitHubRefreshPolicy.recent(now, preferences.getLong("last_check", 0), GitHubRefreshPolicy.AUTO_INTERVAL))
        ) return
        checking = true
        completed = 0
        retryAt = 0
        preferences.edit().putLong(LAST_ATTEMPT, now).apply()
        notifyChanged()
        updates.execute {
            try {
                val token = runCatching { credentials.read() }.getOrElse {
                    credentialUnreadable = true
                    return@execute
                }
                credentialUnreadable = false
                if (preferences.getLong(GITHUB_RETRY_AT, 0) > System.currentTimeMillis() ||
                    (token != null && preferences.getBoolean(GITHUB_REJECTED, false))) return@execute
                val catalogLoaded = try {
                    val fresh = Catalog.refresh(context)
                    if (fresh != apps) {
                        val before = apps.orEmpty().filterNotNull().associateBy { it.repo }
                        val after = fresh.orEmpty().filterNotNull().associateBy { it.repo }
                        for ((repo, old) in before) {
                            if (after[repo]?.packageName != old.packageName) {
                                feeds.remove(repo!!)
                                errors.remove(repo)
                                preferences.edit().remove("etag_$repo").remove("checked_$repo").apply()
                            }
                        }
                        apps = fresh
                        catalogGeneration = revision.incrementAndGet()
                        notifyChanged(Change.RELEASES)
                    }
                    true
                } catch (ignored: Exception) {
                    false
                }
                val all = apps.orEmpty().filterNotNull()
                val selected = all.filter { app ->
                    GitHubRefreshPolicy.shouldCheck(
                        now, preferences.getLong("checked_" + app.repo, 0),
                        preferences.getLong("attempted_" + app.repo, 0),
                        feeds[app.repo.orEmpty()]?.metadataPending == false, force,
                    )
                }.sortedBy { preferences.getLong("checked_" + it.repo, 0) }
                completed = all.size - selected.size
                val summary = ParallelChecks.run<AppEntry?>(
                    ArrayList<AppEntry?>(selected),
                    GitHubRefreshPolicy.concurrency(token != null),
                    Function { app: AppEntry? -> checkRelease(app!!, token) },
                    Consumer { result: ParallelChecks.Result? ->
                        completed++
                        if (result!!.retryAt > retryAt) {
                            retryAt = result.retryAt
                            preferences.edit().putLong(GITHUB_RETRY_AT, retryAt).apply()
                        }
                        notifyChanged(Change.RELEASES)
                    },
                )
                cleanup()
                if (catalogLoaded && summary!!.successful && all.all {
                        feeds[it.repo.orEmpty()]?.metadataPending == false &&
                        GitHubRefreshPolicy.recent(System.currentTimeMillis(),
                            preferences.getLong("checked_" + it.repo, 0), GitHubRefreshPolicy.AUTO_INTERVAL)
                    }) {
                    preferences.edit().putLong("last_check", System.currentTimeMillis()).apply()
                }
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
            } finally {
                checking = false
                notifyChanged()
            }
        }
    }

    private fun checkRelease(app: AppEntry, token: String?): ParallelChecks.Result {
        preferences.edit().putLong("attempted_" + app.repo, System.currentTimeMillis()).apply()
        var knownRetryAt = 0L
        try {
            val cache = File(context.filesDir, "release-" + app.repo + ".json")
            val key = "etag_" + app.repo
            val pageSize = if (app.migration != null) 30 else 20
            val releases = Io.refresh(
                cache, preferences.getString(key, null),
                saveTag = { preferences.edit().putString(key, it).apply() },
                fetch = { etag ->
                    val response = Network.text(
                        "https://api.github.com/repos/Android-Mods-Tools/${app.repo}/releases?per_page=$pageSize",
                        etag, 4 * 1024 * 1024, token,
                    )!!
                    knownRetryAt = maxOf(knownRetryAt, response.retryAt)
                    response
                },
                parse = { GitHubReleases.parse(app, it) },
            )
            val feed = ReleaseMetadata.load(context, app, releases, true)
            publish(app, feed)
            errors.remove(app.repo!!)
            val edit = preferences.edit().putLong("checked_" + app.repo, System.currentTimeMillis())
            if (feed.metadataPending) edit.remove("last_check")
            edit.apply()
            return ParallelChecks.Result(true, knownRetryAt)
        } catch (error: Exception) {
            errors.put(app.repo!!, if (error is Network.Failure) "HTTP " + error.status else "offline")
            val rejected = token != null && error is Network.Failure && error.status == 401
            if (rejected) preferences.edit().putBoolean(GITHUB_REJECTED, true).apply()
            val retry = maxOf(knownRetryAt, (error as? Network.Failure)?.retryAt ?: 0)
            val disconnected = error is UnknownHostException || error is ConnectException ||
                error is SocketTimeoutException || error is SSLException
            return ParallelChecks.Result(false, retry, stop = rejected || retry > 0 || disconnected)
        }
    }

    private fun publish(app: AppEntry, feed: ReleaseMetadata.Feed) {
        val repo = requireNotNull(app.repo)
        if (feeds.put(repo, feed) != feed) generations[repo] = revision.incrementAndGet()
    }

    private fun loadCached(app: AppEntry) {
        val cache = File(context.filesDir, "release-" + app.repo + ".json")
        try {
            val releases = GitHubReleases.parse(app, Io.read(cache))
            val feed = ReleaseMetadata.load(context, app, releases, false)
            publish(app, feed)
            if (feed.metadataPending) preferences.edit().remove("last_check").apply()
        } catch (_: Exception) {
            preferences.edit().remove("etag_" + app.repo).remove("checked_" + app.repo)
                .remove("last_check").apply()
        }
    }

    private fun cleanup() {
        if (downloading || installs.busy) return
        runCatching { ReadyStore.cleanup(this) }
        runCatching {
            ReleaseMetadata.prune(context.filesDir, feeds.values.asSequence().flatMap { it.releases })
        }
    }

    companion object {
        private const val GITHUB_RETRY_AT = "github_retry_at"
        private const val GITHUB_REJECTED = "github_rejected"
        private const val LAST_ATTEMPT = "last_check_attempt"
        private var instance: ManagerState? = null

        @JvmStatic
        @Synchronized
        fun get(c: Context): ManagerState? {
            if (ManagerState.instance == null) ManagerState.instance = ManagerState(c)
            return ManagerState.instance
        }
    }
}
