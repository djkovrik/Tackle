@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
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
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

class CollectionsNavigationTest : PostCommandsFixture() {
    private val members = List(25) {
        other.account.copy(id = "account-$it", acct = "reader$it@example.org", displayName = "Reader $it", avatar = "", avatarStatic = "https://example.invalid/member-$it")
    }
    private val club = AccountCollection(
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
    private var ownerSearch = false
    private val deleted = mutableListOf<String>()
    private var mine = listOf(club)
    private val opens = mutableListOf<String>()
    private val searches = mutableListOf<SearchRequestBundle>()
    private val removals = mutableListOf<Pair<String, String>>()
    private val revocations = mutableListOf<Pair<String, String>>()
    private var pendingRead: CompletableDeferred<AccountCollection>? = null
    private var pendingWrite: CompletableDeferred<Unit>? = null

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
        override suspend fun getCollections(accountId: String, offset: Int) = CollectionsPage(mine, null)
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

    private fun ComposeUiTest.catalog(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithText(if (ru) "Коллекции" else "Collections").performScrollTo().performClick()
        onNodeWithText(if (ru) "Мои" else "Mine").assertIsSelected()
    }

    private fun ComposeUiTest.hidden() {
        listOf(club.description, members.first().acct, members.first().displayName).forEach { secret ->
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
        }
        onNodeWithTag("collections.item.entry-0").assertDoesNotExist()
        onNodeWithText("Add account").assertDoesNotExist()
    }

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

    private fun RootComponent.collections() = (childStack.value.active.instance as RootComponent.Child.Collections).component

    @Test
    fun emptyMineHasOneCreationEntry() = mounted(version = 10) {
        mine = emptyList()
        catalog()
        onNodeWithText("No collections yet.").assertIsDisplayed()
        onNodeWithContentDescription("Create collection").assertDoesNotExist()
        onNodeWithText("Create collection").requestFocus().key(Key.Enter)
        onNodeWithText("Name (up to 40 characters)").assertIsDisplayed()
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
