package com.afterglow.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.afterglow.app.BuildConfig
import com.afterglow.app.data.Library
import com.afterglow.app.web.InstagramPageView
import com.afterglow.app.web.Web
import com.afterglow.core.Track

// ------------------------------------------------------------------ Instagram pages

@Composable
private fun InstagramPage(url: String, modifier: Modifier, onLoaded: (String?) -> Unit = {}) {
    var loading by remember { mutableStateOf(true) }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Ag.rose, trackColor = Ag.bg)
        }
        AndroidView(
            factory = { ctx -> InstagramPageView(ctx, url, { loading = it }, onLoaded) },
            onRelease = { it.web.stopLoading(); it.web.destroy() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun InstaWebScreen(vm: AppViewModel, r: Route.InstaWeb) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar(r.title, onBack = { vm.pop() }, subtitle = if (Web.signedIn()) "instagram.com · signed in" else "instagram.com") {
            IconBtn(Icons.AutoMirrored.Rounded.OpenInNew, "Open in browser") { Web.openExternal(ctx, r.url) }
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
            "This is Instagram's own page. Afterglow never sees or stores your password; only Instagram's cookie stays in the app so posts can load for that account.",
            style = Ag.micro, color = Ag.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        InstagramPage("https://www.instagram.com/accounts/login/", Modifier.weight(1f).fillMaxWidth().navigationBarsPadding()) {
            val now = Web.signedIn()
            if (now && !signedIn) vm.toast.value = "Signed in"
            signedIn = now
        }
    }
}

// ------------------------------------------------------------------ Music

@Composable
fun MusicScreen(vm: AppViewModel, lib: Library) {
    var q by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<Track?>(null) }
    val music = remember(q) { if (q.isBlank()) lib.export.music else { val f = Search.fold(q); lib.export.music.filter { Search.fold(it.title + " " + it.artist).contains(f) } } }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Saved music", onBack = { vm.pop() }, subtitle = "${lib.export.music.size} tracks")
        SearchField(q, { q = it }, "Search songs and artists", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        Box(Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (music.isEmpty()) item { Empty("No saved music", "Audio you saved on Instagram appears here.") }
                items(music) { t -> TrackRow(t) { open = t } }
            }
            FastScroller(list, Modifier.align(Alignment.TopEnd)) { i -> music.getOrNull(i)?.let { monthShortOf(it.timeMs) } }
        }
    }
    androidx.activity.compose.BackHandler(enabled = open != null) { open = null }
    open?.let { t -> TrackSheet(t) { open = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackSheet(t: Track, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val q = java.net.URLEncoder.encode("${t.title} ${t.artist}".trim(), "UTF-8")
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ag.bgSolid) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(t.title, style = Ag.title, color = Ag.text, modifier = Modifier.padding(horizontal = 20.dp))
            Text(t.artist, style = Ag.body, color = Ag.muted, modifier = Modifier.padding(horizontal = 20.dp))
            Text("The export lists the track but not its audio. Play it on:", style = Ag.small, color = Ag.faint, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            listOf(
                "YouTube Music" to "https://music.youtube.com/search?q=$q",
                "Spotify" to "https://open.spotify.com/search/$q",
                "YouTube" to "https://www.youtube.com/results?search_query=$q",
            ).forEach { (name, url) -> NavRow(name, "") { onDismiss(); Web.openExternal(ctx, url) } }
        }
    }
}

// ------------------------------------------------------------------ Activity & lists

@Composable
fun ActivityScreen(vm: AppViewModel, lib: Library) {
    val e = lib.export
    Column(Modifier.fillMaxSize()) {
        TopBar("Your activity", onBack = { vm.pop() })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { SectionHeader("Posts and videos") }
            item { NavRow("Saved", Fmt.count(e.savedPosts.size)) { vm.push(Route.Grid("Saved", lib.saved)) } }
            item { NavRow("Liked posts", if (e.likedPosts.isEmpty()) "Not in your export" else Fmt.count(e.likedPosts.size)) { if (e.likedPosts.isNotEmpty()) vm.push(Route.Grid("Liked", e.likedPosts)) } }
            items(e.history) { l -> NavRow(l.title, Fmt.count(l.posts.size)) { vm.push(Route.Grid(l.title, l.posts)) } }
            item { SectionHeader("Interactions") }
            item { NavRow("Comments", Fmt.count(e.comments.size)) { vm.push(Route.Comments) } }
            item { NavRow("Profile searches", Fmt.count(e.searches.size)) { vm.push(Route.Searches) } }
            item { NavRow("Saved music", Fmt.count(e.music.size)) { vm.push(Route.Music) } }
            if (e.peopleLists.isNotEmpty()) item { SectionHeader("Connections") }
            items(e.peopleLists.size) { i -> NavRow(e.peopleLists[i].title, Fmt.count(e.peopleLists[i].people.size)) { vm.push(Route.People(i)) } }
        }
    }
}

