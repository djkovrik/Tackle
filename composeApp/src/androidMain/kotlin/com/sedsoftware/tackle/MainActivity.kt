package com.sedsoftware.tackle

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import com.arkivanov.decompose.defaultComponentContext
import com.arkivanov.essenty.instancekeeper.getOrCreateSimple
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.push.CHANNEL
import com.sedsoftware.tackle.push.PUSH_ID
import com.sedsoftware.tackle.push.PUSH_TAP
import com.sedsoftware.tackle.push.canRequest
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

    private lateinit var root: RootComponent
    private val push get() = (application as TackleApp).push
    private val requestPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        updatePermission(requestFinished = true)
    }
    private val settings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updatePermission()
    }
    private val controller = object : PushController {
        override val state get() = push.state
        override fun refresh() {
            updatePermission()
            push.refresh()
        }
        override fun enable(code: String, alerts: Set<String>, policy: String) = push.enable(code, alerts, policy)
        override fun update(alerts: Set<String>, policy: String) = push.update(alerts, policy)
        override fun disable() = push.disable()
        override fun permission() {
            val displayed = state.value.permission
            updatePermission()
            if (Build.VERSION.SDK_INT >= 33 && displayed == state.value.permission && displayed.canRequest()) {
                requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        override fun openSettings() {
            updatePermission()
            openNotificationSettings(state.value.permission == PushPermissionAction.CHANNEL_SETTINGS)
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermission()
    }

    private fun updatePermission(requestFinished: Boolean = false) {
        val rationale = Build.VERSION.SDK_INT >= 33 &&
            shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        push.permissionChanged(rationale, requestFinished)
    }

    private fun openNotificationSettings(channelBlocked: Boolean) {
        val destinations = buildList {
            if (Build.VERSION.SDK_INT >= 26) {
                if (channelBlocked) add(
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL)
                )
                add(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
            }
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        for (destination in destinations) {
            try {
                settings.launch(destination)
                return
            } catch (_: ActivityNotFoundException) {
                // Some devices omit the channel or app notification settings screen.
            } catch (_: SecurityException) {
                // A vendor settings screen can be private. Try the next destination.
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTap(intent)
    }

    private fun handleTap(intent: Intent) {
        if (intent.action != PUSH_TAP) return
        val id = intent.getStringExtra(PUSH_ID) ?: return
        intent.removeExtra(PUSH_ID)
        if (push.current(id)) root.openPushNotifications { push.current(id) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FileKit.init(this)

        val componentContext = defaultComponentContext()
        // The pending flow and the retained auth store must share the same result stream after recreation.
        val authFlowFactory = componentContext.instanceKeeper.getOrCreateSimple {
            AndroidCodeAuthFlowFactory(useWebView = false)
        }
        val dialogSettings = createDialogSettings()

        root = RootComponentFactory(
            componentContext = componentContext,
            context = applicationContext,
            platformTools = PlatformToolsFactory(applicationContext),
            authFlowFactory = BrowserFlowFactory(authFlowFactory),
            dispatchers = DefaultDispatchers,
            onSessionReady = {
                push.refresh()
                push.rotate()
            },
            onSessionEnded = { push.disable() },
        )

        authFlowFactory.registerActivity(this)
        handleTap(intent)

        setContent {
            TackleTheme {
                CompositionLocalProvider(
                    LocalFileKitDialogSettings provides dialogSettings,
                    LocalPushController provides controller,
                ) {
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
