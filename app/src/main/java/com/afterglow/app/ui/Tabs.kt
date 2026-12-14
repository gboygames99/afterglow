package com.afterglow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.data.Library
import com.afterglow.app.media.extOf
import com.afterglow.app.media.rememberVaultImage
import com.afterglow.app.web.EmbedView
import com.afterglow.app.web.FitEmbed
import com.afterglow.app.web.Web
import com.afterglow.core.MediaKind
import com.afterglow.core.PostRef
import com.afterglow.core.Track

@Composable
fun Tabs(vm: AppViewModel, lib: Library, tab: Tab) {
    val holder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            holder.SaveableStateProvider(tab.name) {
                when (tab) {
                    Tab.Home -> HomeTab(vm, lib)
                    Tab.Explore -> ExploreTab(vm, lib)
                    Tab.Reels -> ReelsTab(vm, lib)
                    Tab.Music -> MusicTab(lib)
                    Tab.Profile -> ProfileTab(vm, lib)
                }
            }
        }
        BottomBar(vm, lib, tab)
    }
}

@Composable
private fun BottomBar(vm: AppViewModel, lib: Library, tab: Tab) {
    val dark = tab == Tab.Reels
    Column(Modifier.fillMaxWidth().background(Ag.bg).navigationBarsPadding()) {
        if (!dark) HorizontalDivider(color = Ag.line, thickness = 0.5.dp)
        Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun item(t: Tab, on: androidx.compose.ui.graphics.vector.ImageVector, off: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
                IconButton(onClick = { vm.tab.value = t }) { Icon(if (tab == t) on else off, label, tint = Ag.text, modifier = Modifier.size(27.dp)) }
            }
            item(Tab.Home, Icons.Filled.Home, Icons.Outlined.Home, "Home")
            item(Tab.Explore, Icons.Filled.Search, Icons.Outlined.Search, "Explore")
            item(Tab.Reels, Icons.Filled.SmartDisplay, Icons.Outlined.SmartDisplay, "Reels")
            item(Tab.Music, Icons.Filled.MusicNote, Icons.Outlined.MusicNote, "Music")
            val photo = rememberVaultImage(vm.store.vault, lib.export.profile.photo?.path?.let { lib.media[it] }, 160)
            Box(
                Modifier.size(30.dp).then(if (tab == Tab.Profile) Modifier.border(1.5.dp, Ag.text, CircleShape) else Modifier)
                    .padding(2.dp).clickable { vm.tab.value = Tab.Profile },
            ) { Avatar(lib.export.profile.username ?: "me", 26.dp, photo) }
        }
    }
}

// ------------------------------------------------------------------ Home

@Composable
private fun HomeTab(vm: AppViewModel, lib: Library) {
    val list = rememberLazyListState()
    val feedMedia = remember { vm.store.prefs.feedMedia }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(26)
            Spacer(Modifier.weight(1f))
            BarIcon(Icons.Outlined.FavoriteBorder, "Your activity") { vm.push(Route.Activity) }
            Box {
                BarIcon(Icons.Outlined.ChatBubbleOutline, "Messages") { vm.push(Route.Inbox) }
                if (lib.threads.isNotEmpty()) Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp).clip(CircleShape).background(Ag.rose)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) { Text(Fmt.count(lib.threads.size), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }
        }
        LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item(key = "stories") { StoriesRow(vm, lib) }
            item(key = "div") { HorizontalDivider(color = Ag.line, thickness = 0.5.dp) }
            if (lib.saved.isEmpty()) item { Empty("No saved posts", "Your export has no saved posts. Messages are behind the chat icon above.") }
            items(lib.saved, key = { "feed:" + it.url }) { p ->
                FeedCard(vm, p, feedMedia, onOpen = { vm.push(Route.Posts("Saved", lib.saved, lib.saved.indexOf(p))) })
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun StoriesRow(vm: AppViewModel, lib: Library) {
    val profile = lib.export.profile
    val photo = rememberVaultImage(vm.store.vault, profile.photo?.path?.let { lib.media[it] }, 240)
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            StoryBubble("Your story", profile.username ?: "you", photo, ring = lib.export.stories.isNotEmpty()) {
                if (lib.export.stories.isNotEmpty()) vm.push(Route.Stories(0)) else vm.toast.value = "No stories in your export"
            }
        }
        items(lib.export.collections) { c ->
            StoryBubble(c.name, c.name, null, ring = false) {
                vm.push(Route.Grid(c.name, c.itemUrls.map(lib::post)))
            }
        }
    }
}

