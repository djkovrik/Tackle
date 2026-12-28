package com.sedsoftware.tackle.settings.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.russhwolf.settings.MapSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test

class TackleSettingsInternalTest {
    @Test
    fun erasureSpansOldAccountsAndServersAndOnlyUnlocksWritesAfterCompletion() {
        storage.putString("prefs.external", "unrelated")
        storage.putString("lslc", "legacy")
        for (origin in listOf(server, "https://second.example")) {
            settings.domainNormalized = origin
            settings.domainShort = origin.substringAfter("://")
            settings.clientId = "client"
            settings.clientSecret = "secret"
            settings.token = "token"
            settings.ownAvatar = "avatar"
            settings.ownUsername = "username"
            settings.ownId = "1"
            settings.vapidPublicKey = "key"
            settings.standardPush = true
            settings.preferences = remote
            settings.useServerPreferences = false
            settings.emojiLastCachedTimestamp = "date"
            settings.lastSelectedLanguageName = "German"
            settings.lastSelectedLanguageCode = "de"
        }
        val revision = settings.sessionRevision.value
        settings.deletionStep = 1
        val interrupted = TackleSettingsInternal(storage)
        assertThat(interrupted.deletionStep).isEqualTo(1)
        settings.token = ""
        settings.clientSecret = ""
        assertThat(interrupted.token).isEqualTo("token")
        assertThat(interrupted.clientSecret).isEqualTo("secret")
        repeat(2) { interrupted.eraseSettings() }
        settings.ownUsername = "stale"
        settings.cacheAvatar(revision, "stale")
        val reopened = TackleSettingsInternal(storage)
        assertThat(reopened.deletionStep).isEqualTo(1)
        assertThat(reopened.sessionRevision.value > revision).isTrue()
        reopened.deletionStep = 0
        reopened.cacheAvatar(revision, "stale")
        settings.cacheAvatar(revision, "stale")
        assertThat(storage.keys).isEqualTo(setOf("prefs.external", "sessionRevision"))
        val clean = TackleSettingsInternal(storage)
        assertThat(clean.deletionStep).isEqualTo(0)
        assertThat(clean.token).isEqualTo("")
        clean.domainNormalized = server
        clean.ownId = "1"
        assertThat(clean.preferences).isEqualTo(UserPreferences())
        assertThat(clean.standardPush).isEqualTo(false)
    }

    private val storage = MapSettings()
    private val settings = TackleSettingsInternal(storage)
    private val server = "https://${"long".repeat(12)}.social.example.org"
    private val remote = UserPreferences(
        visibility = StatusVisibility.PRIVATE,
        language = "de",
        sensitive = true,
        expandMedia = "hide_all",
        expandSpoilers = true,
        quoteApprovalPolicy = "followers",
    )

    @Test
    fun returningToIdenticalCredentialsCannotRestoreThePreviousGeneration() {
        settings.token = "first"
        val original = settings.sessionRevision.value
        val recreated = TackleSettingsInternal(storage)
        assertThat(recreated.sessionRevision.value).isEqualTo(original)
        recreated.token = "other"
        recreated.token = "first"
        assertThat(TackleSettingsInternal(storage).sessionRevision.value).isEqualTo(original + 2)
    }

    @Test
    fun identityChangesInvalidateEvenAfterSwitchingBack() {
        settings.domainNormalized = server
        settings.ownId = "me"
        settings.token = "first"
        val revision = settings.sessionRevision.value
        settings.token = "first"
        settings.ownUsername = "renamed"
        assertThat(settings.sessionRevision.value).isEqualTo(revision)
        settings.token = "second"
        settings.token = "first"
        settings.ownId = "other"
        settings.domainNormalized = "https://other.example"
        assertThat(settings.sessionRevision.value).isEqualTo(revision + 4)
    }

