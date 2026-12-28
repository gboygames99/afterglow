package com.afterglow.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.afterglow.app.AfterglowApp
import com.afterglow.app.data.Importer
import com.afterglow.app.data.Library
import coil3.SingletonImageLoader
import com.afterglow.core.PostRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState {
    data object Loading : UiState
    data class Welcome(val note: String? = null) : UiState
    data class Importing(val status: String, val progress: Float) : UiState
    data class Ready(val lib: Library) : UiState
}

/** Screens stacked over the tabs. */
sealed interface Route {
    data class Thread(val id: String, val focusIndex: Int? = null) : Route
    data class Viewer(val title: String, val posts: List<PostRef>, val start: Int, val origin: String? = null) : Route
    data class Grid(val title: String, val posts: List<PostRef>) : Route
    data class Stories(val start: Int) : Route
    data class Photos(val paths: List<String>, val start: Int) : Route
    data class InstaWeb(val url: String, val title: String) : Route
    data class People(val listIndex: Int) : Route
    data object Music : Route
    data object Activity : Route
    data object Comments : Route
    data object Searches : Route
    data object Settings : Route
    data object SignIn : Route
    data object Transfer : Route
    data object Rewind : Route
    data class TransferWeb(val keys: List<String>, val scopeLabel: String) : Route
}

enum class Tab { Home, Reels, Messages, Search, Profile }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val store = (app as AfterglowApp).store

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state: StateFlow<UiState> = _state

    val routes = MutableStateFlow<List<Route>>(emptyList())
    val tab = MutableStateFlow(Tab.Home)

    /** Tapping the tab you're already on scrolls it back to the top. */
    val reselect = kotlinx.coroutines.flow.MutableSharedFlow<Tab>(extraBufferCapacity = 4)

    // ---------- in-app updates (only when asked) ----------
    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data object UpToDate : UpdateState
        data class Available(val a: com.afterglow.app.update.Updater.Available) : UpdateState
        data class Downloading(val a: com.afterglow.app.update.Updater.Available, val progress: Float) : UpdateState
        data class Error(val message: String) : UpdateState
    }
    val update = MutableStateFlow<UpdateState>(UpdateState.Idle)

    fun checkForUpdate() = viewModelScope.launch {
        update.value = UpdateState.Checking
        update.value = try {
            com.afterglow.app.update.Updater.check(getApplication())?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
        } catch (e: Exception) {
            UpdateState.Error(if (e is java.io.IOException) "Couldn't connect. Check your internet connection." else e.message ?: "Couldn't check for updates.")
        }
    }

    fun installUpdate(a: com.afterglow.app.update.Updater.Available) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        try {
            update.value = UpdateState.Downloading(a, 0f)
            val apk = com.afterglow.app.update.Updater.download(ctx, a) { p -> update.value = UpdateState.Downloading(a, p) }
            update.value = UpdateState.Available(a)
            com.afterglow.app.update.Updater.install(ctx, apk)
        } catch (e: Exception) {
            update.value = UpdateState.Error(if (e is java.io.IOException) "The download was interrupted. Try again." else e.message ?: "The update failed.")
        }
    }

    /** The post last shown in the viewer, so a grid can scroll to it when you come back. */
    val lastViewed = MutableStateFlow<Pair<String, String>?>(null)

    fun selectTab(t: Tab) {
        if (tab.value == t) reselect.tryEmit(t) else tab.value = t
    }

    init { reload() }

    private fun reload(note: String? = null) {
        viewModelScope.launch {
            _state.value = withContext(Dispatchers.IO) {
                val dropped = store.dropUnfinishedImport()
                if (store.hasData()) UiState.Ready(store.load())
                else UiState.Welcome(note ?: if (dropped) "The last import didn't finish, so it was cleared. Please pick the zip again." else null)
            }
        }
    }

    fun import(uri: Uri) {
        if (_state.value is UiState.Importing) return
        val previous = _state.value
        _state.value = UiState.Importing("Starting", 0f)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    SingletonImageLoader.get(getApplication()).memoryCache?.clear()
                    Importer(getApplication(), store).run(uri) { s, p -> _state.value = UiState.Importing(s, p) }
                    store.load()
                }
            }
            result.fold(
                onSuccess = { routes.value = emptyList(); tab.value = Tab.Home; _state.value = UiState.Ready(it) },
                onFailure = { e ->
                    val msg = e.message ?: "Import failed."
                    withContext(Dispatchers.IO) { store.dropUnfinishedImport() }
                    _state.value = if (previous is UiState.Ready && withContext(Dispatchers.IO) { store.hasData() }) previous
                        else UiState.Welcome(msg)
                    if (previous is UiState.Ready) toast.value = msg
                },
            )
        }
    }

    val toast = MutableStateFlow<String?>(null)

    fun setMe(name: String) {
        viewModelScope.launch {
            val lib = withContext(Dispatchers.IO) { store.db.setMeta("me", name); store.load() }
            _state.value = UiState.Ready(lib)
        }
    }

    fun deleteEverything() {
        transfer.resetAll()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.deleteEverything(); SingletonImageLoader.get(getApplication()).memoryCache?.clear() }
            routes.value = emptyList()
            _state.value = UiState.Welcome("Everything was deleted from this phone.")
        }
    }

    /** Progress of moving saves to a new account (shared by all screens). */
    val transfer: TransferModel by lazy { TransferModel(store, viewModelScope).also { it.reload() } }

    fun currentLibrary(): Library? = (_state.value as? UiState.Ready)?.lib

    fun push(r: Route) { routes.value = routes.value + r }
    fun pop(): Boolean {
        if (routes.value.isEmpty()) return false
        routes.value = routes.value.dropLast(1); return true
    }
    fun replaceTop(r: Route) { routes.value = routes.value.dropLast(1) + r }
}
