package dev.ryuya.androidmods

import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * 設定タブから使用する APK インストーラーを選択するダイアログを表示する。
 */
internal object InstallerDialog {
    private data class Option(
        val label: String,
        val config: InstallerPreference.Config,
    )

    fun show(activity: AppCompatActivity, state: ManagerState) {
        if (activity.isFinishing || activity.isDestroyed) return
        AppInstaller.ensureSuiInitialized(activity)

        val current = InstallerPreference.read(state.preferences)
        val binderUp = AppInstaller.shizukuAvailable()
        val isSui = AppInstaller.usesSui()

        val shizukuStatus = activity.getString(
            if (binderUp && !isSui) R.string.installer_status_ready else R.string.installer_status_unavailable,
        )
        val suiStatus = activity.getString(
            if (binderUp && isSui) R.string.installer_status_ready else R.string.installer_status_unavailable,
        )

        val options = mutableListOf(
            Option(
                label = activity.getString(R.string.installer_default),
                config = InstallerPreference.Config(InstallerPreference.Mode.DEFAULT),
            ),
            Option(
                label = activity.getString(R.string.installer_option_with_status, activity.getString(R.string.installer_shizuku), shizukuStatus),
                config = InstallerPreference.Config(InstallerPreference.Mode.SHIZUKU),
            ),
            Option(
                label = activity.getString(R.string.installer_root),
                config = InstallerPreference.Config(InstallerPreference.Mode.ROOT),
            ),
            Option(
                label = activity.getString(R.string.installer_option_with_status, activity.getString(R.string.installer_sui), suiStatus),
                config = InstallerPreference.Config(InstallerPreference.Mode.SUI),
            ),
            Option(
                label = activity.getString(R.string.installer_chooser),
                config = InstallerPreference.Config(InstallerPreference.Mode.CHOOSER),
            ),
        )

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
                InstallerPreference.write(state.preferences, chosen)
                state.notifyChanged()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
