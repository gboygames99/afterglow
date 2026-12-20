package com.afterglow.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.afterglow.app.data.Library
import com.afterglow.app.web.InstagramPageView
import com.afterglow.app.web.Web
import com.afterglow.core.Transfer
import com.afterglow.core.Transfer.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

private const val IG_PACKAGE = "com.instagram.android"

private fun Scope.label(): String = when (this) {
    Scope.AllSaved -> "All saved"
    Scope.Unsorted -> "Not in a collection"
    Scope.Music -> "Saved music"
    Scope.Skipped -> "Skipped"
    is Scope.Collection -> name
}

/** An app that can open instagram.com links (the official app, a wrapper app, a browser…). */
data class LinkApp(val pkg: String, val label: String)

private const val SAMPLE = "https://www.instagram.com/p/C0000000000/"

/** Apps installed on the phone that say they open Instagram post links. */
fun linkApps(ctx: Context): List<LinkApp> {
    val pm = ctx.packageManager
    val found = pm.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(SAMPLE)), PackageManager.MATCH_ALL)
    return found.map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .filter { it.first != ctx.packageName }.distinctBy { it.first }
        .map { LinkApp(it.first, it.second) }
        .sortedWith(compareBy({ it.pkg != IG_PACKAGE }, { it.label.lowercase() }))
}

fun appLabel(ctx: Context, pkg: String): String = runCatching {
    val pm = ctx.packageManager; pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
}.getOrDefault(pkg)

/**
 * Opens a post link. With no app chosen the link goes through Android's normal routing, so your
 * "Open supported links" settings decide (your wrapper app, if you set it). A chosen app gets it directly.
 */
private fun openLink(ctx: Context, url: String, pkg: String): Boolean {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
    if (pkg.isNotEmpty()) {
        try { ctx.startActivity(Intent(i).setPackage(pkg)); return true } catch (e: ActivityNotFoundException) { /* fall through to default routing */ }
    }
    return try { ctx.startActivity(i); true } catch (e: ActivityNotFoundException) { false }
}

/** For music: open the chosen app (or, with none chosen, Instagram's search page through your link settings). */
private fun openSearch(ctx: Context, pkg: String): Boolean {
    if (pkg.isNotEmpty()) ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { ctx.startActivity(it); return true }
    return openLink(ctx, "https://www.instagram.com/explore/", "")
}



/** What the list shows: what's left to do, or what's already handled (to review or undo). */
private enum class View { TODO, DONE }

/**
 * Re-save everything on a new account, at your own pace.
 *
 * You pick a post and open it in your Instagram app; you save it there; when you come back, Afterglow asks
 * "Did you save it?" and only then ticks it off. Nothing ever opens by itself.
 */
