package com.afterglow.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.data.Library
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AppRoot(vm: AppViewModel, locked: Boolean, lockError: String?, onUnlock: () -> Unit, onSecureChanged: () -> Unit) {
    val state by vm.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.import(uri) }
    val pick = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    Box(Modifier.fillMaxSize().background(Ag.bg)) {
        Backdrop()
        AnimatedContent(
            targetState = state, contentKey = { it::class },
            transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(200)) }, label = "state",
        ) { s ->
            when (s) {
                UiState.Loading -> Box(Modifier.fillMaxSize())
                is UiState.Welcome -> Welcome(s.note, pick)
                is UiState.Importing -> Importing(s)
                is UiState.Ready -> Main(vm, s.lib, pick, onSecureChanged)
            }
        }
        if (locked) LockScreen(lockError, onUnlock)
        val toast by vm.toast.collectAsState()
        toast?.let { msg ->
            LaunchedEffect(msg) { delay(2600); vm.toast.value = null }
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp)
                    .glass(RoundedCornerShape(14.dp), strong = true).background(Ag.s3).padding(horizontal = 18.dp, vertical = 12.dp),
            ) { Text(msg, style = Ag.small.semibold, color = Ag.text) }
        }
    }
}

@Composable
fun Wordmark(size: Int = 26) {
    Text("Afterglow", style = androidx.compose.ui.text.TextStyle(brush = Ag.glow, fontFamily = Ag.font, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = size.sp, letterSpacing = (-0.8).sp))
}

@Composable
private fun Welcome(note: String?, pick: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp)) {
        Spacer(Modifier.weight(1f))
        BrandMark(84.dp)
        Spacer(Modifier.height(28.dp))
        Text("Your Instagram,\nafter it's gone.", style = Ag.display.copy(fontSize = 34.sp, lineHeight = 40.sp), color = Ag.text)
        Spacer(Modifier.height(12.dp))
        Text("Open your data export once. Afterglow rebuilds your chats, saved posts, music and stories — privately, on this phone.", style = Ag.body, color = Ag.muted)
        Spacer(Modifier.height(28.dp))
        Feature(Icons.Rounded.ChatBubble, "Every chat, with photos and voice notes")
        Feature(Icons.Rounded.Bookmark, "Saved posts, reels and collections")
        Feature(Icons.Rounded.MusicNote, "Saved music and your stories")
        Feature(Icons.Rounded.Shield, "Encrypted on device. Nothing uploaded.")
        Spacer(Modifier.weight(1f))
        if (note != null) {
            Text(note, style = Ag.small, color = Ag.ember, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp))
        }
        PillButton("Choose export (.zip)", Modifier.fillMaxWidth().height(54.dp), primary = true, onClick = pick)
        Spacer(Modifier.height(12.dp))
        Text("Instagram → Accounts Center → Download your information → HTML format", style = Ag.micro, color = Ag.faint, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Ag.s2), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Ag.ember, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = Ag.body, color = Ag.text)
    }
}

@Composable
private fun Importing(s: UiState.Importing) {
    val p by androidx.compose.animation.core.animateFloatAsState(s.progress.coerceIn(0f, 1f), tween(400), label = "p")
    Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        BrandMark(72.dp)
        Spacer(Modifier.height(28.dp))
        Text("Rebuilding your account", style = Ag.title, color = Ag.text)
        Spacer(Modifier.height(20.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Ag.s2)) {
            Box(Modifier.fillMaxWidth(p).height(6.dp).cyanGlow(RoundedCornerShape(3.dp)).clip(RoundedCornerShape(3.dp)).background(Ag.glow))
        }
        Spacer(Modifier.height(12.dp))
        Text(s.status, style = Ag.small, color = Ag.muted)
        Spacer(Modifier.height(4.dp))
        Text("Keep Afterglow open until this finishes.", style = Ag.micro, color = Ag.faint)
    }
    BackHandler {}
}

@Composable
private fun LockScreen(error: String?, onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize()) { Backdrop() }
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.Lock, null, tint = Ag.ember, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(18.dp))
        Wordmark(28)
        Spacer(Modifier.height(28.dp))
        PillButton("Unlock", primary = true, onClick = onUnlock)
        if (error != null) { Spacer(Modifier.height(12.dp)); Text(error, style = Ag.small, color = Ag.muted) }
    }
    BackHandler {}
}

