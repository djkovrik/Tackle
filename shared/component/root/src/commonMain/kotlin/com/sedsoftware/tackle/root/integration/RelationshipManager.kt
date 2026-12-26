package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship

internal class RelationshipManager(
    private val api: AuthorizedApi,
    val requestContext: kotlin.coroutines.CoroutineContext = kotlin.coroutines.EmptyCoroutineContext,
) {
    suspend fun load(id: String): Relationship = api.getRelationships(listOf(id)).single { it.id == id }

    suspend fun familiar(id: String): List<Account> = api.getFamiliarFollowers(id)
        .filter { it.id.isNotBlank() && it.id == it.id.trim() && it.id != id }
        .distinctBy { it.id }

    suspend fun follow(id: String, options: FollowOptions? = null): Relationship = api.follow(id, options)

    // Mastodon can report following=true for an open remote account before its server accepts the request.
    fun needsFollowCheck(account: Account, receipt: Relationship): Boolean =
        receipt.following && !account.locked && '@' in account.acct

    suspend fun unfollow(id: String): Relationship = api.unfollow(id)

    suspend fun removeFollower(id: String): Relationship = api.removeFollower(id)

    suspend fun saveNote(id: String, note: String): Relationship = api.setAccountNote(id, note)

    // The viewed account gains a follower when I follow, and follows one fewer account if I remove it.
    fun updateCounts(account: Account, before: Relationship, after: Relationship): Account = account.copy(
        followersCount = adjust(account.followersCount, before.following, after.following),
        followingCount = adjust(account.followingCount, before.followedBy, after.followedBy),
    )

    private fun adjust(count: Long, before: Boolean, after: Boolean): Long = when {
        before == after -> count
        after -> count + 1
        else -> (count - 1).coerceAtLeast(0)
    }
}
