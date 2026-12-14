package com.afterglow.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.afterglow.core.ExportParser
import com.afterglow.core.ExportSource
import com.afterglow.core.Me
import com.afterglow.core.ParsedExport
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Reads an export zip (picked with the system file picker) into the encrypted database and media vault. */
class Importer(private val context: Context, private val store: Store) {

    class ImportError(message: String) : Exception(message)

    private class ZipSource(private val zip: ZipFile) : ExportSource {
        override val rawPaths: List<String> = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()
        override fun read(rawPath: String): ByteArray? {
            val e = zip.getEntry(rawPath) ?: return null
            if (e.size > MAX_PAGE_BYTES) throw IOException("${rawPath.substringAfterLast('/')} is unusually large")
            zip.getInputStream(e).use { input ->
                val out = java.io.ByteArrayOutputStream(if (e.size > 0) e.size.toInt() else 64 * 1024)
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_PAGE_BYTES) throw IOException("${rawPath.substringAfterLast('/')} is unusually large")
                    out.write(buf, 0, n)
                }
                return out.toByteArray()
            }
        }
    }

    /** Runs on a background thread. [progress] gets a short status line and 0..1. */
    fun run(uri: Uri, progress: (String, Float) -> Unit): ParsedExport {
        val work = File(context.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        val copy = File(work, "export.zip")
        try {
            progress("Copying your export", 0.02f)
            val name = displayName(uri)
            val input = context.contentResolver.openInputStream(uri) ?: throw ImportError("Couldn't open that file.")
            input.use { inp ->
                copy.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    var total = 0L
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ZIP_BYTES) throw ImportError("That file is larger than 4 GB.")
                        out.write(buf, 0, n)
                    }
                }
            }
            val zip = try { ZipFile(copy) } catch (e: Exception) {
                throw ImportError("That isn't a zip file. Pick the .zip you downloaded from Instagram.")
            }
            zip.use { z ->
                progress("Reading pages", 0.1f)
                val parser = ExportParser(ZipSource(z)) { section -> progress("Reading $section", 0.1f) }
                val parsed = parser.parse()
                val nothing = parsed.threads.isEmpty() && parsed.savedPosts.isEmpty() && parsed.music.isEmpty() &&
                    parsed.stories.isEmpty() && parsed.history.isEmpty() && parsed.peopleLists.isEmpty()
                if (nothing) {
                    throw ImportError(parsed.warnings.firstOrNull { it.contains("JSON") }
                        ?: "No Instagram data was found in that zip. Use the export from \"Download your information\" in HTML format.")
                }
                val me = Me.detect(parsed)

                progress("Saving", 0.35f)
                store.db.clearAll()
                store.vault.wipe()
                store.db.setMeta("import_state", "running")
                store.db.save(parsed, me)

                val media = parsed.allMedia().toList()
                media.forEachIndexed { i, path ->
                    val raw = parser.index.raw(path) ?: return@forEachIndexed
                    val entry = z.getEntry(raw) ?: return@forEachIndexed
                    if (entry.size > MAX_MEDIA_BYTES) return@forEachIndexed
                    // Copy out once to read the pixel size, then encrypt; the plain temp copy is deleted at once.
                    val kind = com.afterglow.core.PathIndex.kindOf(path)
                    val tmp = File(work, "m.tmp")
                    z.getInputStream(entry).use { inp -> tmp.outputStream().use { inp.copyTo(it, 64 * 1024) } }
                    val (w, h) = MediaProbe.size(kind, tmp)
                    val vaultName = tmp.inputStream().use { store.vault.put(it) }
                    tmp.delete()
                    store.db.putMedia(path, vaultName, kind, w, h)
                    progress("Encrypting media ${i + 1} of ${media.size}", 0.4f + 0.58f * (i + 1) / media.size.coerceAtLeast(1))
                }
                store.db.setMeta("source_name", name)
                store.db.setMeta("imported_at", System.currentTimeMillis().toString())
                store.db.setMeta("import_state", "done")
                progress("Done", 1f)
                return parsed
            }
        } catch (e: ImportError) {
            throw e
        } catch (e: OutOfMemoryError) {
            throw ImportError("The phone ran out of memory while reading the export.")
        } catch (e: Exception) {
            throw ImportError("Import stopped: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            work.deleteRecursively()
        }
    }

    private fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "export.zip"

    companion object {
        const val MAX_PAGE_BYTES = 200L * 1024 * 1024
        const val MAX_MEDIA_BYTES = 1024L * 1024 * 1024
        const val MAX_ZIP_BYTES = 4L * 1024 * 1024 * 1024
    }
}
