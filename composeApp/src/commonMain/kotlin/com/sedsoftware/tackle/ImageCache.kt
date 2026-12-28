package com.sedsoftware.tackle

import com.github.panpf.sketch.Sketch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

internal suspend fun Sketch.imageCacheBytes(): Long = withContext(Dispatchers.IO) {
    downloadCache.size + resultCache.size
}

internal suspend fun Sketch.clearImageCaches() {
    withContext(Dispatchers.IO) {
        downloadCache.clear()
        resultCache.clear()
        // Sketch logs disk eviction failures internally. Let the caller offer a retry.
        check(downloadCache.size == 0L && resultCache.size == 0L) { "Image files remain in the cache" }
    }
    withContext(Dispatchers.Main.immediate) {
        memoryCache.clear()
    }
}
