package com.sedsoftware.tackle.compose.designsystem.theme

import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// D03.1 A+B. The action row immediately follows the last block.
internal object TackleSpacing {
    val step = 4.dp
    val screenEdge = 16.dp
    val postVertical = 8.dp
    val postBlock = 8.dp
    val quoteInset = 12.dp
    val beforeActions = 0.dp
    val minimumTarget = 48.dp
}

// Apply inside the clickable modifier so the entire measured area responds.
internal fun Modifier.tackleActionSize(): Modifier =
    sizeIn(minWidth = TackleSpacing.minimumTarget, minHeight = TackleSpacing.minimumTarget)

// D03.2 B. Clip the quote and its coloured rule together.
internal object TackleShapes {
    val control = RoundedCornerShape(8.dp)
    val quote = RoundedCornerShape(12.dp)
    val media = quote
    val sheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val avatar = CircleShape
    val material = Shapes(extraSmall = control, small = control, medium = media)
}
