package com.afterglow.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afterglow.app.R
import kotlinx.coroutines.delay

@Composable
fun AppRoot(vm: AppViewModel, locked: Boolean, lockError: String?, onUnlock: () -> Unit, onSecureChanged: () -> Unit) {
    val state by vm.state.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.import(uri) }
    val pick = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    Box(Modifier.fillMaxSize().background(Ag.bg)) {
        when (val s = state) {
            UiState.Loading -> {}
            is UiState.Welcome -> Welcome(s.note, pick)
            is UiState.Importing -> Importing(s)
            is UiState.Ready -> Main(vm, s, pick, onSecureChanged)
        }
        if (locked) LockScreen(lockError, onUnlock)
        val toast by vm.toast.collectAsState()
        toast?.let { msg ->
            LaunchedEffect(msg) { delay(3500); vm.toast.value = null }
            Snackbar(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) { Text(msg) }
        }
    }
}

@Composable
fun Wordmark(size: Int = 26) {
    Text(
        "Afterglow",
        style = androidx.compose.ui.text.TextStyle(brush = Ag.glow, fontFamily = Ag.font, fontWeight = FontWeight.Bold, fontSize = size.sp, letterSpacing = (-0.5).sp),
    )
}

@Composable
private fun Welcome(note: String?, pick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(140.dp)
            .clip(RoundedCornerShape(36.dp)).background(Brush.verticalGradient(listOf(Color(0xFF120E24), Color(0xFF3A1838), Color(0xFF8A3426)))))
        Spacer(Modifier.height(20.dp))
        Wordmark(34)
        Spacer(Modifier.height(10.dp))
        Text(
            "Revisit your messages, saved posts, music and stories from your Instagram data export.",
            color = Ag.muted, textAlign = TextAlign.Center, fontSize = 15.sp,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = pick, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ag.rose),
        ) {
            Icon(Icons.Outlined.FolderZip, null); Spacer(Modifier.width(10.dp))
            Text("Choose export (.zip)", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Use the zip from Instagram's \"Download your information\" in HTML format. It's read on this phone only, " +
                "then stored encrypted. Nothing is uploaded.",
            color = Ag.faint, textAlign = TextAlign.Center, fontSize = 12.sp,
        )
        if (note != null) {
            Spacer(Modifier.height(18.dp))
            Text(note, color = Ag.ember, textAlign = TextAlign.Center, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Importing(s: UiState.Importing) {
    Column(
        Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Wordmark(30)
        Spacer(Modifier.height(24.dp))
        LinearProgressIndicator(
            progress = { s.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = Ag.rose, trackColor = Ag.line,
        )
        Spacer(Modifier.height(12.dp))
        Text(s.status, color = Ag.muted, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Text("Keep the app open until this finishes.", color = Ag.faint, fontSize = 12.sp)
    }
    BackHandler {}
}

@Composable
private fun LockScreen(error: String?, onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Ag.bg).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Lock, null, tint = Ag.ember, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Wordmark(28)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlock, colors = ButtonDefaults.buttonColors(containerColor = Ag.rose)) { Text("Unlock") }
        if (error != null) { Spacer(Modifier.height(12.dp)); Text(error, color = Ag.muted, fontSize = 12.sp) }
    }
    BackHandler {}
}

@Composable
private fun Main(vm: AppViewModel, s: UiState.Ready, pick: () -> Unit, onSecureChanged: () -> Unit) {
    val routes by vm.routes.collectAsState()
    val tab by vm.tab.collectAsState()
    BackHandler(enabled = routes.isNotEmpty() || tab != Tab.Home) {
        if (!vm.pop()) vm.tab.value = Tab.Home
    }
    // Only the top screen is composed (so videos and web pages underneath stop), but each screen's scroll
    // position and other saveable state is kept for when you come back to it.
    val holder = rememberSaveableStateHolder()
    AnimatedContent(
        targetState = routes,
        contentKey = { it.size },
        transitionSpec = {
            val forward = targetState.size >= initialState.size
            (slideInHorizontally { if (forward) it / 4 else -it / 4 } + fadeIn()) togetherWith
                (slideOutHorizontally { if (forward) -it / 4 else it / 4 } + fadeOut())
        },
        label = "routes",
        modifier = Modifier.fillMaxSize(),
    ) { stack ->
        val top = stack.lastOrNull()
        Box(Modifier.fillMaxSize().background(Ag.bg)) {
            if (top == null) holder.SaveableStateProvider("tabs") { Tabs(vm, s.lib, tab) }
            else holder.SaveableStateProvider("r${stack.size}:${top::class.simpleName}") {
                RouteScreen(vm, s.lib, top, pick, onSecureChanged)
            }
        }
    }
}

@Composable
private fun RouteScreen(vm: AppViewModel, lib: com.afterglow.app.data.Library, r: Route, pick: () -> Unit, onSecureChanged: () -> Unit) {
    when (r) {
        Route.Inbox -> InboxScreen(vm, lib)
        is Route.Thread -> ThreadScreen(vm, lib, r)
        is Route.Posts -> PostPagerScreen(vm, lib, r)
        is Route.Grid -> GridScreen(vm, lib, r)
        is Route.Stories -> StoryViewer(vm, lib, r.start)
        is Route.Photos -> PhotoViewer(vm, lib, r)
        is Route.InstaWeb -> InstaWebScreen(vm, r)
        is Route.People -> PeopleScreen(vm, lib, r.listIndex)
        Route.Activity -> ActivityScreen(vm, lib)
        Route.Comments -> CommentsScreen(vm, lib)
        Route.Searches -> SearchesScreen(vm, lib)
        Route.Settings -> SettingsScreen(vm, lib, pick, onSecureChanged)
        Route.SignIn -> SignInScreen(vm)
    }
}
