package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.StatusCount
import com.sedsoftware.tackle.compose.designsystem.control.TackleStatusButton
import com.sedsoftware.tackle.compose.designsystem.control.statusCountStyle
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggle
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.main.StatusComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_action_reply
import tackle.shared.compose.generated.resources.status_action_share
import tackle.shared.compose.generated.resources.status_count_decimal
import tackle.shared.compose.generated.resources.status_count_million
import tackle.shared.compose.generated.resources.status_count_thousand

private const val COUNTED_ACTIONS = 3
private const val THOUSAND = 1_000L
private const val MILLION = 1_000_000L
private const val TENTHS = 10L
private const val MILLION_THRESHOLD = MILLION - THOUSAND / TENTHS / 2

internal class CountFormat(val decimal: String, val thousand: String, val million: String) {
    fun compact(value: Long): String {
        if (value <= 0) return ""
        if (value < THOUSAND) return value.toString()
        val useMillions = value >= MILLION_THRESHOLD
        val step = (if (useMillions) MILLION else THOUSAND) / TENTHS
        // Round the remainder separately so even Long.MAX_VALUE stays in range.
        val rounded = value / step + if (value % step >= step / 2) 1 else 0
        val fraction = rounded % TENTHS
        val digits = if (fraction == 0L) "" else "$decimal$fraction"
        return "${rounded / TENTHS}$digits" + if (useMillions) million else thousand
    }
}

@Composable
internal fun StatusActionsRow(
    model: StatusComponent.Model,
    onReply: () -> Unit,
    onBoost: () -> Unit,
    onFavourite: () -> Unit,
    onShare: () -> Unit,
    showExtendedInfo: Boolean,
    menu: @Composable () -> Unit,
) {
    val status = model.status
    val format = CountFormat(
        stringResource(Res.string.status_count_decimal),
        stringResource(Res.string.status_count_thousand),
        stringResource(Res.string.status_count_million),
    )
    val measurer = rememberTextMeasurer()
    val style = statusCountStyle()
    val density = LocalDensity.current
    val target = TackleSpacing.minimumTarget
    val fixedWidth = with(density) { 2 * target.roundToPx() }
    val inlineSpace = with(density) {
        val gap = TackleSpacing.step.roundToPx()
        20.dp.roundToPx() + gap + 2 * gap // icon, label gap and both insets
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Equal slots keep the click boundaries stable when a count changes.
        val cell = (constraints.maxWidth - fixedWidth) / COUNTED_ACTIONS
        val counts = listOf(status.repliesCount, status.reblogsCount, status.favouritesCount).map { value ->
            val exact = value.takeIf { it > 0 }?.toString()
            val text = if (showExtendedInfo && value > 0) value.toString() else format.compact(value.toLong())
            val width = if (text.isEmpty()) 0 else measurer.measure(text, style).size.width
            val visible = if (width > cell && text.lastOrNull()?.isLetter() == true) {
                text.dropLast(1) + "\n" + text.last()
            } else {
                text
            }
            // Skia can round the intrinsic text width down to the previous pixel.
            val measured = if (width == 0) 0 else width + 1
            StatusCount(exact, visible, with(density) { measured.toDp() }) to measured
        }
        val stacked = counts.any { (_, width) -> width > 0 && width + inlineSpace > cell }
        val boost = PostToggle.BOOST
        val favourite = PostToggle.FAVOURITE
        Row(Modifier.fillMaxWidth()) {
            TackleStatusButton(
                AtlasIcon.STATUS_REPLY, stringResource(Res.string.status_action_reply), onReply,
                Modifier.weight(1f), counts[0].first, stacked,
            )
            TackleStatusButton(
                if (status.reblogged) boost.active else boost.normal,
                stringResource(if (status.reblogged) boost.remove else boost.add),
                onBoost, Modifier.weight(1f), counts[1].first, stacked, status.reblogged, model.reblogAvailable,
            )
            TackleStatusButton(
                if (status.favourited) favourite.active else favourite.normal,
                stringResource(if (status.favourited) favourite.remove else favourite.add),
                onFavourite, Modifier.weight(1f), counts[2].first, stacked, status.favourited,
            )
            TackleStatusButton(AtlasIcon.STATUS_SHARE, stringResource(Res.string.status_action_share), onShare, Modifier.width(target))
            Box(Modifier.width(target)) { menu() }
        }
    }
}
