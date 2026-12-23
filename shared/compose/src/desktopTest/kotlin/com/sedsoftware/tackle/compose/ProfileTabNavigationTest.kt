@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class ProfileTabNavigationTest : PostCommandsFixture() {
    private val revocations = mutableListOf<List<String>>()
    private var revokeFails = false
    private var delayed: CompletableDeferred<Account>? = null
    private var fallback = 0
    private var cacheMissing = false

    override fun oauth(api: OAuthApi) = object : OAuthApi by api {
        override suspend fun revokeToken(domain: String, id: String, secret: String, token: String) {
            revocations += listOf(domain, id, secret, token)
            check(!revokeFails)
        }
    }

    override fun cachedInstances(instance: Instance) = kotlinx.coroutines.flow.flow {
        if (!cacheMissing) emit(instance)
    }

    private val lookups = mutableListOf<String>()
    private val reads = mutableListOf<String>()
    private val saves = mutableListOf<Boolean>()
    private var loads = 0
    private var clears = 0
    private var failLoad = false
    private var failSave = false
    private var pending: CompletableDeferred<Boolean>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var clientId = "client"
            override var clientSecret = "secret"
            override var standardPush = false
            override var vapidPublicKey = ""
            override var domainShort = base.domainShort
            override var domainNormalized = base.domainNormalized
            override var token = base.token
                set(value) {
                    if (value.isEmpty()) clears++
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun discoveryApi(default: DiscoveryApi) = object : DiscoveryApi by default {
        override suspend fun getFollowedTags(maxId: String?, limit: Int) = HashTagPage(emptyList(), null)
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String) = own.account.also { reads += id }
        override suspend fun lookupAccount(acct: String): Account {
            lookups += acct
            return delayed?.await() ?: other.account
        }
        override suspend fun search(bundle: SearchRequestBundle): Search {
            fallback++
            return Search(emptyList(), emptyList(), emptyList())
        }
        override suspend fun getAccountFeaturedTags(id: String) = emptyList<FeaturedTag>()
        override suspend fun getFeaturedTags() = emptyList<FeaturedTag>()
        override suspend fun getFeaturedTagSuggestions() = emptyList<String>()
        override suspend fun getEndorsements(maxId: String?) = AccountPage(emptyList(), null)
        override suspend fun getEditableProfile(mastodonApiVersion: Int?) = EditableProfile(displayName = "Owner")

        override suspend fun getProfileLocked(mastodonApiVersion: Int?): Boolean {
            loads++
            check(!failLoad)
            return false
        }

        override suspend fun updateProfileLocked(mastodonApiVersion: Int?, locked: Boolean): Boolean {
            saves += locked
            check(!failSave)
            return pending?.await() ?: locked
        }
    }

    @Test
    fun ownAndRemoteRoutesKeepOriginalInputAndReturnFocusAtBothRailWidths() {
        for ((width, rail) in listOf(600f to 72, 840f to 208)) {
            reads.clear()
            lookups.clear()
            mounted(width = width) { root ->
                open()
                onNodeWithTag("MainRail").assertWidthIsEqualTo(rail.dp)
                row("own").requestFocus().key(Key.Enter)
                runOnIdle {
                    assertEquals(listOf(credentials.id), reads)
                    assertEquals(credentials.id, assertIs<Child.AccountProfile>(root.active()).component.model.value.account?.id)
                    root.onBack()
                }
                row("own").assertIsFocused()
                row("lookup").performClick()
                val input = onNodeWithTag("profile.address").assertIsFocused()
                input.performTextReplacement("bad@@host")
                input.performImeAction()
                input.assertIsFocused()
                assertTrue(lookups.isEmpty())
                val original = " @Al_ex@Remote.Example "
                input.performTextReplacement(original)
                input.key(Key.Enter)
                runOnIdle {
                    assertEquals(listOf("Al_ex@Remote.Example"), lookups)
                    assertEquals("Al_ex@Remote.Example", assertIs<Child.AccountProfile>(root.active()).component.model.value.address)
                    root.onBack()
                }
                input.assertIsFocused().assertTextContains(original)
                input.key(Key.Escape)
                row("lookup").assertIsFocused().performClick()
                input.assertIsFocused().assertTextContains(original)
                runOnIdle { assertTrue(systemBack.back()) }
                row("lookup").assertIsFocused()
            }
        }
    }

    @Test
    fun exploreAndAddressSearchHaveIndependentDraftsAndKeyboardFocus() = mounted(sheet = true) { root ->
        onNodeWithContentDescription("Explore").performClick()
        val explore = onNodeWithTag("explore.query")
        explore.requestFocus().performTextReplacement("a different query")
        open()
        row("lookup").performClick()
        val address = onNodeWithTag("profile.address")
        address.assertIsFocused().performTextReplacement("local_user")
        onNodeWithContentDescription("Explore").performClick()
        explore.assertTextContains("a different query")
        open()
        address.assertIsFocused().assertTextContains("local_user").performImeAction()
        runOnIdle {
            assertEquals(listOf("local_user"), lookups)
            assertIs<Child.AccountProfile>(root.active())
        }
    }

    @Test
    fun everySectionOpensItsRootDestinationAndReturnsToItsRow() = mounted(version = 10) { root ->
        open()
        val destinations = listOf(
            "endorsements" to Child.Reactions::class,
            "featured" to Child.FeaturedTags::class,
            "followed" to Child.FollowedTags::class,
            "collections" to Child.Collections::class,
            "filters" to Child.Filters::class,
            "moderation" to Child.Moderation::class,
            "settings" to Child.Preferences::class,
        )
        for ((id, destination) in destinations) {
            row(id).performClick()
            waitForIdle()
            runOnIdle {
                assertTrue(destination.isInstance(root.active()), id)
                root.onBack()
            }
            row(id).assertIsFocused()
        }
        row("edit").performClick()
        runOnIdle {
            assertTrue(root.tab().editor.model.value.open)
            assertTrue(systemBack.back())
        }
        row("edit").assertIsFocused()
    }

    @Test
    fun unsupportedServerKeepsOtherGroupsAndCancelledConfirmationsCannotLogOut() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            val locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
            mounted(sheet = true, dark = dark, locale = locale, version = 9) { root ->
                open(ru)
                onNodeWithTag("profile.collections").assertDoesNotExist()
                listOf("own", "followed", "lookup", "approval", "settings").forEach { row(it).assertIsDisplayed() }
                val logout = row("logout")
                logout.requestFocus().key(Key.Enter)
                val obsolete = onNodeWithTag("profile.confirm").action()
                onNodeWithText(if (ru) "Отмена" else "Cancel").assertIsFocused().performClick()
                logout.assertIsFocused().performClick()
                runOnIdle {
                    obsolete()
                    assertTrue(systemBack.back())
                }
                logout.assertIsFocused().performClick()
                onNodeWithText(if (ru) "Отмена" else "Cancel").assertIsFocused().key(Key.Escape)
                logout.assertIsFocused()
                runOnIdle {
                    assertIs<Child.Main>(root.active())
                    assertEquals(credentials.token, account.token)
                    assertEquals(0, clears)
                }
            }
        }
    }

    @Test
    fun approvalFailureKeepsCollectionsAndConfirmedValueUntilExplicitRetry() {
        failLoad = true
        mounted(sheet = true, version = 10) { root ->
            open()
            row("collections").assertIsDisplayed()
            val retry = row("retry")
            assertEquals(1, loads)
            failLoad = false
            retry.performClick()
            val toggle = row("approval").assertIsOff()
            assertEquals(2, loads)
            failSave = true
            toggle.performClick()
            retry.performScrollTo().assertIsFocused()
            toggle.assertIsOff()
            assertEquals(listOf(true), saves)
            assertEquals(credentials.token, account.token)
            assertEquals(0, clears)
            failSave = false
            retry.performClick()
            toggle.assertIsOn().assertIsFocused()
            assertEquals(listOf(true, true), saves)
            runOnIdle { assertIs<Child.Main>(root.active()) }
        }
    }

    @Test
    fun oldTokenRestoredBeforeLateApprovalDoesNotReviveTheTabOrItsActions() = mounted(version = 10) { root ->
        open()
        val profile = runOnIdle { root.tab() }
        val oldOpen = row("collections").action()
        val result = CompletableDeferred<Boolean>()
        pending = result
        row("approval").performClick()
        row("approval").assertIsOff().assertIsNotEnabled()
        row("logout").performClick()
        val confirm = onNodeWithTag("profile.confirm").action()
        runOnIdle {
            account.token = "alternate"
            account.token = credentials.token
            confirm()
            oldOpen()
            assertFalse(profile.onAddressSubmit("alex"))
            profile.onApprovalRetry()
            result.complete(true)
        }
        onNodeWithTag("profile.confirm").assertDoesNotExist()
        runOnIdle {
            assertFalse(profile.sessionValid.value)
            assertFalse(profile.supportsCollections.value)
            assertEquals(false, profile.approval.value.locked)
            assertIs<Child.Main>(root.active())
            assertEquals(listOf(true), saves)
            assertEquals(0, clears)
        }
    }

    @Test
    fun lateProfileAndErrorsCannotCrossRestoredCredentials() {
        for (code in listOf(200, 401, 404)) {
            val result = CompletableDeferred<Account>()
            delayed = result
            mounted { root ->
                open()
                row("lookup").performClick()
                val field = onNodeWithTag("profile.address")
                field.performTextReplacement("alice@remote.example")
                field.key(Key.Enter)
                runOnIdle {
                    assertEquals("alice@remote.example", lookups.last())
                    account.token = "different"
                    account.token = credentials.token
                    if (code == 200) result.complete(other.account)
                    else result.completeExceptionally(TackleException.RemoteServerException(null, code, null))
                }
                runOnIdle {
                    assertEquals(null, assertIs<Child.AccountProfile>(root.active()).component.model.value.account)
                    assertEquals(credentials.token, account.token)
                    assertEquals(0, fallback)
                    assertEquals(0, clears)
                    assertTrue(revocations.isEmpty())
                }
            }
        }
    }

    @Test
    fun backInvalidatesBothActionsBeforeDisposal() = mounted { root ->
        open()
        row("logout").performClick()
        val confirm = onNodeWithTag("profile.confirm").action()
        runOnIdle {
            assertTrue(systemBack.back())
            confirm()
        }
        row("lookup").performClick()
        onNodeWithTag("profile.address").performTextReplacement("alice")
        val find = onNodeWithText("Find profile").action()
        runOnIdle {
            assertTrue(systemBack.back())
            find()
            assertTrue(lookups.isEmpty())
            assertTrue(revocations.isEmpty())
            assertEquals(0, clears)
            assertIs<Child.Main>(root.active())
        }
    }

    @Test
    fun explicitLogoutRevokesOriginalCredentialsOnceEvenOnRemoteFailure() {
        for (failure in listOf(false, true)) {
            revokeFails = failure
            clears = 0
            revocations.clear()
            mounted { root ->
                open()
                row("logout").performClick()
                val confirm = onNodeWithTag("profile.confirm").action()
                runOnIdle {
                    confirm()
                    confirm()
                }
                runOnIdle {
                    assertIs<Child.Auth>(root.active())
                    assertEquals("", account.token)
                    assertEquals(1, clears)
                    assertEquals(listOf(listOf("https://example.org", "client", "secret", credentials.token)), revocations)
                }
            }
        }
    }

    @Test
    fun missingVersionCanRecoverOnResumeWithoutRebuildingProfile() = mounted(version = 10) { root ->
        cacheMissing = true
        open()
        val tab = runOnIdle { root.tab() }
        onNodeWithTag("profile.collections").assertDoesNotExist()
        onNodeWithContentDescription("Home").performClick()
        cacheMissing = false
        open()
        row("collections").assertIsDisplayed()
        runOnIdle { assertTrue(tab === root.tab()) }
    }

    private fun ComposeUiTest.open(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
    }

    private fun ComposeUiTest.row(id: String) = onNodeWithTag("profile.$id").performScrollTo().assertHeightIsAtLeast(48.dp)

    private fun RootComponent.active() = childStack.value.active.instance
    private fun RootComponent.tab() =
        ((active() as Child.Main).component.childStack.value.active.instance as MainComponent.Child.ProfileTab).component
}
