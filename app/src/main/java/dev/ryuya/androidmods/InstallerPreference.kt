package dev.ryuya.androidmods

import android.content.Context
import android.content.SharedPreferences

/**
 * APK インストール方式の設定モデルと永続化を担当する。
 */
internal object InstallerPreference {
    const val KEY_MODE = "installer_mode"
    const val KEY_COMPONENT = "installer_component"
    const val KEY_ACTION = "installer_action"
    const val KEY_LABEL = "installer_label"

    const val ACTION_INSTALL = "install"
    const val ACTION_VIEW = "view"

    enum class Mode(val id: String) {
        DEFAULT("default"),
        SHIZUKU("shizuku"),
        ROOT("root"),
        SUI("sui"),
        CHOOSER("chooser"),
        EXTERNAL("external");

        /** サイレントインストールを行う特権バックエンドかを返す。 */
        fun isPrivileged(): Boolean = this == SHIZUKU || this == ROOT || this == SUI

        companion object {
            fun fromId(raw: String?): Mode =
                entries.firstOrNull { it.id == raw } ?: DEFAULT
        }
    }

    data class Config(
        val mode: Mode = Mode.DEFAULT,
        val component: String = "",
        val action: String = ACTION_INSTALL,
        val label: String = "",
    )

    fun read(prefs: SharedPreferences): Config {
        val mode = Mode.fromId(prefs.getString(KEY_MODE, Mode.DEFAULT.id))
        if (mode != Mode.EXTERNAL) return Config(mode = mode)
        val component = prefs.getString(KEY_COMPONENT, "").orEmpty().trim()
        if (component.isEmpty() || !component.contains('/')) {
            return Config(mode = Mode.CHOOSER)
        }
        val action = when (prefs.getString(KEY_ACTION, ACTION_INSTALL)) {
            ACTION_VIEW -> ACTION_VIEW
            else -> ACTION_INSTALL
        }
        val label = prefs.getString(KEY_LABEL, "").orEmpty().trim()
        return Config(mode = Mode.EXTERNAL, component = component, action = action, label = label)
    }

    fun write(prefs: SharedPreferences, config: Config) {
        invalidateLabel()
        val edit = prefs.edit().putString(KEY_MODE, config.mode.id)
        if (config.mode == Mode.EXTERNAL) {
            edit.putString(KEY_COMPONENT, config.component)
                .putString(KEY_ACTION, config.action)
                .putString(KEY_LABEL, config.label)
        } else {
            edit.remove(KEY_COMPONENT)
                .remove(KEY_ACTION)
                .remove(KEY_LABEL)
        }
        edit.apply()
    }

    private var cachedComponent: String? = null
    private var cachedLabel: String? = null

    fun invalidateLabel() {
        cachedComponent = null
        cachedLabel = null
    }

    internal fun externalLabel(component: String, resolve: () -> String?): String? {
        if (component != cachedComponent) {
            cachedLabel = resolve()
            cachedComponent = component
        }
        return cachedLabel
    }

    /** 現在の設定値を設定画面向けの表示ラベルへ変換する。 */
    fun summary(context: Context, config: Config): String = when (config.mode) {
        Mode.DEFAULT -> context.getString(R.string.installer_default)
        Mode.SHIZUKU -> context.getString(R.string.installer_shizuku)
        Mode.ROOT -> context.getString(R.string.installer_root)
        Mode.SUI -> context.getString(R.string.installer_sui)
        Mode.CHOOSER -> context.getString(R.string.installer_chooser)
        Mode.EXTERNAL -> {
            val resolved = externalLabel(config.component) {
                AppInstaller.resolveExternalLabel(context, config.component)
            }
            when {
                resolved != null -> resolved
                config.label.isNotEmpty() -> context.getString(R.string.installer_external_missing, config.label)
                else -> context.getString(R.string.installer_chooser)
            }
        }
    }
}
