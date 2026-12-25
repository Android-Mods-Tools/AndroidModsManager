package dev.ryuya.androidmods

import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * 設定タブから使用する APK インストーラーを選択するダイアログを表示する。
 *
 * 未検出の Shizuku / Sui は選択肢へ出さず（現在選択中の場合のみ未検出として表示）、
 * root / Shizuku / Sui 選択時はその場で権限の有無を確認してから設定を確定する。
 */
internal object InstallerDialog {
    internal data class BuiltInCandidate(
        val mode: InstallerPreference.Mode,
        val unavailable: Boolean = false,
    )

    private data class Option(
        val label: String,
        val config: InstallerPreference.Config,
    )

    /** 稼働状態と現在選択値に応じて表示すべき組み込みインストーラー候補を決定する。 */
    internal fun visibleBuiltInModes(
        binderAvailable: Boolean,
        usesSui: Boolean,
        currentMode: InstallerPreference.Mode,
    ): List<BuiltInCandidate> {
        val result = mutableListOf(BuiltInCandidate(InstallerPreference.Mode.DEFAULT))
        val shizukuReady = AppInstaller.available(InstallerPreference.Mode.SHIZUKU, binderAvailable, usesSui)
        val suiReady = AppInstaller.available(InstallerPreference.Mode.SUI, binderAvailable, usesSui)
        if (shizukuReady || currentMode == InstallerPreference.Mode.SHIZUKU) {
            result += BuiltInCandidate(InstallerPreference.Mode.SHIZUKU, unavailable = !shizukuReady)
        }
        result += BuiltInCandidate(InstallerPreference.Mode.ROOT)
        if (suiReady || currentMode == InstallerPreference.Mode.SUI) {
            result += BuiltInCandidate(InstallerPreference.Mode.SUI, unavailable = !suiReady)
        }
        result += BuiltInCandidate(InstallerPreference.Mode.CHOOSER)
        return result
    }

    fun show(activity: InstallerActivity, state: ManagerState) {
        if (activity.isFinishing || activity.isDestroyed) return
        AppInstaller.ensureSuiInitialized(activity)

        val current = InstallerPreference.read(state.preferences)
        val binderUp = AppInstaller.shizukuAvailable()
        val isSui = AppInstaller.usesSui()

        val options = visibleBuiltInModes(binderUp, isSui, current.mode).map { candidate ->
            val baseLabel = when (candidate.mode) {
                InstallerPreference.Mode.DEFAULT -> activity.getString(R.string.installer_default)
                InstallerPreference.Mode.SHIZUKU -> activity.getString(R.string.installer_shizuku)
                InstallerPreference.Mode.ROOT -> activity.getString(R.string.installer_root)
                InstallerPreference.Mode.SUI -> activity.getString(R.string.installer_sui)
                InstallerPreference.Mode.CHOOSER -> activity.getString(R.string.installer_chooser)
                InstallerPreference.Mode.EXTERNAL -> ""
            }
            val label = if (candidate.unavailable) {
                activity.getString(R.string.installer_mode_unavailable, baseLabel)
            } else {
                baseLabel
            }
            Option(label = label, config = InstallerPreference.Config(candidate.mode))
        }.toMutableList()

        val externals = AppInstaller.queryExternalInstallers(activity)
        for (ext in externals) {
            options += Option(
                label = ext.label,
                config = InstallerPreference.Config(
                    mode = InstallerPreference.Mode.EXTERNAL,
                    component = ext.component(),
                    action = ext.action,
                    label = ext.label,
                ),
            )
        }

        var checkedIndex = options.indexOfFirst { opt ->
            opt.config.mode == current.mode &&
                (current.mode != InstallerPreference.Mode.EXTERNAL || opt.config.component == current.component)
        }
        if (checkedIndex < 0 && current.mode == InstallerPreference.Mode.EXTERNAL) {
            val missingLabel = activity.getString(
                R.string.installer_external_missing,
                current.label.ifEmpty { current.component },
            )
            options += Option(label = missingLabel, config = current)
            checkedIndex = options.lastIndex
        }
        if (checkedIndex < 0) checkedIndex = 0

        val labels = options.map { it.label }.toTypedArray()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.installer_title)
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                val chosen = options[which].config
                dialog.dismiss()
                applySelection(activity, state, chosen)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applySelection(
        activity: InstallerActivity,
        state: ManagerState,
        chosen: InstallerPreference.Config,
    ) {
        val request = state.selection.begin()
        when (chosen.mode) {
            InstallerPreference.Mode.ROOT -> verifyAndSaveRoot(activity, state, request)
            InstallerPreference.Mode.SHIZUKU, InstallerPreference.Mode.SUI -> {
                state.permissions.select(chosen.mode, request, activity.screenId)
            }
            else -> {
                InstallerPreference.write(state.preferences, chosen)
                state.notifyChanged()
            }
        }
    }

    /** root 選択時に `su -c id` で実際に root 権限があるかを確認してから設定を保存する。 */
    private fun verifyAndSaveRoot(activity: InstallerActivity, state: ManagerState, request: Long) {
        Toast.makeText(activity, R.string.installer_root_checking, Toast.LENGTH_SHORT).show()
        val screen = activity.screenId
        state.operations.execute {
            val granted = AppInstaller.checkRootAccess()
            state.main.post {
                if (!state.selection.isCurrent(request)) return@post
                if (granted) {
                    InstallerPreference.write(
                        state.preferences,
                        InstallerPreference.Config(InstallerPreference.Mode.ROOT),
                    )
                    state.notifyChanged()
                    Toast.makeText(state.context, R.string.installer_root_granted, Toast.LENGTH_SHORT).show()
                } else {
                    state.installs.failure = screen to state.context.getString(R.string.installer_root_denied)
                    state.notifyChanged()
                }
            }
        }
    }
}
