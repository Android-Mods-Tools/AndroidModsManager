package dev.ryuya.androidmods

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.ArrayDeque
import java.util.ArrayList
import kotlin.jvm.JvmField
import rikka.shizuku.Shizuku

/* ユーザーの確認に従って順にインストールし、共有前に端末上の APK を再検証する。 */
abstract class InstallerActivity : AppCompatActivity() {
    @JvmField protected var state: ManagerState? = null
    private val queue: ArrayDeque<String?> = ArrayDeque<String?>()
    private var autoRepo: String = ""
    private var installRepo: String = ""
    private var permissionRepo: String = ""
    private var installCode: Long = 0
    private var resumed: Boolean = false
    private var installing: Boolean = false
    private var awaitingResult: Boolean = false
    private var shutterPermissionRepo: String? = null
    private var shutterPermissionForInstall: Boolean = false
    private var installPermissionRepo: String? = null
    private var installPermissionMode: String = InstallerPreference.Mode.DEFAULT.id
    private var settingsPermissionMode: String? = null
    private var lastInstallMode: String = InstallerPreference.Mode.DEFAULT.id
    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { request, result ->
        val shutterRepo = shutterPermissionRepo
        if (request == SHUTTER_PERMISSION_REQUEST && shutterRepo != null) {
            shutterPermissionRepo = null
            if (result == PackageManager.PERMISSION_GRANTED) {
                runShutterSetup(shutterRepo, shutterPermissionForInstall, ShutterMuteSetup.Backend.SHIZUKU)
            } else {
                queue.clear()
                message(getString(R.string.shutter_access_denied))
            }
            return@OnRequestPermissionResultListener
        }
        val pendingSetting = settingsPermissionMode
        if (request == SETTINGS_PERMISSION_REQUEST && pendingSetting != null) {
            settingsPermissionMode = null
            val mode = InstallerPreference.Mode.fromId(pendingSetting)
            if (result == PackageManager.PERMISSION_GRANTED &&
                (mode == InstallerPreference.Mode.SHIZUKU || mode == InstallerPreference.Mode.SUI)
            ) {
                InstallerPreference.write(state!!.preferences, InstallerPreference.Config(mode))
                state!!.notifyChanged()
                val label = getString(
                    if (mode == InstallerPreference.Mode.SUI) R.string.installer_sui else R.string.installer_shizuku,
                )
                Toast.makeText(this, getString(R.string.installer_shizuku_granted, label), Toast.LENGTH_SHORT).show()
            } else {
                message(getString(R.string.installer_shizuku_denied))
            }
            return@OnRequestPermissionResultListener
        }
        val pendingRepo = installPermissionRepo
        if (request == INSTALL_PERMISSION_REQUEST && pendingRepo != null) {
            installPermissionRepo = null
            val mode = InstallerPreference.Mode.fromId(installPermissionMode)
            if (result == PackageManager.PERMISSION_GRANTED && mode.isPrivileged()) {
                runPrivilegedInstall(pendingRepo, mode)
            } else {
                queue.clear()
                message(getString(R.string.installer_shizuku_denied))
            }
        }
    }
    private val changed: Runnable = Runnable {
        refreshView()
        maybeAutoInstall()
    }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        state = ManagerState.get(this)
        AppInstaller.ensureSuiInitialized(this)
        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        if (saved != null) {
            autoRepo = saved.getString("auto", "")
            installRepo = saved.getString("install", "")
            permissionRepo = saved.getString("permission", "")
            installCode = saved.getLong("install_code")
            awaitingResult = saved.getBoolean("awaiting")
            shutterPermissionRepo = saved.getString("shutter_permission_repo")
            shutterPermissionForInstall = saved.getBoolean("shutter_permission_install")
            installPermissionRepo = saved.getString("install_permission_repo")
            installPermissionMode = saved.getString("install_permission_mode", InstallerPreference.Mode.DEFAULT.id)
            settingsPermissionMode = saved.getString("settings_permission_mode")
            lastInstallMode = saved.getString("last_install_mode", InstallerPreference.Mode.DEFAULT.id)
            installing = awaitingResult
            if (!awaitingResult && !installRepo.isEmpty()) autoRepo = installRepo
            val list = saved.getStringArrayList("queue")
            if (list != null) queue.addAll(list)
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }

