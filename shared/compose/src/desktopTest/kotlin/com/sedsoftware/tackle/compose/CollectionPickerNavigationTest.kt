@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

abstract class CollectionPickerFixture : CollectionsFixture() {
    protected val address = "mira@photo.example"
    protected val original = "  @Mira@photo.example  "
    protected var person = members.last().copy(id = "mira-id", acct = address, displayName = "Mira", featureApproval = FeatureApproval.AUTOMATIC)
    protected var detail = club.copy(items = club.items.dropLast(1), accounts = members.dropLast(1))
    protected var receipt = CollectionItem("receipt", person.id, "accepted")
    protected val queries = mutableListOf<String>()
    protected val additions = mutableListOf<Pair<String, String>>()
    protected var lookup: CompletableDeferred<Account>? = null
    protected var failure: Throwable? = null
    protected var writeError: Throwable? = null
    protected var reads = 0

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String): Account = detail.accounts.first { it.id == id }

        override suspend fun lookupAccount(acct: String): Account {
            queries += acct
            failure?.let { throw it }
            lookup?.let { return withContext(NonCancellable) { it.await() } }
            return person
        }
    }

    override fun collectionsApi(default: CollectionsApi) = object : CollectionsApi by super.collectionsApi(default) {
        override suspend fun getCollection(id: String) = detail.also {
            assertEquals(club.id, id)
            reads++
        }

        override suspend fun addCollectionItem(collectionId: String, accountId: String): CollectionItem {
            additions += collectionId to accountId
            pendingWrite?.let { withContext(NonCancellable) { it.await() } }
            writeError?.let { throw it }
            return receipt
        }
    }

    protected fun ComposeUiTest.open(ru: Boolean = false) {
        catalog(ru)
        onNodeWithTag("collections.row.club").performClick()
        onNodeWithTag("collections.manage").performClick()
        onNodeWithTag("collections.add").assertDoesNotExist()
        onNodeWithText(if (ru) "Показать описание и состав" else "Show description and members").performScrollTo().performClick()
        onNodeWithTag("collections.add").performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithTag("picker.address").assertIsFocused()
    }

    protected fun ComposeUiTest.find(query: String = original) {
        val field = onNodeWithTag("picker.address")
        field.performTextReplacement(query)
        field.requestFocus().key(Key.Enter)
    }

}

