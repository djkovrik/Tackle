@file:Suppress("TooManyFunctions")
package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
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
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection

interface AuthorizedApi : SafetyApi, ListsApi, ConversationsApi, AlertsApi, InstanceApi {

    /**
     * Confirms that the user token works.
     *
     * Requires Authorization Bearer header with the access token
     *
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#verify_credentials">Verify account credentials</a>
     */
    suspend fun verifyCredentials(): Account

    /**
     * [User preferences](https://docs.joinmastodon.org/methods/preferences/#get) require read:accounts since Mastodon 2.8.
     */
    suspend fun getPreferences(): UserPreferences

    /**
     * Read manual follow approval via [profile](https://docs.joinmastodon.org/methods/profile/#get-current-user-profile)
     * or [verify_credentials](https://docs.joinmastodon.org/methods/accounts/#verify_credentials) before API 8.
     */
    suspend fun getProfileLocked(mastodonApiVersion: Int?): Boolean

    /**
     * Return server-confirmed manual follow approval via [profile](https://docs.joinmastodon.org/methods/profile/#update-current-user-profile)
     * or [update_credentials](https://docs.joinmastodon.org/methods/accounts/#update_credentials) before API 8.
     */
    suspend fun updateProfileLocked(mastodonApiVersion: Int?, locked: Boolean): Boolean

    /**
     * Read plain text from [profile](https://docs.joinmastodon.org/methods/profile/#get-current-user-profile)
     * or [verify_credentials](https://docs.joinmastodon.org/methods/accounts/#verify_credentials) before API 8.
     */
    suspend fun getEditableProfile(mastodonApiVersion: Int?): EditableProfile

    /**
     * Patch [profile](https://docs.joinmastodon.org/methods/profile/#update-current-user-profile)
     * or [update_credentials](https://docs.joinmastodon.org/methods/accounts/#update_credentials) before API 8.
     */
    suspend fun updateProfile(mastodonApiVersion: Int?, update: ProfileUpdate)

    /**
     * Upload to [profile](https://docs.joinmastodon.org/methods/profile/#update-current-user-profile)
     * or [update_credentials](https://docs.joinmastodon.org/methods/accounts/#update_credentials) before API 8.
     */
    suspend fun uploadProfileImage(mastodonApiVersion: Int?, image: ProfileImage, file: PlatformFileWrapper)

    /**
     * Delete the [avatar](https://docs.joinmastodon.org/methods/profile/#delete-profile-avatar)
     * or [header](https://docs.joinmastodon.org/methods/profile/#delete-profile-header) since Mastodon 4.2.
     */
    suspend fun deleteProfileImage(image: ProfileImage)

    /**
     * Accounts that favourited a visible status. Private statuses require read:statuses.
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#favourited_by">View favourites</a>
     */
    suspend fun getFavouritedBy(id: String, maxId: String? = null): AccountPage

    /**
     * Accounts that boosted a visible status. Private statuses require read:statuses.
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#reblogged_by">View boosts</a>
     */
    suspend fun getRebloggedBy(id: String, maxId: String? = null): AccountPage

    /** @see <a href="https://docs.joinmastodon.org/methods/accounts/#get">Get account by local ID</a> */
    suspend fun getAccount(id: String): Account

    /** @see <a href="https://docs.joinmastodon.org/methods/accounts/#lookup">Look up a known account without WebFinger</a> */
    suspend fun lookupAccount(acct: String): Account

    /** @see <a href="https://docs.joinmastodon.org/methods/accounts/#featured_tags">Get account's featured tags</a> */
    suspend fun getAccountFeaturedTags(id: String): List<FeaturedTag>

    /**
     * A [tagged] name without # replaces the section filter, including matching replies.
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#statuses">Get account statuses</a>
     */
    suspend fun accountStatuses(
        id: String,
        section: ProfileSection,
        pagination: ParamsPagination,
        tagged: String? = null,
    ): StatusPage

    /**
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#followers">Get followers</a>
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#following">Get followed accounts</a>
     */
    suspend fun accountConnections(id: String, followers: Boolean, maxId: String?): AccountPage

    /** [Relationships](https://docs.joinmastodon.org/methods/accounts/#relationships), read:follows. */
    suspend fun getRelationships(ids: List<String>): List<Relationship>

