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
            check(names.distinct().size == names.size) { "Screenshot scene names must be unique" }
            // Remove each name when promoting its approved light and dark pair.
            // Migrated scenes retain their pre-redesign files until approval. Prefix the
            // candidate case so even record mode cannot overwrite those historical pairs.
            check(names.containsAll(candidates)) { "Missing candidate previews: ${candidates - names.toSet()}" }
            val candidatesOnly = System.getProperty("app.cash.paparazzi.tackleCandidates").toBoolean()
            val cases = names.zip(previews).flatMap { (name, preview) ->
                val scene = if (name in migrated) "Candidate$name" else name
                listOf("light", "dark").map { theme -> arrayOf(scene, theme, preview) }
            }
            if (System.getProperty("paparazzi.test.verify").toBoolean()) {
                val historical = migrated.flatMap { listOf("$it-light", "$it-dark") }
                checkGoldens(cases.map { (scene, theme) -> "$scene-$theme" } + historical)
            }
            return cases.filter { (_, _, preview) ->
                val name = (preview as ComposablePreview<*>).methodName.removePrefix("Preview")
                (name in candidates) == candidatesOnly
            }
        }

        private val migrated = setOf(
            "Preferences", "PreferencesBusy", "PreferencesErrors", "PreferencesCleared",
            "SafetyAccount", "SafetyLists", "SafetyReport",
            "Filters", "FilterRules", "FilterEditor", "FilterKeywordError", "FilterPost",
            "FeaturedTags", "FeaturedTagsEmpty", "FeaturedTagsChangeError", "FeaturedTagsError", "FeaturedTagsSaving",
            "FeaturedTagsSuggestionsError", "ProfileEndorsements", "ProfileEndorsementsChangeError", "ProfileEndorsementsEmpty",
            "ProfileEndorsementsError", "ProfileEndorsementsSaving",
            "AccountProfile", "AccountProfileCollections", "AccountProfileFeaturedTags", "AccountProfileError",
            "ProfileRequestSent", "ProfileFollowSettings", "ProfileFollowError", "ProfileMoved", "ProfileLookupError",
            "Lists", "ListsEmpty", "ListsError", "ListsEditor", "ListsMembers", "ListsMembership",
            "Collections", "CollectionsEditor", "CollectionsRequest", "CollectionsRevoke", "CollectionsUnsupported",
            "ScheduledDetails", "ScheduledInvalidTime", "ScheduledGone", "ScheduledLoadError", "ScheduledSaveError",
            "ScheduledConfirmDelete", "ScheduledConfirmAfterError",
            "ScheduledPosts", "ScheduledEmpty", "ScheduledError", "ScheduledPageError",
            "EditMedia", "EditPoll", "EditPollLocked", "EditLoading", "EditLoadError", "EditSaveError", "EditSaving",
            "CatalogSuggestions",
            "EmojiPickerSheet",
            "CatalogAttachments", "AttachmentDetails", "AttachmentDetailsLoadFailed", "AttachmentDetailsVideoWithoutPreview",
            "PostEditor", "PostEditorScheduled", "PostEditorReply", "PostEditorPoll", "PostEditorUnfinishedPoll",
            "PostEditorUploadingVideo", "PostEditorUploadFailed", "PostEditorProcessingVideo", "PostEditorSendingMedia",
            "PostEditorQuote", "PostEditorQuotePolicy", "InboxEditor", "ReactionsFavourites", "ReactionsBoosts", "ReactionsEmpty", "ProfileFollowers", "ProfileFollowing",
            "HistoryVersions", "HistoryError", "HistoryLoading", "HistoryEmpty",
            // M03.2. Preserve the seven original quote screen pairs.
            "QuotesOwner", "QuotesFiltered", "QuotesConfirmRevoke", "QuotesPageError", "QuotesLoading", "QuotesEmpty", "QuotesError",
            // M02.12. Keep the five historical action/menu pairs intact.
            "CatalogButtons", "AuthorMenu", "ReaderMenu", "TranslationMenu", "ReportPostMenu",
            // D08.8. Keep the original single-description sheet alongside the list variants.
            "AlternateTextSheet",
            // M02.3 also changed the embedded pagination indicator in this catalog.
            "CatalogProgress",
            // D06.9. The catalog renders the same link preview as the post body.
            "CatalogCards",
            // D06.1 / D06.11. Existing scenes that render the shared post body.
            "StatusBoostedAuthor", "HashtagTimeline", "ProfilePosts", "ListTimeline", "DiscoveryTagTimeline", "DiscoveryTagRetry",
            "ThreadPosts", "FilteredStatuses", "ReadingCollapsed", "ReadingExpanded",
            "StatusPoll", "StatusPollRefreshing", "StatusPollResults",
            "StatusUnknownFiles", "StatusVideoWithoutPreview", "StatusImageWithoutPreview", "StatusImageGallery",
            "SnackbarOffline", "SnackbarScheduleError",
            "BookmarksRetry", "FavouritesEmpty", "ListTimelineEmpty", "ProfileMedia", "ProfilePinned", "ProfileReplies",
            "Bookmarks", "Favourites", "ProfileTaggedPosts",
            "ImageViewer", "ImageViewerWithoutCaption", "ImageDownloading", "ImageDownloaded", "ImageDownloadUnknownSize",
            "VideoViewer", "VideoDownloadUnknownSize",
            // D07.2 / D07.4. These existing scenes render MainContent or its bottom bar.
            "HomeTimeline", "HomePositionRetry", "PublicationsLocal", "PublicationsFederated", "PublicationsRemote",
            "ExploreTab", "ExploreResults", "ExploreAccounts", "ExploreLoading", "ExploreEmptyPosts", "ExploreRetry",
            "ExplorePageRetry", "ExploreCollectionResult", "NotificationsTab", "FollowRequests", "FollowRequestNotifications",
            "ProfileTab", "ProfileApprovalEnabled", "ProfileApprovalLoadError", "ProfileApprovalSaveError",
            "ProfileApprovalSaving", "ProfileApprovalLoading", "ProfileLogout", "ProfileEditor", "ProfileEditorUnknown",
            "ProfileEditorLoadError", "ProfileEditorSaveError", "ProfileEditorSaved", "ProfileCollectionConsent", "ProfileDiscovery",
            "Alerts", "AlertsDetails", "AlertsRetry", "AlertsError", "AlertsEmpty", "AlertsRequests", "AlertsRequestDetails",
            "DiscoveryFollowedTags",
            "AlertsPending", "AlertsPolicy", "PushEntry", "DiscoveryTags", "DiscoveryPosts", "DiscoveryLinks",
            "DiscoveryLinkTimeline", "DiscoveryDirectory", "DiscoverySuggestionsRetry",
            "StatusQuoteAccepted", "StatusQuoteRevoked", "StatusQuoteUnavailable",
        )
        private val candidates = migrated + setOf(
            "CandidateFollowQueueProfileRu160", "CandidateFollowQueueProfileEn160",
            "CandidateFollowQueueIncomingRu160", "CandidateFollowQueueIncomingEn160",
            "CandidateFollowQueueHistoryRu160", "CandidateFollowQueueHistoryEn160",
            "CandidateFollowQueueRejectRu160", "CandidateFollowQueueRejectEn160",
            "CandidateFollowQueueOutcomeRu160", "CandidateFollowQueueOutcomeEn160",
            "CandidateFollowQueueInactiveRu160", "CandidateFollowQueueInactiveEn160",
            "CandidateFollowQueuePendingRu160", "CandidateFollowQueuePendingEn160",
            "CandidateFollowQueueUncertainRu160", "CandidateFollowQueueUncertainEn160",
            "CandidateFollowQueueFailedRu160", "CandidateFollowQueueFailedEn160",
            "CandidateFollowQueuePageRetryRu160", "CandidateFollowQueuePageRetryEn160",
            "CandidateFollowQueueReadErrorRu160", "CandidateFollowQueueReadErrorEn160",
            "CandidateFollowQueueEmptyRu160", "CandidateFollowQueueEmptyEn160",
            "CandidateFollowQueueHistoryEmptyRu160", "CandidateFollowQueueHistoryEmptyEn160",
            "CandidatePolicyDraftRu160", "CandidatePolicyDraftEn160",
            "CandidatePolicyChoicesRu160", "CandidatePolicyChoicesEn160",
            "CandidatePolicyDiscardRu160", "CandidatePolicyDiscardEn160",
            "CandidatePolicyRefreshRu160", "CandidatePolicyRefreshEn160",
            "CandidatePolicySaveErrorRu160", "CandidatePolicySaveErrorEn160",
            "CandidatePolicyReconcileRu160", "CandidatePolicyReconcileEn160",
            "CandidatePolicyLoadingRu160", "CandidatePolicyLoadingEn160",
            "CandidatePolicyReadErrorRu160", "CandidatePolicyReadErrorEn160",
            "CandidatePolicyUnsupportedRu160", "CandidatePolicyUnsupportedEn160",
            "CandidatePolicySavingRu160", "CandidatePolicySavingEn160",
            "CandidateRequestQueueRu160", "CandidateRequestQueueEn160",
            "CandidateRequestSelectedRu160", "CandidateRequestSelectedEn160",
            "CandidateRequestRejectRu160", "CandidateRequestRejectEn160",
            "CandidateRequestBulkAcceptRu160", "CandidateRequestBulkAcceptEn160",
            "CandidateRequestBulkRejectRu160", "CandidateRequestBulkRejectEn160",
            "CandidateRequestReconcileRu160", "CandidateRequestReconcileEn160",
            "CandidateRequestPageRetryRu160", "CandidateRequestPageRetryEn160",
            "CandidateRequestPendingRu160", "CandidateRequestPendingEn160",
            "CandidateAlertRowsMixedRu160", "CandidateAlertRowsMixedEn160",
            "CandidateAlertRowsParticipantsRu160", "CandidateAlertRowsParticipantsEn160",
            "CandidateAlertRowsMissingRu160", "CandidateAlertRowsMissingEn160",
            "CandidateAlertRowsLegacyRu160", "CandidateAlertRowsLegacyEn160",
            "CandidateAlertRowsWarningRu160", "CandidateAlertRowsWarningEn160",
            "CandidateAlertRowsNoticesRu160", "CandidateAlertRowsNoticesEn160",
            "CandidateAlertsFeedRu160",
            "CandidateAlertsFeedEn160",
            "CandidateAlertsQueuesRu160",
            "CandidateAlertsQueuesEn160",
            "CandidateAlertsClearRu160",
            "CandidateAlertsClearEn160",
            "CandidateAlertsAllMenuRu160",
            "CandidateAlertsAllMenuEn160",
            "CandidateAlertsFilteredMenuRu160",
            "CandidateAlertsFilteredMenuEn160",
            "CandidateAlertsZeroEn160",
            "CandidateAlertsUnknownEn160",
            "CandidatePreferencesLoadFailed", "CandidatePreferencesCacheFailed", "CandidatePreferencesConfirm",
            "CandidatePreferencesAccountRu160", "CandidatePreferencesAccountEn160",
            "CandidatePreferencesRetryRu160", "CandidatePreferencesRetryEn160",
            "CandidatePreferencesClearedRu160", "CandidatePreferencesClearedEn160",
            "CandidatePreferencesConfirmRu160", "CandidatePreferencesConfirmEn160",
            "CandidateReportConfirm", "CandidateReportConfirmRu160", "CandidateReportConfirmEn160",
            "CandidateReportNoPostsRu160", "CandidateReportNoPostsEn160",
            "CandidateReportUnconfirmedRu160", "CandidateReportUnconfirmedEn160",
            "CandidateReportReadFailedRu160", "CandidateReportReadFailedEn160",
            "CandidateReportSentRu160", "CandidateReportSentEn160",
            "CandidateReportProfile", "CandidateReportFromPost", "CandidateReportExpanded",
            "CandidateReportRemoved", "CandidateReportNoOthers", "CandidateReportFormRu160",
            "CandidateReportFormEn160", "CandidateReportEvidenceRu160", "CandidateReportEvidenceEn160",
            "CandidateReportOpenRu160", "CandidateReportOpenEn160", "CandidateReportEmptyRu160",
            "CandidateReportEmptyEn160", "CandidateReportRetryRu160", "CandidateReportRetryEn160",
            "CandidateSafetyLocal", "CandidateSafetyEmpty", "CandidateSafetyMutedRu160",
            "CandidateSafetyMutedEn160", "CandidateSafetyPageRetryRu160", "CandidateSafetyPageRetryEn160",
            "CandidateSafetyLoadErrorRu160", "CandidateSafetyLoadErrorEn160", "CandidateSafetyUnknownRu160",
            "CandidateSafetyUnknownEn160", "CandidateSafetyBlockedRu160", "CandidateSafetyBlockedEn160",
            "CandidateSafetyBlockAccountRu160", "CandidateSafetyBlockAccountEn160", "CandidateSafetyBlockDomainRu160",
            "CandidateSafetyBlockDomainEn160", "CandidateSafetyUnmuteRu160", "CandidateSafetyUnmuteEn160",
            "CandidateSafetyCheckRu160", "CandidateSafetyCheckEn160",
            "CandidateFilterNewRu160", "CandidateFilterTimedRu160", "CandidateFilterDurationRu160",
            "CandidateFilterKeywordRu160", "CandidateFilterPostLinkRu160", "CandidateFilterDialogRu160",
            "CandidateFilterNewEn160", "CandidateFilterTimedEn160", "CandidateFilterDurationEn160",
            "CandidateFilterKeywordEn160", "CandidateFilterPostLinkEn160", "CandidateFilterDialogEn160",
            "CandidateFilterCatalogRu160", "CandidateFilterOpenRetryRu160", "CandidateFilterPostsRu160",
            "CandidateFilterWordsRu160", "CandidateFilterNoRulesRu160", "CandidateFilterListRetryRu160",
            "CandidateFilterCatalogEn160", "CandidateFilterOpenRetryEn160", "CandidateFilterPostsEn160",
            "CandidateFilterWordsEn160", "CandidateFilterNoRulesEn160", "CandidateFilterListRetryEn160",
            "CandidateFeaturedTagsRu160", "CandidateFeaturedInputRu160", "CandidateFeaturedRemovalRu160",
            "CandidateFeaturedTagsEn160", "CandidateFeaturedInputEn160", "CandidateFeaturedRemovalEn160",
            "CandidateEndorsementsRu160", "CandidateEndorsementInputRu160", "CandidateEndorsementRemovalRu160",
            "CandidateEndorsementsEn160", "CandidateEndorsementInputEn160", "CandidateEndorsementRemovalEn160",
            "CandidateProfileLinks", "CandidateProfileLinksRu160", "CandidateProfileLinksEn160",
            "CandidateProfileReaders", "CandidateProfileTagsRu160",
            "CandidateProfileAvatarRu160", "CandidateProfileHeaderEn160",
            "CandidateProfilePhotoErrorRu160", "CandidateProfilePhotoDeleteEn160",
            "CandidateProfileFieldsEmpty", "CandidateProfileFieldsOverLimit", "CandidateProfileFieldAddRu160",
            "CandidateProfileFieldsRu160", "CandidateProfileFieldsEn160",
            "CandidateProfileDiscoveryUnknownRu160", "CandidateProfileDiscoveryUnknownEn160",
            "CandidateProfileDiscoveryOnRu160", "CandidateProfileDiscoveryOffEn160",
            "CandidateProfileDiscoveryUnavailableRu160", "CandidateProfileDiscoveryUnsupportedEn160",
            "CandidateProfileEditorSaving", "CandidateProfileEditorReading",
            "CandidateProfileEditorReloadRu160", "CandidateProfileEditorReloadEn160",
            "CandidateProfileEditorWriteRu160", "CandidateProfileEditorWriteEn160",
            "CandidateNoteHiddenRu160", "CandidateNoteHiddenEn160",
            "CandidateNoteSheetRu160", "CandidateNoteDialogEn160",
            "CandidateNoteErrorRu160", "CandidateNoteDeleteEn160",
            "CandidateNoteDiscardRu160", "CandidateFollowerMutualRu160",
            "CandidateFollowerMutualEn160", "CandidateFollowerErrorEn160",
            "CandidateFollowOpen", "CandidateFollowPrivateRu160", "CandidateFollowRemoteEn160",
            "CandidateFollowActiveRu160", "CandidateFollowActiveEn160", "CandidateFollowMenuRu160",
            "CandidateFollowDropdownEn160", "CandidateFollowWithdrawRu160", "CandidateFollowUnfollowEn160",
            "CandidateFollowSettingsRu160", "CandidateFollowAllEn160", "CandidateFollowFailedRu160",
            "CandidateFollowCheck", "CandidateFollowDiscardEn160", "CandidateFollowLanguagesRu160",
            "CandidateFollowCodeEn160", "CandidateFollowKeyboardRu160", "CandidateFollowEmptyEn160",
            "CandidateSectionsPosts", "CandidateSectionsReplies", "CandidateSectionsMedia", "CandidateSectionsPinned",
            "CandidateSectionsMediaLoading", "CandidateSectionsPinnedEmpty", "CandidateSectionsPinnedError",
            "CandidateSectionsRepliesRu160", "CandidateSectionsRepliesEn160", "CandidateSectionsErrorRu160",
            "CandidateSectionsErrorEn160", "CandidateSectionsMenuRu160", "CandidateSectionsMenuEn160",
            "CandidatePublicSkeleton", "CandidatePublicCover", "CandidatePublicPartial", "CandidatePublicLoading",
            "CandidatePublicMovedRu160", "CandidatePublicMovedEn160", "CandidatePublicErrorRu160", "CandidatePublicErrorEn160",
            "CandidatePublicPartialRu160", "CandidatePublicPartialEn160",
            "CandidateProfileTabRu160", "CandidateProfileTabEn160", "CandidateProfileLookupRu160",
            "CandidateProfileLookupEn160", "CandidateProfileLogoutRu160", "CandidateProfileApprovalEn160",
            "CandidatePickerDialog", "CandidatePickerEmpty", "CandidatePickerLoading", "CandidatePickerReadError",
            "CandidatePickerEn160", "CandidatePickerRu160", "CandidatePickerPendingRu160",
            "CandidatePickerFailureEn160", "CandidatePickerCheckRu160",
            "CandidateListEditorNew", "CandidateListEditorReplies", "CandidateListEditorTitleOnly",
            "CandidateListEditorBlank", "CandidateListEditorSaving", "CandidateListEditorError",
            "CandidateListEditorCheck", "CandidateListEditorEn160", "CandidateListEditorRu160",
            "CandidateListEditorKeyboardEn160", "CandidateListEditorKeyboardRu160", "CandidateListEditorDialog",
            "CandidateListEditorDelete", "CandidateListEditorDiscard", "CandidateMembersEmpty",
            "CandidateMembersLoading", "CandidateMembersError", "CandidateMembersPageError",
            "CandidateMembersEn160", "CandidateMembersRu160", "CandidateMembersConfirm",
            "CandidateMembersFailureRu160", "CandidateMembersCheckEn160",
            "CandidateListsManage", "CandidateListsUnsupported", "CandidateListsLoading",
            "CandidateListsEn160", "CandidateListsRu160", "CandidateListsManageEn160", "CandidateListsManageRu160",
            "CandidateListTimelineEn160", "CandidateListTimelineRu160", "CandidateListTimelineShortEn160", "CandidateListTimelineRetry",
            "CandidateCollectionAddDialog", "CandidateCollectionDenied", "CandidateCollectionLookupError",
            "CandidateCollectionSendError", "CandidateCollectionCheckMember", "CandidateCollectionPickerPaused",
            "CandidateCollectionPickerEn160", "CandidateCollectionPickerRu160",
            "CandidateCollectionNew", "CandidateCollectionEdit", "CandidateCollectionLimits",
            "CandidateCollectionPaused", "CandidateCollectionSaving", "CandidateCollectionDiscardRu160",
            "CandidateCollectionEditorRu160", "CandidateCollectionEditorEn160",
            "CandidateCollectionKeyboardRu160", "CandidateCollectionKeyboardEn160",
            "CandidateCollectionsEmpty", "CandidateCollectionsFeatured", "CandidateCollectionsPageRetry",
            "CandidateCollectionsOwner", "CandidateCollectionsHidden", "CandidateCollectionsManage", "CandidateCollectionsGuest",
            "CandidateCollectionsEn160", "CandidateCollectionsRu160", "CandidateCollectionManageEn160", "CandidateCollectionManageRu160",
            "CandidateDiscoveryActionsRu160", "CandidateDiscoveryActionsEn160", "CandidateDiscoveryUnsupported",
            "CandidateDiscoveryHiddenRu160", "CandidateDiscoveryPostsEn160", "CandidateDiscoveryPostsRu160",
            "CandidateDiscoveryExpired", "CandidateDiscoveryPageRetry",
            "CandidateTagLongRu160", "CandidateTagLongEn160", "CandidateTagNoHistory", "CandidateTagDetailsRetry",
            "CandidateTagPageRetry", "CandidateFollowedRu160", "CandidateFollowedEn160", "CandidateFollowedNoHistory",
            "CandidateSearchOverview", "CandidateSearchEn160", "CandidateSearchRu160", "CandidateSearchRail",
            "CandidateExploreEn160", "CandidateExploreRu160", "CandidateDirectoryEn160", "CandidateDirectoryRu160",
            "CandidateDirectoryFiltersEn160", "CandidateDirectoryFiltersRu160", "CandidateDirectoryLoading",
            "CandidateDirectoryUnavailable", "CandidateDirectoryRetry", "CandidateDirectoryPageRetry",
            "CandidateSuggestionsEmpty", "CandidateSuggestions",
            "CandidateScheduledDetailsLoading", "CandidateScheduledDetailsSaving", "CandidateScheduledDetailsRetry",
            "CandidateScheduledDetailsRu160", "CandidateScheduledDetailsEn160",
            "CandidateScheduledLoading", "CandidateScheduledAppending", "CandidateScheduledEn160", "CandidateScheduledRu160",
            "CandidateEditText", "CandidateEditLimit", "CandidateEditUnavailable", "CandidateEditMediaRu160",
            "CandidateEditPollEn160", "CandidateEditDiscardRu160",
            "CandidateEditorScheduleRu160", "CandidateEditorScheduleErrorEn160",
            "CandidateEditorScheduleCalendarEn160", "CandidateEditorScheduleAppliedRu160",
            "CandidateEditorLanguageRecentRu160", "CandidateEditorLanguageListEn160",
            "CandidateEditorLanguageSearchRu160", "CandidateEditorLanguageEmptyEn160",
            "CandidateEditorHintsRu160", "CandidateEditorHintsEn160", "CandidateEditorHintsDesktop", "CandidateEditorEmojiLimit",
            "CandidateEmojiPanelRu160", "CandidateEmojiSearchEn160", "CandidateEmojiEmptyRu160",
            "CandidatePhotos411", "CandidatePhotos402", "CandidatePhotosRu160", "CandidatePhotosEn160",
            "CandidatePhotoSingle", "CandidatePhotosSix", "CandidateAudioReady", "CandidateAttachmentFocus",
            "CandidateAttachmentRetryRu160", "CandidateAttachmentAudioEn160", "CandidateAttachmentSaving", "CandidateAttachmentLoading",
            "CandidateEditorWarningEmpty", "CandidateEditorWarningRu160", "CandidateEditorWarningConfirmEn160",
            "CandidateEditorPollRu160", "CandidateEditorPollLimit", "CandidateEditorPollNoDuration",
            "CandidateEditorPollSettingsRu160", "CandidateEditorPollSettingsEn160",
            "CandidateEditorAudience", "CandidateEditorPolicy", "CandidateEditorAudienceRu160", "CandidateEditorPolicyEn160",
            "CandidateEditorDirectRu160", "CandidateEditorMissingRecipient", "CandidateEditorQuoteEn160", "CandidateEditorQuotePrivate", "CandidateEditorQuoteUnsupported",
            "CandidatePostEditorAddress", "CandidatePostEditorThreshold", "CandidatePostEditorExact", "CandidatePostEditorUnknown", "CandidatePostEditorRu160", "CandidatePostEditorEn160", "CandidateWindowCloseEditor",
            "CandidateVideoLoading", "CandidateVideoFailure",
            "CandidateVideoPaused", "CandidateVideoGifv", "CandidateVideoHidden", "CandidateVideoRu160", "CandidateVideoEn160",
            "CandidateImageGalleryRu160", "CandidateImageGalleryEn160",
            "CandidateImageGallery", "CandidateImageGalleryMissingAlt", "CandidateImageGalleryHidden",
            "CandidateReactionsLoading", "CandidateReactionsError", "CandidateReactionsPageLoading",
            "CandidateReactionsRu160", "CandidateReactionsEn160",
            "HistorySingle", "HistoryWarnings", "HistoryLong", "HistoryRu160", "HistoryEn160",
            "QuotesLimited", "QuotesBusy", "QuotesRetry", "QuotesCheck", "QuotesRu160", "QuotesEn160", "QuotesSheet", "QuotesDropdown",
            "ThreadNoVisibleReplies", "ThreadRu160", "ThreadEn160",
            "PostDelete", "PostDeleteFailure", "PostCounts",
            "StatusAudio", "StatusMediaRu160", "StatusMediaEn160",
            "StatusPhotosTwo", "StatusPhotosThree", "StatusPhotosFour", "StatusPhotosFive", "StatusPhotosSeven",
            "StatusPortraitTop", "StatusPortraitCenter", "StatusPortraitBottom",
            "StatusWarnings", "StatusWarningsRu160", "StatusWarningsEn160",
            "AlternateTextSparse", "AlternateTextFifth", "CandidateAlternateTextVideo",
            "CandidateAlternateTextRu160", "CandidateAlternateTextEn160", "CandidateAlternateTextLong",
            "StatusPollChoices", "StatusPollSubmission", "StatusPollOwn", "StatusPollClosed", "StatusPollHidden",
            "StatusPollRu160", "StatusPollEn160",
            "StatusCardsEn160", "StatusCardsRu160", "StatusQuoteStates", "StatusLinkVariants",
            "StatusContexts", "StatusNarrow160",
            "WindowCloseProfile", "WindowCloseSaving",
            "HomeIconRail", "HomeLabelledRail", "HomeRailLargeText",
            "HomeFirstLoad", "HomeEmptyFeed", "HomeFirstFailure", "HomeRefreshFailure", "HomePageFailure", "HomePageLoading",
            "HomeToTop", "HomeBackToReading", "HomeBackToReading160",
            "HomeOverflowZero", "HomeOverflow99", "HomeOverflow100",
            "PublicationsLocal160", "PublicationsRemoteEmpty160", "PublicationsRemoteRetry",
            "BookmarksEmpty", "FavouritesRetry", "ProfileTaggedPostsEmpty", "ProfileTaggedPostsRetry",
            "CatalogMulberry", "CatalogMulberryType", "CatalogMulberryType130", "CatalogMulberryType160", "CatalogMulberryIcons",
            "CatalogMulberryButtons", "CatalogMulberryFields", "CatalogMulberryChoices", "CatalogMulberryControls160", "CatalogMulberryFocus",
            "CatalogMulberryDropdown", "CatalogMulberrySheet160", "CatalogMulberryMessages",
            "CatalogMulberryLoading", "CatalogMulberryEmpty", "CatalogMulberryFailure160",
            "CatalogMulberrySections", "CatalogMulberryPage160",
        )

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
