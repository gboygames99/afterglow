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
/** A friendly pause after this many in a row; Instagram can briefly limit very fast repeated actions. */
private const val BREAK_EVERY = 40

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

/** Progress storage, read and written off the main thread. */
private class TransferStore(private val vm: AppViewModel) {
    suspend fun load() = withContext(Dispatchers.IO) { vm.store.db.transferStates() }
    suspend fun set(key: String, s: Transfer.State?) = withContext(Dispatchers.IO) { vm.store.db.setTransfer(key, s) }
    suspend fun today() = withContext(Dispatchers.IO) {
        vm.store.db.transferDoneSince(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
}

/**
 * Re-save everything on a new account with as little effort as possible:
 * tap "Open & save" → the post opens in Instagram → tap Save there → come back.
 * Afterglow notices you're back, ticks it off and opens the next one by itself.
 */
@Composable
fun TransferScreen(vm: AppViewModel, lib: Library) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = vm.store.prefs
    val io = remember { TransferStore(vm) }
    var states by remember { mutableStateOf<Map<String, Transfer.State>?>(null) }
    var today by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Scope>(Scope.AllSaved) }
    var oldestFirst by remember { mutableStateOf(prefs.transferOldestFirst) }
    var autoNext by remember { mutableStateOf(prefs.transferAutoNext) }
    var mode by remember { mutableStateOf(prefs.transferMode) }
    var appPkg by remember { mutableStateOf(prefs.transferApp) }
    var choosingApp by remember { mutableStateOf(false) }
    var showTip by remember { mutableStateOf(!prefs.transferTipSeen) }
    var pinned by remember { mutableStateOf<String?>(null) }     // item you tapped in "Up next"
    var awaiting by remember { mutableStateOf<Transfer.Item?>(null) } // opened in Instagram, waiting for you to come back
    var justDone by remember { mutableStateOf<Transfer.Item?>(null) }  // for the "Saved ✓ · Undo" bar
    var countdown by remember { mutableIntStateOf(0) }
    var inARow by remember { mutableIntStateOf(0) }
    val marks = remember { mutableStateListOf<Long>() }

    LaunchedEffect(Unit) { states = io.load(); today = io.today() }
    val st = states ?: emptyMap()
    val items = remember(lib, selected, oldestFirst, if (selected == Scope.Skipped) states else states != null) { Transfer.items(lib.export, selected, oldestFirst, st) }
    val progress = Transfer.progress(items, st)
    val current = pinned?.let { k -> items.firstOrNull { it.key == k && st[k] == null } } ?: Transfer.next(items, st, selected)
    val overall = remember(lib, states) { Transfer.progress(Transfer.items(lib.export, Scope.AllSaved), st) }

    fun mark(item: Transfer.Item, s: Transfer.State?) {
        states = st.toMutableMap().apply { if (s == null) remove(item.key) else put(item.key, s) }
        if (pinned == item.key) pinned = null
        scope.launch { io.set(item.key, s); today = io.today() }
        if (s == Transfer.State.DONE) { marks += System.currentTimeMillis(); if (marks.size > 12) marks.removeAt(0) }
    }

    fun open(item: Transfer.Item) {
        val post = item.post
        val track = item.track
        if (mode == "web") {
            val keys = (listOf(item) + items.filter { it.key != item.key && st[it.key] == null }).map { it.key }
            vm.push(Route.TransferWeb(keys, selected.label())); return
        }
        val ok = when {
            post != null -> openLink(ctx, post.url, appPkg)
            track != null -> { copy(ctx, "${track.title} ${track.artist}".trim()); vm.toast.value = "Song name copied — paste it in Instagram search"; openSearch(ctx, appPkg) }
            else -> false
        }
        if (ok) { awaiting = item; showTip = false; prefs.transferTipSeen = true }
        else { mode = "web"; prefs.transferMode = "web"; vm.toast.value = "No app opened the link — opening here instead"; open(item) }
    }

    // Coming back from Instagram: tick the item off, then open the next one after a short countdown.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) awaiting?.let { item ->
                awaiting = null
                mark(item, Transfer.State.DONE)
                justDone = item
                inARow++
                countdown = if (autoNext && inARow % BREAK_EVERY != 0) 3 else 0
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(countdown, justDone) {
        if (countdown <= 0) return@LaunchedEffect
        delay(800)
        if (countdown == 1) { countdown = 0; current?.let(::open) } else countdown--
    }
    BackHandler(enabled = countdown > 0) { countdown = 0 }
    BackHandler(enabled = choosingApp) { choosingApp = false }
    if (choosingApp) AppPicker(appPkg, onPick = { appPkg = it; prefs.transferApp = it; choosingApp = false }) { choosingApp = false }

