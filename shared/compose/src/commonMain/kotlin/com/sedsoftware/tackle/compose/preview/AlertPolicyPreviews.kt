package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.notifications.AlertPolicyContent
import com.sedsoftware.tackle.compose.ui.notifications.PolicyChoices
import com.sedsoftware.tackle.compose.ui.notifications.PolicyDiscard
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRule.ACCEPT
import com.sedsoftware.tackle.domain.model.AlertRule.DROP
import com.sedsoftware.tackle.domain.model.AlertRule.FILTER
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyField
import com.sedsoftware.tackle.notifications.integration.AlertRequestsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val POLICY_WIDTH = 320
private const val POLICY_SCALE = 1.6f
private val originalRules = AlertPolicy(ACCEPT, ACCEPT, FILTER, FILTER, DROP)
private val editedRules = originalRules.copy(notFollowing = FILTER, newAccounts = DROP)
private val editedPolicy = Model(policy = originalRules, policyDraft = editedRules)

@Composable
private fun PolicyPreview(content: @Composable BoxScope.() -> Unit) = ScreenPreview {
    MulberryTheme {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / POLICY_WIDTH, POLICY_SCALE)) {
                content()
            }
        }
    }
}

@Composable
private fun PolicyScreen(model: Model) = PolicyPreview {
    Surface(Modifier.fillMaxSize()) {
        AlertPolicyContent(AlertRequestsComponentPreview(model)) {}
    }
}

// Paparazzi captures the content of the production overlays in the same window.
@Composable
private fun PolicyPicker() = PolicyPreview {
    Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), shape = TackleShapes.sheet) {
        PolicyChoices(PolicyField.PRIVATE_MENTIONS, editedRules.privateMentions, {}, {})
    }
}

@Composable
private fun PolicyPrompt(refresh: Boolean) = PolicyPreview {
    PolicyDiscard(refresh, {}, {})
}

@Preview
@Composable
private fun PreviewCandidatePolicyDraftRu160() = PolicyScreen(editedPolicy)

@Preview
@Composable
private fun PreviewCandidatePolicyDraftEn160() = PolicyScreen(editedPolicy)

@Preview
@Composable
private fun PreviewCandidatePolicyChoicesRu160() = PolicyPicker()

@Preview
@Composable
private fun PreviewCandidatePolicyChoicesEn160() = PolicyPicker()

@Preview
@Composable
private fun PreviewCandidatePolicyDiscardRu160() = PolicyPrompt(refresh = false)

@Preview
@Composable
private fun PreviewCandidatePolicyDiscardEn160() = PolicyPrompt(refresh = false)

@Preview
@Composable
private fun PreviewCandidatePolicyRefreshRu160() = PolicyPrompt(refresh = true)

@Preview
@Composable
private fun PreviewCandidatePolicyRefreshEn160() = PolicyPrompt(refresh = true)

@Preview
@Composable
private fun PreviewCandidatePolicySaveErrorRu160() = PolicyScreen(editedPolicy.copy(policyFailed = true))

@Preview
@Composable
private fun PreviewCandidatePolicySaveErrorEn160() = PolicyScreen(editedPolicy.copy(policyFailed = true))

@Preview
@Composable
private fun PreviewCandidatePolicyReconcileRu160() = PolicyScreen(editedPolicy.copy(policyFailed = true, policyReconcile = true))

@Preview
@Composable
private fun PreviewCandidatePolicyReconcileEn160() = PolicyScreen(editedPolicy.copy(policyFailed = true, policyReconcile = true))

@Preview
@Composable
private fun PreviewCandidatePolicyLoadingRu160() = PolicyScreen(Model(policyLoading = true))

@Preview
@Composable
private fun PreviewCandidatePolicyLoadingEn160() = PolicyScreen(Model(policyLoading = true))

@Preview
@Composable
private fun PreviewCandidatePolicyReadErrorRu160() = PolicyScreen(Model(policyFailed = true))

@Preview
@Composable
private fun PreviewCandidatePolicyReadErrorEn160() = PolicyScreen(Model(policyFailed = true))

@Preview
@Composable
private fun PreviewCandidatePolicyUnsupportedRu160() = PolicyScreen(Model(policyUnsupported = true))

@Preview
@Composable
private fun PreviewCandidatePolicyUnsupportedEn160() = PolicyScreen(Model(policyUnsupported = true))

@Preview
@Composable
private fun PreviewCandidatePolicySavingRu160() = PolicyScreen(editedPolicy.copy(policyLoading = true))

@Preview
@Composable
private fun PreviewCandidatePolicySavingEn160() = PolicyScreen(editedPolicy.copy(policyLoading = true))
