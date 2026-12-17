package com.sedsoftware.tackle.main.gateway

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.Instance
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class StatusComponentApiTest {
    @Test
    fun quoteActionsRequireApiSeven() = runTest {
        val database = mock<TackleDatabase>()
        val gateway = StatusComponentApi(mock<AuthorizedApi>(), database)
        listOf(null, 6, 7, 10).forEach { level ->
            val instance = Instance("server", config = Instance.Config(mastodonApiVersion = level))
            everySuspend { database.getCachedInstanceInfo() } returns flowOf(instance)
            assertThat(gateway.supportsQuotes()).isEqualTo(level != null && level >= 7)
        }
    }

    @Test
    fun translationRequiresServerOptInAndCachesPairsOnlyForThatDomain() = runTest {
        val api = mock<AuthorizedApi>()
        val database = mock<TackleDatabase>()
        val gateway = StatusComponentApi(api, database)
        val instance = Instance("one.example")
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(instance)
        assertThat(gateway.translationLanguages()).isEmpty()
        verifySuspend(exactly(0)) { api.getTranslationLanguages() }
        val enabled = instance.copy(config = Instance.Config(translationEnabled = true))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(enabled)
        val pairs = mapOf("ru" to listOf("en"))
        everySuspend { api.getTranslationLanguages() } returns pairs
        repeat(2) { assertThat(gateway.translationLanguages()).isEqualTo(pairs) }
        verifySuspend(exactly(1)) { api.getTranslationLanguages() }
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(enabled.copy(domain = "two.example"))
        everySuspend { api.getTranslationLanguages() } returns emptyMap()
        assertThat(gateway.translationLanguages()).isEmpty()
    }
}
