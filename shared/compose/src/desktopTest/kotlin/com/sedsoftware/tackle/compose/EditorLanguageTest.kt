@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Instance
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class EditorLanguageTest : PostCommandsFixture() {
    private val writes = mutableListOf<String>()

    override val editorLocales: List<AppLocale>
        get() = if (Locale.getDefault().language == "ru") {
            listOf(AppLocale("Английский", "en"), AppLocale("Немецкий", "de"), AppLocale("Русский", "ru"))
        } else {
            listOf(AppLocale("English", "en"), AppLocale("German", "de"), AppLocale("Russian", "ru"))
        }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val settings = super.testSettings(instance, own)
        account = object : TackleSettings by settings {
            override var ownId = own.id
            override var lastSelectedLanguageName = "Old label"
            override var lastSelectedLanguageCode = "EN"
                set(value) {
                    writes.add(value)
                    field = value
                }
            override val recentLanguageCodes get() = listOf(lastSelectedLanguageCode)
        }
        return account
    }

    @Test
    fun searchAndNestedCancelRestoreFocusWithoutWritingOrLosingDraft() {
        for (ru in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = ru) {
                onNodeWithContentDescription(if (ru) "Написать пост" else "Write a post").performClick()
                val field = onNodeWithTag("editor:input")
                field.performTextInput("Draft")
                val trigger = onNodeWithTag("editor:language")
                trigger.requestFocus().key(Key.Enter)
                onNodeWithTag("editor:language:en").assertIsSelected().assertHeightIsAtLeast(48.dp)
                onNodeWithText(if (ru) "Английский" else "English").assertIsDisplayed()
                val all = onNodeWithTag("editor:languages")
                all.performClick()
                val search = onNodeWithTag("editor:languageSearch")
                search.assertIsFocused().performTextInput("  DE ")
                val choice = onNodeWithTag("editor:language:de")
                choice.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                val staleBeforeSearch = choice.action()
                search.performTextReplacement("qqq")
                choice.assertDoesNotExist()
                runOnIdle {
                    staleBeforeSearch()
                    assertEquals(emptyList(), writes)
                }
                search.assertIsFocused().assertTextEquals("qqq")
                onNodeWithText(if (ru) "Ничего не найдено" else "No matches", substring = true).assertIsDisplayed()
                search.performTextReplacement(if (ru) "нЕм" else "gEr")
                val stale = choice.assertIsDisplayed().action()
                search.key(Key.Escape)
                all.assertIsFocused().key(Key.Back)
                trigger.assertIsFocused().performClick()
                all.performClick()
                search.assertIsFocused().assertTextEquals("")
                runOnIdle { stale() }
                onNodeWithTag("editor:language:en").assertIsSelected()
                onNodeWithContentDescription(if (ru) "Отмена" else "Cancel").performClick()
                trigger.assertIsFocused()
                field.assertTextEquals("Draft")
                runOnIdle { assertEquals(emptyList(), writes) }
            }
        }
    }

    @Test
    fun chooseReopenAndRejectLateClickAfterAuthorChanges() = mounted {
        onNodeWithContentDescription("Write a post").performClick()
        val trigger = onNodeWithTag("editor:language")
        trigger.performClick()
        onNodeWithTag("editor:languages").performClick()
        onNodeWithTag("editor:languageSearch").performTextInput("ru")
        onNodeWithTag("editor:language:ru").requestFocus().key(Key.Enter)
        trigger.assertIsFocused().performClick()
        onNodeWithTag("editor:language:ru").assertIsSelected()
        val stale = onNodeWithTag("editor:language:en").action()
        runOnIdle {
            account.ownId = "different"
            stale()
            assertEquals(listOf("ru"), writes)
        }
        onNodeWithTag("editor:language:ru").assertIsSelected()
    }
}
