package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage

interface DiscoveryApi {
    /** [Trending tags](https://docs.joinmastodon.org/methods/trends/#tags) */
    suspend fun getTrendingTags(offset: Int, limit: Int): List<HashTag>

    /** [Trending posts](https://docs.joinmastodon.org/methods/trends/#statuses) */
    suspend fun getTrendingStatuses(offset: Int, limit: Int): List<Status>

    /** [Trending links](https://docs.joinmastodon.org/methods/trends/#links) */
    suspend fun getTrendingLinks(offset: Int, limit: Int): List<PreviewCard>

    /** [Link timeline](https://docs.joinmastodon.org/methods/timelines/#link), Mastodon 4.3+. */
    suspend fun getLinkTimeline(url: String, maxId: String?, limit: Int): StatusPage

    /** [Profile directory](https://docs.joinmastodon.org/methods/directory/#get), ordered by activity or creation date. */
    suspend fun getDirectory(offset: Int, limit: Int, local: Boolean, active: Boolean): List<Account>

    /** [Suggested accounts](https://docs.joinmastodon.org/methods/suggestions/#v2) */
    suspend fun getSuggestions(limit: Int): List<Account>

    /** [Remove suggestion](https://docs.joinmastodon.org/methods/suggestions/#remove) */
    suspend fun dismissSuggestion(accountId: String)

    /** [Tag information](https://docs.joinmastodon.org/methods/tags/#get) */
    suspend fun getTag(name: String): HashTag

    /** [Follow tag](https://docs.joinmastodon.org/methods/tags/#follow) */
    suspend fun followTag(name: String): HashTag

    /** [Unfollow tag](https://docs.joinmastodon.org/methods/tags/#unfollow) */
    suspend fun unfollowTag(name: String): HashTag

    /** [Followed tags](https://docs.joinmastodon.org/methods/followed_tags/#get), pagination headers since 4.1. */
    suspend fun getFollowedTags(maxId: String?, limit: Int): HashTagPage
}
