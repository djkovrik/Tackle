package com.sedsoftware.tackle.compose.designsystem.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.TackleAppBarButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_poll_done
import tackle.shared.compose.generated.resources.editor_title
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun TackleScreenTemplate(
    modifier: Modifier = Modifier,
    navigationModifier: Modifier = Modifier,
    cornerRadius: Dp = 8.dp,
    titleResource: StringResource? = null,
    titleString: String? = null,
    navigationIcon: AtlasIcon? = null,
    navigationDescription: String? = null,
    onNavigationClick: () -> Unit = {},
    colors: TackleScreenColors = TackleScreenDefaults.colors(),
    actions: @Composable RowScope.() -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit = {},
) {
    TackleScreenLayout(
        modifier = modifier,
        cornerRadius = cornerRadius,
        headerColor = colors.headerContainerColor,
        bodyColor = colors.bodyContainerColor,
        contentColor = colors.bodyContentColor,
        topBar = {
            TopAppBar(
                title = {
                    val title = titleResource?.let { stringResource(it) } ?: titleString
                    if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            color = colors.headerContentColor,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    if (navigationIcon != null) {
                        Box(
                            modifier = navigationModifier.semantics {
                                role = Role.Button
                                if (navigationDescription != null) contentDescription = navigationDescription
                            }.clickableOnce(onNavigationClick).tackleActionSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AtlasGlyph(navigationIcon, Modifier.size(22.dp), colors.headerContentColor)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.headerContainerColor,
                    navigationIconContentColor = colors.headerContentColor,
                    titleContentColor = colors.headerContentColor,
                    actionIconContentColor = colors.headerContentColor,
                ),
                actions = actions,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        },
        floatingActionButton = floatingActionButton,
        content = content,
    )
}

@Stable
internal class TackleScreenColors(
    val headerContainerColor: Color,
    val headerContentColor: Color,
    val bodyContainerColor: Color,
    val bodyContentColor: Color,
)

internal object TackleScreenDefaults {

    @Composable
    fun colors(
        headerContainerColor: Color = MaterialTheme.colorScheme.surface,
        headerContentColor: Color = MaterialTheme.colorScheme.onSurface,
        bodyContainerColor: Color = MaterialTheme.colorScheme.surface,
        bodyContentColor: Color = MaterialTheme.colorScheme.onSurface,
    ) = TackleScreenColors(headerContainerColor, headerContentColor, bodyContainerColor, bodyContentColor)
}

@Preview
@Composable
private fun TackleScreenTemplatePreview() = TackleScreenTemplatePreviewContent()

@Preview
@Composable
private fun TackleScreenTemplatePreviewDark() = TackleScreenTemplatePreviewContent(dark = true)

@Preview
@Composable
private fun TackleScreenTemplatePreviewNoBackIcon() = TackleScreenTemplatePreviewContent(navigationIcon = null)

@Preview
@Composable
private fun TackleScreenTemplatePreviewColored() = TackleScreenTemplatePreviewContent(colored = true)

@Composable
private fun TackleScreenTemplatePreviewContent(
    dark: Boolean = false,
    colored: Boolean = false,
    navigationIcon: AtlasIcon? = AtlasIcon.EDITOR_BACK,
) {
    TackleScreenPreview(darkTheme = dark) {
        MulberryTheme {
            val scheme = MaterialTheme.colorScheme
            TackleScreenTemplate(
                titleResource = Res.string.editor_title,
                navigationIcon = navigationIcon,
                navigationDescription = stringResource(Res.string.status_content_description_back),
                colors = if (colored) {
                    TackleScreenDefaults.colors(
                        headerContainerColor = scheme.primaryContainer,
                        headerContentColor = scheme.onPrimaryContainer,
                        bodyContainerColor = scheme.inverseSurface,
                        bodyContentColor = scheme.inverseOnSurface,
                    )
                } else {
                    TackleScreenDefaults.colors()
                },
                actions = { TackleAppBarButton(AtlasIcon.ATTACHMENT_DONE, Res.string.editor_poll_done) },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(text = "Screen content")
                }
            }
        }
    }
}
