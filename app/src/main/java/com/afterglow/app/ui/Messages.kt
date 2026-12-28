package com.afterglow.app.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.afterglow.app.data.Library
import com.afterglow.app.data.MediaInfo
import com.afterglow.app.media.VaultAudio
import com.afterglow.app.media.VaultImage
import com.afterglow.app.media.VaultVideo
import com.afterglow.app.media.extOf
import com.afterglow.app.web.Web
import com.afterglow.core.ChatThread
import com.afterglow.core.Links
import com.afterglow.core.MediaKind
import com.afterglow.core.Message
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Inbox

@Composable
fun InboxScreen(vm: AppViewModel, lib: Library) {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val base = when (filter) { 1 -> lib.requests; 2 -> lib.threads.filter { it.participants.size > 2 }; else -> lib.threads }
    val shown = remember(base, q) {
        if (q.isBlank()) base else { val f = Search.fold(q); base.filter { Search.fold(it.title).contains(f) || it.participants.any { p -> Search.fold(p).contains(f) } } }
    }
    val list = rememberLazyListState()
    ScrollToTopOnReselect(vm, Tab.Messages, list)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lib.export.profile.username ?: "Messages", style = Ag.title, color = Ag.text, maxLines = 1, modifier = Modifier.weight(1f))
        }
        SearchField(q, { q = it }, "Search chats", Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Chip("All chats", filter == 0) { filter = 0 } }
            item { Chip("Requests · ${lib.requests.size}", filter == 1) { filter = 1 } }
            item { Chip("Groups", filter == 2) { filter = 2 } }
        }
        Box(Modifier.weight(1f)) {
            if (shown.isEmpty()) Empty(if (q.isBlank()) "Nothing here" else "No matches", if (q.isBlank()) "" else "Try a different name.")
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().testTag("inbox"), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(shown, key = { it.id }) { t -> ThreadRow(t, lib.me) { vm.push(Route.Thread(t.id)) } }
            }
            FastScroller(list, Modifier.align(Alignment.TopEnd), minItems = 25) { i -> shown.getOrNull(i)?.let { monthShortOf(it.lastTimeMs) } }
        }
    }
}

