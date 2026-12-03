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

    @JvmStatic
    @Throws(Exception::class)
    fun load(context: Context): MutableList<AppEntry?>? {
        val bundled = context.getAssets().open("catalog.json").use { input ->
            Catalog.read(String(input.readAllBytes(), StandardCharsets.UTF_8))!!
        }
        val cache = File(context.getFilesDir(), "catalog.json")
        if (!cache.isFile()) return bundled
        return try {
            val migrations = bundled.filterNotNull().filter { it.migration != null }.associateBy { it.repo }
            val cached = Catalog.read(Io.read(cache))!!.filterNotNull()
            val merged = cached.map { app ->
                if (app.migration == null) migrations[app.repo] ?: app else app
            } + migrations.values.filter { migration -> cached.none { it.repo == migration.repo } }
            List.copyOf<AppEntry?>(merged)
        } catch (ignored: Exception) {
            bundled
        }
    }

    @JvmStatic
    @Throws(Exception::class)
    fun refresh(c: Context): MutableList<AppEntry?>? {
        val response =
            Network.text(
                "https://raw.githubusercontent.com/Android-Mods-Tools/AndroidModsManager/main/catalog/apps.json",
                null,
                512000,
            )
        val result = Catalog.read(response!!.text)
        Io.write(File(c.getFilesDir(), "catalog.json"), response!!.text!!)
        return result
    }
}
