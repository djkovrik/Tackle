@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.ads

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.arkivanov.decompose.Cancellation
import com.russhwolf.settings.SharedPreferencesSettings
import com.sedsoftware.tackle.BuildConfig
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.compose.ui.preferences.AdConsentDialog
import com.sedsoftware.tackle.compose.ui.preferences.LocalAdConsent
import com.sedsoftware.tackle.network.PrivacyRegionClient
import com.sedsoftware.tackle.root.RootComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock

internal class LaunchAds(private val host: ComponentActivity) {
    private var verification: Cancellation? = null
    private var startupPrompt = false
    private val prefs by lazy {
        AdPreferences(
            SharedPreferencesSettings(host.getSharedPreferences("app_open", Context.MODE_PRIVATE)),
            PrivacyRegionClient(),
        )
    }
    private val gate = LaunchGate()
    private var opening: OpeningAd? = null
    private var policy by mutableStateOf<String?>(null)
    private var prompt by mutableStateOf(false)

    fun start(root: RootComponent, cold: Boolean, signedIn: Boolean, busy: () -> Boolean) {
        if (BuildConfig.APP_OPEN_ID.isEmpty()) return
        val intent = host.intent
        val launcher = cold && host.isTaskRoot && intent.action == Intent.ACTION_MAIN &&
            intent.hasCategory(Intent.CATEGORY_LAUNCHER) && intent.data == null &&
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
        val auth = (root.childStack.value.active.instance as? RootComponent.Child.Auth)?.component
        fun eligible(): Boolean = gate.canShow(
            neutral = auth != null && (root.childStack.value.active.instance as? RootComponent.Child.Auth)?.component === auth &&
                auth.model.value.credentialsState == CredentialsState.NOT_CHECKED && !busy(),
            resumed = host.lifecycle.currentState == Lifecycle.State.RESUMED && !host.isFinishing,
        )
        host.lifecycleScope.launch {
            val previous = withContext(Dispatchers.IO) { if (launcher) prefs.countStart() else 0 }
            val attempt = gate.start(launcher, previous, signedIn, prefs.lastShown, System.currentTimeMillis())
            val decision = if (attempt && eligible()) withContext(Dispatchers.IO) { prefs.resolve() } else Decision.BLOCK
            val region = prefs.cached()
            policy = region?.takeIf { it.consentRequired }?.policyVersion
            if (eligible()) {
                when (decision) {
                    Decision.ASK -> auth?.let { promptAfterVerification(it, busy) }
                    Decision.BLOCK -> Unit
                    Decision.LOAD, Decision.LOAD_WITH_CONSENT -> {
                        opening = OpeningAd(host, { eligible() && region == prefs.cached() }, prefs::shown)
                        opening?.request(decision == Decision.LOAD_WITH_CONSENT)
                    }
                }
            }
            if (policy != null && region != null) {
                delay((region.expiresAt - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(1))
                policy = null
                prompt = false
            }
        }
    }

    // Never interrupt a failed session check, a manual sign-in or a retry.
    private fun promptAfterVerification(auth: AuthComponent, busy: () -> Boolean) {
        verification = auth.model.subscribe { model ->
            when (model.credentialsState) {
                CredentialsState.NOT_CHECKED -> Unit
                CredentialsState.AUTHORIZED -> {
                    startupPrompt = policy != null && !busy()
                    prompt = startupPrompt
                }
                else -> close()
            }
        }
    }

    fun close() {
        gate.close()
        verification?.cancel()
        verification = null
        opening?.cancel()
        opening = null
    }

    fun pause() {
        close()
        if (startupPrompt) prompt = false
    }

    fun interrupt() {
        close()
        prompt = false
    }

    @Composable
    fun Content(busy: Boolean, content: @Composable () -> Unit) {
        val edit: (() -> Unit)? = policy?.let {
            {
                startupPrompt = false
                prompt = prefs.cached()?.consentRequired == true
            }
        }
        CompositionLocalProvider(LocalAdConsent provides edit) { content() }
        if (prompt && !busy) {
            AdConsentDialog(onAccept = { choose(true) }, onDecline = { choose(false) }, onDismiss = { prompt = false })
        }
    }

    private fun choose(accepted: Boolean) {
        policy?.let { prefs.choose(it, accepted) }
        if (!accepted) OpeningAd.sdkConsent.withdraw()
        prompt = false
        // The choice only affects future launches. The user may already be looking at Main.
        close()
    }
}
