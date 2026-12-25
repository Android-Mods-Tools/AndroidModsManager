package dev.ryuya.androidmods

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Process
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import rikka.shizuku.Shizuku
import rikka.sui.Sui

/**
 * 選択されたバックエンド（標準・Shizuku・Sui・root・サードパーティ）による APK インストールを実行する。
 */
internal object AppInstaller {
    const val MIME_APK = "application/vnd.android.package-archive"
    private const val MAX_OUTPUT = 16_384
    private const val INSTALL_TIMEOUT_SECONDS = 90L
    private const val ROOT_CHECK_TIMEOUT_SECONDS = 15L

    data class ExternalInstaller(
        val packageName: String,
        val className: String,
        val label: String,
        val action: String,
    ) {
        fun component(): String = "$packageName/$className"
    }

    /** Sui が未検出の間のみ `Sui.init` を試行する（すでに検出済みの状態は上書きしない）。 */
    fun ensureSuiInitialized(context: Context) {
        if (!usesSui()) {
            runCatching { Sui.init(context.applicationContext.packageName) }
        }
    }

    fun shizukuAvailable(): Boolean =
        runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)

    fun usesSui(): Boolean = runCatching { Sui.isSui() }.getOrDefault(false)

    fun available(mode: InstallerPreference.Mode): Boolean =
        when (mode) {
            InstallerPreference.Mode.SHIZUKU, InstallerPreference.Mode.SUI ->
                available(mode, shizukuAvailable(), usesSui())
            else -> true
        }

    fun available(mode: InstallerPreference.Mode, binderAvailable: Boolean, sui: Boolean): Boolean = when (mode) {
        InstallerPreference.Mode.SHIZUKU -> binderAvailable && !sui
        InstallerPreference.Mode.SUI -> binderAvailable && sui
        else -> true
    }

    fun unavailableMessage(mode: InstallerPreference.Mode): Int =
        if (mode == InstallerPreference.Mode.SUI) R.string.installer_sui_unavailable
        else R.string.installer_shizuku_unavailable

    /** Shizuku / Sui のバインダが利用可能で権限が付与されているかを返す。 */
    fun hasShizukuPermission(): Boolean =
        shizukuAvailable() &&
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }
                .getOrDefault(false)

    /** `su -c id` を実行して現在のアプリに root 権限が付与されているかを確認する。 */
    fun checkRootAccess(): Boolean {
        val process = runCatching { ProcessBuilder("su", "-c", "id").start() }.getOrNull() ?: return false
        val io = Executors.newFixedThreadPool(3) { runnable ->
            Thread(runnable, "RootAccessCheck").apply { isDaemon = true }
        }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(ROOT_CHECK_TIMEOUT_SECONDS)
        fun remaining() = (deadline - System.nanoTime()).coerceAtLeast(0L)
        return try {
            val stdout = io.submit<ByteArray> { process.inputStream.use { it.readNBytes(2048) } }
            val stderr = io.submit<ByteArray> { process.errorStream.use { it.readNBytes(2048) } }
            val exit = io.submit<Int> { process.waitFor() }
            val code = exit.get(remaining(), TimeUnit.NANOSECONDS)
            val output = stdout.get(remaining(), TimeUnit.NANOSECONDS).toString(Charsets.UTF_8)
            runCatching { stderr.get(remaining(), TimeUnit.NANOSECONDS) }
            code == 0 && parseRootIdOutput(output)
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { process.destroyForcibly() }
            io.shutdownNow()
        }
    }

    /** `id` コマンド出力に `uid=0` が含まれるか判定する。 */
    internal fun parseRootIdOutput(output: String): Boolean =
        output.contains("uid=0(") || output.trim() == "0" || Regex("""\buid=0\b""").containsMatchIn(output)

    /** 端末に導入済みのサードパーティ APK インストーラーを列挙する。 */
    fun queryExternalInstallers(context: Context): List<ExternalInstaller> {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val dummyUri = Uri.parse("content://${BuildConfig.APPLICATION_ID}.files/probe.apk")

        val installIntent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(dummyUri, MIME_APK)
        val viewIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(dummyUri, MIME_APK)

        val rawCandidates = LinkedHashMap<String, Pair<ResolveInfo, String>>()
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())

        for (info in runCatching { pm.queryIntentActivities(installIntent, flags) }.getOrDefault(emptyList())) {
            val ai = info.activityInfo ?: continue
            if (!ai.exported || ai.packageName == selfPackage) continue
            if (isSystemPackageInstaller(ai.packageName, ai.applicationInfo)) continue
            val key = "${ai.packageName}/${ai.name}"
            rawCandidates.putIfAbsent(key, info to InstallerPreference.ACTION_INSTALL)
        }

        val packagesWithInstallAction = rawCandidates.values.map { it.first.activityInfo.packageName }.toSet()
        for (info in runCatching { pm.queryIntentActivities(viewIntent, flags) }.getOrDefault(emptyList())) {
            val ai = info.activityInfo ?: continue
            if (!ai.exported || ai.packageName == selfPackage) continue
            if (ai.packageName in packagesWithInstallAction) continue
            if (isSystemPackageInstaller(ai.packageName, ai.applicationInfo)) continue
            if (!isLikelyApkInstallerActivity(ai.packageName, ai.name)) continue
            val key = "${ai.packageName}/${ai.name}"
            rawCandidates.putIfAbsent(key, info to InstallerPreference.ACTION_VIEW)
        }

        val countByPackage = rawCandidates.values.groupingBy { it.first.activityInfo.packageName }.eachCount()
        return rawCandidates.values.map { (info, action) ->
            val ai = info.activityInfo
            val appLabel = runCatching { pm.getApplicationLabel(ai.applicationInfo).toString().trim() }
                .getOrDefault(ai.packageName)
            val activityLabel = runCatching { info.loadLabel(pm).toString().trim() }.getOrDefault("")
            val display = if ((countByPackage[ai.packageName] ?: 0) > 1 &&
                activityLabel.isNotEmpty() &&
                !activityLabel.equals(appLabel, ignoreCase = true)
            ) {
                "$appLabel ($activityLabel)"
            } else {
                appLabel
            }
            ExternalInstaller(
                packageName = ai.packageName,
                className = ai.name,
                label = display,
                action = action,
            )
        }.sortedBy { it.label.lowercase() }
    }

    private fun externalActivity(context: Context, component: ComponentName): ActivityInfo? {
        val pm = context.packageManager
        return runCatching {
            val info = pm.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0L))
            val enabled = when (pm.getComponentEnabledSetting(component)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> info.enabled
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
            info.takeIf { enabled && it.exported && it.applicationInfo.enabled }
        }.getOrNull()
    }

    /** 保存済みコンポーネント名から現在のアプリ表示名を解決する。存在しない場合は null。 */
    fun resolveExternalLabel(context: Context, component: String): String? {
        if (component.isEmpty()) return null
        val cn = ComponentName.unflattenFromString(component) ?: return null
        val pm = context.packageManager
        val activity = externalActivity(context, cn) ?: return null
        val appLabel = runCatching { pm.getApplicationLabel(activity.applicationInfo).toString().trim() }
            .getOrDefault(cn.packageName)
        val actLabel = runCatching { activity.loadLabel(pm).toString().trim() }.getOrDefault("")
        val installedMatches = queryExternalInstallers(context).filter { it.packageName == cn.packageName }
        return if (installedMatches.size > 1 && actLabel.isNotEmpty() && !actLabel.equals(appLabel, ignoreCase = true)) {
            "$appLabel ($actLabel)"
        } else {
            appLabel
        }
    }

    /** サードパーティインストーラー起動用の Intent を生成する。対象不在時は null。 */
    fun buildExternalIntent(
        context: Context,
        uri: Uri,
        config: InstallerPreference.Config,
    ): Intent? {
        return when (config.mode) {
            InstallerPreference.Mode.CHOOSER -> {
                val base = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, MIME_APK)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                base.clipData = ClipData.newRawUri("", uri)
                Intent.createChooser(base, context.getString(R.string.installer_chooser_title))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            InstallerPreference.Mode.EXTERNAL -> {
                val cn = ComponentName.unflattenFromString(config.component) ?: return null
                val intentAction = if (config.action == InstallerPreference.ACTION_VIEW) {
                    Intent.ACTION_VIEW
                } else {
                    Intent.ACTION_INSTALL_PACKAGE
                }
                val intent = Intent(intentAction)
                    .setDataAndType(uri, MIME_APK)
                    .setComponent(cn)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                intent.clipData = ClipData.newRawUri("", uri)
                if (intentAction == Intent.ACTION_INSTALL_PACKAGE) {
                    intent.putExtra(Intent.EXTRA_RETURN_RESULT, true)
                }
                if (externalActivity(context, cn) == null) null else intent
            }
            else -> null
        }
    }

    /**
     * Shizuku / Sui / root を使って検証済み APK をサイレントインストールする。
     */
    fun installPrivileged(
        context: Context,
        app: AppEntry,
        ready: ReadyStore.Ready,
        mode: InstallerPreference.Mode,
    ) {
        require(mode.isPrivileged())
        ensureSuiInitialized(context)
        if (!available(mode)) throw IOException(context.getString(unavailableMessage(mode)))

        // 検証後にファイルが差し替わらないよう一時ファイルへ複製してから署名・ハッシュを再照合する。
        val apk = File.createTempFile("mgr-install-", ".apk", context.cacheDir)
        try {
            requireNotNull(ready.file).copyTo(apk, overwrite = true)
            ApkVerifier.verify(context, app, apk, requireNotNull(ready.digest), ready.code)
            val user = currentUserId().toString()
            val command = listOf("pm", "install", "--user", user, "-r", "-S", apk.length().toString())
            if (!available(mode)) throw IOException(context.getString(unavailableMessage(mode)))
            ReadyStore.requireCurrent(context, app, ready)
            runCommand(mode, command, apk)
            if (app.packageName != context.packageName) {
                val installed = InstalledApp.fresh(context, app)
                if (installed == null || installed.code < ready.code) {
                    throw IOException(context.getString(R.string.installer_verify_after_failed))
                }
            }
        } finally {
            apk.delete()
        }
    }

    internal fun isSystemPackageInstaller(packageName: String, appInfo: ApplicationInfo?): Boolean {
        val isSystem = appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return isSystem && packageName.contains("packageinstaller", ignoreCase = true)
    }

    /**
     * `ACTION_VIEW` のみ宣言する外部アプリから、汎用テキスト／Hex ビューア等を除き
     * APK インストーラー系アクティビティだけを抽出する。
     */
    internal fun isLikelyApkInstallerActivity(packageName: String, className: String): Boolean {
        val combined = "$packageName/$className".lowercase()
        if (combined.contains("hexviewer") ||
            combined.contains("textviewer") ||
            combined.contains("intentintercept") ||
            combined.contains("fileviewreceiver")
        ) {
            return false
        }
        return combined.contains("installer") ||
            combined.contains(".sai") ||
            combined.contains("apkactionview") ||
            combined.contains("installwithoptions")
    }

    // Android はアプリ UID の上位桁にプロファイル ID（userId）を格納する。
    private fun currentUserId(): Int = Process.myUid() / 100_000

    private fun start(mode: InstallerPreference.Mode, command: List<String>): java.lang.Process =
        when (mode) {
            InstallerPreference.Mode.ROOT -> ProcessBuilder("su", "-c", command.joinToString(" ")).start()
            InstallerPreference.Mode.SHIZUKU, InstallerPreference.Mode.SUI -> {
                val method = Shizuku::class.java.getDeclaredMethod(
                    "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
                )
                method.isAccessible = true
                method.invoke(null, command.toTypedArray(), null, null) as java.lang.Process
            }
            else -> throw IllegalArgumentException("Unsupported privileged mode: $mode")
        }

    private fun runCommand(mode: InstallerPreference.Mode, command: List<String>, apk: File) {
        val process = start(mode, command)
        val io = Executors.newFixedThreadPool(4) { runnable ->
            Thread(runnable, "AppInstaller").apply { isDaemon = true }
        }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(INSTALL_TIMEOUT_SECONDS)
        fun remaining() = (deadline - System.nanoTime()).coerceAtLeast(0L)
        try {
            val stdout = io.submit<ByteArray> { process.inputStream.use { it.readNBytes(MAX_OUTPUT) } }
            val stderr = io.submit<ByteArray> { process.errorStream.use { it.readNBytes(MAX_OUTPUT) } }
            val input = io.submit {
                process.outputStream.use { output -> apk.inputStream().use { it.copyTo(output) } }
            }
            // Shizuku の timed waitFor は終了前に exitValue をポーリングするため待機スレッドで受ける。
            val exit = io.submit<Int> { process.waitFor() }
            val code = exit.get(remaining(), TimeUnit.NANOSECONDS)
            val output = stdout.get(remaining(), TimeUnit.NANOSECONDS)
            val error = stderr.get(remaining(), TimeUnit.NANOSECONDS)
            if (code != 0) {
                val detail = (error.toString(Charsets.UTF_8) + "\n" + output.toString(Charsets.UTF_8)).trim()
                throw IOException(detail.take(320).ifBlank { "Command exited with code $code." })
            }
            input.get(remaining(), TimeUnit.NANOSECONDS)
        } finally {
            runCatching { process.destroyForcibly() }
            io.shutdownNow()
        }
    }
}
