package com.sedsoftware.tackle.discover.collections.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import com.sedsoftware.tackle.domain.model.FeatureApproval
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

abstract class CollectionsComponentFixture : ComponentTest<CollectionsComponent>() {
    protected val first = AccountCollection("first", "me", "Favourites")
    protected val second = first.copy(id = "second", name = "Art")
    protected val draft = CollectionDraft(second.name, discoverable = true)
    protected val failure = IllegalStateException("Offline")
    protected val errors = mutableListOf<Throwable>()
    protected val changes = mutableListOf<Pair<String, AccountCollection?>>()
    protected var dismissed = false
    protected var capabilityEnabled = true
    protected var sessionActive = true
    protected var candidate = account()
    protected val api: CollectionsApi = mock {
        everySuspend { getCollections("me", 0) } returns CollectionsPage(listOf(first), 7)
        everySuspend { getCollection(first.id) } returns first
    }

    override fun createComponent(): CollectionsComponent = create()

    protected fun create(
        version: Int? = 10,
        profile: String = "me",
        detail: String? = null,
        capability: suspend () -> Int? = { version.takeIf { capabilityEnabled } },
    ) = CollectionsComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        api = api,
        viewerId = "me",
        mastodonApiVersion = capability,
        lookupAccount = { if (it == candidate.acct) candidate else throw failure },
        dispatcher = testDispatchers.main,
        onError = { errors += it },
        onDismiss = { dismissed = true },
        profileId = profile,
        initialCollectionId = detail,
        onChanged = { id, value -> changes += id to value },
        sessionActive = { sessionActive },
    )

    protected fun CollectionsComponent.search(address: String) {
        if (!model.value.managing) onToggleManage()
        if (model.value.pickerInstance == null) onOpenPicker()
        onAddressChange(address)
        onLookup(address)
    }

    @BeforeTest
    fun before() = setUp()

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    private fun account(): Account {
        val now = LocalDateTime.parse("2026-01-01T00:00:00")
        return Account(
            id = "alex-id", username = "alex", acct = "alex", displayName = "Alex", note = "", url = "https://social.example/@alex", uri = "",
            avatar = "", avatarStatic = "", header = "", headerStatic = "", locked = false, fields = emptyList(),
            emojis = emptyList(), bot = false, group = false, discoverable = true, noIndex = false, moved = null,
            suspended = false, limited = false, createdAt = now, lastStatusAt = now.date, statusesCount = 0,
            followersCount = 0, followingCount = 0, source = null, role = null,
        )
    }
}

class CollectionsComponentTest : CollectionsComponentFixture() {
    @Test
    fun unsupportedInstanceRejectsProfileAndDirectEntryWithoutRequests() = runTest {
        for (version in listOf(null, 9)) {
            with(create(version, profile = "other")) {
                assertThat(model.value.available).isFalse()
                onRetry()
                onOpen(first.id)
            }
            with(create(version)) {
                onSection(Section.FEATURED)
                onCreate(draft)
                assertThat(model.value.collections).isEmpty()
            }
            with(create(version, detail = first.id)) {
                assertThat(model.value.selected).isNull()
                onClose()
                assertThat(dismissed).isTrue()
            }
        }
        verifySuspend(exactly(1)) { api.getCollections(any(), any()) } // Only the API 10 component from setUp.
        verifySuspend(exactly(0)) { api.getCollection(any()) }
        verifySuspend(exactly(0)) { api.getInCollections(any(), any()) }
        verifySuspend(exactly(0)) { api.createCollection(any()) }
    }

    @Test
    fun capabilityFailureCanBeRetriedOrDismissedWithoutMakingTheRequest() = runTest {
        var offline = true
        with(create(detail = first.id, capability = { if (offline) throw failure else 10 })) {
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            assertThat(model.value.busy).isFalse()
            verifySuspend(exactly(0)) { api.getCollection(any()) }
            offline = false
            onRetry()
            assertThat(model.value.selected).isEqualTo(first)
        }
        with(create(capability = { throw failure })) {
            onClose()
            assertThat(dismissed).isTrue()
        }
        assertThat(errors).isEqualTo(listOf(failure, failure))
    }

    @Test
    fun closingDuringCapabilityReadCancelsTheDirectRequest() = runTest {
        val pending = CompletableDeferred<Int>()
        with(create(detail = first.id, capability = { pending.await() })) {
            assertThat(model.value.busy).isTrue()
            onClose()
            assertThat(dismissed).isTrue()
            pending.complete(10)
            verifySuspend(exactly(0)) { api.getCollection(any()) }
            assertThat(errors).isEmpty()
        }
    }

