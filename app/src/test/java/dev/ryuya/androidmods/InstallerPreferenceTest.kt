package dev.ryuya.androidmods

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** インストーラー設定の永続化および外部インストーラー抽出ロジックを検証する単体テスト。 */
class InstallerPreferenceTest {
    private class MemoryPrefs : SharedPreferences {
        val values = LinkedHashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = values
        override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = values.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            override fun putString(key: String?, value: String?) = apply { pending[key!!] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = this
            override fun putInt(key: String?, value: Int) = apply { pending[key!!] = value }
            override fun putLong(key: String?, value: Long) = apply { pending[key!!] = value }
            override fun putFloat(key: String?, value: Float) = apply { pending[key!!] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { pending[key!!] = value }
            override fun remove(key: String?) = apply { pending[key!!] = null }
            override fun clear() = apply { values.clear() }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                for ((k, v) in pending) if (v == null) values.remove(k) else values[k] = v
            }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }

    @Test
    fun roundTripsAllBuiltInModesAndExternalInstaller() {
        val prefs = MemoryPrefs()
        assertEquals(InstallerPreference.Mode.DEFAULT, InstallerPreference.read(prefs).mode)

        for (mode in listOf(
            InstallerPreference.Mode.SHIZUKU,
            InstallerPreference.Mode.ROOT,
            InstallerPreference.Mode.SUI,
            InstallerPreference.Mode.CHOOSER,
            InstallerPreference.Mode.DEFAULT,
        )) {
            InstallerPreference.write(prefs, InstallerPreference.Config(mode = mode))
            val read = InstallerPreference.read(prefs)
            assertEquals(mode, read.mode)
            assertEquals("", read.component)
        }

        val external = InstallerPreference.Config(
            mode = InstallerPreference.Mode.EXTERNAL,
            component = "com.rosan.installer.x.revived/com.rosan.installer.ui.activity.InstallerActivity",
            action = InstallerPreference.ACTION_INSTALL,
            label = "InstallerX Revived",
        )
        InstallerPreference.write(prefs, external)
        assertEquals(external, InstallerPreference.read(prefs))

        // 無効な外部コンポーネント値は CHOOSER へ安全にフォールバックする
        prefs.edit().putString(InstallerPreference.KEY_COMPONENT, "broken").apply()
        assertEquals(InstallerPreference.Mode.CHOOSER, InstallerPreference.read(prefs).mode)
    }

    @Test
    fun filtersThirdPartyApkInstallerActivitiesCleanly() {
        assertTrue(
            AppInstaller.isLikelyApkInstallerActivity(
                "com.aefyr.sai",
                "com.aefyr.sai.ui.activities.ApkActionViewProxyActivity",
            ),
        )
        assertTrue(
            AppInstaller.isLikelyApkInstallerActivity(
                "com.rosan.installer.x.revived",
                "com.rosan.installer.ui.activity.InstallerActivity",
            ),
        )
        assertFalse(
            AppInstaller.isLikelyApkInstallerActivity(
                "com.folderv.file",
                "com.folderv.hexviewer.HexViewerActivity",
            ),
        )
        assertFalse(
            AppInstaller.isLikelyApkInstallerActivity(
                "com.ghostsq.commander",
                "com.ghostsq.commander.TextViewer",
            ),
        )
        assertFalse(
            AppInstaller.isLikelyApkInstallerActivity(
                "com.termux",
                "com.termux.app.api.file.FileViewReceiverActivity",
            ),
        )
    }

    @Test
    fun hidesUnavailableShizukuAndSuiUnlessCurrentlySelected() {
        val none = InstallerDialog.visibleBuiltInModes(
            binderAvailable = false,
            usesSui = false,
            currentMode = InstallerPreference.Mode.DEFAULT,
        ).map { it.mode }
        assertEquals(
            listOf(
                InstallerPreference.Mode.DEFAULT,
                InstallerPreference.Mode.ROOT,
                InstallerPreference.Mode.CHOOSER,
            ),
            none,
        )

        val shizukuOnly = InstallerDialog.visibleBuiltInModes(
            binderAvailable = true,
            usesSui = false,
            currentMode = InstallerPreference.Mode.DEFAULT,
        )
        assertEquals(
            listOf(
                InstallerPreference.Mode.DEFAULT,
                InstallerPreference.Mode.SHIZUKU,
                InstallerPreference.Mode.ROOT,
                InstallerPreference.Mode.CHOOSER,
            ),
            shizukuOnly.map { it.mode },
        )
        assertTrue(shizukuOnly.none { it.unavailable })

        val suiOnly = InstallerDialog.visibleBuiltInModes(
            binderAvailable = true,
            usesSui = true,
            currentMode = InstallerPreference.Mode.DEFAULT,
        )
        assertEquals(
            listOf(
                InstallerPreference.Mode.DEFAULT,
                InstallerPreference.Mode.ROOT,
                InstallerPreference.Mode.SUI,
                InstallerPreference.Mode.CHOOSER,
            ),
            suiOnly.map { it.mode },
        )
        assertTrue(suiOnly.none { it.unavailable })

        val selectedSuiUnavailable = InstallerDialog.visibleBuiltInModes(
            binderAvailable = false,
            usesSui = false,
            currentMode = InstallerPreference.Mode.SUI,
        )
        assertTrue(
            selectedSuiUnavailable.any {
                it.mode == InstallerPreference.Mode.SUI && it.unavailable
            },
        )
    }

    @Test
    fun parsesRootIdCommandOutputCorrectly() {
        assertTrue(AppInstaller.parseRootIdOutput("uid=0(root) gid=0(root) groups=0(root)"))
        assertTrue(AppInstaller.parseRootIdOutput("0\n"))
        assertFalse(AppInstaller.parseRootIdOutput("uid=2000(shell) gid=2000(shell)"))
        assertFalse(AppInstaller.parseRootIdOutput("uid=10250(u0_a250)"))
        assertFalse(AppInstaller.parseRootIdOutput(""))
    }

    @Test
    fun dialogAndRuntimeRequireTheSameBroker() {
        for (binder in listOf(true, false)) for (sui in listOf(true, false)) {
            for (mode in listOf(InstallerPreference.Mode.SHIZUKU, InstallerPreference.Mode.SUI)) {
                val choice = InstallerDialog.visibleBuiltInModes(binder, sui, mode).single { it.mode == mode }
                assertEquals(!choice.unavailable, AppInstaller.available(mode, binder, sui))
            }
        }
        assertFalse(AppInstaller.available(InstallerPreference.Mode.SHIZUKU, true, true))
        assertFalse(AppInstaller.available(InstallerPreference.Mode.SUI, true, false))
    }

    @Test
    fun labelsIncludingMissingComponentsAreCachedUntilInvalidation() {
        InstallerPreference.invalidateLabel()
        var queries = 0
        repeat(5) { InstallerPreference.externalLabel("missing") { queries++; null } }
        assertEquals(1, queries)
        assertEquals("Label", InstallerPreference.externalLabel("other") { queries++; "Label" })
        assertEquals("Label", InstallerPreference.externalLabel("other") { queries++; "New" })
        assertEquals(2, queries)
        InstallerPreference.invalidateLabel()
        assertEquals("New", InstallerPreference.externalLabel("other") { queries++; "New" })
        assertEquals(3, queries)
        InstallerPreference.invalidateLabel()
    }
}
