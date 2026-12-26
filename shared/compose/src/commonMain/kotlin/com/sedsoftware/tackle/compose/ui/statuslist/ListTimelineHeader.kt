package com.sedsoftware.tackle.compose.ui.statuslist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.list_timeline_type
import tackle.shared.compose.generated.resources.status_content_description_back

private const val HEADER_LIMIT = 0.65f

@Composable
internal fun ListTimelineHeader(title: String, onBack: () -> Unit) {
    val back = stringResource(Res.string.status_content_description_back)
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val titleLimit = maxHeight * HEADER_LIMIT
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(TackleSpacing.minimumTarget).semantics { contentDescription = back },
                ) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                // Keep Back reachable and leave space for posts even in a very short desktop window.
                ListTitle(title, Modifier.weight(1f).heightIn(max = titleLimit).verticalScroll(rememberScrollState()))
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun ListTitle(title: String, modifier: Modifier = Modifier) {
    val type = stringResource(Res.string.list_timeline_type)
    val titleStyle = MaterialTheme.typography.titleLarge
    val typeStyle = MaterialTheme.typography.bodySmall
    val measure = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val width = Constraints(maxWidth = constraints.maxWidth)
        val name = measure.measure(title, titleStyle, constraints = width)
        val label = measure.measure(type, typeStyle, constraints = width)
        val budget = with(LocalDensity.current) { 48.dp.roundToPx() }
        val showType = fitsListSubtitle(name.lineCount, label.lineCount, name.size.height + label.size.height, budget)
        Column(Modifier.fillMaxWidth()) {
            if (showType) {
                Text(
                    type, Modifier.fillMaxWidth().testTag("list.subtitle").clearAndSetSemantics {}, style = typeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                title,
                Modifier.fillMaxWidth().semantics {
                    heading()
                    contentDescription = "$type, $title"
                },
                style = titleStyle,
            )
        }
    }
}

internal fun fitsListSubtitle(nameLines: Int, labelLines: Int, combinedHeight: Int, budget: Int): Boolean =
    nameLines == 1 && labelLines == 1 && combinedHeight <= budget
