@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf

class ListManagementNavigationTest : PostCommandsFixture() {
    private val group = MastodonList("042", "Club", ListRepliesPolicy.FOLLOWED, true)
    private var groups = listOf(group, MastodonList("42", group.title, null, null))
    private var members = List(45) { i ->
        other.account.copy(id = "0$i", acct = "alex$i@social.example", displayName = "Alex")
    }
    private val subscriptions = members.associate { it.id to Relationship(it.id, following = true, followedBy = true) }.toMutableMap()
    private val unfollows = mutableListOf<String>()
    private val removals = mutableListOf<Pair<String, List<String>>>()
    private val creations = mutableListOf<ParamsList>()
    private val edits = mutableListOf<Pair<String, ParamsList>>()
    private var pending: CompletableDeferred<Unit>? = null
    private var listReads = 0
    private var legacy = false
    private var lostReceipt = false
    private var reconciliationFailed = false
    private val checks = mutableListOf<String>()

    override fun cachedInstances(instance: Instance) = flowOf(
        if (legacy) instance.copy(version = "3.2.1", config = instance.config.copy(mastodonApiVersion = null)) else instance,
    )

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getLists(): List<MastodonList> {
            listReads++
            return groups
        }

        override suspend fun getList(id: String) = groups.single { it.id == id }

        override suspend fun createList(params: ParamsList): MastodonList {
            creations += params
            pending?.await()
            val created = MastodonList("created", params.title, params.repliesPolicy, params.exclusive)
            groups += created
            check(!lostReceipt)
            return created
        }

        override suspend fun updateList(id: String, params: ParamsList): MastodonList {
            edits += id to params
            val updated = MastodonList(id, params.title, params.repliesPolicy, params.exclusive)
            groups = groups.map { if (it.id == id) updated else it }
            return updated
        }

        override suspend fun getListAccounts(id: String, maxId: String?): AccountPage {
            check(id == group.id && maxId == null)
            return AccountPage(members, null)
        }

        override suspend fun removeListAccounts(id: String, accountIds: List<String>) {
            removals += id to accountIds
            pending?.await()
            members = members.filterNot { it.id in accountIds }
            check(!lostReceipt)
        }

        override suspend fun getAccountLists(accountId: String): List<MastodonList> {
            checks += accountId
            check(!reconciliationFailed)
            return if (members.any { it.id == accountId }) listOf(group) else emptyList()
        }

        override suspend fun getRelationships(ids: List<String>) = ids.map {
            subscriptions[it] ?: Relationship(it, following = true)
        }

