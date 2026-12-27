package com.sedsoftware.tackle

import android.app.Application
import com.github.panpf.sketch.PlatformContext
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.Sketch
import com.github.panpf.sketch.cache.MemoryCache
import com.github.panpf.sketch.fetch.KtorHttpUriFetcher
import com.github.panpf.sketch.fetch.internal.KtorHttpUriFetcherProvider
import com.github.panpf.sketch.http.KtorStack
import com.sedsoftware.tackle.crash.CrashConsent
import com.sedsoftware.tackle.crash.createCrashReports
import com.sedsoftware.tackle.push.createPushManager
import com.sedsoftware.tackle.push.messagingAutoInit
import io.ktor.client.HttpClient

class TackleApp : Application(), SingletonSketch.Factory {
    private val autoInit by lazy { messagingAutoInit(this) }
    internal val push by lazy { createPushManager(this, autoInit) }
    internal val crashConsent by lazy { CrashConsent(createCrashReports()) }

    override fun onCreate() {
        super.onCreate()
        autoInit.onStartup()
    }

    override fun createSketch(context: PlatformContext): Sketch =
        Sketch.Builder(this).apply {
            memoryCache(
                MemoryCache.Builder(context)
                    .maxSizePercent(0.5)
                    .build()
            )

            addIgnoreFetcherProvider(KtorHttpUriFetcherProvider::class)
            addComponents {
                val httpClient = HttpClient {}
                val httpStack = KtorStack(httpClient)
                addFetcher(KtorHttpUriFetcher.Factory(httpStack))
            }
        }.build()
}