@Composable
fun TransferScreen(vm: AppViewModel, lib: Library) {
    val ctx = LocalContext.current
    val prefs = vm.store.prefs
    val model = vm.transfer
    var selected by remember { mutableStateOf<Scope>(Scope.AllSaved) }
    var view by remember { mutableStateOf(View.TODO) }
    var oldestFirst by remember { mutableStateOf(prefs.transferOldestFirst) }
    var mode by remember { mutableStateOf(prefs.transferMode) }
    var appPkg by remember { mutableStateOf(prefs.transferApp) }
    var choosingApp by remember { mutableStateOf(false) }
    var showTip by remember { mutableStateOf(!prefs.transferTipSeen) }

    // Fresh progress whenever this screen comes back to the front; then ask about the post you opened.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { model.reload(); model.onResume() } }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    val st = model.states
    // The order is fixed for a given filter + sort; marking things never reshuffles it.
    val all = remember(lib, selected, oldestFirst) { Transfer.items(lib.export, if (selected == Scope.Skipped) Scope.AllSaved else selected, oldestFirst) +
        (if (selected == Scope.Skipped) Transfer.items(lib.export, Scope.Music, oldestFirst) else emptyList()) }
    val todo = remember(all, st, selected) {
        if (selected == Scope.Skipped) all.filter { st[it.key] == Transfer.State.SKIPPED } else all.filter { st[it.key] == null }
    }
    val handled = remember(all, st) { all.filter { st[it.key] != null }.asReversed() }
    val overall = remember(lib, st) { Transfer.progress(Transfer.items(lib.export, Scope.AllSaved), st) }
    val skippedCount = remember(st) { st.values.count { it == Transfer.State.SKIPPED } }
    val itemsByKey = remember(lib) {
        (Transfer.items(lib.export, Scope.AllSaved) + Transfer.items(lib.export, Scope.Music) +
            lib.export.collections.flatMap { Transfer.items(lib.export, Scope.Collection(it.name)) }).associateBy { it.key }
    }

    fun open(item: Transfer.Item) {
        showTip = false; prefs.transferTipSeen = true
        if (mode == "web") {
            if (!Web.signedIn()) { vm.push(Route.SignIn); return }
            val keys = listOf(item.key) + todo.map { it.key }.filter { it != item.key }
            vm.push(Route.TransferWeb(keys, selected.label())); return
        }
        val url = item.post?.url
        val hook = TransferHooks.opener
        val ok = when {
            hook != null -> hook(url ?: item.key)
            url != null -> openLink(ctx, url, appPkg)
            item.track != null -> {
                val t = item.track!!
                copy(ctx, "${t.title} ${t.artist}".trim())
                vm.toast.value = "Song name copied. Paste it into Instagram search"
                openSearch(ctx, appPkg)
            }
            else -> false
        }
        if (ok) model.opened(item.key) else vm.toast.value = "No app could open that link. Try “In Afterglow”."
    }

    BackHandler(enabled = choosingApp) { choosingApp = false }
    BackHandler(enabled = model.asking != null) { model.dismissAsk() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Move to new account", onBack = { vm.pop() }, subtitle = "Open a post, save it there, come back")
            LazyColumn(Modifier.weight(1f).testTag("transfer"), contentPadding = PaddingValues(bottom = 200.dp)) {
                item(key = "hero") { Hero(overall, model.today) }
                item(key = "scopes") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val scopes = buildList {
                            add(Scope.AllSaved)
                            lib.export.collections.forEach { add(Scope.Collection(it.name)) }
                            if (lib.export.collections.isNotEmpty()) add(Scope.Unsorted)
                            if (lib.export.music.isNotEmpty()) add(Scope.Music)
                            if (skippedCount > 0) add(Scope.Skipped)
                        }
                        items(scopes, key = { it.label() }) { sc ->
                            val left = remember(sc, st) {
                                if (sc == Scope.Skipped) skippedCount else Transfer.progress(Transfer.items(lib.export, sc), st).remaining
                            }
                            Chip(if (left == 0 && sc != Scope.Skipped) "${sc.label()} ✓" else "${sc.label()} · $left", selected == sc) { selected = sc; view = View.TODO }
                        }
                    }
                }
                if (view == View.TODO && model.loaded && todo.isNotEmpty()) {
                    item(key = "next:" + todo.first().key) {
                        NextCard(todo.first(), mode, onOpen = { open(todo.first()) }, onSkip = {
                            model.set(todo.first().key, if (selected == Scope.Skipped) null else Transfer.State.SKIPPED)
                        }, skippedView = selected == Scope.Skipped)
                    }
                }
                item(key = "options") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Segmented(listOf("app" to "Another app", "web" to "In Afterglow"), mode) { mode = it; prefs.transferMode = it }
                        Spacer(Modifier.weight(1f))
                        Text(if (oldestFirst) "Oldest first" else "Newest first", style = Ag.small.semibold, color = Ag.link,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable { oldestFirst = !oldestFirst; prefs.transferOldestFirst = oldestFirst }.padding(8.dp))
                    }
                }
                if (mode == "app") item(key = "openWith") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(RoundedCornerShape(14.dp))
                            .pressable(scaleDown = 0.99f) { choosingApp = true }.padding(horizontal = 14.dp, vertical = 12.dp).testTag("openWith"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Open posts with", style = Ag.micro, color = Ag.muted)
                            Text(if (appPkg.isEmpty()) "Your link settings (default app)" else appLabel(ctx, appPkg), style = Ag.bodyStrong, color = Ag.text, maxLines = 1)
                        }
                        Text("Change", style = Ag.small.semibold, color = Ag.link)
                    }
                } else if (!Web.signedIn()) item(key = "signin") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(RoundedCornerShape(14.dp))
                            .pressable(scaleDown = 0.99f) { vm.push(Route.SignIn) }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sign in to your new account here first", style = Ag.bodyStrong, color = Ag.text, modifier = Modifier.weight(1f))
                        Text("Sign in", style = Ag.small.semibold, color = Ag.link)
                    }
                }
                if (showTip) item(key = "tip") { Tip(mode) { showTip = false; prefs.transferTipSeen = true } }

                item(key = "tabs") {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Segmented(listOf("todo" to "To do · ${todo.size}", "done" to "Done · ${handled.size}"), if (view == View.TODO) "todo" else "done") {
                            view = if (it == "todo") View.TODO else View.DONE
                        }
                    }
                }
                if (view == View.TODO) {
                    if (!model.loaded) item(key = "loading") { Box(Modifier.fillMaxWidth().padding(16.dp).height(140.dp).clip(RoundedCornerShape(18.dp)).shimmer()) }
                    else if (todo.isEmpty()) item(key = "fin") { Finished(selected, skippedCount) { selected = Scope.AllSaved } }
                    else {
                        if (todo.size > 1) item(key = "thenH") { SectionHeader("Then", "${todo.size - 1} more") }
                        items(todo.drop(1), key = { "t:" + it.key }) { it ->
                            QueueRow(it, null, mode, onOpen = { open(it) }, onUndo = {})
                        }
                    }
                } else {
                    if (handled.isEmpty()) item(key = "none") { Empty("Nothing yet", "Posts you save or skip show up here, so you can undo.") }
                    items(handled, key = { "h:" + it.key }) { it ->
                        QueueRow(it, st[it.key], mode, onOpen = { open(it) }, onUndo = { model.set(it.key, null) })
                    }
                }
            }
        }

        // Coming back from Instagram: confirm. Nothing is assumed and nothing opens next on its own.
        val askingItem = model.asking?.let { itemsByKey[it] }
        AnimatedVisibility(
            askingItem != null, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            val a = askingItem
            if (a != null) AskBar(a,
                onSaved = { model.set(a.key, Transfer.State.DONE) },
                onNotYet = { model.dismissAsk() },
                onSkip = { model.set(a.key, Transfer.State.SKIPPED) },
            )
        }
    }
    if (choosingApp) AppPicker(appPkg, onPick = { appPkg = it; prefs.transferApp = it; choosingApp = false }) { choosingApp = false }
}