@Composable
private fun ThreadRow(t: ChatThread, me: String?, onClick: () -> Unit) {
    val preview = remember(t, me) {
        val last = t.messages.lastOrNull { !it.isEmpty } ?: t.messages.lastOrNull()
        last?.let { m ->
            val who = if (m.sender == me) "You: " else if (t.participants.size > 2) "${m.sender.substringBefore(' ')}: " else ""
            who + summary(m)
        }.orEmpty()
    }
    Row(Modifier.fillMaxWidth().pressable(scaleDown = 0.985f, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(t.title, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = Ag.body, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(preview, style = Ag.small, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (t.lastTimeMs != null) Text(" · ${Fmt.ago(t.lastTimeMs)}", style = Ag.small, color = Ag.muted, maxLines = 1)
            }
        }
    }
}

private fun summary(m: Message): String = when {
    m.text.isNotBlank() -> m.text.replace('\n', ' ')
    m.media.any { it.kind == MediaKind.AUDIO } -> "Voice message"
    m.media.any { it.kind == MediaKind.VIDEO } -> "Sent a video"
    m.media.isNotEmpty() -> "Sent a photo"
    m.preview != null -> m.preview!!.text.ifBlank { "Shared a link" }
    m.links.isNotEmpty() -> "Shared a link"
    else -> "Shared a post"
}

// ------------------------------------------------------------------ Thread

@Composable
fun ThreadScreen(vm: AppViewModel, lib: Library, r: Route.Thread) {
    val t = lib.threadById[r.id] ?: run { Empty("Chat not found", ""); return }
    val me = lib.me
    val msgs = t.messages
    val group = t.participants.size > 2
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var searching by rememberSaveable { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var q by rememberSaveable { mutableStateOf("") }
    val hits = remember(q) { if (q.length < 2) emptyList() else { val f = Search.fold(q); msgs.indices.filter { Search.fold(msgs[it].text).contains(f) }.reversed() } }
    var hitPos by rememberSaveable { mutableIntStateOf(0) }
    var focus by rememberSaveable { mutableStateOf(r.focusIndex) }
    val photos = remember(t) { lib.chatPhotos(t) }

    // reverseLayout: item 0 is the newest message, at the bottom.
    fun itemOf(msgIndex: Int) = msgs.size - 1 - msgIndex
    LaunchedEffect(Unit) { r.focusIndex?.let { state.scrollToItem(itemOf(it), -300) } }
    LaunchedEffect(hits, hitPos) { hits.getOrNull(hitPos)?.let { focus = it; state.scrollToItem(itemOf(it), -300) } }
    val showJump by remember { derivedStateOf { state.firstVisibleItemIndex > 15 } }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (searching) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.Rounded.Close, "Close search") { searching = false; q = ""; focus = null }
                SearchField(q, { q = it; hitPos = 0 }, "Search in chat", Modifier.weight(1f))
                Text(if (hits.isEmpty()) "0" else "${hitPos + 1}/${hits.size}", style = Ag.micro, color = Ag.muted, modifier = Modifier.padding(horizontal = 6.dp))
                IconBtn(Icons.Rounded.KeyboardArrowUp, "Older match") { if (hitPos + 1 < hits.size) hitPos++ }
                IconBtn(Icons.Rounded.KeyboardArrowDown, "Newer match") { if (hitPos > 0) hitPos-- }
            }
        } else {
            val since = msgs.firstOrNull { it.timeMs != null }?.timeMs
            TopBar(
                t.title, onBack = { vm.pop() },
                subtitle = listOfNotNull(if (t.isRequest) "Message request" else null, "${Fmt.count(msgs.size)} messages", since?.let { "since " + monthShortOf(it) }).joinToString(" · "),
                leading = { Avatar(t.title, 36.dp) },
            ) {
                IconBtn(Icons.Rounded.Search, "Search in chat") { searching = true }
                IconBtn(Icons.Outlined.Info, "Chat details") { info = true }
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                state = state, reverseLayout = true, modifier = Modifier.fillMaxSize().testTag("thread"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp),
            ) {
                items(count = msgs.size, key = { it }, contentType = { item ->
                    val m = msgs[msgs.size - 1 - item]
                    when { m.media.isNotEmpty() -> 2; m.preview != null -> 3; else -> 1 }
                }) { item ->
                    val i = msgs.size - 1 - item
                    val m = msgs[i]
                    val prev = msgs.getOrNull(i - 1)
                    val next = msgs.getOrNull(i + 1)
                    val mine = m.sender == me
                    val newBlock = prev == null || !closeInTime(prev, m, 60 * 60 * 1000L)
                    val sameAsPrev = !newBlock && prev!!.sender == m.sender && closeInTime(prev, m)
                    val sameAsNext = next != null && next.sender == m.sender && closeInTime(m, next)
                    Column {
                        if (newBlock) {
                            Text(Fmt.separator(m.timeMs, m.dateText), style = Ag.micro, color = Ag.faint, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp))
                        }
                        if (group && !mine && !sameAsPrev) {
                            Text(m.sender, style = Ag.micro, color = Ag.faint, modifier = Modifier.padding(start = 60.dp, top = 6.dp, bottom = 2.dp))
                        }
                        MessageRow(vm, lib, t, photos, m, mine, showAvatar = !mine && !sameAsNext, joinedAbove = sameAsPrev, joinedBelow = sameAsNext, highlighted = focus == i)
                    }
                }
                item(key = "start") {
                    Column(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(t.title, 92.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(t.title, style = Ag.title, color = Ag.text, textAlign = TextAlign.Center)
                        Text("${Fmt.count(msgs.size)} messages in your export", style = Ag.small, color = Ag.muted)
                        if (group) Text(t.participants.joinToString(", "), style = Ag.micro, color = Ag.faint, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp))
                    }
                }
            }
            FastScroller(state, Modifier.align(Alignment.TopEnd), reverse = true, minItems = 60) { item ->
                msgs.getOrNull(msgs.size - 1 - item)?.let { m -> m.timeMs?.let { Fmt.day(it) } ?: m.dateText.take(16) } ?: "Start"
            }
            androidx.compose.animation.AnimatedVisibility(showJump, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), enter = fadeIn() + scaleIn(initialScale = 0.8f), exit = fadeOut() + scaleOut(targetScale = 0.8f)) {
                Box(
                    Modifier.size(42.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(Ag.s3)
                        .clickable { scope.launch { if (state.firstVisibleItemIndex > 40) state.scrollToItem(20); state.animateScrollToItem(0) } }.testTag("jumpLatest"),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.KeyboardDoubleArrowDown, "Latest messages", tint = Ag.text) }
            }
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Box(Modifier.fillMaxWidth().height(44.dp).glass(RoundedCornerShape(22.dp)).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
                Text("Archived chat · read only", style = Ag.small, color = Ag.faint)
            }
        }
    }
    androidx.activity.compose.BackHandler(enabled = info) { info = false }
    androidx.activity.compose.BackHandler(enabled = searching && !info) { searching = false; q = ""; focus = null }
    var pickDate by remember { mutableStateOf(false) }
    if (info) ChatInfo(vm, lib, t, photos, onJumpStart = { info = false; scope.launch { state.scrollToItem(msgs.size) } }, onPickDate = { info = false; pickDate = true }) { info = false }
    if (pickDate) ChatDatePicker(t, onPick = { d ->
        pickDate = false
        val i = com.afterglow.core.Rewind.indexOnOrAfter(t, d)
        focus = i
        scope.launch { state.scrollToItem(itemOf(i), -300) }
    }) { pickDate = false }
}

