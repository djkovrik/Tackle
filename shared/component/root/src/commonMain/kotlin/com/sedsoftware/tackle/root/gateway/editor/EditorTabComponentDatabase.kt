package com.sedsoftware.tackle.root.gateway.editor

import kotlinx.coroutines.flow.takeWhile
import com.sedsoftware.tackle.domain.api.InstanceObservation
import com.sedsoftware.tackle.domain.api.SessionEmojiCache
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.editor.EditorComponentGateways
import kotlinx.coroutines.flow.Flow

internal class EditorTabComponentDatabase(
    private val database: TackleDatabase,
    private val active: () -> Boolean,
) : EditorComponentGateways.Database {

    override suspend fun cacheServerEmojis(list: List<CustomEmoji>) {
        if (!active()) return
        if (database is SessionEmojiCache) database.replaceEmojis(list, active) else database.insertEmojis(list)
    }

    override suspend fun observeCachedEmojis(): Flow<Map<String, List<CustomEmoji>>> {
        check(active())
        return database.observeEmojis().takeWhile { active() }
    }

    override suspend fun findEmojis(query: String): Flow<List<CustomEmoji>> {
        check(active())
        return database.findEmoji(query).takeWhile { active() }
    }

    override suspend fun getCachedInstanceInfo(): Flow<Instance> {
        check(active())
        val cache = (database as? InstanceObservation)?.observeInstance() ?: database.getCachedInstanceInfo()
        return cache.takeWhile { active() }
    }
}
