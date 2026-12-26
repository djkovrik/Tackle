package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.AudienceSheet
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCandidateEditorAudience() = AudiencePreview(sheet = true)

@Preview
@Composable
private fun PreviewCandidateEditorPolicy() = AudiencePreview(sheet = true, policy = true)

@Preview
@Composable
private fun PreviewCandidateEditorAudienceRu160() = AudiencePreview(sheet = true, narrow = true, russian = true)

@Preview
@Composable
private fun PreviewCandidateEditorPolicyEn160() = AudiencePreview(sheet = true, policy = true, narrow = true)

@Preview
@Composable
private fun PreviewCandidateEditorDirectRu160() = AudiencePreview(reply = true, narrow = true, russian = true)

@Preview
@Composable
private fun PreviewCandidateEditorMissingRecipient() = AudiencePreview(reply = true, missing = true)

@Preview
@Composable
private fun PreviewCandidateEditorQuoteEn160() = AudiencePreview(quote = true, narrow = true)

@Preview
@Composable
private fun PreviewCandidateEditorQuotePrivate() = AudiencePreview(quote = true, privateQuote = true)

@Preview
@Composable
private fun PreviewCandidateEditorQuoteUnsupported() = AudiencePreview(quote = true, supported = false)

@Composable
private fun AudiencePreview(
    sheet: Boolean = false,
    policy: Boolean = false,
    narrow: Boolean = false,
    russian: Boolean = false,
    reply: Boolean = false,
    missing: Boolean = false,
    quote: Boolean = false,
    privateQuote: Boolean = false,
    supported: Boolean = true,
) = ScreenPreview {
    val acct = if (narrow) "alexandra_photography@social.community.photographers.example" else "alex@photo.example"
    val draft = (if (reply && !missing) "@$acct " else "") +
        if (russian) "Буду у моста в девять." else "Meet you at the bridge at nine."
    val visibility = when {
        reply -> StatusVisibility.DIRECT
        privateQuote -> StatusVisibility.PRIVATE
        else -> StatusVisibility.UNLISTED
    }
    val component = EditorComponentPreview(
        nickname = "mira", domain = "social.example",
        selectedLocale = if (russian) AppLocale("Русский", "ru") else AppLocale("English", "en"),
        localePickerAvailable = true,
        emojisButtonAvailable = true,
        statusText = draft,
        statusCharactersLeft = 500 - draft.length,
        statusVisibility = visibility,
        replyAuthor = acct.takeIf { reply },
        quoteTarget = if (quote) QuoteTarget("42", acct, visibility, manual = !privateQuote) else null,
        quotesSupported = supported,
        quoteApprovalPolicy = if (sheet) "followers" else null,
        sendButtonAvailable = supported && !missing,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            EditorContent(component)
            // The dialog window is separate on Android. Render the production sheet in the host.
            if (sheet) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    AudienceSheet(component.model.value, visibility, policy)
                }
            }
        }
    }
}
