package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.network.mapper.AccountMapper
import com.sedsoftware.tackle.network.mapper.MediaAttachmentMapper
import com.sedsoftware.tackle.network.mapper.PollMapper
import com.sedsoftware.tackle.network.mapper.ScheduledStatusMapper
import com.sedsoftware.tackle.network.mapper.SearchMapper
import com.sedsoftware.tackle.network.mapper.StatusListMapper
import com.sedsoftware.tackle.network.mapper.StatusEditMapper
import com.sedsoftware.tackle.network.mapper.StatusMapper
import com.sedsoftware.tackle.network.mapper.TranslationMapper
import com.sedsoftware.tackle.network.request.PollVoteRequest
import com.sedsoftware.tackle.network.request.UpdateQuotePolicyRequest
import com.sedsoftware.tackle.network.request.UpdateScheduledStatusRequest
import com.sedsoftware.tackle.network.request.toRequest
import com.sedsoftware.tackle.network.response.AccountResponse
import com.sedsoftware.tackle.network.response.MediaAttachmentResponse
import com.sedsoftware.tackle.network.response.PollResponse
import com.sedsoftware.tackle.network.response.ScheduledStatusResponse
import com.sedsoftware.tackle.network.response.SearchResponse
import com.sedsoftware.tackle.network.response.StatusContextResponse
import com.sedsoftware.tackle.network.response.StatusEditResponse
import com.sedsoftware.tackle.network.response.StatusResponse
import com.sedsoftware.tackle.network.response.StatusSourceResponse
import com.sedsoftware.tackle.network.response.TranslationResponse
import com.sedsoftware.tackle.utils.DateTimeUtils
import io.ktor.client.call.body
import io.ktor.client.plugins.onUpload
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.headers
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerializationException

internal class TackleAuthorizedApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleListsApi(domainProvider, tokenProvider) {

