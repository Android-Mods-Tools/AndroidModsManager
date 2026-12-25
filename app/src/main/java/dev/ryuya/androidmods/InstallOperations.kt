package dev.ryuya.androidmods

import android.widget.Toast
import dev.ryuya.androidmods.InstallSession.Phase
import dev.ryuya.androidmods.InstallSession.Target

/** 画面に依存しない検証・インストールと結果処理。状態遷移はメインスレッドで行う。 */
internal object InstallOperations {
    fun finish(state: ManagerState, success: Boolean, error: String? = null) {
        val session = state.installs
        val owner = session.owner
        if (error != null && owner != null) session.failure = owner to error
        session.resetInstallState(success)
        InstalledApp.invalidate()
        InstallerPreference.invalidateLabel()
        state.notifyChanged(ManagerState.Change.INSTALLED)
        if (session.phase == Phase.DELAY) {
            state.main.postDelayed({
                if (session.owner == owner && session.phase == Phase.DELAY) {
                    session.phase = Phase.NEXT
                    state.notifyChanged(ManagerState.Change.READY)
                }
            }, 250)
        }
    }

    fun verify(state: ManagerState, target: Target) {
        val context = state.context
        val ready = requireNotNull(target.ready)
        val app = target.app
        state.installs.phase = Phase.VERIFYING
        state.operations.execute {
            val failure = runCatching {
                ApkVerifier.verify(context, app, ready.file, ready.digest, ready.code)
            }.exceptionOrNull()
            if (failure != null) ReadyStore.clear(context, app, ready)
            state.main.post {
                if (state.installs.target !== target) return@post
                if (failure == null) {
                    state.installs.phase = Phase.LAUNCH
                    state.notifyChanged(ManagerState.Change.READY)
                } else {
                    finish(state, false, Ui.error(context, (failure as? ApkVerifier.Rejected)?.reason))
                }
            }
        }
    }

    fun run(state: ManagerState, target: Target, shutter: ShutterMuteSetup.Backend? = null) {
        val context = state.context
        val app = target.app
        val ready = target.ready
        state.installs.phase = Phase.WORKING
        if (shutter == null) {
            Toast.makeText(context, context.getString(R.string.installer_installing, app.title), Toast.LENGTH_SHORT).show()
        }
        state.operations.execute {
            var installed = false
            val failure = runCatching {
                if (ready != null) {
                    ReadyStore.requireCurrent(context, app, ready)
                    if (shutter == null) {
                        AppInstaller.installPrivileged(context, app, ready, target.config.mode)
                    } else {
                        ShutterMuteSetup.install(context, app, ready, shutter)
                    }
                    installed = true
                    ReadyStore.clear(context, app, ready)
                }
                if (shutter != null) ShutterMuteSetup.grantPermission(context, app, shutter)
            }.exceptionOrNull()
            if (failure is ApkVerifier.Rejected && ready != null) ReadyStore.clear(context, app, ready)
            state.main.post {
                if (state.installs.target !== target) return@post
                if (failure == null) {
                    val notice = if (shutter != null) context.getString(R.string.shutter_granted)
                        else context.getString(R.string.installer_installed, app.title)
                    Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
                    finish(state, true)
                } else {
                    val detail = if (failure is ApkVerifier.Rejected) Ui.error(context, failure.reason)
                        else failure.cause?.localizedMessage ?: failure.localizedMessage.orEmpty()
                    val message = when {
                        shutter == null && failure is ApkVerifier.Rejected -> detail
                        shutter == null -> context.getString(R.string.installer_privileged_failed, detail)
                        installed -> context.getString(R.string.shutter_installed_grant_failed, detail)
                        ready != null -> context.getString(R.string.shutter_install_failed, detail)
                        else -> context.getString(R.string.shutter_grant_failed, detail)
                    }
                    finish(state, false, message)
                }
            }
        }
    }
}
