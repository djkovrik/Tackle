package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.WrappedCollectionResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CollectionMapperTest : JsonBasedTest() {

    @Test
    fun mapsOwnerAndMemberSeparatelyAndPreservesHiddenItems() {
        val wrapped = responseFromFile<WrappedCollectionResponse>("src/commonTest/resources/responses/api_v1_collection.json")
        val result = CollectionMapper.map(wrapped, "007")
        assertThat(result.accountId).isEqualTo("003")
        assertThat(result.description).isEqualTo("")
        assertThat(result.url).isEqualTo("")
        assertThat(result.accounts.map { it.id }).isEqualTo(listOf("003", "008"))
        assertThat(result.accounts.map { it.featureApproval }).isEqualTo(listOf(FeatureApproval.DENIED, FeatureApproval.MANUAL))
        assertThat(result.items).isEqualTo(
            listOf(
                CollectionItem("014", "008", "pending"),
                CollectionItem("015", null, "revoked"),
                CollectionItem("016", null, "rejected"),
            )
        )
        assertFailsWith<SerializationException> { CollectionMapper.map(wrapped, "008") }
    }

    @Test
    fun onlyExplicitCurrentUserPermissionAllowsInclusion() {
        val account = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json")
        fun permission(policy: String): FeatureApproval {
            val response = JsonObject(account + ("feature_approval" to json.parseToJsonElement(policy)))
            return AccountMapper.map(json.decodeFromString<AccountResponse>(response.toString())).featureApproval
        }
        assertThat(permission("""{"current_user":"automatic"}""")).isEqualTo(FeatureApproval.AUTOMATIC)
        assertThat(permission("""{"current_user":"manual"}""")).isEqualTo(FeatureApproval.MANUAL)
        listOf("unknown", "denied", "missing", "future").forEach { policy ->
            assertThat(permission("""{"current_user":"$policy","automatic":["public"]}""")).isEqualTo(FeatureApproval.DENIED)
        }
        assertThat(permission("""{"automatic":["public"]}""")).isEqualTo(FeatureApproval.DENIED)
        assertThat(permission("null")).isEqualTo(FeatureApproval.DENIED)
    }
}