@Composable
private fun Hero(overall: Transfer.Progress, today: Int) {
    val f by animateFloatAsState(overall.fraction, tween(600, easing = Ag.emphasized), label = "ring")
    Row(Modifier.fillMaxWidth().padding(16.dp).glass(RoundedCornerShape(24.dp)).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(84.dp)) {
                val stroke = 8.dp.toPx(); val inset = stroke / 2
                drawArc(Ag.s3, -90f, 360f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                if (f > 0f) drawArc(Brush.sweepGradient(listOf(Ag.ember, Ag.rose, Ag.violet, Ag.ember)), -90f, 360f * f.coerceAtLeast(0.01f), false, Offset(inset, inset),
                    Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text(if (overall.total == 0) "–" else "${overall.done}", style = Ag.title, color = Ag.text)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("${Fmt.count(overall.done)} of ${Fmt.count(overall.total)} saved", style = Ag.title, color = Ag.text)
            Text(listOfNotNull(
                "${Fmt.count(overall.remaining)} to go",
                if (overall.skipped > 0) "${overall.skipped} skipped" else null,
                if (today > 0) "$today today" else null,
            ).joinToString(" · "), style = Ag.small, color = Ag.muted)
            Spacer(Modifier.height(6.dp))
            Text("Go at your own pace; your place is kept.", style = Ag.micro, color = Ag.faint)
        }
    }
}

@Composable
private fun Tip(mode: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Ag.line, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text("How it works", style = Ag.heading, color = Ag.text)
        Spacer(Modifier.height(8.dp))
        val steps = if (mode == "app") listOf(
            "Sign in to your new account in your Instagram app (official or another; choose it under Open posts with).",
            "Tap Open on a post. It opens in that app.",
            "Save it there (long-press the bookmark to pick a collection).",
            "Come back. Afterglow asks if you saved it and ticks it off.",
        ) else listOf(
            "Sign in to your new account here, once.",
            "Tap Open on a post. It opens inside Afterglow.",
            "Tap the bookmark on the post, then Saved.",
        )
        steps.forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 4.dp)) {
                Text("${i + 1}", style = Ag.small.semibold, color = Ag.ember, modifier = Modifier.width(20.dp))
                Text(s, style = Ag.small, color = Ag.text)
            }
        }
        Text("Got it", style = Ag.small.semibold, color = Ag.link, modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp)).pressable(onClick = onClose).padding(8.dp))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun NextCard(item: Transfer.Item, mode: String, onOpen: () -> Unit, onSkip: () -> Unit, skippedView: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp).glass(RoundedCornerShape(22.dp)).padding(16.dp)
            .testTag("currentItem").semantics { contentDescription = item.key },
    ) {
        Text(if (skippedView) "SKIPPED EARLIER" else "UP NEXT", style = Ag.micro, color = Ag.faint)
        Spacer(Modifier.height(10.dp))
        val post = item.post
        val track = item.track
        if (post != null) {
            Row(verticalAlignment = Alignment.Top) {
                PostCard(post, Modifier.width(104.dp)) { onOpen() }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.ownerUsername?.let { "@$it" } ?: "Instagram post", style = Ag.heading, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(if (post.kind == com.afterglow.core.PostKind.REEL) "Reel" else "Post", post.timeMs?.let { "saved " + Fmt.day(it) }).joinToString(" · "), style = Ag.micro, color = Ag.muted)
                    Spacer(Modifier.height(6.dp))
                    Caption(null, post.caption, lines = 3, color = Ag.text.copy(alpha = 0.85f))
                }
            }
            if (item.collections.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Save into", style = Ag.micro, color = Ag.muted, modifier = Modifier.padding(top = 6.dp))
                    item.collections.forEach { c ->
                        Row(Modifier.glass(RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Bookmark, null, tint = Ag.ember, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(c, style = Ag.small.semibold, color = Ag.text)
                        }
                    }
                }
            }
        } else if (track != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (a, b) = Ag.tint(track.artist + track.title)
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(track.title, style = Ag.heading, color = Ag.text)
                    Text(track.artist, style = Ag.small, color = Ag.muted)
                    Text("Copies the song name and opens Instagram: paste in search, open the audio, Save.", style = Ag.micro, color = Ag.faint)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(2f).height(50.dp).cyanGlow(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Ag.glow).pressable(scaleDown = 0.98f, onClick = onOpen).testTag("openSave"),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(if (mode == "app") "Open" else "Open here", style = Ag.bodyStrong, color = Color.White)
            }
            SmallAction(Icons.Rounded.SkipNext, if (skippedView) "Unskip" else "Skip", Modifier.weight(1f), onSkip)
        }
    }
}