    val avgMs = if (marks.size >= 3) (marks.last() - marks.first()) / (marks.size - 1) else 9_000L
    val etaMin = ((progress.remaining * avgMs) / 60_000L).toInt()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Move to new account", onBack = { vm.pop() }, subtitle = if (Web.signedIn() || mode == "app") "Re-save everything, one tap each" else "Sign in to your new account to start")
            LazyColumn(Modifier.weight(1f).testTag("transfer"), contentPadding = PaddingValues(bottom = 190.dp)) {
                item(key = "hero") { Hero(overall, today, etaMin, progress, selected) }
                item(key = "scopes") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val scopes = buildList {
                            add(Scope.AllSaved)
                            lib.export.collections.forEach { add(Scope.Collection(it.name)) }
                            if (lib.export.collections.isNotEmpty()) add(Scope.Unsorted)
                            if (lib.export.music.isNotEmpty()) add(Scope.Music)
                            if (st.values.any { it == Transfer.State.SKIPPED }) add(Scope.Skipped)
                        }
                        items(scopes, key = { it.label() }) { sc ->
                            val p = remember(sc, states) { Transfer.progress(Transfer.items(lib.export, sc, states = st), st) }
                            val left = if (sc == Scope.Skipped) p.skipped else p.remaining
                            Chip(if (left == 0 && sc != Scope.Skipped) "${sc.label()} ✓" else "${sc.label()} · $left", selected == sc) { selected = sc; pinned = null }
                        }
                    }
                }
                item(key = "options") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Segmented(listOf("app" to "Another app", "web" to "In Afterglow"), mode) { mode = it; prefs.transferMode = it }
                        Spacer(Modifier.weight(1f))
                        Text(if (oldestFirst) "Oldest first" else "Newest first", style = Ag.small.semibold, color = Ag.link,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable { oldestFirst = !oldestFirst; prefs.transferOldestFirst = oldestFirst }.padding(8.dp))
                    }
                }
                item(key = "current") {
                    if (current == null) Finished(selected, progress) { selected = Scope.AllSaved }
                    else CurrentCard(lib, current, position = progress.done + progress.skipped + 1, total = progress.total) { open(current) }
                }
                if (mode == "app") item(key = "openWith") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Ag.s1)
                            .pressable(scaleDown = 0.99f) { choosingApp = true }.padding(horizontal = 14.dp, vertical = 12.dp).testTag("openWith"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Open posts with", style = Ag.micro, color = Ag.muted)
                            Text(if (appPkg.isEmpty()) "Your link settings (default app)" else appLabel(ctx, appPkg), style = Ag.bodyStrong, color = Ag.text, maxLines = 1)
                        }
                        Text("Change", style = Ag.small.semibold, color = Ag.link)
                    }
                }
                if (showTip) item(key = "tip") {
                    Tip(mode) { showTip = false; prefs.transferTipSeen = true }
                }
                if (inARow > 0 && inARow % BREAK_EVERY == 0 && countdown == 0 && justDone != null) item(key = "break") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Ag.s1).padding(16.dp)) {
                        Text("$inARow in a row — nice.", style = Ag.heading, color = Ag.text)
                        Text("Instagram can briefly limit very fast repeated saving. A short break now keeps the rest smooth; your place is kept.", style = Ag.small, color = Ag.muted)
                    }
                }
                val upcoming = items.filter { st[it.key] == null && it.key != current?.key }.take(25)
                if (upcoming.isNotEmpty()) {
                    item(key = "upH") { SectionHeader("Up next", "${progress.remaining - (if (current != null) 1 else 0)} more") }
                    items(upcoming, key = { "u:" + it.key }) { it -> QueueRow(lib, it, null) { pinned = it.key } }
                }
                val recent = items.filter { st[it.key] != null }.takeLast(8).asReversed()
                if (recent.isNotEmpty()) {
                    item(key = "doneH") { SectionHeader("Done") }
                    items(recent, key = { "d:" + it.key }) { it -> QueueRow(lib, it, st[it.key]) { mark(it, null); pinned = it.key } }
                }
            }
        }
        val needsSignIn = mode == "web" && !Web.signedIn()
        if (current != null && justDone == null) Box(Modifier.align(Alignment.BottomCenter)) {
            ActionBar(mode, needsSignIn, onOpen = { open(current) }, onSkip = { mark(current, Transfer.State.SKIPPED) },
                onAlready = { mark(current, Transfer.State.DONE) }, onSignIn = { vm.push(Route.SignIn) })
        }
        // Bottom bar after coming back: confirmation, undo, and the countdown to the next post.
        AnimatedVisibility(
            justDone != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            val d = justDone
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ag.s3).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp).testTag("doneBar"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Ag.glow), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Saved ${d?.title ?: ""}", style = Ag.bodyStrong, color = Ag.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            countdown > 0 -> "Opening the next one in $countdown…"
                            current == null -> "All done here"
                            else -> "Ready for the next one"
                        }, style = Ag.small, color = Ag.muted,
                    )
                }
                if (d != null) Text("Undo", style = Ag.small.semibold, color = Ag.link, modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable {
                    countdown = 0; mark(d, null); pinned = d.key; justDone = null; inARow = (inARow - 1).coerceAtLeast(0)
                }.padding(10.dp))
                if (countdown > 0) Text("Pause", style = Ag.small.semibold, color = Ag.text, modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable { countdown = 0 }.padding(10.dp))
                else if (current != null) Text("Next", style = Ag.small.semibold, color = Ag.text, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Ag.rose).pressable { justDone = null; open(current) }.padding(horizontal = 14.dp, vertical = 8.dp))
                else Text("Close", style = Ag.small.semibold, color = Ag.text, modifier = Modifier.clip(RoundedCornerShape(8.dp)).pressable { justDone = null }.padding(10.dp))
            }
        }
    }
}

