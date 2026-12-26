package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.auth_checking_account
import tackle.shared.compose.generated.resources.auth_failed_to_connect

@Composable
internal fun ScreenGenericSplash(modifier: Modifier = Modifier) = StartupContent(modifier)

@Composable
internal fun StartupContent(modifier: Modifier = Modifier, failure: (@Composable () -> Unit)? = null) = MulberryTheme {
    val ime = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val compact = ime || maxHeight < 560.dp
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = if (compact) 12.dp else 32.dp),
        ) {
            SignInHeader(compact)
            Text(
                stringResource(if (failure == null) Res.string.auth_checking_account else Res.string.auth_failed_to_connect),
                Modifier.testTag(if (failure == null) "auth-splash" else "auth-connection-error").semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            failure?.invoke()
        }
    }
}
