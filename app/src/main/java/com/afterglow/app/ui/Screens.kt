package com.afterglow.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.BuildConfig
import com.afterglow.app.data.Library
import com.afterglow.app.media.VaultVideo
import com.afterglow.app.media.extOf
import com.afterglow.app.media.rememberVaultImage
import com.afterglow.app.web.EmbedView
import com.afterglow.app.web.InstagramPage
import com.afterglow.app.web.Web
import com.afterglow.core.MediaKind
import kotlinx.coroutines.delay

// ------------------------------------------------------------------ Post detail pager

@Composable
fun PostPagerScreen(vm: AppViewModel, lib: Library, r: Route.Posts) {
    val posts = r.posts
    val pager = rememberPagerState(initialPage = r.start.coerceIn(0, (posts.size - 1).coerceAtLeast(0))) { posts.size }
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(r.title, onBack = { vm.pop() }, subtitle = if (posts.size > 1) "${pager.currentPage + 1} of ${posts.size} · swipe for more" else null)
        HorizontalPager(state = pager, beyondViewportPageCount = 0, modifier = Modifier.weight(1f), key = { posts[it].url }) { i ->
            val p = lib.allPosts[posts[i].url] ?: posts[i]
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.ownerUsername ?: "?", 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.ownerUsername ?: "Post", fontWeight = FontWeight.SemiBold)
                            if (p.ownerName != null) Text(p.ownerName!!, color = Ag.muted, fontSize = 12.sp)
                        }
                    }
                }
                item {
                    if (p.shortcode != null) EmbedView(p, Modifier.fillMaxWidth(), fitContent = true) { vm.push(Route.InstaWeb(it, p.ownerUsername ?: "Instagram")) }
                    else Empty("Can't show this one", "It isn't a post or reel link.")
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                        IconButton(onClick = { vm.push(Route.InstaWeb(p.url, p.ownerUsername ?: "Post")) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open on Instagram") }
                        IconButton(onClick = { share(ctx, p.url) }) { Icon(Icons.Outlined.Share, "Share") }
                        IconButton(onClick = { copy(ctx, p.url); vm.toast.value = "Link copied" }) { Icon(Icons.Outlined.ContentCopy, "Copy link") }
                        if (p.ownerUsername != null) IconButton(onClick = { vm.push(Route.InstaWeb(profileUrl(p.ownerUsername!!), p.ownerUsername!!)) }) {
                            Icon(Icons.Outlined.Person, "View account")
                        }
                    }
                    Caption(p.ownerUsername, p.caption, lines = 6, modifier = Modifier.padding(horizontal = 14.dp))
                    if (p.hashtags.isNotEmpty()) Text(p.hashtags.joinToString(" "), color = Ag.link, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                    val where = buildList {
                        if (lib.export.savedPosts.any { it.url == p.url }) add("Saved")
                        lib.export.collections.filter { p.url in it.itemUrls }.forEach { add("in ${it.name}") }
                        lib.export.history.filter { l -> l.posts.any { it.url == p.url } }.forEach { add(it.title) }
                    }
                    if (where.isNotEmpty()) Text(where.joinToString(" · "), color = Ag.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
                    if (p.timeMs != null || p.dateText.isNotEmpty()) Text(Fmt.full(p.timeMs, p.dateText), color = Ag.faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                    Spacer(Modifier.navigationBarsPadding().height(24.dp))
                }
            }
        }
    }
}

