package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.EditableProfileMapper
import com.sedsoftware.tackle.network.mapper.UserPreferencesMapper
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.EditableProfileResponse
import com.sedsoftware.tackle.network.response.EndorsementResponse
import com.sedsoftware.tackle.network.response.FeaturedTagResponse
import com.sedsoftware.tackle.network.response.ProfileLockResponse
import com.sedsoftware.tackle.network.response.StatusTagResponse
import com.sedsoftware.tackle.network.response.UserPreferencesResponse
import io.ktor.client.call.body
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.appendPathSegments
import io.ktor.http.parametersOf
import kotlinx.serialization.SerializationException

internal abstract class TackleProfileApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleSafetyApi(domainProvider = domainProvider, tokenProvider = tokenProvider), AuthorizedApi {

    override suspend fun verifyCredentials(): Account =
        doRequest<AccountResponse, Account>(
            requestUrl = "$instanceUrl/api/v1/accounts/verify_credentials",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = AccountMapper::map,
        )

    override suspend fun getPreferences(): UserPreferences =
        doRequest<UserPreferencesResponse, UserPreferences>(
            requestUrl = "${requestHost()}/api/v1/preferences",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = UserPreferencesMapper::map,
        )

    override suspend fun getProfileLocked(mastodonApiVersion: Int?): Boolean =
        doRequest<ProfileLockResponse, Boolean>(
            requestUrl = profileUrl(mastodonApiVersion, "verify_credentials"),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ProfileLockResponse::locked,
        )

    override suspend fun updateProfileLocked(mastodonApiVersion: Int?, locked: Boolean): Boolean =
        doRequest<ProfileLockResponse, Boolean>(
            requestUrl = profileUrl(mastodonApiVersion, "update_credentials"),
            requestMethod = HttpMethod.Patch,
            authenticated = true,
            responseMapper = ProfileLockResponse::locked,
        ) {
            setBody(FormDataContent(parametersOf("locked", locked.toString())))
        }

    override suspend fun getEditableProfile(mastodonApiVersion: Int?): EditableProfile =
        doRequest<EditableProfileResponse, EditableProfile>(
            requestUrl = profileUrl(mastodonApiVersion, "verify_credentials"),
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { EditableProfileMapper.map(it, supportsProfile(mastodonApiVersion)) },
        )

    override suspend fun updateProfile(mastodonApiVersion: Int?, update: ProfileUpdate) =
        executeRequest(
            requestUrl = profileUrl(mastodonApiVersion, "update_credentials"),
            requestMethod = HttpMethod.Patch,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            val body = Parameters.build {
                update.displayName?.let { append("display_name", it) }
                update.note?.let { append("note", it) }
                update.discoverable?.let { append("discoverable", it.toString()) }
                // Mastodon drops blank pairs. Send one to clear all fields instead of omitting the key.
                update.fields?.ifEmpty { listOf(ProfileField()) }?.forEachIndexed { index, field ->
                    append("fields_attributes[$index][name]", field.name)
                    append("fields_attributes[$index][value]", field.value)
                }
            }
            setBody(FormDataContent(body))
        }

    override suspend fun uploadProfileImage(mastodonApiVersion: Int?, image: ProfileImage, file: PlatformFileWrapper) =
        executeRequest(
            requestUrl = profileUrl(mastodonApiVersion, "update_credentials"),
            requestMethod = HttpMethod.Patch,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            val bytes = file.readBytes()
            val parts = formData {
                append(image.name.lowercase(), bytes, Headers.build {
                    append(HttpHeaders.ContentType, file.mimeType)
                    val filename = file.name.replace(Regex("""[\r\n"\\]"""), "_")
                    append(HttpHeaders.ContentDisposition, "filename=\"$filename\"")
                })
            }
            setBody(MultiPartFormDataContent(parts))
        }

    override suspend fun deleteProfileImage(image: ProfileImage) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/profile/${image.name.lowercase()}",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        )

