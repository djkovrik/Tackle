package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.rootSnackbarModifier
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_error_no_internet
import tackle.shared.compose.generated.resources.common_error_schedule_date

@Preview
@Composable
private fun PreviewSnackbarOffline() = SnackbarPreview(Res.string.common_error_no_internet)

@Preview
@Composable
private fun PreviewSnackbarScheduleError() = SnackbarPreview(Res.string.common_error_schedule_date)

@Composable
private fun SnackbarPreview(message: StringResource) = ScreenPreview {
    Scaffold { paddingValues ->
        Box(Modifier.fillMaxSize()) {
            EditorContent(
                EditorComponentPreview(
                    nickname = "tackle",
                    domain = "mastodon.social",
                    selectedLocale = AppLocale("English", "en"),
                    statusText = "Sunset at the lake",
                    statusCharactersLeft = 482,
                )
            )
            // Render the settled snackbar without the host's entrance animation or timeout.
            MulberryTheme {
                MulberryMessage(stringResource(message), MessageKind.Error, rootSnackbarModifier(paddingValues))
            }
        }
    }
}