/** Appears when you return from your Instagram app. */
@Composable
private fun AskBar(item: Transfer.Item, onSaved: () -> Unit, onNotYet: () -> Unit, onSkip: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Ag.bg.copy(alpha = 0.9f), Ag.bg)))
            .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 12.dp).testTag("askBar"),
    ) {
        Column(Modifier.fillMaxWidth().cyanGlow(RoundedCornerShape(22.dp), 18.dp).glass(RoundedCornerShape(22.dp), strong = true).background(Ag.s3).padding(16.dp)) {
            Text("Did you save it?", style = Ag.heading, color = Ag.text)
            Text(item.title + (item.post?.caption?.takeIf { it.isNotBlank() }?.let { " · " + it.replace('\n', ' ') } ?: ""),
                style = Ag.small, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.weight(1.6f).height(46.dp).cyanGlow(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Ag.glow).pressable(onClick = onSaved).testTag("askSaved"),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Yes, saved", style = Ag.bodyStrong, color = Color.White)
                }
                SmallAction(Icons.AutoMirrored.Rounded.Undo, "Not yet", Modifier.weight(1f), onNotYet)
                SmallAction(Icons.Rounded.SkipNext, "Skip", Modifier.weight(1f), onSkip)
            }
        }
    }
}

@Composable
private fun QueueRow(item: Transfer.Item, state: Transfer.State?, mode: String, onOpen: () -> Unit, onUndo: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (item.post != null) PostCard(item.post!!, Modifier.width(44.dp), aspect = 1f) { onOpen() }
        else Box(Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(Ag.s2), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = Ag.muted, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = Ag.body.copy(fontSize = 14.sp), color = Ag.text, maxLines = 1)
            val sub = item.post?.caption?.replace('\n', ' ')?.takeIf { it.isNotBlank() } ?: item.track?.artist ?: ""
            Text(sub, style = Ag.micro, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when (state) {
            null -> Text(if (mode == "app") "Open" else "Open here", style = Ag.small.semibold, color = Ag.text,
                modifier = Modifier.glass(RoundedCornerShape(10.dp)).pressable(onClick = onOpen).padding(horizontal = 14.dp, vertical = 8.dp))
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (state == Transfer.State.DONE) "Saved" else "Skipped", style = Ag.micro, color = if (state == Transfer.State.DONE) Ag.ember else Ag.faint)
                Spacer(Modifier.width(8.dp))
                Text("Undo", style = Ag.small.semibold, color = Ag.link, modifier = Modifier.clip(RoundedCornerShape(10.dp)).pressable(onClick = onUndo).padding(8.dp))
            }
        }
    }
}