    @Test
    fun firstRequestFailurePreservesConfirmedSupportForListAndDirectEntry() = runTest {
        everySuspend { api.getCollections("me", 0) } throws failure
        everySuspend { api.getCollection(first.id) } throws failure
        with(create()) {
            assertThat(model.value.available).isTrue()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            everySuspend { api.getCollections("me", 0) } returns CollectionsPage(listOf(first), null)
            onRetry()
            assertThat(model.value.collections).isEqualTo(listOf(first))
        }
        with(create(detail = first.id)) {
            assertThat(model.value.available).isTrue()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            everySuspend { api.getCollection(first.id) } returns first
            onRetry()
            assertThat(model.value.selected).isEqualTo(first)
        }
    }

    @Test
    fun losingCapabilityWhileViewingAnOwnedCollectionDisablesWritesAndClearsDetails() = runTest {
        component.onOpen(first.id)
        assertThat(component.model.value.ownCollection).isTrue()
        capabilityEnabled = false
        component.onDelete()
        assertThat(component.model.value.available).isFalse()
        assertThat(component.model.value.selected).isNull()
        assertThat(component.model.value.collections).isEmpty()
        verifySuspend(exactly(0)) { api.deleteCollection(any()) }
    }

    @Test
    fun profileAndDetailRetryKeepTheListAndStopAtRepeatedOffset() = runTest {
        everySuspend { api.getCollections("me", 7) } throws failure
        everySuspend { api.getCollection(second.id) } throws failure
        with(component) {
            onLoadMore()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            assertThat(model.value.collections).isEqualTo(listOf(first))
            everySuspend { api.getCollections("me", 7) } returns CollectionsPage(listOf(first, second), 7)
            onRetry()
            onLoadMore()
            assertThat(model.value.hasMore).isFalse()
            assertThat(model.value.collections).isEqualTo(listOf(first, second))
            onOpen(second.id)
            assertThat(model.value.feedback).isEqualTo(Feedback.LOAD_FAILED)
            everySuspend { api.getCollection(second.id) } returns second
            onRetry()
            assertThat(model.value.selected).isEqualTo(second)
            onClose()
            assertThat(model.value.selected).isNull()
            assertThat(model.value.collections).isEqualTo(listOf(first, second))
            onClose()
            assertThat(dismissed).isTrue()
        }
        assertThat(errors).isEqualTo(listOf(failure, failure))
    }

    @Test
    fun lostCreationResponseChecksLaterPagesAndNeverAdoptsOrRepostsAPossibleMatch() = runTest {
        everySuspend { api.createCollection(draft) } throws IllegalStateException("invalid successful response")
        everySuspend { api.getCollections("me", 7) } returns CollectionsPage(listOf(second), null)
        with(component) {
            onEdit(draft)
            onCreate(draft)
            assertThat(model.value.unconfirmed).isEqualTo(draft)
            onCreate(draft)
            onRetry()
            assertThat(model.value.possibleDuplicate).isTrue()
            assertThat(model.value.selected).isNull()
            assertThat(model.value.collections).isEqualTo(listOf(first, second))
            assertThat(model.value.draft).isEqualTo(draft)
            onCreate(draft)
        }
        verifySuspend(exactly(1)) { api.createCollection(draft) }
        verifySuspend(exactly(1)) { api.getCollections("me", 7) }
    }

    @Test
    fun localAddressRequiresAValidProfileHost() = runTest {
        with(component) {
            onOpen(first.id)
            onToggleManage()
            candidate = candidate.copy(url = "")
            search("alex")
            assertThat(model.value.candidate).isNull()
            candidate = candidate.copy(url = "not a URL")
            search("alex")
            assertThat(model.value.candidate).isNull()
            candidate = candidate.copy(url = "https://social.example/@alex")
            search("alex")
            assertThat(model.value.candidate?.acct).isEqualTo("alex@social.example")
        }
    }

