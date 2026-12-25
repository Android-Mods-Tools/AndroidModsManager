package dev.ryuya.androidmods

/** 同梱した Apache ライセンスだけを展開し、前後の改行も含めて原文を保つ。 */
internal object LicenseText {
    private const val APACHE = "legal/APACHE-2.0.txt"
    private const val INCLUDE = "{{INCLUDE:$APACHE}}"

    fun read(path: String, load: (String) -> String): String {
        val text = load(path)
        return if (path == "legal/KOTLIN-2.5.0.txt") text.replace(INCLUDE, load(APACHE)) else text
    }
}
