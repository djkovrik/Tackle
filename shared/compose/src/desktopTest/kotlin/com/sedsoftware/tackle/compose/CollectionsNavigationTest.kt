@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

abstract class CollectionsFixture : PostCommandsFixture() {
    protected val members = List(25) {
        other.account.copy(id = "account-$it", acct = "reader$it@example.org", displayName = "Reader $it", avatar = "", avatarStatic = "https://example.invalid/member-$it")
    }
    protected val club = AccountCollection(
        "club", credentials.id, "Riders", "Private routes", discoverable = true, sensitive = true,
        items = members.mapIndexed { i, member -> CollectionItem("entry-$i", member.id, "accepted") },
        accounts = members,
    )
    private val guest = club.copy(accountId = other.account.id)
    private val featured = List(48) {
        guest.copy(
            id = "group-$it", name = "Group $it",
            items = listOf(CollectionItem("other-$it", "account-0", "accepted"), CollectionItem("self-$it", credentials.id, "accepted")),
        )
    }
    protected val writes = mutableListOf<Pair<String?, CollectionDraft>>()
    protected lateinit var server: MutableStateFlow<Instance>

    override fun cachedInstances(instance: Instance) = MutableStateFlow(instance).also { server = it }

    protected var ownerSearch = false
    protected val deleted = mutableListOf<String>()
    protected var mine = listOf(club)
    protected var loseCreationReceipt = false
    protected var listReads = 0
    protected val opens = mutableListOf<String>()
    protected val searches = mutableListOf<SearchRequestBundle>()
    protected val removals = mutableListOf<Pair<String, String>>()
    protected val revocations = mutableListOf<Pair<String, String>>()
    protected var pendingRead: CompletableDeferred<AccountCollection>? = null
    protected var pendingWrite: CompletableDeferred<Unit>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
            override var ownId = base.ownId
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun search(bundle: SearchRequestBundle): Search {
            searches += bundle
            return Search(emptyList(), emptyList(), emptyList(), if (ownerSearch) listOf(club) else featured.map { guest.copy(id = it.id) })
        }
    }

    override fun collectionsApi(default: CollectionsApi) = object : CollectionsApi by default {
        override suspend fun getCollections(accountId: String, offset: Int): CollectionsPage {
            listReads++
            return CollectionsPage(mine, null)
        }
        override suspend fun getInCollections(accountId: String, offset: Int) = CollectionsPage(featured, null)

        override suspend fun getCollection(id: String): AccountCollection {
            opens += id
            pendingRead?.let { return withContext(NonCancellable) { it.await() } }
            return when {
                id == club.id -> club
                searches.isNotEmpty() -> guest.copy(id = id)
                else -> featured.single { it.id == id }
            }
        }

        override suspend fun createCollection(draft: CollectionDraft) = write(null, draft)
        override suspend fun updateCollection(id: String, draft: CollectionDraft) = write(id, draft)

        private suspend fun write(id: String?, draft: CollectionDraft): AccountCollection {
            writes += id to draft
            if (loseCreationReceipt && id == null) {
                mine = listOf(club.copy(id = "created", name = draft.name)) + mine
                throw TackleException.SerializationException(IllegalStateException("malformed receipt"))
            }
            pendingWrite?.let { withContext(NonCancellable) { it.await() } }
            return AccountCollection(
                id ?: "new", credentials.id, draft.name, draft.description, draft.discoverable, draft.sensitive,
                items = if (id == club.id) club.items else emptyList(),
            )
        }

        override suspend fun deleteCollection(id: String) {
            deleted += id
            pendingWrite?.await()
        }

        override suspend fun removeCollectionItem(collectionId: String, itemId: String) {
            removals += collectionId to itemId
            pendingWrite?.await()
        }

        override suspend fun revokeCollectionItem(collectionId: String, itemId: String) {
            revocations += collectionId to itemId
            pendingWrite?.await()
        }
    }

    protected fun ComposeUiTest.catalog(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithText(if (ru) "Коллекции" else "Collections").performScrollTo().performClick()
        onNodeWithText(if (ru) "Мои" else "Mine").assertIsSelected()
    }

    protected fun ComposeUiTest.hidden() {
        listOf(club.description, members.first().acct, members.first().displayName).forEach { secret ->
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
        }
        onNodeWithTag("collections.item.entry-0").assertDoesNotExist()
        onNodeWithText("Add account").assertDoesNotExist()
    }

    protected fun RootComponent.collections() = (childStack.value.active.instance as RootComponent.Child.Collections).component
}

