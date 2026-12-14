package com.afterglow.app.media

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.util.LruCache
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.afterglow.app.data.MediaVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/** Decrypts and decodes vault images (JPEG, PNG, WebP, HEIC…) at screen size, with a small memory cache. */
object Images {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun clear() = cache.evictAll()

    suspend fun load(vault: MediaVault, vaultName: String, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$vaultName@$maxPx"
        cache.get(key)?.let { return@withContext it }
        val bytes = vault.read(vaultName) ?: return@withContext null
        val bmp = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                val w = info.size.width; val h = info.size.height
                val scale = maxPx.toFloat() / maxOf(w, h)
                if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull() ?: return@withContext null
        cache.put(key, bmp)
        bmp
    }

    suspend fun videoFrame(vault: MediaVault, vaultName: String, ext: String, maxPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$vaultName#frame@$maxPx"
        cache.get(key)?.let { return@withContext it }
        val f = vault.playable(vaultName, ext) ?: return@withContext null
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.absolutePath)
            val frame = r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, maxPx, maxPx) ?: return@withContext null
            cache.put(key, frame); frame
        } catch (e: Exception) { null } finally { runCatching { r.release() } }
    }
}

@Composable
fun rememberVaultImage(vault: MediaVault, vaultName: String?, maxPx: Int = 1440, videoExt: String? = null): ImageBitmap? {
    val state by produceState<ImageBitmap?>(null, vaultName, maxPx) {
        value = if (vaultName == null) null
        else if (videoExt != null) Images.videoFrame(vault, vaultName, videoExt, maxPx)?.asImageBitmap()
        else Images.load(vault, vaultName, maxPx)?.asImageBitmap()
    }
    return state
}

/** Plays a decrypted cache copy of a vault video. Tap toggles pause. */
@Composable
fun VaultVideo(
    vault: MediaVault,
    vaultName: String,
    ext: String,
    modifier: Modifier = Modifier,
    loop: Boolean = true,
    paused: Boolean = false,
    onDuration: (Int) -> Unit = {},
    onProgress: (Float) -> Unit = {},
    onEnd: () -> Unit = {},
) {
    val file by produceState<File?>(null, vaultName) { value = withContext(Dispatchers.IO) { vault.playable(vaultName, ext) } }
    var view by remember { mutableStateOf<VideoView?>(null) }
    val f = file
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (f != null) androidx.compose.runtime.key(f.absolutePath) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(f.absolutePath)
                        setOnPreparedListener { mp -> mp.isLooping = loop; onDuration(mp.duration); if (!paused) start() }
                        setOnCompletionListener { onEnd() }
                        setOnErrorListener { _, _, _ -> onEnd(); true }
                        view = this
                    }
                },
                onRelease = { it.stopPlayback() },
            )
        }
    }
    LaunchedEffect(paused, view) {
        val v = view ?: return@LaunchedEffect
        if (paused) v.pause() else if (!v.isPlaying) v.start()
    }
    LaunchedEffect(view) {
        while (true) {
            val v = view
            if (v != null && v.duration > 0) onProgress(v.currentPosition.toFloat() / v.duration)
            delay(100)
        }
    }
}

/** Voice note / audio player pill. */
@Composable
fun VaultAudio(vault: MediaVault, vaultName: String, ext: String, tint: Color, modifier: Modifier = Modifier) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableStateOf(0) }
    DisposableEffect(vaultName) {
        onDispose { player?.release(); player = null }
    }
    LaunchedEffect(playing) {
        while (playing) {
            player?.let { p -> if (p.duration > 0) progress = p.currentPosition.toFloat() / p.duration }
            delay(80)
        }
    }
    val start: suspend () -> Unit = {
        val p = player ?: withContext(Dispatchers.IO) {
            val f = vault.playable(vaultName, ext) ?: return@withContext null
            MediaPlayer().apply { setDataSource(f.absolutePath); prepare() }
        }
        if (p != null) {
            player = p
            durationMs = p.duration
            p.setOnCompletionListener { playing = false; progress = 0f }
            p.start(); playing = true
        }
    }
    var request by remember { mutableStateOf(0) }
    LaunchedEffect(request) { if (request > 0) start() }
    Row(
        modifier.clip(RoundedCornerShape(22.dp)).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(tint.copy(alpha = 0.18f))
                .clickable {
                    if (playing) { player?.pause(); playing = false } else request++
                },
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = tint) }
        LinearProgressIndicator(
            progress = { progress }, modifier = Modifier.width(120.dp), color = tint,
            trackColor = tint.copy(alpha = 0.25f), strokeCap = StrokeCap.Round,
        )
        Text(if (durationMs > 0) fmtDuration(durationMs) else "Voice", color = tint, fontSize = 12.sp)
    }
}

fun fmtDuration(ms: Int): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

fun extOf(path: String) = path.substringAfterLast('.', "mp4").lowercase()
