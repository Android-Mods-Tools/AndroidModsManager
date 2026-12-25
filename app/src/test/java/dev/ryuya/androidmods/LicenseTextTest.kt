package dev.ryuya.androidmods

import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
import org.junit.Assert.*
import org.junit.Test

class LicenseTextTest {
    @Test
    fun expandedKotlinNoticesAreByteIdenticalToOriginal() {
        val root = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.isDirectory }
        val path = "legal/KOTLIN-2.5.0.txt"
        val token = "{{INCLUDE:legal/APACHE-2.0.txt}}"
        assertEquals(3, File(root, path).readText().split(token).size - 1)
        val expanded = LicenseText.read(path) { File(root, it).readText() }
        assertFalse(expanded.contains(token))
        val hash = MessageDigest.getInstance("SHA-256").digest(expanded.toByteArray())
        assertEquals(
            "a6927dcb7f5e8fc82bae9c40a30d5b273b11ab1ea1c57281d99c83ce1c4c7c89",
            HexFormat.of().formatHex(hash),
        )
        assertEquals(token, LicenseText.read("other.txt") { token })
    }
}
