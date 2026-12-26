package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceMark
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.utils.TackleRegex
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_poll_active_till
import tackle.shared.compose.generated.resources.status_poll_button
import tackle.shared.compose.generated.resources.status_poll_completed
import tackle.shared.compose.generated.resources.status_poll_failed
import tackle.shared.compose.generated.resources.status_poll_unknown
import tackle.shared.compose.generated.resources.status_poll_hidden
import tackle.shared.compose.generated.resources.status_poll_own
import tackle.shared.compose.generated.resources.status_poll_refresh
import tackle.shared.compose.generated.resources.status_poll_voters
import tackle.shared.compose.generated.resources.status_poll_votes
import kotlin.math.roundToInt

@Composable
internal fun StatusPoll(
    poll: Poll,
    translation: Translation?,
    onSelect: (Int, Boolean) -> Unit,
    onVote: () -> Unit,
    onRefresh: () -> Unit,
    inProgress: Boolean,
    modifier: Modifier = Modifier,
    submitting: Boolean = false,
    failed: Boolean = false,
    component: StatusComponent? = null,
    inlinedContent: @Composable (String) -> Unit = {},
) {
    val translated = translation?.poll?.takeIf { it.id == poll.id && it.options.size == poll.options.size }
    val inline = remember(poll.emojis, inlinedContent) {
        poll.emojis.associate { emoji ->
            ":${emoji.shortcode}:" to InlineTextContent(
                Placeholder(1.em, 1.em, PlaceholderVerticalAlign.Center),
            ) { inlinedContent(emoji.staticUrl) }
        }
    }
    val displayed = rememberDeadline(poll)
    val voting = !displayed.voted && !displayed.isClosed
    val busy = inProgress || submitting
    val fill = rememberVoteFill(component, displayed, submitting, busy || failed)
    Column(modifier.fillMaxWidth().padding(top = TackleSpacing.postBlock)) {
        Column(
            modifier = if (voting && !poll.multiple) Modifier.selectableGroup() else Modifier,
            verticalArrangement = Arrangement.spacedBy(if (voting) 0.dp else TackleSpacing.step),
        ) {
            poll.options.forEachIndexed { index, option ->
                val title = translated?.options?.get(index)?.title?.takeIf { it.isNotBlank() } ?: option.title
                val chosen = index in poll.ownVotes
                if (voting) {
                    PollChoice(title, inline, poll.multiple, chosen, poll.canSelect && !busy) {
                        onSelect(index, poll.multiple)
                    }
                } else {
                    PollResult(
                        title = title,
                        inline = inline,
                        own = chosen && poll.voted,
                        count = option.votesCount?.takeUnless { poll.resultsHidden },
                        share = displayed.share(option),
                        modifier = fill,
                    )
                }
            }
        }
        PollDetails(displayed, failed)
        PollActions(poll, voting, busy, submitting, onVote, onRefresh)
    }
}

@Composable
private fun rememberVoteFill(component: StatusComponent?, poll: Poll, submitting: Boolean, blocked: Boolean): Modifier {
    if (component == null || reduceMotion() || poll.isClosed) return Modifier

    // Keep the signal across the parent replacing its child with the confirmed snapshot.
    // A visitor arriving during an existing request must not inherit the original tap.
    var confirmed by remember(component.sourceRowId, poll.id) { mutableStateOf<Poll?>(null) }
    var eligible by remember(component, poll.id) { mutableStateOf(!submitting && !poll.voted) }
    if (!eligible && !submitting && !poll.voted) {
        androidx.compose.runtime.SideEffect { eligible = true }
    }
    if (eligible && !poll.voted) {
        DisposableEffect(component, poll.id) {
            val subscription = component.observeVote { confirmed = it }
            onDispose { subscription.cancel() }
        }
    }
    if (confirmed == null) return Modifier
    val animate = !blocked && confirmed == poll && poll.voted && !poll.resultsHidden
    val progress = remember { Animatable(0f) }
    LaunchedEffect(animate) {
        if (animate) progress.animateTo(1f, tween(RESULT_MILLIS, easing = MotionEasing))
        confirmed = null
    }

    return if (!animate) Modifier else Modifier.drawWithContent {
        val width = size.width * progress.value
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
        clipRect(left = left, right = left + width) { this@drawWithContent.drawContent() }
    }
}

// Wake once at expiry even when no new timeline or poll response arrives.
@Composable
private fun rememberDeadline(poll: Poll): Poll {
    val deadline = poll.expiresAtEpochMillis
    var elapsed by remember(poll.id, deadline) { mutableStateOf(false) }
    if (deadline != null && !poll.expired) {
        LaunchedEffect(poll.id, deadline) {
            delay(deadline - Clock.System.now().toEpochMilliseconds())
            elapsed = true
        }
    }
    return if (elapsed) poll.copy(expired = true) else poll
}

// The label has no gesture recognizer. The entire row, including inline emoji, belongs to one control.
@Composable
private fun PollLabel(title: String, inline: Map<String, InlineTextContent>, own: Boolean, modifier: Modifier = Modifier) {
    val text = remember(title, inline) {
        buildAnnotatedString {
            var start = 0
            TackleRegex.emoji.findAll(title).filter { it.value in inline }.forEach {
                append(title.substring(start, it.range.first))
                appendInlineContent(it.value, it.value)
                start = it.range.last + 1
            }
            append(title.substring(start))
        }
    }
    Text(
        text = text,
        inlineContent = inline,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (own) FontWeight.SemiBold else FontWeight.Normal,
    )
}

