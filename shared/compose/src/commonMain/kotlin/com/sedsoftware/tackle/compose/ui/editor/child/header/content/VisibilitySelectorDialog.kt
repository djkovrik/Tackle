package com.sedsoftware.tackle.compose.ui.editor.child.header.content

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sedsoftware.tackle.compose.extension.getDescription
import com.sedsoftware.tackle.compose.extension.getIcon
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel

@Composable
internal fun VisibilitySelectorDialog(
    modifier: Modifier = Modifier,
    replyVisibility: StatusVisibility? = null,
    quoteVisibility: StatusVisibility? = null,
    onDismissRequest: () -> Unit = {},
    onConfirmation: (StatusVisibility) -> Unit = {},
) {
    Dialog(onDismissRequest = { onDismissRequest() }) {
        VisibilitySelectorDialogContent(
            modifier = modifier,
            replyVisibility = replyVisibility,
            quoteVisibility = quoteVisibility,
            onDismissRequest = onDismissRequest,
            onConfirmation = onConfirmation,
        )
    }
}

@Composable
private fun VisibilitySelectorDialogContent(
    modifier: Modifier = Modifier,
    replyVisibility: StatusVisibility? = null,
    quoteVisibility: StatusVisibility? = null,
    onDismissRequest: () -> Unit = {},
    onConfirmation: (StatusVisibility) -> Unit = {},
) {
    Card(
        modifier = modifier.padding(all = 16.dp),
        shape = MaterialTheme.shapes.small,
    ) {
        Column(
            horizontalAlignment = Alignment.End,
        ) {
            LazyColumn(
                modifier = Modifier
                    .wrapContentWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val widest = replyVisibility ?: if (quoteVisibility == StatusVisibility.PRIVATE) {
                    StatusVisibility.PRIVATE
                } else {
                    StatusVisibility.PUBLIC
                }
                val narrowest = if (quoteVisibility != null) StatusVisibility.PRIVATE else StatusVisibility.DIRECT
                StatusVisibility.entries.forEach { visibility ->
                    if (visibility in widest..narrowest) {
                        item(key = visibility.name) {
                            VisibilitySelectorItem(
                                iconRes = visibility.getIcon(),
                                textRes = visibility.getTitle(),
                                descriptionRes = visibility.getDescription(),
                                onClick = { onConfirmation.invoke(visibility) }
                            )

                            if (visibility != narrowest) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    modifier = Modifier.padding(start = 32.dp),
                                    color = MaterialTheme.colorScheme.secondary.copy(
                                        alpha = 0.5f,
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(resource = Res.string.common_cancel),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .padding(all = 16.dp)
                    .clickable(onClick = onDismissRequest)
            )
        }
    }
}

@Preview
@Composable
private fun VisibilitySelectorDialogContentPreviewLight() {
    TackleScreenPreview {
        VisibilitySelectorDialogContent()
    }
}

@Preview
@Composable
private fun VisibilitySelectorDialogContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        VisibilitySelectorDialogContent()
    }
}
