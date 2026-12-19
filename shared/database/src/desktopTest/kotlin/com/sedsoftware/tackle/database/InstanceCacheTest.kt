package com.sedsoftware.tackle.database

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.database.internal.TackleSharedDatabase
import com.sedsoftware.tackle.domain.model.Instance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

private const val LEGACY_CHARACTER_LIMIT = 750
private const val FUTURE_API_VERSION = 99
private const val PROFILE_FIELD_LIMIT = 6

class InstanceCacheTest {

    @Test
    fun splitDomainLimitsAreReadByWebHostWithoutReplacingTheAccountDomainRow() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            TackleAppDatabase.Schema.create(driver)
            val webHost = "social.example.org:8443"
            val accountDomain = "example.org"
            val database = TackleSharedDatabase({ webHost }, coroutineContext, driver)
            val legacy = Instance(domain = accountDomain, title = "Legacy")
            database.cacheInstanceInfo(legacy)
            val config = Instance.Config(statuses = Instance.Config.Statuses(maxCharacters = LEGACY_CHARACTER_LIMIT))
            val instance = Instance(domain = accountDomain, apiOrigin = "https://$webHost", config = config)
            database.cacheInstanceInfo(instance)

            val cached = database.getCachedInstanceInfo().first()
            assertThat(cached.domain).isEqualTo(accountDomain)
            assertThat(cached.cacheDomain).isEqualTo(webHost)
            assertThat(cached.config.statuses.maxCharacters).isEqualTo(LEGACY_CHARACTER_LIMIT)
            val other = TackleSharedDatabase({ accountDomain }, coroutineContext, driver)
            assertThat(other.getCachedInstanceInfo().first().title).isEqualTo("Legacy")
        } finally {
            driver.close()
        }
    }

    @Test
    fun legacyInstanceCanBeReadAndReplacedWithNewCapabilities() = runTest {
        val domain = "example.org"
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        try {
            TackleAppDatabase.Schema.create(driver)
            val database = TackleSharedDatabase({ domain }, coroutineContext, driver)
            TackleAppDatabase(driver).tackleAppDatabaseQueries.insertInstanceInfo(
                domain = domain,
                title = "Example",
                version = "4.2.0",
                sourceUrl = "",
                description = "",
                activePerMonth = "0",
                thumbnailUrl = "",
                blurhash = "",
                languages = "[]",
                contactEmail = "",
                contactAccountId = "",
                rules = "[]",
                config = """{"accounts":{},"statuses":{"maxCharacters":750},"translationEnabled":true}""",
            )

            val legacy = database.getCachedInstanceInfo().first()
            assertThat(legacy.config.mastodonApiVersion).isNull()
            assertThat(legacy.config.vapidPublicKey).isEqualTo("")
            assertThat(legacy.config.accounts.maxProfileFields).isNull()
            assertThat(legacy.config.statuses.maxCharacters).isEqualTo(LEGACY_CHARACTER_LIMIT)
            assertThat(legacy.config.translationEnabled).isTrue()

            val updated = legacy.config.copy(
                mastodonApiVersion = FUTURE_API_VERSION,
                vapidPublicKey = "instance-key",
                translationEnabled = false,
                accounts = legacy.config.accounts.copy(maxProfileFields = PROFILE_FIELD_LIMIT),
            )
            database.cacheInstanceInfo(legacy.copy(config = updated))
            val cached = database.getCachedInstanceInfo().first().config
            assertThat(cached.mastodonApiVersion).isEqualTo(FUTURE_API_VERSION)
            assertThat(cached.vapidPublicKey).isEqualTo("instance-key")
            assertThat(cached.accounts.maxProfileFields).isEqualTo(PROFILE_FIELD_LIMIT)
            assertThat(cached.statuses.maxCharacters).isEqualTo(LEGACY_CHARACTER_LIMIT)
            assertThat(cached.translationEnabled).isFalse()
        } finally {
            driver.close()
        }
    }
}
