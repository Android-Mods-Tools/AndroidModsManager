package dev.ryuya.androidmods

import java.net.URI
import kotlin.jvm.JvmStatic

object ReleasePolicy {
    @JvmStatic
    fun downloadUrl(repo: String?, url: String?): Boolean {
        try {
            val u = URI.create(url)
            return "https" == u.getScheme() &&
                "github.com" == u.getHost() &&
                u.getUserInfo() == null &&
                u.getPort() == -1 &&
                u.getPath().startsWith("/Android-Mods-Tools/" + repo + "/releases/download/")
        } catch (bad: IllegalArgumentException) {
            return false
        }
    }

    /** ビルド番号が揃った候補同士を先に比較し、一覧の並び順による逆転を避ける。 */
    fun choose(releases: List<Release?>, includePreview: Boolean): Release? {
        val eligible = releases.filterNotNull().filter { includePreview || !it.preview }
        val byCode = eligible.filter { it.versionCode > 0 }
            .maxWithOrNull(compareBy<Release> { it.versionCode }.thenBy { it.published })
        return eligible.filter { it.versionCode <= 0 }.fold(byCode) { best, item ->
            if (best == null) item else {
                val order = VersionOrder.compare(item.versionName, best.versionName)!!
                val comparison = order.orElse(0)
                when {
                    comparison != 0 -> if (comparison > 0) item else best
                    order.isPresent && best.versionCode > 0 -> best
                    item.published.orEmpty() > best.published.orEmpty() -> item
                    else -> best
                }
            }
        }
    }

    /** 通常版と実験版の上位タグに加え、同じ数値部分の再ビルドと直近の公開分も調べる。 */
    internal fun metadataCandidates(releases: List<Release?>): Set<Release> {
        val all = releases.filterNotNull()
        val result = linkedSetOf<Release>()
        choose(all, true)?.let(result::add)
        for (preview in listOf(false, true)) {
            val channel = all.filter { it.preview == preview }
            choose(channel, true)?.let(result::add)
            result.addAll(channel.sortedByDescending { it.published }.take(2))
        }
        val versions = result.mapNotNull(::numericVersion).distinct()
        for (release in all) {
            val numeric = numericVersion(release) ?: continue
            if (versions.any { VersionOrder.compare(it, numeric)!!.orElse(1) == 0 })
                result.add(release)
        }
        return result
    }

    private val numericPrefix = Regex("""^[vV]?(\d+(?:\.\d+)*)""")

    private fun numericVersion(release: Release): String? =
        numericPrefix.find(release.tag.orEmpty())?.groupValues?.get(1)

    @JvmStatic
    fun update(installedCode: Long, installedName: String?, release: Release?): Boolean {
        if (release == null) return false
        if (release.versionCode > 0) return release.versionCode > installedCode
        return VersionOrder.compare(release.versionName, installedName)!!.orElse(0) > 0
    }
}
