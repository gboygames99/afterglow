package com.afterglow.app

import android.app.Application
import com.afterglow.app.data.Store

class AfterglowApp : Application() {
    val store: Store by lazy { Store(this) }
}
