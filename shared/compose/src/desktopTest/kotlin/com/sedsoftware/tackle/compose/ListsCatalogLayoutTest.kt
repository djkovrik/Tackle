@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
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
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.lists.ListsContent
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.integration.ListsComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ListsCatalogLayoutTest {
    @Test
    fun narrowEnglish() = bothThemes(false)

    @Test
    fun narrowRussian() = bothThemes(true)

    private fun bothThemes(ru: Boolean) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            for (dark in listOf(false, true)) exercise(ru, dark)
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun exercise(ru: Boolean, dark: Boolean) = runSkikoComposeUiTest(size = Size(320f, 760f), density = Density(1f, 1.6f)) {
        val title = if (ru) "ОбщественныйТранспортСевероЗапада" else "CommunityCyclingNorthWest"
        val initial = Model(
            loading = false, capabilities = ListCapabilities.from(Instance(version = "4.2.0")),
            lists = listOf(MastodonList("7", title, null, true)),
        )
        val component = object : ListsComponent by ListsComponentPreview(initial) {
            override val model = MutableValue(initial)
            override fun onToggleManage() {
                model.value = model.value.copy(managing = !model.value.managing)
            }
            override fun onBack() {
                model.value = model.value.copy(managing = false)
            }
        }
        setContent { TackleScreenPreview(darkTheme = dark) { ListsContent(component) } }
        val row = onNodeWithTag("lists-open-7")
        val manage = onNodeWithText(if (ru) "Управлять" else "Manage")
        val members = onNodeWithText(if (ru) "Участники" else "Members")
        val edit = onNodeWithText(if (ru) "Изменить" else "Edit")
        onNodeWithContentDescription(if (ru) "Новый список" else "New list").target()
        onNodeWithText(if (ru) "Посты скрыты из главной ленты" else "Posts hidden from Home").assertIsDisplayed()
        members.assertDoesNotExist()
        edit.assertDoesNotExist()
        val top = row.target().getUnclippedBoundsInRoot().top
        manage.target().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText(if (ru) "Готово" else "Done").assertIsSelected().assertIsFocused()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)
        members.target()
        edit.target().performKeyInput { pressKey(Key.Escape) }
        manage.assertIsFocused()
        members.assertDoesNotExist()
        edit.assertDoesNotExist()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)
    }

    private fun SemanticsNodeInteraction.target(): SemanticsNodeInteraction {
        val bounds = assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp).requestFocus().assertIsFocused().getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp, "Out of bounds: $bounds")
        return this
    }
}
