@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

class ListPickerNavigationTest : PostCommandsFixture() {
    private val first = MastodonList("042", "Photo", null, false)
    private val second = MastodonList("42", "Music", null, true)
    private val groups = listOf(first, second)
    private val membership = mutableSetOf(second.id)
    private val checks = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val writes = mutableListOf<Triple<String, String, List<String>>>()
    private val social = mutableListOf<String>()
    private var nested = false
    private var failCheck = false
    private var locked = true
    private var following = true
    private var pending: CompletableDeferred<Unit>? = null
    private var reject = false
    private var receipt: CompletableDeferred<Unit>? = null

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String) = other.account.copy(id = id, locked = locked)
        override suspend fun getFamiliarFollowers(id: String) = emptyList<Account>()
        override suspend fun getRelationships(ids: List<String>) = ids.map {
            Relationship(it, following = following, requested = !following)
        }

        override suspend fun unfollow(id: String) = Relationship(id).also {
            social += id
            following = false
            receipt?.await()
        }
        override suspend fun follow(id: String, options: FollowOptions?) = Relationship(id).also { social += id }
        override suspend fun getLists() = groups

        override suspend fun getAccountLists(accountId: String): List<MastodonList> {
            checks += accountId
            check(!failCheck)
            return groups.filter { it.id in membership }
        }

        override suspend fun addListAccounts(id: String, accountIds: List<String>) {
            writes += Triple("POST", id, accountIds)
            pending?.await()
            if (reject) throw TackleException.RemoteServerException(null, HTTP_UNPROCESSABLE, null)
            membership += id
            error("Lost receipt")
        }

        override suspend fun removeListAccounts(id: String, accountIds: List<String>) {
            writes += Triple("DELETE", id, accountIds)
            membership -= id
            error("Lost receipt")
        }

        override suspend fun getListTimeline(
            listId: String, maxId: String?, sinceId: String?, minId: String?, limit: Int?,
        ): StatusPage {
            opened += listId
            return StatusPage(if (nested) listOf(other) else emptyList(), null)
        }
    }

    private fun ComposeUiTest.enter(ru: Boolean) {
        onNodeWithText("Alex").performClick()
        openLists(ru)
    }

    private fun ComposeUiTest.openLists(ru: Boolean) {
        onNodeWithContentDescription(if (ru) "Действия профиля" else "Profile actions").performClick()
        onNodeWithText(if (ru) "Списки" else "Lists").performScrollTo().performClick()
        onNodeWithText("@alex@example.org").assertIsDisplayed()
    }

    private fun RootComponent.picker() = (childStack.value.active.instance as RootComponent.Child.Lists).component

    private fun ComposeUiTest.nestedProfile() {
        onNodeWithTag("lists-open-042").performClick()
        onNodeWithTag("list.timeline").assertIsDisplayed()
        onNodeWithText("Alex").performClick()
    }

    @Test
    fun nestedLostAddRequiresVerifiedReadOnReturn() = nestedLostWrite(true)

    @Test
    fun nestedLostRemovalRequiresVerifiedReadOnReturn() = nestedLostWrite(false)

    private fun nestedLostWrite(add: Boolean) {
        rows = listOf(other)
        nested = true
        val id = if (add) first.id else second.id
        mounted { root ->
            enter(false)
            val toggle = onNodeWithTag("lists-toggle-$id")
            val retained = toggle.action()
            nestedProfile()
            onNodeWithContentDescription("Profile actions").performClick()
            onNodeWithText("Lists").performScrollTo().performClick()
            toggle.assertIsDisplayed()
            runOnIdle { failCheck = true }
            toggle.performClick()
            onNodeWithTag("lists-retry-$id").assertIsDisplayed()
            runOnIdle { root.onBack() } // Inner picker
            runOnIdle { root.onBack() } // Profile
            runOnIdle { root.onBack() } // Timeline
            runOnIdle {
                val outer = root.picker()
                assertTrue(outer.model.value.failed)
                retained()
                outer.onSetMembership(id, add)
                outer.onRetry()
                assertTrue(outer.model.value.failed)
                failCheck = false
                outer.onRetry()
            }
            if (add) toggle.assertIsOn() else toggle.assertIsOff()
            runOnIdle {
                assertEquals(listOf(Triple(if (add) "POST" else "DELETE", id, listOf(other.account.id))), writes)
                assertEquals(List(NESTED_READS) { other.account.id }, checks)
            }
        }
    }

    @Test
    fun nestedUnfollowRevokesAddAndKeepsRemoveAndTimeline() = nestedUnfollow(false)

    @Test
    fun nestedUnfollowRejectsCapturedRetryAfterFailedAdd() = nestedUnfollow(true)

    @Test
    fun closingNestedProfileBeforeReceiptBlocksCapturedAdd() = nestedUnfollow(false, delayed = true)

    @Test
    fun closingNestedProfileBeforeReceiptBlocksCapturedRetry() = nestedUnfollow(true, delayed = true)

    private fun nestedUnfollow(failedAdd: Boolean, delayed: Boolean = false) {
        if (delayed) receipt = CompletableDeferred()
        rows = listOf(other)
        nested = true
        mounted { root ->
            enter(false)
            val toggle = onNodeWithTag("lists-toggle-042")
            val old = if (failedAdd) {
                runOnIdle { reject = true }
                toggle.performClick()
                onNodeWithTag("lists-retry-042").action()
            } else toggle.action()
            nestedProfile()
            onNodeWithTag("follow.status").performScrollTo().performClick()
            onNodeWithText("Unfollow").performClick()
            onNodeWithTag("follow.confirm").performClick()
            if (!delayed) onNodeWithTag("follow.status").assertTextContains("Request to follow")
            repeat(2) { runOnIdle { root.onBack() } }
            toggle.assertIsOff().assertIsNotEnabled()
            runOnIdle {
                old()
                receipt?.complete(Unit)
            }
            runOnIdle { old() }
            onNodeWithTag("lists-toggle-42").performClick().assertIsOff()
            onNodeWithTag("lists-open-042").performClick()
            onNodeWithTag("list.timeline").assertIsDisplayed()
            runOnIdle {
                val expected = buildList {
                    if (failedAdd) add(Triple("POST", first.id, listOf(other.account.id)))
                    add(Triple("DELETE", second.id, listOf(other.account.id)))
                }
                assertEquals(expected, writes)
                assertEquals(listOf(first.id, first.id), opened)
                assertEquals(listOf(other.account.id), social)
            }
        }
    }

    @Test
    fun desktopDialogChecksLostReceiptAndIgnoresDuplicateRetry() = add(false, false, false)

    @Test
    fun narrowRussianLightChecksLostReceiptAndIgnoresDuplicateRetry() = add(true, true, false)

    @Test
    fun narrowEnglishDarkChecksLostReceiptAndIgnoresDuplicateRetry() = add(true, false, true)

    private fun add(sheet: Boolean, ru: Boolean, dark: Boolean) {
        rows = listOf(other)
        val delay = CompletableDeferred<Unit>()
        pending = delay
        reject = true
        mounted(sheet = sheet, locale = locale(ru), dark = dark) { root ->
            enter(ru)
            val toggle = onNodeWithTag("lists-toggle-042")
            val stale = toggle.assertIsOff().action()
            onNodeWithText("Photo").performClick()
            toggle.assertIsNotEnabled().assertIsOff()
            onNodeWithTag("lists-open-042").assertIsNotEnabled()
            onNodeWithTag("lists-back").assertIsNotEnabled()
            runOnIdle {
                stale()
                root.onBack()
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Lists)
                delay.complete(Unit)
            }
            toggle.assertIsOff()
            val retry = onNodeWithTag("lists-retry-042").assertIsDisplayed().assertIsFocused()
            val duplicate = retry.action()
            runOnIdle {
                stale()
                assertEquals(listOf(other.account.id), checks)
                assertEquals(1, writes.size)
                reject = false
            }
            retry.key(Key.Enter)
            toggle.assertIsOn().assertIsFocused()
            runOnIdle {
                duplicate()
                assertEquals(List(2) { Triple("POST", first.id, listOf(other.account.id)) }, writes)
                assertEquals(List(2) { other.account.id }, checks)
                assertTrue(social.isEmpty() && opened.isEmpty())
            }
        }
    }

    @Test
    fun narrowRussianDarkRequestAllowsReadingAndRemovalOnly() = remove(true, true)

    @Test
    fun narrowEnglishLightRequestAllowsReadingAndRemovalOnly() = remove(false, false)

    @Test
    fun unlockedRemoteRequestAlsoRequiresConfirmedFollowBeforeAdding() {
        locked = false
        remove(ru = false, dark = true)
    }

    private fun remove(ru: Boolean, dark: Boolean) {
        rows = listOf(other)
        following = false
        mounted(sheet = true, locale = locale(ru), dark = dark) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("follow.status").assertTextContains(if (ru) "Заявка отправлена" else "Request sent")
            openLists(ru)
            onNodeWithTag("lists-toggle-042").assertIsOff().assertIsNotEnabled()
            groups.forEach { list ->
                val arrow = onNodeWithTag("lists-open-${list.id}")
                arrow.performScrollTo().requestFocus().key(Key.Enter)
                onNodeWithTag("list.timeline").assertIsDisplayed()
                runOnIdle { root.onBack() }
                arrow.assertIsDisplayed().assertIsFocused()
            }
            runOnIdle {
                assertEquals(groups.map { it.id }, opened)
                assertTrue(writes.isEmpty())
            }
            val checked = onNodeWithTag("lists-toggle-42")
            checked.assertIsOn().requestFocus().key(Key.Enter)
            checked.assertIsOff().assertIsNotEnabled()
            runOnIdle { following = true }
            onNodeWithTag("lists-open-42").assertIsFocused().key(Key.Escape)
            runOnIdle {
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.AccountProfile)
                assertEquals(listOf(Triple("DELETE", second.id, listOf(other.account.id))), writes)
                assertEquals(List(2) { other.account.id }, checks)
                assertTrue(social.isEmpty())
            }
            onNodeWithTag("follow.status").assertTextContains(if (ru) "Вы подписаны" else "Following")
            openLists(ru)
            onNodeWithTag("lists-toggle-042").assertIsOff().performClick().assertIsOn()
            runOnIdle {
                assertEquals(
                    listOf(Triple("DELETE", second.id, listOf(other.account.id)), Triple("POST", first.id, listOf(other.account.id))),
                    writes,
                )
                assertEquals(List(EXPECTED_READS) { other.account.id }, checks)
                assertTrue(social.isEmpty())
            }
        }
    }

    private fun locale(ru: Boolean) = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
}

private const val HTTP_UNPROCESSABLE = 422
private const val NESTED_READS = 6
private const val EXPECTED_READS = 4
