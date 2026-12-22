package com.sedsoftware.tackle.main

import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.params.ParamsContent
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.ProfileSection

interface StatusComponentGateways {
    @Suppress("TooManyFunctions")
    interface Api {
        suspend fun supportsQuotes(): Boolean
        suspend fun translationLanguages(): Map<String, List<String>>
        suspend fun getPoll(id: String): Poll
        suspend fun readForDeletion(statusId: String): Status
        suspend fun delete(statusId: String, deleteMedia: Boolean)
        suspend fun translate(statusId: String, lang: String, mentions: Map<String, String>): Translation
        suspend fun vote(pollId: String, choices: List<Int>): Poll
        suspend fun favourite(statusId: String): Status
        suspend fun unfavourite(statusId: String): Status
        suspend fun boost(statusId: String): Status
        suspend fun unboost(statusId: String): Status
        suspend fun bookmark(statusId: String): Status
        suspend fun unbookmark(statusId: String): Status
        suspend fun pin(statusId: String): Status
        suspend fun unpin(statusId: String): Status
        suspend fun mute(statusId: String): Status
        suspend fun unmute(statusId: String): Status
        suspend fun favourites(pagination: ParamsPagination): StatusPage
        suspend fun bookmarks(pagination: ParamsPagination): StatusPage
        suspend fun getMarker(timeline: MarkerTimeline): Marker?
        suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String): Marker
        suspend fun homeTimeline(pagination: ParamsPagination): StatusPage
        suspend fun publicTimeline(pagination: ParamsPagination, content: ParamsContent?): StatusPage
        suspend fun hashTagTimeline(hashTag: String, pagination: ParamsPagination, content: ParamsContent?): StatusPage
        suspend fun listTimeline(listId: String, pagination: ParamsPagination): StatusPage
        suspend fun accountStatuses(
            id: String,
            section: ProfileSection,
            pagination: ParamsPagination,
            tagged: String? = null,
        ): StatusPage
    }

    interface Settings {
        val ownUserId: String
    }

    interface InstanceSettings : Settings {
        val domain: String
    }

    interface Tools {
        fun getCurrentLocale(): AppLocale
        fun openUrl(url: String)
        fun shareUrl(title: String, url: String)
    }
}
