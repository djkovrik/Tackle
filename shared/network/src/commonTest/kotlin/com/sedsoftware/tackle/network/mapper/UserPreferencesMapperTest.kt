package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.UserPreferencesResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlin.test.Test

class UserPreferencesMapperTest : JsonBasedTest() {
    @Test
    fun readsPostingAndReadingDefaultsIncludingQuotePolicy() {
        val response = responseFromFile<UserPreferencesResponse>("src/commonTest/resources/responses/api_v1_preferences.json")
        assertThat(UserPreferencesMapper.map(response)).isEqualTo(
            UserPreferences(
                visibility = StatusVisibility.UNLISTED,
                language = "ru",
                sensitive = true,
                expandMedia = "hide_all",
                expandSpoilers = true,
                quoteApprovalPolicy = "followers",
            )
        )
    }

    @Test
    fun unknownOptionsAndBlankLanguageUseClientDefaults() {
        val response = UserPreferencesResponse(
            visibility = "custom",
            language = " ",
            expandMedia = "custom",
            quoteApprovalPolicy = "custom",
        )
        assertThat(UserPreferencesMapper.map(response)).isEqualTo(UserPreferences())
    }
}
