package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape

// Keep input and focus on the full target, but draw feedback on the smaller visible surface.
internal class ActionRipple {
    val source = MutableInteractionSource()

    // The press coordinates belong to the larger target. Start at the surface's
    // center and let its outline bound the ripple, even for taps in the padding.
    fun indication(shape: Shape): Modifier = Modifier.clip(shape).indication(source, ripple(bounded = false))
}

@Composable
internal fun rememberActionRipple(): ActionRipple = remember { ActionRipple() }