@Composable
private fun Hero(overall: Transfer.Progress, today: Int, etaMin: Int, scoped: Transfer.Progress, scope: Scope) {
    val f by animateFloatAsState(overall.fraction, tween(600, easing = Ag.emphasized), label = "ring")
    Row(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp)).background(Ag.s1).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(92.dp)) {
                val stroke = 9.dp.toPx()
                val inset = stroke / 2
                drawArc(Ag.s3, -90f, 360f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                drawArc(Brush.sweepGradient(listOf(Ag.ember, Ag.rose, Ag.violet, Ag.ember)), -90f, 360f * f, false, Offset(inset, inset),
                    Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
            Text("${(overall.fraction * 100).toInt()}%", style = Ag.title, color = Ag.text)
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text("${Fmt.count(overall.done)} of ${Fmt.count(overall.total)}", style = Ag.title, color = Ag.text)
            Text("saved posts moved", style = Ag.small, color = Ag.muted)
            Spacer(Modifier.height(8.dp))
            val bits = buildList {
                if (today > 0) add("$today today")
                if (scoped.remaining > 0) add("${scoped.remaining} left in ${scope.label()}")
                if (scoped.remaining > 0) add(if (etaMin < 1) "under a minute" else "~$etaMin min")
            }
            Text(bits.joinToString(" · "), style = Ag.micro, color = Ag.faint)
        }
    }
}

@Composable
private fun Segmented(options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Ag.s2).padding(3.dp)) {
        options.forEach { (k, label) ->
            val on = k == value
            Text(label, style = Ag.small.semibold, color = if (on) Ag.bg else Ag.text,
                modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) Ag.text else Color.Transparent).pressable { onChange(k) }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
}

