package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.quoteDivider
import com.sedsoftware.tackle.compose.designsystem.theme.quoteSurface
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberry() = ScreenPreview {
    MulberryTheme {
        val colors = MaterialTheme.colorScheme
        Column(
            modifier = Modifier.fillMaxSize().background(colors.background).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Mulberry · D01", color = colors.onBackground, style = MaterialTheme.typography.titleLarge)
            Text("A post on the base surface", color = colors.onBackground)
            Text("#Tackle", color = colors.primary)
            Swatch("Primary action", colors.primary, colors.onPrimary)
            Swatch("Secondary action", colors.secondaryContainer, colors.onSecondaryContainer)
            Box(Modifier.fillMaxWidth().background(colors.quoteDivider).padding(start = 3.dp)) {
                Swatch("Quoted post", colors.quoteSurface, colors.onSurface)
            }
            Swatch("Hidden content", colors.warningContainer, colors.onWarningContainer, Icons.Default.Warning)
            Swatch("Could not send · Retry", colors.errorContainer, colors.onErrorContainer, Icons.Default.Error)
        }
    }
}

@Composable
private fun Swatch(label: String, background: Color, foreground: Color, icon: ImageVector? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().background(background).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = foreground)
        }
        Text(label, color = foreground)
    }
}