    protected abstract fun refreshView()

    override fun onStart() {
        super.onStart()
        state!!.add(changed)
    }

    override fun onStop() {
        state!!.remove(changed)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        InstalledApp.invalidate()
        refreshView()
        maybeAutoInstall()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    private fun maybeAutoInstall() {
        if (!resumed || autoRepo.isEmpty() || installing) return
        val app = state!!.find(autoRepo)
        if (app != null && ReadyStore.read(this, app) != null) {
            val repo: String? = autoRepo
            autoRepo = ""
            install(repo!!)
        } else if (!state!!.downloading) autoRepo = ""
    }

    protected fun download(repos: MutableList<String?>, automatic: Boolean) {
        if (repos.isEmpty() || state!!.downloading) return
        if (!state!!.preferences.getBoolean("asked_notifications", false)) {
            state!!.preferences.edit().putBoolean("asked_notifications", true).apply()
            if (
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
            )
                requestPermissions(arrayOf<String?>(Manifest.permission.POST_NOTIFICATIONS), 104)
        }
        if (automatic && repos.size == 1) autoRepo = repos.get(0)!!
        startForegroundService(
            Intent(this, DownloadService::class.java)
                .putStringArrayListExtra("repos", ArrayList<String?>(repos)),
        )
    }

    protected fun installPrepared(repos: MutableList<String?>) {
        queue.clear()
        repos
            .stream()
            .filter { r: String? -> r != "AndroidModsManager" }
            .forEach { repo: String? -> queue.add(repo) }
        if (repos.contains("AndroidModsManager")) queue.add("AndroidModsManager")
        if (!queue.isEmpty()) install(queue.peek()!!)
    }

    protected fun install(repo: String) {
        if (installing || shutterPermissionRepo != null || installPermissionRepo != null) return
        val app = state!!.find(repo)
        if (app == null) return
        val ready = ReadyStore.read(this, app)
        if (ready == null) return
        if (ShutterMuteSetup.supports(app)) {
            showShutterSetup(app, install = true)
            return
        }
        val config = InstallerPreference.read(state!!.preferences)
        when (config.mode) {
            InstallerPreference.Mode.ROOT -> {
                runPrivilegedInstall(repo, InstallerPreference.Mode.ROOT)
                return
            }
            InstallerPreference.Mode.SHIZUKU, InstallerPreference.Mode.SUI -> {
                requestShizukuInstallAccess(repo, config.mode)
                return
            }
            InstallerPreference.Mode.DEFAULT -> {
                if (!getPackageManager().canRequestPackageInstalls()) {
                    permissionRepo = repo
                    startActivityForResult(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()),
                        ),
                        101,
                    )
                    return
                }
            }
            InstallerPreference.Mode.CHOOSER, InstallerPreference.Mode.EXTERNAL -> {
                // 外部インストーラーへ FileProvider URI を渡して委譲する。
            }
        }
        installing = true
        installRepo = repo
        installCode = ready.code
        lastInstallMode = config.mode.id
        state!!
            .worker!!
            .execute(
                Runnable {
                    try {
                        ApkVerifier.verify(this, app, ready.file!!, ready.digest!!, ready.code)
                        state!!
                            .main
                            .post(
                                Runnable {
                                    if (!resumed || isFinishing() || isDestroyed) {
                                        installing = false
                                        if (!isFinishing() && !isDestroyed) autoRepo = repo
                                        return@Runnable
                                    }
                                    try {
                                        val uri =
                                            FileProvider.getUriForFile(
                                                this,
                                                BuildConfig.APPLICATION_ID + ".files",
                                                ready.file!!,
                                            )
                                        val intent = if (config.mode == InstallerPreference.Mode.DEFAULT) {
                                            Intent(Intent.ACTION_INSTALL_PACKAGE)
                                                .setDataAndType(uri, AppInstaller.MIME_APK)
                                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                                        } else {
                                            AppInstaller.buildExternalIntent(this, uri, config)
                                        }
                                        if (intent == null) {
                                            awaitingResult = false
                                            installing = false
                                            queue.clear()
                                            message(getString(R.string.installer_external_unavailable))
                                            return@Runnable
                                        }
                                        awaitingResult = true
                                        startActivityForResult(intent, 102)
                                    } catch (failure: RuntimeException) {
                                        awaitingResult = false
                                        installing = false
                                        queue.clear()
                                        message(getString(R.string.install_failed))
                                    }
                                },
                            )
                    } catch (failure: Exception) {
                        state!!
                            .main
                            .post(
                                Runnable {
                                    installing = false
                                    queue.clear()
                                    ReadyStore.clear(applicationContext, app)
                                    if (!resumed || isFinishing() || isDestroyed) return@Runnable
                                    message(
                                        Ui.error(
                                            this,
                                            if (failure is ApkVerifier.Rejected) failure.reason
                                            else "network",
                                        ),
                                    )
                                    refreshView()
                                },
                            )
                    }
                },
            )
    }

    /** 設定ダイアログで Shizuku / Sui を選択した際に権限を確認・要求してから設定を確定する。 */
    internal fun verifyAndSaveShizukuInstaller(mode: InstallerPreference.Mode) {
        AppInstaller.ensureSuiInitialized(this)
        if (mode == InstallerPreference.Mode.SUI && (!AppInstaller.usesSui() || !AppInstaller.shizukuAvailable())) {
            message(getString(R.string.installer_sui_unavailable))
            return
        }
        if (mode == InstallerPreference.Mode.SHIZUKU && !AppInstaller.shizukuAvailable()) {
            message(getString(R.string.installer_shizuku_unavailable))
            return
        }
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                InstallerPreference.write(state!!.preferences, InstallerPreference.Config(mode))
                state!!.notifyChanged()
                val label = getString(
                    if (mode == InstallerPreference.Mode.SUI) R.string.installer_sui else R.string.installer_shizuku,
                )
                Toast.makeText(this, getString(R.string.installer_shizuku_granted, label), Toast.LENGTH_SHORT).show()
                return
            }
            if (!Shizuku.shouldShowRequestPermissionRationale()) {
                settingsPermissionMode = mode.id
                Shizuku.requestPermission(SETTINGS_PERMISSION_REQUEST)
                return
            }
        } catch (_: RuntimeException) {
            settingsPermissionMode = null
        }
        message(getString(R.string.installer_shizuku_denied))
    }

    private fun requestShizukuInstallAccess(repo: String, mode: InstallerPreference.Mode) {
        AppInstaller.ensureSuiInitialized(this)
        if (mode == InstallerPreference.Mode.SUI && (!AppInstaller.usesSui() || !AppInstaller.shizukuAvailable())) {
            queue.clear()
            message(getString(R.string.installer_sui_unavailable))
            return
        }
        if (mode == InstallerPreference.Mode.SHIZUKU && !AppInstaller.shizukuAvailable()) {
            queue.clear()
            message(getString(R.string.installer_shizuku_unavailable))
            return
        }
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                runPrivilegedInstall(repo, mode)
                return
            }
            if (!Shizuku.shouldShowRequestPermissionRationale()) {
                installPermissionRepo = repo
                installPermissionMode = mode.id
                Shizuku.requestPermission(INSTALL_PERMISSION_REQUEST)
                return
            }
        } catch (_: RuntimeException) {
            installPermissionRepo = null
        }
        queue.clear()
        message(getString(R.string.installer_shizuku_denied))
    }

    private fun runPrivilegedInstall(repo: String, mode: InstallerPreference.Mode) {
        if (installing || isFinishing || isDestroyed) return
        val manager = state ?: return
        val app = manager.find(repo) ?: return
        val context = applicationContext
        val ready = ReadyStore.read(context, app)
        if (ready == null) {
            queue.clear()
            refreshView()
            return
        }
        installing = true
        Toast.makeText(this, getString(R.string.installer_installing, app.title), Toast.LENGTH_SHORT).show()
        manager.worker!!.execute {
            val failure = runCatching {
                AppInstaller.installPrivileged(context, app, ready, mode)
                ReadyStore.clear(context, app)
            }.exceptionOrNull()
            InstalledApp.invalidate()
            manager.notifyChanged()
            manager.main.post {
                installing = false
                if (isFinishing || isDestroyed) return@post
                refreshView()
                if (failure != null) {
                    queue.clear()
                    if (failure is ApkVerifier.Rejected) {
                        ReadyStore.clear(context, app)
                        message(Ui.error(this, failure.reason))
                    } else {
                        val detail = failure.cause?.localizedMessage ?: failure.localizedMessage ?: ""
                        message(getString(R.string.installer_privileged_failed, detail))
                    }
                } else {
                    Toast.makeText(this, getString(R.string.installer_installed, app.title), Toast.LENGTH_SHORT).show()
                    if (queue.peek() == repo) queue.remove()
                    scheduleNextInstall()
                }
            }
        }
    }

    protected fun showShutterSetup(app: AppEntry, install: Boolean) {
        if (installing || shutterPermissionRepo != null || !ShutterMuteSetup.supports(app)) return
        val repo = requireNotNull(app.repo)
        val shizuku = ShutterMuteSetup.shizukuAvailable()
        val explanation = getString(if (install) R.string.shutter_install_prompt else R.string.shutter_grant_prompt)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.shutter_setup_title)
            .setMessage(if (shizuku) explanation else explanation + "\n\n" + getString(R.string.shutter_no_broker))
            .setNegativeButton(R.string.cancel) { _, _ -> queue.clear() }
            .setOnCancelListener { queue.clear() }
        if (shizuku) {
            dialog.setPositiveButton(if (ShutterMuteSetup.usesSui()) R.string.shutter_sui else R.string.shutter_shizuku) { _, _ ->
                requestShutterAccess(repo, install)
            }
            dialog.setNeutralButton(R.string.shutter_root) { _, _ ->
                runShutterSetup(repo, install, ShutterMuteSetup.Backend.ROOT)
            }
        } else {
            dialog.setPositiveButton(R.string.shutter_root) { _, _ ->
                runShutterSetup(repo, install, ShutterMuteSetup.Backend.ROOT)
            }
        }
        dialog.show()
            .findViewById<android.widget.TextView>(android.R.id.message)
            ?.setLineSpacing(4 * resources.displayMetrics.density, 1f)
    }

    private fun requestShutterAccess(repo: String, install: Boolean) {
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                runShutterSetup(repo, install, ShutterMuteSetup.Backend.SHIZUKU)
                return
            }
            if (!Shizuku.shouldShowRequestPermissionRationale()) {
                shutterPermissionRepo = repo
                shutterPermissionForInstall = install
                Shizuku.requestPermission(SHUTTER_PERMISSION_REQUEST)
                return
            }
        } catch (_: RuntimeException) {
            shutterPermissionRepo = null
        }
        queue.clear()
        message(getString(R.string.shutter_access_denied))
    }

    private fun runShutterSetup(repo: String, install: Boolean, backend: ShutterMuteSetup.Backend) {
        if (installing || isFinishing || isDestroyed) return
        val manager = state ?: return
        val app = manager.find(repo) ?: return
        val context = applicationContext
        val ready = if (install) ReadyStore.read(context, app) else null
        if (install && ready == null) {
            queue.clear()
            refreshView()
            return
        }
        installing = true
        manager.worker!!.execute {
            var apkInstalled = false
            val failure = runCatching {
                if (ready != null) {
                    ShutterMuteSetup.install(context, app, ready, backend)
                    apkInstalled = true
                    ReadyStore.clear(context, app)
                }
                ShutterMuteSetup.grantPermission(context, app, backend)
            }.exceptionOrNull()
            InstalledApp.invalidate()
            manager.notifyChanged()
            manager.main.post {
                installing = false
                if (isFinishing || isDestroyed) return@post
                refreshView()
                if (failure != null) {
                    queue.clear()
                    val detail = if (failure is ApkVerifier.Rejected) {
                        Ui.error(this, failure.reason)
                    } else {
                        failure.cause?.localizedMessage ?: failure.localizedMessage ?: ""
                    }
                    val resource = when {
                        apkInstalled -> R.string.shutter_installed_grant_failed
                        install -> R.string.shutter_install_failed
                        else -> R.string.shutter_grant_failed
                    }
                    message(getString(resource, detail))
                } else {
                    Toast.makeText(this, R.string.shutter_granted, Toast.LENGTH_SHORT).show()
                    if (install && queue.peek() == repo) queue.remove()
                    scheduleNextInstall()
                }
            }
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request == 101) {
            val repo: String? = permissionRepo
            permissionRepo = ""
            if (getPackageManager().canRequestPackageInstalls()) install(repo!!) else queue.clear()
        }
        if (request == 102) {
            installing = false
            awaitingResult = false
            val app = state!!.find(installRepo)
            val now: InstalledApp? = if (app == null) null else InstalledApp.fresh(this, app)
            val success: Boolean = now != null && now.code >= installCode
            if (success) {
                ReadyStore.clear(this, app!!)
                if (!queue.isEmpty() && queue.peek() == installRepo) queue.remove()
            } else {
                queue.clear()
                if (InstallerPreference.Mode.fromId(lastInstallMode) == InstallerPreference.Mode.DEFAULT) {
                    Toast.makeText(this, R.string.install_canceled, Toast.LENGTH_SHORT).show()
                }
            }
            installRepo = ""
            refreshView()
            if (success) scheduleNextInstall()
        }
    }

    /** 次の待機中アプリがあれば、Activity が有効かつ先頭が変わっていないことを確認して遅延起動する。 */
    private fun scheduleNextInstall() {
        val manager = state ?: return
        val next = queue.peek() ?: return
        manager.main.postDelayed(
            {
                if (!isFinishing && !isDestroyed && queue.peek() == next) {
                    install(next)
                }
            },
            250,
        )
    }

    protected fun message(body: String?) {
        if (isFinishing || isDestroyed) return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.error_title)
            .setMessage(body)
            .setPositiveButton(R.string.close, null)
            .show()
            .findViewById<android.widget.TextView>(android.R.id.message)
            ?.apply {
                setLineSpacing(4 * resources.displayMetrics.density, 1f)
                setTextIsSelectable(true)
            }
    }

    override fun onSaveInstanceState(out: Bundle) {
        out.putString("auto", autoRepo)
        out.putString("install", installRepo)
        out.putString("permission", permissionRepo)
        out.putLong("install_code", installCode)
        out.putBoolean("awaiting", awaitingResult)
        out.putString("shutter_permission_repo", shutterPermissionRepo)
        out.putBoolean("shutter_permission_install", shutterPermissionForInstall)
        out.putString("install_permission_repo", installPermissionRepo)
        out.putString("install_permission_mode", installPermissionMode)
        out.putString("settings_permission_mode", settingsPermissionMode)
        out.putString("last_install_mode", lastInstallMode)
        out.putStringArrayList("queue", ArrayList<String?>(queue))
        super.onSaveInstanceState(out)
    }

    private companion object {
        const val SHUTTER_PERMISSION_REQUEST = 105
        const val INSTALL_PERMISSION_REQUEST = 106
        const val SETTINGS_PERMISSION_REQUEST = 107
    }
}
