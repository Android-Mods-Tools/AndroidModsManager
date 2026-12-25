package dev.ryuya.androidmods

import java.io.File
import java.io.IOException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IoTest {
    @get:Rule val temporary = TemporaryFolder()
    private val unchanged = Network.Response("", "old", true)
    private val fresh = Network.Response("""{"schema":1}""", "new", false)

    @Test
    fun corruptCacheAfter304DropsEtagAndRetriesUnconditionallyOnce() {
        val cache = temporary.newFile("catalog.json")
        cache.writeText("{")
        val tags = mutableListOf<String?>()
        val saved = mutableListOf<String?>()
        val result = Io.refresh(cache, "old", { saved.add(it) }, { tag ->
            tags.add(tag)
            if (tag == null) fresh else unchanged
        }) { JSONObject(it).getInt("schema") }
        assertEquals(1, result)
        assertEquals(listOf("old", null), tags)
        assertEquals(listOf(null, "new"), saved)
        assertEquals(fresh.text, Io.read(cache))
        assertEquals(listOf(cache), temporary.root.listFiles()!!.toList())
    }

    @Test
    fun invalidReplacementNeverOverwritesLastGoodBody() {
        val cache = temporary.newFile("release.json")
        Io.write(cache, requireNotNull(fresh.text))
        var etag: String? = "old"
        assertThrows(Exception::class.java) {
            Io.refresh(cache, etag, { etag = it }, { Network.Response("{", "bad", false) }) {
                JSONObject(it).getInt("schema")
            }
        }
        assertNull(etag)
        assertEquals(fresh.text, Io.read(cache))
    }

    @Test
    fun second304FailsWithoutLoopAndFailedMoveLeavesNoTemporaryFile() {
        val cache = temporary.newFile()
        var requests = 0
        assertThrows(IOException::class.java) {
            Io.refresh(cache, "old", {}, { requests++; unchanged }) { JSONObject(it) }
        }
        assertEquals(2, requests)
        val blocked = temporary.newFolder("destination")
        File(blocked, "child").writeText("keep")
        assertThrows(IOException::class.java) { Io.write(blocked, "new") }
        assertEquals(setOf(cache, blocked), temporary.root.listFiles()!!.toSet())
        assertEquals("keep", File(blocked, "child").readText())
    }

    @Test
    fun invalidCatalogIdentityStillFailsAfterUnconditionalRetry() {
        val cache = temporary.newFile("catalog.json")
        val entry = """{"repo":"Example","packageName":"dev.example.app","title":"Example",
            "certificates":["${"a".repeat(64)}"]}"""
        val duplicate = """{"schema":1,"apps":[$entry,$entry]}"""
        cache.writeText(duplicate)
        var etag: String? = "old"
        val tags = mutableListOf<String?>()
        assertThrows(org.json.JSONException::class.java) {
            Io.refresh(cache, etag, { etag = it }, { tag ->
                tags.add(tag)
                if (tag == null) Network.Response(duplicate, "new", false) else unchanged
            }, Catalog::read)
        }
        assertEquals(listOf("old", null), tags)
        assertNull(etag)
    }
}
