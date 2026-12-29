package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement

class PublicFeedAccessMapperTest : JsonBasedTest() {

    @Test
    fun disabledFeedsRespectComputedViewFeedsAndAdministratorPermissions() = runTest {
        assertThat(disabled("""{"role":{"permissions":"0"}}""")).isEqualTo(PublicFeedAccess(false, false))
        assertThat(disabled("""{"role":{"permissions":"524288"}}""")).isEqualTo(PublicFeedAccess(false, false))
        assertThat(disabled("""{"role":{"permissions":"1048576"}}""")).isEqualTo(PublicFeedAccess(true, true))
        assertThat(disabled("""{"role":{"permissions":"1048578"}}""")).isEqualTo(PublicFeedAccess(true, true))
        assertThat(disabled("""{"role":{"permissions":"1"}}""")).isEqualTo(PublicFeedAccess(true, true))
    }

    @Test
    fun malformedOrMissingPermissionsDoNotProveDenial() = runTest {
        listOf("{}", """{"role":null}""", """{"role":{}}""", """{"roles":[{"permissions":"0"}]}""").forEach {
            assertThat(disabled(it)).isNull()
        }
        for (value in listOf("null", "0", "false", "[]", "\"\"", "\"-2\"", "\"+2\"", "\" 0\"", "\"9223372036854775808\"")) {
            assertThat(disabled("""{"role":{"permissions":$value}}""")).isNull()
        }
    }

    @Test
    fun unknownAndPartialSettingsRemainIndependent() = runTest {
        val legacy = responseFromFile<JsonElement>("src/commonTest/resources/responses/api_v2_instance.json")
        assertThat(PublicFeedAccessMapper.map(legacy) { error("unexpected credentials request") }).isNull()
        assertThat(map("""{"local":false,"remote":"future"}""")).isNull()
        assertThat(map("""{"local":"public","remote":"authenticated"}""")).isEqualTo(PublicFeedAccess(true, true))
        assertThat(map("""{"local":"public"}""")).isEqualTo(PublicFeedAccess(true, null))
        assertThat(map("""{"local":"disabled","remote":"public"}""", "{}")).isEqualTo(PublicFeedAccess(null, true))
        assertThat(map("""{"remote":"disabled"}""", """{"role":{"permissions":"2"}}""")).isEqualTo(PublicFeedAccess(null, false))
    }

    private suspend fun disabled(account: String): PublicFeedAccess? {
        val instance = responseFromFile<JsonElement>("src/commonTest/resources/responses/api_v2_instance_live_feeds.json")
        return PublicFeedAccessMapper.map(instance) { json.parseToJsonElement(account) }
    }

    private suspend fun map(settings: String, account: String? = null): PublicFeedAccess? {
        val instance = json.parseToJsonElement("""{"configuration":{"timelines_access":{"live_feeds":$settings}}}""")
        return PublicFeedAccessMapper.map(instance) { json.parseToJsonElement(checkNotNull(account)) }
    }
}
