package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.root.gateway.PreferencesAdapter
import dev.mokkery.mock
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PreferencesAdapterTest {
    @Test
    fun oldAdapterCannotWritePreferencesForAnotherSession() {
        val settings = SessionSettings().apply { preferences = UserPreferences(language = "fr") }
        val adapter = PreferencesAdapter(settings, mock(), mock())
        settings.ownId = "another"
        assertFailsWith<CancellationException> { adapter.preferences = UserPreferences(language = "de") }
        assertFailsWith<CancellationException> { adapter.useServerPreferences = false }
        assertThat(settings.preferences.language).isEqualTo("fr")
        assertThat(settings.useServerPreferences).isEqualTo(true)
    }
}