@Composable
fun GridScreen(vm: AppViewModel, lib: Library, r: Route.Grid) {
    Column(Modifier.fillMaxSize()) {
        TopBar(r.title, onBack = { vm.pop() }, subtitle = "${r.posts.size} posts")
        if (r.posts.isEmpty()) Empty("Nothing here", "")
        LazyColumn(Modifier.fillMaxSize()) {
            items(r.posts.chunked(3)) { row ->
                TileRow(row, 3) { p -> vm.push(Route.Posts(r.title, r.posts, r.posts.indexOf(p))) }
                Spacer(Modifier.height(2.dp))
            }
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

// ------------------------------------------------------------------ Stories

@Composable
fun StoryViewer(vm: AppViewModel, lib: Library, start: Int) {
    val stories = lib.export.stories
    if (stories.isEmpty()) { vm.pop(); return }
    var index by rememberSaveable { mutableIntStateOf(start.coerceIn(0, stories.size - 1)) }
    var progress by remember(index) { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val s = stories[index]
    val media = s.media
    val name = media?.path?.let { lib.media[it] }
    val isVideo = media?.kind == MediaKind.VIDEO
    val photo = rememberVaultImage(vm.store.vault, lib.export.profile.photo?.path?.let { lib.media[it] }, 120)
    fun next() { if (index < stories.size - 1) index++ else vm.pop() }
    fun prev() { if (index > 0) index-- }

    if (!isVideo) LaunchedEffect(index, held) {
        val total = 5000L; val step = 50L
        while (progress < 1f) { if (!held) progress += step.toFloat() / total; delay(step) }
        next()
    }
    Box(Modifier.fillMaxSize().background(Color.Black)
        .pointerInput(index) {
            detectTapGestures(
                onPress = { held = true; tryAwaitRelease(); held = false },
                onTap = { o -> if (o.x < size.width / 3f) prev() else next() },
            )
        }) {
        when {
            name == null -> FillCenter { Text("This story's media isn't in the export", color = Ag.muted) }
            isVideo -> VaultVideo(vm.store.vault, name, extOf(media!!.path), Modifier.fillMaxSize(), loop = false, paused = held,
                onProgress = { progress = it }, onEnd = { next() })
            else -> {
                val img = rememberVaultImage(vm.store.vault, name, 2048)
                if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
            .statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                stories.indices.forEach { i ->
                    LinearProgressIndicator(
                        progress = { if (i < index) 1f else if (i == index) progress else 0f },
                        modifier = Modifier.weight(1f).height(2.dp), color = Color.White, trackColor = Color.White.copy(alpha = 0.35f),
                        strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
                    )
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(lib.export.profile.username ?: "you", 32.dp, photo)
                Spacer(Modifier.width(8.dp))
                Text(lib.export.profile.username ?: "Your story", fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.width(8.dp))
                Text(Fmt.full(s.timeMs, s.dateText), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.pop() }) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
            }
        }
        if (s.caption.isNotBlank()) {
            Text(s.caption, color = Color.White, fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                .padding(24.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 8.dp))
        }
    }
}

// ------------------------------------------------------------------ Photo viewer

@Composable
fun PhotoViewer(vm: AppViewModel, lib: Library, r: Route.Photos) {
    val pager = rememberPagerState(initialPage = r.start) { r.paths.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { i ->
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            val t = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 5f)
                offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
            }
            val img = rememberVaultImage(vm.store.vault, lib.media[r.paths[i]], 2560)
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; offset = androidx.compose.ui.geometry.Offset.Zero }) }
                .transformable(t, canPan = { scale > 1f }), contentAlignment = Alignment.Center) {
                if (img != null) Image(img, null, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                }, contentScale = ContentScale.Fit)
            }
        }
        Row(Modifier.statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            if (r.paths.size > 1) Text("${pager.currentPage + 1} / ${r.paths.size}", color = Color.White)
        }
    }
}

// ------------------------------------------------------------------ Instagram web page

@Composable
fun InstaWebScreen(vm: AppViewModel, r: Route.InstaWeb) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(r.title, onBack = { vm.pop() }, subtitle = if (Web.signedIn()) "instagram.com · signed in" else "instagram.com") {
            BarIcon(Icons.AutoMirrored.Filled.OpenInNew, "Open in browser") { Web.openExternal(ctx, r.url) }
        }
        InstagramPage(r.url, Modifier.weight(1f).fillMaxWidth().navigationBarsPadding())
    }
}

