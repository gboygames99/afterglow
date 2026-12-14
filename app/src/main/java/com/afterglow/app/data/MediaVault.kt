package com.afterglow.app.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherOutputStream
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Photos, videos and voice notes copied out of the export, each encrypted with AES-256-GCM under the media key
 * and stored under a random name. Images are decrypted into memory only; videos and voice notes are decrypted
 * to a private cache file while they play, and that cache is wiped when the app goes to the background.
 */
class MediaVault(private val context: Context, private val keyBytes: ByteArray) {
    private val dir = File(context.noBackupFilesDir, "vault").apply { mkdirs() }
    private val playDir get() = File(context.cacheDir, "play").apply { mkdirs() }
    private val rnd = SecureRandom()

    private fun key() = SecretKeySpec(keyBytes, "AES")

    /** Encrypts [input] into a new vault file and returns its name. */
    fun put(input: InputStream): String {
        val name = ByteArray(16).also(rnd::nextBytes).joinToString("") { "%02x".format(it) }
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        val tmp = File(dir, "$name.tmp")
        tmp.outputStream().use { out ->
            out.write(iv)
            CipherOutputStream(out, c).use { co -> input.copyTo(co, 64 * 1024) }
        }
        if (!tmp.renameTo(File(dir, name))) throw IllegalStateException("vault write failed")
        return name
    }

    fun read(name: String): ByteArray? {
        val f = File(dir, name)
        if (!f.exists()) return null
        val blob = f.readBytes()
        if (blob.size < 28) return null
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, 12)) }
        return c.doFinal(blob, 12, blob.size - 12)
    }

    /** A plain copy in private cache for the media player. Deleted by [clearPlayCache]. */
    fun playable(name: String, ext: String): File? {
        val out = File(playDir, "$name.$ext")
        if (out.exists() && out.length() > 0) return out
        val bytes = read(name) ?: return null
        val tmp = File(playDir, "$name.tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(out)
        return out
    }

    fun clearPlayCache() { File(context.cacheDir, "play").deleteRecursively() }

    fun wipe() {
        dir.listFiles()?.forEach { it.delete() }
        clearPlayCache()
    }

    fun removeUnfinished() { dir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() } }
}
