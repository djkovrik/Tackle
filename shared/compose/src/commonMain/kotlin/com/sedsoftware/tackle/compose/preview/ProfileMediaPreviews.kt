@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.profile.EditorFocus
import com.sedsoftware.tackle.compose.ui.profile.PhotoPanel
import com.sedsoftware.tackle.compose.ui.profile.PhotoStage
import com.sedsoftware.tackle.compose.ui.profile.ProfileDiscovery
import com.sedsoftware.tackle.compose.ui.profile.ProfileFields
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.integration.ProfileEditorComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
private fun NarrowProfile(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density, content = content)
    }
}

// The same landscape makes it easy to compare both crops without file or network access.
private fun landscape(): ImageBitmap = ImageBitmap(900, 480).also {
    val canvas = Canvas(it)
    canvas.drawRect(Rect(0f, 0f, 900f, 480f), Paint().apply { color = Color(0xFFF6B596) })
    canvas.drawCircle(Offset(500f, 195f), 82f, Paint().apply { color = Color(0xFFFFE8AD) })
    canvas.drawOval(Rect(-180f, 206f, 660f, 770f), Paint().apply { color = Color(0xFF965773) })
    canvas.drawOval(Rect(235f, 242f, 1120f, 825f), Paint().apply { color = Color(0xFF46365B) })
}

@Composable
private fun SelectedPhoto(image: ProfileImage, stage: PhotoStage) = NarrowProfile {
    SheetPreview {
        MulberryTheme {
            PhotoPanel(
                image, stage, canDelete = true, replacing = true,
                bitmap = if (stage == PhotoStage.Preview) remember { landscape() } else null,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateProfileAvatarRu160() = SelectedPhoto(ProfileImage.AVATAR, PhotoStage.Preview)

@Preview
@Composable
private fun PreviewCandidateProfileHeaderEn160() = SelectedPhoto(ProfileImage.HEADER, PhotoStage.Preview)

@Preview
@Composable
private fun PreviewCandidateProfilePhotoErrorRu160() = SelectedPhoto(ProfileImage.HEADER, PhotoStage.Error)

@Preview
@Composable
private fun PreviewCandidateProfilePhotoDeleteEn160() = NarrowProfile {
    ScreenPreview {
        MulberryTheme {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)).padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(shape = MaterialTheme.shapes.extraLarge) {
                    PhotoPanel(ProfileImage.AVATAR, PhotoStage.Delete, canDelete = true, replacing = true)
                }
            }
        }
    }
}

private val links = listOf(
    ProfileField("Site", "https://example.org"),
    ProfileField("Site", "https://example.org/cycling/rides/2026/routes/long-distance/alpine-passes"),
    ProfileField("City", "York"),
    ProfileField("Club", "North"),
    ProfileField("Bike", "Gravel"),
)

@Composable
private fun FieldsPreview(fields: List<ProfileField>, expanded: Int? = null) = ScreenPreview {
    MulberryTheme {
        Surface(Modifier.fillMaxSize()) {
            Box(
                Modifier.verticalScroll(rememberScrollState())
                    .padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
            ) {
                val state = Model(open = true, profile = EditableProfile(fields = fields), maxFields = 4)
                ProfileFields(
                    remember { ProfileEditorComponentPreview(state) }, state, remember { EditorFocus() },
                    initiallyExpanded = expanded,
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateProfileFieldsEmpty() = FieldsPreview(emptyList())

@Preview
@Composable
private fun PreviewCandidateProfileFieldsOverLimit() = FieldsPreview(links)

@Preview
@Composable
private fun PreviewCandidateProfileFieldsRu160() = NarrowProfile { FieldsPreview(links) }

@Preview
@Composable
private fun PreviewCandidateProfileFieldsEn160() = NarrowProfile { FieldsPreview(links.take(3), expanded = 1) }

@Preview
@Composable
private fun PreviewCandidateProfileFieldAddRu160() = NarrowProfile { FieldsPreview(listOf(ProfileField()), expanded = 0) }

@Composable
private fun DiscoveryPreview(value: Boolean?, collections: Boolean, original: Boolean? = value, support: Boolean? = true) =
    NarrowProfile {
        ScreenPreview {
            MulberryTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge)) {
                        val model = Model(
                            open = true, profile = EditableProfile(discoverable = value),
                            supportsDiscovery = support, supportsCollections = collections,
                            originalDiscovery = original, dirty = original != value,
                        )
                        ProfileDiscovery(model, remember { EditorFocus() }) {}
                    }
                }
            }
        }
    }

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryUnknownRu160() = DiscoveryPreview(null, collections = true)

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryUnknownEn160() = DiscoveryPreview(null, collections = true)

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryOnRu160() = DiscoveryPreview(true, collections = true, original = null)

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryOffEn160() = DiscoveryPreview(false, collections = false, original = true)

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryUnavailableRu160() = DiscoveryPreview(null, collections = false, support = null)

@Preview
@Composable
private fun PreviewCandidateProfileDiscoveryUnsupportedEn160() = DiscoveryPreview(false, collections = false, support = false)
