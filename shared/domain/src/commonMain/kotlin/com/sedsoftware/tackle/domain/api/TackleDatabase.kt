package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import kotlinx.coroutines.flow.Flow

/** Live consumers may mount before the first cache insert. Snapshot reads keep their fail-fast contract. */
interface InstanceObservation {
    fun observeInstance(): Flow<Instance>
}

/** Check session ownership after selecting the cache domain, before replacing its public snapshot. */
interface SessionEmojiCache {
    suspend fun replaceEmojis(list: List<CustomEmoji>, active: () -> Boolean)
}

interface TackleDatabase {
    suspend fun eraseDatabase(): Unit = error("Database reset unavailable")


    /**
     * Cache instance emojis to local database
     *
     * @param list instance emojis list
     */
    suspend fun insertEmojis(list: List<CustomEmoji>)

    /**
     * Observe for cached emojis
     */
    suspend fun observeEmojis(): Flow<Map<String, List<CustomEmoji>>>

    /**
     * Find emojis by given string query, searches through shortcodes
     */
    suspend fun findEmoji(query: String): Flow<List<CustomEmoji>>

    /**
     * Cache instance info to local database
     */
    suspend fun cacheInstanceInfo(info: Instance)

    /**
     * Observe for cached instance info
     */
    suspend fun getCachedInstanceInfo(): Flow<Instance>
}