class CollectionsNavigationTest : CollectionsFixture() {
    private fun ComposeUiTest.offset(list: String, tag: String): Dp {
        val bounds = onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val top = onNodeWithTag(list).getUnclippedBoundsInRoot().top
        assertTrue(bounds.top < top && bounds.bottom > top, "Expected a clipped $tag at $top, got $bounds")
        return bounds.top - top
    }

    private fun ComposeUiTest.clip(list: String, index: Int, tag: String): Dp {
        onNodeWithTag(list).performScrollToIndex(index)
        onNodeWithTag(list).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        return offset(list, tag)
    }

    private fun ComposeUiTest.confirm(label: String) = onNode(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))

    @Test
    fun emptyMineHasOneCreationEntry() = mounted(version = 10) {
        mine = emptyList()
        catalog()
        onNodeWithText("No collections yet.").assertIsDisplayed()
        onNodeWithContentDescription("Create collection").assertDoesNotExist()
        onNodeWithText("Create collection").requestFocus().key(Key.Enter)
        onNodeWithTag("collection.name").assertIsDisplayed()
    }

    @Test
    fun ownerManagementDoesNotRevealOrMoveMembers() = mounted(version = 10, sheet = true) {
        catalog()
        hidden()
        onNodeWithTag("collections.row.club").requestFocus().key(Key.Enter)
        hidden()
        onNodeWithText("Leave collection").assertDoesNotExist()
        val mode = onNodeWithTag("collections.manage")
        mode.requestFocus().key(Key.Enter)
        hidden()
        onNodeWithText("Done").assertIsDisplayed()
        onNodeWithText("Show description and members").performScrollTo().performClick()
        onNodeWithText(club.description).performScrollTo().assertIsDisplayed()
        val top = clip("collections.detail", 11, "collections.item.entry-10")
        mode.requestFocus().key(Key.Enter)
        onNodeWithText("Manage").assertIsDisplayed()
        onNodeWithTag("collections.remove.entry-12").assertDoesNotExist()
        assertEquals(top, offset("collections.detail", "collections.item.entry-10"))
        mode.requestFocus().key(Key.Enter)
        assertEquals(top, offset("collections.detail", "collections.item.entry-10"))
        checkRemoval(top)
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Manage").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithTag("collections.row.club").performClick()
        hidden()
    }

    private fun ComposeUiTest.checkRemoval(top: Dp) {
        val remove = onNodeWithTag("collections.remove.entry-12")
        remove.requestFocus().key(Key.Enter)
        onNode(hasText(members[12].acct, substring = true) and hasAnyAncestor(isDialog())).assertIsDisplayed()
        confirm("Cancel").assertIsFocused().key(Key.Enter)
        remove.assertIsFocused()
        assertTrue(removals.isEmpty())
        assertEquals(top, offset("collections.detail", "collections.item.entry-10"))
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        remove.performClick()
        val submit = confirm("Remove").action()
        runOnIdle {
            submit()
            submit()
            assertEquals(listOf(club.id to "entry-12"), removals)
        }
        onNodeWithTag("collections.item.entry-12").assertIsDisplayed()
        runOnIdle { gate.completeExceptionally(TackleException.RemoteServerException(null, 503, null)) }
        onNodeWithText("Could not save changes. Try again.").assertIsDisplayed()
        onNodeWithTag("collections.item.entry-12").assertIsDisplayed()
        assertEquals(top, offset("collections.detail", "collections.item.entry-10"))
        remove.assertIsFocused()
        pendingWrite = null
        remove.performClick()
        confirm("Remove").performClick()
        onNodeWithTag("collections.item.entry-12").assertDoesNotExist()
        onNodeWithTag("collections.remove.entry-13").assertIsFocused()
        assertEquals(top, offset("collections.detail", "collections.item.entry-10"))
        onNodeWithTag("collections.remove.entry-10").performClick()
        confirm("Remove").performClick()
        assertEquals(top, offset("collections.detail", "collections.item.entry-11"))
        assertEquals(listOf("entry-12", "entry-12", "entry-10").map { club.id to it }, removals)
        assertTrue(revocations.isEmpty())
    }

    @Test
    fun acceptedMemberLeavesOnlyTheirItemAndReturnsToFeaturedPosition() = mounted(version = 10, dark = true) { root ->
        catalog()
        onNodeWithText("Featuring me").performClick()
        val top = clip("collections.catalog", 12, "collections.row.group-12")
        onNodeWithTag("collections.row.group-14").requestFocus().key(Key.Enter)
        hidden()
        onNodeWithTag("collections.manage").assertDoesNotExist()
        runOnIdle {
            root.collections().onToggleManage()
            val forbidden = CollectionDraft("Guest")
            root.collections().onEdit(forbidden)
            root.collections().onCreate(forbidden)
            root.collections().onUpdate(forbidden)
            assertEquals(null, root.collections().model.value.draft)
            assertTrue(writes.isEmpty())
            assertTrue(!root.collections().model.value.managing)
            root.collections().onRemove("other-14")
            root.collections().onRemove("self-14")
            assertTrue(removals.isEmpty())
        }
        val leave = onNodeWithText("Leave collection")
        leave.performClick()
        confirm("Cancel").performClick()
        assertTrue(revocations.isEmpty())
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        leave.performClick()
        confirm("Leave collection").performClick()
        onNodeWithTag("collections.detail").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf("group-14" to "self-14"), revocations)
            gate.complete(Unit)
        }
        onNodeWithText("Featuring me").assertIsSelected()
        onNodeWithTag("collections.row.group-14").assertDoesNotExist()
        onNodeWithTag("collections.row.group-15").assertIsDisplayed().assertIsFocused()
        assertEquals(top, offset("collections.catalog", "collections.row.group-12"))
        runOnIdle {
            assertEquals(listOf("group-14"), opens)
            assertTrue(removals.isEmpty())
            assertEquals(null, root.collections().model.value.selected)
        }
    }

    @Test
    fun deletingOnlyCollectionReturnsFocusToCloseOnEmptyCatalog() = mounted(version = 10) {
        deleteClubFromCatalog()
        onNodeWithText("No collections yet.").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").assertIsFocused().key(Key.Enter)
        onNodeWithContentDescription("Profile").assertIsDisplayed()
    }

    @Test
    fun deletingFirstCollectionReturnsFocusToRemainingRow() = mounted(version = 10) {
        mine = listOf(club, club.copy(id = "second", name = "Hikers"))
        deleteClubFromCatalog()
        onNodeWithTag("collections.row.second").assertIsDisplayed().assertIsFocused()
    }

    private fun ComposeUiTest.deleteClubFromCatalog() {
        catalog()
        onNodeWithTag("collections.row.club").requestFocus().key(Key.Enter)
        onNodeWithText("Show description and members").performClick()
        onNodeWithText("Manage").performClick()
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        onNodeWithText("Delete").performClick()
        confirm("Delete").performClick()
        onNodeWithTag("collections.detail").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf(club.id), deleted)
            gate.complete(Unit)
        }
        onNodeWithText("Mine").assertIsSelected()
        onNodeWithTag("collections.row.club").assertDoesNotExist()
    }

    @Test
    fun replacingIdleTokenClearsRevealedMembersAndPrompt() = idleChange(true)

    @Test
    fun replacingIdleAccountClearsRevealedMembersAndPrompt() = idleChange(false)

    private fun idleChange(changeToken: Boolean) {
        val images = mutableListOf<String>()
        mounted(version = 10, wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { images.add(it) }) { content() }
        }) {
            catalog()
            onNodeWithTag("collections.row.club").performClick()
            onNodeWithText("Manage").performClick()
            onNodeWithText("Edit").assertIsNotEnabled()
            hidden()
            runOnIdle { assertTrue(images.none { "/member-" in it }) }
            onNodeWithText("Show description and members").performClick()
            onNodeWithText("Edit").assertIsDisplayed()
            onNodeWithTag("collections.remove.entry-0").performClick()
            confirm("Cancel").assertIsDisplayed()
            runOnIdle {
                assertTrue(members.first().avatarStatic in images)
                if (changeToken) account.token = "another" else account.ownId = "another"
            }
            for (raw in listOf(false, true)) {
                for (secret in listOf(club.name, club.description, members.first().acct, members.first().displayName)) {
                    onNodeWithText(secret, substring = true, useUnmergedTree = raw).assertDoesNotExist()
                    onNodeWithContentDescription(secret, substring = true, useUnmergedTree = raw).assertDoesNotExist()
                }
            }
            confirm("Cancel").assertDoesNotExist()
            runOnIdle { assertTrue(removals.isEmpty()) }
        }
    }

    @Test
    fun deletingFromSearchBlocksProfileUntilReturningToResults() = mounted(version = 10) { root ->
        ownerSearch = true
        onNodeWithContentDescription("Explore").performClick()
        val query = onNodeWithTag("explore.query")
        query.requestFocus().performTextInput("riders")
        query.requestFocus().key(Key.Enter)
        onNodeWithTag("collection-club").performClick()
        onNodeWithText("Show description and members").performClick()
        onNodeWithText("Manage").performClick()
        val profile = onNodeWithTag("reactions.row.account-0")
        val stale = profile.action()
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        onNodeWithText("Delete").performClick()
        confirm("Delete").performClick()
        profile.assertIsNotEnabled()
        runOnIdle {
            stale()
            assertTrue(root.childStack.value.active.instance is RootComponent.Child.Collections)
            assertEquals(listOf("club"), deleted)
            gate.complete(Unit)
        }
        query.assertIsDisplayed()
        onNodeWithTag("collections.detail").assertDoesNotExist()
        onNodeWithTag("collection-club").assertDoesNotExist()
    }

    @Test
    fun guestBackRestoresSearchQueryFilterPartialOffsetAndFocus() = mounted(version = 10) { root ->
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithTag("explore.query").requestFocus().performTextInput("city routes")
        onNodeWithTag("explore.query").requestFocus().key(Key.Enter)
        val top = clip("search.results", 13, "collection-group-12")
        val row = onNodeWithTag("collection-group-14")
        row.requestFocus().key(Key.Enter)
        hidden()
        onNodeWithText("Show description and members").performClick()
        onNodeWithTag("collections.item.entry-0").assertIsDisplayed()
        onNodeWithTag("collections.manage").assertDoesNotExist()
        onNodeWithTag("collections.remove.entry-0").assertDoesNotExist()
        onNodeWithText("Leave collection").assertDoesNotExist()
        runOnIdle {
            root.collections().onToggleManage()
            assertTrue(!root.collections().model.value.managing)
            root.collections().onRemove("entry-0")
            root.collections().onRevoke()
            assertTrue(removals.isEmpty() && revocations.isEmpty())
        }
        onNodeWithContentDescription("Close screen").requestFocus().key(Key.Enter)
        onNodeWithText("city routes").assertIsDisplayed()
        onNodeWithText("All").assertIsSelected()
        row.assertIsFocused()
        assertEquals(top, offset("search.results", "collection-group-12"))
        assertEquals(listOf(SearchRequestBundle("city routes", limit = 20)), searches)
        assertEquals(listOf("group-14"), opens)
    }

    @Test
    fun delayedReadAfterBackCannotReplaceAnotherSelection() = mounted(version = 10) { root ->
        val second = club.copy(id = "second", name = "Hikers")
        mine = listOf(club, second)
        val gate = CompletableDeferred<AccountCollection>()
        pendingRead = gate
        catalog()
        onNodeWithTag("collections.row.club").performClick()
        onNodeWithContentDescription("Close screen").performClick()
        pendingRead = CompletableDeferred(second)
        onNodeWithTag("collections.row.second").performClick()
        onNodeWithText(second.name).assertIsDisplayed()
        runOnIdle { gate.complete(club) }
        onNodeWithText(second.name).assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf(club.id, second.id), opens)
            assertEquals(second.id, root.collections().model.value.selected?.id)
        }
    }

    @Test
    fun delayedOwnerReplyCannotExposeOldCollectionsAfterAccountChange() = mounted(version = 10) { root ->
        val gate = CompletableDeferred<AccountCollection>()
        pendingRead = gate
        catalog()
        onNodeWithTag("collections.row.club").performClick()
        runOnIdle {
            assertEquals(listOf(club.id), opens)
            account.ownId = "replacement"
            gate.complete(club)
        }
        hidden()
        onNodeWithText(club.name).assertDoesNotExist()
        onNodeWithTag("collections.manage").assertDoesNotExist()
        runOnIdle {
            val model = root.collections().model.value
            assertTrue(model.collections.isEmpty() && model.selected == null)
        }
    }

    @Test
    fun replacedSessionIgnoresLateUnauthorizedAndOldConfirmation() = mounted(version = 10) { root ->
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        catalog()
        onNodeWithText("Featuring me").performClick()
        onNodeWithTag("collections.row.group-0").performClick()
        onNodeWithText("Leave collection").performClick()
        val leave = confirm("Leave collection").action()
        runOnIdle {
            leave()
            account.token = "replacement"
            gate.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        }
        onNodeWithText("Group 0").assertDoesNotExist()
        onNodeWithText("Leave collection").assertDoesNotExist()
        runOnIdle {
            leave()
            assertEquals("replacement", account.token)
            assertEquals(listOf("group-0" to "self-0"), revocations)
            assertEquals(null, root.collections().model.value.selected)
        }
    }

    @Test
    fun russianNarrowManagementKeepsRevealSeparateAndActionsReachable() = mounted(
        version = 10, dark = true, sheet = true, locale = Locale.forLanguageTag("ru"),
    ) {
        catalog(ru = true)
        onNodeWithTag("collections.row.club").performClick()
        val manage = onNodeWithText("Управлять").assertIsDisplayed()
        assertTrue(manage.getUnclippedBoundsInRoot().right <= 320.dp)
        manage.requestFocus().key(Key.Enter)
        hidden()
        onNodeWithText("Добавить аккаунт").assertDoesNotExist()
        onNodeWithText("Готово").assertIsDisplayed()
        val reveal = onNodeWithText("Показать описание и состав").performScrollTo().assertIsDisplayed()
        assertTrue(reveal.getUnclippedBoundsInRoot().right <= 320.dp)
        reveal.requestFocus().key(Key.Enter)
        onNodeWithTag("collections.detail").performScrollToIndex(1)
        val remove = onNodeWithTag("collections.remove.entry-0").assertIsDisplayed()
        val bounds = remove.getUnclippedBoundsInRoot()
        assertTrue(bounds.right <= 320.dp && bounds.right - bounds.left >= 48.dp)
        remove.requestFocus().key(Key.Enter)
        confirm("Убрать").assertIsDisplayed()
    }
}