    /** [Familiar followers](https://docs.joinmastodon.org/methods/accounts/#familiar_followers), Mastodon 3.5+. */
    suspend fun getFamiliarFollowers(id: String): List<Account>

    /**
     * [Follow or change options](https://docs.joinmastodon.org/methods/accounts/#follow), write:follows.
     * Notifications require Mastodon 3.3+, language filtering 4.0+.
     */
    suspend fun follow(id: String, options: FollowOptions? = null): Relationship

    /** [Unfollow or withdraw a request](https://docs.joinmastodon.org/methods/accounts/#unfollow), write:follows. */
    suspend fun unfollow(id: String): Relationship

    /** [Remove follower](https://docs.joinmastodon.org/methods/accounts/#remove_from_followers), Mastodon 3.5+. */
    suspend fun removeFollower(id: String): Relationship

    /** [Set or clear a private note](https://docs.joinmastodon.org/methods/accounts/#note), Mastodon 3.2+. */
    suspend fun setAccountNote(id: String, note: String): Relationship

    /** [Pending requests](https://docs.joinmastodon.org/methods/follow_requests/#get), read:follows. */
    suspend fun getFollowRequests(maxId: String? = null): AccountPage

    /** [Follow request notifications](https://docs.joinmastodon.org/methods/notifications/#get), read:notifications. */
    suspend fun getFollowRequestNotifications(maxId: String? = null): AccountPage

    /**
     * [Accept](https://docs.joinmastodon.org/methods/follow_requests/#accept) or
     * [reject](https://docs.joinmastodon.org/methods/follow_requests/#reject) by account ID, write:follows.
     */
    suspend fun respondToFollowRequest(id: String, accept: Boolean): Relationship

    /**
     * Accounts featured by the signed-in user. Requires read:accounts (Mastodon 2.5.0+).
     * @see <a href="https://docs.joinmastodon.org/methods/endorsements/">View endorsements</a>
     */
    suspend fun getEndorsements(maxId: String? = null): AccountPage

    /**
     * Requires write:accounts. Use pin/unpin on servers before 4.4.0 (supported since 2.5.0).
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#endorse">Endorse account</a>
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#unendorse">Remove endorsement</a>
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#pin">Pin account</a>
     * @see <a href="https://docs.joinmastodon.org/methods/accounts/#unpin">Unpin account</a>
     */
    suspend fun setEndorsed(id: String, endorsed: Boolean)

    /**
     * Requires read:accounts (Mastodon 3.0.0+).
     * @see <a href="https://docs.joinmastodon.org/methods/featured_tags/#get">View featured tags</a>
     */
    suspend fun getFeaturedTags(): List<FeaturedTag>

    /**
     * Requires read:accounts (Mastodon 3.0.0+).
     * @see <a href="https://docs.joinmastodon.org/methods/featured_tags/#suggestions">Suggested tags to feature</a>
     */
    suspend fun getFeaturedTagSuggestions(): List<String>

    /**
     * Requires write:accounts (Mastodon 3.0.0+).
     * @see <a href="https://docs.joinmastodon.org/methods/featured_tags/#feature">Feature a tag</a>
     */
    suspend fun addFeaturedTag(name: String): FeaturedTag

    /**
     * Requires write:accounts (Mastodon 3.0.0+).
     * @see <a href="https://docs.joinmastodon.org/methods/featured_tags/#unfeature-a-tag-unfeature">Unfeature a tag</a>
     */
    suspend fun removeFeaturedTag(id: String)

    /**
     * Refresh poll results, including the signed-in user's votes. Private statuses require read:statuses.
     * @see <a href="https://docs.joinmastodon.org/methods/polls/#get">View a poll</a>
     */
    suspend fun getPoll(id: String): Poll

    /**
     * Supported translation targets by source language, available since Mastodon 4.2.
     * @see <a href="https://docs.joinmastodon.org/methods/instance/#translation_languages">Translation languages</a>
     */
    suspend fun getTranslationLanguages(): Map<String, List<String>>