    @Test
    fun scopedLegacyLanguageFollowsApiOriginPortAndExactAccount() {
        val origin = "https://Api.Social.Example:8443"
        val suffix = "${origin.length}:${origin}Alice".encodeUtf8().sha256().hex()
        storage.putString("dn", origin)
        storage.putString("dns", "social.example")
        storage.putString("oi", "Alice")
        storage.putString("lslc.$suffix", "EN")
        storage.putString("lsln.$suffix", "Английский")
        storage.putString("lslc", "es")
        storage.putString("lsln", "Spanish")
        val migrated = TackleSettingsInternal(storage)
        migrated.domainNormalized = origin.lowercase()
        val before = storage.keys.toSet()
        repeat(2) { assertThat(migrated.recentLanguageCodes).isEqualTo(listOf("EN")) }
        assertThat(storage.keys).isEqualTo(before)
        for (code in listOf("ru", "de", "en", "fr", "fr")) migrated.lastSelectedLanguageCode = code
        val reopened = TackleSettingsInternal(storage)
        val expected = listOf("fr", "en", "de")
        assertThat(reopened.recentLanguageCodes).isEqualTo(expected)
        assertThat(reopened.lastSelectedLanguageCode).isEqualTo("fr")
        reopened.ownId = "Bob"
        assertThat(reopened.recentLanguageCodes).isEqualTo(emptyList())
        reopened.lastSelectedLanguageCode = "zz"
        reopened.ownId = "Alice"
        for (other in listOf("https://api.social.example:8444", "https://social.example:8443")) {
            reopened.domainNormalized = other
            assertThat(reopened.recentLanguageCodes).isEqualTo(emptyList())
        }
        reopened.domainNormalized = origin
        assertThat(reopened.recentLanguageCodes).isEqualTo(expected)
        reopened.ownId = "Bob"
        assertThat(reopened.recentLanguageCodes).isEqualTo(listOf("zz"))
        assertThat(storage.getStringOrNull("lslc")).isEqualTo("es")
    }

    @Test
    fun unknownRegionalLanguageSurvivesReopenAndARepeatedSelection() {
        settings.domainNormalized = server
        settings.ownId = "1"
        settings.lastSelectedLanguageCode = "xx-Unknown"
        settings.lastSelectedLanguageCode = "EN"
        settings.lastSelectedLanguageCode = "en"
        assertThat(TackleSettingsInternal(storage).recentLanguageCodes).isEqualTo(listOf("en", "xx-Unknown"))
    }

    @Test
    fun emojiRefreshDateRequiresTheSameServerAndAccount() {
        storage.putString("et", "legacy")
        settings.domainNormalized = server
        settings.ownId = "1"
        assertThat(settings.emojiLastCachedTimestamp).isEqualTo("")
        settings.emojiLastCachedTimestamp = "2024-01-01"
        settings.ownId = "2"
        assertThat(settings.emojiLastCachedTimestamp).isEqualTo("")
        settings.ownId = "1"
        settings.domainNormalized = "https://other.example"
        assertThat(settings.emojiLastCachedTimestamp).isEqualTo("")
        settings.domainNormalized = server
        assertThat(TackleSettingsInternal(storage).emojiLastCachedTimestamp).isEqualTo("2024-01-01")
    }

    @Test
    fun pushCapabilitiesAreScopedToTheServerBeforeAccountVerification() {
        settings.domainNormalized = server
        assertThat(settings.vapidPublicKey).isEqualTo("")
        assertThat(settings.standardPush).isEqualTo(false)
        settings.vapidPublicKey = "public-key"
        settings.standardPush = true
        assertThat(storage.keys.all { it.length <= 80 }).isTrue()

        settings.domainNormalized = "https://other.example"
        assertThat(settings.vapidPublicKey).isEqualTo("")
        assertThat(settings.standardPush).isEqualTo(false)

        settings.domainNormalized = server
        val reopened = TackleSettingsInternal(storage)
        assertThat(reopened.vapidPublicKey).isEqualTo("public-key")
        assertThat(reopened.standardPush).isTrue()
    }

    @Test
    fun preferencesAndManualLanguageFollowTheAccountAfterLogoutAndReopen() {
        settings.domainNormalized = server
        settings.ownId = "1234567890123456789"
        settings.preferences = remote
        settings.useServerPreferences = false
        settings.lastSelectedLanguageName = "English"
        settings.lastSelectedLanguageCode = "en"
        assertThat(storage.keys.all { it.length <= 80 }).isTrue()

        settings.ownId = ""
        assertDefaults()
        settings.ownId = "2"
        assertDefaults()
        settings.preferences = UserPreferences(language = "ru")
        settings.lastSelectedLanguageCode = "ru"

        settings.domainNormalized = "https://another.example"
        settings.ownId = "1234567890123456789"
        assertDefaults()

        settings.domainNormalized = server
        val reopened = TackleSettingsInternal(storage)
        assertThat(reopened.preferences).isEqualTo(remote)
        assertThat(reopened.useServerPreferences).isEqualTo(false)
        assertThat(reopened.lastSelectedLanguageName).isEqualTo("English")
        assertThat(reopened.lastSelectedLanguageCode).isEqualTo("en")
    }

