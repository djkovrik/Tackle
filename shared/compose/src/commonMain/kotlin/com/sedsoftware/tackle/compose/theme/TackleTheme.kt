package com.sedsoftware.tackle.compose.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

@Composable
fun TackleTheme(
    systemIsDark: Boolean = isSystemInDarkTheme(),
    content: @Composable() () -> Unit,
) {

    SystemAppearance(!systemIsDark)
    MaterialTheme(
        colorScheme = if (systemIsDark) DarkColorScheme else LightColorScheme,
        typography = TackleFonts.Typography(),
        shapes = Shapes(
            extraSmall = RoundedCornerShape(size = 8.dp),
            small = RoundedCornerShape(size = 14.dp),
            medium = RoundedCornerShape(size = 20.dp),
            large = RoundedCornerShape(size = 26.dp),
            extraLarge = RoundedCornerShape(size = 32.dp)
        ),
        content = content,
    )
}

@Composable
internal fun TackleScreenPreview(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    TackleTheme(systemIsDark = darkTheme) {
        Surface(color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}
