package com.sedsoftware.tackle.editor.integration

import kotlinx.datetime.LocalDateTime
import com.sedsoftware.tackle.editor.ScheduleRequest
import com.sedsoftware.tackle.editor.PostSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.EditorComponent.Draft
import com.sedsoftware.tackle.editor.EditorComponent.Model
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.integration.EditorAttachmentsComponentPreview
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.emojis.EditorEmojisComponent
import com.sedsoftware.tackle.editor.emojis.integration.EditorEmojisComponentPreview
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import com.sedsoftware.tackle.editor.header.integration.EditorHeaderComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.integration.EditorPollComponentPreview
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.warning.EditorWarningComponent
import com.sedsoftware.tackle.editor.warning.integration.EditorWarningComponentPreview

class EditorComponentPreview(
    attachments: List<AttachedFile> = emptyList(),
    attachmentsButtonAvailable: Boolean = true,
    attachmentsContentVisible: Boolean = false,
    emojis: List<CustomEmoji> = emptyList(),
    emojisButtonAvailable: Boolean = false,
    emojisContentVisible: Boolean = false,
    avatar: String = "",
    nickname: String = "",
    domain: String = "",
    recommendedLocale: AppLocale = AppLocale.empty(),
    selectedLocale: AppLocale = AppLocale.empty(),
    availableLocales: List<AppLocale> = emptyList(),
    localePickerAvailable: Boolean = false,
    localePickerDisplayed: Boolean = false,
    statusVisibility: StatusVisibility = StatusVisibility.PUBLIC,
    statusVisibilityPickerDisplayed: Boolean = false,
    pollOptions: List<PollChoiceOption> = emptyList(),
    multiselectEnabled: Boolean = false,
    duration: PollDuration = PollDuration.FIVE_MINUTES,
    availableDurations: List<PollDuration> = listOf(duration),
    durationPickerVisible: Boolean = false,
    insertionAvailable: Boolean = false,
    deletionAvailable: Boolean = false,
    pollButtonAvailable: Boolean = true,
    pollContentVisible: Boolean = false,
    warningText: String = "",
    warningContentVisible: Boolean = false,
    statusText: String = "",
    statusCharactersLeft: Int = -1,
    suggestions: List<EditorInputHintItem> = emptyList(),
    schedule: PostSchedule? = null,
    replyAuthor: String? = null,
    sendingActive: Boolean = false,
    quoteTarget: QuoteTarget? = null,
    quotesSupported: Boolean = false,
    quoteApprovalPolicy: String? = null,
    sendButtonAvailable: Boolean = statusText.isNotEmpty() || attachments.isNotEmpty(),
    direct: Boolean = false,
    statusCharactersLimit: Int = if (statusCharactersLeft >= 0) PREVIEW_CHARACTER_LIMIT else -1,
    maxPollOptions: Int = 4,
    hidePollTotals: Boolean = false,
    insertionOverflow: Int = 0,
) : EditorComponent {
    override val backHandler = com.arkivanov.essenty.backhandler.BackDispatcher()
    override fun dismissHints() = Unit
    override val emojiQuery = MutableStateFlow<String?>(null)
    override fun onEmojiQuery(query: String?) = Unit

    override val attachments: EditorAttachmentsComponent =
        EditorAttachmentsComponentPreview(
            attachments = attachments,
            attachmentsButtonAvailable = attachmentsButtonAvailable && quoteTarget == null && !pollContentVisible,
            attachmentsContentVisible = attachmentsContentVisible,
        )

    override val emojis: EditorEmojisComponent =
        EditorEmojisComponentPreview(
            emojis = emojis,
            emojisButtonAvailable = emojisButtonAvailable,
            emojisContentVisible = emojisContentVisible,
        )

    override val header: EditorHeaderComponent =
        EditorHeaderComponentPreview(
            avatar = avatar,
            nickname = nickname,
            domain = domain,
            recommendedLocale = recommendedLocale,
            selectedLocale = selectedLocale,
            availableLocales = availableLocales,
            localePickerAvailable = localePickerAvailable,
            localePickerDisplayed = localePickerDisplayed,
            statusVisibility = if (direct) StatusVisibility.DIRECT else statusVisibility,
            statusVisibilityPickerDisplayed = statusVisibilityPickerDisplayed,
            sendButtonAvailable = sendButtonAvailable,
        )

    override val poll: EditorPollComponent =
        EditorPollComponentPreview(
            options = pollOptions,
            maxOptions = maxPollOptions,
            hideTotalsEnabled = hidePollTotals,
            multiselectEnabled = multiselectEnabled,
            duration = duration,
            availableDurations = availableDurations,
            durationPickerVisible = durationPickerVisible,
            insertionAvailable = insertionAvailable,
            deletionAvailable = deletionAvailable,
            pollButtonAvailable = pollButtonAvailable && quoteTarget == null,
            pollContentVisible = pollContentVisible,
        )

    override val warning: EditorWarningComponent =
        EditorWarningComponentPreview(
            warningText = warningText,
            warningContentVisible = warningContentVisible,
        )

    override val model: Value<Model> =
        MutableValue(
            Model(
                statusText = statusText,
                publicDomain = domain,
                insertionOverflow = insertionOverflow,
                statusTextSelection = (statusText.length to statusText.length),
                statusCharactersLeft = statusCharactersLeft,
                statusCharactersLimit = statusCharactersLimit,
                suggestions = suggestions,
                scheduleRequest = null,
                schedule = schedule,
                sending = sendingActive,
                replyAuthor = replyAuthor,
                replyVisibility = if (direct) StatusVisibility.DIRECT else statusVisibility.takeIf { replyAuthor != null },
                quoteTarget = quoteTarget,
                quotesSupported = quotesSupported,
                quoteApprovalPolicy = quoteApprovalPolicy,
            )
        )

    override val attachmentDetailsDialog: Value<ChildSlot<Unit, EditorAttachmentDetailsComponent>> =
        MutableValue(ChildSlot())

    override val discardRequest = MutableValue(com.sedsoftware.tackle.editor.EditorCloseState.DiscardState())
    override fun resolveDiscard(request: Any, discard: Boolean) = Unit

    override fun draftForClose(watch: (Value<*>) -> Unit): Draft {
        watch(model)
        return when {
            model.value.sending -> Draft.Sending
            attachments.model.value.attachments.isNotEmpty() -> Draft.WithAttachments
            model.value.statusText.isNotEmpty() || model.value.schedule != null -> Draft.Changed
            else -> Draft.Clean
        }
    }

    override fun invalidateQuote() = Unit
    override val canAcceptFiles: Boolean get() = false

    override fun onTextInput(text: String, selection: Pair<Int, Int>) = Unit
    override fun onEmojiSelect(emoji: CustomEmoji) = Unit
    override fun onInputHintSelect(hint: EditorInputHintItem) = Unit
    override fun onPollButtonClick() = Unit
    override fun onEmojisButtonClick() = Unit
    override fun onWarningButtonClick() = Unit
    override fun openSchedule() = Unit
    override fun dismissSchedule(request: ScheduleRequest) = Unit
    override fun applySchedule(request: ScheduleRequest, local: LocalDateTime) = Unit
    override fun resetSchedule(schedule: PostSchedule) = Unit
    override fun onQuoteApprovalPolicySelect(policy: String?) = Unit
    override fun onSendButtonClick(renderedSchedule: PostSchedule?, renderedRevision: Long) = Unit
    override fun onBackButtonClick() = Unit
}

private const val PREVIEW_CHARACTER_LIMIT = 500
