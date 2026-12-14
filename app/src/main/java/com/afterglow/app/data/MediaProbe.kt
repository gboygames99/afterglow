package com.afterglow.app.data

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.afterglow.core.MediaKind
import java.io.File

/** Reads the pixel size of a photo or video without decoding it, so layouts can reserve the right space. */
object MediaProbe {
    fun imageSize(bytes: ByteArray): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        return o.outWidth.coerceAtLeast(0) to o.outHeight.coerceAtLeast(0)
    }

    fun imageSize(file: File): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, o)
        return o.outWidth.coerceAtLeast(0) to o.outHeight.coerceAtLeast(0)
    }

    fun videoSize(file: File): Pair<Int, Int> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
            w to h
        } catch (e: Exception) { 0 to 0 } finally { runCatching { r.release() } }
    }

    fun size(kind: MediaKind, file: File): Pair<Int, Int> = runCatching {
        when (kind) {
            MediaKind.IMAGE -> imageSize(file)
            MediaKind.VIDEO -> videoSize(file)
            else -> 0 to 0
        }
    }.getOrDefault(0 to 0)
}
