package com.afterglow.app.media

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.widget.VideoView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.afterglow.app.data.MediaVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File

/** Coil model for a vault photo. Decrypted in memory only; never written to Coil's disk cache. */
data class VaultImage(val name: String)

/** Coil model for the first frame of a vault video. */
data class VaultFrame(val name: String, val ext: String)

class VaultFetcher(private val data: VaultImage, private val options: Options, private val vault: MediaVault) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bytes = withContext(Dispatchers.IO) { vault.read(data.name) } ?: error("missing vault file")
        return SourceFetchResult(ImageSource(Buffer().write(bytes), options.fileSystem), null, DataSource.DISK)
    }
    class Factory(private val vault: MediaVault) : Fetcher.Factory<VaultImage> {
        override fun create(data: VaultImage, options: Options, imageLoader: ImageLoader): Fetcher = VaultFetcher(data, options, vault)
    }
}

class FrameFetcher(private val data: VaultFrame, private val vault: MediaVault) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val f = vault.playable(data.name, data.ext) ?: error("missing vault file")
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(f.absolutePath)
            val frame: Bitmap = r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 1280) ?: error("no frame")
            ImageFetchResult(frame.asImage(), true, DataSource.DISK)
        } finally { runCatching { r.release() } }
    }
    class Factory(private val vault: MediaVault) : Fetcher.Factory<VaultFrame> {
        override fun create(data: VaultFrame, options: Options, imageLoader: ImageLoader): Fetcher = FrameFetcher(data, vault)
    }
}

class VaultImageKeyer : Keyer<VaultImage> { override fun key(data: VaultImage, options: Options) = "v:${data.name}" }
class VaultFrameKeyer : Keyer<VaultFrame> { override fun key(data: VaultFrame, options: Options) = "f:${data.name}" }

/** Plays a decrypted private-cache copy of a vault video; fades in once the first frame renders. */
@Composable
fun VaultVideo(
    vault: MediaVault,
    vaultName: String,
    ext: String,
    modifier: Modifier = Modifier,
    loop: Boolean = true,
    paused: Boolean = false,
    onProgress: (Float) -> Unit = {},
    onEnd: () -> Unit = {},
) {
    val file by produceState<File?>(null, vaultName) { value = withContext(Dispatchers.IO) { vault.playable(vaultName, ext) } }
    var view by remember { mutableStateOf<VideoView?>(null) }
    var ready by remember(vaultName) { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (ready) 1f else 0f, label = "video")
    val f = file
    Box(modifier, contentAlignment = Alignment.Center) {
        if (f != null) key(f.absolutePath) {
            AndroidView(
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha },
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(f.absolutePath)
                        setOnPreparedListener { mp ->
                            mp.isLooping = loop
                            mp.setOnInfoListener { _, what, _ ->
                                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) ready = true
                                false
                            }
                            if (!paused) start()
                        }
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
            delay(50)
        }
    }
}

/** Voice note player: play/pause, a waveform-style progress bar and the time. */
@Composable
fun VaultAudio(vault: MediaVault, vaultName: String, ext: String, tint: Color, modifier: Modifier = Modifier) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    DisposableEffect(vaultName) { onDispose { player?.release(); player = null } }
    LaunchedEffect(playing) {
        while (playing) {
            player?.let { p -> if (p.duration > 0) progress = p.currentPosition.toFloat() / p.duration }
            delay(40)
        }
    }
    // Decorative bars with stable heights per note (the real waveform isn't in the export).
    val bars = remember(vaultName) {
        val r = java.util.Random(vaultName.hashCode().toLong())
        List(28) { 0.3f + 0.7f * r.nextFloat() }
    }
    Row(modifier.padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(tint.copy(alpha = 0.2f)).clickable {
                if (playing) { player?.pause(); playing = false } else scope.launch {
                    val p = player ?: withContext(Dispatchers.IO) {
                        val f = vault.playable(vaultName, ext) ?: return@withContext null
                        runCatching { MediaPlayer().apply { setDataSource(f.absolutePath); prepare() } }.getOrNull()
                    }
                    if (p != null) {
                        player = p; durationMs = p.duration
                        p.setOnCompletionListener { playing = false; progress = 0f }
                        p.start(); playing = true
                    }
                }
            },
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", tint = tint) }
        Box(Modifier.width(132.dp).height(26.dp).drawBehind {
            val gap = 2.dp.toPx(); val w = (size.width - gap * (bars.size - 1)) / bars.size
            bars.forEachIndexed { i, b ->
                val h = size.height * b
                val played = (i + 0.5f) / bars.size <= progress
                drawRoundRect(if (played) tint else tint.copy(alpha = 0.38f), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
            }
        })
        Text(if (durationMs > 0) fmtDuration(if (playing) (durationMs * (1 - progress)).toInt() else durationMs) else "Voice", color = tint, fontSize = 12.sp)
    }
}

fun fmtDuration(ms: Int): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

fun extOf(path: String) = path.substringAfterLast('.', "mp4").lowercase()