    @Test
    fun createEditDeleteUseServerMetadataAndRetryWritesOnlyOnExplicitAction() = runTest {
        val renamed = CollectionDraft("New name", "Updated", sensitive = true)
        val updated = second.copy(name = renamed.name, description = renamed.description, sensitive = true)
        everySuspend { api.createCollection(draft) } throws com.sedsoftware.tackle.domain.TackleException.RemoteServerException(null, 422, null)
        everySuspend { api.updateCollection(second.id, renamed) } returns updated
        everySuspend { api.deleteCollection(second.id) } returns Unit
        with(component) {
            val invalid = listOf(CollectionDraft(" "), CollectionDraft("🚵".repeat(41)), CollectionDraft("Sample", "ж".repeat(101)))
            invalid.forEach {
                onEdit(it)
                onCreate(it)
                assertThat(model.value.feedback).isEqualTo(Feedback.INVALID_DRAFT)
                assertThat(model.value.draft).isEqualTo(it)
            }
            onEdit(draft)
            verifySuspend(exactly(0)) { api.createCollection(any()) }
            onCreate(draft)
            assertThat(model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            everySuspend { api.createCollection(draft) } returns second
            onRetry()
            assertThat(model.value.selected).isNull()
            onCreate(draft)
            assertThat(model.value.selected).isEqualTo(second)
            assertThat(model.value.nextOffset).isEqualTo(8)
            onEdit(renamed)
            onUpdate(renamed)
            assertThat(model.value.selected).isEqualTo(updated)
            assertThat(model.value.collections).isEqualTo(listOf(updated, first))
            onDelete()
            assertThat(model.value.selected).isNull()
            assertThat(model.value.collections).isEqualTo(listOf(first))
            assertThat(model.value.nextOffset).isEqualTo(7)
        }
        verifySuspend(exactly(2)) { api.createCollection(draft) }
        assertThat(changes).isEqualTo(listOf(second.id to second, second.id to updated, second.id to null))
    }

    @Test
    fun missingCapabilityKeepsEditorAndAddressUntilExplicitResubmission() = runTest {
        with(component) {
            onOpen(first.id)
            onEdit(draft)
            capabilityEnabled = false
            onUpdate(draft)
            assertThat(model.value.inputPaused).isTrue()
            assertThat(model.value.draft).isEqualTo(draft)
            assertThat(model.value.address).isEmpty()
            onRetry()
            assertThat(model.value.available).isFalse()
            capabilityEnabled = true
            onRetry()
            assertThat(model.value.available).isTrue()
            assertThat(model.value.draft).isEqualTo(draft)
            assertThat(model.value.address).isEmpty()
            assertThat(changes).isEmpty()
            verifySuspend(exactly(0)) { api.updateCollection(any(), any()) }
            everySuspend { api.updateCollection(first.id, draft) } returns first.copy(name = draft.name)
            onUpdate(draft)
            assertThat(changes.single().first).isEqualTo(first.id)
            capabilityEnabled = false
            search("alex")
            assertThat(model.value.address).isEqualTo("alex")
            assertThat(model.value.inputPaused).isTrue()
        }
    }

    @Test
    fun blockedMembersDisappearFromDetailListCandidateAndLateResponses() = runTest {
        val original = first.copy(
            accounts = listOf(candidate),
            items = listOf(CollectionItem("item", candidate.id, "accepted")),
        )
        everySuspend { api.getCollection(first.id) } returns original
        with(component) {
            onOpen(first.id)
            search(candidate.acct)
            onAccountBlocked(candidate.id)
            assertThat(model.value.candidate).isNull()
            assertThat(model.value.selected).isEqualTo(first)
            assertThat(model.value.collections).isEqualTo(listOf(first))
            onClose()
            onClose()
            onClose()
            onOpen(first.id)
            assertThat(model.value.selected).isEqualTo(first)
            search(candidate.acct)
            assertThat(model.value.candidate).isNull()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOOKUP_FAILED)
        }
    }

    @Test
    fun blockingOwnerDuringLoadDoesNotDismissAnotherRouteOrRestoreTheirCollection() = runTest {
        val entry = first.copy(accountId = "other")
        val pending = CompletableDeferred<AccountCollection>()
        everySuspend { api.getCollection(first.id) } calls { pending.await() }
        with(create(detail = entry.id)) {
            onAccountBlocked(entry.accountId)
            pending.complete(entry)
            assertThat(model.value.selected).isNull()
            assertThat(model.value.detailId).isNull()
            assertThat(model.value.collections).isEmpty()
            assertThat(dismissed).isFalse()
            onClose()
            assertThat(dismissed).isTrue()
        }
    }

