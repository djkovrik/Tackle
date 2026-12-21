package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTab
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabs
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggle
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggleIcon
import com.sedsoftware.tackle.compose.designsystem.icon.SparkIllustration
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCatalogMulberryIcons() = ScreenPreview {
    MulberryTheme {
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("A2 · D04", style = MaterialTheme.typography.titleLarge)
            var selected by remember { mutableStateOf(AtlasTab.HOME) }
            AtlasTabs(selected, onSelect = { selected = it })
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AtlasGlyph(AtlasIcon.TAB_HOME, Modifier.size(22.dp))
                Column {
                    for (initial in listOf(false, true)) {
                        Row {
                            PostToggle.entries.forEach { action ->
                                var checked by remember { mutableStateOf(initial) }
                                PostToggleIcon(action, checked, onCheckedChange = { checked = it })
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                AtlasGlyph(AtlasIcon.TAB_HOME, Modifier.size(96.dp))
                SparkIllustration()
            }
            AtlasIcon.entries.chunked(7).forEach { icons ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    icons.forEach { AtlasGlyph(it) }
                }
            }
        }
    }
}
