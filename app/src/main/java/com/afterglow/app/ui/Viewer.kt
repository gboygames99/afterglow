package com.afterglow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.afterglow.app.data.Library
import com.afterglow.app.web.Web
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef
import kotlinx.coroutines.flow.filter

/**
 * Full-screen post viewer: one post per page, swipe up/down. The next and previous pages are composed in
 * advance, so their embeds load before you reach them. A scrubber on the right edge jumps across hundreds.
 */
@Composable
fun PostViewer(vm: AppViewModel, lib: Library, posts: List<PostRef>, start: Int, title: String, inTab: Boolean, origin: String? = null) {
    if (posts.isEmpty()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (!inTab) TopBar(title, onBack = { vm.pop() })
            Empty("No reels yet", "Reels you saved or watched appear here.")
        }
        return
    }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, posts.size - 1)) { posts.size }
    val ctx = LocalContext.current
    var details by remember { mutableStateOf<PostRef?>(null) }
    // Tell the grid this viewer was opened from which post you ended on, so it can keep it on screen.
    LaunchedEffect(pager.settledPage) { if (origin != null) vm.lastViewed.value = origin to posts[pager.settledPage].url }
    if (inTab) LaunchedEffect(Unit) {
        vm.reselect.filter { it == Tab.Reels }.collect { if (pager.currentPage > 6) pager.scrollToPage(3); pager.animateScrollToPage(0) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pager, beyondViewportPageCount = 1, key = { posts[it].url }, modifier = Modifier.fillMaxSize().testTag("viewer"),
        ) { i ->
            val p = lib.allPosts[posts[i].url] ?: posts[i]
            Box(Modifier.fillMaxSize()) {
                Embed(
                    p,
                    Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp, bottom = 132.dp, start = 10.dp, end = 10.dp),
                    onNavigate = { vm.push(Route.InstaWeb(it, p.ownerUsername ?: "Instagram")) },
                    onOpenOutside = { vm.push(Route.InstaWeb(p.url, p.ownerUsername ?: "Post")) },
                )
                PostInfo(lib, p, Modifier.align(Alignment.BottomStart)) { details = p }
            }
        }
        // Top bar floats over the pager.
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0.0f))))
                .statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!inTab) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { vm.pop() } else Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = Ag.heading, color = Color.White)
                Text("${pager.currentPage + 1} of ${posts.size}", style = Ag.micro, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.testTag("viewerPos"))
            }
            if (!inTab) IconBtn(Icons.Rounded.GridView, "Back to grid") { vm.pop() }
            IconBtn(Icons.Rounded.MoreHoriz, "More") { details = posts[pager.currentPage].let { lib.allPosts[it.url] ?: it } }
        }
        PagerScrubber(pager, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 64.dp, bottom = 140.dp)) { i ->
            posts.getOrNull(i)?.let { p -> if (p.timeMs != null) monthShortOf(p.timeMs) else "#${i + 1}" }
        }
    }
    androidx.activity.compose.BackHandler(enabled = details != null) { details = null }
    details?.let { p -> PostDetails(vm, lib, p) { details = null } }
}

@Composable
private fun PostInfo(lib: Library, p: PostRef, modifier: Modifier, onDetails: () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f), Color.Black)))
            .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp).pressable(scaleDown = 0.995f, onClick = onDetails),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.ownerUsername ?: "?", 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.ownerUsername ?: "Instagram post", style = Ag.bodyStrong, color = Color.White, maxLines = 1)
                val meta = buildList {
                    if (p.url in lib.savedUrls) add("Saved " + Fmt.day(p.timeMs, p.dateText).ifBlank { "" }) else if (p.timeMs != null) add(Fmt.day(p.timeMs))
                    if (p.kind == PostKind.REEL) add("Reel")
                }.filter { it.isNotBlank() }
                if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = Ag.micro, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
            }
        }
        if (p.caption.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Caption(null, p.caption, lines = 2, color = Color.White.copy(alpha = 0.92f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PostDetails(vm: AppViewModel, lib: Library, p: PostRef, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Ag.s1, dragHandle = {
        Box(Modifier.padding(vertical = 10.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Ag.line))
    }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.ownerUsername ?: "?", 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.ownerUsername ?: "Unknown account", style = Ag.heading, color = Ag.text)
                    if (p.ownerName != null) Text(p.ownerName!!, style = Ag.small, color = Ag.muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action(Icons.AutoMirrored.Rounded.OpenInNew, "Open", Modifier.weight(1f)) { onDismiss(); vm.push(Route.InstaWeb(p.url, p.ownerUsername ?: "Post")) }
                Action(Icons.Outlined.Share, "Share", Modifier.weight(1f)) { share(ctx, p.url) }
                Action(Icons.Rounded.ContentCopy, "Copy link", Modifier.weight(1f)) { copy(ctx, p.url); vm.toast.value = "Link copied" }
                if (p.ownerUsername != null) Action(Icons.Rounded.Person, "Account", Modifier.weight(1f)) {
                    onDismiss(); vm.push(Route.InstaWeb(profileUrl(p.ownerUsername!!), p.ownerUsername!!))
                }
            }
            if (p.caption.isNotBlank()) {
                Spacer(Modifier.height(18.dp))
                Caption(p.ownerUsername, p.caption, lines = Int.MAX_VALUE)
            }
            if (p.hashtags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.hashtags.forEach { t ->
                        Text(t, style = Ag.small.semibold, color = Ag.link, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Ag.s2).padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
            }
            val where = buildList {
                if (p.url in lib.savedUrls) add("Saved")
                lib.export.collections.filter { p.url in it.itemUrls }.forEach { add("In “${it.name}”") }
                lib.export.history.filter { l -> l.posts.any { it.url == p.url } }.forEach { add(it.title) }
            }
            if (where.isNotEmpty() || p.timeMs != null) {
                Spacer(Modifier.height(16.dp))
                Text(listOfNotNull(where.joinToString(" · ").ifBlank { null }, Fmt.full(p.timeMs, p.dateText).ifBlank { null }).joinToString("\n"), style = Ag.small, color = Ag.muted)
            }
            Spacer(Modifier.height(8.dp))
            Text(Web.embedUrl(p)?.let { "Shown with Instagram's public embed. Not downloaded." } ?: p.url, style = Ag.micro, color = Ag.faint, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Ag.s2).pressable(onClick = onClick).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = Ag.text, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = Ag.micro, color = Ag.text, maxLines = 1)
    }
}
