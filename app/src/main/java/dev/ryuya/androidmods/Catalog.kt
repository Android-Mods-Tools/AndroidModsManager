package dev.ryuya.androidmods

import android.content.Context
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.ArrayList
import java.util.HashSet
import java.util.List
import kotlin.jvm.JvmStatic
import org.json.JSONException
import org.json.JSONObject

object Catalog {
    @JvmStatic
    @Throws(JSONException::class)
    fun read(raw: String?): MutableList<AppEntry?>? {
        val root = JSONObject(raw)
        if (root.getInt("schema") != 1) throw JSONException("Unknown catalog schema")
        val items = root.getJSONArray("apps")
        if (items.length() < 1 || items.length() > 100) throw JSONException("Invalid catalog size")
        val result = ArrayList<AppEntry?>()
        val repos = HashSet<String?>()
        val packages = HashSet<String?>()
        for (i in 0 until items.length()) {
            val app = AppEntry.parse(items.getJSONObject(i))
            if (!repos.add(app!!.repo) || !packages.add(app!!.packageName))
                throw JSONException("Duplicate catalog identity")
            result.add(app)
        }
        return List.copyOf<AppEntry?>(result)
    }

    private fun bundled(context: Context): MutableList<AppEntry?> =
        context.assets.open("catalog.json").use { input ->
            Catalog.read(String(input.readAllBytes(), StandardCharsets.UTF_8))!!
        }

    private fun mergeMigrations(
        latest: MutableList<AppEntry?>?,
        bundled: MutableList<AppEntry?>,
    ): MutableList<AppEntry?> {
        val rules = bundled.filterNotNull().filter { it.migration != null }.associateBy { it.repo }
        val entries = latest!!.filterNotNull()
        val cachedListPredatesMigration = entries.none { it.migration != null }
        val merged = entries.map { app ->
            if (app.migration == null) rules[app.repo] ?: app else app
        } + if (cachedListPredatesMigration) rules.values.filter { rule -> entries.none { it.repo == rule.repo } }
            else emptyList()
        return List.copyOf<AppEntry?>(merged)
    }

    @JvmStatic
    @Throws(Exception::class)
    fun load(context: Context): MutableList<AppEntry?>? {
        val bundled = bundled(context)
        val cache = File(context.filesDir, "catalog.json")
        val prefs = context.getSharedPreferences("manager", Context.MODE_PRIVATE)
        if (!cache.isFile()) {
            prefs.edit().remove("catalog_etag").remove("last_check").apply()
            return bundled
        }
        return try {
            mergeMigrations(read(Io.read(cache)), bundled)
        } catch (ignored: Exception) {
            prefs.edit().remove("catalog_etag").remove("last_check").apply()
            bundled
        }
    }

    @JvmStatic
    @Throws(Exception::class)
    fun refresh(c: Context): MutableList<AppEntry?>? {
        val cache = File(c.filesDir, "catalog.json")
        val prefs = c.getSharedPreferences("manager", Context.MODE_PRIVATE)
        val bundled = bundled(c)
        return Io.refresh(
            cache, prefs.getString("catalog_etag", null),
            saveTag = { prefs.edit().putString("catalog_etag", it).apply() },
            fetch = { tag ->
                Network.text(
                    "https://raw.githubusercontent.com/Android-Mods-Tools/AndroidModsManager/main/catalog/apps.json",
                    tag, 512000,
                )!!
            },
            parse = { mergeMigrations(read(it), bundled) },
        )
    }
}
