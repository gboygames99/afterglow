package com.afterglow.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.afterglow.app.data.Library
import com.afterglow.app.media.VaultFrame
import com.afterglow.app.media.VaultImage
import com.afterglow.app.media.extOf
import com.afterglow.core.MediaKind
import com.afterglow.core.PostKind
import com.afterglow.core.PostRef
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val monthShort = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())

fun monthOf(ms: Long?): String = ms?.let { monthFmt.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "Undated"
fun monthShortOf(ms: Long?): String = ms?.let { monthShort.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "Undated"

/** One row of the saved browser: a month heading or up to three posts. */
private sealed interface GridItem {
    val key: String
    val month: String
    data class Header(val label: String, val count: Int) : GridItem { override val key = "h:$label"; override val month = label }
    data class Row(val posts: List<Pair<Int, PostRef>>, override val month: String) : GridItem { override val key = "r:" + posts.first().second.url }
}

private fun buildGrid(posts: List<PostRef>): List<GridItem> {
    val out = ArrayList<GridItem>()
    var i = 0
    val byMonth = posts.withIndex().groupBy { monthOf(it.value.timeMs) }
    // groupBy keeps first-seen order, which follows the current sort.
    for ((label, group) in byMonth) {
        out += GridItem.Header(label, group.size)
        group.chunked(3).forEach { chunk -> out += GridItem.Row(chunk.map { it.index to it.value }, label) }
        i += group.size
    }
    return out
}

/** Filter + sort state for saved posts. */
private class SavedFilter(val kind: String, val collection: String?, val newestFirst: Boolean, val query: String)

private fun applyFilter(lib: Library, base: List<PostRef>, f: SavedFilter): List<PostRef> {
    var list = base
    if (f.collection != null) {
        val urls = lib.export.collections.firstOrNull { it.name == f.collection }?.itemUrls.orEmpty().toSet()
        list = list.filter { it.url in urls }
    }
    list = when (f.kind) {
        "posts" -> list.filter { it.kind != PostKind.REEL }
        "reels" -> list.filter { it.kind == PostKind.REEL }
        else -> list
    }
    if (f.query.isNotBlank()) {
        val q = Search.fold(f.query.trim())
        list = list.filter { p -> Search.fold(p.caption).contains(q) || Search.fold(p.ownerUsername ?: "").contains(q) || Search.fold(p.ownerName ?: "").contains(q) || p.hashtags.any { Search.fold(it).contains(q) } }
    }
    val sorted = list.sortedBy { it.timeMs ?: Long.MIN_VALUE }
    return if (f.newestFirst) sorted.asReversed() else sorted
}

/**
 * Saved posts as a three-column grid grouped by month, with filters, sort, search and a fast scroller.
 * [header] adds items above the grid (the profile header) and must report how many it added.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedBrowser(
    vm: AppViewModel,
    lib: Library,
    base: List<PostRef>,
    title: String,
    state: LazyListState,
    showCollections: Boolean,
    modifier: Modifier = Modifier,
    headerCount: Int = 0,
    header: LazyListScope.() -> Unit = {},
) {
    var kind by rememberSaveable { mutableStateOf("all") }
    var collection by rememberSaveable { mutableStateOf<String?>(null) }
    var newest by rememberSaveable { mutableStateOf(true) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(base, kind, collection, newest, query) { applyFilter(lib, base, SavedFilter(kind, collection, newest, query)) }
    val grid = remember(filtered) { buildGrid(filtered) }
    val lastViewed by vm.lastViewed.collectAsState()
    // Coming back from the viewer: make sure the post you ended on is on screen.
    LaunchedEffect(lastViewed, grid) {
        val (from, url) = lastViewed ?: return@LaunchedEffect
        if (from != "grid:$title") return@LaunchedEffect
        val row = grid.indexOfFirst { it is GridItem.Row && it.posts.any { p -> p.second.url == url } }
        if (row < 0) return@LaunchedEffect
        val item = headerCount + 1 + row
        val vis = state.layoutInfo.visibleItemsInfo
        if (vis.none { it.index == item && it.offset >= 0 }) state.scrollToItem(item, -state.layoutInfo.viewportSize.height / 3)
        vm.lastViewed.value = null
    }
    Box(modifier) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize().testTag("savedGrid"), contentPadding = PaddingValues(bottom = 32.dp)) {
            header()
            stickyHeader(key = "filters") {
                Column(Modifier.fillMaxWidth().background(Ag.bg)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${Fmt.count(filtered.size)} ${if (filtered.size == 1) "post" else "posts"}", style = Ag.small.semibold, color = Ag.muted, modifier = Modifier.weight(1f))
                        IconBtn(Icons.Rounded.Search, "Search saved", tint = if (searching) Ag.rose else Ag.text, size = 22) { searching = !searching; if (!searching) query = "" }
                        IconBtn(Icons.Rounded.SwapVert, if (newest) "Newest first" else "Oldest first", size = 22) { newest = !newest }
                        Text(if (newest) "Newest" else "Oldest", style = Ag.micro, color = Ag.muted, modifier = Modifier.padding(end = 10.dp))
                    }
                    if (searching) SearchField(query, { query = it }, "Search captions, accounts, #tags", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Chip("All", kind == "all" && collection == null) { kind = "all"; collection = null } }
                        item { Chip("Posts", kind == "posts") { kind = if (kind == "posts") "all" else "posts" } }
                        item { Chip("Reels", kind == "reels") { kind = if (kind == "reels") "all" else "reels" } }
                        if (showCollections) items(lib.export.collections) { c ->
                            Chip(c.name, collection == c.name) { collection = if (collection == c.name) null else c.name }
                        }
                    }
                }
            }
            if (filtered.isEmpty()) item(key = "empty") { Empty(if (query.isNotBlank()) "No matches" else "Nothing here", if (query.isNotBlank()) "Try another word or tag." else "No $title in this view.") }
            items(grid, key = { it.key }, contentType = { if (it is GridItem.Header) 0 else 1 }) { g ->
                when (g) {
                    is GridItem.Header -> Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(g.label, style = Ag.heading, color = Ag.text, modifier = Modifier.weight(1f))
                        Text("${g.count}", style = Ag.micro, color = Ag.faint)
                    }
                    is GridItem.Row -> Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (c in 0 until 3) Box(Modifier.weight(1f)) {
                            g.posts.getOrNull(c)?.let { (i, p) ->
                                PostCard(p, Modifier.fillMaxWidth().testTag("post_$i")) { vm.push(Route.Viewer(title, filtered, i, origin = "grid:$title")) }
                            }
                        }
                    }
                }
            }
        }
        FastScroller(state, Modifier.align(Alignment.TopEnd), minItems = 24) { idx ->
            val g = grid.getOrNull(idx - headerCount - 1)
            g?.month?.let { m -> if (m == "Undated") m else monthShortOf(filtered.firstOrNull { monthOf(it.timeMs) == m }?.timeMs) }
        }
    }
}

// ------------------------------------------------------------------ Profile

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileTab(vm: AppViewModel, lib: Library) {
    val p = lib.export.profile
    val photo = p.photo?.path?.let { lib.media[it]?.vault }
    var section by rememberSaveable { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    ScrollToTopOnReselect(vm, Tab.Profile, list)
    val headerItems: LazyListScope.() -> Unit = {
        item(key = "bar") {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.username ?: lib.me ?: "You", style = Ag.title, color = Ag.text, modifier = Modifier.weight(1f), maxLines = 1)
                IconBtn(Icons.Outlined.Menu, "Settings") { vm.push(Route.Settings) }
            }
        }
        item(key = "head") {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.pressable(scaleDown = 0.94f) { if (lib.export.stories.isNotEmpty()) vm.push(Route.Stories(0)) }) {
                        Avatar(p.username ?: "you", 88.dp, photo, ring = lib.export.stories.isNotEmpty())
                    }
                    Spacer(Modifier.width(20.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat(lib.saved.size, "saved") { section = 0 }
                        Stat(lib.threads.size, "chats") { vm.selectTab(Tab.Messages) }
                        val fi = lib.export.peopleLists.indexOfFirst { it.file.endsWith("following.html") }
                        Stat(lib.following?.people?.size ?: 0, "following") { if (fi >= 0) vm.push(Route.People(fi)) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (!p.name.isNullOrBlank()) Text(p.name!!, style = Ag.bodyStrong, color = Ag.text)
                if (!p.bio.isNullOrBlank()) Text(p.bio!!, style = Ag.body.copy(fontSize = 14.sp), color = Ag.text)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Your activity", Modifier.weight(1f)) { vm.push(Route.Activity) }
                    PillButton("Saved music", Modifier.weight(1f)) { vm.push(Route.Music) }
                }
                Spacer(Modifier.height(10.dp))
                if (lib.saved.isNotEmpty()) TransferCard(vm, lib)
                Spacer(Modifier.height(10.dp))
            }
        }
        item(key = "sections") {
            Row(Modifier.fillMaxWidth()) {
                listOf(Icons.Rounded.Bookmark to "Saved", Icons.Rounded.CollectionsBookmark to "Collections", Icons.Rounded.AutoStories to "Stories")
                    .forEachIndexed { i, (icon, label) ->
                        Column(Modifier.weight(1f).pressable(scaleDown = 0.95f) { section = i }.testTag("section_$label"), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, label, tint = if (section == i) Ag.text else Ag.faint, modifier = Modifier.padding(vertical = 10.dp).size(24.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(if (section == i) Ag.text else Ag.line))
                        }
                    }
            }
        }
    }
    when (section) {
        0 -> SavedBrowser(vm, lib, lib.saved, "Saved", list, showCollections = true, modifier = Modifier.fillMaxSize().statusBarsPadding(), headerCount = 3, header = headerItems)
        1 -> LazyColumn(state = list, modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            headerItems()
            if (lib.export.collections.isEmpty()) item { Empty("No collections", "Collections you made on Instagram appear here.") }
            items(lib.export.collections.chunked(2)) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (c in 0 until 2) Box(Modifier.weight(1f)) {
                        row.getOrNull(c)?.let { col ->
                            val posts = col.itemUrls.map(lib::post)
                            Column(Modifier.pressable { vm.push(Route.Grid(col.name, posts)) }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Ag.s1)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        posts.take(4).chunked(2).forEach { r ->
                                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                r.forEach { Box(Modifier.weight(1f).fillMaxSize()) { MiniCard(it) } }
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(col.name, style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${posts.size} posts", style = Ag.small, color = Ag.muted)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        else -> LazyColumn(state = list, modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            headerItems()
            val stories = lib.export.stories
            if (stories.isEmpty()) item { Empty("No stories", "Stories you posted appear here.") }
            items(stories.chunked(3).withIndex().toList()) { (r, row) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (c in 0 until 3) Box(Modifier.weight(1f).aspectRatio(0.5625f)) {
                        row.getOrNull(c)?.let { s ->
                            val m = s.media?.path?.let { lib.media[it] }
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).shimmer().pressable { vm.push(Route.Stories(r * 3 + c)) }) {
                                if (m != null) AsyncImage(
                                    if (m.kind == MediaKind.VIDEO) VaultFrame(m.vault, extOf(s.media!!.path)) else VaultImage(m.vault), null,
                                    Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                                )
                                Text(Fmt.day(s.timeMs, s.dateText), style = Ag.micro.copy(fontSize = 10.sp), color = Color.White,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                if (m?.kind == MediaKind.VIDEO) Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp))
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun MiniCard(p: PostRef) {
    val (a, b) = Ag.tint(p.ownerUsername ?: p.url)
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(a, b))).padding(6.dp)) {
        Text(p.caption.replace('\n', ' '), style = Ag.micro.copy(fontSize = 8.sp, lineHeight = 10.sp), color = Color.White.copy(alpha = 0.85f), maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Stat(n: Int, label: String, onClick: () -> Unit) {
    Column(Modifier.pressable(scaleDown = 0.94f, onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Fmt.count(n), style = Ag.title.copy(fontSize = 18.sp), color = Ag.text)
        Text(label, style = Ag.small, color = Ag.text)
    }
}

@Composable
fun GridScreen(vm: AppViewModel, lib: Library, r: Route.Grid) {
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        TopBar(r.title, onBack = { vm.pop() }, subtitle = "${r.posts.size} posts")
        SavedBrowser(vm, lib, r.posts, r.title, list, showCollections = false, modifier = Modifier.weight(1f))
    }
}
