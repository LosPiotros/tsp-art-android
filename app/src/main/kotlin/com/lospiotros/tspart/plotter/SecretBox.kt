package com.lospiotros.tspart.plotter

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the CNCjs secret with a key that stays in the Android Keystore, so the prefs file
 * holds only ciphertext. The key never leaves the phone; when it is gone (app data cleared,
 * a new phone) the secret simply has to be typed in again.
 */
internal object SecretBox {
  private const val STORE = "AndroidKeyStore"
  private const val ALIAS = "cncjs_secret"
  private const val GCM_BITS = 128

  private fun key(): SecretKey {
    val ks = KeyStore.getInstance(STORE).apply { load(null) }
    (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
      init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build())
    }.generateKey()
  }

  /** Base64 of IV + ciphertext; "" for an empty secret. */
  fun seal(plain: String): String {
    if (plain.isEmpty()) return ""
    val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
    return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
  }

  /** The secret, or "" when there is none or it cannot be read any more. */
  fun open(sealed: String): String = runCatching {
    if (sealed.isEmpty()) return ""
    val b = Base64.decode(sealed, Base64.NO_WRAP)
    val c = Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(GCM_BITS, b, 0, 12))
    String(c.doFinal(b, 12, b.size - 12), Charsets.UTF_8)
  }.getOrDefault("")
}
