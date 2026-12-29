package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import sergio.sastre.composable.preview.scanner.common.CommonComposablePreviewScanner
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview
import java.io.File

@RunWith(Parameterized::class)
class ScreenTest(
    scene: String,
    theme: String,
    private val preview: ComposablePreview<*>,
) {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            locale = when (scene) {
                "CrashReportConsentRu160", "AdConsentRu160", "PrivacyRu160", "PrivacyDeviceRu160",
                "CandidateInstanceRu160",
                "CandidateAnnouncementsRu160",
                "CandidateAuthSplashRu160",
                "CandidateAuthConnectionFailedRu160",
                "CandidateAuthRetryingRu160",
                "CandidateAuthBrowserLoginRu160", "CandidateAuthBrowserRegistrationRu160",
                "CandidateAuthEntryRu160", "CandidateAuthInviteRu160",
                "CandidateAuthKeyboardRu160", "CandidateAuthHelpRu160",
                "CandidateDirectMessageEmptyRu160",
                "CandidateDirectMessageGroupRu160",
                "CandidateDirectMessageExpandedRu160",
                "CandidateDirectMessageInvalidRu160",
                "CandidateDirectMessageRemovedRu160",
                "CandidateDirectMessageKeyboardRu160",
                "CandidateInboxGroupRu160",
                "CandidateInboxProtectedRu160",
                "CandidateInboxFilteredRu160",
                "CandidateInboxPendingRu160",
                "CandidateInboxReadRu160",
                "CandidateInboxPageRetryRu160",
                "CandidateInboxLoadErrorRu160",
                "CandidateInboxEmptyRu160",
                "CandidateInboxRemoveRu160",
                "CandidateInboxLoadingRu160",
                "CandidatePushSetupRu160",
                "CandidatePushActiveRu160",
                "CandidatePushPermissionRu160",
                "CandidatePushRationaleRu160",
                "CandidatePushRetryRu160",
                "CandidatePushAppBlockedRu160",
                "CandidatePushChannelBlockedRu160",
                "CandidatePushChannelOffRu160",
                "CandidatePushUnavailableRu160",
                "CandidatePushUnsupportedRu160",
                "CandidatePushDirtyRu160",
                "CandidatePushNoneRu160",
                "CandidatePushSourceRu160",
                "CandidatePushTypesRu160",
                "CandidatePushEmptyRu160",
                "CandidatePushSavingRu160",
                "CandidatePushSaveErrorRu160",
                "CandidatePushEnrollErrorRu160",
                "CandidatePushReconcileRu160",
                "CandidatePushDisableRu160",
                "CandidatePushDiscardRu160",
                "CandidateFollowQueueProfileRu160",
                "CandidateFollowQueueIncomingRu160",
                "CandidateFollowQueueHistoryRu160",
                "CandidateFollowQueueRejectRu160",
                "CandidateFollowQueueOutcomeRu160",
                "CandidateFollowQueueInactiveRu160",
                "CandidateFollowQueuePendingRu160",
                "CandidateFollowQueueUncertainRu160",
                "CandidateFollowQueueFailedRu160",
                "CandidateFollowQueuePageRetryRu160",
                "CandidateFollowQueueReadErrorRu160",
                "CandidateFollowQueueEmptyRu160",
                "CandidateFollowQueueHistoryEmptyRu160",
                "CandidatePolicyDraftRu160",
                "CandidatePolicyChoicesRu160",
                "CandidatePolicyDiscardRu160",
                "CandidatePolicyRefreshRu160",
                "CandidatePolicySaveErrorRu160",
                "CandidatePolicyReconcileRu160",
                "CandidatePolicyLoadingRu160",
                "CandidatePolicyReadErrorRu160",
                "CandidatePolicyUnsupportedRu160",
                "CandidatePolicySavingRu160",
                "CandidateRequestQueueRu160",
                "CandidateRequestSelectedRu160",
                "CandidateRequestRejectRu160",
                "CandidateRequestBulkAcceptRu160",
                "CandidateRequestBulkRejectRu160",
                "CandidateRequestReconcileRu160",
                "CandidateRequestPageRetryRu160",
                "CandidateRequestPendingRu160",
                "CandidateAlertRowsMixedRu160",
                "CandidateAlertRowsParticipantsRu160",
                "CandidateAlertRowsMissingRu160",
                "CandidateAlertRowsLegacyRu160",
                "CandidateAlertRowsWarningRu160",
                "CandidateAlertRowsNoticesRu160",
                "CandidateAlertsFeedRu160",
                "CandidateAlertsQueuesRu160",
                "CandidateAlertsClearRu160",
                "CandidateAlertsAllMenuRu160",
                "CandidateAlertsFilteredMenuRu160",
                "CandidatePreferencesAccountRu160", "CandidatePreferencesRetryRu160",
                "CandidatePreferencesClearedRu160", "CandidatePreferencesConfirmRu160",
                "CandidateReportConfirmRu160", "CandidateReportNoPostsRu160", "CandidateReportUnconfirmedRu160",
                "CandidateReportReadFailedRu160", "CandidateReportSentRu160",
                "CandidateReportFormRu160", "CandidateReportEvidenceRu160", "CandidateReportOpenRu160",
                "CandidateReportEmptyRu160", "CandidateReportRetryRu160",
                "CandidateSafetyMutedRu160", "CandidateSafetyPageRetryRu160", "CandidateSafetyLoadErrorRu160",
                "CandidateSafetyUnknownRu160", "CandidateSafetyBlockedRu160", "CandidateSafetyBlockAccountRu160",
                "CandidateSafetyBlockDomainRu160", "CandidateSafetyUnmuteRu160", "CandidateSafetyCheckRu160",
                "CandidateFilterNewRu160", "CandidateFilterTimedRu160", "CandidateFilterDurationRu160",
                "CandidateFilterKeywordRu160", "CandidateFilterPostLinkRu160", "CandidateFilterDialogRu160",
                "CandidateFilterCatalogRu160", "CandidateFilterOpenRetryRu160", "CandidateFilterPostsRu160",
                "CandidateFilterWordsRu160", "CandidateFilterNoRulesRu160", "CandidateFilterListRetryRu160",
                "CandidateFeaturedTagsRu160", "CandidateFeaturedInputRu160", "CandidateFeaturedRemovalRu160",
                "CandidateEndorsementsRu160", "CandidateEndorsementInputRu160", "CandidateEndorsementRemovalRu160",
                "CandidateProfileAvatarRu160", "CandidateProfilePhotoErrorRu160",
                "CandidateProfileFieldsRu160", "CandidateProfileFieldAddRu160",
                "CandidateProfileDiscoveryUnknownRu160", "CandidateProfileDiscoveryOnRu160", "CandidateProfileDiscoveryUnavailableRu160",
                "CandidateProfileEditorReloadRu160", "CandidateProfileEditorWriteRu160",
                "CandidateProfileLinksRu160", "CandidateProfileTagsRu160",
                "CandidateNoteHiddenRu160", "CandidateNoteSheetRu160",
                "CandidateNoteErrorRu160", "CandidateNoteDiscardRu160",
                "CandidateFollowerMutualRu160",
                "CandidateFollowPrivateRu160", "CandidateFollowActiveRu160", "CandidateFollowMenuRu160",
                "CandidateFollowWithdrawRu160", "CandidateFollowSettingsRu160", "CandidateFollowFailedRu160",
                "CandidateFollowLanguagesRu160", "CandidateFollowKeyboardRu160",
                "CandidateSectionsRepliesRu160", "CandidateSectionsErrorRu160", "CandidateSectionsMenuRu160",
                "CandidatePublicMovedRu160", "CandidatePublicErrorRu160", "CandidatePublicPartialRu160",
                "CandidateProfileTabRu160", "CandidateProfileLookupRu160", "CandidateProfileLogoutRu160",
                "CandidateListEditorRu160", "CandidateListEditorKeyboardRu160", "CandidateMembersRu160",
                "CandidatePickerRu160", "CandidatePickerPendingRu160", "CandidatePickerCheckRu160",
                "CandidateMembersFailureRu160",
                "CandidateListsRu160", "CandidateListsManageRu160", "CandidateListTimelineRu160",
                "CandidateCollectionPickerRu160",
                "CandidateCollectionEditorRu160", "CandidateCollectionKeyboardRu160", "CandidateCollectionDiscardRu160",
                "CandidateCollectionsRu160", "CandidateCollectionManageRu160",
                "CandidateDiscoveryActionsRu160", "CandidateDiscoveryHiddenRu160", "CandidateDiscoveryPostsRu160",
                "CandidateTagLongRu160", "CandidateFollowedRu160",
                "CandidateSearchRu160", "CandidateExploreRu160", "CandidateDirectoryRu160", "CandidateDirectoryFiltersRu160",
                "CandidateScheduledRu160", "CandidateScheduledDetailsRu160",
                "CandidateEditMediaRu160", "CandidateEditDiscardRu160",
                "CandidateEditorScheduleRu160", "CandidateEditorScheduleAppliedRu160",
                "CandidateEditorLanguageRecentRu160", "CandidateEditorLanguageSearchRu160",
                "CandidateEditorHintsRu160",
                "PublicationsRestrictedRu160", "PublicationsRemoteRestrictedRu160",
                "PublicationsRemoteEmpty160", "StatusNarrow160", "StatusCardsRu160", "StatusPollRu160", "StatusWarningsRu160",
                "StatusMediaRu160", "PostDelete", "ThreadRu160", "QuotesRu160", "HistoryRu160",
                "CandidateEmojiPanelRu160", "CandidateEmojiEmptyRu160",
                "CandidatePhotosRu160", "CandidateAttachmentRetryRu160",
                "CandidateEditorWarningRu160", "CandidateEditorPollRu160", "CandidateEditorPollSettingsRu160",
                "CandidateEditorAudienceRu160", "CandidateEditorDirectRu160",
                "CandidateAlternateTextRu160", "CandidatePostEditorRu160",
                "CandidateReactionsRu160", "CandidateImageGalleryRu160", "CandidateVideoRu160" -> "ru"
                else -> "en"
            },
            nightMode = if (theme == "dark") NightMode.NIGHT else NightMode.NOTNIGHT,
        ),
        maxPercentDifference = 0.0,
    )

    @Test
    fun render() {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                PreviewContextConfigurationEffect()
                preview()
            }
        }
    }

    companion object {

        @JvmStatic
        @Parameterized.Parameters(name = "{0}-{1}")
        @Suppress("DEPRECATION") // Compose Multiplatform 1.8 uses the JetBrains Preview annotation.
        fun scenes(): List<Array<Any>> {
            val previews = CommonComposablePreviewScanner()
                .scanPackageTrees("com.sedsoftware.tackle.compose.preview")
                .includePrivatePreviews()
                .getPreviews()
                .sortedBy { it.methodName }
            check(previews.isNotEmpty()) { "No screenshot previews discovered" }
            val names = previews.map { it.methodName.removePrefix("Preview") }
            check(names.map { it.lowercase() }.distinct().size == names.size) {
                "Screenshot scene names must be unique on case-insensitive filesystems"
            }
            // Never let a retired candidate-only recording command overwrite approved goldens.
            check(!System.getProperty("app.cash.paparazzi.tackleCandidates").toBoolean()) {
                "DESIGN.3 screenshots were promoted. Remove the candidate flag and run verifyPaparazziDebug."
            }
            val cases = names.zip(previews).flatMap { (name, preview) ->
                listOf("light", "dark").map { theme -> arrayOf<Any>(name, theme, preview) }
            }
            if (System.getProperty("paparazzi.test.verify").toBoolean()) {
                checkGoldens(cases.map { (scene, theme) -> "$scene-$theme" })
            }
            return cases
        }

        private fun checkGoldens(cases: List<String>) {
            val testClass = ScreenTest::class.java
            val prefix = "${testClass.packageName}_${testClass.simpleName}_${ScreenTest::render.name}"
            val expected = cases.mapTo(mutableSetOf()) { "$prefix[$it].png" }
            val directory = File(System.getProperty("paparazzi.snapshot.dir"), "images")
            val orphaned = directory.listFiles().orEmpty()
                .filter { it.extension == "png" && it.name.startsWith("$prefix[") && it.name !in expected }
                .map { it.name }
                .sorted()
            check(orphaned.isEmpty()) { "Remove goldens for deleted screenshot scenes: ${orphaned.joinToString()}" }
        }
    }
}
