package com.afterglow.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.afterglow.app.data.Store
import com.afterglow.core.Transfer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * The single source of truth for "move saves to a new account". Lives in the ViewModel, so every screen
 * (list, in-app mode, Home card) sees the same progress, and every change reads the *current* state —
 * never a copy taken earlier (that was what made items come back and the order restart).
 */
class TransferModel(private val store: Store, private val scope: CoroutineScope) {
    var states by mutableStateOf<Map<String, Transfer.State>>(emptyMap()); private set
    var loaded by mutableStateOf(false); private set
    var today by mutableIntStateOf(0); private set

    /** The item you opened in another app; when you come back we ask whether you saved it. */
    var asking by mutableStateOf<String?>(null); private set

    fun reload() {
        scope.launch {
            val (s, t) = withContext(Dispatchers.IO) { store.db.transferStates() to countToday() }
            states = s; today = t; loaded = true
        }
    }

    private fun countToday() = store.db.transferDoneSince(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())

    fun set(key: String, state: Transfer.State?) {
        states = if (state == null) states - key else states + (key to state)
        if (asking == key) asking = null
        scope.launch {
            val t = withContext(Dispatchers.IO) { store.db.setTransfer(key, state); countToday() }
            today = t
        }
    }

    /** Remembered on disk too, so the question still comes if Android closed Afterglow meanwhile. */
    fun opened(key: String) {
        store.prefs.transferAwaiting = key
    }

    /** Called when Afterglow comes back to the front. */
    fun onResume() {
        val k = store.prefs.transferAwaiting
        if (k.isNotEmpty()) {
            store.prefs.transferAwaiting = ""
            if (states[k] == null) asking = k
        }
    }

    fun dismissAsk() { asking = null }

    fun resetAll() {
        states = emptyMap()
        scope.launch { withContext(Dispatchers.IO) { store.db.clearTransfer() }; today = 0 }
    }
}

/** Test hook: instrumented tests replace "open in another app" so no real app or network is involved. */
object TransferHooks {
    @Volatile var opener: ((String) -> Boolean)? = null
}
