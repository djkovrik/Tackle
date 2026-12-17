package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.integration.RootComponentDefault
import java.lang.reflect.Proxy
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class SafetyNavigationTest {
    @Test
    fun preferencesSurviveClosingAndReopeningTheScreen() = withProfile {
        onNodeWithText("App settings").performScrollTo().performClick()
        onNodeWithText("Use server preferences").assertIsOn().performClick()
        onNodeWithText("Clear image cache").performScrollTo().performClick()
        onNodeWithText("Image cache cleared.").performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("App settings").performScrollTo().performClick()
        onNodeWithText("Use server preferences").assertIsOff()
    }

    @Test
    fun signedInProfileOpensFiltersAndBlockedAccounts() = withProfile {
        onNodeWithText("Content filters").performScrollTo().performClick()
        onNodeWithText("New filter").performClick()
        onNodeWithText("Filter name").performTextInput("Sports")
        onNodeWithText("Blur media").performScrollTo().assertIsDisplayed()
        onNodeWithText("Save").performScrollTo().performClick()
        onNodeWithText("Add keyword").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("New filter").assertIsDisplayed()
        // Wait for the toolbar's clickableOnce debounce before leaving the list.
        mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Mutes and blocks").performScrollTo().performClick()
        onNodeWithText("Blocked accounts").performClick()
        onNodeWithText("@alex@example.org").assertIsDisplayed()
    }

    @Test
    fun lookingUpAnAccountOffersMuteAndReport() = withProfile {
        onNodeWithText("Account address").performScrollTo().performTextInput("alex@example.org")
        onNodeWithText("Find profile").performScrollTo().performClick()
        onNodeWithText("Account safety").performClick()
        onNodeWithText("Mute posts and notifications").performClick()
        onNodeWithText("Posts and notifications are muted.").assertIsDisplayed()
        onNodeWithText("Report account").performScrollTo().performClick()
        onNodeWithText("Spam").performClick()
        onNodeWithText("Send report").performScrollTo().performClick()
        onNodeWithText("Send your report about @alex@example.org and the selected posts to your server moderators?").assertIsDisplayed()
    }

    @Test
    fun revealFilteredPostAndOpenReportWithOriginalSelected() = withSession {
        onNodeWithText("Sports").assertIsDisplayed()
        onNodeWithContentDescription("Post actions").assertDoesNotExist()
        onNodeWithText("Show").performClick()
        onNodeWithContentDescription("Post actions").performClick()
        onNodeWithText("Report post").performClick()
        onNodeWithText("Original post #42").performScrollTo().assertIsSelected()
    }

    private fun withProfile(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = withSession {
        onNodeWithContentDescription("Profile").performClick()
        block()
    }

    private fun withSession(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        val lifecycle = LifecycleRegistry()
        val root = runOnUiThread { createRoot(lifecycle).also { lifecycle.resume() } }
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            setContent {
                // Render the bundled sample instead of downloading avatars.
                CompositionLocalProvider(LocalInspectionMode provides true) { TackleTheme { RootContent(root) } }
            }
            block()
        } finally {
            Locale.setDefault(locale)
            runOnUiThread { lifecycle.destroy() }
        }
    }

    private fun createRoot(lifecycle: LifecycleRegistry): RootComponentDefault {
        val own = StatusPreviewStubs.status.account.copy(id = "1", acct = "me", avatar = "", avatarStatic = "")
        val instance = Instance("example.org", config = Instance.Config(mastodonApiVersion = 5))
        val settings = fake<TackleSettings>(
            "getDomainNormalized" to "https://example.org", "getDomainShort" to instance.domain,
            "getToken" to "test", "getOwnUsername" to own.acct, "getOwnId" to own.id, "getOwnAvatar" to "",
            "getUseServerPreferences" to true, "getPreferences" to UserPreferences(),
            "setUseServerPreferences" to Unit, "setPreferences" to Unit,
            "setOwnAvatar" to Unit, "setOwnUsername" to Unit, "setOwnId" to Unit,
        )
        val other = own.copy(id = "2", acct = "alex@example.org", header = "", headerStatic = "")
        val flags = SafetyRelationship(other.id, false, false, false, false)
        val warning = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val post = StatusPreviewStubs.status.copy(
            id = "42", account = other, filtered = listOf(FilterResult(warning, emptyList(), emptyList())),
        )
        val api = fake<AuthorizedApi>(
            "getPreferences" to UserPreferences(expandSpoilers = true, expandMedia = "show_all"),
            "lookupAccount" to other,
            "getRelationships" to listOf(Relationship(other.id)),
            "getFamiliarFollowers" to emptyList<Any>(),
            "getSafetyRelationship" to flags,
            "muteAccount" to flags.copy(muting = true, mutingNotifications = true),
            "getRules" to emptyList<Any>(),
            "reportStatuses" to StatusPage(emptyList(), null),
            "createFilter" to warning,
            "verifyCredentials" to own,
            "getHomeTimeline" to StatusPage(listOf(post), null),
            "getProfileLocked" to false,
            "getFilters" to emptyList<Any>(),
            "getMutes" to AccountPage(emptyList(), null),
            "getBlocks" to AccountPage(listOf(other), null),
        )
        val database = fake<TackleDatabase>("getCachedInstanceInfo" to flowOf(instance), "cacheInstanceInfo" to Unit)
        val publicApi = fake<UnauthorizedApi>("getServerInfo" to instance)
        val dispatchers = object : TackleDispatchers {
            override val main = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
            override val unconfined = Dispatchers.Unconfined
        }
        return RootComponentDefault(
            DefaultComponentContext(lifecycle), DefaultStoreFactory(), publicApi, api, fake(), database, settings,
            fake("getCurrentLocale" to AppLocale("English", "en"), "clearImageCaches" to Unit), dispatchers,
        )
    }

    // Compose 1.8.2 cannot infer stability for the mock classes generated by Mokkery in desktopTest.
    private inline fun <reified T> fake(vararg replies: Pair<String, Any>): T {
        val responses = replies.toMap()
        return Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            responses.getValue(method.name)
        } as T
    }
}
