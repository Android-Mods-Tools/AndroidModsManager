package dev.ryuya.androidmods

import android.content.Context

/** 一度の描画で、表示文言・件数・操作対象が同じ更新候補を参照するようにする。 */
internal data class AppStatus(
    val app: AppEntry,
    val installed: InstalledApp?,
    val previous: InstalledApp?,
    val release: Release?,
    val ready: ReadyStore.Ready?,
    val label: String,
    val hasUpdate: Boolean,
    val catalogGeneration: Long,
    val releaseGeneration: Long,
) {
    val pendingDownload get() = hasUpdate && ready == null
    val inUpdates get() = hasUpdate || ready != null || previous != null

    companion object {
        fun read(context: Context, state: ManagerState, app: AppEntry): AppStatus {
            val installed = InstalledApp.read(context, app)
            val previous = PackageMigration.previous(context, app)
            val release = state.release(app)
            val ready = ReadyStore.read(context, app, release)
            val update = if (installed == null) previous != null && release != null
                else ReleasePolicy.update(installed.code, installed.name, release)
            val label = when {
                ready != null -> R.string.ready
                state.downloading && state.downloadRepo == app.repo -> R.string.downloading
                installed == null -> if (previous != null) R.string.migration_needed else R.string.not_installed
                previous != null && !update -> R.string.migration_remove_previous
                release == null -> if (state.errors.containsKey(app.repo.orEmpty())) R.string.cached else R.string.no_release
                update -> R.string.update_available
                release.versionCode > 0 -> if (installed.code > release.versionCode) R.string.ahead else R.string.latest
                else -> {
                    val compared = VersionOrder.compare(installed.name, release.versionName)!!
                    when {
                        compared.isEmpty() -> R.string.unknown_version
                        compared.getAsInt() > 0 -> R.string.ahead
                        else -> R.string.latest
                    }
                }
            }
            return AppStatus(
                app, installed, previous, release, ready, context.getString(label), update,
                state.catalogGeneration, state.releaseGeneration(app),
            )
        }
    }
}