@Composable
private fun PollChoice(
    title: String,
    inline: Map<String, InlineTextContent>,
    multiple: Boolean,
    chosen: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val activate: () -> Unit = { if (enabled && (multiple || !chosen)) onSelect() }
    val ripple = rememberActionRipple()
    val action = if (multiple) {
        Modifier.toggleable(chosen, ripple.source, null, enabled, Role.Checkbox) { activate() }
    } else {
        Modifier.selectable(chosen, ripple.source, null, enabled, Role.RadioButton, activate)
    }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth().clip(TackleShapes.control)
            .onFocusChanged { focused = it.isFocused }
            .pollSpace(enabled, activate).then(action).tackleActionSize()
            .alpha(if (enabled) 1f else DISABLED_OPACITY).padding(vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                .border(if (focused) 2.dp else 1.dp, if (focused || chosen) colors.primary else colors.outlineVariant, TackleShapes.control)
                .then(ripple.indication(TackleShapes.control)).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ChoiceMark(if (multiple) ChoiceKind.Checkbox else ChoiceKind.Radio, chosen)
            PollLabel(title, inline, false, Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollResult(
    title: String,
    inline: Map<String, InlineTextContent>,
    own: Boolean,
    count: Long?,
    share: Float?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(Res.string.status_poll_own)
    BoxWithConstraints(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(TackleShapes.control)
            .border(1.dp, colors.outlineVariant, TackleShapes.control)
            .semantics(mergeDescendants = true) { if (own) stateDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (share != null && share > 0f) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(share).then(modifier)
                        .background(colors.primary.copy(alpha = FILL_ALPHA), TackleShapes.control),
                )
            }
        }
        val numbersWidth = maxWidth / 2
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (own) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, Modifier.size(20.dp), colors.primary)
            PollLabel(title, inline, own, Modifier.weight(1f))
            if (count != null) {
                FlowRow(Modifier.widthIn(max = numbersWidth), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    Text(
                        count.toString(),
                        modifier = Modifier.alignByBaseline(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                    )
                    if (share != null) {
                        Text(
                            "${(share * PERCENT).roundToInt()}%",
                            modifier = Modifier.alignByBaseline(),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollDetails(poll: Poll, failed: Boolean) {
    val totals = if (poll.resultsHidden) {
        stringResource(Res.string.status_poll_hidden)
    } else {
        val participants = stringResource(Res.string.status_poll_voters)
        val votes = stringResource(Res.string.status_poll_votes)
        listOfNotNull(
            poll.votersCount?.takeIf { poll.multiple }?.let { "$participants $it" },
            poll.votesCount?.let { "$votes $it" },
        ).joinToString(" · ")
    }
    val deadline = when {
        poll.isClosed -> stringResource(Res.string.status_poll_completed)
        poll.expiresAtStr.isBlank() -> ""
        else -> "${stringResource(Res.string.status_poll_active_till)} ${poll.expiresAtStr}"
    }
    Column {
        FlowRow(Modifier.fillMaxWidth().padding(vertical = TackleSpacing.step), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(totals, deadline).filter { it.isNotEmpty() }.forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (failed || poll.requiresRefresh) {
            Text(
                stringResource(if (poll.requiresRefresh) Res.string.status_poll_unknown else Res.string.status_poll_failed),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollActions(poll: Poll, voting: Boolean, busy: Boolean, submitting: Boolean, onVote: () -> Unit, onRefresh: () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = if (voting) Arrangement.SpaceBetween else Arrangement.End) {
        if (voting) {
            val enabled = poll.canSubmit && !busy
            MulberryButton(
                text = stringResource(Res.string.status_poll_button),
                onClick = onVote,
                modifier = Modifier.pollSpace(enabled, onVote),
                size = ButtonSize.Compact,
                enabled = enabled,
                loading = submitting,
            )
        }
        val refreshable = poll.id.isNotBlank() && !busy
        MulberryButton(
            text = stringResource(Res.string.status_poll_refresh),
            onClick = onRefresh,
            modifier = Modifier.pollSpace(refreshable, onRefresh),
            size = ButtonSize.Compact,
            priority = ButtonPriority.Text,
            enabled = refreshable,
            loading = busy && !submitting,
        )
    }
}

// Enter is native. Handle Space on release on hosts where clickable only handles Enter.
@Composable
private fun Modifier.pollSpace(enabled: Boolean, activate: () -> Unit): Modifier {
    var pressed by remember(enabled) { mutableStateOf(false) }
    return onFocusChanged { if (!it.isFocused) pressed = false }.onPreviewKeyEvent {
        if (!enabled || it.key != Key.Spacebar) return@onPreviewKeyEvent false
        if (it.type == KeyEventType.KeyDown) pressed = true
        if (it.type == KeyEventType.KeyUp && pressed) {
            pressed = false
            activate()
        }
        true
    }
}

private const val PERCENT = 100
private const val RESULT_MILLIS = 240
private const val FILL_ALPHA = 0.17f
private const val DISABLED_OPACITY = 0.5f
