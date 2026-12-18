package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotNull
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test

class AccountMapperTest : JsonBasedTest() {

    @Test
    fun featuredSectionIsVisibleUnlessExplicitlyDisabled() {
        val account = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json")
        val legacy = account - "show_featured"
        fun visible(response: JsonObject): Boolean =
            AccountMapper.map(json.decodeFromString<AccountResponse>(response.toString())).showFeatured

        assertThat(visible(JsonObject(legacy))).isTrue()
        assertThat(visible(JsonObject(legacy + ("show_featured" to JsonPrimitive(true))))).isTrue()
        assertThat(visible(JsonObject(legacy + ("show_featured" to JsonPrimitive(false))))).isFalse()
    }

    @Test
    fun `AccountMapper should map response to entity`() = runTest {
        // given
        val response: AccountResponse = responseFromFile("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json")
        // when
        val mapped: Account = AccountMapper.map(response)
        // then
        assertThat(mapped.id).isNotEmpty()
        assertThat(mapped.username).isNotEmpty()
        assertThat(mapped.acct).isNotEmpty()
        assertThat(mapped.displayName).isNotNull()
        assertThat(mapped.note).isNotNull()
        assertThat(mapped.url).isNotEmpty()
        assertThat(mapped.uri).isNotEmpty()
        assertThat(mapped.avatar).isNotEmpty()
        assertThat(mapped.avatarStatic).isNotEmpty()
        assertThat(mapped.header).isNotEmpty()
        assertThat(mapped.headerStatic).isNotEmpty()
        assertThat(mapped.locked).isFalse()
        assertThat(mapped.noIndex).isFalse()
    }
}
