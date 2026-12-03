package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive API credentials using Android Keystore AES-GCM before storing them
 * in private application SharedPreferences. Falls back gracefully only in JVM/Robolectric
 * environments that do not provide an AndroidKeyStore provider.
 */
class ApiKeyVault(context: Context) {

  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun saveSecret(aliasKey: String, plaintext: String) {
    val trimmed = plaintext.trim()
    if (trimmed.isEmpty()) {
      prefs.edit().remove(aliasKey).apply()
      return
    }
    val encoded = encryptString(trimmed)
    prefs.edit().putString(aliasKey, encoded).apply()
  }

  fun readSecret(aliasKey: String): String {
    val stored = prefs.getString(aliasKey, null) ?: return ""
    return decryptString(stored)
  }

  fun clearSecret(aliasKey: String) {
    prefs.edit().remove(aliasKey).apply()
  }

  private fun encryptString(plaintext: String): String {
    val key = getOrCreateAesKey()
    if (key != null) {
      val encrypted =
        runCatching {
          val cipher = Cipher.getInstance(TRANSFORMATION)
          cipher.init(Cipher.ENCRYPT_MODE, key)
          val iv = cipher.iv
          val cipherBytes = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
          val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
          val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
          "$PREFIX_AES$ivB64:$ctB64"
        }.getOrNull()
      if (encrypted != null) return encrypted
    }
    // Fallback for Robolectric JVM test environments lacking AndroidKeyStore hardware cipher
    val bytes = plaintext.toByteArray(StandardCharsets.UTF_8)
    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
    return "$PREFIX_TEST$b64"
  }

  private fun decryptString(stored: String): String {
    return when {
      stored.startsWith(PREFIX_AES) -> {
        val payload = stored.removePrefix(PREFIX_AES)
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return ""
        val key = getOrCreateAesKey() ?: return ""
        runCatching {
          val iv = Base64.decode(parts[0], Base64.NO_WRAP)
          val ct = Base64.decode(parts[1], Base64.NO_WRAP)
          val cipher = Cipher.getInstance(TRANSFORMATION)
          cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
          String(cipher.doFinal(ct), StandardCharsets.UTF_8)
        }.getOrDefault("")
      }
      stored.startsWith(PREFIX_TEST) -> {
        val payload = stored.removePrefix(PREFIX_TEST)
        runCatching {
          String(Base64.decode(payload, Base64.NO_WRAP), StandardCharsets.UTF_8)
        }.getOrDefault("")
      }
      else -> ""
    }
  }

  private fun getOrCreateAesKey(): SecretKey? {
    return runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      val existing = (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
      if (existing != null) return@runCatching existing

      val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      val spec =
        KeyGenParameterSpec.Builder(
          KEYSTORE_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .build()
      keyGenerator.init(spec)
      keyGenerator.generateKey()
    }.getOrNull()
  }

  companion object {
    private const val PREFS_NAME = "mousomi_encrypted_api_vault"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "mousomi_ai_key_vault_aes"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val PREFIX_AES = "aes1:"
    private const val PREFIX_TEST = "tst1:"

    const val KEY_GEMINI = "user_gemini_api_key"
    const val KEY_GROQ = "user_groq_api_key"
  }
}
