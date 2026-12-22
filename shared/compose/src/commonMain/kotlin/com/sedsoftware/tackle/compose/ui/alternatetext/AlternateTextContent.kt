package com.sedsoftware.tackle.compose.ui.alternatetext

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.AlternateText
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_alt_photo
import tackle.shared.compose.generated.resources.status_image_alt_header

@Composable
internal fun AlternateTextContent(
    text: String,
    modifier: Modifier = Modifier,
) {
    AlternateTextContent(AlternateText(text), modifier)
}

@Composable
internal fun AlternateTextContent(
    alternateText: AlternateText,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(all = 16.dp)
    ) {
        Text(
            text = stringResource(resource = Res.string.status_image_alt_header),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        alternateText.descriptions.forEach { description ->
            if (alternateText.source == AlternateText.Source.MOSAIC) {
                description.number?.let { number ->
                    Text(stringResource(Res.string.status_alt_photo, number), style = MaterialTheme.typography.labelLarge)
                }
            }
            Text(
                text = description.text,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}
