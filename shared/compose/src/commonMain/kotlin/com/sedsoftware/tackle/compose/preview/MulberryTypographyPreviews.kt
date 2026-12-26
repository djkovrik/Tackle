package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.quoteDivider
import com.sedsoftware.tackle.compose.designsystem.theme.quoteSurface
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberryType() = MulberryTypeSample(360.dp, 1f)

@Preview
@Composable
private fun PreviewCatalogMulberryType130() = MulberryTypeSample(320.dp, 1.3f)

@Preview
@Composable
private fun PreviewCatalogMulberryType160() = MulberryTypeSample(320.dp, 1.6f)

@Composable
internal fun MulberryTypeSample(width: Dp, scale: Float) = ScreenPreview {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        MulberryTheme {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
                TackleScreenLayout(
                    modifier = Modifier.width(width),
                    topBar = {
                        Text(
                            "Публикации друзей",
                            modifier = Modifier.padding(TackleSpacing.screenEdge),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    },
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        PostSample()
                        SheetSample()
                    }
                }
            }
        }
    }
}

@Composable
private fun PostSample() {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = TackleSpacing.postVertical)) {
        Column(verticalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
            Row(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
                Box(Modifier.size(40.dp).background(colors.secondaryContainer, TackleShapes.avatar), contentAlignment = Alignment.Center) {
                    Text("Ё", style = type.titleMedium, color = colors.onSecondaryContainer)
                }
                Column {
                    Text("Алёна Соколова", style = type.titleMedium)
                    Text("@alyona@example.org · 12:30", style = type.bodySmall, color = colors.onSurfaceVariant)
                }
            }
            Text("Ещё один кадр с прогулки. Видите, как отражается небо? 🌤", style = type.bodyLarge)
            Box(Modifier.fillMaxWidth().clip(TackleShapes.quote).background(colors.quoteDivider).padding(start = 3.dp)) {
                Text(
                    "Light after the rain · 雨",
                    modifier = Modifier.fillMaxWidth().background(colors.quoteSurface).padding(TackleSpacing.quoteInset),
                    style = type.bodyMedium,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = TackleSpacing.beforeActions), horizontalArrangement = Arrangement.SpaceBetween) {
            SampleAction("Ответы 12", Modifier.weight(1f))
            SampleAction("Boost 3", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SheetSample() {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().background(colors.secondaryContainer, TackleShapes.sheet).padding(TackleSpacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock),
    ) {
        Box(Modifier.fillMaxWidth().background(colors.quoteSurface, TackleShapes.media).padding(TackleSpacing.quoteInset)) {
            Text("Фото · JPEG", style = MaterialTheme.typography.bodySmall)
        }
        SampleAction("Открыть", Modifier.background(colors.primary, TackleShapes.control), primary = true)
    }
}

@Composable
private fun SampleAction(label: String, modifier: Modifier = Modifier, primary: Boolean = false) {
    Box(
        modifier = modifier.clip(TackleShapes.control).clickable(role = Role.Button, onClick = {})
            .tackleActionSize().padding(horizontal = TackleSpacing.postBlock),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
        )
    }
}
