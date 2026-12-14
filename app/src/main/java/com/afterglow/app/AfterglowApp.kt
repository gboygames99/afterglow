package com.afterglow.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.crossfade
import com.afterglow.app.data.Store
import com.afterglow.app.media.FrameFetcher
import com.afterglow.app.media.VaultFetcher
import com.afterglow.app.media.VaultFrameKeyer
import com.afterglow.app.media.VaultImageKeyer

class AfterglowApp : Application(), SingletonImageLoader.Factory {
    val store: Store by lazy { Store(this) }

    /** One image loader for the app: vault photos and video frames, memory cache only (nothing decrypted hits disk). */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(VaultFetcher.Factory(store.vault))
            add(FrameFetcher.Factory(store.vault))
            add(VaultImageKeyer())
            add(VaultFrameKeyer())
        }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
        .diskCache(null)
        .crossfade(180)
        .build()
}