class CollectionEditorNavigationTest : CollectionsFixture() {
    @Test
    fun missingReceiptReconcilesReadOnlyWithoutAssumingOwnershipOfMatchingName() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").performClick()
        onNodeWithTag("collection.name").performTextReplacement("Trails")
        val submit = onNodeWithText("Create").action()
        runOnIdle {
            loseCreationReceipt = true
            submit()
        }
        onNodeWithText("Create").assertIsNotEnabled()
        val before = listReads
        onNodeWithText("Check collections").performClick()
        onNodeWithText("A collection with this name", substring = true).assertIsDisplayed()
        runOnIdle {
            submit()
            root.collections().onCreate(CollectionDraft("Trails"))
            assertEquals(1, writes.size)
            assertEquals(before + 1, listReads)
            assertEquals(null, root.collections().model.value.selected)
            assertEquals("Trails", root.collections().model.value.draft?.name)
        }
    }

    @Test
    fun retainedFieldActionsMergeOnlyInTheirOwnEditorAndPendingPostProtectsWindow() = mounted(version = 10) { root ->
        catalog()
        val open = onNodeWithContentDescription("Create collection")
        open.performClick()
        val listed = onNodeWithTag("collection.listed")
        val stale = listed.action()
        listed.performClick()
        runOnIdle {
            root.windowClose.request { error("Unexpected exit") }
            (root.windowClose.prompt.value as WindowClose.Prompt.Confirm).stay()
            root.collections().onClose()
            root.collections().onDiscard()
        }
        open.performClick()
        runOnIdle { stale() }
        listed.assertIsNotSelected()
        onNodeWithTag("collection.name").performTextReplacement("Routes")
        val show = listed.action()
        val warn = onNodeWithTag("collection.sensitive").action()
        runOnIdle {
            show()
            warn()
            pendingWrite = CompletableDeferred()
        }
        onNodeWithText("Create").performClick()
        runOnIdle {
            assertEquals(CollectionDraft("Routes", "", true, true), writes.single().second)
            root.windowClose.request { error("Unexpected exit") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            pendingWrite?.complete(Unit)
        }
        waitForIdle()
        runOnIdle { assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value) }
    }

    @Test
    fun windowReplacesDiscardAndInvalidatesStaleDecision() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").performClick()
        val name = onNodeWithTag("collection.name")
        name.performTextReplacement("x".repeat(41))
        name.requestFocus().performTextInputSelection(TextRange(2, 6))
        runOnIdle { root.windowClose.request { error("Unexpected exit") } }
        onNodeWithText("Stay").assertIsFocused().key(Key.Escape)
        onNodeWithText("Stay").assertDoesNotExist()
        name.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(2, 6)))
        runOnIdle { root.collections().onClose() }
        onNodeWithTag("collection.stay").assertIsDisplayed()
        runOnIdle { root.windowClose.request { error("Unexpected exit") } }
        onNodeWithTag("collection.stay").assertDoesNotExist()
        runOnIdle {
            val prompt = root.windowClose.prompt.value as WindowClose.Prompt.Confirm
            assertEquals(setOf(WindowClose.Form.Collection), prompt.forms)
            account.ownId = "replacement"
            prompt.discard()
            assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value)
        }
    }

    @Test
    fun revertedVisibilityIsCleanAtWindowClose() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").performClick()
        onNodeWithTag("collection.listed").performClick()
        onNodeWithTag("collection.link").performClick()
        runOnIdle {
            var exits = 0
            root.windowClose.request { exits++ }
            assertEquals(1, exits)
        }
    }

    @Test
    fun createCountsCodePointsAndRefreshRetryNeverRepeatsPost() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").requestFocus().key(Key.Enter)
        val name = onNodeWithTag("collection.name")
        val description = onNodeWithTag("collection.description")
        val save = onNodeWithText("Create").assertIsNotEnabled()
        onNodeWithText("By link").assertIsSelected()
        onNodeWithTag("collection.listed").assertIsNotSelected()
        onNodeWithTag("collection.sensitive").assertIsOff()
        val title = "я".repeat(39) + "🚲"
        val body = "ї".repeat(97) + "e\u0301🚲"
        name.performTextReplacement("   ")
        save.assertIsNotEnabled()
        name.performTextReplacement(title)
        onNodeWithText("40 / 40").assertIsDisplayed()
        save.assertIsEnabled()
        name.performTextInputSelection(TextRange(title.length))
        name.performTextInput("🌍")
        onNodeWithText("41 / 40").assertIsDisplayed()
        save.assertIsNotEnabled()
        runOnIdle { assertEquals(title + "🌍", root.collections().model.value.draft?.name) }
        name.performTextReplacement(title)
        description.performTextReplacement(body + "🚲")
        onNodeWithText("101 / 100").performScrollTo().assertIsDisplayed()
        save.assertIsNotEnabled()
        runOnIdle {
            assertEquals(body + "🚲", root.collections().model.value.draft?.description)
            assertTrue(writes.isEmpty())
        }
        description.performTextReplacement(body)
        onNodeWithText("100 / 100").performScrollTo().assertIsDisplayed()
        val post = save.assertIsEnabled().action()
        val draft = CollectionDraft(title, body)
        runOnIdle {
            post()
            post()
            assertEquals(null to draft, writes.single())
            assertEquals("new", root.collections().model.value.selected?.id)
        }
        name.assertDoesNotExist()
        onNodeWithContentDescription("Close screen").performClick()
        pendingRead = CompletableDeferred<AccountCollection>().also {
            it.completeExceptionally(TackleException.RemoteServerException(null, 503, null))
        }
        onNodeWithTag("collections.row.new").performClick()
        onNodeWithText("Could not load collections.").assertIsDisplayed()
        pendingRead = CompletableDeferred(AccountCollection("new", credentials.id, title, body))
        onNodeWithText("Retry").performClick()
        onNodeWithTag("collections.detail").assertIsDisplayed()
        runOnIdle {
            post()
            assertEquals(listOf("new", "new"), opens)
            assertEquals(null to draft, writes.single())
        }
    }

    @Test
    fun identicalCreateFailuresRequireFreshExplicitRetry() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").performClick()
        onNodeWithTag("collection.name").performTextReplacement("Routes")
        pendingWrite = CompletableDeferred<Unit>().also {
            it.completeExceptionally(TackleException.RemoteServerException(null, 503, null))
        }
        onNodeWithText("Create").requestFocus().key(Key.Enter)
        val retry = onNodeWithText("Retry").action()
        runOnIdle {
            assertEquals(1, writes.size)
            retry()
            retry()
            assertEquals(2, writes.size)
            root.collections().onRetry()
            pendingWrite = null
        }
        onNodeWithText("Retry").requestFocus().key(Key.Enter)
        onNodeWithTag("collections.detail").assertIsDisplayed()
        runOnIdle {
            assertEquals(List<Pair<String?, CollectionDraft>>(3) { null to CollectionDraft("Routes") }, writes)
        }
    }

    private fun ComposeUiTest.editClub(root: RootComponent) {
        catalog()
        onNodeWithTag("collections.row.club").performClick()
        onNodeWithText("Manage").performClick()
        onNodeWithText("Edit").assertIsNotEnabled()
        runOnIdle {
            val forbidden = CollectionDraft("Unrevealed")
            root.collections().onEdit(forbidden)
            root.collections().onUpdate(forbidden)
            assertEquals(null, root.collections().model.value.draft)
            assertTrue(writes.isEmpty())
        }
        hidden()
        onNodeWithText("Show description and members").performClick()
        onNodeWithText("Edit").requestFocus().key(Key.Enter)
        onNodeWithText(club.name).assertIsDisplayed()
        onNodeWithText(club.description).assertIsDisplayed()
        onNodeWithTag("collection.listed").assertIsSelected()
        onNodeWithTag("collection.sensitive").assertIsOn()
        runOnIdle {
            assertEquals(CollectionDraft(club.name, club.description, true, true), root.collections().model.value.draft)
        }
    }

    @Test
    fun editRetainsSelectionAndCaretUntilExplicitRetry() = mounted(version = 10, dark = true) { root ->
        editClub(root)
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        onNodeWithTag("collection.link").requestFocus().key(Key.Enter)
        onNodeWithTag("collection.listed").assertIsNotSelected()
        onNodeWithTag("collection.sensitive").assertIsOn().performClick()
        val name = onNodeWithTag("collection.name")
        val description = onNodeWithTag("collection.description")
        name.requestFocus().performTextInputSelection(TextRange(2))
        name.performTextInput("!")
        description.performTextReplacement("Новый маршрут")
        description.requestFocus().performTextInputSelection(TextRange(1, 5))
        val patch = onNodeWithText("Save").action()
        val expected: Pair<String?, CollectionDraft> = club.id to CollectionDraft("Ri!ders", "Новый маршрут")
        runOnIdle {
            patch()
            patch()
            root.windowClose.request { error("Unexpected exit during PATCH") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            root.onBack()
            assertEquals(expected, writes.single())
        }
        onNodeWithText("Save").assertIsNotEnabled()
        onNodeWithContentDescription("Close screen").assertIsNotEnabled()
        runOnIdle { gate.completeExceptionally(TackleException.RemoteServerException(null, 503, null)) }
        onNodeWithText("Could not save the collection.", substring = true).assertIsDisplayed()
        name.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(3)))
        description.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(1, 5)))
        val retry = onNodeWithText("Retry").action()
        runOnIdle {
            root.collections().onRetry()
            assertEquals(expected.second, root.collections().model.value.draft)
            assertEquals(expected, writes.single())
            pendingWrite = null
            retry()
            retry()
            patch()
            assertEquals(listOf(expected, expected), writes)
            assertEquals(members, root.collections().model.value.selected?.accounts)
        }
        onNodeWithText(expected.second.name).assertIsDisplayed()
        onNodeWithText("Manage").assertIsDisplayed()
        name.assertDoesNotExist()
    }

    @Test
    fun unavailableCheckNeverWritesUntilExplicitCreate() = mounted(version = 10) { root ->
        catalog()
        onNodeWithContentDescription("Create collection").performClick()
        onNodeWithTag("collection.name").performTextReplacement("Routes")
        onNodeWithTag("collection.listed").performClick()
        onNodeWithTag("collection.sensitive").performClick()
        val supported = server.value
        runOnIdle { server.value = supported.copy(config = supported.config.copy(mastodonApiVersion = 9)) }
        onNodeWithText("Create").performClick()
        onNodeWithText("Create").assertIsNotEnabled()
        runOnIdle { server.value = supported }
        onNodeWithText("Check availability").performClick()
        onNodeWithTag("collection.name").assertIsFocused()
        val expected = CollectionDraft("Routes", discoverable = true, sensitive = true)
        runOnIdle {
            assertEquals(expected, root.collections().model.value.draft)
            assertTrue(writes.isEmpty())
        }
        onNodeWithText("Create").requestFocus().key(Key.Enter)
        onNodeWithText("Show description and members").assertIsDisplayed()
        runOnIdle { assertEquals(null to expected, writes.single()) }
    }

    @Test
    fun rootBackDiscardReturnsToRevealedOwnerWithoutWriting() = mounted(version = 10) { root ->
        editClub(root)
        onNodeWithTag("collection.sensitive").performClick()
        runOnIdle { root.onBack() }
        onNodeWithTag("collection.stay").assertIsFocused().key(Key.Enter)
        onNodeWithTag("collection.sensitive").assertIsOff()
        runOnIdle { root.onBack() }
        onNodeWithTag("collection.discard").requestFocus().key(Key.Enter)
        onNodeWithText("Done").assertIsDisplayed()
        onNodeWithText(club.description).assertIsDisplayed()
        runOnIdle {
            assertEquals(club, root.collections().model.value.selected)
            assertEquals(null, root.collections().model.value.draft)
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun accountReplacementInvalidatesDiscardAndClearsSensitiveDraft() = mounted(version = 10) { root ->
        editClub(root)
        onNodeWithTag("collection.description").performTextReplacement("Secret route")
        runOnIdle { root.onBack() }
        val discard = onNodeWithTag("collection.discard").action()
        runOnIdle { account.ownId = "replacement" }
        onNodeWithTag("collection.discard").assertDoesNotExist()
        onNodeWithText("Secret route", useUnmergedTree = true).assertDoesNotExist()
        hidden()
        runOnIdle {
            discard()
            assertEquals(null, root.collections().model.value.draft)
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun replacedTokenDropsLatePatchAndOldActions() = mounted(version = 10) { root ->
        editClub(root)
        val gate = CompletableDeferred<Unit>()
        pendingWrite = gate
        onNodeWithTag("collection.name").performTextReplacement("Secret draft")
        val save = onNodeWithText("Save").action()
        runOnIdle {
            save()
            account.token = "replacement"
            gate.complete(Unit)
            save()
        }
        hidden()
        onNodeWithText("Secret draft").assertDoesNotExist()
        onNodeWithTag("collection.name").assertDoesNotExist()
        runOnIdle {
            assertEquals(1, writes.size)
            assertEquals(null, root.collections().model.value.selected)
            assertTrue(root.collections().model.value.collections.isEmpty())
        }
    }

    @Test
    fun narrowKeyboardCancelAndConfirmAcrossThemesAndLanguages() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            val keyboard = mutableStateOf(false)
            mounted(
                version = 10, sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
                wrap = { content -> Box(Modifier.padding(bottom = if (keyboard.value) 252.dp else 0.dp)) { content() } },
            ) { root ->
                catalog(ru)
                onNodeWithContentDescription(if (ru) "Создать коллекцию" else "Create collection").requestFocus().key(Key.Enter)
                onNodeWithText(if (ru) "По ссылке" else "By link").assertIsSelected()
                runOnIdle { keyboard.value = true }
                val name = onNodeWithTag("collection.name")
                name.performTextReplacement("🚲".repeat(41))
                onNodeWithText(if (ru) "Уберите лишние символы" else "Remove extra characters").performScrollTo().assertIsDisplayed()
                val save = onNodeWithText(if (ru) "Создать" else "Create")
                val bounds = save.assertIsNotEnabled().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp && bounds.bottom <= 388.dp)
                onNodeWithTag("collection.listed").performScrollTo().requestFocus().key(Key.Enter)
                onNodeWithTag("collection.listed").assertIsSelected().key(Key.Escape)
                val stale = onNodeWithTag("collection.discard").action()
                onNodeWithTag("collection.stay").assertIsFocused().key(Key.Escape)
                runOnIdle { assertEquals("🚲".repeat(41), root.collections().model.value.draft?.name) }
                name.performScrollTo().requestFocus().key(Key.Back)
                runOnIdle { stale() }
                onNodeWithTag("collection.discard").performScrollTo().requestFocus().key(Key.Enter)
                name.assertDoesNotExist()
                onNodeWithTag("collections.row.club").assertIsDisplayed()
                runOnIdle { assertTrue(writes.isEmpty()) }
            }
        }
    }
}