@Composable
private fun Tip(mode: String, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).border(1.dp, Ag.line, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text("How it works", style = Ag.heading, color = Ag.text)
        Spacer(Modifier.height(8.dp))
        val steps = if (mode == "app") listOf(
            "Sign in to your new account in your Instagram app (official or another one; pick it under Open posts with).",
            "Tap Open & save. The post opens in that app.",
            "Tap the bookmark. Long-press it to pick a collection.",
            "Swipe back. Afterglow ticks it off and opens the next one.",
        ) else listOf(
            "Sign in to your new account here (once).",
            "Tap Open & save. The post opens inside Afterglow.",
            "Tap the bookmark on the post, then Saved · Next.",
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
private fun CurrentCard(lib: Library, item: Transfer.Item, position: Int, total: Int, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp).testTag("currentItem")) {
        Text("NEXT UP · $position OF $total", style = Ag.micro, color = Ag.faint)
        Spacer(Modifier.height(8.dp))
        val post = item.post
        val track = item.track
        if (post != null) {
            Row(verticalAlignment = Alignment.Top) {
                PostCard(post, Modifier.width(112.dp)) { onOpen() }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.ownerUsername?.let { "@$it" } ?: "Instagram post", style = Ag.heading, color = Ag.text, maxLines = 1)
                    Text(listOfNotNull(if (post.kind == com.afterglow.core.PostKind.REEL) "Reel" else "Post", post.timeMs?.let { "saved " + Fmt.day(it) }).joinToString(" · "), style = Ag.micro, color = Ag.muted)
                    Spacer(Modifier.height(6.dp))
                    Caption(null, post.caption, lines = 3, color = Ag.text.copy(alpha = 0.85f))
                }
            }
            if (item.collections.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Save into", style = Ag.micro, color = Ag.muted)
                    item.collections.forEach { c ->
                        Row(Modifier.clip(RoundedCornerShape(8.dp)).background(Ag.s2).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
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
                Box(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(track.title, style = Ag.heading, color = Ag.text)
                    Text(track.artist, style = Ag.small, color = Ag.muted)
                    Text("Opens Instagram with the song name copied: paste in search → Audio → Save.", style = Ag.micro, color = Ag.faint)
                }
            }
        }
    }
}

/** Always within thumb reach at the bottom of the screen. */
@Composable
private fun ActionBar(mode: String, needsSignIn: Boolean, onOpen: () -> Unit, onSkip: () -> Unit, onAlready: () -> Unit, onSignIn: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Ag.bg, Ag.bg))).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(Ag.glow)
                .pressable(scaleDown = 0.98f, onClick = if (needsSignIn) onSignIn else onOpen).testTag("openSave"),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text(
                when { needsSignIn -> "Sign in to your new account"; mode == "app" -> "Open & save"; else -> "Open & save here" },
                style = Ag.bodyStrong.copy(fontSize = 16.sp), color = Color.White,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(Icons.Rounded.Check, "Already saved", Modifier.weight(1f), onAlready)
            SmallAction(Icons.Rounded.SkipNext, "Skip", Modifier.weight(1f), onSkip)
        }
    }
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(Ag.s2).pressable(onClick = onClick), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Ag.text, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = Ag.small.semibold, color = Ag.text)
    }
}

@Composable
private fun QueueRow(lib: Library, item: Transfer.Item, state: Transfer.State?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(scaleDown = 0.99f, onClick = onClick).padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (item.post != null) PostCard(item.post!!, Modifier.width(40.dp), aspect = 1f) { onClick() }
        else Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(Ag.s2), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = Ag.muted, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = Ag.body.copy(fontSize = 14.sp), color = Ag.text, maxLines = 1)
            val sub = item.post?.caption?.replace('\n', ' ')?.takeIf { it.isNotBlank() } ?: item.track?.artist ?: ""
            Text(sub, style = Ag.micro, color = Ag.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when (state) {
            Transfer.State.DONE -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Check, null, tint = Ag.ember, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Icon(Icons.AutoMirrored.Rounded.Undo, "Undo", tint = Ag.faint, modifier = Modifier.size(18.dp)) }
            Transfer.State.SKIPPED -> Text("Skipped · undo", style = Ag.micro, color = Ag.faint)
            null -> Text("Do now", style = Ag.micro, color = Ag.link)
        }
    }
}

@Composable
private fun Finished(scope: Scope, p: Transfer.Progress, onAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Ag.glow), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
        Spacer(Modifier.height(12.dp))
        Text(if (scope == Scope.Skipped) "Nothing skipped" else "${scope.label()} is done", style = Ag.title, color = Ag.text, textAlign = TextAlign.Center)
        if (p.skipped > 0) Text("${p.skipped} skipped — find them under Skipped.", style = Ag.small, color = Ag.muted)
        if (scope != Scope.AllSaved) { Spacer(Modifier.height(12.dp)); PillButton("Back to all saved", onClick = onAll) }
    }
}

// ------------------------------------------------------------------ in-app mode

/**
 * Everything inside Afterglow: the post page (signed in to your new account) fills the screen; tap the
 * bookmark on it, then "Saved · Next" and the next post loads in the same view.
 */
