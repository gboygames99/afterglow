package com.afterglow.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.data.Library
import com.afterglow.app.media.VaultAudio
import com.afterglow.app.media.VaultVideo
import com.afterglow.app.media.extOf
import com.afterglow.app.media.rememberVaultImage
import com.afterglow.app.web.Web
import com.afterglow.core.ChatThread
import com.afterglow.core.Links
import com.afterglow.core.MediaKind
import com.afterglow.core.Message
import kotlinx.coroutines.launch

// ------------------------------------------------------------------ Inbox

@Composable
fun InboxScreen(vm: AppViewModel, lib: Library) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var q by rememberSaveable { mutableStateOf("") }
    val list = if (tab == 0) lib.threads else lib.requests
    val shown = remember(list, q) {
        if (q.isBlank()) list else { val f = Search.fold(q); list.filter { Search.fold(it.title).contains(f) || it.participants.any { p -> Search.fold(p).contains(f) } } }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(lib.export.profile.username ?: "Messages", onBack = { vm.pop() })
        TextField(
            value = q, onValueChange = { q = it }, singleLine = true,
            placeholder = { Text("Search") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            shape = RoundedCornerShape(12.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Ag.raised, unfocusedContainerColor = Ag.raised,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        )
        TabRow(
            selectedTabIndex = tab, containerColor = Ag.bg, contentColor = Ag.text,
            indicator = { pos -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(pos[tab]), color = Ag.text, height = 1.dp) },
            divider = { HorizontalDivider(color = Ag.line, thickness = 0.5.dp) },
        ) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Chats", fontWeight = FontWeight.SemiBold) })
            Tab(tab == 1, { tab = 1 }, text = { Text("Requests (${lib.requests.size})", fontWeight = FontWeight.SemiBold) })
        }
        if (shown.isEmpty()) Empty(if (q.isBlank()) "No chats" else "No matches", if (q.isBlank()) "Nothing here in your export." else "")
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { t -> ThreadRow(t, lib.me) { vm.push(Route.Thread(t.id)) } }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ThreadRow(t: ChatThread, me: String?, onClick: () -> Unit) {
    val last = t.messages.lastOrNull { !it.isEmpty } ?: t.messages.lastOrNull()
    val preview = last?.let { m ->
        val who = if (m.sender == me) "You: " else if (t.participants.size > 2) "${m.sender.substringBefore(' ')}: " else ""
        who + summary(m)
    }.orEmpty()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(t.title, 54.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text(preview, color = Ag.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (t.lastTimeMs != null) Text(" · ${Fmt.ago(t.lastTimeMs)}", color = Ag.muted, fontSize = 13.sp, maxLines = 1)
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
    else -> "Shared content"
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
    var q by rememberSaveable { mutableStateOf("") }
    val hits = remember(q) { if (q.length < 2) emptyList() else { val f = Search.fold(q); msgs.indices.filter { Search.fold(msgs[it].text).contains(f) }.reversed() } }
    var hitPos by rememberSaveable { mutableIntStateOf(0) }
    var focus by rememberSaveable { mutableStateOf(r.focusIndex) }

    // reverseLayout: item 0 is the newest message, at the bottom.
    fun itemIndexOf(msgIndex: Int) = msgs.size - 1 - msgIndex
    LaunchedEffect(Unit) { r.focusIndex?.let { state.scrollToItem(itemIndexOf(it), -200) } }
    LaunchedEffect(hits, hitPos) { hits.getOrNull(hitPos)?.let { focus = it; state.animateScrollToItem(itemIndexOf(it), -200) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (searching) {
            Row(Modifier.fillMaxWidth().background(Ag.bg).padding(top = 32.dp, start = 4.dp, end = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { searching = false; q = ""; focus = null }) { Icon(Icons.Filled.Close, "Close search") }
                TextField(
                    value = q, onValueChange = { q = it; hitPos = 0 }, singleLine = true, placeholder = { Text("Search in chat") },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Ag.raised, unfocusedContainerColor = Ag.raised,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
                )
                Text(if (hits.isEmpty()) "0" else "${hitPos + 1}/${hits.size}", color = Ag.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
                IconButton(onClick = { if (hitPos + 1 < hits.size) hitPos++ }) { Icon(Icons.Filled.KeyboardArrowUp, "Older") }
                IconButton(onClick = { if (hitPos > 0) hitPos-- }) { Icon(Icons.Filled.KeyboardArrowDown, "Newer") }
            }
            HorizontalDivider(color = Ag.line, thickness = 0.5.dp)
        } else {
            TopBar(t.title, onBack = { vm.pop() }, subtitle = if (group) "${t.participants.size} people" else if (t.isRequest) "Message request" else null) {
                BarIcon(Icons.Outlined.Search, "Search in chat") { searching = true }
            }
        }
        LazyColumn(state = state, reverseLayout = true, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 10.dp)) {
            items(count = msgs.size, key = { it }) { item ->
                val i = msgs.size - 1 - item
                val m = msgs[i]
                val prev = msgs.getOrNull(i - 1)
                val next = msgs.getOrNull(i + 1)
                val mine = m.sender == me
                val sameAsPrev = prev != null && prev.sender == m.sender && closeInTime(prev, m)
                val sameAsNext = next != null && next.sender == m.sender && closeInTime(m, next)
                Column {
                    if (prev == null || !closeInTime(prev, m, 60 * 60 * 1000L)) {
                        Text(Fmt.separator(m.timeMs, m.dateText), color = Ag.faint, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
                    }
                    if (group && !mine && !sameAsPrev) {
                        Text(m.sender, color = Ag.faint, fontSize = 11.sp, modifier = Modifier.padding(start = 58.dp, top = 6.dp, bottom = 2.dp))
                    }
                    MessageRow(vm, lib, m, mine, showAvatar = !mine && !sameAsNext, tight = sameAsNext, highlighted = focus == i)
                }
            }
            item(key = "start") {
                Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(t.title, 88.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(t.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("${msgs.size} messages in your export", color = Ag.muted, fontSize = 13.sp)
                    if (t.participants.isNotEmpty()) Text(t.participants.joinToString(", "), color = Ag.faint, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                }
            }
        }
        // Read-only footer in place of the composer.
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(0.5.dp, Ag.line, RoundedCornerShape(24.dp))
                .clickable { scope.launch { state.animateScrollToItem(0) } }.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text("Archived chat · read only", color = Ag.faint, fontSize = 14.sp)
            }
        }
    }
}

private fun closeInTime(a: Message, b: Message, window: Long = 2 * 60 * 1000L): Boolean {
    val x = a.timeMs; val y = b.timeMs
    if (x == null || y == null) return a.dateText == b.dateText
    return kotlin.math.abs(y - x) <= window
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(vm: AppViewModel, lib: Library, m: Message, mine: Boolean, showAvatar: Boolean, tight: Boolean, highlighted: Boolean) {
    val ctx = LocalContext.current
    val r = 20.dp; val s = 5.dp
    val shape: Shape = if (mine) RoundedCornerShape(r, r, if (tight) s else r, r) else RoundedCornerShape(r, r, r, if (tight) s else r)
    Row(
        Modifier.fillMaxWidth().background(if (highlighted) Ag.rose.copy(alpha = 0.12f) else Color.Transparent)
            .padding(start = 12.dp, end = 12.dp, top = if (tight) 1.dp else 1.dp, bottom = if (tight) 1.dp else 6.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!mine) {
            Box(Modifier.width(36.dp)) { if (showAvatar) Avatar(m.sender, 28.dp) }
            Spacer(Modifier.width(6.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start, modifier = Modifier.widthIn(max = 290.dp)) {
            m.media.forEach { media ->
                val name = lib.media[media.path]
                when {
                    name == null -> MissingMedia()
                    media.kind == MediaKind.IMAGE -> {
                        val img = rememberVaultImage(vm.store.vault, name, 900)
                        Box(Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(18.dp)).background(Ag.raised)
                            .clickable {
                                val all = lib.threadById.values.firstOrNull { it.messages.contains(m) }?.messages
                                    ?.flatMap { it.media }?.filter { it.kind == MediaKind.IMAGE }?.map { it.path } ?: listOf(media.path)
                                vm.push(Route.Photos(all, all.indexOf(media.path).coerceAtLeast(0)))
                            }) {
                            if (img != null) Image(img, null, Modifier.widthIn(max = 240.dp).heightIn(max = 320.dp), contentScale = ContentScale.Fit)
                            else Box(Modifier.size(200.dp, 240.dp))
                        }
                    }
                    media.kind == MediaKind.AUDIO -> Box(Modifier.padding(vertical = 2.dp).clip(shape).background(if (mine) Ag.rose.copy(alpha = 0.85f) else Ag.theirBubble)) {
                        VaultAudio(vm.store.vault, name, extOf(media.path), Color.White)
                    }
                    media.kind == MediaKind.VIDEO -> {
                        var play by remember { mutableStateOf(false) }
                        Box(Modifier.padding(vertical = 2.dp).size(220.dp, 300.dp).clip(RoundedCornerShape(18.dp)).background(Ag.raised).clickable { play = !play }) {
                            VaultVideo(vm.store.vault, name, extOf(media.path), Modifier.fillMaxSize(), paused = !play)
                            if (!play) Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(48.dp))
                        }
                    }
                }
            }
            if (m.text.isNotBlank()) {
                Box(
                    Modifier.padding(vertical = 1.dp).clip(shape)
                        .then(if (mine) Modifier.background(Ag.myBubble) else Modifier.background(Ag.theirBubble))
                        .combinedClickable(onClick = {
                            val url = m.links.firstOrNull()
                            if (url != null) openLink(vm, ctx, url)
                        }, onLongClick = { copy(ctx, m.text); vm.toast.value = "Copied" })
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) { Text(m.text, fontSize = 15.sp, lineHeight = 20.sp, color = Color.White) }
            }
            m.preview?.let { pv ->
                val url = pv.url ?: m.links.firstOrNull()
                Column(
                    Modifier.padding(vertical = 2.dp).width(250.dp).clip(RoundedCornerShape(16.dp)).background(Ag.raised)
                        .clickable(enabled = url != null) { url?.let { openLink(vm, ctx, it) } }.padding(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Link, null, tint = Ag.muted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(url?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() }.orEmpty(), color = Ag.muted, fontSize = 12.sp, maxLines = 1)
                    }
                    if (pv.text.isNotBlank()) Text(pv.text, fontSize = 13.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            if (m.text.isBlank() && m.preview == null && m.media.isEmpty() && m.links.isNotEmpty()) {
                Box(Modifier.clip(shape).background(Ag.raised).clickable { openLink(vm, ctx, m.links.first()) }.padding(12.dp)) {
                    Text(m.links.first(), color = Ag.link, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (m.isEmpty) {
                Box(Modifier.clip(shape).border(0.5.dp, Ag.line, shape).padding(horizontal = 14.dp, vertical = 9.dp)) {
                    Text("Shared content · not included in export", color = Ag.faint, fontSize = 13.sp, fontStyle = FontStyle.Italic)
                }
            }
            if (m.reactions.isNotEmpty()) {
                Box(Modifier.offset(y = (-4).dp).clip(RoundedCornerShape(12.dp)).background(Ag.raised).border(1.5.dp, Ag.bg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)) {
                    Text(m.reactions.joinToString(" ") { reactionEmoji(it) }, fontSize = 12.sp)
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

@Composable
private fun MissingMedia() {
    Box(Modifier.padding(vertical = 2.dp).clip(RoundedCornerShape(16.dp)).border(0.5.dp, Ag.line, RoundedCornerShape(16.dp)).padding(12.dp)) {
        Text("Media not in export", color = Ag.faint, fontSize = 12.sp)
    }
}

/** Instagram post/reel links open in the in-app viewer (embed); other links open in the browser. */
fun openLink(vm: AppViewModel, ctx: android.content.Context, url: String) {
    val code = Links.shortcode(url)
    if (code != null) {
        val p = com.afterglow.core.PostRef(Links.canonical(url), code, Links.kind(url))
        vm.push(Route.Posts("Shared post", listOf(p), 0))
    } else if (Web.isInstagram(url)) vm.push(Route.InstaWeb(url, "Instagram"))
    else Web.openExternal(ctx, url)
}