        override suspend fun unfollow(id: String): Relationship {
            unfollows += id
            return subscriptions.getValue(id).copy(following = false).also { subscriptions[id] = it }
        }
    }

    @Test
    fun cancelledDiscardRestoresReplyAndExclusiveFocus() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-new").performClick()
        onNodeWithTag("list-name").performTextReplacement("Summer")
        listOf("list-policy", "list-exclusive").forEach { tag ->
            val origin = onNodeWithTag(tag).performScrollTo().requestFocus().assertIsFocused()
            runOnIdle { root.onBack() }
            onNodeWithTag("list-cancel").assertIsFocused().key(Key.Escape)
            origin.assertIsFocused()
        }
    }

    @Test
    fun rejectedCreationPreservesFieldsAndOnlyExplicitRetrySendsTheSameTrimmedPayload() = mounted(sheet = true) { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-new").requestFocus().key(Key.Enter)
        val name = onNodeWithTag("list-name").assertIsFocused()
        val save = onNodeWithTag("list-save").assertIsNotEnabled()
        runOnIdle { assertEquals(ParamsList("", ListRepliesPolicy.LIST, false), root.lists().editor?.draft) }
        onNodeWithTag("list-delete").assertDoesNotExist()
        name.performTextReplacement("   ")
        save.assertIsNotEnabled()
        val title = "  Morning rides  "
        name.performTextReplacement(title)
        runOnIdle { root.onBack() }
        onNodeWithTag("list-cancel").assertIsFocused().key(Key.Enter)
        name.assert(hasText(title))
        onNodeWithTag("list-exclusive").assertIsOff().performScrollTo().performClick()
        onNodeWithTag("list-policy").performScrollTo().performClick()
        onNodeWithTag("list-policy-LIST").assertIsSelected()
        onNodeWithTag("list-policy-NONE").performScrollTo().performClick()
        val send = save.action()
        val gate = CompletableDeferred<Unit>()
        val payload = ParamsList("Morning rides", ListRepliesPolicy.NONE, true)
        runOnIdle {
            pending = gate
            send()
            send()
            root.onBack()
            root.windowClose.request { error("Unexpected exit") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            assertEquals(listOf(payload), creations)
            gate.completeExceptionally(TackleException.RemoteServerException(null, 422, null))
            pending = null
        }
        name.assert(hasText(title))
        onNodeWithTag("list-exclusive").assertIsOn()
        onNodeWithTag("list-policy-NONE").assertIsSelected()
        runOnIdle {
            send()
            assertEquals(listOf(payload), creations)
        }
        onNodeWithTag("list-retry").performScrollTo().performClick()
        name.assertDoesNotExist()
        runOnIdle {
            assertEquals(List(2) { payload }, creations)
            assertEquals("Morning rides", root.lists().lists.single { it.id == "created" }.title)
        }
    }

    @Test
    fun russianEditorShowsOriginalSettingsAndOmitsUnknownValuesOnTheOtherSameNamedList() = mounted(
        sheet = true, dark = true, locale = Locale.forLanguageTag("ru"),
    ) {
        russianCatalog()
        onNodeWithTag("lists-edit-042").performScrollTo().performClick()
        val name = onNodeWithTag("list-name").assert(hasText(group.title))
        onNodeWithTag("list-exclusive").assertIsOn()
        onNodeWithTag("list-policy").performScrollTo().performClick()
        onNodeWithTag("list-policy-FOLLOWED").assertIsSelected()
        onNodeWithTag("list-policy-LIST").performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithTag("list-save").assertIsDisplayed().performClick()
        name.assertDoesNotExist()
        onNodeWithTag("lists-edit-42").performScrollTo().performClick()
        onNodeWithTag("list-exclusive").assertDoesNotExist()
        onNodeWithTag("list-policy").assertDoesNotExist()
        name.performTextReplacement("Лес")
        onNodeWithTag("list-save").performClick()
        runOnIdle {
            assertEquals(listOf("042" to ParamsList("Club", ListRepliesPolicy.LIST, true), "42" to ParamsList("Лес")), edits)
        }
    }

    @Test
    fun ambiguousCreationWithMatchingTitleOnlyChecksTheCatalogAndPreservesDraft() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-new").performClick()
        val name = onNodeWithTag("list-name")
        name.performTextReplacement(" Club ")
        val save = onNodeWithTag("list-save")
        val stale = save.action()
        runOnIdle { lostReceipt = true }
        save.performClick()
        name.assert(hasText(" Club "))
        save.assertIsNotEnabled()
        val before = runOnIdle {
            assertTrue(root.lists().uncertain)
            assertEquals(3, root.lists().lists.count { it.title == "Club" })
            listReads
        }
        onNodeWithTag("list-retry").performClick()
        runOnIdle {
            stale()
            assertEquals(before + 1, listReads)
            assertEquals(listOf(ParamsList("Club", ListRepliesPolicy.LIST, false)), creations)
            assertEquals(" Club ", root.lists().editor?.draft?.title)
        }
    }

    @Test
    fun oldServerCreationSendsOnlyTitle() {
        legacy = true
        mounted {
            openHomeSection("Lists")
            onNodeWithTag("lists-new").performClick()
            onNodeWithTag("list-exclusive").assertDoesNotExist()
            onNodeWithTag("list-policy").assertDoesNotExist()
            onNodeWithTag("list-name").performTextReplacement(" Walks ")
            onNodeWithTag("list-save").performClick()
            runOnIdle { assertEquals(listOf(ParamsList("Walks")), creations) }
        }
    }

    @Test
    fun cancellingWindowAndLocalDiscardPreservesSelectionAndDiscardNeverWrites() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-new").performClick()
        val name = onNodeWithTag("list-name")
        name.performTextReplacement("Morning rides")
        val range = TextRange(2, 6)
        name.requestFocus().performTextInputSelection(range)
        runOnIdle {
            root.windowClose.request { error("Unexpected exit") }
            val prompt = root.windowClose.prompt.value as WindowClose.Prompt.Confirm
            assertEquals(setOf(WindowClose.Form.ListChanges), prompt.forms)
        }
        onNodeWithText("Stay").assertIsFocused().key(Key.Escape)
        name.assertIsFocused().assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, range))
        runOnIdle { root.onBack() }
        onNodeWithTag("list-cancel").assertIsFocused().key(Key.Escape)
        name.assertIsFocused().assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, range))
        onNodeWithTag("list-close").performClick()
        onNodeWithTag("list-discard").performClick()
        name.assertDoesNotExist()
        runOnIdle { assertTrue(creations.isEmpty()) }
    }

    @Test
    fun cancellingAndRetryingAClippedRowPreservesItsOffsetAndBothDirectionsOfFollowing() = mounted(sheet = true) { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-manage").performClick()
        onNodeWithTag("lists-members-042").requestFocus().key(Key.Enter)
        val person = members[12]
        val survivor = members[13]
        val before = subscriptions.toMap()
        val command = group.id to listOf(person.id)
        val list = onNodeWithTag("members-rows").performScrollToIndex(13)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        val top = list.getUnclippedBoundsInRoot().top
        val row = onNodeWithTag("member-row-012")
        val anchor = row.getUnclippedBoundsInRoot()
        assertEquals(top - 17.dp, anchor.top)
        assertTrue(anchor.bottom > top)
        val remove = onNodeWithTag("member-remove-012").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        onNodeWithContentDescription("Remove @alex12@social.example from the list").assertIsDisplayed()
        remove.performClick()
        onNodeWithText("Remove from “Club”?").assertIsDisplayed()
        onNodeWithText("You’ll still follow @alex12@social.example.").assertIsDisplayed()
        val confirm = onNodeWithTag("member-confirm")
        val cancelled = confirm.action()
        onNodeWithTag("member-cancel").assertIsFocused().key(Key.Escape)
        remove.assertIsFocused()
        assertEquals(anchor.top, row.getUnclippedBoundsInRoot().top)
        remove.key(Key.Enter)
        val send = confirm.action()
        val gate = CompletableDeferred<Unit>()
        runOnIdle {
            cancelled()
            assertTrue(removals.isEmpty())
            pending = gate
            send()
            send()
            assertEquals(listOf(command), removals)
            assertEquals(person, root.lists().members[12])
            gate.completeExceptionally(TackleException.RemoteServerException(null, 403, null))
            pending = null
        }
        onNodeWithText("Could not remove this member. Try again.").assertIsDisplayed()
        assertEquals(anchor.top, row.getUnclippedBoundsInRoot().top)
        runOnIdle {
            send()
            assertEquals(listOf(command), removals)
            assertEquals(person, root.lists().members[12])
        }
        confirm.assertIsFocused().key(Key.Enter)
        row.assertDoesNotExist()
        onNodeWithTag("member-remove-013").assertIsFocused()
        assertEquals(anchor.top, onNodeWithTag("member-row-013").getUnclippedBoundsInRoot().top)
        runOnIdle {
            assertEquals(List(2) { command }, removals)
            assertEquals(survivor, root.lists().members[12])
            assertTrue(unfollows.isEmpty())
            assertEquals(before, subscriptions)
            root.onBack()
        }
        onNodeWithTag("lists-manage").assertIsSelected()
        onNodeWithTag("lists-members-042").assertIsDisplayed()
    }

    @Test
    fun lostMemberReceiptRetriesOnlyTheReadAndObsoleteConfirmationCannotTargetAnotherRoute() = mounted(
        sheet = true, dark = true, locale = Locale.forLanguageTag("ru"),
    ) { root ->
        russianCatalog()
        onNodeWithTag("lists-members-042").performClick()
        val remove = onNodeWithTag("member-remove-00").performScrollTo().assertIsDisplayed()
        assertTrue(remove.getUnclippedBoundsInRoot().right <= 320.dp)
        remove.performClick()
        val confirm = onNodeWithTag("member-confirm")
        val stale = confirm.action()
        runOnIdle {
            lostReceipt = true
            reconciliationFailed = true
        }
        confirm.performClick()
        runOnIdle {
            assertEquals("00", root.lists().members.first().id)
            assertEquals(listOf("00"), checks)
            reconciliationFailed = false
        }
        confirm.performClick()
        remove.assertDoesNotExist()
        onNodeWithTag("member-remove-01").assertIsFocused()
        runOnIdle {
            assertEquals(listOf("00", "00"), checks)
            root.onBack()
            root.onBack()
            root.onBack()
            stale()
            assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
            assertEquals(listOf(group.id to listOf("00")), removals)
            assertTrue(unfollows.isEmpty())
        }
    }

    @Test
    fun profileChooserCannotInvokeListManagementEvenWithAnExistingListId() {
        rows = listOf(other)
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithContentDescription("Profile actions").performClick()
            onNodeWithText("Lists").performScrollTo().performClick()
            onNodeWithTag("lists-open-042").assertIsDisplayed()
            onNodeWithTag("lists-manage").assertDoesNotExist()
            onNodeWithTag("lists-new").assertDoesNotExist()
            runOnIdle {
                val picker = (root.childStack.value.active.instance as RootComponent.Child.Lists).component
                picker.onEdit(null)
                picker.onEdit(group.id)
                picker.onMembers(group.id)
                picker.onRequestRemoval(group.id, members.first().id)
                assertEquals(null, picker.model.value.editor)
                assertEquals(null, picker.model.value.selected)
                assertEquals(null, picker.model.value.removal)
                assertTrue(removals.isEmpty() && creations.isEmpty() && edits.isEmpty())
            }
        }
    }

    @Test
    fun narrowRussianLight() = narrowManagement(ru = true)

    @Test
    fun narrowEnglishDark() = narrowManagement(ru = false)

    private fun narrowManagement(ru: Boolean) = mounted(
        sheet = true, dark = !ru, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
    ) { root ->
        if (ru) russianCatalog() else {
            openHomeSection("Lists")
            onNodeWithTag("lists-manage").performClick()
        }
        onNodeWithTag("lists-edit-042").performScrollTo().performClick()
        onNodeWithTag("list-name").assert(hasText(group.title))
        onNodeWithTag("list-policy").performScrollTo().performClick()
        onNodeWithTag("list-policy-FOLLOWED").performScrollTo().assertIsSelected()
        runOnIdle { root.onBack() }
        onNodeWithTag("lists-members-042").performScrollTo().performClick()
        onNodeWithTag("member-remove-00").performScrollTo().performClick()
        onNodeWithTag("member-cancel").assertIsFocused().key(Key.Enter)
        onNodeWithTag("member-remove-00").assertIsFocused()
        runOnIdle { assertTrue(removals.isEmpty() && edits.isEmpty()) }
    }

    private fun ComposeUiTest.russianCatalog() {
        onNodeWithContentDescription("Меню главной ленты").performClick()
        onNodeWithText("Списки").performScrollTo().performClick()
        onNodeWithTag("lists-manage").requestFocus().key(Key.Enter)
    }

    private fun RootComponent.lists() = (childStack.value.active.instance as RootComponent.Child.Lists).component.model.value
}