@Composable
private fun Finished(scope: Scope, skipped: Int, onAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Ag.glow), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(12.dp))
        Text(if (scope == Scope.Skipped) "Nothing left in Skipped" else "${scope.label()}: all done", style = Ag.title, color = Ag.text, textAlign = TextAlign.Center)
        if (skipped > 0 && scope != Scope.Skipped) Text("$skipped skipped. Find them under Skipped.", style = Ag.small, color = Ag.muted)
        if (scope != Scope.AllSaved) { Spacer(Modifier.height(12.dp)); PillButton("Back to all saved", onClick = onAll) }
    }
}

// ------------------------------------------------------------------ in-app mode

/**
 * Inside Afterglow: the post page (signed in to your new account) fills the screen. Save it with
 * Instagram's bookmark, then tap "Saved" (or "Skip"). The next post loads only when you tap.
 */
@Composable
fun TransferWebScreen(vm: AppViewModel, lib: Library, r: Route.TransferWeb) {
    val model = vm.transfer
    val itemsByKey = remember(lib) {
        (Transfer.items(lib.export, Scope.AllSaved) + lib.export.collections.flatMap { Transfer.items(lib.export, Scope.Collection(it.name)) }).associateBy { it.key }
    }
    // Only posts still to do, in the order you saw them; recomputed from the shared progress.
    val keys = r.keys.filter { itemsByKey[it]?.post != null }
    var index by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val item = keys.getOrNull(index)?.let { itemsByKey[it] }
    val url = item?.post?.url
    var page by remember { mutableStateOf<InstagramPageView?>(null) }
    LaunchedEffect(url, page) { val v = page ?: return@LaunchedEffect; if (url != null && v.web.url != url) { loading = true; v.web.loadUrl(url) } }

    fun next(s: Transfer.State?) {
        val it = item ?: return
        if (s != null) model.set(it.key, s)
        // Move to the next one that's still to do.
        var i = index + 1
        while (i < keys.size && model.states[keys[i]] != null) i++
        if (i < keys.size) index = i else { vm.toast.value = "That's the last one in ${r.scopeLabel}"; vm.pop() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(r.scopeLabel, onBack = { vm.pop() }, subtitle = "${model.today} saved today · ${keys.count { model.states[it] == null }} to go")
        if (item?.collections?.isNotEmpty() == true) {
            Text("Save into: " + item.collections.joinToString(", "), style = Ag.small.semibold, color = Ag.ember, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (url == null) Empty("Nothing to open", "")
            else AndroidView(
                factory = { ctx -> InstagramPageView(ctx, url, { loading = it }, {}).also { page = it } },
                onRelease = { it.web.stopLoading(); it.web.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
            if (loading) Box(Modifier.fillMaxWidth().height(3.dp).shimmer(Ag.rose.copy(alpha = 0.5f)))
        }
        Row(Modifier.fillMaxWidth().background(Color(0xF0050C1C)).navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(Icons.Rounded.SkipNext, "Skip", Modifier.weight(1f)) { next(Transfer.State.SKIPPED) }
            Row(
                Modifier.weight(2f).height(44.dp).cyanGlow(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Ag.glow).pressable { next(Transfer.State.DONE) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Saved", style = Ag.bodyStrong, color = Color.White)
            }
        }
    }
}

/** Entry card on Home and Profile, with live progress. */
@Composable
fun TransferCard(vm: AppViewModel, lib: Library) {
    val st = vm.transfer.states
    val pr = remember(lib, st) { Transfer.progress(Transfer.items(lib.export, Scope.AllSaved), st) }
    val doneAll = pr.total > 0 && pr.remaining == 0
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(18.dp)).border(1.dp, Ag.line, RoundedCornerShape(18.dp))
            .pressable { vm.push(Route.Transfer) }.padding(14.dp).testTag("transferCard"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).cyanGlow(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(Ag.glow), contentAlignment = Alignment.Center) {
            Icon(if (doneAll) Icons.Rounded.Check else Icons.Rounded.Bookmark, null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (doneAll) "All saves moved" else "Move saves to your new account", style = Ag.bodyStrong, color = Ag.text)
            Text(
                if (pr.done + pr.skipped == 0) "${Fmt.count(pr.total)} posts to re-save at your own pace"
                else "${Fmt.count(pr.done)} of ${Fmt.count(pr.total)} saved · ${Fmt.count(pr.remaining)} to go", style = Ag.small, color = Ag.muted,
            )
            if (pr.done + pr.skipped > 0 && !doneAll) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ag.s3)) {
                    Box(Modifier.fillMaxWidth(pr.fraction).height(4.dp).cyanGlow(RoundedCornerShape(2.dp)).clip(RoundedCornerShape(2.dp)).background(Ag.glow))
                }
            }
        }
    }
}

