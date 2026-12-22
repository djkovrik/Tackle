package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.integration.StatusComponentDefault
import kotlinx.coroutines.Dispatchers
import java.lang.reflect.Proxy
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReadingPreferencesTest {
    private val opened = mutableListOf<String>()
    private val fileUrl = "https://example.org/results.pdf?event=42&lang=en"

    @Test
    fun preferencesAndManualDisclosureApplyToTextQuotesAndMedia() = runComposeUiTest {
        val lifecycle = LifecycleRegistry()
        val component = runOnUiThread { createRow(lifecycle).also { lifecycle.resume() } }
        val locale = Locale.getDefault()
        val preferences = mutableStateOf(UserPreferences(expandMedia = "hide_all"))
        try {
            Locale.setDefault(Locale.ENGLISH)
            setContent {
                CompositionLocalProvider(LocalInspectionMode provides true, LocalReadingPreferences provides preferences.value) {
                    TackleTheme { StatusContent(component) }
                }
            }
            onNodeWithText("Race results").assertIsDisplayed()
            onNodeWithText("Show media").assertDoesNotExist()
            onNodeWithText("Mina won.").assertDoesNotExist()
            onNodeWithText("Show").performClick()
            onNodeWithText("Podium").assertIsDisplayed()
            onNodeWithText("Show media").performClick()
            onNodeWithText("Race archive").assertIsDisplayed().performClick()
            runOnIdle { assertEquals(listOf(fileUrl), opened) }
            onNodeWithText("Hide media").performClick()
            runOnIdle { preferences.value = UserPreferences(expandMedia = "show_all", expandSpoilers = true) }
            onNodeWithText("Mina won.").assertIsDisplayed()
            onNodeWithText("Race archive").assertDoesNotExist()
        } finally {
            runOnUiThread { lifecycle.destroy() }
            Locale.setDefault(locale)
        }
    }

    private fun createRow(lifecycle: LifecycleRegistry): StatusComponentDefault {
        val source = StatusPreviewStubs.status
        val original = source.copy(id = "original", spoilerText = "Podium", contentAsPlainText = "Mina won.")
        val file = StatusPreviewStubs.statusWithFileAttachments.mediaAttachments.first().copy(url = fileUrl, description = "Race archive")
        val api = StatusComponentGateways.Api::class.java
        return StatusComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, method, _ ->
                error("Unexpected request: ${method.name}")
            } as StatusComponentGateways.Api,
            tools = object : StatusComponentGateways.Tools {
                override fun getCurrentLocale() = AppLocale("English", "en")
                override fun openUrl(url: String) {
                    opened += url
                }
                override fun shareUrl(title: String, url: String) = Unit
            },
            dispatchers = object : TackleDispatchers {
                override val main = Dispatchers.Unconfined
                override val io = Dispatchers.Unconfined
                override val unconfined = Dispatchers.Unconfined
            },
            output = {},
            status = source.copy(
                spoilerText = "Race results", mediaAttachments = listOf(file),
                quote = StatusQuote(QuoteState.ACCEPTED, original),
            ),
            extendedInfo = false,
            ownId = "own",
        )
    }
}