class CollectionPickerNavigationTest : CollectionPickerFixture() {
    @Test
    fun desktopCancelBackAndDeferredAddKeepPositionAndRejectRetainedActions() = mounted(version = 10) { root ->
        open()
        onNodeWithTag("picker.dialog").assertIsDisplayed()
        onNodeWithTag("picker.sheet").assertDoesNotExist()
        val trigger = onNodeWithTag("collections.add")
        val field = onNodeWithTag("picker.address")
        field.key(Key.Escape)
        trigger.assertIsFocused()
        val list = onNodeWithTag("collections.detail")
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        val row = onNodeWithTag("collections.item.entry-1")
        val before = row.getUnclippedBoundsInRoot().top
        val anchor = trigger.getUnclippedBoundsInRoot().top
        trigger.requestFocus().key(Key.Enter)
        find()
        val submit = onNodeWithTag("picker.action").assertTextEquals("Add").assertIsFocused()
        val stale = submit.action()
        runOnIdle { root.onBack() }
        trigger.assertIsFocused()
        assertEquals(before, row.getUnclippedBoundsInRoot().top)
        trigger.key(Key.Enter)
        find()
        runOnIdle {
            stale()
            assertTrue(additions.isEmpty())
            pendingWrite = CompletableDeferred()
        }
        val repeat = submit.action()
        submit.key(Key.Enter)
        onNodeWithTag("picker.close").assertIsNotEnabled()
        runOnIdle {
            repeat()
            root.onBack()
            root.collections().onAdd()
            root.windowClose.request { error("Unexpected exit") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            assertEquals(listOf(club.id to person.id), additions)
            pendingWrite?.complete(Unit)
        }
        trigger.assertIsFocused()
        onNodeWithText("Account added").assertIsDisplayed()
        assertEquals(anchor, trigger.getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(1)
        onNodeWithTag("collections.item.receipt").assertIsDisplayed()
        runOnIdle { assertEquals(receipt, root.collections().model.value.selected?.items?.first()) }
    }

    @Test
    fun searchRetryUsesOriginalAddressAndManualRequestUsesReturnedPendingItem() = mounted(version = 10, dark = true) { root ->
        person = person.copy(featureApproval = FeatureApproval.MANUAL)
        receipt = receipt.copy(state = "pending")
        failure = IllegalStateException("offline")
        open()
        onNodeWithTag("picker.close").performClick()
        val trigger = onNodeWithTag("collections.add").assertIsFocused()
        onNodeWithTag("collections.detail").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        val top = trigger.getUnclippedBoundsInRoot().top
        trigger.key(Key.Enter)
        find()
        val field = onNodeWithTag("picker.address")
        field.assertTextEquals(original)
        val action = onNodeWithTag("picker.action").assertTextEquals("Retry search").assertIsFocused()
        val stale = action.action()
        runOnIdle {
            assertEquals(listOf("Mira@photo.example"), queries)
            failure = null
        }
        action.key(Key.Enter)
        runOnIdle { stale() }
        onNodeWithText("@$address").assertIsDisplayed()
        onNodeWithText("This account reviews requests before joining.").assertIsDisplayed()
        action.assertTextEquals("Send request").assertIsFocused().performClick()
        onNodeWithTag("collections.add").assertIsFocused()
        assertEquals(top, onNodeWithTag("collections.add").getUnclippedBoundsInRoot().top)
        onNodeWithText("Request sent").assertIsDisplayed()
        onNodeWithText("Awaiting approval").assertIsDisplayed()
        runOnIdle {
            assertEquals(List(2) { "Mira@photo.example" }, queries)
            assertEquals(listOf(club.id to person.id), additions)
            assertEquals(receipt, root.collections().model.value.selected?.items?.first())
        }
        onNodeWithTag("collections.add").performClick()
        find()
        onNodeWithText("This account is already in the collection.").assertIsDisplayed()
        action.assertDoesNotExist()
        runOnIdle {
            root.collections().onAdd()
            assertEquals(1, additions.size)
        }
    }

    @Test
    fun staleLookupBlockedCandidateAndProhibitionCannotWrite() = mounted(version = 10) { root ->
        open()
        val delayed = CompletableDeferred<Account>()
        lookup = delayed
        find("old")
        onNodeWithTag("picker.address").performTextReplacement(original)
        lookup = null
        onNodeWithTag("picker.search").performClick()
        val obsolete = onNodeWithTag("picker.action").action()
        runOnIdle { delayed.complete(members.first()) }
        onNodeWithText("@$address").assertIsDisplayed()
        person = person.copy(id = "denied", acct = "other", featureApproval = FeatureApproval.DENIED)
        find("other")
        onNodeWithText("This account has not granted permission to be featured.").assertIsDisplayed()
        onNodeWithTag("picker.action").assertDoesNotExist()
        runOnIdle {
            obsolete()
            root.collections().onAdd()
            root.collections().onAccountBlocked(person.id)
        }
        find("other")
        onNodeWithText("Retry search").assertIsDisplayed()
        runOnIdle { assertTrue(additions.isEmpty()) }
    }

    @Test
    fun rejectedWriteNeedsNewExplicitRetryWithSameIds() = mounted(version = 10) {
        open()
        find()
        writeError = TackleException.RemoteServerException("Rejected", 422, "Rejected")
        val submit = onNodeWithTag("picker.action")
        val old = submit.action()
        submit.performClick()
        onNodeWithTag("picker.address").assertTextEquals(original)
        submit.assertTextEquals("Retry submission")
        runOnIdle {
            old()
            assertEquals(1, additions.size)
            writeError = null
        }
        submit.performClick()
        onNodeWithText("Account added").assertIsDisplayed()
        runOnIdle { assertEquals(List(2) { club.id to person.id }, additions) }
    }
}

class CollectionMembershipTest : CollectionPickerFixture() {
    @Test
    fun blockedMemberStillOccupiesServerSlot() = mounted(version = 10) { root ->
        detail = club.copy(items = detail.items + club.items.last().copy(state = "pending"))
        open()
        runOnIdle { root.collections().onAccountBlocked(members.first().id) }
        find()
        onNodeWithText("All 25 places are taken.", substring = true).assertIsDisplayed()
        runOnIdle {
            root.collections().onAdd()
            assertTrue(additions.isEmpty())
        }
    }

    @Test
    fun incompletePendingMemberCannotDisproveLostWrite() = mounted(version = 10) { root ->
        open()
        find()
        writeError = IllegalStateException("missing receipt")
        val action = onNodeWithTag("picker.action")
        action.performClick()
        val previous = detail
        detail = previous.copy(items = listOf(receipt.copy(state = "pending", accountId = null)) + previous.items)
        action.assertTextEquals("Check membership").performClick()
        runOnIdle {
            root.collections().onAdd()
            assertEquals(1, additions.size)
            detail = previous.copy(items = listOf(receipt.copy(state = "pending")) + previous.items, accounts = previous.accounts + person)
        }
        action.assertTextEquals("Check membership").performClick()
        onNodeWithText("Request sent").assertIsDisplayed()
        assertEquals(1, additions.size)
    }

    @Test
    fun retainedOuterDetailChecksInnerSuccess() = nestedMembership(false)

    @Test
    fun retainedOuterDetailChecksLostInnerReceipt() = nestedMembership(true)

    private fun nestedMembership(lost: Boolean) = mounted(version = 10) { root ->
        val owner = person.copy(id = credentials.id, acct = "owner@example.org")
        detail = detail.copy(accounts = listOf(owner) + detail.accounts)
        open()
        onNodeWithTag("picker.close").performClick()
        val outer = root.childStack.value.active.instance as Child.Collections
        val add = onNodeWithTag("collections.add")
        val top = add.getUnclippedBoundsInRoot().top
        runOnIdle { outer.onAccount(owner.id) }
        waitForIdle()
        runOnIdle { (root.childStack.value.active.instance as Child.AccountProfile).component.onCollectionsClick() }
        onNodeWithTag("collections.row.club").performClick()
        onNodeWithTag("collections.manage").performClick()
        onNodeWithText("Show description and members").performScrollTo().performClick()
        add.performScrollTo().performClick()
        find()
        if (lost) writeError = IllegalStateException("missing receipt")
        val submit = onNodeWithTag("picker.action")
        submit.assertTextEquals("Add").performClick()
        if (lost) onNodeWithTag("picker.close").performClick()
        repeat(4) { runOnIdle { root.onBack() } }
        waitForIdle()
        assertTrue(root.childStack.value.active.instance === outer)
        assertEquals(top, add.getUnclippedBoundsInRoot().top)
        add.performClick()
        find()
        submit.assertTextEquals("Check membership")
        runOnIdle {
            root.collections().onAdd()
            assertEquals(1, additions.size)
            detail = detail.copy(items = listOf(receipt) + detail.items, accounts = detail.accounts + person)
        }
        submit.performClick()
        onNodeWithText("Account added").assertIsDisplayed()
        assertEquals(1, additions.size)
        assertEquals(3, reads)
    }

    @Test
    fun pendingLastPlacePreventsSubmission() = mounted(version = 10) { root ->
        detail = club.copy(items = detail.items + club.items.last().copy(state = "pending"))
        open()
        find()
        onNodeWithText("All 25 places are taken.", substring = true).assertIsDisplayed()
        onNodeWithTag("picker.action").assertDoesNotExist()
        runOnIdle {
            root.collections().onAdd()
            assertTrue(additions.isEmpty())
        }
    }

    @Test
    fun lostReceiptRequiresReadEvenAfterReopeningAndNeverResends() = mounted(version = 10) { root ->
        open()
        find()
        writeError = TackleException.SerializationException(IllegalStateException("receipt"))
        val action = onNodeWithTag("picker.action")
        val stale = action.action()
        action.performClick()
        action.assertTextEquals("Check membership")
        onNodeWithTag("picker.close").performClick()
        onNodeWithTag("collections.add").assertIsFocused().performClick()
        find()
        runOnIdle {
            stale()
            root.collections().onAdd()
            detail = detail.copy(items = listOf(receipt.copy(state = "pending")) + detail.items, accounts = detail.accounts + person)
        }
        action.assertTextEquals("Check membership").performClick()
        onNodeWithText("Request sent").assertIsDisplayed()
        runOnIdle {
            assertEquals(2, reads)
            assertEquals(listOf(club.id to person.id), additions)
        }
    }

    @Test
    fun missingReceiptSurvivesDisposalOfCatalogInSameSession() = mounted(version = 10) { root ->
        open()
        find()
        writeError = TackleException.SerializationException(IllegalStateException("receipt"))
        val action = onNodeWithTag("picker.action")
        action.performClick()
        action.assertTextEquals("Check membership")
        val first = root.collections()
        repeat(4) { runOnIdle { root.onBack() } }
        waitForIdle()
        open()
        assertTrue(root.collections() !== first)
        find()
        action.assertTextEquals("Check membership")
        runOnIdle {
            root.collections().onAdd()
            detail = detail.copy(items = listOf(receipt) + detail.items, accounts = detail.accounts + person)
        }
        action.performClick()
        onNodeWithText("Account added").assertIsDisplayed()
        runOnIdle {
            assertEquals(3, reads)
            assertEquals(listOf(club.id to person.id), additions)
        }
    }

    @Test
    fun malformedReceiptAndMissingMembershipRequireSeparateReadThenExplicitSubmission() = mounted(version = 10) {
        open()
        find()
        val valid = receipt
        receipt = receipt.copy(accountId = "someone-else")
        val action = onNodeWithTag("picker.action")
        action.performClick()
        action.assertTextEquals("Check membership").performClick()
        runOnIdle {
            assertEquals(2, reads)
            assertEquals(1, additions.size)
            receipt = valid
        }
        action.assertTextEquals("Add").performClick()
        onNodeWithText("Account added").assertIsDisplayed()
        runOnIdle { assertEquals(List(2) { club.id to person.id }, additions) }
    }

    @Test
    fun unavailableBeforeWriteRestoresOnlyAddressAndRequiresFreshSearch() = mounted(version = 10) {
        open()
        find()
        val supported = server.value
        runOnIdle { server.value = supported.copy(config = supported.config.copy(mastodonApiVersion = 9)) }
        val action = onNodeWithTag("picker.action")
        action.performClick()
        onNodeWithTag("picker.address").assertTextEquals(original).assertIsNotEnabled()
        runOnIdle { server.value = supported }
        action.assertTextEquals("Check availability").performClick()
        action.assertDoesNotExist()
        onNodeWithTag("picker.address").assertIsFocused().assertTextEquals(original)
        runOnIdle {
            assertEquals(1, queries.size)
            assertTrue(additions.isEmpty())
        }
    }

    @Test
    fun replacementDiscardsLateLookupAndTokenChangeDiscardsWrite() {
        for (writing in listOf(false, true)) mounted(version = 10) { root ->
            open()
            val delayed = CompletableDeferred<Account>()
            if (!writing) lookup = delayed
            find()
            if (writing) {
                pendingWrite = CompletableDeferred()
                onNodeWithTag("picker.action").performClick()
            }
            runOnIdle {
                if (writing) account.token = "replacement" else account.ownId = "replacement"
                delayed.complete(person)
                pendingWrite?.complete(Unit)
                lookup = null
            }
            onNodeWithTag("picker.address").assertDoesNotExist()
            onNodeWithText("Account added").assertDoesNotExist()
            runOnIdle {
                assertEquals(null, root.collections().model.value.selected)
                assertEquals(if (writing) 1 else 0, additions.size)
            }
        }
    }

    @Test
    fun narrowSheetKeyboardTraversalAndScrimRestoreTrigger() {
        for (ru in listOf(false, true)) mounted(
            version = 10, dark = ru, sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
        ) {
            open(ru)
            val sheet = onNodeWithTag("picker.sheet").assertIsDisplayed()
            onNodeWithTag("picker.dialog").assertDoesNotExist()
            val field = onNodeWithTag("picker.address")
            field.performTextReplacement(original)
            field.key(Key.Tab)
            field.key(Key.Tab)
            val search = onNodeWithTag("picker.search").assertIsFocused().assertIsDisplayed()
            assertTrue(search.getUnclippedBoundsInRoot().right <= 320.dp)
            search.key(Key.Enter)
            val action = onNodeWithTag("picker.action").assertIsFocused().performScrollTo().assertIsDisplayed()
            action.assertTextEquals(if (ru) "Добавить" else "Add").key(Key.Escape)
            onNodeWithTag("collections.add").assertIsFocused().key(Key.Enter)
            field.assertIsFocused()
            sheet.performTouchInput { click(Offset(center.x, -64f)) }
            onNodeWithTag("collections.add").assertIsFocused()
            field.assertDoesNotExist()
            runOnIdle { assertTrue(additions.isEmpty()) }
        }
    }
}
