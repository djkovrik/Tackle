package com.sedsoftware.tackle.compose.custom.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabFocus
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabs
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.main.model.MainScreenTab

@Composable
internal fun BottomNavigationBar(
    activeTab: MainScreenTab,
    onTabClick: (MainScreenTab) -> Unit = {},
    focus: AtlasTabFocus = remember { AtlasTabFocus() },
) {
    MulberryTheme {
        Column(Modifier.testTag("MainBottom")) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AtlasTabs(
                selected = activeTab.atlas,
                focus = focus,
                onSelect = { selected -> onTabClick(MainScreenTab.entries.single { it.atlas == selected }) },
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}
