package com.afterglow.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * A draggable scrollbar for long lists, like a photo gallery's: it appears while you scroll; grab it and a
 * bubble shows where you are ("Nov 2024"), so reaching item 300 is one drag instead of 30 flings.
 * Works with reverse-layout lists (chats), where the top of the track is the oldest message.
 */
@Composable
fun FastScroller(
    state: LazyListState,
    modifier: Modifier = Modifier,
    reverse: Boolean = false,
    minItems: Int = 30,
    label: (Int) -> String?,
) {
    val total by remember { derivedStateOf { state.layoutInfo.totalItemsCount } }
    val listFraction = remember(reverse) {
        derivedStateOf {
            val info = state.layoutInfo
            val vis = info.visibleItemsInfo.size.coerceAtLeast(1)
            val span = (info.totalItemsCount - vis).coerceAtLeast(1)
            val f = (state.firstVisibleItemIndex.toFloat() / span).coerceIn(0f, 1f)
            if (reverse) 1f - f else f
        }
    }
    Scrubber(total, minItems, listFraction, state.isScrollInProgress, reverse, { state.firstVisibleItemIndex }, label, modifier) { state.scrollToItem(it) }
}

/** The same scrubber for a pager (the post viewer): drag to jump between hundreds of posts. */
@Composable
fun PagerScrubber(state: androidx.compose.foundation.pager.PagerState, modifier: Modifier = Modifier, label: (Int) -> String?) {
    val fraction = remember { derivedStateOf { (state.currentPage.toFloat() / (state.pageCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f) } }
    Scrubber(state.pageCount, 12, fraction, state.isScrollInProgress, false, { state.currentPage }, label, modifier) { state.scrollToPage(it) }
}

@Composable
private fun Scrubber(
    total: Int,
    minItems: Int,
    listFractionState: androidx.compose.runtime.State<Float>,
    scrolling: Boolean,
    reverse: Boolean,
    current: () -> Int,
    label: (Int) -> String?,
    modifier: Modifier,
    scrollTo: suspend (Int) -> Unit,
) {
    if (total < minItems) return
    val listFraction by listFractionState
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableIntStateOf(-1) }
    // Shown briefly when a long list first appears, so you know you can grab it.
    var visibleHold by remember { mutableStateOf(true) }
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visibleHold = true else { delay(2500); visibleHold = false }
    }
    val alpha by animateFloatAsState(if (visibleHold || dragging) 1f else 0f, tween(if (visibleHold) 120 else 350), label = "fs")
    LaunchedEffect(target) { if (target >= 0) scrollTo(target) }

    val fraction = if (dragging) dragFraction else listFraction
    val bubble = if (dragging) label(if (target >= 0) target else current()) else null
    var lastBubble by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(bubble) {
        if (dragging && bubble != null && lastBubble != null && bubble != lastBubble) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        lastBubble = bubble
    }

    BoxWithConstraints(modifier.fillMaxHeight().width(if (alpha > 0.01f) 120.dp else 0.dp).testTag("fastScroller")) {
        val density = LocalDensity.current
        val thumbH = 48.dp
        val trackPx = with(density) { (maxHeight - thumbH).toPx() }.coerceAtLeast(1f)
        val thumbHalf = with(density) { thumbH.toPx() / 2 }
        fun jump(y: Float) {
            val f = ((y - thumbHalf) / trackPx).coerceIn(0f, 1f)
            dragFraction = f
            val idx = (f * (total - 1)).roundToInt()
            target = if (reverse) total - 1 - idx else idx
        }
        val y = (fraction * trackPx).roundToInt()
        // Touch strip: only active while the scroller is showing, so it never steals ordinary scrolls.
        Box(
            Modifier.align(Alignment.TopEnd).fillMaxHeight().width(40.dp)
                .testTag(if (alpha > 0.5f) "fastScrollerActive" else "fastScrollerIdle")
                .then(
                    if (alpha > 0.5f) Modifier.pointerInput(total, reverse, trackPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            dragging = true; jump(down.position.y); down.consume()
                            verticalDrag(down.id) { c -> jump(c.position.y); c.consume() }
                            dragging = false; target = -1
                        }
                    } else Modifier,
                ),
        )
        Box(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 4.dp).graphicsLayer { this.alpha = alpha }
                .size(width = if (dragging) 8.dp else 6.dp, height = thumbH).clip(RoundedCornerShape(4.dp))
                .background(if (dragging) Ag.text else Ag.muted.copy(alpha = 0.85f)),
        )
        if (bubble != null) {
            Box(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(0, y) }.padding(end = 22.dp).shadow(10.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp)).background(Ag.s3).padding(horizontal = 14.dp, vertical = 12.dp),
            ) { Text(bubble, style = Ag.heading, color = Ag.text, maxLines = 1) }
        }
    }
}
