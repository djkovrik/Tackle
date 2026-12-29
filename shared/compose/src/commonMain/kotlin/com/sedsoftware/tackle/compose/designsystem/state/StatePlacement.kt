package com.sedsoftware.tackle.compose.designsystem.state

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.sedsoftware.tackle.compose.designsystem.reduceMotion as systemReduceMotion
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.SkeletonFill
import com.sedsoftware.tackle.compose.designsystem.skeleton
import com.sedsoftware.tackle.compose.designsystem.skeletonFill
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator

internal enum class StatePlacement { Screen, Embedded }

@Composable
internal fun MulberryLoading(
    label: String,
    placement: StatePlacement,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = systemReduceMotion(),
) {
    require(label.isNotBlank()) { "Loading requires a non-blank accessible label" }
    val progress = modifier.semantics {
        contentDescription = label
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }
    when (placement) {
        StatePlacement.Screen -> Column(progress.fillMaxSize()) {
            val fill = skeletonFill(reduceMotion)
            repeat(POST_COUNT) { PostSkeleton(fill) }
        }
        StatePlacement.Embedded -> SectionProgress(reduceMotion || LocalInspectionMode.current, progress)
    }
}

@Composable
private fun PostSkeleton(fill: SkeletonFill) {
    val line = Modifier.height(12.dp).skeleton(fill, TackleShapes.control)
    Column(
        Modifier.fillMaxWidth().padding(start = TackleSpacing.screenEdge, end = TackleSpacing.screenEdge, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(40.dp).skeleton(fill, TackleShapes.avatar))
            Column(Modifier.fillMaxWidth(HEADER_FRACTION), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Spacer(line.fillMaxWidth())
                Spacer(line.fillMaxWidth(SHORT_LINE))
            }
        }
        Spacer(line.fillMaxWidth())
        Spacer(line.fillMaxWidth(SHORT_LINE))
    }
    HorizontalDivider()
}

@Composable
private fun SectionProgress(still: Boolean, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val position = if (still) {
        null
    } else {
        rememberInfiniteTransition(label = "Section progress").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(TRAVEL_MS), RepeatMode.Reverse),
            label = "Indicator position",
        )
    }
    Box(
        modifier.fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.tabIndicator).drawBehind {
            val width = size.width * INDICATOR_FRACTION
            val left = (size.width - width) * (position?.value ?: 0f)
            drawRect(accent, Offset(left, 0f), Size(width, size.height))
        },
    )
}

private const val POST_COUNT = 3
private const val SHORT_LINE = 0.64f
private const val HEADER_FRACTION = 0.48f
private const val INDICATOR_FRACTION = 0.36f
private const val TRAVEL_MS = 1_500
