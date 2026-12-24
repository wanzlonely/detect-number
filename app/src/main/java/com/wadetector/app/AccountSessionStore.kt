package com.wadetector.app

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties

data class StoredAuthSession(
    val token: String,
    val account: JSONObject
)

/**
 * Stores the server session encrypted with an AES key held by Android Keystore.
 * The bearer token is never written to WebView storage or JavaScript.
 */
object AccountSessionStore {
    private const val PREFS_NAME = "metadetect_auth_secure"
    private const val VALUE_KEY = "encrypted_session"
    private const val KEY_ALIAS = "MetaDetect.Session.AES.GCM.v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AAD = "com.wadetector.app.auth.session.v1"

    @Synchronized
    fun save(context: Context, token: String, account: JSONObject) {
        require(token.length in 40..100)
        val clearText = JSONObject()
            .put("token", token)
            .put("account", account)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(clearText)
        val combined = cipher.iv + encrypted
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)

        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(VALUE_KEY, encoded)
            .commit()
        check(saved) { "Could not persist encrypted account session" }
    }

    @Synchronized
    fun load(context: Context): StoredAuthSession? {
        val encoded = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(VALUE_KEY, null) ?: return null

        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            require(combined.size > 12)
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
            val clearText = cipher.doFinal(ciphertext)
            val saved = JSONObject(String(clearText, Charsets.UTF_8))
            val token = saved.optString("token")
            val account = saved.optJSONObject("account") ?: return null
            if (token.length !in 40..100) return null
            StoredAuthSession(token, account)
        } catch (_: Exception) {
            clear(context)
            null
        }
    }

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(VALUE_KEY)
            .commit()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
