package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.reactions.AccountProfileContent
import com.sedsoftware.tackle.compose.ui.reactions.ProfileListBody
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.ReactionsContent
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.Field
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.PollOption
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.ProfileList
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.integration.AccountProfileComponentPreview
import com.sedsoftware.tackle.root.integration.ReactionsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun reader(name: String, handle: String) = StatusPreviewStubs.status.account.copy(
    id = handle,
    acct = handle,
    displayName = name,
    avatar = "",
    avatarStatic = "",
)

internal val readers = listOf(
    reader("Alex Rivera", "alex@cycling.social"),
    reader("Jo", "jo"),
    reader("Riverside community cycling collective", "riverside@community.example.org"),
    reader("Mira Chen", "mira@photography.social"),
)

@Preview
@Composable
private fun PreviewReactionsFavourites() = ScreenPreview {
    ReactionsContent(ReactionsComponentPreview(ReactionsComponent.Model(accounts = readers, loading = false, hasMore = true)))
}

@Preview
@Composable
private fun PreviewReactionsBoosts() = ScreenPreview {
    val model = ReactionsComponent.Model(reblogs = true, accounts = readers, loading = false, failed = true, hasMore = true)
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewReactionsEmpty() = ScreenPreview {
    ReactionsContent(ReactionsComponentPreview(ReactionsComponent.Model(loading = false)))
}

@Preview
@Composable
private fun PreviewCandidateReactionsLoading() = ScreenPreview {
    ReactionsContent(ReactionsComponentPreview(ReactionsComponent.Model()))
}

@Preview
@Composable
private fun PreviewCandidateReactionsError() = ScreenPreview {
    ReactionsContent(ReactionsComponentPreview(ReactionsComponent.Model(loading = false, failed = true)))
}

@Preview
@Composable
private fun PreviewCandidateReactionsPageLoading() = ScreenPreview {
    ReactionsContent(ReactionsComponentPreview(ReactionsComponent.Model(accounts = readers, hasMore = true)))
}

@Preview
@Composable
private fun PreviewCandidateReactionsRu160() = NarrowReactions("Велосипедное сообщество на набережной")

@Preview
@Composable
private fun PreviewCandidateReactionsEn160() = NarrowReactions("Riverside community cycling collective")

@Composable
private fun NarrowReactions(name: String) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val accounts = listOf(
            reader(name, "rider@a-very-long-foreign-server-name-for-cycling.community.example.org"),
            reader("", "local").copy(username = "local"),
            reader("🚴 Rider", "rider"),
        )
        val model = ReactionsComponent.Model(reblogs = true, accounts = accounts, loading = false, failed = true, hasMore = true)
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            ReactionsContent(ReactionsComponentPreview(model))
        }
    }
}

