package com.sedsoftware.tackle.database.internal

import com.sedsoftware.tackle.domain.api.InstanceObservation
import com.sedsoftware.tackle.domain.api.SessionEmojiCache
import kotlinx.coroutines.flow.filterNotNull
import app.cash.sqldelight.coroutines.mapToOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.cash.sqldelight.db.SqlDriver
import com.sedsoftware.tackle.database.InstanceInfoEntity
import com.sedsoftware.tackle.database.TackleAppDatabase
import com.sedsoftware.tackle.database.TackleAppDatabaseQueries
import com.sedsoftware.tackle.database.mappers.InstanceInfoEntityMapper
import com.sedsoftware.tackle.database.mappers.ServerEmojiCategorizedMapper
import com.sedsoftware.tackle.database.mappers.ServerEmojiListMapper
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.coroutines.CoroutineContext

internal class TackleSharedDatabase(
    private val currentDomainProvider: () -> String,
    private val coroutineContext: CoroutineContext,
    private val driver: SqlDriver,
    private val canWrite: () -> Boolean = { true },
) : TackleDatabase, InstanceObservation, SessionEmojiCache {

    private val currentDomain: String
        get() = currentDomainProvider.invoke()

    private val database: TackleAppDatabase =
        TackleAppDatabase(driver)

    private val queries: TackleAppDatabaseQueries
        get() = database.tackleAppDatabaseQueries

    override suspend fun eraseDatabase() {
        queries.transaction {
            queries.deleteAllEmojis()
            queries.deleteAllInstances()
        }
    }

    override suspend fun insertEmojis(list: List<CustomEmoji>) = replaceEmojis(list) { true }

    override suspend fun replaceEmojis(list: List<CustomEmoji>, active: () -> Boolean) {
        val domain = currentDomain
        queries.transaction {
            if (!canWrite() || !active()) return@transaction
            // Replace the complete snapshot, including legacy rows keyed by shortcode + domain.
            queries.deleteEmojisForDomain(domain)
            list.forEach { emojiItem ->
                queries.insertEmoji(
                    key = "|${domain.length}:$domain${emojiItem.shortcode}",
                    domain = domain,
                    shortcode = emojiItem.shortcode,
                    url = emojiItem.url,
                    staticUrl = emojiItem.staticUrl,
                    visibleInPicker = if (emojiItem.visibleInPicker) 1L else 0L,
                    category = emojiItem.category
                )
            }
        }
    }

    override suspend fun observeEmojis(): Flow<Map<String, List<CustomEmoji>>> =
        queries.selectEmojis(currentDomain)
            .asFlow()
            .mapToList(coroutineContext)
            .map(ServerEmojiCategorizedMapper::map)

    override suspend fun findEmoji(query: String): Flow<List<CustomEmoji>> =
        queries.selectEmojis(currentDomain)
            .asFlow()
            .mapToList(coroutineContext)
            .map(ServerEmojiListMapper::map)
            .map { list -> list.filter { it.shortcode.startsWith(query, ignoreCase = true) } }

    override suspend fun cacheInstanceInfo(info: Instance) {
        queries.transaction {
            if (canWrite()) insertInstance(info)
        }
    }

    private fun insertInstance(info: Instance) {
        val entity: InstanceInfoEntity = InstanceInfoEntityMapper.toEntity(info)
        queries.insertInstanceInfo(
            domain = entity.domain,
            title = entity.title,
            version = entity.version,
            sourceUrl = entity.sourceUrl,
            description = entity.description,
            activePerMonth = entity.activePerMonth,
            thumbnailUrl = entity.thumbnailUrl,
            blurhash = entity.blurhash,
            languages = entity.languages,
            contactEmail = entity.contactEmail,
            contactAccountId = entity.contactAccountId,
            rules = entity.rules,
            config = entity.config,
        )
    }

    override fun observeInstance(): Flow<Instance> =
        queries.selectInstanceInfo(currentDomain)
            .asFlow()
            .mapToOneOrNull(coroutineContext)
            .filterNotNull()
            .map(InstanceInfoEntityMapper::fromEntity)

    override suspend fun getCachedInstanceInfo(): Flow<Instance> =
        queries.selectInstanceInfo(currentDomain)
            .asFlow()
            .mapToOne(coroutineContext)
            .map(InstanceInfoEntityMapper::fromEntity)
}
