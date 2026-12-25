package dev.ryuya.androidmods

import android.content.Context
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONObject

object ReadyStore {
    data class Ready(val file: File, val code: Long, val version: String, val digest: String)

    internal class StorageFailure(cause: Exception) : IOException(cause)

    private val sha256 = Regex("[a-fA-F0-9]{64}")

    internal fun writeFolder(files: File): File {
        val folder = File(files, "updates")
        if (!folder.isDirectory && !folder.mkdirs() && !folder.isDirectory)
            throw IOException("Cannot create update folder")
        return folder
    }

    private fun storageName(app: AppEntry): String =
        requireNotNull(if (app.migration != null) app.packageName else app.repo)

    internal fun existingFile(files: File, app: AppEntry): File? =
        File(File(files, "updates"), storageName(app) + ".apk").takeIf { it.isFile }

    /** ハッシュが一覧にない場合も、差し替えられた APK やチェックサムを識別する。 */
    private fun source(release: Release): String {
        val apk = requireNotNull(release.apk)
        val digest = apk.digest.orEmpty().removePrefix("sha256:").lowercase()
        val sums = release.checksums.takeUnless { sha256.matches(digest) }
        return listOf(
            apk.url, apk.size, apk.revision, digest,
            sums?.url, sums?.revision, sums?.digest, sums?.size,
        ).joinToString("\n")
    }

    internal fun sameCandidate(original: Release, current: Release?): Boolean =
        current != null && original.tag == current.tag && original.preview == current.preview &&
            original.versionCode == current.versionCode && source(original) == source(current)

    internal fun encode(release: Release, verified: ApkVerifier.Verified): String =
        JSONObject()
            .put("code", verified.code)
            .put("version", verified.version.orEmpty())
            .put("sha256", requireNotNull(verified.sha256))
            .put("tag", requireNotNull(release.tag))
            .put("versionCode", release.versionCode)
            .put("prerelease", release.preview)
            .put("source", source(release))
            .toString()

    internal fun decode(raw: String, file: File, candidate: Release): Ready? {
        return try {
            val data = JSONObject(raw)
            val code = data.getLong("code")
            val digest = data.getString("sha256")
            val expected = candidate.apk?.digest.orEmpty().removePrefix("sha256:")
            if (data.getString("tag") != candidate.tag ||
                data.getLong("versionCode") != candidate.versionCode ||
                data.getBoolean("prerelease") != candidate.preview ||
                data.getString("source") != source(candidate) ||
                !sha256.matches(digest) ||
                (sha256.matches(expected) && !expected.equals(digest, ignoreCase = true)) ||
                (candidate.versionCode > 0 && candidate.versionCode != code)
            ) return null
            Ready(file, code, data.optString("version", ""), digest)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun read(
        context: Context,
        app: AppEntry,
        candidate: Release? = ManagerState.get(context)!!.release(app),
    ): Ready? {
        if (candidate == null) return null
        return try {
            val prefs = ManagerState.get(context)!!.preferences
            val raw = prefs.getString("ready_" + storageName(app), null) ?: return null
            val file = existingFile(context.filesDir, app) ?: return null
            val ready = decode(raw, file, candidate) ?: return null
            val installed = InstalledApp.read(context, app)
            if (installed != null && installed.code >= ready.code) {
                clear(context, app, ready)
                return null
            }
            ready
        } catch (_: Exception) {
            null
        }
    }

    internal fun requireCurrent(context: Context, app: AppEntry, ready: Ready) {
        if (ManagerState.get(context)!!.find(app.repo) != app || read(context, app) != ready)
            throw IOException("Release changed")
    }

    @Synchronized
    internal fun save(
        context: Context, app: AppEntry, release: Release,
        verified: ApkVerifier.Verified, partial: File,
    ) {
        val name = storageName(app)
        val target = File(writeFolder(context.filesDir), "$name.apk")
        val data = encode(release, verified)
        val manager = ManagerState.get(context)!!
        if (manager.installs.target?.ready?.file == target) throw IOException("APK in use")
        val prefs = manager.preferences
        Files.move(partial.toPath(), target.toPath(),
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        prefs.edit().putString("ready_$name", data).apply()
    }

    /** 古い検証結果や外部インストーラーの戻り値で、新しいファイルを削除しない。 */
    @Synchronized
    fun clear(context: Context, app: AppEntry, ready: Ready) {
        val prefs = ManagerState.get(context)!!.preferences
        val key = "ready_" + storageName(app)
        val raw = prefs.getString(key, null) ?: return
        if (runCatching { JSONObject(raw).getString("sha256") }.getOrNull() != ready.digest) return
        prefs.edit().remove(key).apply()
        runCatching { ready.file.delete() }
    }

    internal fun obsoleteNames(apps: List<AppEntry>): Set<String> {
        val current = apps.mapTo(mutableSetOf(), ::storageName)
        return apps.flatMap { app ->
            app.migration?.let { listOfNotNull(app.repo, it.previousPackage) }.orEmpty()
        }.toSet() - current
    }

    @Synchronized
    internal fun cleanup(manager: ManagerState) {
        if (manager.downloading || manager.installs.busy) return
        val names = obsoleteNames(manager.apps.orEmpty().filterNotNull())
        val folder = File(manager.context.filesDir, "updates")
        for (name in names) {
            val file = File(folder, "$name.apk")
            if (!file.exists() || (file.isFile && file.delete())) {
                manager.preferences.edit().remove("ready_$name").apply()
            }
        }
    }
}