@Composable
private fun StoryBubble(label: String, seed: String, image: androidx.compose.ui.graphics.ImageBitmap?, ring: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(78.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(seed, 72.dp, image, ring = ring, modifier = if (!ring) Modifier.border(1.dp, Ag.line, CircleShape) else Modifier)
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Ag.text)
    }
}

@Composable
fun FeedCard(vm: AppViewModel, p: PostRef, autoMedia: Boolean, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    var load by rememberSaveable(p.url) { mutableStateOf(autoMedia) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 0.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.ownerUsername ?: "?", 34.dp, ring = false)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).clickable(onClick = onOpen)) {
                Text(p.ownerUsername ?: "Unknown account", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
                if (p.ownerName != null) Text(p.ownerName!!, color = Ag.muted, fontSize = 12.sp, maxLines = 1)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Open on Instagram") }, onClick = { menu = false; vm.push(Route.InstaWeb(p.url, p.ownerUsername ?: "Post")) })
                    DropdownMenuItem(text = { Text("Open in browser") }, onClick = { menu = false; Web.openExternal(ctx, p.url) })
                    DropdownMenuItem(text = { Text("Copy link") }, onClick = { menu = false; copy(ctx, p.url); vm.toast.value = "Link copied" })
                    if (p.ownerUsername != null) DropdownMenuItem(text = { Text("View ${p.ownerUsername}") }, onClick = {
                        menu = false; vm.push(Route.InstaWeb(profileUrl(p.ownerUsername!!), p.ownerUsername!!))
                    })
                }
            }
        }
        if (p.shortcode != null && load) {
            EmbedView(p, Modifier.fillMaxWidth(), fitContent = true, onNavigate = { vm.push(Route.InstaWeb(it, p.ownerUsername ?: "Instagram")) })
        } else {
            val (a, b) = Ag.tint(p.ownerUsername ?: p.url)
            Box(
                Modifier.fillMaxWidth().aspectRatio(if (p.kind == com.afterglow.core.PostKind.REEL) 0.8f else 1f)
                    .background(Brush.linearGradient(listOf(a.copy(alpha = 0.35f), b.copy(alpha = 0.5f))))
                    .clickable { if (p.shortcode != null) load = true else Web.openExternal(ctx, p.url) },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.PlayCircle, null, tint = Color.White, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(if (p.shortcode != null) "Tap to load from Instagram" else "Open link", color = Color.White, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onOpen) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open") }
            IconButton(onClick = { share(ctx, p.url) }) { Icon(Icons.Outlined.Share, "Share") }
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.Bookmark, "Saved", tint = Ag.text, modifier = Modifier.padding(end = 12.dp))
        }
        Caption(p.ownerUsername, p.caption, modifier = Modifier.padding(horizontal = 14.dp))
        if (p.dateText.isNotEmpty() || p.timeMs != null) {
            Text("Saved " + Fmt.day(p.timeMs, p.dateText), color = Ag.faint, fontSize = 11.sp, modifier = Modifier.padding(start = 14.dp, top = 4.dp))
        }
    }
}

// ------------------------------------------------------------------ Explore & search

@Composable
private fun ExploreTab(vm: AppViewModel, lib: Library) {
    var q by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TextField(
            value = q, onValueChange = { q = it },
            placeholder = { Text("Search chats, posts, people, music") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Filled.Close, "Clear") } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Ag.raised, unfocusedContainerColor = Ag.raised,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (q.trim().length < 2) {
            val grid = lib.explore.ifEmpty { lib.saved }
            if (grid.isEmpty()) Empty("Nothing to explore", "Posts you viewed or saved show up here.")
            else LazyColumn(Modifier.fillMaxSize()) {
                item { SectionLabel(if (lib.explore.isNotEmpty()) "From your viewing history" else "Saved") }
                items(grid.chunked(3)) { row ->
                    TileRow(row, 3) { p -> vm.push(Route.Posts("Explore", grid, grid.indexOf(p))) }
                    Spacer(Modifier.height(2.dp))
                }
            }
        } else SearchResults(vm, lib, q.trim())
    }
}

