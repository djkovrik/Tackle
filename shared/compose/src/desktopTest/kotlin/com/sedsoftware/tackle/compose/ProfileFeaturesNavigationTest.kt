@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class ProfileFeaturesNavigationTest : PostCommandsFixture() {
    private val books = FeaturedTag("88", "Books")
    private var tags = listOf(books)
    private val requests = mutableListOf<String>()
    private var lookup: CompletableDeferred<Account>? = null
    private var gate: CompletableDeferred<Unit>? = null
    private var rejectCreate = false
    private var loseCreate = false
    private var loseDelete = false

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccountFeaturedTags(id: String) = emptyList<FeaturedTag>()
        override suspend fun getFeaturedTags() = tags
        override suspend fun getFeaturedTagSuggestions() = listOf("Books", "Music")
        override suspend fun getEndorsements(maxId: String?) = AccountPage(emptyList(), null)

        override suspend fun lookupAccount(acct: String): Account {
            requests += "lookup/$acct"
            if (acct == "me") return own.account
            return lookup?.await() ?: other.account.copy(acct = acct)
        }

        override suspend fun setEndorsed(id: String, endorsed: Boolean) {
            requests += "endorse/$id/$endorsed"
        }

        override suspend fun addFeaturedTag(name: String): FeaturedTag {
            requests += "create/$name"
            gate?.await()
            check(!rejectCreate)
            val tag = FeaturedTag("87", name)
            tags = tags + tag
            check(!loseCreate)
            return tag
        }

        override suspend fun removeFeaturedTag(id: String) {
            requests += "delete/$id"
            check(!loseDelete)
            tags = tags.filterNot { it.id == id }
        }
    }

    @Test
    fun keyboardAndBackKeepFocusAtLargeTextInBothLocalesAndThemes() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            val locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
            mounted(sheet = true, locale = locale, dark = dark) { root ->
                open("featured", ru)
                val input = onNodeWithTag("feature.input")
                val submit = onNodeWithTag("feature.submit")
                for (value in listOf("#", "##Music", "two words", " #bOoks ")) {
                    input.performTextReplacement(value)
                    submit.assertIsNotEnabled()
                }
                input.key(Key.Escape)
                onNodeWithTag("feature.open").assertIsFocused()
                val stop = onNodeWithContentDescription(if (ru) "Убрать #Books из профиля" else "Stop featuring #Books")
                stop.performScrollTo().requestFocus().key(Key.Enter)
                onNodeWithTag("feature.cancel").assertIsFocused()
                runOnIdle { assertTrue(systemBack.back()) }
                stop.assertIsFocused()
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithTag("profile.featured").assertIsFocused()
                enter("endorsements")
                input.performTextReplacement(" @ ")
                submit.assertIsNotEnabled()
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithTag("feature.open").assertIsFocused()
                runOnIdle {
                    assertIs<Child.Reactions>(root.childStack.value.active.instance)
                    assertTrue(requests.isEmpty())
                }
            }
        }
    }

    @Test
    fun uncertainTypedCreateRetainsInputAndReadsBackWithoutAnotherWrite() = mounted { root ->
        loseCreate = true
        open("featured")
        val input = onNodeWithTag("feature.input")
        input.performTextReplacement(" #Music ")
        onNodeWithTag("feature.submit").performClick()
        input.assertTextContains(" #Music ")
        onNodeWithContentDescription("Stop featuring #Books").assertExists()
        val retry = onNodeWithTag("feature.retry")
        val stale = retry.action()
        retry.performClick()
        input.assertDoesNotExist()
        onNodeWithContentDescription("Add #Music").assertDoesNotExist()
        runOnIdle {
            stale()
            val model = assertIs<Child.FeaturedTags>(root.childStack.value.active.instance).component.model.value
            assertEquals(listOf(books, FeaturedTag("87", "Music")), model.tags)
            assertEquals(listOf("create/Music"), requests)
        }
    }

    @Test
    fun suggestionDoesNotConsumeTheTypedDraftAndBackCannotDismissAnInFlightChange() = mounted { root ->
        val pending = CompletableDeferred<Unit>()
        gate = pending
        open("featured")
        val input = onNodeWithTag("feature.input")
        input.performTextReplacement("#Pending")
        val suggestion = onNodeWithContentDescription("Add #Music")
        val stale = suggestion.action()
        suggestion.performScrollTo().performClick()
        onNodeWithTag("feature.submit").assertIsNotEnabled()
        runOnIdle {
            stale()
            assertTrue(systemBack.back())
            val model = assertIs<Child.FeaturedTags>(root.childStack.value.active.instance).component.model.value
            assertTrue(model.busy)
            root.openPushNotifications { true }
            root.windowClose.request { error("Closed during a pending change") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            assertEquals(listOf(books), model.tags)
            pending.complete(Unit)
        }
        runOnIdle {
            assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value)
            root.openPushNotifications { true }
            root.windowClose.request { error("Closed with a dirty draft") }
            val prompt = assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value)
            assertEquals(setOf(WindowClose.Form.FeaturedTag), prompt.forms)
            prompt.stay()
        }
        input.assertTextContains("#Pending")
        suggestion.assertDoesNotExist()
        assertEquals(listOf("create/Music"), requests)
    }

    @Test
    fun unchangedRecordRequiresNewRetryAndCannotReuseCheckOrConfirmation() = mounted {
        loseDelete = true
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithTag("profile.featured").performScrollTo().performClick()
        val stop = onNodeWithContentDescription("Stop featuring #Books")
        stop.performClick()
        val confirm = onNodeWithTag("feature.confirm")
        val staleConfirm = confirm.action()
        confirm.performClick()
        val retry = onNodeWithTag("feature.retry")
        val staleRead = retry.action()
        retry.performClick()
        runOnIdle {
            staleConfirm()
            staleRead()
            assertEquals(listOf("delete/88"), requests)
            loseDelete = false
        }
        retry.performClick()
        stop.assertDoesNotExist()
        assertEquals(listOf("delete/88", "delete/88"), requests)
    }

    @Test
    fun selfCannotBeEndorsedAndEditedAddressDiscardsTheOldRetry() = mounted { root ->
        open("endorsements")
        val input = onNodeWithTag("feature.input")
        input.performTextReplacement("me")
        val submit = onNodeWithTag("feature.submit")
        submit.performClick()
        val stale = onNodeWithTag("feature.retry").action()
        input.performTextReplacement(" @alex@example.org ")
        runOnIdle { stale() }
        submit.performClick()
        val row = onNodeWithTag("reactions.row.2")
        row.requestFocus().key(Key.Enter)
        runOnIdle {
            assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
            root.onBack()
        }
        row.assertIsFocused()
        assertEquals(listOf("lookup/me", "lookup/alex@example.org", "endorse/2/true"), requests)
    }

    @Test
    fun restoredTokenDoesNotAuthorizeDelayedLookupOrOldConfirm() {
        val deferred = CompletableDeferred<Account>()
        lookup = deferred
        mounted { root ->
            open("endorsements")
            onNodeWithTag("feature.input").performTextReplacement("alex")
            val submit = onNodeWithTag("feature.submit")
            val stale = submit.action()
            submit.performClick()
            runOnIdle {
                replaceSession()
                deferred.complete(other.account)
                stale()
            }
            runOnIdle {
                val model = assertIs<Child.Reactions>(root.childStack.value.active.instance).component.model.value
                assertTrue(model.accounts.isEmpty())
                assertEquals(listOf("lookup/alex"), requests)
            }
        }
        mounted {
            onNodeWithContentDescription("Profile").performClick()
            onNodeWithTag("profile.featured").performScrollTo().performClick()
            onNodeWithContentDescription("Stop featuring #Books").performClick()
            val stale = onNodeWithTag("feature.confirm").action()
            runOnIdle {
                replaceSession()
                stale()
                assertEquals(listOf("lookup/alex"), requests)
            }
        }
    }

    @Test
    fun negativeReadRestoresKeyboardRetryBeforeSecondExplicitWrite() = mounted {
        rejectCreate = true
        open("featured")
        onNodeWithTag("feature.input").performTextReplacement("Music")
        onNodeWithTag("feature.submit").requestFocus().key(Key.Enter)
        val retry = onNodeWithTag("feature.retry")
        retry.assertIsFocused().key(Key.Enter)
        retry.assertIsFocused()
        assertEquals(listOf("create/Music"), requests)
        rejectCreate = false
        retry.key(Key.Enter)
        onNodeWithContentDescription("Stop featuring #Music").assertExists()
        assertEquals(listOf("create/Music", "create/Music"), requests)
    }

    @Test
    fun oldCallbacksCannotCancelAnotherTagOrReplaceAReopenedDraft() = mounted { root ->
        tags = listOf(books, FeaturedTag("87", "Music"))
        open("featured")
        val component = assertIs<Child.FeaturedTags>(root.childStack.value.active.instance).component
        val old = component.model.value
        runOnIdle { component.onCancelAdd() }
        onNodeWithTag("feature.open").performClick()
        onNodeWithTag("feature.input").performTextReplacement("Fresh")
        runOnIdle {
            component.onEditDraft("old", old)
            component.onCancelAdd(old)
        }
        onNodeWithTag("feature.input").assertTextContains("Fresh")
        runOnIdle { component.onCancelAdd() }
        onNodeWithContentDescription("Stop featuring #Music").performClick()
        val stale = onNodeWithTag("feature.cancel").action()
        onNodeWithTag("feature.cancel").performClick()
        onNodeWithContentDescription("Stop featuring #Books").performClick()
        runOnIdle { stale() }
        onNodeWithText("Remove #Books from your profile?").assertExists()
        assertTrue(requests.isEmpty())
    }

    private fun replaceSession() {
        account.token = "other"
        account.token = credentials.token
    }

    private fun ComposeUiTest.open(section: String, ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        enter(section)
    }

    private fun ComposeUiTest.enter(section: String) {
        onNodeWithTag("profile.$section").performScrollTo().performClick()
        onNodeWithTag("feature.open").requestFocus().key(Key.Enter)
        onNodeWithTag("feature.input").assertIsFocused().assertIsDisplayed()
    }
}