@Composable
fun SignInScreen(vm: AppViewModel) {
    var signedIn by remember { mutableStateOf(Web.signedIn()) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Sign in to Instagram", onBack = { vm.pop() }, subtitle = if (signedIn) "Signed in — posts load with this account" else "Optional")
        Text(
            "This is Instagram's own sign-in page. Afterglow never sees or stores your password; Instagram's cookie stays in this app " +
                "so post embeds can load for that account. Sign out any time in Settings.",
            color = Ag.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        InstagramPage("https://www.instagram.com/accounts/login/", Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            val now = Web.signedIn()
            if (now && !signedIn) vm.toast.value = "Signed in"
            signedIn = now
        }
    }
}

// ------------------------------------------------------------------ Activity

@Composable
fun ActivityScreen(vm: AppViewModel, lib: Library) {
    val e = lib.export
    Column(Modifier.fillMaxSize()) {
        TopBar("Your activity", onBack = { vm.pop() })
        LazyColumn(Modifier.fillMaxSize()) {
            item { SectionLabel("Posts and videos") }
            if (e.likedPosts.isNotEmpty()) item { NavRow("Liked posts", "${e.likedPosts.size}") { vm.push(Route.Grid("Liked", e.likedPosts)) } }
            else item { NavRow("Liked posts", "Not in your export") {} }
            item { NavRow("Saved", "${e.savedPosts.size}") { vm.push(Route.Grid("Saved", lib.saved)) } }
            items(e.history) { l -> NavRow(l.title, "${l.posts.size}") { vm.push(Route.Grid(l.title, l.posts)) } }
            item { SectionLabel("Interactions") }
            item { NavRow("Comments", "${e.comments.size}") { vm.push(Route.Comments) } }
            item { NavRow("Profile searches", "${e.searches.size}") { vm.push(Route.Searches) } }
            if (e.peopleLists.isNotEmpty()) item { SectionLabel("Connections") }
            items(e.peopleLists.size) { i -> NavRow(e.peopleLists[i].title, "${e.peopleLists[i].people.size}") { vm.push(Route.People(i)) } }
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

@Composable
private fun NavRow(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = Ag.muted, fontSize = 14.sp)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Ag.faint)
    }
}

@Composable
fun PeopleScreen(vm: AppViewModel, lib: Library, listIndex: Int) {
    val l = lib.export.peopleLists.getOrNull(listIndex) ?: run { vm.pop(); return }
    Column(Modifier.fillMaxSize()) {
        TopBar(l.title, onBack = { vm.pop() }, subtitle = "${l.people.size} accounts")
        LazyColumn(Modifier.fillMaxSize()) {
            items(l.people) { p ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Route.InstaWeb(profileUrl(p.username), p.username)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.username, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.username, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(p.name, p.timeMs?.let { "since " + Fmt.day(it) }).joinToString(" · "), color = Ag.muted, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

@Composable
fun CommentsScreen(vm: AppViewModel, lib: Library) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Comments", onBack = { vm.pop() })
        if (lib.export.comments.isEmpty()) Empty("No comments", "")
        LazyColumn(Modifier.fillMaxSize()) {
            items(lib.export.comments) { c ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(c.text, fontSize = 15.sp)
                    Text(listOfNotNull(c.mediaOwner?.let { "on $it's post" }, Fmt.full(c.timeMs, c.dateText).ifBlank { null }).joinToString(" · "),
                        color = Ag.muted, fontSize = 12.sp)
                }
                HorizontalDivider(color = Ag.line, thickness = 0.5.dp)
            }
        }
    }
}

@Composable
fun SearchesScreen(vm: AppViewModel, lib: Library) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Profile searches", onBack = { vm.pop() })
        if (lib.export.searches.isEmpty()) Empty("No searches", "")
        LazyColumn(Modifier.fillMaxSize()) {
            items(lib.export.searches) { s ->
                Row(Modifier.fillMaxWidth().clickable { vm.push(Route.InstaWeb(profileUrl(s.term), s.term)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(s.term, 44.dp); Spacer(Modifier.width(12.dp))
                    Column { Text(s.term, fontWeight = FontWeight.SemiBold); if (s.timeMs != null) Text(Fmt.full(s.timeMs), color = Ag.muted, fontSize = 12.sp) }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ Settings

@Composable
fun SettingsScreen(vm: AppViewModel, lib: Library, pick: () -> Unit, onSecureChanged: () -> Unit) {
    val prefs = vm.store.prefs
    var lock by remember { mutableStateOf(prefs.appLock) }
    var secure by remember { mutableStateOf(prefs.secureScreen) }
    var feed by remember { mutableStateOf(prefs.feedMedia) }
    var signedIn by remember { mutableStateOf(Web.signedIn()) }
    var chooseMe by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReimport by remember { mutableStateOf(false) }
    val e = lib.export
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = { vm.pop() })
        LazyColumn(Modifier.fillMaxSize()) {
            item { SectionLabel("Chats") }
            item { NavRow("You are", lib.me ?: "Not set") { chooseMe = true } }
            item { SectionLabel("Instagram posts") }
            item {
                ToggleRow("Load posts in Home feed", "Shows each saved post through Instagram's embed. Off: tap a post to load it.", feed) {
                    feed = it; prefs.feedMedia = it
                }
            }
            item {
                if (signedIn) NavRow("Signed in to Instagram", "Sign out") { Web.signOut { signedIn = false; vm.toast.value = "Signed out" } }
                else NavRow("Sign in to Instagram (optional)", "") { vm.push(Route.SignIn) }
            }
            item { SectionLabel("Privacy") }
            item { ToggleRow("App lock", "Ask for fingerprint or screen lock when opening Afterglow.", lock) { lock = it; prefs.appLock = it } }
            item { ToggleRow("Block screenshots", "Also hides Afterglow's preview in recent apps.", secure) { secure = it; prefs.secureScreen = it; onSecureChanged() } }
            item { SectionLabel("Your export") }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(lib.sourceName ?: "export.zip", fontWeight = FontWeight.SemiBold)
                    if (lib.importedAt != null) Text("Imported ${Fmt.full(lib.importedAt)}", color = Ag.muted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    val counts = listOf(
                        "chats" to lib.threads.size, "message requests" to lib.requests.size,
                        "messages" to e.threads.sumOf { it.messages.size }, "saved posts" to e.savedPosts.size,
                        "collections" to e.collections.size, "saved tracks" to e.music.size, "liked posts" to e.likedPosts.size,
                        "stories" to e.stories.size, "media files" to lib.media.size,
                    )
                    Text(counts.joinToString(" · ") { "${it.second} ${it.first}" }, color = Ag.muted, fontSize = 12.sp)
                    if (e.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Notes from import:", color = Ag.ember, fontSize = 12.sp)
                        e.warnings.take(8).forEach { Text("• $it", color = Ag.muted, fontSize = 11.sp) }
                    }
                }
            }
            item { NavRow("Import a newer export", "") { confirmReimport = true } }
            item {
                Text("Delete everything from this phone", color = Color(0xFFFF6B6B), fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth().clickable { confirmDelete = true }.padding(horizontal = 16.dp, vertical = 14.dp))
            }
            item { SectionLabel("About") }
            item {
                Text(
                    "Afterglow ${BuildConfig.VERSION_NAME}. Reads your data export on this phone; stores it encrypted (SQLCipher, AES-256 " +
                        "with a key held by Android Keystore). Posts are shown live through Instagram's public embed and are never downloaded. " +
                        "Not affiliated with Instagram or Meta. Font: DM Sans (SIL Open Font License).",
                    color = Ag.faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Spacer(Modifier.navigationBarsPadding().height(24.dp))
            }
        }
    }
    if (chooseMe) AlertDialog(
        onDismissRequest = { chooseMe = false },
        title = { Text("Which name is you?") },
        text = {
            LazyColumn(Modifier.height(320.dp)) {
                items(lib.senders.take(40)) { n ->
                    Row(Modifier.fillMaxWidth().clickable { vm.setMe(n); chooseMe = false }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = n == lib.me, onClick = { vm.setMe(n); chooseMe = false })
                        Text(n)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseMe = false }) { Text("Close") } },
        containerColor = Ag.raised,
    )
    if (confirmReimport) AlertDialog(
        onDismissRequest = { confirmReimport = false },
        title = { Text("Import a newer export?") },
        text = { Text("The new zip replaces what's in Afterglow now. If it can't be read, your current data stays.") },
        confirmButton = { TextButton(onClick = { confirmReimport = false; pick() }) { Text("Choose zip") } },
        dismissButton = { TextButton(onClick = { confirmReimport = false }) { Text("Cancel") } },
        containerColor = Ag.raised,
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete everything?") },
        text = { Text("Removes all imported messages, posts and media from this phone. Your original zip file isn't touched.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteEverything() }) { Text("Delete", color = Color(0xFFFF6B6B)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        containerColor = Ag.raised,
    )
}

@Composable
private fun ToggleRow(title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(body, color = Ag.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Ag.rose))
    }
}
