package dev.ryuya.androidmods

import android.content.pm.PackageManager
import android.widget.Toast
import rikka.shizuku.Shizuku

/** 権限要求ごとに別の番号を使い、画面を再生成している間の結果も受け取る。 */
internal class InstallerPermissions(private val state: ManagerState) {
    private var serial = 200
    private var settings: Pair<Int, (Boolean) -> Unit>? = null
    private var install: Pair<Int, (Boolean) -> Unit>? = null

    init {
        Shizuku.addRequestPermissionResultListener { code, result ->
            state.main.post {
                val callback = when (code) {
                    settings?.first -> settings?.second.also { settings = null }
                    install?.first -> install?.second.also { install = null }
                    else -> null
                }
                callback?.invoke(result == PackageManager.PERMISSION_GRANTED)
            }
        }
    }

    private fun request(forSettings: Boolean, complete: (Boolean) -> Unit) {
        val code = ++serial
        if (forSettings) settings = null else install = null
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                complete(true)
                return
            }
            if (!Shizuku.shouldShowRequestPermissionRationale()) {
                if (forSettings) settings = code to complete else install = code to complete
                Shizuku.requestPermission(code)
                return
            }
        } catch (_: RuntimeException) {
            if (forSettings) settings = null else install = null
        }
        complete(false)
    }

    fun select(mode: InstallerPreference.Mode, selectionId: Long, screen: String) {
        val context = state.context
        AppInstaller.ensureSuiInitialized(context)
        fun save(granted: Boolean) {
            if (!state.selection.isCurrent(selectionId)) return
            if (!AppInstaller.available(mode)) {
                state.installs.failure = screen to context.getString(AppInstaller.unavailableMessage(mode))
            } else if (!granted) {
                state.installs.failure = screen to context.getString(R.string.installer_shizuku_denied)
            } else {
                InstallerPreference.write(state.preferences, InstallerPreference.Config(mode))
                val label = InstallerPreference.summary(context, InstallerPreference.Config(mode))
                Toast.makeText(context, context.getString(R.string.installer_shizuku_granted, label), Toast.LENGTH_SHORT).show()
            }
            state.notifyChanged()
        }
        if (!AppInstaller.available(mode)) save(false) else request(true, ::save)
    }

    fun authorize(target: InstallSession.Target, shutter: Boolean) {
        val context = state.context
        val session = state.installs
        val mode = target.config.mode
        AppInstaller.ensureSuiInitialized(context)
        session.phase = InstallSession.Phase.PERMISSION
        fun available() = if (shutter) ShutterMuteSetup.shizukuAvailable() else AppInstaller.available(mode)
        fun authorized(granted: Boolean) {
            if (session.target !== target || session.phase != InstallSession.Phase.PERMISSION) return
            if (granted && available()) {
                InstallOperations.run(state, target, if (shutter) ShutterMuteSetup.Backend.SHIZUKU else null)
            } else {
                val error = when {
                    shutter -> R.string.shutter_access_denied
                    !available() -> AppInstaller.unavailableMessage(mode)
                    else -> R.string.installer_shizuku_denied
                }
                InstallOperations.finish(state, false, context.getString(error))
            }
        }
        if (available()) request(false, ::authorized) else authorized(false)
    }
}
