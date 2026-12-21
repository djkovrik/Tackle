package com.sedsoftware.tackle.compose.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// D09: the host selects the palette, only migrated subtrees opt into it.
@Suppress("CompositionLocalAllowlist")
internal val LocalMulberryScheme = staticCompositionLocalOf<ColorScheme> {
    error("Wrap MulberryTheme in TackleTheme")
}

@Composable
internal fun MulberryTheme(content: @Composable () -> Unit) {
    val scheme = LocalMulberryScheme.current
    MaterialTheme(colorScheme = scheme, typography = mulberryTypography(), shapes = TackleShapes.material) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

internal val ColorScheme.tabIndicator: Color get() = if (background == dark.background) Color(0xFF4D243E) else Color(0xFFFBE5F1)
internal val ColorScheme.quoteSurface: Color get() = surfaceContainer
internal val ColorScheme.quoteDivider: Color get() = primary
internal val ColorScheme.warningContainer: Color get() = tertiaryContainer
internal val ColorScheme.onWarningContainer: Color get() = onTertiaryContainer

private val light = Mulberry(
    background = Color(0xFFFCFBFC),
    text = Color(0xFF241D26),
    accent = Color(0xFF943569),
    onAccent = Color(0xFFFFFFFF),
    neutral = Color(0xFFEDEBEF),
    onNeutral = Color(0xFF49444F),
    quote = Color(0xFFF4F3F5),
    errorSurface = Color(0xFFFFE8E5),
    error = Color(0xFFAA251F),
    warningSurface = Color(0xFFFFF1D6),
    warning = Color(0xFF7E5009),
)

private val dark = Mulberry(
    background = Color(0xFF19161D),
    text = Color(0xFFF4EDF4),
    accent = Color(0xFFF39BCB),
    onAccent = Color(0xFF40142E),
    neutral = Color(0xFF353139),
    onNeutral = Color(0xFFE1DDE6),
    quote = Color(0xFF26232B),
    errorSurface = Color(0xFF482324),
    error = Color(0xFFFFB4AA),
    warningSurface = Color(0xFF40301A),
    warning = Color(0xFFFFD38C),
)

private val lightScheme = light.scheme(lightColorScheme(), inverse = dark, bright = light.background, dim = light.neutral)
private val darkScheme = dark.scheme(darkColorScheme(), inverse = light, bright = dark.neutral, dim = dark.background)

internal fun mulberryColorScheme(darkTheme: Boolean): ColorScheme = if (darkTheme) darkScheme else lightScheme

// D01.1 / D01.2. Keep elevated surfaces neutral and reserve amber for warnings.
private class Mulberry(
    val background: Color,
    val text: Color,
    val accent: Color,
    val onAccent: Color,
    val neutral: Color,
    val onNeutral: Color,
    val quote: Color,
    val errorSurface: Color,
    val error: Color,
    val warningSurface: Color,
    val warning: Color,
) {
    fun scheme(base: ColorScheme, inverse: Mulberry, bright: Color, dim: Color): ColorScheme = base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = quote,
        // Material resolves quoteSurface through primaryContainer first.
        onPrimaryContainer = text,
        inversePrimary = inverse.accent,
        secondary = onNeutral,
        onSecondary = neutral,
        secondaryContainer = neutral,
        onSecondaryContainer = onNeutral,
        tertiary = warning,
        onTertiary = warningSurface,
        tertiaryContainer = warningSurface,
        onTertiaryContainer = warning,
        error = error,
        onError = errorSurface,
        errorContainer = errorSurface,
        onErrorContainer = error,
        background = background,
        onBackground = text,
        surface = background,
        onSurface = text,
        surfaceVariant = neutral,
        onSurfaceVariant = onNeutral,
        surfaceTint = background,
        surfaceBright = bright,
        surfaceDim = dim,
        surfaceContainerLowest = background,
        surfaceContainerLow = quote,
        surfaceContainer = quote,
        surfaceContainerHigh = neutral,
        surfaceContainerHighest = neutral,
        inverseSurface = inverse.background,
        inverseOnSurface = inverse.text,
        outline = onNeutral,
        outlineVariant = neutral,
    )
}