    /**
     * Creates a media attachment to be used with a new status.
     * Waits for asynchronous processing to finish before returning the full-sized media.
     *
     * Requires Authorization Bearer header with the access token and write:media scope
     *
     * @param file The file to be attached, encoded using multipart form data. The file must have a MIME type.
     * @param onUpload Transfer progress from 0 to 1. At 1 the server has accepted the upload and may still be processing it.
     * @param onAccepted Receives the server ID before waiting for processing, including for immediate uploads.
     * @param thumbnail The custom thumbnail of the media to be attached, encoded using multipart form data.
     * @param description A plain-text description of the media, for accessibility purposes.
     * @param focus Two floating points (x,y), comma-delimited, ranging from -1.0 to 1.0
     *
     * @see <a href="https://docs.joinmastodon.org/methods/media/#v2">Upload media as an attachment</a>
     * @see <a href="https://docs.joinmastodon.org/api/guidelines/#focal-points">Focal points for cropping media thumbnails</a>
     */
    suspend fun sendFile(
        file: PlatformFileWrapper,
        onUpload: (Float) -> Unit = {},
        thumbnail: PlatformFileWrapper? = null,
        description: String? = null,
        focus: String? = null,
        onAccepted: (String) -> Unit = {},
    ): MediaAttachment

    /**
     * Get a media attachment, before it is attached to a status and posted, but after it is accepted for processing.
     *
     * Requires Authorization Bearer header with the access token and write:media scope
     *
     * @param id The id of the MediaAttachment in the database.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/media/#get">Get media attachment</a>
     */
    suspend fun getFile(id: String): MediaAttachment

    /**
     * Update a MediaAttachment’s parameters, before it is attached to a status and posted.
     *
     * Requires Authorization Bearer header with the access token and write:media scope
     *
     * @param id The id of the MediaAttachment in the database.
     * @param thumbnail The custom thumbnail of the media to be attached, encoded using multipart form data.
     * @param description A plain-text description of the media, for accessibility purposes.
     * @param focus Two floating points (x,y), comma-delimited, ranging from -1.0 to 1.0
     *
     * @see <a href="https://docs.joinmastodon.org/methods/media/#update">Update media attachment</a>
     */
    suspend fun updateFile(id: String, thumbnail: PlatformFileWrapper?, description: String?, focus: String?): MediaAttachment

    /**
     * Delete an unattached upload. Requires write:media and Mastodon 4.4 (API version 4).
     *
     * @see <a href="https://docs.joinmastodon.org/methods/media/#delete">Delete media attachment</a>
     */
    suspend fun deleteFile(id: String)

    /**
     * Search for content in accounts, statuses and hashtags.
     *
     * @param bundle Search request params
     *
     * @see <a href="https://docs.joinmastodon.org/methods/search/#v2">Perform a search</a>
     */
    suspend fun search(bundle: SearchRequestBundle): Search

    /**
     * Publish a status with the given parameters
     *
     * @param bundle Status content bundle
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#create">Post a new status</a>
     */
    suspend fun sendStatus(bundle: NewStatusBundle): Status

    /**
     * Publish a scheduled status with the given parameters
     *
     * @param bundle Status content bundle
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#create">Post a new status</a>
     */
    suspend fun sendStatusScheduled(bundle: NewStatusBundle): ScheduledStatus

    /**
     * List the current user's scheduled statuses (Mastodon 2.7.0+, read:statuses).
     *
     * @param maxId The previous page's next cursor, or null for the first page.
     * @see <a href="https://docs.joinmastodon.org/methods/scheduled_statuses/">View scheduled statuses</a>
     */
    suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage

    /**
     * Load the current user's scheduled post by ID (Mastodon 2.7.0+, read:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/scheduled_statuses/#get-one">View a single scheduled status</a>
     */
    suspend fun getScheduledStatus(id: String): ScheduledStatus

    /**
     * Reschedule a post (Mastodon 2.7.0+, write:statuses).
     * @param scheduledAt ISO 8601 UTC instant at least five minutes in the future.
     * @see <a href="https://docs.joinmastodon.org/methods/scheduled_statuses/#update">Update a scheduled status</a>
     */
    suspend fun updateScheduledStatus(id: String, scheduledAt: String): ScheduledStatus

    /**
     * Cancel a scheduled post (Mastodon 2.7.0+, write:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/scheduled_statuses/#cancel">Cancel a scheduled status</a>
     */
    suspend fun deleteScheduledStatus(id: String)