@Composable
fun NavRow(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Ag.body, color = Ag.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = Ag.small, color = Ag.muted)
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Ag.faint)
    }
}

@Composable
fun PeopleScreen(vm: AppViewModel, lib: Library, listIndex: Int) {
    val l = lib.export.peopleLists.getOrNull(listIndex) ?: run { Empty("List not found", ""); return }
    var q by rememberSaveable { mutableStateOf("") }
    val people = remember(q) { if (q.isBlank()) l.people else { val f = Search.fold(q); l.people.filter { Search.fold(it.username + " " + (it.name ?: "")).contains(f) } } }
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        TopBar(l.title, onBack = { vm.pop() }, subtitle = "${l.people.size} accounts")
        SearchField(q, { q = it }, "Search", Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        Box(Modifier.weight(1f)) {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(people) { p ->
                    PersonRow(p.username, listOfNotNull(p.name, p.timeMs?.let { "since " + Fmt.day(it) }).joinToString(" · ")) {
                        vm.push(Route.InstaWeb(profileUrl(p.username), p.username))
                    }
                }
            }
            FastScroller(list, Modifier.align(Alignment.TopEnd)) { i -> people.getOrNull(i)?.username?.take(1)?.uppercase() }
        }
    }
}

@Composable
fun CommentsScreen(vm: AppViewModel, lib: Library) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Comments", onBack = { vm.pop() }, subtitle = "${lib.export.comments.size}")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (lib.export.comments.isEmpty()) item { Empty("No comments", "") }
            items(lib.export.comments) { c ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).glass(RoundedCornerShape(14.dp)).padding(14.dp)) {
                    Text(c.text, style = Ag.body, color = Ag.text)
                    Spacer(Modifier.height(4.dp))
                    Text(listOfNotNull(c.mediaOwner?.let { "on @$it's post" }, Fmt.full(c.timeMs, c.dateText).ifBlank { null }).joinToString(" · "), style = Ag.micro, color = Ag.muted)
                }
            }
        }
    }
}

@Composable
fun SearchesScreen(vm: AppViewModel, lib: Library) {
    Column(Modifier.fillMaxSize()) {
        TopBar("Profile searches", onBack = { vm.pop() })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (lib.export.searches.isEmpty()) item { Empty("No searches", "") }
            items(lib.export.searches) { s -> PersonRow(s.term, s.timeMs?.let { Fmt.full(it) }) { vm.push(Route.InstaWeb(profileUrl(s.term), s.term)) } }
        }
    }
}

// ------------------------------------------------------------------ Settings

