package com.sedsoftware.tackle.compose.ui.editor.child.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenDefaults
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.editor.child.details.content.AttachedImageFocusSelector
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_attachment_alternate_text
import tackle.shared.compose.generated.resources.editor_attachment_alternate_text_description
import tackle.shared.compose.generated.resources.editor_attachment_focus
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.editor_attachment_load_failed
import tackle.shared.compose.generated.resources.editor_attachment_reset_focus
import tackle.shared.compose.generated.resources.editor_done

@Composable
internal fun EditorAttachmentDetailsContent(
    component: EditorAttachmentDetailsComponent,
    modifier: Modifier = Modifier,
) {
    val model: EditorAttachmentDetailsComponent.Model by component.model.subscribeAsState()

    TackleScreenTemplate(
        titleResource = null,
        navigationIcon = Res.drawable.editor_back,
        onNavigationClick = component::onBackButtonClick,
        colors = TackleScreenDefaults.colors(
            headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        actions = {
            AnimatedVisibility(
                visible = model.loading,
                enter = scaleIn() + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(size = 32.dp),
                )
            }

            Spacer(modifier = Modifier.width(width = 8.dp))

            TackleAppBarButton(
                iconRes = Res.drawable.editor_done,
                contentDescriptionRes = Res.string.edit_save,
                onClick = component::onUpdateButtonClick,
                enabled = model.dataChanged,
            )
        },
        modifier = modifier,
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (model.loadFailed) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(Res.string.editor_attachment_load_failed),
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                        TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetryClick)
                    }
                }
                return@LazyColumn
            }

            item {
                Text(
                    text = stringResource(resource = Res.string.editor_attachment_alternate_text_description),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 32.dp)
                )
            }

            item {
                TackleTextField(
                    value = model.description,
                    enabled = !model.loading,
                    onValueChange = component::onAttachmentDescriptionInput,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    placeholder = {
                        Text(
                            text = stringResource(resource = Res.string.editor_attachment_alternate_text),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth()
                )
            }

            item {
                if (model.url.isNotBlank() && (model.type == MediaAttachmentType.IMAGE || model.type == MediaAttachmentType.VIDEO)) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(resource = Res.string.editor_attachment_focus),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                        )

                        AttachedImageFocusSelector(
                            url = model.url,
                            focus = model.focus,
                            imageParams = model.params,
                            enabled = !model.loading,
                            onFocusChange = component::onAttachmentFocusInput,
                            modifier = Modifier.padding(all = 16.dp)
                        )

                        TextButton(
                            onClick = { component.onAttachmentFocusInput(0f, 0f) },
                            enabled = !model.loading && model.focus != (0f to 0f),
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(stringResource(Res.string.editor_attachment_reset_focus))
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun EditorAttachmentDetailsContentPreviewLight() {
    TackleScreenPreview {
        EditorAttachmentDetailsPreviewContent()
    }
}

@Preview
@Composable
private fun EditorAttachmentDetailsContentPreviewSending() {
    TackleScreenPreview {
        EditorAttachmentDetailsPreviewContent(
            description = "Context description",
            sending = true,
        )
    }
}

@Preview
@Composable
private fun EditorAttachmentDetailsContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        EditorAttachmentDetailsPreviewContent()
    }
}

@Composable
private fun EditorAttachmentDetailsPreviewContent(
    description: String = "",
    updatingAvailable: Boolean = true,
    sending: Boolean = false,
) {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(
            description = description,
            updatingAvailable = updatingAvailable,
            sending = sending,
        )
    )
}
