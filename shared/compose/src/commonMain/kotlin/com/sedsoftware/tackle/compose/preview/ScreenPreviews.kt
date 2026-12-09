package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview

@Composable
internal fun ScreenPreview(content: @Composable () -> Unit) {
    TackleScreenPreview(darkTheme = isSystemInDarkTheme()) {
        Box(modifier = Modifier.fillMaxSize()) { content() }
    }
}

// Modal windows have their own Android surface. Render the sheet body with its Material chrome.
@Composable
internal fun SheetPreview(content: @Composable () -> Unit) {
    ScreenPreview {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Surface(shape = BottomSheetDefaults.ExpandedShape, color = MaterialTheme.colorScheme.background) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BottomSheetDefaults.DragHandle()
                        content()
                    }
                }
            }
        }
    }
}