@Composable
private fun Segmented(options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Row(Modifier.glass(RoundedCornerShape(12.dp)).padding(3.dp)) {
        options.forEach { (k, label) ->
            val on = k == value
            Text(label, style = Ag.small.semibold, color = if (on) Ag.bg else Ag.text,
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) Ag.text else Color.Transparent).pressable { onChange(k) }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(44.dp).glass(RoundedCornerShape(12.dp)).pressable(onClick = onClick), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Ag.text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = Ag.small.semibold, color = Ag.text)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AppPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { linkApps(ctx) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ag.bgSolid) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Open posts with", style = Ag.title, color = Ag.text, modifier = Modifier.padding(horizontal = 20.dp))
            Text("Pick the app that's signed in to your new account.", style = Ag.small, color = Ag.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            PickRow("Your link settings", "Uses whichever app you set to open Instagram links", current.isEmpty()) { onPick("") }
            apps.forEach { a -> PickRow(a.label, a.pkg, current == a.pkg) { onPick(a.pkg) } }
            if (apps.isEmpty()) Text("No app on this phone says it opens Instagram links. Use \"Your link settings\" or the In Afterglow mode.", style = Ag.small, color = Ag.faint, modifier = Modifier.padding(20.dp))
        }
    }
}

@Composable
private fun PickRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(scaleDown = 0.99f, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Ag.bodyStrong, color = Ag.text)
            Text(sub, style = Ag.micro, color = Ag.faint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(Icons.Rounded.Check, "Selected", tint = Ag.rose)
    }
}
