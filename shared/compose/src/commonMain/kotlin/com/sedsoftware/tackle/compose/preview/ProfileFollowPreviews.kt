package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MenuWidth
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.AccountProfileContent
import com.sedsoftware.tackle.compose.ui.reactions.DetailBody
import com.sedsoftware.tackle.compose.ui.reactions.FollowConfirmation
import com.sedsoftware.tackle.compose.ui.reactions.FollowSettingsBody
import com.sedsoftware.tackle.compose.ui.reactions.followCommands
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.DetailPage
import com.sedsoftware.tackle.root.FollowSettings
import com.sedsoftware.tackle.root.ProfileDetail
import com.sedsoftware.tackle.root.integration.AccountProfileComponentPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.social_following
import tackle.shared.compose.generated.resources.social_pending

private const val FOLLOW_WIDTH = 320f
private const val FOLLOW_SCALE = 1.6f
private const val FOLLOW_SCRIM = 0.32f
private val author = readers.first().copy(
    headerStatic = "", header = "", locked = false, acct = "alex.rivera@community-for-weekend-rides.example.org",
)
private val savedOptions = FollowOptions(reblogs = false, notify = true, languages = listOf("ru", "zz"))
private val incoming = Relationship(author.id, followedBy = true)
private val pending = incoming.copy(requested = true)
private val activeFollow = incoming.copy(following = true, options = savedOptions)
private val profile = Model(account = author, address = author.acct, loading = false, canModerate = true)

@Preview
@Composable
private fun PreviewCandidateFollowOpen() = FollowSample(incoming, narrow = false)

@Preview
@Composable
private fun PreviewCandidateFollowPrivateRu160() = FollowSample(incoming, locked = true)

@Preview
@Composable
private fun PreviewCandidateFollowRemoteEn160() = FollowSample(pending)

@Preview
@Composable
private fun PreviewCandidateFollowActiveRu160() = FollowSample(activeFollow)

@Preview
@Composable
private fun PreviewCandidateFollowActiveEn160() = FollowSample(activeFollow)

@Preview
@Composable
private fun PreviewCandidateFollowMenuRu160() = FollowSample(activeFollow) {
    MenuRows(
        stringResource(Res.string.social_following), listOf(followCommands(true, {}, {})),
        MenuPresentation.Sheet, {}, {}, focusFirst = false,
    )
}

@Preview
@Composable
private fun PreviewCandidateFollowDropdownEn160() = FollowSample(pending, dropdown = true) {
    MenuRows(
        stringResource(Res.string.social_pending), listOf(followCommands(false, {}, {})),
        MenuPresentation.Dropdown, {}, {}, focusFirst = false,
    )
}

@Preview
@Composable
private fun PreviewCandidateFollowWithdrawRu160() = FollowSample(pending, dialog = true) {
    FollowConfirmation("@${author.acct}", false, {}, {})
}

@Preview
@Composable
private fun PreviewCandidateFollowUnfollowEn160() = FollowSample(activeFollow, dialog = true) {
    FollowConfirmation("@${author.acct}", true, {}, {})
}

@Preview
@Composable
private fun PreviewCandidateFollowSettingsRu160() = FollowSample(activeFollow) {
    FollowSettingsBody(settingsModel(ru = true))
}

@Preview
@Composable
private fun PreviewCandidateFollowAllEn160() = FollowSample(activeFollow, dialog = true) {
    FollowSettingsBody(settingsModel(all = true))
}

@Preview
@Composable
private fun PreviewCandidateFollowFailedRu160() = FollowSample(activeFollow) {
    FollowSettingsBody(settingsModel(ru = true, all = true, failed = true))
}

@Preview
@Composable
private fun PreviewCandidateFollowCheck() = FollowSample(activeFollow, narrow = false, dialog = true) {
    FollowSettingsBody(settingsModel(all = true, failed = true, checking = true))
}

@Preview
@Composable
private fun PreviewCandidateFollowDiscardEn160() = FollowSample(activeFollow, dialog = true) {
    FollowSettingsBody(settingsModel(all = true), discarding = true)
}

@Preview
@Composable
private fun PreviewCandidateFollowLanguagesRu160() = FollowSample(activeFollow) {
    FollowSettingsBody(settingsModel(ru = true), picking = true)
}

@Preview
@Composable
private fun PreviewCandidateFollowCodeEn160() = FollowSample(activeFollow, dialog = true) {
    FollowSettingsBody(settingsModel(), picking = true, initialQuery = "zz")
}

@Preview
@Composable
private fun PreviewCandidateFollowKeyboardRu160() = FollowSample(activeFollow) {
    Box(Modifier.heightIn(max = 388.dp)) {
        FollowSettingsBody(settingsModel(ru = true), picking = true, initialQuery = "нем")
    }
}

