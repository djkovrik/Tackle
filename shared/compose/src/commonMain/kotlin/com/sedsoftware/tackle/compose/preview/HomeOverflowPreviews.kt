package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.home.HomeBar
import com.sedsoftware.tackle.compose.ui.home.HomePanel
import com.sedsoftware.tackle.compose.ui.home.homeCommands
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_unread
import tackle.shared.compose.generated.resources.home_sections

private const val EXACT = 99
private const val CAPPED = 100
private const val MEDIUM_SCALE = 1.3f
private const val LARGE_SCALE = 1.6f

@Preview
@Composable
private fun PreviewHomeOverflowZero() = HomeOverflowSample(0, 1f)

@Preview
@Composable
private fun PreviewHomeOverflow99() = HomeOverflowSample(EXACT, MEDIUM_SCALE)

@Preview
@Composable
private fun PreviewHomeOverflow100() = HomeOverflowSample(CAPPED, LARGE_SCALE)

// Only the fixture knows a total. Do not infer one from the loaded conversation page.
@Composable
internal fun HomeOverflowSample(count: Int?, scale: Float) = ScreenPreview {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        MulberryTheme {
            val groups = homeCommands(HomeTabComponentPreview(emptyList()))
            val label = stringResource(Res.string.home_sections)
            Column(
                Modifier.width(320.dp).background(MaterialTheme.colorScheme.surface),
                horizontalAlignment = Alignment.End,
            ) {
                HomeBar {
                    MenuTrigger(label, MenuPresentation.Dropdown, {}, expanded = true, toolbar = true) {
                        // D07.1 fixes only the trigger badge at 12 dp. The row count scales with the label.
                        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
                            SampleBadge(count, Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-3).dp))
                        }
                    }
                }
                Box(Modifier.padding(end = 8.dp)) {
                    HomePanel(groups, 320.dp, 560.dp, {}, {}, focusFirst = false) {
                        if (it === groups.first().first()) SampleBadge(count)
                    }
                }
            }
        }
    }
}

@Composable
private fun SampleBadge(count: Int?, modifier: Modifier = Modifier) {
    if (count == null) return
    val text = sampleBadgeText(count) ?: return
    val description = stringResource(Res.string.alerts_unread, count)
    Text(
        text,
        modifier = modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(horizontal = 5.dp, vertical = 2.dp)
            .clearAndSetSemantics { contentDescription = description },
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
        color = MaterialTheme.colorScheme.onPrimary,
    )
}

internal fun sampleBadgeText(count: Int?): String? = when {
    count == null || count <= 0 -> null
    count > EXACT -> "99+"
    else -> count.toString()
}
