package dev.ryuya.androidmods

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class GitHubCredentialStore(context: Context) {
    private val preferences = context.getSharedPreferences("github_credentials", Context.MODE_PRIVATE)

    fun configured(): Boolean = preferences.contains(VALUE)

    @Synchronized
    fun read(): String? {
        val stored = preferences.getString(VALUE, null) ?: return null
        val parts = stored.split(':', limit = 2)
        check(parts.size == 2)
        val key = keyStore().getKey(ALIAS, null) as? SecretKey ?: error("GitHub key unavailable")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, decode(parts[0])))
        return cipher.doFinal(decode(parts[1])).toString(Charsets.UTF_8)
    }

    @Synchronized
    fun save(token: String?) {
        if (token == null) {
            check(preferences.edit().remove(VALUE).commit())
            return
        }
        val key = (keyStore().getKey(ALIAS, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(KeyGenParameterSpec.Builder(
                    ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build())
            }.generateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
        val encrypted = encode(cipher.iv) + ':' + encode(cipher.doFinal(token.toByteArray(Charsets.UTF_8)))
        check(preferences.edit().putString(VALUE, encrypted).commit())
    }

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

    companion object {
        private const val VALUE = "encrypted_token"
        private const val ALIAS = "manager_github_credential_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun valid(token: String): Boolean = token.length in 1..2048 && token.all { it in '!'..'~' }
    }
}
