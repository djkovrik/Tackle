package com.sedsoftware.tackle

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import com.arkivanov.decompose.defaultComponentContext
import com.arkivanov.essenty.instancekeeper.getOrCreateSimple
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponentFactory
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.init
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.appsupport.AndroidCodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FileKit.init(this)

        val componentContext = defaultComponentContext()
        // The pending flow and the retained auth store must share the same result stream after recreation.
        val authFlowFactory = componentContext.instanceKeeper.getOrCreateSimple {
            AndroidCodeAuthFlowFactory(useWebView = false)
        }
        val dialogSettings = createDialogSettings()

        val root: RootComponent = RootComponentFactory(
            componentContext = componentContext,
            context = applicationContext,
            platformTools = PlatformToolsFactory(applicationContext),
            authFlowFactory = BrowserFlowFactory(authFlowFactory),
            dispatchers = DefaultDispatchers,
        )

        authFlowFactory.registerActivity(this)

        setContent {
            TackleTheme {
                CompositionLocalProvider(LocalFileKitDialogSettings provides dialogSettings) {
                    RootContent(component = root)
                }
            }
        }
    }

    private fun createDialogSettings(): FileKitDialogSettings {
        return FileKitDialogSettings.createDefault()
    }
}

private class BrowserFlowFactory(
    private val factory: AndroidCodeAuthFlowFactory,
) : CodeAuthFlowFactory {
    override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
        override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse =
            withContext(Dispatchers.Main.immediate) {
                // A cancelled launch can deliver a late result to OIDC's retained StateFlow.
                factory.authRequestLauncher.resultFlow.value = null
                factory.createAuthFlow(client).getAuthorizationCode(request)
            }
    }
}