    // Reconciliation needs a complete page and an unambiguous way to continue.
    override suspend fun getEndorsements(maxId: String?): AccountPage =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/endorsements",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK) throw SerializationException("Incomplete endorsement page")
                val accounts = json.decodeFromString<List<AccountResponse>>(response.body())
                if (accounts.any { it.id.isBlank() || it.acct.isBlank() }) throw SerializationException("Invalid endorsement")
                AccountPage(items = accounts.map(AccountMapper::map), nextMaxId = response.headers.verifiedNextMaxId())
            },
        ) {
            maxId?.let { cursor -> url { parameters.append("max_id", cursor) } }
        }

    override suspend fun setEndorsed(id: String, endorsed: Boolean) {
        try {
            postEndorsement(id, endorsed, if (endorsed) "endorse" else "unendorse")
        } catch (error: TackleException.RemoteServerException) {
            if (error.code != HttpStatusCode.NotFound.value && error.code != HttpStatusCode.MethodNotAllowed.value) throw error
            postEndorsement(id, endorsed, if (endorsed) "pin" else "unpin")
        }
    }

    private suspend fun postEndorsement(id: String, endorsed: Boolean, action: String) =
        executeRequest<Unit>(
            requestUrl = "${requestHost()}/api/v1/accounts",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { response ->
                val receipt = json.decodeFromString<EndorsementResponse>(response.body())
                if (response.status != HttpStatusCode.OK || receipt.id != id || receipt.endorsed != endorsed) {
                    throw SerializationException("Unexpected endorsement state")
                }
            },
        ) {
            url { appendPathSegments(id, action, encodeSlash = true) }
        }

    override suspend fun getAccountFeaturedTags(id: String): List<FeaturedTag> =
        doRequest<List<FeaturedTagResponse>, List<FeaturedTag>>(
            requestUrl = "${requestHost()}/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { tags -> tags.map { FeaturedTag(it.id, it.name) } },
        ) {
            url { appendPathSegments(id, "featured_tags") }
        }

    override suspend fun getFeaturedTags(): List<FeaturedTag> =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/featured_tags",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK || response.headers.verifiedNextMaxId() != null) {
                    throw SerializationException("Incomplete featured tags")
                }
                val tags = json.decodeFromString<List<FeaturedTagResponse>>(response.body())
                tags.map { it.managementTag() }
            },
        )

    private fun FeaturedTagResponse.managementTag(): FeaturedTag {
        val malformed = name.any { it.isWhitespace() || it == '#' }
        if (id.isBlank() || name.isBlank() || malformed) {
            throw SerializationException("Invalid featured tag")
        }
        return FeaturedTag(id, name)
    }

    override suspend fun getFeaturedTagSuggestions(): List<String> =
        doRequest<List<StatusTagResponse>, List<String>>(
            requestUrl = "${requestHost()}/api/v1/featured_tags/suggestions",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { tags -> tags.map { it.name } },
        )

    override suspend fun addFeaturedTag(name: String): FeaturedTag =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/featured_tags",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { response ->
                val tag = json.decodeFromString<FeaturedTagResponse>(response.body())
                val completed = response.status == HttpStatusCode.OK || response.status == HttpStatusCode.Created
                if (!completed || !tag.name.equals(name, ignoreCase = true)) throw SerializationException("Unexpected featured tag")
                tag.managementTag()
            },
        ) {
            setBody(FormDataContent(parametersOf("name", name)))
        }

    override suspend fun removeFeaturedTag(id: String) =
        executeRequest<Unit>(
            requestUrl = "${requestHost()}/api/v1/featured_tags",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { response ->
                if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.NoContent) {
                    throw SerializationException("Unconfirmed featured tag removal")
                }
            },
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }

    private fun supportsProfile(version: Int?): Boolean = version != null && version >= PROFILE_API_VERSION

    private suspend fun profileUrl(version: Int?, legacyMethod: String): String =
        if (supportsProfile(version)) {
            "${requestHost()}/api/v1/profile"
        } else {
            "${requestHost()}/api/v1/accounts/$legacyMethod"
        }

    private companion object {
        const val PROFILE_API_VERSION = 8
    }
}
