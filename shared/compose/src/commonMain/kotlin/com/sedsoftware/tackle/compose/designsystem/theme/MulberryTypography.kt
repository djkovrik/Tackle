package com.sedsoftware.tackle.compose.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.Font
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.inter_regular
import tackle.shared.compose.generated.resources.inter_semibold

// Static instances of docs/design/fonts/Inter.ttf (opsz 14) also work on Android API 24–25.
@Composable
internal fun mulberryTypography(): Typography {
    val regular = Font(Res.font.inter_regular, FontWeight.Normal)
    val semibold = Font(Res.font.inter_semibold, FontWeight.SemiBold)
    return remember(regular, semibold) { feedTypography(FontFamily(regular, semibold)) }
}

// D02.2 B. Keep Material sizes outside the feed until the corresponding roles are migrated.
internal fun feedTypography(family: FontFamily): Typography {
    val defaults = Typography()
    val post = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp)
    val author = post.copy(fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
    val metadata = post.copy(fontSize = 13.sp, lineHeight = 18.sp)
    return Typography(
        displayLarge = defaults.displayLarge.copy(fontFamily = family),
        displayMedium = defaults.displayMedium.copy(fontFamily = family),
        displaySmall = defaults.displaySmall.copy(fontFamily = family),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = family),
        headlineMedium = defaults.headlineMedium.copy(fontFamily = family),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = family),
        titleLarge = author.copy(fontSize = 19.sp, lineHeight = 24.sp),
        titleMedium = author,
        titleSmall = defaults.titleSmall.copy(fontFamily = family),
        bodyLarge = post,
        bodyMedium = post.copy(fontSize = 15.sp, lineHeight = 20.sp),
        bodySmall = metadata,
        labelLarge = defaults.labelLarge.copy(fontFamily = family),
        labelMedium = metadata,
        labelSmall = defaults.labelSmall.copy(fontFamily = family),
    )
}
