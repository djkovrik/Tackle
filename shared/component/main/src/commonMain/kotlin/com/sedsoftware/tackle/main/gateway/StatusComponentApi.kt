package com.sedsoftware.tackle.main.gateway

import com.sedsoftware.tackle.main.domain.StatusSessionOwner
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.params.ParamsContent
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.main.StatusComponentGateways
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class StatusComponentApi(
    private val authorizedApi: AuthorizedApi,
    private val database: TackleDatabase,
    override val statusSession: StatusSession = StatusSession(),
) : StatusComponentGateways.Api, StatusSessionOwner {
    private val languageLock = Mutex()
    private val languages = mutableMapOf<String, Map<String, List<String>>>()

    override suspend fun supportsQuotes(): Boolean =
        (database.getCachedInstanceInfo().first().config.mastodonApiVersion ?: 0) >= QUOTES_API_VERSION

    override suspend fun translationLanguages(): Map<String, List<String>> = languageLock.withLock {
        val instance = database.getCachedInstanceInfo().first()
        if (!instance.config.translationEnabled) return@withLock emptyMap()
        languages.getOrPut(instance.domain) { authorizedApi.getTranslationLanguages() }
    }

    override suspend fun getPoll(id: String): Poll = authorizedApi.getPoll(id)

    override suspend fun readForDeletion(statusId: String): Status = authorizedApi.getStatus(statusId)

    override suspend fun delete(statusId: String, deleteMedia: Boolean) =
        authorizedApi.deleteStatus(statusId, deleteMedia)

    override suspend fun translate(statusId: String, lang: String, mentions: Map<String, String>): Translation =
        authorizedApi.translateStatus(statusId, lang, mentions)

    override suspend fun vote(pollId: String, choices: List<Int>): Poll =
        authorizedApi.votePoll(pollId, choices)

    override suspend fun favourite(statusId: String): Status =
        authorizedApi.favouriteStatus(statusId)

    override suspend fun unfavourite(statusId: String): Status =
        authorizedApi.unfavouriteStatus(statusId)

    override suspend fun boost(statusId: String): Status =
        authorizedApi.boostStatus(statusId)

    override suspend fun unboost(statusId: String): Status =
        authorizedApi.unboostStatus(statusId)

    override suspend fun bookmark(statusId: String): Status =
        authorizedApi.bookmarkStatus(statusId)

    override suspend fun unbookmark(statusId: String): Status =
        authorizedApi.unbookmarkStatus(statusId)

    override suspend fun pin(statusId: String): Status =
        authorizedApi.pinStatus(statusId)

    override suspend fun unpin(statusId: String): Status =
        authorizedApi.unpinStatus(statusId)

    override suspend fun mute(statusId: String): Status =
        authorizedApi.muteStatus(statusId)

    override suspend fun unmute(statusId: String): Status =
        authorizedApi.unmuteStatus(statusId)

    override suspend fun favourites(pagination: ParamsPagination): StatusPage =
        authorizedApi.favourites(pagination)

    override suspend fun bookmarks(pagination: ParamsPagination): StatusPage =
        authorizedApi.bookmarks(pagination)

    override suspend fun getMarker(timeline: MarkerTimeline): Marker? =
        authorizedApi.getMarker(timeline)

    override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String): Marker =
        authorizedApi.saveMarker(timeline, lastReadId)

    override suspend fun homeTimeline(pagination: ParamsPagination): StatusPage =
        authorizedApi.getHomeTimeline(
            maxId = pagination.maxId,
            sinceId = pagination.sinceId,
            minId = pagination.minId,
            limit = pagination.limit,
        )

    override suspend fun publicTimeline(pagination: ParamsPagination, content: ParamsContent?): StatusPage {
        val page = authorizedApi.getPublicTimeline(
            local = content?.local,
            remote = content?.remote,
            onlyMedia = content?.onlyMedia,
            maxId = pagination.maxId,
            sinceId = pagination.sinceId,
            minId = pagination.minId,
            limit = pagination.limit,
        )

        // Never replace posts, filtered rows or a pagination gap with a capability hint.
        val firstPage = pagination.maxId == null && pagination.minId == null && pagination.sinceId == null
        if (!firstPage || page.items.isNotEmpty() || page.nextMaxId != null) return page
        if (!statusSession.isCurrent()) return page

        val access = try {
            authorizedApi.publicFeedAccess()
        } catch (failure: TackleException) {
            if (failure.action == TackleException.Action.LOGOUT) throw failure
            null
        }
        return page.copy(publicFeedAccess = access)
    }

    override suspend fun hashTagTimeline(hashTag: String, pagination: ParamsPagination, content: ParamsContent?): StatusPage =
        authorizedApi.getHashTagTimeline(
            hashTag = hashTag,
            local = content?.local,
            remote = content?.remote,
            onlyMedia = content?.onlyMedia,
            maxId = pagination.maxId,
            sinceId = pagination.sinceId,
            minId = pagination.minId,
            limit = pagination.limit,
        )

    override suspend fun accountStatuses(
        id: String,
        section: ProfileSection,
        pagination: ParamsPagination,
        tagged: String?,
    ): StatusPage =
        authorizedApi.accountStatuses(id, section, pagination, tagged)

    override suspend fun listTimeline(listId: String, pagination: ParamsPagination): StatusPage =
        authorizedApi.getListTimeline(
            listId = listId,
            maxId = pagination.maxId,
            sinceId = pagination.sinceId,
            minId = pagination.minId,
            limit = pagination.limit,
        )
}

private const val QUOTES_API_VERSION = 7
