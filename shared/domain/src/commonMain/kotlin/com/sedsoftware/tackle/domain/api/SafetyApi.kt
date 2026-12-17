package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.DomainPage
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.StatusPage

interface SafetyApi : SafetyFiltersApi, SafetyModerationApi

/** Mastodon 4.0+, read:filters and write:filters. Blur requires API 5 (4.4+). */
interface SafetyFiltersApi {
    /** [View filters with keywords and statuses](https://docs.joinmastodon.org/methods/filters/#get) */
    suspend fun getFilters(): List<Filter>

    /** [View a filter](https://docs.joinmastodon.org/methods/filters/#get-one) */
    suspend fun getFilter(id: String): Filter

    /** [Create a filter](https://docs.joinmastodon.org/methods/filters/#create) */
    suspend fun createFilter(update: FilterUpdate): Filter

    /** [Update a filter](https://docs.joinmastodon.org/methods/filters/#update) */
    suspend fun updateFilter(id: String, update: FilterUpdate): Filter

    /** [Delete a filter](https://docs.joinmastodon.org/methods/filters/#delete) */
    suspend fun deleteFilter(id: String)

    /** [Add a keyword](https://docs.joinmastodon.org/methods/filters/#keywords-create) */
    suspend fun addFilterKeyword(filterId: String, keyword: String, wholeWord: Boolean): FilterKeyword

    /** [Update a keyword](https://docs.joinmastodon.org/methods/filters/#keywords-update) */
    suspend fun updateFilterKeyword(id: String, keyword: String, wholeWord: Boolean): FilterKeyword

    /** [Remove a keyword](https://docs.joinmastodon.org/methods/filters/#keywords-delete) */
    suspend fun deleteFilterKeyword(id: String)

    /** [Add a post](https://docs.joinmastodon.org/methods/filters/#statuses-add) */
    suspend fun addFilterStatus(filterId: String, statusId: String): FilterStatus

    /** [Remove by FilterStatus ID](https://docs.joinmastodon.org/methods/filters/#statuses-remove) */
    suspend fun deleteFilterStatus(id: String)
}

interface SafetyModerationApi {
    /** [Relationship flags](https://docs.joinmastodon.org/methods/accounts/#relationships), read:follows. */
    suspend fun getSafetyRelationship(id: String): SafetyRelationship

    /** [Mute or change notification muting](https://docs.joinmastodon.org/methods/accounts/#mute), write:mutes. */
    suspend fun muteAccount(id: String, notifications: Boolean): SafetyRelationship

    /** [Unmute](https://docs.joinmastodon.org/methods/accounts/#unmute), write:mutes. */
    suspend fun unmuteAccount(id: String): SafetyRelationship

    /**
     * [Block](https://docs.joinmastodon.org/methods/accounts/#block) or
     * [unblock](https://docs.joinmastodon.org/methods/accounts/#unblock), write:blocks.
     */
    suspend fun setAccountBlocked(id: String, blocked: Boolean): SafetyRelationship

    /**
     * [Block](https://docs.joinmastodon.org/methods/domain_blocks/#block) or
     * [unblock](https://docs.joinmastodon.org/methods/domain_blocks/#unblock), write:blocks.
     */
    suspend fun setDomainBlocked(domain: String, blocked: Boolean)

    /** [Muted accounts](https://docs.joinmastodon.org/methods/mutes/#get), read:mutes. */
    suspend fun getMutes(maxId: String?): AccountPage

    /** [Blocked accounts](https://docs.joinmastodon.org/methods/blocks/#get), read:blocks. */
    suspend fun getBlocks(maxId: String?): AccountPage

    /** [Blocked domains](https://docs.joinmastodon.org/methods/domain_blocks/#get), read:blocks. */
    suspend fun getDomainBlocks(maxId: String?): DomainPage

    /** [Public instance rules](https://docs.joinmastodon.org/methods/instance/#rules), 3.4+. */
    suspend fun getRules(): List<Rule>

    /** [Posts excluding boosts](https://docs.joinmastodon.org/methods/accounts/#statuses), read:statuses. */
    suspend fun reportStatuses(id: String, maxId: String?): StatusPage

    /** [Report to local moderators](https://docs.joinmastodon.org/methods/reports/#post), write:reports, categories 3.5+. */
    suspend fun reportAccount(report: AccountReport)
}