    /**
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#get">View a single status</a>
     */
    suspend fun getStatus(id: String): Status

    /**
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#context">Get parent and child statuses</a>
     */
    suspend fun getStatusContext(id: String): StatusContext

    /**
     * List posts quoting this status (API 7+, read:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#quote">See quotes of a status</a>
     */
    suspend fun getQuotes(id: String, maxId: String? = null): StatusPage

    /**
     * Detach the author's status from a quoting post (API 7+, write:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#revoke_quote">Revoke a quote post</a>
     */
    suspend fun revokeQuote(id: String, quotingStatusId: String): Status

    /**
     * Change who can quote this status (API 7+, write:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#edit_interaction">Edit interaction policies</a>
     */
    suspend fun updateQuotePolicy(id: String, policy: String): Status

    /**
     * Returns all known revisions in server order, including the original and current versions.
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#history">View edit history of a status</a>
     */
    suspend fun getStatusHistory(id: String): List<StatusEdit>

    /**
     * Fetch the author's unformatted text and content warning (Mastodon 3.5+, read:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#source">View status source</a>
     */
    suspend fun getStatusSource(id: String): StatusSource

    /**
     * Replace editable fields of an existing status (Mastodon 3.5+, write:statuses).
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#edit">Edit a status</a>
     */
    suspend fun updateStatus(id: String, edit: StatusUpdate): Status

    /**
     * Delete one of your own statuses. The caller does not need the deleted status body.
     *
     * @param id The ID of the Status in the database
     * @param deleteMedia Whether to immediately delete the post’s media attachments
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#delete">Delete a status</a>
     */
    suspend fun deleteStatus(id: String, deleteMedia: Boolean)

    /**
     * Translate the status content into some language
     *
     * @param id The ID of the Status in the database
     * @param lang The status content will be translated into this language. Defaults to the user’s current locale.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#translate">Translate a status</a>
     */
    suspend fun translateStatus(id: String, lang: String, mentions: Map<String, String>) : Translation

    /**
     * Add a status to your favourites list.
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#favourite">Favourite a status</a>
     */
    suspend fun favouriteStatus(id: String): Status

    /**
     * Remove a status from your favourites list
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#unfavourite">Undo favourite of a status</a>
     */
    suspend fun unfavouriteStatus(id: String): Status

    /**
     * Reshare a status on your own profile
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#boost">Boost a status</a>
     */
    suspend fun boostStatus(id: String): Status

    /**
     * Undo a reshare of a status
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#unreblog">Undo boost of a status</a>
     */
    suspend fun unboostStatus(id: String): Status

    /**
     * Privately bookmark a status
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#bookmark">Bookmark a status</a>
     */
    suspend fun bookmarkStatus(id: String): Status

    /**
     * Remove a status from your private bookmarks
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#unbookmark">Undo bookmark of a status</a>
     */
    suspend fun unbookmarkStatus(id: String): Status

    /**
     * Feature one of your own public statuses at the top of your profile
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#pin">Pin status to profile</a>
     */
    suspend fun pinStatus(id: String): Status

    /**
     * Unfeature a status from the top of your profile
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#unpin">Unpin status from profile</a>
     */
    suspend fun unpinStatus(id: String): Status

    /**
     * Do not receive notifications for the thread that this status is part of. Must be a thread in which you are a participant.
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#mute">Mute a conversation</a>
     */
    suspend fun muteStatus(id: String): Status

    /**
     * Start receiving notifications again for the thread that this status is part of
     *
     * @param id The ID of the Status in the database
     *
     * @see <a href="https://docs.joinmastodon.org/methods/statuses/#unmute">Unmute a conversation</a>
     */
    suspend fun unmuteStatus(id: String): Status

    /**
     * Vote on a poll attached to a status
     *
     * @param id The ID of the Poll in the database
     * @param choices Provide your own votes as an index for each option (starting from 0)
     *
     * @see <a href="https://docs.joinmastodon.org/methods/polls/#vote">Vote on a poll</a>
     */
    suspend fun votePoll(id: String, choices: List<Int>): Poll

    /** [Favourites](https://docs.joinmastodon.org/methods/favourites/#get), read:favourites. Paginate via Link cursors. */
    suspend fun favourites(pagination: ParamsPagination): StatusPage