@Preview
@Composable
private fun PreviewAccountProfileCollections() = ScreenPreview {
    val model = AccountProfileComponent.Model(account = readers.first(), loading = false, canOpenCollections = true)
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewAccountProfile() = ScreenPreview {
    val reader = readers.first()
    val model = AccountProfileComponent.Model(
        account = reader.copy(
            fields = listOf(
                Field("Routes", """<a href="https://example.org/rides">City &amp; river rides</a>""", reader.createdAt),
            ),
        ),
        bio = "Exploring the city by bike. I share traffic-free routes and weekend rides along the river.",
        loading = false,
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewAccountProfileFeaturedTags() = ScreenPreview {
    val account = readers.first()
    val model = AccountProfileComponent.Model(
        account = account,
        bio = "Exploring the city by bike.",
        loading = false,
        canModerate = true,
        relationship = Relationship(account.id),
        featuredTags = listOf("Cycling", "CarFree", "CityRides", "WeekendAdventures"),
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileRequestSent() = ScreenPreview {
    val account = readers.first().copy(locked = true)
    val model = AccountProfileComponent.Model(
        account = account,
        loading = false,
        canModerate = true,
        relationship = Relationship(account.id, requested = true),
        familiarFollowers = readers.drop(1),
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileBlocked() = ScreenPreview {
    val account = readers.first()
    val model = AccountProfileComponent.Model(
        account = account,
        loading = false,
        canModerate = true,
        relationship = Relationship(account.id, blocking = true),
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileFollowSettings() = ScreenPreview {
    val account = readers.first()
    val model = AccountProfileComponent.Model(
        account = account,
        loading = false,
        canModerate = true,
        relationship = Relationship(
            id = account.id,
            following = true,
            followedBy = true,
            options = FollowOptions(reblogs = false, notify = true, languages = listOf("en", "fr")),
            note = "Met at the Sunday ride",
        ),
        changeFailed = true,
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileFollowError() = ScreenPreview {
    val account = readers.first()
    val model = AccountProfileComponent.Model(
        account = account,
        loading = false,
        canModerate = true,
        relationship = Relationship(account.id),
        changeFailed = true,
        familiarFailed = true,
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewAccountProfileError() = ScreenPreview {
    AccountProfileContent(AccountProfileComponentPreview(AccountProfileComponent.Model(loading = false, failed = true)))
}

@Preview
@Composable
private fun PreviewProfileMoved() = ScreenPreview {
    val model = AccountProfileComponent.Model(account = readers.first().copy(moved = readers[2]), loading = false)
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileLookupError() = ScreenPreview {
    val model = AccountProfileComponent.Model(address = "@alex@cycling.social", loading = false, failed = true)
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileFollowers() = ScreenPreview {
    val model = ReactionsComponent.Model(section = ProfileSection.FOLLOWERS, accounts = readers, loading = false, hasMore = true)
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileFollowing() = ScreenPreview {
    val model = ReactionsComponent.Model(
        section = ProfileSection.FOLLOWING, accounts = readers, loading = false, failed = true, hasMore = true,
    )
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileEndorsements() = ScreenPreview {
    val model = ReactionsComponent.Model(section = ProfileSection.ENDORSEMENTS, accounts = readers, loading = false, hasMore = true)
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileEndorsementsEmpty() = ScreenPreview {
    val model = ReactionsComponent.Model(section = ProfileSection.ENDORSEMENTS, loading = false)
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileEndorsementsError() = ScreenPreview {
    val model = ReactionsComponent.Model(section = ProfileSection.ENDORSEMENTS, loading = false, failed = true)
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileEndorsementsChangeError() = ScreenPreview {
    val model = ReactionsComponent.Model(
        section = ProfileSection.ENDORSEMENTS, accounts = readers, loading = false,
        adding = true, draft = "@sam@example.org", changeFailed = true, failedAddition = "sam@example.org",
    )
    ReactionsContent(ReactionsComponentPreview(model))
}

@Preview
@Composable
private fun PreviewProfileEndorsementsSaving() = ScreenPreview {
    val model = ReactionsComponent.Model(
        section = ProfileSection.ENDORSEMENTS, accounts = readers, loading = false, busy = true, adding = true,
    )
    ReactionsContent(ReactionsComponentPreview(model))
}

private const val RIVERSIDE_VOTES = 73L
private const val FOREST_VOTES = 27L

private fun routePoll(expired: Boolean) = StatusPreviewStubs.statusWithPollNotVoted.run {
    val question = "Which route should we take on Sunday?"
    copy(
        account = readers.first(),
        content = question,
        contentAsPlainText = question,
        text = question,
        poll = poll?.copy(
            expired = expired,
            expiresAtStr = "19.12.2026 12:30",
            emojis = emptyList(),
            options = listOf(PollOption("Riverside path", RIVERSIDE_VOTES), PollOption("Forest trail", FOREST_VOTES)),
        ),
    )
}

@Preview
@Composable
private fun PreviewStatusPoll() = ScreenPreview {
    StatusContent(StatusComponentPreview(status = routePoll(expired = false)))
}

@Preview
@Composable
private fun PreviewStatusPollRefreshing() = ScreenPreview {
    StatusContent(StatusComponentPreview(status = routePoll(expired = false), pollInProgress = true))
}

@Preview
@Composable
private fun PreviewStatusPollResults() = ScreenPreview {
    StatusContent(StatusComponentPreview(status = routePoll(expired = true)))
}

private val publicAccount = readers.first().copy(headerStatic = "", header = "", statusesCount = 1284, followingCount = 0)
private val publicPartial = AccountProfileComponent.Model(
    account = publicAccount, loading = false, canModerate = true, relationshipFailed = true, familiarFailed = true,
    bio = "Exploring the city by bike.",
)

@Preview
@Composable
private fun PreviewCandidatePublicSkeleton() = ScreenPreview {
    AccountProfileContent(AccountProfileComponentPreview(AccountProfileComponent.Model()))
}

@Preview
@Composable
private fun PreviewCandidatePublicCover() = ScreenPreview {
    val account = publicAccount.copy(headerStatic = "https://profile.invalid/cover", avatarStatic = "https://profile.invalid/avatar")
    val model = publicPartial.copy(
        account = account, relationshipFailed = false, familiarFailed = false, relationship = Relationship(account.id),
    )
    AccountProfileContent(AccountProfileComponentPreview(model))
}

@Preview
@Composable
private fun PreviewCandidatePublicPartial() = ScreenPreview {
    AccountProfileContent(AccountProfileComponentPreview(publicPartial))
}

@Preview
@Composable
private fun PreviewCandidatePublicLoading() = ScreenPreview {
    val model = publicPartial.copy(relationshipFailed = false, familiarFailed = false, relationshipBusy = true, familiarBusy = true)
    AccountProfileContent(AccountProfileComponentPreview(model))
}

private val publicMoved = publicPartial.copy(
    account = publicAccount.copy(moved = readers[2].copy(acct = "riverside@community-for-weekend-rides.example.org")),
    relationshipFailed = false, familiarFailed = false,
)
private val publicError = AccountProfileComponent.Model(
    loading = false, failed = true, address = "riverside@community-for-weekend-rides.example.org",
)

@Preview
@Composable
private fun PreviewCandidatePublicMovedRu160() = NarrowPublic(publicMoved.copy(bio = "Езжу по городу на велосипеде."))

@Preview
@Composable
private fun PreviewCandidatePublicMovedEn160() = NarrowPublic(publicMoved)

@Preview
@Composable
private fun PreviewCandidatePublicPartialRu160() = NarrowPublic(publicPartial.copy(bio = "Езжу по городу на велосипеде."))

@Preview
@Composable
private fun PreviewCandidatePublicPartialEn160() = NarrowPublic(publicPartial)

@Preview
@Composable
private fun PreviewCandidatePublicErrorRu160() = NarrowPublic(publicError)

@Preview
@Composable
private fun PreviewCandidatePublicErrorEn160() = NarrowPublic(publicError)

@Composable
private fun NarrowPublic(model: AccountProfileComponent.Model) = ScreenPreview {
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            AccountProfileContent(AccountProfileComponentPreview(model))
        }
    }
}

private val profileLinks = AccountProfileComponent.Model(
    account = publicAccount, loading = false, canModerate = true, relationship = Relationship(publicAccount.id),
    familiarFollowers = listOf(readers[1], readers.last(), readers[2], reader("Kai", "kai"), reader("Nora", "nora")),
    featuredTags = listOf("Cycling", "Film", "Café", "CarFree", "CityRides", "WeekendAdventures"),
)

@Preview
@Composable
private fun PreviewCandidateProfileLinks() = ScreenPreview {
    AccountProfileContent(AccountProfileComponentPreview(profileLinks))
}

@Preview
@Composable
private fun PreviewCandidateProfileLinksRu160() = NarrowPublic(
    profileLinks.copy(featuredTags = listOf("ВелопрогулкиПоНабережнойНаЗакате", "Кофе")),
)

@Preview
@Composable
private fun PreviewCandidateProfileLinksEn160() = NarrowPublic(
    profileLinks.copy(featuredTags = listOf("WeekendAdventuresAlongTheRiver", "Café")),
)

@Preview
@Composable
private fun PreviewCandidateProfileReaders() = SheetPreview {
    MulberryTheme {
        ProfileListBody(AccountProfileComponentPreview(profileLinks), profileLinks, ProfileList.FAMILIAR) {}
    }
}

@Preview
@Composable
private fun PreviewCandidateProfileTagsRu160() = SheetPreview {
    val model = profileLinks.copy(featuredTags = listOf("ВелопрогулкиПоНабережнойНаЗакате", "Кофе", "Город"))
    BoxWithConstraints {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / 320, 1.6f)) {
            MulberryTheme {
                ProfileListBody(AccountProfileComponentPreview(model), model, ProfileList.TAGS) {}
            }
        }
    }
}
