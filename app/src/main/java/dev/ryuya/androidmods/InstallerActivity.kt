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
import dev.ryuya.androidmods.InstallSession.Phase
import dev.ryuya.androidmods.InstallSession.Target
import dev.ryuya.androidmods.InstallerPreference.Mode
import java.util.UUID

/** 操作を開始した画面が表示されているときだけ、次の確認や外部画面を開く。 */
abstract class InstallerActivity : AppCompatActivity() {
    @JvmField protected var state: ManagerState? = null
    private val manager get() = requireNotNull(state)
    private val session get() = manager.installs
    internal lateinit var screenId: String
        private set
    private var resumed = false
    private var confirmation: androidx.appcompat.app.AlertDialog? = null
    private val changed: (Set<ManagerState.Change>) -> Unit = { changes ->
        if (changes.size == 1 && ManagerState.Change.PROGRESS in changes) {
            refreshProgress()
        } else {
            refreshView()
            continueInstall()
        }
    }

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        state = ManagerState.get(this)
        screenId = saved?.getString("screen") ?: UUID.randomUUID().toString()
        AppInstaller.ensureSuiInitialized(this)
        if (saved != null && saved.getString("process") != PROCESS && !session.busy) {
            restoreExternalResult(saved)
        }
    }

    protected abstract fun refreshView()
    protected abstract fun refreshProgress()

    override fun onStart() {
        super.onStart()
        manager.add(changed)
    }

    override fun onStop() {
        manager.remove(changed)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        InstalledApp.invalidate()
        InstallerPreference.invalidateLabel()
        refreshView()
        continueInstall()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        confirmation?.dismiss()
        if (isFinishing) session.detach(screenId)
        super.onDestroy()
    }

    private fun continueInstall() {
        if (!resumed || isFinishing || isDestroyed) return
        session.failure?.let { (screen, body) ->
            if (screen == screenId) {
                session.failure = null
                message(body)
            }
        }
        if (session.owner != screenId || !manager.cacheLoaded) return
        when (session.phase) {
            Phase.NEXT -> startNext()
            Phase.CONFIRM -> if (confirmation?.isShowing != true) confirmShutter(requireNotNull(session.target))
            Phase.LAUNCH -> launchInstaller(requireNotNull(session.target))
            else -> Unit
        }
    }

    protected fun download(repos: List<String?>, automatic: Boolean) {
        val requested = ArrayList(repos.filterNotNull().distinct())
        if (requested.isEmpty()) return
        val run = manager.beginDownload(screenId, requested.singleOrNull().takeIf { automatic }) ?: return
        try {
            if (!manager.preferences.getBoolean("asked_notifications", false)) {
                manager.preferences.edit().putBoolean("asked_notifications", true).apply()
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 104)
            }
            val service = Intent(this, DownloadService::class.java)
                .putExtra("request", run.id)
                .putStringArrayListExtra("repos", requested)
            if (startForegroundService(service) == null) manager.finishDownload(run, "network")
        } catch (_: RuntimeException) {
            manager.finishDownload(run, "network")
        }
    }

    protected fun installPrepared(repos: List<String?>) {
        if (session.begin(screenId, repos.filterNotNull())) continueInstall()
    }

    protected fun install(repo: String) = installPrepared(listOf(repo))

    private fun startNext() {
        val app = manager.find(session.next)
        val ready = app?.let { ReadyStore.read(this, it) }
        if (app == null || ready == null || (session.expected != null && ready != session.expected)) {
            InstallOperations.finish(manager, false)
            return
        }
        val target = Target(app, ready, InstallerPreference.read(manager.preferences))
        session.target = target
        if (ShutterMuteSetup.supports(app)) {
            confirmShutter(target)
            return
        }
        when (target.config.mode) {
            Mode.ROOT -> InstallOperations.run(manager, target)
            Mode.SHIZUKU, Mode.SUI -> manager.permissions.authorize(target, shutter = false)
            Mode.DEFAULT -> {
                if (packageManager.canRequestPackageInstalls()) {
                    InstallOperations.verify(manager, target)
                    return
                }
                session.phase = Phase.SOURCES
                try {
                    startActivityForResult(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
                        SOURCES_REQUEST,
                    )
                } catch (_: RuntimeException) {
                    InstallOperations.finish(manager, false, getString(R.string.install_failed))
                }
            }
            Mode.CHOOSER, Mode.EXTERNAL -> InstallOperations.verify(manager, target)
        }
    }

    private fun launchInstaller(target: Target) {
        val ready = requireNotNull(target.ready)
        try {
            ReadyStore.requireCurrent(this, target.app, ready)
            val uri = FileProvider.getUriForFile(this, BuildConfig.APPLICATION_ID + ".files", ready.file)
            val intent = if (target.config.mode == Mode.DEFAULT) {
                Intent(Intent.ACTION_INSTALL_PACKAGE)
                    .setDataAndType(uri, AppInstaller.MIME_APK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra(Intent.EXTRA_RETURN_RESULT, true)
            } else {
                AppInstaller.buildExternalIntent(this, uri, target.config)
            }
            if (intent == null) {
                InstallOperations.finish(manager, false, getString(R.string.installer_external_unavailable))
                return
            }
            session.phase = Phase.EXTERNAL
            startActivityForResult(intent, INSTALL_REQUEST)
        } catch (_: Exception) {
            InstallOperations.finish(manager, false, getString(R.string.install_failed))
        }
    }

    protected fun showShutterSetup(app: AppEntry) {
        if (!ShutterMuteSetup.supports(app)) return
        val repo = requireNotNull(app.repo)
        if (session.begin(screenId, listOf(repo))) {
            val target = Target(app, null, InstallerPreference.read(manager.preferences))
            session.target = target
            confirmShutter(target)
        }
    }

    private fun confirmShutter(target: Target) {
        session.phase = Phase.CONFIRM
        val shizuku = ShutterMuteSetup.shizukuAvailable()
        val explanation = getString(
            if (target.ready != null) R.string.shutter_install_prompt else R.string.shutter_grant_prompt,
        )
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.shutter_setup_title)
            .setMessage(if (shizuku) explanation else explanation + "\n\n" + getString(R.string.shutter_no_broker))
            .setNegativeButton(R.string.cancel) { _, _ -> InstallOperations.finish(manager, false) }
            .setOnCancelListener { InstallOperations.finish(manager, false) }
        if (shizuku) {
            dialog.setPositiveButton(if (ShutterMuteSetup.usesSui()) R.string.shutter_sui else R.string.shutter_shizuku) { _, _ ->
                manager.permissions.authorize(target, shutter = true)
            }
            dialog.setNeutralButton(R.string.shutter_root) { _, _ ->
                InstallOperations.run(manager, target, ShutterMuteSetup.Backend.ROOT)
            }
        } else {
            dialog.setPositiveButton(R.string.shutter_root) { _, _ ->
                InstallOperations.run(manager, target, ShutterMuteSetup.Backend.ROOT)
            }
        }
        confirmation = dialog.show()
        confirmation?.findViewById<android.widget.TextView>(android.R.id.message)
            ?.setLineSpacing(4 * resources.displayMetrics.density, 1f)
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (session.owner != screenId) return
        val target = session.target ?: return
        val ready = target.ready ?: return
        if (request == SOURCES_REQUEST && session.phase == Phase.SOURCES) {
            if (packageManager.canRequestPackageInstalls() && ReadyStore.read(this, target.app) == ready)
                InstallOperations.verify(manager, target)
            else InstallOperations.finish(manager, false)
        } else if (request == INSTALL_REQUEST && session.awaitingResult) {
            val now = InstalledApp.fresh(this, target.app)
            val success = now != null && now.code >= ready.code
            if (success) {
                ReadyStore.clear(this, target.app, ready)
            } else if (target.config.mode == Mode.DEFAULT) {
                Toast.makeText(this, R.string.install_canceled, Toast.LENGTH_SHORT).show()
            }
            InstallOperations.finish(manager, success)
        }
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
        out.putString("screen", screenId)
        out.putString("process", PROCESS)
        if (session.owner == screenId && session.awaitingResult) {
            out.putString("external", session.installRepo)
            out.putLong("code", requireNotNull(session.installCode))
            out.putString("digest", session.target?.ready?.digest)
            out.putString("mode", session.target?.config?.mode?.id)
            out.putStringArrayList("queue", session.pendingRepos())
        }
        super.onSaveInstanceState(out)
    }

    /** プロセス消失時は外部画面の結果待ちだけを復元し、起動済みの Intent を再送しない。 */
    private fun restoreExternalResult(saved: Bundle) {
        val repo = saved.getString("external") ?: return
        val app = manager.find(repo) ?: return
        val digest = saved.getString("digest") ?: return
        val file = ReadyStore.existingFile(filesDir, app) ?: return
        val ready = ReadyStore.Ready(file, saved.getLong("code"), "", digest)
        val pending = saved.getStringArrayList("queue") ?: return
        if (pending.firstOrNull() != repo || !session.begin(screenId, pending)) return
        session.target = Target(app, ready, InstallerPreference.Config(Mode.fromId(saved.getString("mode"))))
        session.phase = Phase.EXTERNAL
    }

    private companion object {
        val PROCESS = UUID.randomUUID().toString()
        const val SOURCES_REQUEST = 101
        const val INSTALL_REQUEST = 102
    }
}
