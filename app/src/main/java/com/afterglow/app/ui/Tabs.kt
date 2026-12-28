package com.afterglow.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.data.Library
import com.afterglow.core.Track
import kotlinx.coroutines.flow.filter

@Composable
fun Tabs(vm: AppViewModel, lib: Library, tab: Tab) {
    val holder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        AnimatedContent(tab, Modifier.weight(1f), transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "tab") { t ->
            holder.SaveableStateProvider(t.name) {
                when (t) {
                    Tab.Home -> HomeTab(vm, lib)
                    Tab.Reels -> PostViewer(vm, lib, lib.reels, 0, "Reels", inTab = true)
                    Tab.Messages -> InboxScreen(vm, lib)
                    Tab.Search -> SearchTab(vm, lib)
                    Tab.Profile -> ProfileTab(vm, lib)
                }
            }
        }
        BottomBar(vm, lib, tab)
    }
}

@Composable
private fun BottomBar(vm: AppViewModel, lib: Library, tab: Tab) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC07112A), Color(0xF2040A17)))).navigationBarsPadding()) {
        HorizontalDivider(color = Ag.line, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().height(54.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun item(t: Tab, on: ImageVector, off: ImageVector, label: String, badge: Int = 0) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).pressable(scaleDown = 0.88f) { vm.selectTab(t) }.testTag("tab_${t.name}")
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (tab == t) on else off, null, tint = if (tab == t) Ag.ember else Ag.muted, modifier = Modifier.size(27.dp))
                    if (tab == t) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(4.dp).cyanGlow(CircleShape, 6.dp).clip(CircleShape).background(Ag.ember))
                    if (badge > 0) Box(
                        Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 6.dp).clip(RoundedCornerShape(9.dp)).background(Ag.rose)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) { Text(Fmt.count(badge), style = Ag.micro.copy(fontSize = 10.sp), color = Color.White) }
                }
            }
            item(Tab.Home, Icons.Rounded.Home, Icons.Outlined.Home, "Home")
            item(Tab.Reels, Icons.Rounded.SmartDisplay, Icons.Outlined.SmartDisplay, "Reels")
            item(Tab.Messages, Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline, "Messages", lib.threads.size)
            item(Tab.Search, Icons.Rounded.Search, Icons.Outlined.Search, "Search")
            Box(
                Modifier.size(52.dp).clip(CircleShape).pressable(scaleDown = 0.88f) { vm.selectTab(Tab.Profile) }.testTag("tab_Profile")
                    .semantics { contentDescription = "Profile" },
                contentAlignment = Alignment.Center,
            ) {
                Avatar(
                    lib.export.profile.username ?: "me", 28.dp, lib.export.profile.photo?.path?.let { lib.media[it]?.vault },
                    modifier = if (tab == Tab.Profile) Modifier.border(2.dp, Ag.ember, CircleShape).padding(2.dp) else Modifier,
                )
            }
        }
    }
}

/** Scroll a list back to the top when its tab is tapped again (long jumps snap most of the way first). */
@Composable
fun ScrollToTopOnReselect(vm: AppViewModel, tab: Tab, state: androidx.compose.foundation.lazy.LazyListState) {
    LaunchedEffect(Unit) {
        vm.reselect.filter { it == tab }.collect {
            if (state.firstVisibleItemIndex > 12) state.scrollToItem(8)
            state.animateScrollToItem(0)
        }
    }
}

// ------------------------------------------------------------------ Home

