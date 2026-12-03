package dev.ryuya.androidmods

import android.content.Context
import org.json.JSONException
import org.json.JSONObject

data class PackageMigration(val previousPackage: String, val firstVersion: String) {
    fun includes(release: Release?): Boolean {
        val version = release?.versionName ?: return false
        return VersionOrder.compare(version, firstVersion)?.orElse(-1)?.let { it >= 0 } == true
    }

    companion object {
        fun parse(value: JSONObject?, current: String): PackageMigration? {
            if (value == null) return null
            val previous = value.getString("packageName")
            val first = value.getString("firstVersion")
            if (!current.startsWith("net.ryuya_dev.") ||
                previous != "dev.ryuya." + current.removePrefix("net.ryuya_dev.") ||
                !first.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+"))) {
                throw JSONException("Invalid package migration")
            }
            return PackageMigration(previous, first)
        }

        fun previous(context: Context, app: AppEntry): InstalledApp? =
            app.migration?.previousPackage?.let { InstalledApp.read(context, it) }
    }
}
