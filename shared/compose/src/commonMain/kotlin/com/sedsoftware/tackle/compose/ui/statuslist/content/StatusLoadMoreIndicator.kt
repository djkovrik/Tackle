package com.sedsoftware.tackle.compose.ui.statuslist.content

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.feed_more_loading

@Composable
internal fun StatusLoadMoreIndicator(modifier: Modifier = Modifier) = MulberryTheme {
    MulberryLoading(stringResource(Res.string.feed_more_loading), StatePlacement.Embedded, modifier)
}

@Preview
@Composable
private fun StatusLoadMoreIndicatorPreview() {
    TackleScreenPreview {
        StatusLoadMoreIndicator()
    }
}