    /** [Bookmarks](https://docs.joinmastodon.org/methods/bookmarks/#get), 3.1+, read:bookmarks. Paginate via Link cursors. */
    suspend fun bookmarks(pagination: ParamsPagination): StatusPage

    /** [Read a marker](https://docs.joinmastodon.org/methods/markers/#get), 3.0+, read:statuses. Absent until first saved. */
    suspend fun getMarker(timeline: MarkerTimeline): Marker?

    /** [Save a marker](https://docs.joinmastodon.org/methods/markers/#create), 3.0+, write:statuses. Read again on HTTP 409. */
    suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String): Marker

    /**
     * View statuses from followed users and hashtags
     *
     * @param maxId All results returned will be lesser than this ID. In effect, sets an upper bound on results.
     * @param sinceId All results returned will be greater than this ID. In effect, sets a lower bound on results.
     * @param minId Returns results immediately newer than this ID. In effect, sets a cursor at this ID and paginates.
     * @param limit Maximum number of results to return. Defaults to 20 statuses. Max 40 statuses.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/timelines/#home">View home timeline</a>
     */
    suspend fun getHomeTimeline(
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?
    ): StatusPage

    /**
     * Resolves [live feed access](https://docs.joinmastodon.org/entities/Instance/#timelines_access-live_feeds)
     * from the public [instance](https://docs.joinmastodon.org/methods/instance/#v2) and, only for disabled
     * feeds, [the signed-in role](https://docs.joinmastodon.org/methods/accounts/#verify_credentials)
     * (profile or read:accounts). Missing access metadata is inconclusive.
     */
    suspend fun publicFeedAccess(): PublicFeedAccess? = null

    /**
     * View public statuses
     *
     * @param local Show only local statuses? Defaults to false.
     * @param remote Show only remote statuses? Defaults to false.
     * @param onlyMedia Show only statuses with media attached? Defaults to false.
     * @param maxId All results returned will be lesser than this ID. In effect, sets an upper bound on results.
     * @param sinceId All results returned will be greater than this ID. In effect, sets a lower bound on results.
     * @param minId Returns results immediately newer than this ID. In effect, sets a cursor at this ID and paginates.
     * @param limit Maximum number of results to return. Defaults to 20 statuses. Max 40 statuses.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/timelines/#public">View public timeline</a>
     */
    suspend fun getPublicTimeline(
        local: Boolean?,
        remote: Boolean?,
        onlyMedia: Boolean?,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage

    /**
     * View public statuses containing the given hashtag
     *
     * @param hashTag The name of the hashtag (not including the # symbol).
     * @param local Show only local statuses? Defaults to false.
     * @param remote Show only remote statuses? Defaults to false.
     * @param onlyMedia Show only statuses with media attached? Defaults to false.
     * @param maxId All results returned will be lesser than this ID. In effect, sets an upper bound on results.
     * @param sinceId All results returned will be greater than this ID. In effect, sets a lower bound on results.
     * @param minId Returns results immediately newer than this ID. In effect, sets a cursor at this ID and paginates.
     * @param limit Maximum number of results to return. Defaults to 20 statuses. Max 40 statuses.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/timelines/#tag">View hashtag timeline</a>
     */
    suspend fun getHashTagTimeline(
        hashTag: String,
        local: Boolean?,
        remote: Boolean?,
        onlyMedia: Boolean?,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?,
    ): StatusPage

    /**
     * View statuses in the given list timeline
     *
     * @param listId Local ID of the List in the database.
     * @param maxId All results returned will be lesser than this ID. In effect, sets an upper bound on results.
     * @param sinceId All results returned will be greater than this ID. In effect, sets a lower bound on results.
     * @param minId Returns results immediately newer than this ID. In effect, sets a cursor at this ID and paginates.
     * @param limit Maximum number of results to return. Defaults to 20 statuses. Max 40 statuses.
     *
     * @see <a href="https://docs.joinmastodon.org/methods/timelines/#list">View list timeline</a>
     */
    suspend fun getListTimeline(
        listId: String,
        maxId: String?,
        sinceId: String?,
        minId: String?,
        limit: Int?
    ): StatusPage
}