    @Test
    fun editorRetainsDraftOnFailureAndBackOnlyDismissesTheEditor() = runTest {
        everySuspend { api.createCollection(draft) } throws failure
        with(component) {
            onEdit(draft)
            onCreate(draft)
            assertThat(model.value.draft).isEqualTo(draft)
            onClose()
            assertThat(model.value.dirty).isTrue()
            onDiscard()
            assertThat(model.value.draft).isNull()
            assertThat(dismissed).isFalse()
            onOpen(first.id)
            search("alex")
            assertThat(model.value.candidate).isEqualTo(candidate.copy(acct = "alex@social.example"))
            onAddressChange("different")
            assertThat(model.value.candidate).isNull()
            onClose()
            onEdit(draft)
            onClose()
            onDiscard()
            assertThat(model.value.selected).isEqualTo(first)
            onEdit(draft)
            everySuspend { api.updateCollection(first.id, draft) } returns first.copy(name = draft.name)
            onUpdate(draft)
            assertThat(model.value.draft).isNull()
            assertThat(model.value.selected?.name).isEqualTo(draft.name)
        }
    }

    @Test
    fun originalValuesCloseCleanlyButVisibilityAloneCanRequireDiscard() = runTest {
        with(component) {
            val blank = CollectionDraft("")
            onEdit(blank)
            onClose()
            assertThat(model.value.draft).isNull()
            onOpen(first.id)
            val initial = CollectionDraft(first.name)
            onEdit(initial.copy(discoverable = true))
            onClose()
            val prompt = model.value.discardRequest
            assertThat(prompt != null).isTrue()
            onEdit(initial)
            onUpdate(initial.copy(discoverable = true))
            assertThat(model.value.discardRequest).isEqualTo(prompt)
            onClose()
            assertThat(model.value.draft?.discoverable).isEqualTo(true)
            onEdit(initial)
            onClose()
            assertThat(model.value.draft).isNull()
            onUpdate(initial)
            verifySuspend(exactly(0)) { api.updateCollection(any(), any()) }
        }
    }

    @Test
    fun featureApprovalAndPendingMembershipAreRespected() = runTest {
        val pending = CollectionItem("pending-item", candidate.id, "pending")
        everySuspend { api.addCollectionItem(first.id, candidate.id) } returns pending
        everySuspend { api.removeCollectionItem(first.id, pending.id) } returns Unit
        with(component) {
            onOpen(first.id)
            search("@alex")
            assertThat(model.value.canAdd).isFalse()
            onAdd()
            verifySuspend(exactly(0)) { api.addCollectionItem(any(), any()) }
            candidate = candidate.copy(featureApproval = FeatureApproval.MANUAL)
            search("@alex")
            assertThat(model.value.canAdd).isTrue()
            onAdd()
            assertThat(model.value.selected?.items).isEqualTo(listOf(pending))
            assertThat(model.value.selected?.accounts).isEqualTo(listOf(candidate.copy(acct = "alex@social.example")))
            search("@alex")
            onAdd()
            verifySuspend(exactly(1)) { api.addCollectionItem(any(), any()) }
            onClose()
            onRemove(candidate.id)
            assertThat(model.value.selected?.items).isEqualTo(listOf(pending))
            onRemove(pending.id)
            assertThat(model.value.selected).isEqualTo(first)
            candidate = candidate.copy(featureApproval = FeatureApproval.AUTOMATIC)
            search("@alex")
            search("@missing")
            assertThat(model.value.candidate).isNull()
            assertThat(model.value.feedback).isEqualTo(Feedback.LOOKUP_FAILED)
            onAdd()
            val accepted = pending.copy(state = "accepted")
            everySuspend { api.addCollectionItem(first.id, candidate.id) } returns accepted
            search("@alex")
            onAdd()
            assertThat(model.value.selected?.items).isEqualTo(listOf(accepted))
        }
    }

    @Test
    fun otherProfileIsReadOnlyAndFullCollectionRefusesAdditions() = runTest {
        val other = first.copy(accountId = "other", items = listOf(CollectionItem("foreign", "123", "accepted")))
        everySuspend { api.getCollections("other", 0) } returns CollectionsPage(listOf(other), null)
        everySuspend { api.getCollection(first.id) } returns other
        with(create(version = 11, profile = "other")) {
            onSection(Section.FEATURED)
            onCreate(draft)
            onOpen(first.id)
            assertThat(model.value.selected).isEqualTo(other)
            onUpdate(draft)
            onDelete()
            search("@alex")
            onRemove("foreign")
            onRevoke()
            assertThat(model.value.selected).isEqualTo(other)
            assertThat(errors).isEmpty()
        }
        verifySuspend(exactly(0)) { api.revokeCollectionItem(any(), any()) }
        verifySuspend(exactly(0)) { api.removeCollectionItem(any(), any()) }
        val full = first.copy(items = List(25) { CollectionItem("item$it", "$it", "accepted") })
        everySuspend { api.getCollection(first.id) } returns full
        candidate = candidate.copy(featureApproval = FeatureApproval.AUTOMATIC)
        component.onOpen(first.id)
        component.search("@alex")
        component.onAdd()
        verifySuspend(exactly(0)) { api.addCollectionItem(any(), any()) }
    }