@Composable
fun TransferWebScreen(vm: AppViewModel, lib: Library, r: Route.TransferWeb) {
    val scope = rememberCoroutineScope()
    val io = remember { TransferStore(vm) }
    var index by remember { mutableIntStateOf(0) }
    var done by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val byKey = remember(lib) { Transfer.items(lib.export, Scope.AllSaved).associateBy { it.key } + lib.export.collections.flatMap { c -> Transfer.items(lib.export, Scope.Collection(c.name)) }.associateBy { it.key } }
    val item = r.keys.getOrNull(index)?.let { k -> byKey[k] ?: lib.allPosts[k]?.let { Transfer.Item(k, post = it) } }
    val url = item?.post?.url
    var view by remember { mutableStateOf<InstagramPageView?>(null) }
    LaunchedEffect(url, view) { val v = view ?: return@LaunchedEffect; if (url != null && v.web.url != url) { loading = true; v.web.loadUrl(url) } }

    fun advance(s: Transfer.State) {
        val it = item ?: return
        scope.launch { io.set(it.key, s) }
        if (s == Transfer.State.DONE) done++
        if (index < r.keys.size - 1) index++ else { vm.toast.value = "All done — $done saved"; vm.pop() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("${r.scopeLabel} · ${index + 1} of ${r.keys.size}", onBack = { vm.pop() }, subtitle = if (done > 0) "$done saved this session" else "Tap the bookmark on the post, then Saved · Next")
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            val f by animateFloatAsState((index.toFloat() / r.keys.size.coerceAtLeast(1)), tween(300), label = "bar")
            Box(Modifier.fillMaxWidth(f).height(2.dp).background(Ag.glow))
        }
        if (item?.collections?.isNotEmpty() == true) {
            Text("Save into: " + item.collections.joinToString(", "), style = Ag.small.semibold, color = Ag.ember, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (url == null) Empty("Nothing to open", "")
            else AndroidView(
                factory = { ctx -> InstagramPageView(ctx, url, { loading = it }, {}).also { view = it } },
                onRelease = { it.web.stopLoading(); it.web.destroy() },
                modifier = Modifier.fillMaxSize(),
            )
            if (loading) Box(Modifier.fillMaxWidth().height(2.dp).shimmer(Ag.rose.copy(alpha = 0.4f)))
        }
        Row(Modifier.fillMaxWidth().background(Ag.bg).navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(Icons.Rounded.SkipNext, "Skip", Modifier.weight(1f)) { advance(Transfer.State.SKIPPED) }
            Row(
                Modifier.weight(2f).height(44.dp).clip(RoundedCornerShape(12.dp)).background(Ag.glow).pressable { advance(Transfer.State.DONE) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Saved · Next", style = Ag.bodyStrong, color = Color.White)
            }
        }
    }
}

/** Entry card on Home and Profile, with live progress. */
@Composable
fun TransferCard(vm: AppViewModel, lib: Library) {
    var p by remember { mutableStateOf<Transfer.Progress?>(null) }
    LaunchedEffect(lib) {
        val st = withContext(Dispatchers.IO) { vm.store.db.transferStates() }
        p = Transfer.progress(Transfer.items(lib.export, Scope.AllSaved), st)
    }
    val pr = p
    val doneAll = pr != null && pr.total > 0 && pr.remaining == 0
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Ag.s1).border(1.dp, Ag.line, RoundedCornerShape(18.dp))
            .pressable { vm.push(Route.Transfer) }.padding(14.dp).testTag("transferCard"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Ag.glow), contentAlignment = Alignment.Center) {
            Icon(if (doneAll) Icons.Rounded.Check else Icons.Rounded.Bookmark, null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (doneAll) "All saves moved" else "Move saves to your new account", style = Ag.bodyStrong, color = Ag.text)
            Text(
                when {
                    pr == null -> " "
                    pr.done + pr.skipped == 0 -> "${Fmt.count(pr.total)} posts · one tap each, auto-advances"
                    else -> "${Fmt.count(pr.done)} of ${Fmt.count(pr.total)} done · ${Fmt.count(pr.remaining)} to go"
                }, style = Ag.small, color = Ag.muted,
            )
            if (pr != null && pr.done + pr.skipped > 0 && !doneAll) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ag.s3)) {
                    Box(Modifier.fillMaxWidth(pr.fraction).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Ag.glow))
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AppPicker(current: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { linkApps(ctx) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Ag.s1) {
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
