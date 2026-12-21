package com.sedsoftware.tackle.compose.designsystem.layout

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The header owns its height. Scaffold measures it before placing the body, including wrapped titles.
@Composable
internal fun TackleScreenLayout(
    modifier: Modifier = Modifier,
    headerColor: Color = MaterialTheme.colorScheme.surface,
    bodyColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    cornerRadius: Dp = 0.dp,
    topBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val coloredHeader = headerColor != bodyColor
    Scaffold(
        modifier = modifier,
        topBar = topBar,
        floatingActionButton = floatingActionButton,
        containerColor = if (coloredHeader) headerColor else bodyColor,
        contentColor = contentColor,
    ) { padding ->
        Surface(
            modifier = Modifier.padding(padding),
            shape = if (coloredHeader) RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius) else RectangleShape,
            color = bodyColor,
            content = content,
        )
    }
}