@Composable
private fun HomeTab(vm: AppViewModel, lib: Library) {
    val list = rememberLazyListState()
    ScrollToTopOnReselect(vm, Tab.Home, list)
    val memories = remember(lib) { lib.onThisDay() }
    val profilePhoto = lib.export.profile.photo?.path?.let { lib.media[it]?.vault }
    LazyColumn(state = list, modifier = Modifier.fillMaxSize().statusBarsPadding().testTag("home"), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "bar") {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Wordmark(27)
                Spacer(Modifier.weight(1f))
                IconBtn(Icons.Outlined.FavoriteBorder, "Your activity") { vm.push(Route.Activity) }
                IconBtn(Icons.Outlined.Settings, "Settings") { vm.push(Route.Settings) }
            }
        }
        item(key = "stories") {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                item {
                    StoryBubble("Your story", lib.export.profile.username ?: "you", profilePhoto, ring = lib.export.stories.isNotEmpty()) {
                        if (lib.export.stories.isNotEmpty()) vm.push(Route.Stories(0)) else vm.toast.value = "No stories in your export"
                    }
                }
                items(lib.export.collections) { c ->
                    StoryBubble(c.name, c.name, null, ring = false) { vm.push(Route.Grid(c.name, c.itemUrls.map(lib::post))) }
                }
            }
        }
        item(key = "rewind") { Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) { RewindCard(vm, lib) } }
        if (lib.saved.isNotEmpty()) item(key = "transfer") { Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { TransferCard(vm, lib) } }
        if (memories.isNotEmpty()) {
            item(key = "otd") { SectionHeader("On this day") }
            item(key = "otdRow") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(memories) { m -> MemoryCard(vm, m) }
                }
            }
        }
        if (lib.threads.isNotEmpty()) {
            item(key = "chatsH") { SectionHeader("Messages", "See all") { vm.selectTab(Tab.Messages) } }
            item(key = "chats") {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(lib.threads.take(16), key = { it.id }) { t ->
                        Column(Modifier.width(72.dp).pressable { vm.push(Route.Thread(t.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(t.title, 62.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(t.title.substringBefore(' '), style = Ag.micro, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Fmt.ago(t.lastTimeMs), style = Ag.micro.copy(fontSize = 10.sp), color = Ag.faint, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (lib.saved.isNotEmpty()) {
            item(key = "savedH") { SectionHeader("Saved", "See all ${Fmt.count(lib.saved.size)}") { vm.selectTab(Tab.Profile) } }
            item(key = "saved") {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lib.saved.take(6).chunked(3).forEachIndexed { r, row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEachIndexed { c, p -> PostCard(p, Modifier.weight(1f)) { vm.push(Route.Viewer("Saved", lib.saved, r * 3 + c)) } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (lib.reels.isNotEmpty()) {
            item(key = "reelsH") { SectionHeader("Reels", "Watch") { vm.selectTab(Tab.Reels) } }
            item(key = "reels") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(lib.reels.take(20), key = { _, p -> p.url }) { i, p ->
                        PostCard(p, Modifier.width(120.dp), aspect = 0.5625f) { vm.push(Route.Viewer("Reels", lib.reels, i)) }
                    }
                }
            }
        }
        if (lib.export.music.isNotEmpty()) {
            item(key = "musicH") { SectionHeader("Saved music", "See all") { vm.push(Route.Music) } }
            items(lib.export.music.take(4), key = { "m:" + it.title + it.artist }) { t -> TrackRow(t) { vm.push(Route.Music) } }
        }
        item(key = "foot") {
            Row(
                Modifier.fillMaxWidth().padding(16.dp).glass(RoundedCornerShape(16.dp)).pressable { vm.push(Route.Activity) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.History, null, tint = Ag.ember)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Your activity", style = Ag.bodyStrong, color = Ag.text)
                    Text("Posts and videos you viewed, comments, searches, following", style = Ag.small, color = Ag.muted)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Ag.faint)
            }
        }
    }
}

@Composable
private fun StoryBubble(label: String, seed: String, photoVault: String?, ring: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(80.dp).pressable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(seed, 74.dp, photoVault, ring = ring, modifier = if (!ring) Modifier.border(1.dp, Ag.line, CircleShape) else Modifier)
        Spacer(Modifier.height(6.dp))
        Text(label, style = Ag.micro.copy(fontSize = 12.sp), color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MemoryCard(vm: AppViewModel, m: Library.Memory) {
    val title = if (m.yearsAgo == 1) "1 year ago" else "${m.yearsAgo} years ago"
    val (a, b) = Ag.tint(m.thread?.title ?: m.post?.ownerUsername ?: title)
    Column(
        Modifier.width(220.dp).height(132.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(a, b)))
            .pressable {
                if (m.thread != null) vm.push(Route.Thread(m.thread.id, m.index))
                else if (m.post != null) vm.push(Route.Viewer("On this day", listOf(m.post), 0))
            }.padding(14.dp),
    ) {
        Text(title.uppercase(), style = Ag.micro, color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.height(6.dp))
        if (m.message != null) {
            Text(m.thread!!.title, style = Ag.bodyStrong, color = Color.White, maxLines = 1)
            Text(m.message.text, style = Ag.small, color = Color.White.copy(alpha = 0.85f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        } else if (m.post != null) {
            Text("You saved a post", style = Ag.bodyStrong, color = Color.White)
            Text(m.post.caption.ifBlank { "@" + (m.post.ownerUsername ?: "") }, style = Ag.small, color = Color.White.copy(alpha = 0.85f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun TrackRow(t: Track, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().pressable(scaleDown = 0.985f, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        val (a, b) = Ag.tint(t.artist + t.title)
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.9f))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist.ifBlank { "Unknown artist" }, style = Ag.small, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (t.timeMs != null) Text(Fmt.day(t.timeMs), style = Ag.micro, color = Ag.faint)
    }
}

// ------------------------------------------------------------------ Search

@Composable
private fun SearchTab(vm: AppViewModel, lib: Library) {
    var q by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    ScrollToTopOnReselect(vm, Tab.Search, list)
    val results = remember(q, lib) { if (q.trim().length >= 2) Search.run(lib, q.trim()) else null }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            SearchField(q, { q = it }, "Search chats, posts, people, music", Modifier.testTag("search"))
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
                if (results == null) {
                    val grid = lib.explore.ifEmpty { lib.saved }
                    item { SectionHeader(if (lib.explore.isNotEmpty()) "From your viewing history" else "Saved") }
                    gridRows(grid, 3) { i -> vm.push(Route.Viewer("Explore", grid, i)) }
                } else {
                    if (results.isEmpty) item { Empty("No results", "Nothing in your export matches \"${q.trim()}\".") }
                    if (results.people.isNotEmpty()) {
                        item { SectionHeader("Accounts") }
                        items(results.people.take(20)) { (name, sub) ->
                            PersonRow(name, sub) { vm.push(Route.InstaWeb(profileUrl(name), name)) }
                        }
                    }
                    if (results.threads.isNotEmpty()) {
                        item { SectionHeader("Chats") }
                        items(results.threads.take(12)) { t -> PersonRow(t.title, "${t.messages.size} messages") { vm.push(Route.Thread(t.id)) } }
                    }
                    if (results.messages.isNotEmpty()) {
                        item { SectionHeader("Messages · ${results.messages.size}") }
                        items(results.messages.take(150)) { hit ->
                            Column(Modifier.fillMaxWidth().pressable(scaleDown = 0.99f) { vm.push(Route.Thread(hit.thread.id, hit.index)) }.padding(horizontal = 16.dp, vertical = 9.dp)) {
                                Row {
                                    Text(hit.thread.title, style = Ag.bodyStrong, color = Ag.text, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(Fmt.day(hit.message.timeMs, hit.message.dateText), style = Ag.micro, color = Ag.faint)
                                }
                                Text(highlight("${hit.message.sender}: ${hit.message.text}", q.trim()), style = Ag.small, color = Ag.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    if (results.posts.isNotEmpty()) {
                        item { SectionHeader("Posts · ${results.posts.size}") }
                        gridRows(results.posts, 3) { i -> vm.push(Route.Viewer("Results", results.posts, i)) }
                    }
                    if (results.music.isNotEmpty()) {
                        item { SectionHeader("Music") }
                        items(results.music) { t -> TrackRow(t) { vm.push(Route.Music) } }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
            FastScroller(list, Modifier.align(Alignment.TopEnd), label = { null })
        }
    }
}

@Composable
fun PersonRow(name: String, sub: String?, photoVault: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(scaleDown = 0.99f, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(name, 48.dp, photoVault)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrBlank()) Text(sub, style = Ag.small, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

fun highlight(text: String, q: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    append(text)
    if (q.isBlank()) return@buildAnnotatedString
    val lower = text.lowercase(); val ql = q.lowercase()
    var i = lower.indexOf(ql)
    while (i >= 0) {
        addStyle(androidx.compose.ui.text.SpanStyle(color = Ag.text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), i, i + ql.length)
        i = lower.indexOf(ql, i + ql.length)
    }
}

/** Rows of [cols] post cards inside a LazyColumn (keeps one scroll for headers + grid). */
fun androidx.compose.foundation.lazy.LazyListScope.gridRows(posts: List<com.afterglow.core.PostRef>, cols: Int, keyPrefix: String = "g", onOpen: (Int) -> Unit) {
    val rows = (posts.size + cols - 1) / cols
    items(rows, key = { "$keyPrefix$it" }, contentType = { "row" }) { r ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (c in 0 until cols) {
                val i = r * cols + c
                Box(Modifier.weight(1f)) { posts.getOrNull(i)?.let { p -> PostCard(p, Modifier.fillMaxWidth()) { onOpen(i) } } }
            }
        }
    }
}