    @Test
    fun revokedAndRejectedItemsDoNotConsumeMemberSlots() = runTest {
        val active = List(24) { CollectionItem("item$it", "$it", "pending") }
        val inactive = listOf(CollectionItem("old", null, "revoked"), CollectionItem("declined", null, "rejected"))
        everySuspend { api.getCollection(first.id) } returns first.copy(items = active + inactive)
        candidate = candidate.copy(featureApproval = FeatureApproval.AUTOMATIC)
        component.onOpen(first.id)
        component.search("@alex")
        assertThat(component.model.value.canAdd).isTrue()
    }

    @Test
    fun featuredPageRevokesOnlyMyItemAndKeepsServerCursorAfterSuccess() = runTest {
        val foreign = CollectionItem("foreign", "other", "accepted")
        val mine = CollectionItem("membership", "me", "accepted")
        val entry = first.copy(accountId = "other", items = listOf(foreign, mine))
        everySuspend { api.getInCollections("me", 0) } returns CollectionsPage(listOf(entry), 4)
        everySuspend { api.getCollection(entry.id) } returns entry
        everySuspend { api.revokeCollectionItem(entry.id, mine.id) } throws failure
        val another = second.copy(items = listOf(mine))
        everySuspend { api.getInCollections("me", 4) } returns CollectionsPage(listOf(another), null)
        with(component) {
            onSection(Section.FEATURED)
            onOpen(entry.id)
            assertThat(model.value.canRevoke).isTrue()
            onRevoke()
            assertThat(model.value.feedback).isEqualTo(Feedback.SAVE_FAILED)
            assertThat(model.value.selected).isEqualTo(entry)
            everySuspend { api.revokeCollectionItem(entry.id, mine.id) } returns Unit
            onRevoke()
            assertThat(model.value.collections).isEmpty()
            assertThat(model.value.selected).isNull()
            onLoadMore()
            assertThat(model.value.collections).isEqualTo(listOf(another))
            onSection(Section.PROFILE)
            assertThat(model.value.collections).isEqualTo(listOf(first))
            val revoked = entry.copy(items = listOf(foreign))
            everySuspend { api.getInCollections("me", 0) } returns CollectionsPage(listOf(revoked, another), null)
            onSection(Section.FEATURED)
            assertThat(model.value.collections).isEqualTo(listOf(another))
        }
        verifySuspend(exactly(2)) { api.revokeCollectionItem(first.id, mine.id) }
    }

    @Test
    fun directEntryUsesOnlyTheCollectionAndSerializesWrites() = runTest {
        val pending = CompletableDeferred<Unit>()
        everySuspend { api.deleteCollection(first.id) } calls { pending.await() }
        with(create(detail = first.id)) {
            assertThat(model.value.selected).isEqualTo(first)
            onDelete()
            onDelete()
            assertThat(model.value.busy).isTrue()
            pending.complete(Unit)
            assertThat(dismissed).isTrue()
        }
        verifySuspend(exactly(1)) { api.getCollections(any(), any()) }
        verifySuspend(exactly(1)) { api.deleteCollection(first.id) }
    }

    @Test
    fun manageIsIndependentOfRevealAndBackUnwindsOneLevelAtATime() = runTest {
        val own = first.copy(sensitive = true, items = listOf(CollectionItem("own-item", "me", "accepted")))
        everySuspend { api.getCollection(first.id) } returns own
        with(component) {
            onOpen(first.id)
            assertThat(model.value.canRevoke).isFalse()
            onRevoke()
            onToggleManage()
            assertThat(model.value.managing).isTrue()
            assertThat(model.value.revealed).isFalse()
            onReveal()
            onEdit(draft)
            onClose()
            onDiscard()
            assertThat(model.value.managing).isTrue()
            onClose()
            assertThat(model.value.managing).isFalse()
            assertThat(model.value.revealed).isTrue()
            onClose()
            onOpen(first.id)
            assertThat(model.value.revealed).isFalse()
            assertThat(model.value.managing).isFalse()
        }
        verifySuspend(exactly(0)) { api.revokeCollectionItem(any(), any()) }
    }

