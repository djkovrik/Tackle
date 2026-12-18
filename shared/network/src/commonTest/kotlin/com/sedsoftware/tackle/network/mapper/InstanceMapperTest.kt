package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotZero
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.network.response.InstanceResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class InstanceMapperTest : JsonBasedTest() {

    @Test
    fun `InstanceMapper should map response to entity`() = runTest {
        // given
        val response: InstanceResponse = responseFromFile("src/commonTest/resources/responses/api_v2_instance.json")
        // when
        val mapped: Instance = InstanceMapper.map(response)
        // then
        assertThat(mapped.domain).isNotEmpty()
        assertThat(mapped.title).isNotEmpty()
        assertThat(mapped.version).isNotEmpty()
        assertThat(mapped.sourceUrl).isNotEmpty()
        assertThat(mapped.description).isNotEmpty()
        assertThat(mapped.activePerMonth).isNotZero()
        assertThat(mapped.thumbnailUrl).isNotEmpty()
        assertThat(mapped.blurhash).isNotEmpty()
        assertThat(mapped.languages).isNotEmpty()
        assertThat(mapped.contactEmail).isNotEmpty()
        assertThat(mapped.contactAccountId).isNotEmpty()
        assertThat(mapped.rules).isNotEmpty()
        assertThat(mapped.registrationsOpen).isEqualTo(true)
        assertThat(mapped.config.mastodonApiVersion).isNull()
        assertThat(mapped.config.vapidPublicKey).isNotEmpty()
        assertThat(mapped.config.accounts.maxFeatureTags).isNotZero()
        assertThat(mapped.config.accounts.maxPinnedStatuses).isNotZero()
        assertThat(mapped.config.accounts.maxProfileFields).isNull()
        assertThat(mapped.config.mediaAttachments.imageSizeLimit).isNotZero()
        assertThat(mapped.config.mediaAttachments.imageMatrixLimit).isNotZero()
        assertThat(mapped.config.mediaAttachments.videoSizeLimit).isNotZero()
        assertThat(mapped.config.mediaAttachments.videoFrameRateLimit).isNotZero()
        assertThat(mapped.config.mediaAttachments.videoMatrixLimit).isNotZero()
        assertThat(mapped.config.mediaAttachments.supportedMimeTypes).isNotEmpty()
        assertThat(mapped.config.polls.maxOptions).isNotZero()
        assertThat(mapped.config.polls.maxCharactersPerOption).isNotZero()
        assertThat(mapped.config.polls.minExpiration).isNotZero()
        assertThat(mapped.config.polls.maxExpiration).isNotZero()
        assertThat(mapped.config.statuses.maxCharacters).isNotZero()
        assertThat(mapped.config.statuses.maxMediaAttachments).isNotZero()
        assertThat(mapped.config.statuses.charactersReservedPerUrl).isNotZero()
        assertThat(mapped.config.streamingUrl).isNotEmpty()
        assertThat(mapped.config.translationEnabled).isTrue()
    }

    @Test
    fun `only explicit disabled registrations should indicate closed sign-up`() {
        val partial: InstanceResponse = responseFromFile("src/commonTest/resources/responses/api_v2_instance_partial.json")
        val missing = InstanceMapper.map(partial)
        assertThat(missing.registrationsOpen).isNull()
        assertThat(missing.registrationOAuth).isFalse()
        assertThat(missing.approvalRequired).isFalse()
        assertThat(missing.registrationUrl).isNull()

        assertThat(mapRegistrations("""{"enabled":false}""").registrationsOpen).isEqualTo(false)
        assertThat(mapRegistrations("""{"approval_required":true}""").registrationsOpen).isNull()
        assertThat(mapRegistrations("""{"enabled":null}""").registrationsOpen).isNull()
    }

    @Test
    fun `registration options should preserve approval and advertised routes`() {
        val oauth = mapRegistrations("""{"enabled":true,"oauth":true,"approval_required":true,"url":null}""")
        assertThat(oauth.registrationOAuth).isTrue()
        assertThat(oauth.approvalRequired).isTrue()
        assertThat(oauth.registrationUrl).isNull()

        val external = mapRegistrations("""{"enabled":true,"url":"https://example.org/register"}""")
        assertThat(external.registrationOAuth).isFalse()
        assertThat(external.registrationUrl).isEqualTo("https://example.org/register")
    }

    @Test
    fun `new API level should preserve configured limits and disabled translation`() {
        val response: InstanceResponse = responseFromFile("src/commonTest/resources/responses/api_v2_instance_capabilities.json")

        val config = InstanceMapper.map(response).config

        assertThat(config.mastodonApiVersion).isEqualTo(99)
        assertThat(config.aboutUrl).isEqualTo("https://example.org/about")
        assertThat(config.privacyPolicyUrl).isEqualTo("https://policy.example.org/privacy")
        assertThat(config.termsOfServiceUrl).isEqualTo("https://example.org/terms")
        assertThat(config.accounts.maxProfileFields).isEqualTo(6)
        assertThat(config.statuses.maxCharacters).isEqualTo(1500)
        assertThat(config.translationEnabled).isFalse()
    }

    @Test
    fun `API level should survive missing configuration`() {
        val response = json.decodeFromString<InstanceResponse>(
            """{"domain":"example.org","title":"","version":"","source_url":"","description":"","api_versions":{"mastodon":7}}"""
        )

        val config = InstanceMapper.map(response).config

        assertThat(config.mastodonApiVersion).isEqualTo(7)
        assertThat(config.translationEnabled).isFalse()
    }

    @Test
    fun `missing Mastodon level and translation flag should not imply support`() {
        val response: InstanceResponse = responseFromFile("src/commonTest/resources/responses/api_v2_instance_partial.json")

        val config = InstanceMapper.map(response).config

        assertThat(config.mastodonApiVersion).isNull()
        assertThat(config.vapidPublicKey).isEqualTo("")
        assertThat(config.translationEnabled).isFalse()
    }

    private fun mapRegistrations(registrations: String): Instance {
        val response = json.decodeFromString<InstanceResponse>(
            """{"domain":"example.org","title":"","version":"","source_url":"","description":"","registrations":$registrations}"""
        )
        return InstanceMapper.map(response)
    }
}
