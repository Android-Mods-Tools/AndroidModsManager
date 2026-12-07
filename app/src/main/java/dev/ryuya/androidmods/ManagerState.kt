package dev.ryuya.androidmods

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.HashSet
import java.util.List
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.function.Consumer
import java.util.function.Function
import kotlin.concurrent.Volatile
import javax.net.ssl.SSLException
import kotlin.jvm.JvmField
import kotlin.jvm.JvmStatic
import kotlin.jvm.Synchronized

/* Application-scoped state; no Activity references survive a detached UI. */
class ManagerState private constructor(c: Context) {
    @JvmField val context: Context
    @JvmField val preferences: SharedPreferences
    @JvmField val main: Handler = Handler(Looper.getMainLooper())
    @JvmField val worker: ExecutorService? = BackgroundExecutors.serial("OneUiUpdateChecks")
    @JvmField
    val feeds: MutableMap<String?, MutableList<Release?>?> =
        ConcurrentHashMap<String?, MutableList<Release?>?>()
    @JvmField val errors: MutableMap<String?, String?> = ConcurrentHashMap<String?, String?>()
    @JvmField val listeners: MutableSet<Runnable?> = HashSet<Runnable?>()
    private val uiUpdate =
        CoalescedUpdate({ main.post(it) }) {
            for (listener in List.copyOf<Runnable?>(listeners)) listener?.run()
        }
    @JvmField @Volatile var apps: MutableList<AppEntry?>? = java.util.List.of<AppEntry?>()
    @JvmField @Volatile var checking: Boolean = false
    @JvmField @Volatile var completed: Int = 0
    @JvmField @Volatile var downloadRepo: String = ""
    @JvmField @Volatile var downloadPercent: Int = 0
    @JvmField @Volatile var downloading: Boolean = false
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
        for (app in apps!!) loadCached(app!!)
    }

    fun add(listener: Runnable?) {
        listeners.add(listener)
    }

    fun remove(listener: Runnable?) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        uiUpdate.request()
    }

    fun previews(): Boolean {
        return preferences.getBoolean("previews", true)
    }

    fun release(app: AppEntry): Release? {
        val releases = feeds.getOrDefault(app.repo, java.util.List.of<Release?>())!!
        val compatible = app.migration?.let { migration ->
            releases.filter(migration::includes).toMutableList()
        } ?: releases
        return ReleasePolicy.choose(compatible, previews())
    }

    fun find(repo: String?): AppEntry? {
        for (app in apps!!) if (app!!.repo.equals(repo)) return app
        return null
    }

    fun update(app: AppEntry): Boolean {
        val installed = InstalledApp.read(context, app)
        val available = release(app) ?: return false
        if (installed != null) return ReleasePolicy.update(installed.code, installed.name, available)
        return PackageMigration.previous(context, app) != null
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
        worker!!.execute {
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
        worker!!.execute {
            try {
                val token = runCatching { credentials.read() }.getOrElse {
                    credentialUnreadable = true
                    return@execute
                }
                credentialUnreadable = false
                if (preferences.getLong(GITHUB_RETRY_AT, 0) > System.currentTimeMillis() ||
                    (token != null && preferences.getBoolean(GITHUB_REJECTED, false))) return@execute
                val catalogLoaded = try {
                    apps = Catalog.refresh(context)
                    true
                } catch (ignored: Exception) {
                    false
                }
                val all = apps.orEmpty().filterNotNull()
                val selected = all.filter { app ->
                    GitHubRefreshPolicy.shouldCheck(
                        now, preferences.getLong("checked_" + app.repo, 0),
                        preferences.getLong("attempted_" + app.repo, 0),
                        feeds.containsKey(app.repo), force,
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
                        notifyChanged()
                    },
                )
                if (catalogLoaded && summary!!.successful && all.all {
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
            val response = Network.text(
                "https://api.github.com/repos/Android-Mods-Tools/" + app.repo + "/releases?per_page=$pageSize",
                if (cache.isFile()) preferences.getString(key, null) else null,
                4 * 1024 * 1024,
                token,
            )!!
            knownRetryAt = response.retryAt
            if (!response.unchanged || !feeds.containsKey(app.repo)) {
                val raw = if (response.unchanged) Io.read(cache) else response.text
                val parsed = ReleaseMetadata.load(context, app, GitHubReleases.parse(app, raw)!!, true)
                if (!response.unchanged) Io.write(cache, raw!!)
                feeds.put(app.repo, parsed)
            }
            errors.remove(app.repo)
            preferences.edit().putString(key, response.etag)
                .putLong("checked_" + app.repo, System.currentTimeMillis()).apply()
            return ParallelChecks.Result(true, knownRetryAt)
        } catch (error: Exception) {
            errors.put(app.repo, if (error is Network.Failure) "HTTP " + error.status else "offline")
            val rejected = token != null && error is Network.Failure && error.status == 401
            if (rejected) preferences.edit().putBoolean(GITHUB_REJECTED, true).apply()
            val retry = maxOf(knownRetryAt, (error as? Network.Failure)?.retryAt ?: 0)
            val disconnected = error is UnknownHostException || error is ConnectException ||
                error is SocketTimeoutException || error is SSLException
            return ParallelChecks.Result(false, retry, stop = rejected || retry > 0 || disconnected)
        }
    }

    private fun loadCached(app: AppEntry) {
        try {
            feeds.put(
                app.repo,
                ReleaseMetadata.load(
                    context,
                    app,
                    GitHubReleases.parse(
                        app,
                        Io.read(File(context.getFilesDir(), "release-" + app.repo + ".json")),
                    )!!,
                    false,
                ),
            )
        } catch (ignored: Exception) {}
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