    @Test
    fun pendingMembershipAndDuplicateAcceptancesGrantNoRights() = runTest {
        val item = CollectionItem("mine", "me", "accepted")
        val duplicate = item.copy(id = "other-item")
        for (items in listOf(listOf(item.copy(state = "pending")), listOf(item, duplicate))) {
            everySuspend { api.getCollection(first.id) } returns first.copy(accountId = "other", items = items)
            with(create(detail = first.id)) {
                onToggleManage()
                assertThat(model.value.managing).isFalse()
                assertThat(model.value.canRevoke).isFalse()
                onRevoke()
                onRemove(item.id)
            }
        }
        verifySuspend(exactly(0)) { api.revokeCollectionItem(any(), any()) }
        verifySuspend(exactly(0)) { api.removeCollectionItem(any(), any()) }
    }

    @Test
    fun canceledDetailCannotReplaceNewSelectionOrItsPrivacyState() = runTest {
        val late = CompletableDeferred<AccountCollection>()
        val other = second.copy(sensitive = true, accountId = "other")
        everySuspend { api.getCollections("me", 7) } returns CollectionsPage(listOf(other), null)
        everySuspend { api.getCollection(first.id) } calls { withContext(NonCancellable) { late.await() } }
        everySuspend { api.getCollection(other.id) } returns other
        with(component) {
            onLoadMore()
            onOpen(first.id)
            onClose()
            onOpen(other.id)
            late.complete(first)
            assertThat(model.value.selected).isEqualTo(other)
            assertThat(model.value.revealed).isFalse()
            assertThat(model.value.ownCollection).isFalse()
            assertThat(errors).isEmpty()
        }
    }

    @Test
    fun sessionReplacementDuringCapabilityReadPreventsWrite() = runTest {
        val pending = CompletableDeferred<Int>()
        var checkingWrite = false
        with(create(detail = first.id, capability = { if (checkingWrite) pending.await() else 10 })) {
            checkingWrite = true
            onToggleManage()
            onDelete()
            sessionActive = false
            pending.complete(10)
            assertThat(model.value.selected).isNull()
            assertThat(model.value.managing).isFalse()
            assertThat(dismissed).isFalse()
            assertThat(changes).isEmpty()
        }
        verifySuspend(exactly(0)) { api.deleteCollection(any()) }
    }

    @Test
    fun lateRemovalFailureAfterSessionReplacementClearsPrivateDataWithoutReportingIt() = runTest {
        val item = CollectionItem("member-item", candidate.id, "accepted")
        val pending = CompletableDeferred<Unit>()
        everySuspend { api.getCollection(first.id) } returns first.copy(sensitive = true, items = listOf(item))
        everySuspend { api.removeCollectionItem(first.id, item.id) } calls { pending.await() }
        with(component) {
            onOpen(first.id)
            onReveal()
            onToggleManage()
            onRemove(item.id)
            onRemove(item.id)
            onClose()
            assertThat(model.value.busy).isTrue()
            sessionActive = false
            pending.completeExceptionally(failure)
            assertThat(model.value.collections).isEmpty()
            assertThat(model.value.selected).isNull()
            assertThat(model.value.revealed).isFalse()
            assertThat(model.value.managing).isFalse()
            assertThat(errors).isEmpty()
            assertThat(dismissed).isFalse()
        }
        verifySuspend(exactly(1)) { api.removeCollectionItem(first.id, item.id) }
    }

    @Test
    fun hiddenAndUnmanagedCollectionsRejectPickerAndStaleActions() = runTest {
        everySuspend { api.getCollection(first.id) } returns first.copy(sensitive = true)
        with(component) {
            onOpen(first.id)
            search("@alex")
            assertThat(model.value.pickerInstance).isNull()
            onReveal()
            onToggleManage()
            onOpenPicker()
            assertThat(model.value.pickerInstance).isNull()
            candidate = candidate.copy(featureApproval = FeatureApproval.AUTOMATIC)
            search("@alex")
            onEdit(draft)
            assertThat(model.value.draft).isNull()
            onAddressChange("new")
            onLookup("@alex")
            onAdd()
            assertThat(model.value.candidate).isNull()
            search("@alex")
            onAccountBlocked(candidate.id)
            onAdd()
            assertThat(model.value.candidate).isNull()
            verifySuspend(exactly(0)) { api.addCollectionItem(any(), any()) }
        }
    }
}
