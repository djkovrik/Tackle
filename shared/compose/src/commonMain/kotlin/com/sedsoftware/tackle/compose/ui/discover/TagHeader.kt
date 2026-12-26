package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonPadding
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonStyle
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.week
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.discovery_following
import tackle.shared.compose.generated.resources.discovery_not_following
import tackle.shared.compose.generated.resources.discovery_save_error
import tackle.shared.compose.generated.resources.discovery_tag_error
import tackle.shared.compose.generated.resources.social_follow
import tackle.shared.compose.generated.resources.social_unfollow
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun TagHeader(component: DiscoveryComponent, name: String, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    val tag = model.tag
    val title = "#" + name.removePrefix("#")
    val summary = tag?.week()?.summary()
    val follow = stringResource(Res.string.social_follow)
    val unfollow = stringResource(Res.string.social_unfollow)
    val titleStyle = MaterialTheme.typography.titleMedium
    val statsStyle = MaterialTheme.typography.bodySmall
    val actionStyle = compactButtonStyle()
    val measure = rememberTextMeasurer()
    fun width(text: String, style: TextStyle) = measure.measure(text, style, softWrap = false).size.width
    val textWidth = maxOf(width(title, titleStyle), summary?.let { width(it, statsStyle) } ?: 0)
    val labelWidth = maxOf(width(follow, actionStyle), width(unfollow, actionStyle))
    val back = stringResource(Res.string.status_content_description_back)
    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding()) {
        val density = LocalDensity.current
        val target = TackleSpacing.minimumTarget
        val button = with(density) { maxOf(target.roundToPx(), labelWidth + 2 * compactButtonPadding.roundToPx()) }
        val compact = with(density) {
            tag != null && target.roundToPx() + textWidth + button + 2 * 4.dp.roundToPx() + 8.dp.roundToPx() <= constraints.maxWidth
        }
        val stack = with(density) {
            summary != null && constraints.maxWidth - button - 32.dp.roundToPx() < statsStyle.fontSize.toPx() * MIN_EM
        }
        val action: @Composable () -> Unit = {
            if (tag != null) {
                TagAction(tag.following, model.busy, follow, unfollow, Modifier.width(with(density) { button.toDp() })) {
                    component.onSetFollowing(!tag.following)
                }
            }
        }
        val stats: @Composable (Modifier) -> Unit = { modifier ->
            if (summary != null) Text(summary, modifier, style = statsStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Let unusually long names scroll without pushing the timeline out of a short window.
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxHeight * HEADER_LIMIT).verticalScroll(rememberScrollState())
                .testTag(if (compact) "tag.compact" else "tag.expanded"),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(end = 8.dp).heightIn(min = if (compact) 64.dp else 56.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(target).semantics { contentDescription = back }) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = titleStyle)
                    if (compact) stats(Modifier)
                }
                if (compact) action()
            }
            if (!compact && tag != null) {
                val lower = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp)
                if (stack) {
                    Column(lower, horizontalAlignment = Alignment.End) {
                        stats(Modifier.fillMaxWidth())
                        action()
                    }
                } else {
                    Row(
                        lower, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        stats(Modifier.weight(1f))
                        action()
                    }
                }
            }
            if (model.busy && tag == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            model.feedback?.let { TagFailure(it, component::onRetry) }
            HorizontalDivider()
        }
    }
}

private const val HEADER_LIMIT = 0.65f
private const val MIN_EM = 6

@Composable
private fun TagFailure(feedback: Feedback, retry: () -> Unit) {
    MulberryPageFailure(
        stringResource(if (feedback == Feedback.SAVE_FAILED) Res.string.discovery_save_error else Res.string.discovery_tag_error),
        MessageAction(stringResource(Res.string.common_retry), retry),
    )
}

@Composable
private fun TagAction(
    following: Boolean, busy: Boolean, follow: String, unfollow: String, modifier: Modifier = Modifier, toggle: () -> Unit,
) {
    val state = stringResource(if (following) Res.string.discovery_following else Res.string.discovery_not_following)
    MulberryButton(
        text = if (following) unfollow else follow,
        onClick = toggle,
        size = ButtonSize.Compact, loading = busy,
        priority = if (following) ButtonPriority.Secondary else ButtonPriority.Primary,
        modifier = modifier.semantics { stateDescription = state },
    )
}