@Composable
private fun Main(vm: AppViewModel, lib: Library, pick: () -> Unit, onSecureChanged: () -> Unit) {
    val routes by vm.routes.collectAsState()
    val tab by vm.tab.collectAsState()
    val scope = rememberCoroutineScope()
    val back = remember { Animatable(0f) }
    var backSwipe by remember { mutableStateOf(false) }

    // Back from re-saving a post in another app, even if Android restarted Afterglow meanwhile:
    // go straight back to the transfer screen, which asks whether you saved it.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && vm.store.prefs.transferAwaiting.isNotEmpty() &&
                vm.routes.value.lastOrNull() != Route.Transfer) {
                vm.routes.value = vm.routes.value.filter { it != Route.Transfer } + Route.Transfer
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    // System back on a tab other than Home goes to Home first, like Instagram.
    BackHandler(enabled = routes.isEmpty() && tab != Tab.Home) { vm.tab.value = Tab.Home }
    // Predictive back: the screen follows your thumb, then lets go.
    PredictiveBackHandler(enabled = routes.isNotEmpty()) { events ->
        try {
            events.collect { back.snapTo(it.progress) }
            backSwipe = true
            vm.pop()
            back.snapTo(0f)
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, tween(220)) }
            throw e
        }
    }

    // Only the top screen is composed, so videos and web pages underneath stop; each screen's scroll
    // position is kept for when you come back.
    val holder = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = routes,
        contentKey = { it.size },
        transitionSpec = {
            val forward = targetState.size >= initialState.size
            val t: ContentTransform = when {
                backSwipe -> EnterTransition.None togetherWith (fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.86f))
                forward -> (slideInHorizontally(tween(340, easing = Ag.emphasizedDecel)) { it / 5 } + fadeIn(tween(240))) togetherWith
                    (slideOutHorizontally(tween(340, easing = Ag.emphasized)) { -it / 10 } + fadeOut(tween(200)))
                else -> (slideInHorizontally(tween(300, easing = Ag.emphasizedDecel)) { -it / 10 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(260, easing = Ag.emphasizedAccel)) { it / 5 } + fadeOut(tween(200)))
            }
            backSwipe = false
            t
        },
        label = "routes",
        modifier = Modifier.fillMaxSize(),
    ) { stack ->
        val top = stack.lastOrNull()
        val p = if (stack === routes) back.value else 0f
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                if (p > 0f) {
                    val s = 1f - 0.12f * p
                    scaleX = s; scaleY = s
                    translationX = size.width * 0.06f * p
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    shape = RoundedCornerShape((28 * p).dp)
                    clip = true
                }
            },
        ) {
            // Each screen carries its own sky, so screens never show through each other mid-transition.
            Backdrop()
            if (top == null) holder.SaveableStateProvider("tabs") { Tabs(vm, lib, tab) }
            else holder.SaveableStateProvider("r${stack.size}:${top::class.simpleName}") { RouteScreen(vm, lib, top, pick, onSecureChanged) }
            if (p > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f * p)))
        }
    }
}

@Composable
private fun RouteScreen(vm: AppViewModel, lib: Library, r: Route, pick: () -> Unit, onSecureChanged: () -> Unit) {
    when (r) {
        is Route.Thread -> ThreadScreen(vm, lib, r)
        is Route.Viewer -> PostViewer(vm, lib, r.posts, r.start, r.title, inTab = false, origin = r.origin)
        is Route.Grid -> GridScreen(vm, lib, r)
        is Route.Stories -> StoryViewer(vm, lib, r.start)
        is Route.Photos -> PhotoViewer(vm, lib, r)
        is Route.InstaWeb -> InstaWebScreen(vm, r)
        is Route.People -> PeopleScreen(vm, lib, r.listIndex)
        Route.Music -> MusicScreen(vm, lib)
        Route.Activity -> ActivityScreen(vm, lib)
        Route.Comments -> CommentsScreen(vm, lib)
        Route.Searches -> SearchesScreen(vm, lib)
        Route.Settings -> SettingsScreen(vm, lib, pick, onSecureChanged)
        Route.SignIn -> SignInScreen(vm)
        Route.Transfer -> TransferScreen(vm, lib)
        Route.Rewind -> RewindScreen(vm, lib)
        is Route.TransferWeb -> TransferWebScreen(vm, lib, r)
    }
}
