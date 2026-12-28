package com.sedsoftware.tackle.database

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.database.internal.TackleSharedDatabase
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class EmojiCacheTest {
    @Test
    fun eraseRemovesEveryServerAndGuardsBothCachesUntilNewLogin() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            TackleAppDatabase.Schema.create(driver)
            val domains = listOf("first.example", "second.example")
            var domain = domains.first()
            var deleting = false
            val database = TackleSharedDatabase({ domain }, coroutineContext, driver) { !deleting }
            for (host in domains) {
                domain = host
                database.cacheInstanceInfo(Instance(domain = host))
                database.insertEmojis(listOf(emoji("cat", host)))
            }
            deleting = true
            repeat(2) { database.eraseDatabase() }
            database.cacheInstanceInfo(Instance(domain = domain))
            database.insertEmojis(listOf(emoji("late", domain)))
            val queries = TackleAppDatabase(driver).tackleAppDatabaseQueries
            for (host in domains) {
                assertThat(queries.selectInstanceInfo(host).executeAsList()).isEmpty()
                assertThat(queries.selectEmojis(host).executeAsList()).isEmpty()
            }
            deleting = false
            database.insertEmojis(listOf(emoji("new", domain)))
            assertThat(database.findEmoji("new").first()).isEqualTo(listOf(emoji("new", domain)))
        } finally {
            driver.close()
        }
    }

    @Test
    fun refreshReplacesLegacyRowsOnlyForTheActiveServer() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            TackleAppDatabase.Schema.create(driver)
            val queries = TackleAppDatabase(driver).tackleAppDatabaseQueries
            val first = "social.example.org"
            val second = "ocial.example.org"
            val cat = emoji("cat", first)
            val cats = emoji("cats", second)
            queries.insertEmoji("cat$first", first, "cat", cat.url, cat.staticUrl, 1L, cat.category)
            queries.insertEmoji("dog$first", first, "dog", "old", "old", 1L, cat.category)

            var domain = second
            val database = TackleSharedDatabase({ domain }, coroutineContext, driver)
            database.insertEmojis(listOf(cats))
            domain = first
            assertThat(database.findEmoji("cat").first()).isEqualTo(listOf(cat))

            val updated = cat.copy(url = "https://$first/new.png")
            database.insertEmojis(listOf(updated))
            assertThat(database.observeEmojis().first()).isEqualTo(mapOf(cat.category to listOf(updated)))
            assertThat(database.findEmoji("dog").first()).isEmpty()
            domain = second
            assertThat(database.findEmoji("cat").first()).isEqualTo(listOf(cats))

            domain = first
            database.insertEmojis(emptyList())
            assertThat(database.observeEmojis().first()).isEmpty()
            assertThat(database.findEmoji("cat").first()).isEmpty()
            val reopened = TackleSharedDatabase({ second }, coroutineContext, driver)
            assertThat(reopened.findEmoji("cat").first()).isEqualTo(listOf(cats))
        } finally {
            driver.close()
        }
    }

    @Test
    fun staleRefreshCannotReplaceTheNewDomainAndLookupMatchesCodePrefixes() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            TackleAppDatabase.Schema.create(driver)
            val domain = "current.example"
            var active = true
            val database = TackleSharedDatabase({
                active = false
                domain
            }, coroutineContext, driver)
            val cat = emoji("Cat", domain)
            database.insertEmojis(listOf(cat, emoji("wildcat", domain)))
            active = true
            database.replaceEmojis(emptyList()) { active }
            assertThat(database.findEmoji("ca").first()).isEqualTo(listOf(cat))
        } finally {
            driver.close()
        }
    }

    private fun emoji(code: String, domain: String): CustomEmoji {
        val url = "https://$domain/$code.png"
        return CustomEmoji(code, url, url, visibleInPicker = true, category = "Animals")
    }
}