    override suspend fun sendFile(
        file: PlatformFileWrapper,
        onUpload: (Float) -> Unit,
        thumbnail: PlatformFileWrapper?,
        description: String?,
        focus: String?,
        onAccepted: (String) -> Unit,
    ): MediaAttachment =
        executeRequest(
            requestUrl = "$instanceUrl/api/v2/media",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { response ->
                val media = json.decodeFromString<MediaAttachmentResponse>(response.body())
                if (response.status != HttpStatusCode.OK && response.status != HttpStatusCode.Accepted) {
                    throw SerializationException("Unexpected upload status: ${response.status}")
                }
                if (media.id.isBlank()) throw SerializationException("Missing upload ID")
                onAccepted(media.id)
                onUpload(1f)
                if (response.status == HttpStatusCode.Accepted) awaitProcessing(media.id) else media.readyAttachment()
            },
        ) {
            val fileData = file.readBytes.invoke()
            val thumbnailData = thumbnail?.readBytes?.invoke()

            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("file", fileData, Headers.build {
                            append(HttpHeaders.ContentType, file.mimeType)
                            append(HttpHeaders.ContentDisposition, "filename=\"${file.name}\"")
                        })

                        if (thumbnail != null && thumbnailData != null) {
                            append("thumbnail", thumbnailData, Headers.build {
                                append(HttpHeaders.ContentType, thumbnail.mimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"${thumbnail.name}\"")
                            })
                        }

                        description?.let { append("description", it) }
                        focus?.let { append("focus", it) }
                    },
                )
            )

            var currentProgress = 0f

            onUpload { sendTotal: Long, contentLength: Long? ->
                if (contentLength == null || contentLength <= 0L) return@onUpload
                val realProgress = sendTotal.toFloat() / contentLength
                if (realProgress < 1f && realProgress >= currentProgress + PROGRESS_STEP) {
                    currentProgress = realProgress
                    onUpload.invoke(currentProgress)
                }
            }
        }

    private suspend fun awaitProcessing(id: String): MediaAttachment {
        repeat(MEDIA_POLL_ATTEMPTS) {
            delay(MEDIA_POLL_INTERVAL_MS)
            getProcessedFile(id)?.let { return it }
        }
        throw TackleException.FileNotAvailable
    }

    override suspend fun getFile(id: String): MediaAttachment =
        getProcessedFile(id) ?: throw TackleException.FileNotAvailable

    private suspend fun getProcessedFile(id: String): MediaAttachment? =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/media",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { response ->
                when (response.status) {
                    HttpStatusCode.OK -> json.decodeFromString<MediaAttachmentResponse>(response.body()).readyAttachment(id)
                    HttpStatusCode.PartialContent -> null
                    else -> throw SerializationException("Unexpected media status: ${response.status}")
                }
            },
        ) {
            url {
                appendPathSegments(id)
            }
        }

    private fun MediaAttachmentResponse.readyAttachment(expectedId: String = id): MediaAttachment {
        if (id.isBlank() || id != expectedId || url.isBlank()) {
            throw SerializationException("Invalid processed media attachment")
        }
        return MediaAttachmentMapper.map(this)
    }

    override suspend fun updateFile(id: String, thumbnail: PlatformFileWrapper?, description: String?, focus: String?): MediaAttachment =
        doRequest<MediaAttachmentResponse, MediaAttachment>(
            requestUrl = "$instanceUrl/api/v1/media",
            requestMethod = HttpMethod.Put,
            authenticated = true,
            responseMapper = MediaAttachmentMapper::map,
        ) {
            val thumbnailData = thumbnail?.readBytes?.invoke()

            url {
                appendPathSegments(id)
            }

            setBody(
                MultiPartFormDataContent(
                    formData {
                        if (thumbnail != null && thumbnailData != null) {
                            append("thumbnail", thumbnailData, Headers.build {
                                append(HttpHeaders.ContentType, thumbnail.mimeType)
                                append(HttpHeaders.ContentDisposition, "filename=\"${thumbnail.name}\"")
                            })
                        }

                        description?.let { append("description", it) }
                        focus?.let { append("focus", it) }
                    },
                )
            )
        }

    override suspend fun deleteFile(id: String) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/media",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun search(bundle: SearchRequestBundle): Search =
        doRequest<SearchResponse, Search>(
            requestUrl = "$instanceUrl/api/v2/search",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = SearchMapper::map,
        ) {
            url {
                with(parameters) {
                    append("q", bundle.query)
                    append("type", bundle.type)

                    bundle.resolve?.let { append("resolve", "$it") }
                    bundle.following?.let { append("following", "$it") }
                    bundle.accountId?.let { append("account_id", it) }
                    bundle.excludeUnreviewed?.let { append("exclude_unreviewed", "$it") }
                    bundle.minId?.let { append("min_id", it) }
                    bundle.maxId?.let { append("max_id", it) }
                    bundle.limit?.let { append("limit", "$it") }
                    bundle.offset?.let { append("offset", "$it") }
                }
            }
        }

    override suspend fun sendStatus(bundle: NewStatusBundle): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        ) {
            headers {
                append("Idempotency-Key", bundle.idempotencyKey)
            }

            contentType(ContentType.Application.Json)

            setBody(bundle.toRequest())
        }

    override suspend fun sendStatusScheduled(bundle: NewStatusBundle): ScheduledStatus =
        doRequest<ScheduledStatusResponse, ScheduledStatus>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = ScheduledStatusMapper::map,
        ) {
            val scheduledAt = DateTimeUtils.getDateTimeFromPickers(bundle.scheduledAtDate, bundle.scheduledAtHour, bundle.scheduledAtMinute)
            val convertedDate = scheduledAt.toInstant(TimeZone.currentSystemDefault()).toString()

            headers {
                append("Idempotency-Key", bundle.idempotencyKey)
            }

            contentType(ContentType.Application.Json)

            setBody(bundle.toRequest(scheduledAt = convertedDate))
        }

    override suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage =
        doRequestWithHeaders<List<ScheduledStatusResponse>, ScheduledStatusPage>(
            requestUrl = "$instanceUrl/api/v1/scheduled_statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { statuses, headers ->
                ScheduledStatusPage(items = statuses.map(ScheduledStatusMapper::map), nextMaxId = headers.nextMaxId())
            },
        ) {
            url { maxId?.let { parameters.append("max_id", it) } }
        }

    override suspend fun getScheduledStatus(id: String): ScheduledStatus =
        doRequest<ScheduledStatusResponse, ScheduledStatus>(
            requestUrl = "$instanceUrl/api/v1/scheduled_statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ScheduledStatusMapper::map,
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun updateScheduledStatus(id: String, scheduledAt: String): ScheduledStatus =
        doRequest<ScheduledStatusResponse, ScheduledStatus>(
            requestUrl = "$instanceUrl/api/v1/scheduled_statuses",
            requestMethod = HttpMethod.Put,
            authenticated = true,
            responseMapper = ScheduledStatusMapper::map,
        ) {
            url { appendPathSegments(id) }
            contentType(ContentType.Application.Json)
            setBody(UpdateScheduledStatusRequest(scheduledAt))
        }

    override suspend fun deleteScheduledStatus(id: String) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/scheduled_statuses",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun getQuotes(id: String, maxId: String?): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                appendPathSegments(id, "quotes")
                maxId?.let { parameters.append("max_id", it) }
            }
        }

    override suspend fun revokeQuote(id: String, quotingStatusId: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        ) {
            url { appendPathSegments(id, "quotes", quotingStatusId, "revoke") }
        }

    override suspend fun updateQuotePolicy(id: String, policy: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Put,
            authenticated = true,
            responseMapper = StatusMapper::map,
        ) {
            url { appendPathSegments(id, "interaction_policy") }
            contentType(ContentType.Application.Json)
            setBody(UpdateQuotePolicyRequest(policy))
        }

    override suspend fun getFavouritedBy(id: String, maxId: String?): AccountPage =
        getAccountPage(maxId, "statuses", id, "favourited_by")

    override suspend fun getRebloggedBy(id: String, maxId: String?): AccountPage =
        getAccountPage(maxId, "statuses", id, "reblogged_by")

    override suspend fun accountConnections(id: String, followers: Boolean, maxId: String?): AccountPage =
        getAccountPage(maxId, "accounts", id, if (followers) "followers" else "following")

    override suspend fun getListAccounts(id: String, maxId: String?): AccountPage =
        getAccountPage(maxId, "lists", id, "accounts")

    override suspend fun getFollowRequests(maxId: String?): AccountPage =
        getAccountPage(maxId, "follow_requests")

    override suspend fun getEndorsements(maxId: String?): AccountPage =
        getAccountPage(maxId, "endorsements")

    private suspend fun getAccountPage(maxId: String?, resource: String, vararg segments: String): AccountPage =
        doRequestWithHeaders<List<AccountResponse>, AccountPage>(
            requestUrl = "$instanceUrl/api/v1/$resource",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { accounts, headers ->
                AccountPage(items = accounts.map(AccountMapper::map), nextMaxId = headers.nextMaxId())
            },
        ) {
            url {
                if (segments.isNotEmpty()) appendPathSegments(*segments)
                maxId?.let { parameters.append("max_id", it) }
            }
        }

    override suspend fun getAccount(id: String): Account =
        doRequest<AccountResponse, Account>(
            requestUrl = "$instanceUrl/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = AccountMapper::map,
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun lookupAccount(acct: String): Account =
        doRequest<AccountResponse, Account>(
            requestUrl = "$instanceUrl/api/v1/accounts/lookup",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = AccountMapper::map,
        ) {
            url { parameters.append("acct", acct) }
        }

    override suspend fun accountStatuses(id: String, section: ProfileSection, pagination: ParamsPagination): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/accounts",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                appendPathSegments(id, "statuses")
                with(parameters) {
                    when (section) {
                        ProfileSection.POSTS -> append("exclude_replies", "true")
                        ProfileSection.REPLIES -> append("exclude_replies", "false")
                        ProfileSection.MEDIA -> append("only_media", "true")
                        ProfileSection.PINNED -> append("pinned", "true")
                        ProfileSection.FOLLOWING, ProfileSection.FOLLOWERS, ProfileSection.ENDORSEMENTS ->
                            error("Expected a status section")
                    }
                    pagination.maxId?.let { append("max_id", it) }
                    pagination.sinceId?.let { append("since_id", it) }
                    pagination.minId?.let { append("min_id", it) }
                    pagination.limit?.let { append("limit", "$it") }
                }
            }
        }

    override suspend fun getPoll(id: String): Poll =
        doRequest<PollResponse, Poll>(
            requestUrl = "$instanceUrl/api/v1/polls",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = PollMapper::map,
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun getTranslationLanguages(): Map<String, List<String>> =
        doRequest<Map<String, List<String>>, Map<String, List<String>>>(
            requestUrl = "$instanceUrl/api/v1/instance/translation_languages",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { it },
        )

    override suspend fun getStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = StatusMapper::map,
        ) {
            url { appendPathSegments(id) }
        }

    override suspend fun getStatusSource(id: String): StatusSource =
        doRequest<StatusSourceResponse, StatusSource>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { StatusSource(it.id, it.text, it.spoilerText) },
        ) {
            url { appendPathSegments(id, "source") }
        }

    override suspend fun updateStatus(id: String, edit: StatusUpdate): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Put,
            authenticated = true,
            responseMapper = StatusMapper::map,
        ) {
            url { appendPathSegments(id) }
            contentType(ContentType.Application.Json)
            setBody(edit.toRequest())
        }

    override suspend fun getStatusHistory(id: String): List<StatusEdit> =
        doRequest<List<StatusEditResponse>, List<StatusEdit>>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { edits -> edits.map(StatusEditMapper::map) },
        ) {
            url { appendPathSegments(id, "history") }
        }

    override suspend fun getStatusContext(id: String): StatusContext =
        doRequest<StatusContextResponse, StatusContext>(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { context ->
                StatusContext(
                    ancestors = context.ancestors.map(StatusMapper::map),
                    descendants = context.descendants.map(StatusMapper::map),
                )
            },
        ) {
            url { appendPathSegments(id, "context") }
        }

    override suspend fun deleteStatus(id: String, deleteMedia: Boolean) =
        executeRequest(
            requestUrl = "$instanceUrl/api/v1/statuses",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url {
                appendPathSegments(id)

                parameters.append("delete_media", "$deleteMedia")
            }
        }

    override suspend fun translateStatus(id: String, lang: String, mentions: Map<String, String>): Translation =
        doRequest<TranslationResponse, Translation>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/translate",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { TranslationMapper.map(it, mentions) },
        ) {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("lang", lang)
                    }
                )
            )
        }

    override suspend fun favouriteStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/favourite",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun unfavouriteStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/unfavourite",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun boostStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/reblog",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun unboostStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/unreblog",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun bookmarkStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/bookmark",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun unbookmarkStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/unbookmark",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun pinStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/pin",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun unpinStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/unpin",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun muteStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/mute",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun unmuteStatus(id: String): Status =
        doRequest<StatusResponse, Status>(
            requestUrl = "$instanceUrl/api/v1/statuses/$id/unmute",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = StatusMapper::map,
        )

    override suspend fun votePoll(id: String, choices: List<Int>): Poll =
        doRequest<PollResponse, Poll>(
            requestUrl = "$instanceUrl/api/v1/polls/$id/votes",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = PollMapper::map,
        ) {
            contentType(ContentType.Application.Json)
            setBody(PollVoteRequest(choices))
        }

    override suspend fun getHomeTimeline(
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/timelines/home",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                with(parameters) {
                    maxId?.let { append("max_id", it) }
                    sinceId?.let { append("since_id", it) }
                    minId?.let { append("min_id", it) }
                    limit?.let { append("limit", "$it") }
                }
            }
        }

    override suspend fun getPublicTimeline(
        local: Boolean?,
        remote: Boolean?,
        onlyMedia: Boolean?,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/timelines/public",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                with(parameters) {
                    local?.let { append("local", "$it") }
                    remote?.let { append("remote", "$it") }
                    onlyMedia?.let { append("only_media", "$it") }
                    maxId?.let { append("max_id", it) }
                    sinceId?.let { append("since_id", it) }
                    minId?.let { append("min_id", it) }
                    limit?.let { append("limit", "$it") }
                }
            }
        }

    override suspend fun getHashTagTimeline(
        hashTag: String,
        local: Boolean?,
        remote: Boolean?,
        onlyMedia: Boolean?,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/timelines/tag",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                val hashtag = hashTag.trimStart('#')
                appendPathSegments(hashtag)

                with(parameters) {
                    local?.let { append("local", "$it") }
                    remote?.let { append("remote", "$it") }
                    onlyMedia?.let { append("only_media", "$it") }
                    maxId?.let { append("max_id", it) }
                    sinceId?.let { append("since_id", it) }
                    minId?.let { append("min_id", it) }
                    limit?.let { append("limit", "$it") }
                }
            }
        }

    override suspend fun getListTimeline(
        listId: String,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/timelines/list",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                appendPathSegments(listId)

                with(parameters) {
                    maxId?.let { append("max_id", it) }
                    sinceId?.let { append("since_id", it) }
                    minId?.let { append("min_id", it) }
                    limit?.let { append("limit", "$it") }
                }
            }
        }

    private fun mapStatusPage(statuses: List<StatusResponse>, headers: Headers): StatusPage =
        StatusPage(items = StatusListMapper.map(statuses), nextMaxId = headers.nextMaxId())

    private companion object {
        const val MEDIA_POLL_ATTEMPTS = 60
        const val MEDIA_POLL_INTERVAL_MS = 1_000L
        const val PROGRESS_STEP = 0.05f
    }
}