@Composable
fun SettingsScreen(vm: AppViewModel, lib: Library, pick: () -> Unit, onSecureChanged: () -> Unit) {
    val prefs = vm.store.prefs
    var lock by remember { mutableStateOf(prefs.appLock) }
    var secure by remember { mutableStateOf(prefs.secureScreen) }
    var signedIn by remember { mutableStateOf(Web.signedIn()) }
    var chooseMe by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReimport by remember { mutableStateOf(false) }
    val e = lib.export
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = { vm.pop() })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { SectionHeader("Chats") }
            item { NavRow("Your name in chats", lib.me ?: "Not set") { chooseMe = true } }
            item { SectionHeader("Instagram posts") }
            item {
                if (signedIn) NavRow("Signed in to Instagram", "Sign out") { Web.signOut { signedIn = false; vm.toast.value = "Signed out" } }
                else NavRow("Sign in to Instagram (optional)", "") { vm.push(Route.SignIn) }
            }
            item { NavRow("Move saves to a new account", "") { vm.push(Route.Transfer) } }
            item { SectionHeader("Privacy") }
            item { ToggleRow("App lock", "Fingerprint or screen lock when you open Afterglow.", lock) { lock = it; prefs.appLock = it } }
            item { ToggleRow("Block screenshots", "Also hides Afterglow in recent apps.", secure) { secure = it; prefs.secureScreen = it; onSecureChanged() } }
            item { SectionHeader("Your export") }
            item {
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(16.dp)) {
                    Text(lib.sourceName ?: "export.zip", style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (lib.importedAt != null) Text("Imported ${Fmt.full(lib.importedAt)}", style = Ag.micro, color = Ag.muted)
                    Spacer(Modifier.height(10.dp))
                    val counts = listOf(
                        "chats" to lib.threads.size, "requests" to lib.requests.size, "messages" to e.threads.sumOf { it.messages.size },
                        "saved" to e.savedPosts.size, "collections" to e.collections.size, "tracks" to e.music.size,
                        "stories" to e.stories.size, "media files" to lib.media.size,
                    )
                    Text(counts.joinToString("  ·  ") { "${Fmt.count(it.second)} ${it.first}" }, style = Ag.small, color = Ag.muted)
                    if (e.warnings.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Notes from import", style = Ag.micro, color = Ag.ember)
                        e.warnings.take(6).forEach { Text("• $it", style = Ag.micro, color = Ag.muted) }
                    }
                }
            }
            item { NavRow("Import a newer export", "") { confirmReimport = true } }
            item { SectionHeader("Updates") }
            item { UpdateRow(vm) }
            item {
                Text("Delete everything from this phone", style = Ag.body, color = Ag.danger,
                    modifier = Modifier.fillMaxWidth().clickable { confirmDelete = true }.padding(horizontal = 16.dp, vertical = 15.dp))
            }
            item {
                Text(
                    "Afterglow ${BuildConfig.VERSION_NAME}. Your export is stored encrypted on this phone (SQLCipher + AES-GCM, keys in Android Keystore). " +
                        "Posts appear through Instagram's public embed, live, never downloaded. Not affiliated with Instagram or Meta. Font: DM Sans (OFL).",
                    style = Ag.micro, color = Ag.faint, modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
    if (chooseMe) AlertDialog(
        onDismissRequest = { chooseMe = false },
        title = { Text("Which name is you?", style = Ag.title) },
        text = {
            LazyColumn(Modifier.height(320.dp)) {
                items(lib.senders.take(40)) { n ->
                    Row(Modifier.fillMaxWidth().clickable { vm.setMe(n); chooseMe = false }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = n == lib.me, onClick = { vm.setMe(n); chooseMe = false }, colors = RadioButtonDefaults.colors(selectedColor = Ag.rose))
                        Text(n, style = Ag.body)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { chooseMe = false }) { Text("Close") } },
        containerColor = Ag.bgSolid,
    )
    if (confirmReimport) AlertDialog(
        onDismissRequest = { confirmReimport = false },
        title = { Text("Import a newer export?", style = Ag.title) },
        text = { Text("The new zip replaces what's in Afterglow now.", style = Ag.body) },
        confirmButton = { TextButton(onClick = { confirmReimport = false; pick() }) { Text("Choose zip") } },
        dismissButton = { TextButton(onClick = { confirmReimport = false }) { Text("Cancel") } },
        containerColor = Ag.bgSolid,
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete everything?", style = Ag.title) },
        text = { Text("Removes all imported messages, posts and media from this phone. Your zip file isn't touched.", style = Ag.body) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteEverything() }) { Text("Delete", color = Ag.danger) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        containerColor = Ag.bgSolid,
    )
}

@Composable
private fun UpdateRow(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st by vm.update.collectAsState()
    val failed by com.afterglow.app.update.UpdateEvents.failed.collectAsState()
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(16.dp)) {
        Text("Afterglow ${BuildConfig.VERSION_NAME}", style = Ag.bodyStrong, color = Ag.text)
        val line = when (val s = st) {
            AppViewModel.UpdateState.Idle -> failed
            AppViewModel.UpdateState.Checking -> "Checking…"
            AppViewModel.UpdateState.UpToDate -> "You have the newest version."
            is AppViewModel.UpdateState.Available -> "Version ${s.a.versionName} is available."
            is AppViewModel.UpdateState.Downloading -> "Downloading ${(s.progress * 100).toInt()}%…"
            is AppViewModel.UpdateState.Error -> s.message
        }
        line?.let { Text(it, style = Ag.small, color = if (st is AppViewModel.UpdateState.Error || (st == AppViewModel.UpdateState.Idle && failed != null)) Ag.danger else Ag.muted) }
        Spacer(Modifier.height(12.dp))
        when (val s = st) {
            is AppViewModel.UpdateState.Available -> PillButton("Download and install", Modifier.fillMaxWidth().testTag("installUpdate"), primary = true) {
                com.afterglow.app.update.UpdateEvents.failed.value = null
                if (!com.afterglow.app.update.Updater.canInstall(ctx)) {
                    vm.toast.value = "Allow Afterglow to install updates, then tap again"
                    runCatching {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:" + ctx.packageName)))
                    }
                } else vm.installUpdate(s.a)
            }
            is AppViewModel.UpdateState.Downloading, AppViewModel.UpdateState.Checking -> Unit
            else -> PillButton("Check for updates", Modifier.fillMaxWidth().testTag("checkUpdate")) {
                com.afterglow.app.update.UpdateEvents.failed.value = null
                vm.checkForUpdate()
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Ag.body, color = Ag.text)
            Text(body, style = Ag.small, color = Ag.muted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Ag.rose, checkedThumbColor = Ag.text))
    }
}
