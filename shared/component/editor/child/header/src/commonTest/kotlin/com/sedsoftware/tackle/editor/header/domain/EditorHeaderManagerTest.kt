package com.sedsoftware.tackle.editor.header.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.header.EditorHeaderComponentGateways
import com.sedsoftware.tackle.editor.header.stubs.EditorHeaderSettingsStub
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class EditorHeaderManagerTest {

    private val settings: EditorHeaderSettingsStub = EditorHeaderSettingsStub()

    private val tools: EditorHeaderComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
        every { getAvailableLocales() } returns listOf(AppLocale("English", "en"), AppLocale("Russian", "ru"))
    }

    private val manager: EditorHeaderManager = EditorHeaderManager(settings, tools)

    @Test
    fun failedCodeWriteCannotRelabelThePreviousUnknownCode() {
        settings.lastSelectedCode = "x-old"
        settings.lastSelectedName = "Legacy"
        settings.writeFailure = IllegalStateException("Storage unavailable")
        assertThat(manager.saveSelectedLocale(AppLocale("German", "de")).isFailure).isTrue()
        assertThat(settings.lastSelectedName).isEqualTo("Legacy")
        val reopened = EditorHeaderManager(settings, tools)
        assertThat(reopened.savedLocales()).isEqualTo(listOf(AppLocale("x-old", "x-old")))
    }

    @Test
    fun `getEditorProfileData returns profile data`() = runTest {
        // given
        settings.avatar = "avatar"
        settings.nickname = "nickname"
        settings.domain = "domain"
        // when
        val result = manager.getEditorProfileData()
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow().avatar).isEqualTo("avatar")
        assertThat(result.getOrThrow().name).isEqualTo("nickname")
        assertThat(result.getOrThrow().domain).isEqualTo("domain")
    }

    @Test
    fun `getRecommendedLocale returns locale on empty settings`() = runTest {
        // given
        settings.lastSelectedName = ""
        settings.lastSelectedCode = ""
        // when
        val result = manager.getRecommendedLocale()
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow().languageName).isNotEmpty()
        assertThat(result.getOrThrow().languageCode).isNotEmpty()
    }

    @Test
    fun `getRecommendedLocale returns locale on saved settings`() = runTest {
        // given
        settings.lastSelectedName = "ab"
        settings.lastSelectedCode = "cd"
        // when
        val result = manager.getRecommendedLocale()
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow().languageName).isEqualTo("cd")
        assertThat(result.getOrThrow().languageCode).isEqualTo("cd")
    }

    @Test
    fun explicitLanguageOverridesServerThenDeviceDefault() {
        val configured = EditorHeaderManager(settings, tools, UserPreferences(language = "ru"))
        assertThat(configured.getRecommendedLocale().getOrThrow().languageCode).isEqualTo("ru")
        val regional = EditorHeaderManager(settings, tools, UserPreferences(language = "pt-BR"))
        assertThat(regional.getRecommendedLocale().getOrThrow().languageCode).isEqualTo("pt-BR")
        configured.saveSelectedLocale(AppLocale("English", "en")).getOrThrow()
        assertThat(configured.getRecommendedLocale().getOrThrow().languageCode).isEqualTo("en")
    }

    @Test
    fun initialAudienceRespectsReplyAndQuoteLimits() {
        val followers = EditorHeaderManager(settings, tools, UserPreferences(visibility = StatusVisibility.PRIVATE))
        assertThat(followers.initialVisibility(StatusVisibility.PUBLIC, true)).isEqualTo(StatusVisibility.PRIVATE)
        assertThat(followers.initialVisibility(StatusVisibility.DIRECT, true)).isEqualTo(StatusVisibility.DIRECT)
        val direct = EditorHeaderManager(settings, tools, UserPreferences(visibility = StatusVisibility.DIRECT))
        assertThat(direct.initialVisibility(null, false)).isEqualTo(StatusVisibility.PRIVATE)
    }

    @Test
    fun `getAvailableLocales returns non empty list`() = runTest {
        // given
        // when
        val result = manager.getAvailableLocales()
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(result.getOrThrow()).isNotEmpty()
    }

    @Test
    fun `saveSelectedLocale saves locale`() = runTest {
        // given
        settings.lastSelectedName = ""
        settings.lastSelectedCode = ""
        val targetLocale = AppLocale(languageName = "ab", languageCode = "cd")
        // when
        val result = manager.saveSelectedLocale(targetLocale)
        // then
        assertThat(result.isSuccess).isTrue()
        assertThat(settings.lastSelectedLanguageName).isEqualTo("")
        assertThat(settings.lastSelectedLanguageCode).isEqualTo(targetLocale.languageCode)
    }
}
