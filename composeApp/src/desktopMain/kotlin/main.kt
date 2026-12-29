import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.extensions.compose.lifecycle.LifecycleController
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.github.panpf.sketch.PlatformContext
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.Sketch
import com.github.panpf.sketch.cache.MemoryCache
import com.github.panpf.sketch.fetch.KtorHttpUriFetcher
import com.github.panpf.sketch.fetch.internal.KtorHttpUriFetcherProvider
import com.github.panpf.sketch.http.KtorStack
import com.sedsoftware.tackle.DefaultDispatchers
import com.sedsoftware.tackle.DesktopAuthFlowFactory
import com.sedsoftware.tackle.PlatformToolsFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.root.RootComponentFactory
import com.sedsoftware.tackle.runOnUiThread
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMacOSSettings
import io.ktor.client.HttpClient
import javax.imageio.ImageIO

fun main() {
    val lifecycle = LifecycleRegistry()
    val root = runOnUiThread {
        RootComponentFactory(
            componentContext = DefaultComponentContext(lifecycle = lifecycle),
            platformTools = PlatformToolsFactory(),
            authFlowFactory = DesktopAuthFlowFactory(),
            dispatchers = DefaultDispatchers,
        )
    }

    SingletonSketch.setSafe {
        Sketch.Builder(PlatformContext.INSTANCE).apply {
            memoryCache(
                MemoryCache.Builder(PlatformContext.INSTANCE)
                    .maxSizePercent(percent = 0.5)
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

    application {
        val windowState = rememberWindowState()
        val windowIcon = remember {
            val resource = requireNotNull(Thread.currentThread().contextClassLoader.getResource("tackle.png"))
            BitmapPainter(ImageIO.read(resource).toComposeImageBitmap())
        }
        Window(
            onCloseRequest = { root.windowClose.request(::exitApplication) },
            state = windowState,
            title = "Tackle",
            icon = windowIcon,
        ) {
            LifecycleController(lifecycle, windowState, LocalWindowInfo.current)
            val dialogSettings = createDialogSettings(window)
            TackleTheme {
                CompositionLocalProvider(LocalFileKitDialogSettings provides dialogSettings) {
                    RootContent(component = root, shimmerEnabled = true)
                }
            }
        }
    }
}

private fun createDialogSettings(window: ComposeWindow): FileKitDialogSettings {
    return FileKitDialogSettings(
        parentWindow = window,
        macOS = FileKitMacOSSettings(
            canCreateDirectories = true
        )
    )
}
