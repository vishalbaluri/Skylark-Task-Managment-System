package com.skylark.tasks.feature.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class SavedCredential(
    val email: String,
    val displayName: String,
    val password: String,
)

@Singleton
class SavedCredentialsStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<SavedCredential> {
        val raw = prefs.getString(KEY_ACCOUNTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val email = obj.optString("email")
                    val displayName = obj.optString("displayName", email)
                    val enc = obj.optString("passwordEnc")
                    val password = decrypt(enc) ?: continue
                    if (email.isNotBlank()) {
                        add(SavedCredential(email = email, displayName = displayName, password = password))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isAlreadySaved(email: String, password: String): Boolean {
        val normalized = email.trim().lowercase()
        return loadAll().any { it.email.equals(normalized, ignoreCase = true) && it.password == password }
    }

    fun save(email: String, displayName: String, password: String) {
        val normalized = email.trim().lowercase()
        val existing = loadAll().filterNot { it.email.equals(normalized, ignoreCase = true) }
        val updated = listOf(SavedCredential(normalized, displayName.trim().ifBlank { normalized }, password)) + existing
        persist(updated)
    }

    fun remove(email: String) {
        val normalized = email.trim().lowercase()
        val updated = loadAll().filterNot { it.email.equals(normalized, ignoreCase = true) }
        persist(updated)
    }

    private fun persist(list: List<SavedCredential>) {
        val array = JSONArray()
        list.forEach { cred ->
            val encrypted = encrypt(cred.password) ?: return@forEach
            array.put(
                JSONObject().apply {
                    put("email", cred.email)
                    put("displayName", cred.displayName)
                    put("passwordEnc", encrypted)
                },
            )
        }
        prefs.edit().putString(KEY_ACCOUNTS, array.toString()).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        if (encoded.isBlank()) return null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLen = combined[0].toInt()
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val cipherText = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val PREFS_NAME = "skylark_saved_credentials"
        private const val KEY_ACCOUNTS = "saved_accounts_v1"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "skylark_creds_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
