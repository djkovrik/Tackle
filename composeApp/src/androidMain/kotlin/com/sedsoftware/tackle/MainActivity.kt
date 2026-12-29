package com.sedsoftware.tackle

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import com.arkivanov.decompose.defaultComponentContext
import com.arkivanov.essenty.instancekeeper.getOrCreateSimple
import com.sedsoftware.tackle.ads.LaunchAds
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.preferences.CrashReportDialog
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.push.AndroidPushController
import com.sedsoftware.tackle.push.CHANNEL
import com.sedsoftware.tackle.push.PUSH_ID
import com.sedsoftware.tackle.push.PUSH_TAP
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponentFactory
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.init
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.appsupport.HandleRedirectActivity
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import java.lang.ref.WeakReference
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var root: RootComponent
    private val ads = LaunchAds(this)
    private var startAds: (() -> Unit)? = null

    override fun onPostResume() {
        super.onPostResume()
        startAds?.invoke()
        startAds = null
    }

    override fun onPause() {
        ads.pause()
        super.onPause()
    }
    private val push get() = (application as TackleApp).push
    private val requestPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        controller.updatePermission(requestFinished = true)
    }
    private val settings = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        controller.updatePermission()
    }
    private val controller: AndroidPushController by lazy {
        AndroidPushController(
            push = push,
            showRationale = {
                Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            },
            launchRequest = {
                if (Build.VERSION.SDK_INT >= 33) requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            launchSettings = ::openNotificationSettings,
        )
    }

    override fun onResume() {
        super.onResume()
        controller.updatePermission()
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
        ads.interrupt()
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
        // Reattach the pending launch after recreation, without reopening the browser.
        val authFlowFactory = componentContext.instanceKeeper.getOrCreateSimple {
            BrowserFlowFactory()
        }
        val dialogSettings = createDialogSettings()

        val app = application as TackleApp
        val cold = app.firstMainActivity && savedInstanceState == null
        app.firstMainActivity = false
        root = RootComponentFactory(
            componentContext = componentContext,
            context = applicationContext,
            platformTools = PlatformToolsFactory(applicationContext),
            authFlowFactory = authFlowFactory,
            dispatchers = DefaultDispatchers,
            onSessionReady = {
                ads.close()
                push.sessionReady(it as? SessionRevisionSource)
                push.rotate()
            },
            onSessionEnded = {
                ads.interrupt()
                push.sessionEnded()
            },
            onInitialSession = { signedIn ->
                startAds = { ads.start(root, cold, signedIn) { app.crashConsent.pending.value || push.deletionInProgress } }
            },
            onPostConfirmed = ::confirmPost,
        )

        authFlowFactory.registerActivity(this)
        handleTap(intent)

        val consent = app.crashConsent
        setContent {
            TackleTheme {
                CompositionLocalProvider(
                    LocalFileKitDialogSettings provides dialogSettings,
                    LocalPushController provides controller,
                ) {
                    val pending = consent.pending.collectAsState().value
                    ads.Content(pending) { RootContent(component = root, shimmerEnabled = true) }
                    if (pending) {
                        CrashReportDialog(onDelete = consent::delete, onSend = consent::send)
                    }
                }
            }
        }
    }

    private fun confirmPost() {
        if (BuildConfig.PUBLISH_HAPTICS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasWindowFocus()) {
            window.decorView.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
    }

    private fun createDialogSettings(): FileKitDialogSettings {
        return FileKitDialogSettings.createDefault()
    }
}

// A tab dismissal has no OAuth state. Use a separate Activity Result key per launch so
// even a delayed dismissal from a cancelled tab cannot terminate the next request.
private class BrowserFlowFactory : CodeAuthFlowFactory {
    private var host = WeakReference<MainActivity>(null)
    private var pending: Attempt? = null

    fun registerActivity(activity: MainActivity) {
        host = WeakReference(activity)
        pending?.attach(activity)
    }

    override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
        override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse =
            withContext(Dispatchers.Main.immediate) {
                val activity = checkNotNull(host.get())
                val browser = Intent(Intent.ACTION_VIEW, Uri.parse(request.url.toString())).addCategory(Intent.CATEGORY_BROWSABLE)
                check(browser.resolveActivity(activity.packageManager) != null) { "Browser unavailable" }
                check(pending == null)
                val attempt = Attempt(request)
                pending = attempt
                try {
                    attempt.attach(activity)
                    attempt.launch(activity)
                    attempt.response.await()
                } finally {
                    pending = null
                    attempt.detach()
                }
            }
    }

    private class Attempt(private val request: AuthCodeRequest) {
        private val key = "browser-${UUID.randomUUID()}"
        private var launcher: ActivityResultLauncher<Intent>? = null
        val response = CompletableDeferred<AuthCodeResponse>()

        fun attach(activity: MainActivity) {
            detach()
            val contract = ActivityResultContracts.StartActivityForResult()
            val registered = activity.activityResultRegistry.register(key, contract) { result ->
                if (result.resultCode == Activity.RESULT_CANCELED) {
                    response.complete(Result.failure(AuthenticationFailure("access_denied")))
                } else {
                    val uri = result.data?.dataString?.takeIf { result.resultCode == Activity.RESULT_OK }
                    response.complete(request.singleBrowserResult(uri))
                }
            }
            // A restored result can be delivered synchronously by register().
            if (response.isCompleted) registered.unregister() else launcher = registered
        }

        fun launch(activity: MainActivity) {
            // OIDC 0.12.1 Custom Tab contract. Its default flow consumes errors before validating state.
            val intent = Intent(activity, HandleRedirectActivity::class.java).putExtra("url", request.url.toString())
            checkNotNull(launcher).launch(intent)
        }

        fun detach() {
            launcher?.unregister()
            launcher = null
        }
    }
}
