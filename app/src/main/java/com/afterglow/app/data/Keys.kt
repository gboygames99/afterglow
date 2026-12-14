package com.afterglow.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Two random 256-bit keys (database, media files), each stored only wrapped with AES-256-GCM by a
 * non-exportable Android Keystore key (StrongBox when available). Uninstalling the app destroys the
 * Keystore key, which makes any leftover data unreadable.
 */
class Keys(context: Context) {
    private val dir = File(context.noBackupFilesDir, "keys").apply { mkdirs() }
    private val alias = "afterglow_wrap_v1"

    fun databaseKey(): ByteArray = key("db.wrapped")
    fun mediaKey(): ByteArray = key("media.wrapped")

    @Synchronized
    private fun key(name: String): ByteArray {
        val file = File(dir, name)
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(alias)) generate()
        val wrapKey = ks.getKey(alias, null) as SecretKey
        if (file.exists()) {
            val blob = file.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, wrapKey, GCMParameterSpec(128, blob.copyOfRange(0, 12)))
            return c.doFinal(blob, 12, blob.size - 12)
        }
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, wrapKey)
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(c.iv + c.doFinal(key))
        tmp.renameTo(file)
        return key
    }

    private fun generate() {
        fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .setIsStrongBoxBacked(strongBox)
            .build()
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        try { g.init(spec(true)); g.generateKey() } catch (e: Exception) { g.init(spec(false)); g.generateKey() }
    }
}
