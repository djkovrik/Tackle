package com.sedsoftware.tackle.root.gateway.editor

import kotlinx.coroutines.flow.takeWhile
import com.sedsoftware.tackle.domain.api.InstanceObservation
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.editor.EditorComponentGateways
import kotlinx.coroutines.flow.Flow

internal class EditorTabComponentDatabase(
    private val database: TackleDatabase,
    private val active: () -> Boolean,
) : EditorComponentGateways.Database {

    override suspend fun cacheServerEmojis(list: List<CustomEmoji>) = database.insertEmojis(list)
    override suspend fun observeCachedEmojis(): Flow<Map<String, List<CustomEmoji>>> = database.observeEmojis()
    override suspend fun findEmojis(query: String): Flow<List<CustomEmoji>> = database.findEmoji(query)
    override suspend fun getCachedInstanceInfo(): Flow<Instance> {
        check(active())
        val cache = (database as? InstanceObservation)?.observeInstance() ?: database.getCachedInstanceInfo()
        return cache.takeWhile { active() }
    }
}
