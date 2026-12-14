package com.afterglow.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.afterglow.app.ui.UiState
import com.afterglow.app.web.WebPool
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import com.afterglow.app.security.AppLock
import com.afterglow.app.ui.AfterglowTheme
import com.afterglow.app.ui.AppRoot
import com.afterglow.app.ui.AppViewModel

class MainActivity : FragmentActivity() {
    private val vm: AppViewModel by viewModels()
    private val locked = mutableStateOf(false)
    private var backgroundAt = 0L
    private var lockError = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Keep the launch screen until the library is loaded, so the first frame is the real app, not a blank one.
        installSplashScreen().setKeepOnScreenCondition { vm.state.value is UiState.Loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Load the WebView engine while idle, so the first post opens fast.
        WebPool.warmUp(this)
        applySecureFlag()
        val store = (application as AfterglowApp).store
        if (savedInstanceState == null) locked.value = store.prefs.appLock && AppLock.canUse(this)
        setContent {
            AfterglowTheme {
                AppRoot(
                    vm = vm,
                    locked = locked.value,
                    lockError = lockError.value,
                    onUnlock = ::unlock,
                    onSecureChanged = ::applySecureFlag,
                )
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) {
            val uri: Uri = i.data ?: return
            vm.import(uri)
            setIntent(Intent(this, MainActivity::class.java))
        }
    }

    fun applySecureFlag() {
        val store = (application as AfterglowApp).store
        if (store.prefs.secureScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun unlock() {
        lockError.value = null
        AppLock.prompt(this, onSuccess = { locked.value = false }, onFail = { lockError.value = it })
    }

    override fun onStart() {
        super.onStart()
        val store = (application as AfterglowApp).store
        if (store.prefs.appLock && backgroundAt > 0 && SystemClock.elapsedRealtime() - backgroundAt > 30_000 && AppLock.canUse(this)) {
            locked.value = true
        }
        if (locked.value) unlock()
    }

    override fun onStop() {
        super.onStop()
        backgroundAt = SystemClock.elapsedRealtime()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Plain copies made for the video/voice player live only in private cache; drop them when leaving.
        if (isFinishing) { (application as AfterglowApp).store.vault.clearPlayCache(); WebPool.clear() }
    }
}