    @Test
    fun mixedCaseLoginSharesPreferencesOnlyForTheSameHostPortAndAccount() {
        settings.domainNormalized = "https://Social.Example:8443"
        settings.ownId = "Alice"
        settings.preferences = remote
        settings.useServerPreferences = false
        settings.lastSelectedLanguageCode = "en"
        settings.lastSelectedLanguageName = "English"
        settings.ownId = ""
        settings.domainNormalized = ""

        settings.domainNormalized = "https://social.example:8443"
        settings.ownId = "Alice"
        assertThat(settings.preferences).isEqualTo(remote)
        assertThat(settings.useServerPreferences).isEqualTo(false)
        assertThat(settings.lastSelectedLanguageCode).isEqualTo("en")
        assertThat(settings.lastSelectedLanguageName).isEqualTo("English")
        settings.ownId = "alice"
        assertDefaults()
        settings.ownId = "Alice"
        settings.domainNormalized = "https://social.example"
        assertDefaults()
        settings.domainNormalized = "https://other.example:8443"
        assertDefaults()
    }

    @Test
    fun restoredAndVerifiedAccountsRecoverOldSpellingWithoutOverwritingNewerChoices() {
        val origin = "https://Social.Example:8443"
        val suffix = "${origin.length}:${origin}Alice".encodeUtf8().sha256().hex()
        storage.putString("prefs.$suffix", """{"language":"de"}""")
        storage.putBoolean("usp.$suffix", false)
        storage.putString("lsln.$suffix", "English")
        storage.putString("lslc.$suffix", "en")
        storage.putString("dn", origin)
        storage.putString("oi", "Alice")
        val reopened = TackleSettingsInternal(storage)
        reopened.ownId = ""
        reopened.domainNormalized = origin.lowercase()
        reopened.ownId = "Alice"
        assertThat(reopened.preferences.language).isEqualTo("de")
        assertThat(reopened.useServerPreferences).isEqualTo(false)
        assertThat(reopened.lastSelectedLanguageName).isEqualTo("English")
        assertThat(reopened.lastSelectedLanguageCode).isEqualTo("en")

        reopened.lastSelectedLanguageCode = "fr"
        reopened.ownId = ""
        reopened.domainNormalized = origin
        reopened.ownId = "Alice"
        assertThat(reopened.lastSelectedLanguageCode).isEqualTo("fr")
        assertThat(storage.getStringOrNull("lslc.$suffix")).isEqualTo("en")
    }

    @Test
    fun ignoresLegacyLanguageAndWritesWithoutAnAccount() {
        storage.putString("lsln", "English")
        storage.putString("lslc", "en")
        settings.domainNormalized = server
        settings.preferences = remote
        settings.useServerPreferences = false
        settings.lastSelectedLanguageName = "German"
        settings.lastSelectedLanguageCode = "de"
        assertDefaults()

        settings.ownId = "1"
        assertDefaults()
        settings.domainNormalized = ""
        settings.preferences = remote
        assertDefaults()
    }

    @Test
    fun invalidCacheFallsBackToDefaultsAndCanBeReplaced() {
        settings.domainNormalized = server
        settings.ownId = "1"
        val existing = storage.keys.toSet()
        settings.preferences = remote
        storage.putString((storage.keys - existing).single(), "{")
        assertDefaults()
        settings.preferences = remote
        assertThat(settings.preferences).isEqualTo(remote)
    }

    private fun assertDefaults() {
        assertThat(settings.preferences).isEqualTo(UserPreferences())
        assertThat(settings.useServerPreferences).isTrue()
        assertThat(settings.lastSelectedLanguageName).isEqualTo("")
        assertThat(settings.lastSelectedLanguageCode).isEqualTo("")
    }
}
