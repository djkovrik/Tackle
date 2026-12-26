@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.preview.readers
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.discover.CollectionsContent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentDefault
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentPreview
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers

class CollectionsLayoutTest {
    private val member = readers.last().copy(id = "member-id", acct = "private@community.example.org")
    private val group = AccountCollection(
        id = "group", accountId = "viewer", name = "Photography and street art across Europe",
        description = "Private route", sensitive = true,
        items = listOf(CollectionItem("entry", member.id, "accepted")), accounts = listOf(member),
    )

    @Test
    fun narrowEnglish() = bothThemes(false)

    @Test
    fun narrowRussian() = bothThemes(true)

    private fun bothThemes(ru: Boolean) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            for (dark in listOf(false, true)) exercise(ru, dark)
            foreignProfile(ru)
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun foreignProfile(ru: Boolean) = runSkikoComposeUiTest(size = Size(320f, 760f), density = Density(1f, 1.6f)) {
        val profile = CollectionsComponentPreview(Model(true, "guest", false, collections = listOf(group)))
        setContent { TackleScreenPreview { CollectionsContent(profile, onAccount = {}) } }
        onNodeWithTag("collections.row.group").target()
        onNodeWithText(if (ru) "Мои" else "Mine").assertDoesNotExist()
        onNodeWithText(if (ru) "Со мной" else "Featuring me").assertDoesNotExist()
        val create = if (ru) "Создать коллекцию" else "Create collection"
        onNodeWithContentDescription(create).assertDoesNotExist()
        onNodeWithText(create).assertDoesNotExist()
        checkHidden(ru)
    }

    private fun exercise(ru: Boolean, dark: Boolean) = runSkikoComposeUiTest(size = Size(320f, 760f), density = Density(1f, 1.6f)) {
        val lifecycle = LifecycleRegistry()
        val component = runOnUiThread {
            lifecycle.resume()
            CollectionsComponentDefault(
                DefaultComponentContext(lifecycle), Catalog(group), group.accountId,
                mastodonApiVersion = { 10 }, lookupAccount = { error("Unexpected lookup") },
                dispatcher = Dispatchers.Unconfined, onError = { throw it }, onDismiss = {},
            )
        }
        try {
            setContent {
                TackleScreenPreview(darkTheme = dark) { CollectionsContent(component, onAccount = {}) }
            }
            val mine = onNodeWithText(if (ru) "Мои" else "Mine")
            val featured = onNodeWithText(if (ru) "Со мной" else "Featuring me")
            val create = onNodeWithContentDescription(if (ru) "Создать коллекцию" else "Create collection")
            create.target()
            mine.assertIsSelected().requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
            featured.assertIsSelected().assertIsFocused()
            create.assertDoesNotExist()
            featured.performKeyInput { pressKey(Key.DirectionLeft) }
            mine.assertIsSelected().assertIsFocused()
            checkHidden(ru)
            onNodeWithTag("collections.row.group").target().performKeyInput { pressKey(Key.Enter) }
            checkHidden(ru)
            onNodeWithText(if (ru) "Управлять" else "Manage").target().performKeyInput { pressKey(Key.Enter) }
            onNodeWithText(if (ru) "Готово" else "Done").assertIsFocused()
            checkHidden(ru)
            onNodeWithText(if (ru) "Показать описание и состав" else "Show description and members")
                .performScrollTo().target().performKeyInput { pressKey(Key.Enter) }
            onNodeWithText(group.description).performScrollTo().assertIsDisplayed()
            onNodeWithTag("collections.detail").performScrollToIndex(1)
            onNodeWithText("@${member.acct}").performScrollTo().assertIsDisplayed()
            onNodeWithTag("collections.remove.entry").performScrollTo().target()
            onNodeWithText(if (ru) "Готово" else "Done").target().performKeyInput { pressKey(Key.Enter) }
            onNodeWithTag("collections.remove.entry").assertDoesNotExist()
            onNodeWithText("@${member.acct}").performScrollTo().assertIsDisplayed()
        } finally {
            runOnUiThread { lifecycle.destroy() }
        }
    }

    private fun SemanticsNodeInteraction.target(): SemanticsNodeInteraction {
        val bounds = assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp).requestFocus().assertIsFocused().getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp, "Out of bounds: $bounds")
        return this
    }

    private fun ComposeUiTest.checkHidden(ru: Boolean) {
        val add = if (ru) "Добавить аккаунт" else "Add account"
        val hidden = listOf(group.description, member.acct, member.id, member.displayName, add)
        val leak = SemanticsMatcher("Sensitive description, members or add action") { node ->
            node.config.any { entry -> hidden.any { entry.value.toString().contains(it) } }
        }
        for (unmerged in listOf(false, true)) onNode(leak, useUnmergedTree = unmerged).assertDoesNotExist()
        onNodeWithTag("collections.remove.entry").assertDoesNotExist()
    }

    private class Catalog(private val collection: AccountCollection) : CollectionsApi {
        override suspend fun getCollections(accountId: String, offset: Int) = CollectionsPage(listOf(collection), null)
        override suspend fun getInCollections(accountId: String, offset: Int) = CollectionsPage(emptyList(), null)
        override suspend fun getCollection(id: String) = collection.also { check(it.id == id) }
        override suspend fun createCollection(draft: CollectionDraft): Nothing = error("Unexpected create")
        override suspend fun updateCollection(id: String, draft: CollectionDraft): Nothing = error("Unexpected update")
        override suspend fun deleteCollection(id: String): Nothing = error("Unexpected delete")
        override suspend fun addCollectionItem(collectionId: String, accountId: String): Nothing = error("Unexpected add")
        override suspend fun removeCollectionItem(collectionId: String, itemId: String): Nothing = error("Unexpected removal")
        override suspend fun revokeCollectionItem(collectionId: String, itemId: String): Nothing = error("Unexpected revoke")
    }
}