private fun closeInTime(a: Message, b: Message, window: Long = 3 * 60 * 1000L): Boolean {
    val x = a.timeMs; val y = b.timeMs
    if (x == null || y == null) return a.dateText == b.dateText
    return kotlin.math.abs(y - x) <= window
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(
    vm: AppViewModel, lib: Library, t: ChatThread, photos: List<String>, m: Message, mine: Boolean,
    showAvatar: Boolean, joinedAbove: Boolean, joinedBelow: Boolean, highlighted: Boolean,
) {
    val ctx = LocalContext.current
    val big = 20.dp; val small = 5.dp
    val shape: Shape = if (mine) RoundedCornerShape(big, if (joinedAbove) small else big, if (joinedBelow) small else big, big)
    else RoundedCornerShape(if (joinedAbove) small else big, big, big, if (joinedBelow) small else big)
    Row(
        Modifier.fillMaxWidth().background(if (highlighted) Ag.ember.copy(alpha = 0.12f) else Color.Transparent)
            .padding(start = 10.dp, end = 12.dp, top = 1.dp, bottom = if (joinedBelow) 1.dp else 5.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.width(36.dp)) { if (showAvatar) Avatar(m.sender, 30.dp) }
            Spacer(Modifier.width(6.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            m.media.forEach { media ->
                val info = lib.media[media.path]
                when {
                    info == null -> Missing(shape)
                    media.kind == MediaKind.IMAGE -> ChatPhoto(info, Modifier.padding(vertical = 1.dp)) {
                        vm.push(Route.Photos(photos, photos.indexOf(media.path).coerceAtLeast(0)))
                    }
                    media.kind == MediaKind.AUDIO -> Box(Modifier.padding(vertical = 1.dp).clip(shape).then(if (mine) Modifier.background(Ag.myBubble) else Modifier.background(Ag.theirBubble))) {
                        VaultAudio(vm.store.vault, info.vault, extOf(media.path), Color.White)
                    }
                    else -> ChatVideo(vm, info, extOf(media.path))
                }
            }
            if (m.text.isNotBlank()) {
                Box(
                    Modifier.padding(vertical = 1.dp).clip(shape)
                        .then(if (mine) Modifier.background(Ag.myBubble) else Modifier.background(Ag.theirBubble))
                        .combinedClickable(
                            onClick = { m.links.firstOrNull()?.let { openLink(vm, ctx, it) } },
                            onLongClick = { copy(ctx, m.text); vm.toast.value = "Copied" },
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) { Text(m.text, style = Ag.body, color = Color.White) }
            }
            m.preview?.let { pv ->
                val url = pv.url ?: m.links.firstOrNull()
                Column(
                    Modifier.padding(vertical = 2.dp).width(250.dp).clip(RoundedCornerShape(16.dp)).background(Ag.s2)
                        .pressable(scaleDown = 0.98f) { url?.let { openLink(vm, ctx, it) } }.padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Link, null, tint = Ag.muted, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(url?.let { runCatching { android.net.Uri.parse(it).host?.removePrefix("www.") }.getOrNull() }.orEmpty(), style = Ag.micro, color = Ag.muted, maxLines = 1)
                    }
                    if (pv.text.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(pv.text, style = Ag.small, color = Ag.text, maxLines = 4, overflow = TextOverflow.Ellipsis) }
                }
            }
            if (m.text.isBlank() && m.preview == null && m.media.isEmpty() && m.links.isNotEmpty()) {
                Box(Modifier.clip(shape).background(Ag.s2).pressable(scaleDown = 0.98f) { openLink(vm, ctx, m.links.first()) }.padding(12.dp)) {
                    Text(m.links.first(), style = Ag.small, color = Ag.link, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (m.isEmpty) {
                Box(Modifier.clip(shape).border(0.5.dp, Ag.line, shape).padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Text("Shared a post · not included in export", style = Ag.small.copy(fontStyle = FontStyle.Italic), color = Ag.faint)
                }
            }
            if (m.reactions.isNotEmpty()) {
                Box(Modifier.offset(y = (-6).dp).padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).background(Ag.s3)
                    .border(2.dp, Ag.bg, RoundedCornerShape(12.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text(m.reactions.joinToString("") { reactionEmoji(it) }, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Photo bubble: its box has the photo's exact shape from the start, so nothing jumps when it decodes. */
@Composable
private fun ChatPhoto(info: MediaInfo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val aspect = if (info.aspect > 0f) info.aspect.coerceIn(0.45f, 2.2f) else 0.8f
    val w = if (aspect >= 1f) 250.dp else (250 * aspect).coerceAtLeast(150f).dp
    Box(modifier.width(w).aspectRatio(aspect).clip(RoundedCornerShape(18.dp)).shimmer().pressable(scaleDown = 0.98f, onClick = onClick)) {
        AsyncImage(VaultImage(info.vault), "Photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun ChatVideo(vm: AppViewModel, info: MediaInfo, ext: String) {
    var play by remember { mutableStateOf(false) }
    val aspect = if (info.aspect > 0f) info.aspect.coerceIn(0.5f, 2f) else 0.5625f
    val w = if (aspect >= 1f) 250.dp else (250 * aspect).coerceAtLeast(150f).dp
    Box(Modifier.padding(vertical = 1.dp).width(w).aspectRatio(aspect).glass(RoundedCornerShape(18.dp)).pressable(scaleDown = 0.98f) { play = !play }) {
        AsyncImage(com.afterglow.app.media.VaultFrame(info.vault, ext), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (play) VaultVideo(vm.store.vault, info.vault, ext, Modifier.fillMaxSize())
        else Box(Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
}

@Composable
private fun Missing(shape: Shape) {
    Box(Modifier.padding(vertical = 1.dp).clip(shape).border(0.5.dp, Ag.line, shape).padding(12.dp)) {
        Text("Media not in export", style = Ag.micro, color = Ag.faint)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatInfo(vm: AppViewModel, lib: Library, t: ChatThread, photos: List<String>, onJumpStart: () -> Unit, onPickDate: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ag.bgSolid) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(t.title, 72.dp)
                Spacer(Modifier.height(10.dp))
                Text(t.title, style = Ag.title, color = Ag.text)
                val first = t.messages.firstOrNull { it.timeMs != null }?.timeMs
                Text(listOfNotNull("${Fmt.count(t.messages.size)} messages", first?.let { "since " + Fmt.day(it) }).joinToString(" · "), style = Ag.small, color = Ag.muted)
                Spacer(Modifier.height(14.dp))
                PillButton("Jump to first message", onClick = onJumpStart)
            }
            Spacer(Modifier.height(16.dp))
            ChatStoryPanel(lib, t, onPickDate)
            if (t.participants.size > 2) {
                SectionHeader("People · ${t.participants.size}")
                t.participants.forEach { PersonRow(it, if (it == lib.me) "You" else null) {} }
            }
            if (photos.isNotEmpty()) {
                SectionHeader("Photos · ${photos.size}", if (photos.size > 24) "See all" else null) { onDismiss(); vm.push(Route.Photos(photos, 0)) }
                photos.take(24).chunked(4).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (c in 0 until 4) Box(Modifier.weight(1f).aspectRatio(1f)) {
                            row.getOrNull(c)?.let { path ->
                                lib.media[path]?.let { info ->
                                    Box(Modifier.fillMaxSize().shimmer().pressable { onDismiss(); vm.push(Route.Photos(photos, r * 4 + c)) }) {
                                        AsyncImage(VaultImage(info.vault), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** "❤️Mira Kale" → "❤️" (the export glues the emoji to the reactor's name). */
private fun reactionEmoji(s: String): String {
    val cps = s.codePoints().toArray()
    val end = cps.indexOfFirst { Character.isLetterOrDigit(it) }.let { if (it <= 0) cps.size else it }
    return String(cps, 0, end).trim().ifEmpty { "❤️" }
}

/** Instagram post/reel links open in the viewer; other links open in the browser. */
fun openLink(vm: AppViewModel, ctx: android.content.Context, url: String) {
    val code = Links.shortcode(url)
    if (code != null) {
        val canonical = Links.canonical(url)
        val p = vm.currentLibrary()?.allPosts?.get(canonical) ?: com.afterglow.core.PostRef(canonical, code, Links.kind(url))
        vm.push(Route.Viewer("Shared post", listOf(p), 0))
    } else if (Web.isInstagram(url)) vm.push(Route.InstaWeb(url, "Instagram"))
    else Web.openExternal(ctx, url)
}
