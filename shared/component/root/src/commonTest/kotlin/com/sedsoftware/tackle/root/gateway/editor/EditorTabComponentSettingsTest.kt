package com.sedsoftware.tackle.root.gateway.editor

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import kotlin.test.Test

class EditorTabComponentSettingsTest {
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
            override var lastSelectedLanguageName = "English"
            override var lastSelectedLanguageCode = "en"
        }
        val editor = EditorTabComponentSettings(settings)
        assertThat(editor.isCurrentSession()).isEqualTo(true)
        editor.lastSelectedLanguageName = "French"
        editor.lastSelectedLanguageCode = "fr"

        fun assertWriteIgnored() {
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
