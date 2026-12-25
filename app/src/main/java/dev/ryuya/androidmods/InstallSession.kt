package dev.ryuya.androidmods

import java.util.ArrayDeque

/** 画面への参照は持たず、操作を開始した画面だけが再生成後に処理を引き継ぐ。 */
internal class InstallSession {
    enum class Phase {
        IDLE, DOWNLOAD, NEXT, CONFIRM, SOURCES, PERMISSION, VERIFYING, LAUNCH, EXTERNAL, WORKING, DELAY
    }

    data class Target(
        val app: AppEntry,
        val ready: ReadyStore.Ready?,
        val config: InstallerPreference.Config,
    )

    private val queue = ArrayDeque<String>()
    private var requestId: Long? = null
    var owner: String? = null
        private set
    @Volatile var phase = Phase.IDLE
    val busy get() = phase != Phase.IDLE
    @Volatile var target: Target? = null
    val installRepo get() = target?.app?.repo
    val installCode get() = target?.ready?.code
    val awaitingResult get() = phase == Phase.EXTERNAL
    var autoRepo: String? = null
        private set
    var expected: ReadyStore.Ready? = null
        private set
    var failure: Pair<String, String>? = null
    val next: String? get() = queue.peek()
    fun pendingRepos() = ArrayList(queue)

    fun begin(screen: String, repos: List<String>): Boolean {
        if (busy || repos.isEmpty()) return false
        owner = screen
        queue.addAll(repos.distinct().sortedBy { it == "AndroidModsManager" })
        phase = Phase.NEXT
        return true
    }

    fun awaitDownload(screen: String, repo: String, id: Long) {
        check(begin(screen, listOf(repo)))
        phase = Phase.DOWNLOAD
        autoRepo = repo
        requestId = id
    }

    fun downloadFinished(id: Long, prepared: ReadyStore.Ready?) {
        if (phase != Phase.DOWNLOAD || id != requestId) return
        if (prepared == null) {
            resetInstallState()
            return
        }
        requestId = null
        autoRepo = null
        expected = prepared
        phase = Phase.NEXT
    }

    /** 失敗、取消、成功のどの場合も終了した一件の情報は残さない。 */
    fun resetInstallState(success: Boolean = false) {
        if (success) queue.poll() else queue.clear()
        target = null
        requestId = null
        autoRepo = null
        expected = null
        if (queue.isEmpty()) {
            owner = null
            phase = Phase.IDLE
        } else {
            phase = Phase.DELAY
        }
    }

    fun detach(screen: String) {
        if (failure?.first == screen) failure = null
        if (owner != screen) return
        if (phase == Phase.WORKING) {
            queue.clear()
            owner = null
        } else {
            resetInstallState()
        }
    }
}

/** 遅れて届いた権限確認の結果が、新しい選択を上書きしないようにする。 */
internal class InstallerSelection {
    private var current = 0L

    fun begin(): Long = ++current
    fun isCurrent(id: Long): Boolean = current == id
}
