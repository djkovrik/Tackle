package com.sedsoftware.tackle.root.gateway.editor

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.mock
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.assertFailsWith
import kotlin.test.Test

class EditorTabComponentSettingsTest {
    @Test
    fun staleSessionCannotReadOrReplaceTheEmojiSnapshot() = runTest {
        val emoji = CustomEmoji("cat", "", "", true, "Animals")
        val database = mock<TackleDatabase> {
            everySuspend { observeEmojis() } returns flowOf(mapOf(emoji.category to listOf(emoji)))
            everySuspend { findEmoji("ca") } returns flowOf(listOf(emoji))
        }
        var active = true
        val gateway = EditorTabComponentDatabase(database) { active }
        val categories = gateway.observeCachedEmojis()
        val hints = gateway.findEmojis("ca")
        active = false
        gateway.cacheServerEmojis(emptyList())
        assertThat(categories.firstOrNull()).isEqualTo(null)
        assertThat(hints.firstOrNull()).isEqualTo(null)
        assertFailsWith<IllegalStateException> { gateway.findEmojis("ca") }
    }

    @Test
    fun suggestionLookupBindsTheEditorSessionAndDropsAnObsoleteResponse() = runTest {
        val settings = object : TackleSettings by mock<TackleSettings>() {
            override var domainNormalized = "https://example.org"
            override var ownId = "1"
            override var token = "first"
        }
        val session = EditorTabComponentSettings(settings)
        val api = object : AuthorizedApi by mock<AuthorizedApi>() {
            override suspend fun search(bundle: SearchRequestBundle): Search {
                val request = requireNotNull(kotlin.coroutines.coroutineContext[PostRequest])
                assertThat(request.host).isEqualTo(settings.domainNormalized)
                assertThat(request.token).isEqualTo(settings.token)
                settings.ownId = "2"
                assertThat(request.current()).isEqualTo(false)
                return Search(emptyList(), emptyList(), emptyList())
            }
        }
        val gateway = EditorTabComponentApi(mock<UnauthorizedApi>(), api, session)
        assertFailsWith<IllegalStateException> { gateway.search(SearchRequestBundle("al")) }
        assertFailsWith<IllegalStateException> { gateway.getServerEmojis() }
    }

    @Test
    fun invalidationStopsAnAlreadyCapturedPublicationAtTheTransportBoundary() {
        val settings = mock<TackleSettings> {
            every { domainNormalized } returns "https://example.org"
            every { ownId } returns "1"
            every { token } returns "first"
        }
        val session = EditorTabComponentSettings(settings)
        val request = session.request("key")
        assertThat(request.current()).isEqualTo(true)
        session.invalidateQuote()
        assertThat(request.current()).isEqualTo(false)
        assertThat(session.isCurrentSession()).isEqualTo(true)
    }

    @Test
    fun optingOutOfServerDefaultsKeepsManualLanguageSelection() {
        val defaults = UserPreferences(language = "en", sensitive = true)
        val settings = mock<TackleSettings> {
            every { domainNormalized } returns "https://example.org"
            every { ownId } returns "1"
            every { token } returns "first"
            every { useServerPreferences } returns true
            every { preferences } returns defaults
            every { lastSelectedLanguageCode } returns "fr"
        }
        val gateway = EditorTabComponentSettings(settings)
        assertThat(gateway.preferences).isEqualTo(defaults.copy(visibility = StatusVisibility.PRIVATE))
        every { settings.useServerPreferences } returns false
        assertThat(gateway.preferences).isEqualTo(UserPreferences())
        assertThat(gateway.lastSelectedLanguageCode).isEqualTo("fr")
    }

    @Test
    fun staleEditorCannotSaveLanguageAfterAccountServerOrSessionChanges() {
        val settings = object : TackleSettings by mock<TackleSettings>() {
            override var domainNormalized = "https://example.org"
            override var ownId = "1"
            override var token = "first"
            override val recentLanguageCodes get() = listOf(lastSelectedLanguageCode)
            override var lastSelectedLanguageName = "English"
            override var lastSelectedLanguageCode = "en"
        }
        val editor = EditorTabComponentSettings(settings)
        assertThat(editor.isCurrentSession()).isEqualTo(true)
        editor.lastSelectedLanguageName = "French"
        editor.lastSelectedLanguageCode = "fr"

        assertThat(editor.recentLanguageCodes).isEqualTo(listOf("fr"))

        fun assertWriteIgnored() {
            assertThat(editor.recentLanguageCodes).isEqualTo(emptyList())
            assertThat(editor.isCurrentSession()).isEqualTo(false)
            editor.lastSelectedLanguageName = "Russian"
            editor.lastSelectedLanguageCode = "ru"
            assertThat(settings.lastSelectedLanguageName).isEqualTo("French")
            assertThat(settings.lastSelectedLanguageCode).isEqualTo("fr")
        }

        settings.ownId = "2"
        assertWriteIgnored()
        settings.ownId = "1"
        settings.domainNormalized = "https://another.example"
        assertWriteIgnored()
        settings.domainNormalized = "https://example.org"
        settings.token = "second"
        assertWriteIgnored()
    }
}