@Composable
private fun SearchResults(vm: AppViewModel, lib: Library, q: String) {
    val results = remember(q, lib) { Search.run(lib, q) }
    LazyColumn(Modifier.fillMaxSize()) {
        if (results.isEmpty) item { Empty("No results", "Nothing in your export matches \"$q\".") }
        if (results.people.isNotEmpty()) {
            item { SectionLabel("Accounts") }
            items(results.people.take(30)) { (name, sub) ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Route.InstaWeb(profileUrl(name), name)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name, 44.dp); Spacer(Modifier.width(12.dp))
                    Column { Text(name, fontWeight = FontWeight.SemiBold); Text(sub, color = Ag.muted, fontSize = 12.sp) }
                }
            }
        }
        if (results.threads.isNotEmpty()) {
            item { SectionLabel("Chats") }
            items(results.threads.take(20)) { t ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Route.Thread(t.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(t.title, 44.dp); Spacer(Modifier.width(12.dp)); Text(t.title, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (results.messages.isNotEmpty()) {
            item { SectionLabel("Messages") }
            items(results.messages.take(100)) { hit ->
                Column(Modifier.fillMaxWidth().clickable { vm.push(Route.Thread(hit.thread.id, hit.index)) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row {
                        Text(hit.thread.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(Fmt.day(hit.message.timeMs, hit.message.dateText), color = Ag.faint, fontSize = 11.sp)
                    }
                    Text("${hit.message.sender}: ${hit.message.text}", color = Ag.muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (results.posts.isNotEmpty()) {
            item { SectionLabel("Posts") }
            items(results.posts.chunked(3)) { row ->
                TileRow(row, 3) { p -> vm.push(Route.Posts("Results", results.posts, results.posts.indexOf(p))) }
                Spacer(Modifier.height(2.dp))
            }
        }
        if (results.music.isNotEmpty()) {
            item { SectionLabel("Music") }
            items(results.music) { t -> TrackRow(t) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

// ------------------------------------------------------------------ Reels

@Composable
private fun ReelsTab(vm: AppViewModel, lib: Library) {
    val reels = lib.reels
    if (reels.isEmpty()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) { Empty("No reels", "Saved reels and reels you watched appear here.") }
        return
    }
    val pager = rememberPagerState { reels.size }
    val ctx = LocalContext.current
    VerticalPager(state = pager, beyondViewportPageCount = 0, modifier = Modifier.fillMaxSize().background(Color.Black), key = { reels[it].url }) { i ->
        val p = reels[i]
        Box(Modifier.fillMaxSize()) {
            FitEmbed(p, Modifier.fillMaxSize().statusBarsPadding().padding(bottom = 110.dp)) { vm.push(Route.InstaWeb(it, p.ownerUsername ?: "Reel")) }
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.9f))))
                    .padding(start = 14.dp, end = 64.dp, top = 24.dp, bottom = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.ownerUsername ?: "?", 30.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(p.ownerUsername ?: "Reel", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(p.caption.replace('\n', ' '), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, color = Ag.text)
                Text("${i + 1} / ${reels.size}" + (if (p.timeMs != null) " · saved ${Fmt.day(p.timeMs)}" else ""), color = Ag.muted, fontSize = 11.sp)
            }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { vm.push(Route.Posts("Reels", reels, i)) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Details", tint = Color.White) }
                IconButton(onClick = { share(ctx, p.url) }) { Icon(Icons.Outlined.Share, "Share", tint = Color.White) }
            }
        }
    }
}

// ------------------------------------------------------------------ Music

@Composable
private fun MusicTab(lib: Library) {
    val music = lib.export.music
    var open by remember { mutableStateOf<Track?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Saved music", null, subtitle = "${music.size} tracks")
        if (music.isEmpty()) Empty("No saved music", "Audio you saved on Instagram appears here.")
        LazyColumn(Modifier.fillMaxSize()) {
            items(music) { t -> TrackRow(t) { open = t } }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    open?.let { t -> TrackSheet(t) { open = null } }
}

@Composable
fun TrackRow(t: Track, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val (a, b) = Ag.tint(t.title + t.artist)
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.MusicNote, null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist.ifBlank { "Unknown artist" }, color = Ag.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (t.timeMs != null) Text(Fmt.day(t.timeMs), color = Ag.faint, fontSize = 11.sp)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TrackSheet(t: Track, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val q = java.net.URLEncoder.encode("${t.title} ${t.artist}".trim(), "UTF-8")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ag.raised) {
        Column(Modifier.fillMaxWidth().padding(bottom = 28.dp)) {
            Text(t.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 20.dp))
            Text(t.artist, color = Ag.muted, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(4.dp))
            Text("The export lists the track but not the audio. Listen on:", color = Ag.faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            listOf(
                "YouTube Music" to "https://music.youtube.com/search?q=$q",
                "Spotify" to "https://open.spotify.com/search/$q",
                "YouTube" to "https://www.youtube.com/results?search_query=$q",
            ).forEach { (name, url) ->
                Text(name, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickable { onDismiss(); Web.openExternal(ctx, url) }.padding(horizontal = 20.dp, vertical = 14.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ Profile

@Composable
private fun ProfileTab(vm: AppViewModel, lib: Library) {
    val p = lib.export.profile
    val photo = rememberVaultImage(vm.store.vault, p.photo?.path?.let { lib.media[it] }, 360)
    var section by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(p.username ?: lib.me ?: "You", fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f), maxLines = 1)
            BarIcon(Icons.Outlined.Menu, "Settings") { vm.push(Route.Settings) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable(enabled = lib.export.stories.isNotEmpty()) { vm.push(Route.Stories(0)) }) {
                        Avatar(p.username ?: "you", 88.dp, photo, ring = lib.export.stories.isNotEmpty())
                    }
                    Spacer(Modifier.width(16.dp))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat(lib.saved.size, "saved") { section = 0 }
                        Stat(lib.threads.size, "chats") { vm.push(Route.Inbox) }
                        val fi = lib.export.peopleLists.indexOfFirst { it.file.endsWith("following.html") }
                        Stat(lib.following?.people?.size ?: 0, "following") { if (fi >= 0) vm.push(Route.People(fi)) }
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (!p.name.isNullOrBlank()) Text(p.name!!, fontWeight = FontWeight.SemiBold)
                    if (!p.bio.isNullOrBlank()) Text(p.bio!!, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Your activity", Modifier.weight(1f)) { vm.push(Route.Activity) }
                        PillButton("Settings", Modifier.weight(1f)) { vm.push(Route.Settings) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TabRow(
                    selectedTabIndex = section, containerColor = Ag.bg, contentColor = Ag.text,
                    indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[section]), color = Ag.text, height = 1.dp) },
                    divider = { HorizontalDivider(color = Ag.line, thickness = 0.5.dp) },
                ) {
                    listOf(Icons.Outlined.GridOn to "Saved", Icons.Outlined.CollectionsBookmark to "Collections", Icons.Outlined.AutoStories to "Stories")
                        .forEachIndexed { i, (icon, label) ->
                            Tab(selected = section == i, onClick = { section = i }, icon = { Icon(icon, label, tint = if (section == i) Ag.text else Ag.faint) })
                        }
                }
            }
            when (section) {
                0 -> {
                    if (lib.saved.isEmpty()) item { Empty("No saved posts", "") }
                    items(lib.saved.chunked(3)) { row ->
                        TileRow(row, 3) { x -> vm.push(Route.Posts("Saved", lib.saved, lib.saved.indexOf(x))) }
                        Spacer(Modifier.height(2.dp))
                    }
                }
                1 -> {
                    if (lib.export.collections.isEmpty()) item { Empty("No collections", "") }
                    items(lib.export.collections.chunked(2)) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (c in 0 until 2) Box(Modifier.weight(1f)) {
                                row.getOrNull(c)?.let { col ->
                                    val posts = col.itemUrls.map(lib::post)
                                    Column(Modifier.clickable { vm.push(Route.Grid(col.name, posts)) }) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))) {
                                            Column { posts.take(4).chunked(2).forEach { r -> Row(Modifier.weight(1f)) { r.forEach { Box(Modifier.weight(1f)) { PostTileMini(it) } } } } }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(col.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text("${posts.size} posts", color = Ag.muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val stories = lib.export.stories
                    if (stories.isEmpty()) item { Empty("No stories", "") }
                    itemsIndexed(stories.chunked(3)) { r, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0 until 3) Box(Modifier.weight(1f).aspectRatio(0.5625f)) {
                                row.getOrNull(c)?.let { s ->
                                    val idx = r * 3 + c
                                    val name = s.media?.path?.let { lib.media[it] }
                                    val img = rememberVaultImage(vm.store.vault, name, 420, if (s.media?.kind == MediaKind.VIDEO) extOf(s.media!!.path) else null)
                                    Box(Modifier.fillMaxSize().background(Ag.raised).clickable { vm.push(Route.Stories(idx)) }) {
                                        if (img != null) androidx.compose.foundation.Image(img, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                                        Text(Fmt.day(s.timeMs, s.dateText), fontSize = 10.sp, color = Color.White, modifier = Modifier.align(Alignment.TopStart)
                                            .padding(4.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 4.dp))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PostTileMini(p: PostRef) {
    val (a, b) = Ag.tint(p.ownerUsername ?: p.url)
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(a, b))).padding(4.dp)) {
        Text(p.caption.replace('\n', ' '), color = Color.White, fontSize = 8.sp, lineHeight = 10.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Stat(n: Int, label: String, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Fmt.count(n), fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(label, fontSize = 13.sp)
    }
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Ag.raised).clickable(onClick = onClick).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}
