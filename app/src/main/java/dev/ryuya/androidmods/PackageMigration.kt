package dev.ryuya.androidmods

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest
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

        fun trustedReplacement(context: Context, app: AppEntry): Boolean {
            val pkg = app.packageName ?: return false
            val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            return try {
                val signatures = context.packageManager.getPackageInfo(pkg, flags)
                    .signingInfo?.apkContentsSigners ?: return false
                if (signatures.size != 1) return false
                val digest = MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray())
                    .joinToString("") { "%02x".format(it) }
                app.certificates?.contains(digest) == true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }
}
