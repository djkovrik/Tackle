package com.sedsoftware.tackle.domain.model

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ListCapabilitiesTest {
    private val draft = ParamsList("News", ListRepliesPolicy.NONE, false)

    @Test
    fun unavailableOrOldInstanceDoesNotEnableListWrites() {
        listOf(null, Instance(version = "unknown"), Instance(version = "2.0.9")).forEach {
            val capabilities = ListCapabilities.from(it)
            assertThat(capabilities.lists).isEqualTo(false)
            assertFailsWith<IllegalArgumentException> { capabilities.forWrite(draft) }
        }
    }

    @Test
    fun newListSettingsFollowVersionBoundaries() {
        fun params(version: String) = ListCapabilities.from(Instance(version = version)).forWrite(draft)

        assertThat(params("2.1.0")).isEqualTo(ParamsList("News"))
        assertThat(params("3.2.9")).isEqualTo(ParamsList("News"))
        assertThat(params("3.3.0")).isEqualTo(draft.copy(exclusive = null))
        assertThat(params("4.1.9")).isEqualTo(draft.copy(exclusive = null))
        assertThat(params("4.2.0+glitch")).isEqualTo(draft)
        assertThat(params("4.10.0")).isEqualTo(draft)
        assertThat(params("5.0.0-nightly")).isEqualTo(draft)
    }

    @Test
    fun advertisedApiLevelEnablesCreationButMissingResponseFieldsStayUntouched() {
        val capabilities = ListCapabilities.from(Instance(config = Instance.Config(mastodonApiVersion = 1)))
        assertThat(capabilities.forWrite(draft)).isEqualTo(draft)
        val existing = MastodonList("007", "Old", null, true)
        assertThat(capabilities.forWrite(draft, existing)).isEqualTo(draft.copy(repliesPolicy = null))
        assertThat(capabilities.forWrite(draft, existing.copy(exclusive = null))).isEqualTo(ParamsList("News"))
    }
}