@Preview
@Composable
private fun PreviewCandidateFollowEmptyEn160() = FollowSample(activeFollow) {
    FollowSettingsBody(settingsModel(), picking = true, initialQuery = "zzz")
}

private fun settingsModel(ru: Boolean = false, all: Boolean = false, failed: Boolean = false, checking: Boolean = false) =
    profile.copy(
        relationship = activeFollow,
        followSettings = FollowSettings(
            original = savedOptions,
            draft = if (all) savedOptions.copy(reblogs = true, languages = emptyList()) else savedOptions,
            failed = failed,
            checking = checking,
            locales = listOf(
                AppLocale(if (ru) "Английский" else "English", "en"),
                AppLocale(if (ru) "Немецкий" else "German", "de"),
                AppLocale(if (ru) "Русский" else "Russian", "ru"),
                AppLocale(if (ru) "Шотландский гэльский" else "Scottish Gaelic", "gd"),
            ),
        ),
    )

// Render settled popup and sheet content inline, since Paparazzi captures only the host window.
@Composable
private fun FollowSample(
    relationship: Relationship,
    locked: Boolean = false,
    narrow: Boolean = true,
    dialog: Boolean = false,
    dropdown: Boolean = false,
    overlay: (@Composable () -> Unit)? = null,
) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth / FOLLOW_WIDTH, FOLLOW_SCALE) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            val model = profile.copy(account = author.copy(locked = locked), relationship = relationship)
            AccountProfileContent(AccountProfileComponentPreview(model))
            if (overlay != null) MulberryTheme {
                FollowOverlay(dialog, dropdown, overlay)
            }
        }
    }
}

@Composable
private fun FollowOverlay(dialog: Boolean, dropdown: Boolean, content: @Composable () -> Unit) {
    val latest = androidx.compose.runtime.rememberUpdatedState(content)
    val body = androidx.compose.runtime.remember { androidx.compose.runtime.movableContentOf { latest.value() } }
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = FOLLOW_SCRIM)
    Box(Modifier.fillMaxSize().then(if (dropdown) Modifier else Modifier.background(scrim))) {
        when {
            dropdown -> Surface(
                Modifier.align(Alignment.TopEnd).padding(top = 156.dp, end = 12.dp).width(MenuWidth),
                shape = TackleShapes.media, shadowElevation = 4.dp,
            ) { Box(Modifier.padding(vertical = 8.dp)) { body() } }
            dialog -> Surface(
                Modifier.align(Alignment.Center).padding(horizontal = 12.dp).widthIn(max = 420.dp),
                shape = MaterialTheme.shapes.extraLarge,
            ) { body() }
            else -> Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shape = TackleShapes.sheet) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MenuHandle()
                    body()
                }
            }
        }
    }
}

private val privateNote = Relationship(author.id, note = "Met at the Sunday ride")

@Preview
@Composable
private fun PreviewCandidateNoteHiddenRu160() = FollowSample(privateNote)

@Preview
@Composable
private fun PreviewCandidateNoteHiddenEn160() = FollowSample(privateNote)

@Preview
@Composable
private fun PreviewCandidateNoteSheetRu160() = DetailSample(privateNote, ProfileDetail(DetailPage.NOTE, "Встретились в парке"))

@Preview
@Composable
private fun PreviewCandidateNoteDialogEn160() = DetailSample(privateNote, ProfileDetail(DetailPage.NOTE, privateNote.note), dialog = true)

@Preview
@Composable
private fun PreviewCandidateNoteErrorRu160() = DetailSample(privateNote, ProfileDetail(DetailPage.NOTE, "Поездка", failed = true))

@Preview
@Composable
private fun PreviewCandidateNoteDeleteEn160() = DetailSample(privateNote, ProfileDetail(DetailPage.DELETE), dialog = true)

@Preview
@Composable
private fun PreviewCandidateNoteDiscardRu160() = DetailSample(privateNote, ProfileDetail(DetailPage.DISCARD))

@Preview
@Composable
private fun PreviewCandidateFollowerMutualRu160() = DetailSample(activeFollow, ProfileDetail(DetailPage.REMOVE), dialog = true)

@Preview
@Composable
private fun PreviewCandidateFollowerMutualEn160() = DetailSample(activeFollow, ProfileDetail(DetailPage.REMOVE), dialog = true)

@Preview
@Composable
private fun PreviewCandidateFollowerErrorEn160() = DetailSample(incoming, ProfileDetail(DetailPage.REMOVE, failed = true), dialog = true)

@Composable
private fun DetailSample(relation: Relationship, form: ProfileDetail, dialog: Boolean = false) = FollowSample(relation, dialog = dialog) {
    val model = profile.copy(relationship = relation, detail = form)
    DetailBody(AccountProfileComponentPreview(model), model, interactive = false)
}
