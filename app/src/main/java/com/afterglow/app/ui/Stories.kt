package com.afterglow.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.afterglow.app.data.Library
import com.afterglow.app.media.VaultImage
import com.afterglow.app.media.VaultVideo
import com.afterglow.app.media.extOf
import com.afterglow.core.MediaKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StoryViewer(vm: AppViewModel, lib: Library, start: Int) {
    val stories = lib.export.stories
    if (stories.isEmpty()) { LaunchedEffect(Unit) { vm.pop() }; return }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var index by rememberSaveable { mutableIntStateOf(start.coerceIn(0, stories.size - 1)) }
    var progress by remember(index) { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val drag = remember { Animatable(0f) }
    val s = stories[index]
    val info = s.media?.path?.let { lib.media[it] }
    val isVideo = s.media?.kind == MediaKind.VIDEO
    fun next() { if (index < stories.size - 1) index++ else vm.pop() }
    fun prev() { if (index > 0) index-- else progress = 0f }

    // Decode the next photo while this one is showing.
    LaunchedEffect(index) {
        stories.getOrNull(index + 1)?.media?.takeIf { it.kind == MediaKind.IMAGE }?.path?.let { lib.media[it] }?.let {
            SingletonImageLoader.get(ctx).enqueue(ImageRequest.Builder(ctx).data(VaultImage(it.vault)).build())
        }
    }
    if (!isVideo) LaunchedEffect(index, held) {
        val total = 5500L; val step = 32L
        while (progress < 1f) { if (!held) progress = (progress + step.toFloat() / total).coerceAtMost(1f); delay(step) }
        next()
    }
    val chrome by animateFloatAsState(if (held) 0f else 1f, label = "chrome")
    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("stories")
            .graphicsLayer {
                translationY = drag.value
                val f = 1f - (drag.value / size.height).coerceIn(0f, 1f) * 0.15f
                scaleX = f; scaleY = f
            }
            .pointerInput(index) {
                detectTapGestures(
                    onPress = { held = true; tryAwaitRelease(); held = false },
                    onTap = { o -> if (o.x < size.width * 0.3f) prev() else next() },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { held = true },
                    onDragEnd = { held = false; scope.launch { if (drag.value > 220f) vm.pop() else drag.animateTo(0f) } },
                    onDragCancel = { held = false; scope.launch { drag.animateTo(0f) } },
                ) { _, dy -> scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } }
            },
    ) {
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(Ag.s1)) {
            when {
                info == null -> FillCenter { Text("This story's media isn't in the export", style = Ag.small, color = Ag.muted) }
                isVideo -> VaultVideo(vm.store.vault, info.vault, extOf(s.media!!.path), Modifier.fillMaxSize(), loop = false, paused = held,
                    onProgress = { progress = it }, onEnd = { next() })
                else -> AsyncImage(VaultImage(info.vault), "Story", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Column(
            Modifier.fillMaxWidth().graphicsLayer { alpha = chrome }.background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                .statusBarsPadding().padding(horizontal = 10.dp, vertical = 12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                stories.indices.forEach { i ->
                    val f = if (i < index) 1f else if (i == index) progress else 0f
                    Box(Modifier.weight(1f).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxWidth(f).height(2.5.dp).background(Color.White))
                    }
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(lib.export.profile.username ?: "you", 32.dp, lib.export.profile.photo?.path?.let { lib.media[it]?.vault })
                Spacer(Modifier.width(10.dp))
                Text(lib.export.profile.username ?: "Your story", style = Ag.bodyStrong, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(Fmt.ago(s.timeMs).ifBlank { s.dateText }, style = Ag.small, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                IconBtn(Icons.Rounded.Close, "Close", tint = Color.White) { vm.pop() }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(20.dp).graphicsLayer { alpha = chrome }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.caption.isNotBlank()) Text(s.caption, style = Ag.body, color = Color.White,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 14.dp, vertical = 9.dp))
            Spacer(Modifier.height(8.dp))
            Text(Fmt.full(s.timeMs, s.dateText), style = Ag.micro, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun FillCenter(content: @Composable () -> Unit) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() } }

@Composable
fun PhotoViewer(vm: AppViewModel, lib: Library, r: Route.Photos) {
    val pager = rememberPagerState(initialPage = r.start.coerceIn(0, (r.paths.size - 1).coerceAtLeast(0))) { r.paths.size }
    val scope = rememberCoroutineScope()
    val drag = remember { Animatable(0f) }
    var chrome by remember { mutableStateOf(true) }
    val bgAlpha = 1f - (kotlin.math.abs(drag.value) / 900f).coerceIn(0f, 0.7f)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = bgAlpha)).testTag("photos")) {
        HorizontalPager(state = pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { i ->
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            val t = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                offset = if (scale == 1f) Offset.Zero else offset + pan
            }
            val info = lib.media[r.paths[i]]
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { chrome = !chrome },
                            onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; offset = Offset.Zero },
                        )
                    }
                    .pointerInput(scale) {
                        if (scale == 1f) detectVerticalDragGestures(
                            onDragEnd = { scope.launch { if (kotlin.math.abs(drag.value) > 260f) vm.pop() else drag.animateTo(0f) } },
                            onDragCancel = { scope.launch { drag.animateTo(0f) } },
                        ) { _, dy -> scope.launch { drag.snapTo(drag.value + dy) } }
                    }
                    .transformable(t, canPan = { scale > 1f }),
                contentAlignment = Alignment.Center,
            ) {
                if (info != null) AsyncImage(
                    VaultImage(info.vault), "Photo",
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale; scaleY = scale; translationX = offset.x
                        translationY = offset.y + if (i == pager.currentPage) drag.value else 0f
                    },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        if (chrome) Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Rounded.Close, "Close", tint = Color.White) { vm.pop() }
            if (r.paths.size > 1) Text("${pager.currentPage + 1} of ${r.paths.size}", style = Ag.bodyStrong, color = Color.White)
        }
    }
}
