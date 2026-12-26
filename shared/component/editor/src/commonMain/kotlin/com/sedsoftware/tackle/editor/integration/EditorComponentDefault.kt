package com.sedsoftware.tackle.editor.integration

import kotlinx.datetime.LocalDateTime
import com.sedsoftware.tackle.editor.ScheduleRequest
import com.sedsoftware.tackle.editor.PostSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.EditorComponent.Draft
import com.sedsoftware.tackle.editor.EditorComponent.Model
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.integration.EditorAttachmentsComponentDefault
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentDefault
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.editor.domain.EditorManager
import com.sedsoftware.tackle.editor.emojis.EditorEmojisComponent
import com.sedsoftware.tackle.editor.emojis.integration.EditorEmojisComponentDefault
import com.sedsoftware.tackle.editor.extension.hasRecipient
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import com.sedsoftware.tackle.editor.header.integration.EditorHeaderComponentDefault
import com.sedsoftware.tackle.editor.integration.attachments.EditorAttachmentDetailsComponentApi
import com.sedsoftware.tackle.editor.integration.attachments.EditorAttachmentsComponentApi
import com.sedsoftware.tackle.editor.integration.emojis.EditorEmojisComponentApi
import com.sedsoftware.tackle.editor.integration.emojis.EditorEmojisComponentDatabase
import com.sedsoftware.tackle.editor.integration.emojis.EditorEmojisComponentSettings
import com.sedsoftware.tackle.editor.integration.header.EditorHeaderComponentSettings
import com.sedsoftware.tackle.editor.integration.header.EditorHeaderComponentTools
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.integration.EditorPollComponentDefault
import com.sedsoftware.tackle.editor.poll.model.acceptsPoll
import com.sedsoftware.tackle.editor.store.EditorStore
import com.sedsoftware.tackle.editor.store.EditorStore.Label
import com.sedsoftware.tackle.editor.store.EditorStoreProvider
import com.sedsoftware.tackle.editor.warning.EditorWarningComponent
import com.sedsoftware.tackle.editor.warning.integration.EditorWarningComponentDefault
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

class EditorComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: EditorComponentGateways.Api,
    private val database: EditorComponentGateways.Database,
    private val settings: EditorComponentGateways.Settings,
    private val tools: EditorComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val editorOutput: (ComponentOutput) -> Unit,
    private val reply: ReplyTarget? = null,
    private val quoteTarget: QuoteTarget? = null,
    direct: Boolean = false,
) : EditorComponent, ComponentContext by componentContext {

    private var destroyed = false

    override val attachments: EditorAttachmentsComponentDefault =
        EditorAttachmentsComponentDefault(
            componentContext = childContext(key = "Editor attachments"),
            storeFactory = storeFactory,
            api = EditorAttachmentsComponentApi(api),
            canEdit = ::canChangeAttachments,
            dispatchers = dispatchers,
            output = ::onChildOutput,
        )

    override val emojis: EditorEmojisComponent =
        EditorEmojisComponentDefault(
            componentContext = childContext(key = "Editor emojis"),
            storeFactory = storeFactory,
            api = EditorEmojisComponentApi(api),
            database = EditorEmojisComponentDatabase(database),
            settings = EditorEmojisComponentSettings(settings),
            dispatchers = dispatchers,
            output = ::onChildOutput,
        )

    private val preferences = settings.preferences

    private val replyVisibility = if (direct || reply?.visibility == StatusVisibility.UNKNOWN) {
        StatusVisibility.DIRECT
    } else {
        reply?.visibility
    }

    override val header: EditorHeaderComponent =
        EditorHeaderComponentDefault(
            canEdit = ::canEdit,
            componentContext = childContext(key = "Editor header"),
            storeFactory = storeFactory,
            settings = EditorHeaderComponentSettings(settings),
            tools = EditorHeaderComponentTools(tools),
            replyVisibility = replyVisibility ?: quoteTarget?.visibility?.takeIf { it == StatusVisibility.PRIVATE },
            allowDirect = quoteTarget == null,
            onVisibilityChanged = ::updateSendingAvailability,
            preferences = preferences,
            dispatchers = dispatchers,
            output = ::onChildOutput,
        )

    override val poll: EditorPollComponent =
        EditorPollComponentDefault(
            canEdit = ::canEdit,
            componentContext = childContext(key = "Editor poll"),
            storeFactory = storeFactory,
            dispatchers = dispatchers,
        )

    override val warning: EditorWarningComponent =
        EditorWarningComponentDefault(
            canEdit = ::canEdit,
            componentContext = childContext(key = "Editor warning"),
            storeFactory = storeFactory,
            dispatchers = dispatchers,
        )

    private val attachmentsModel: EditorAttachmentsComponent.Model get() = attachments.model.value
    private val headerModel: EditorHeaderComponent.Model get() = header.model.value
    private val pollModel: EditorPollComponent.Model get() = poll.model.value
    private val warningModel: EditorWarningComponent.Model get() = warning.model.value
    private val editorModel: Model get() = model.value

    private val initialText = reply?.recipients.orEmpty().joinToString("") { "@$it " }
    private val initialVisibility = headerModel.statusVisibility

    private val store: EditorStore =
        instanceKeeper.getStore {
            EditorStoreProvider(
                storeFactory = storeFactory,
                manager = EditorManager(api, database, tools),
                currentSession = settings::isCurrentSession,
                preferences = preferences,
                initialText = initialText,
                fixedDirect = replyVisibility == StatusVisibility.DIRECT,
                target = quoteTarget,
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
            ).create()
        }

    override val model: Value<Model> = store.asValue().map {
        stateToModel(it).copy(
            replyAuthor = reply?.author,
            replyVisibility = replyVisibility,
            sourceUnavailable = it.sourceUnavailable,
            quoteTarget = if (it.sourceUnavailable) quoteTarget?.copy(id = "", acct = "") else quoteTarget,
        )
    }

    init {
        val back = BackCallback { onBackButtonClick() }
        backHandler.register(back)
        val scope = CoroutineScope(dispatchers.main)

        scope.launch {
            store.labels.collect { label ->
                if (!settings.isCurrentSession()) return@collect
                when (label) {
                    is Label.InstanceConfigLoaded -> {
                        attachments.updateInstanceConfig(label.config)
                        poll.updateInstanceConfig(label.config)
                        updateSendingAvailability()
                    }

                    is Label.TextUpdated -> {
                        updateSendingAvailability()
                    }

                    is Label.StatusSent -> {
                        editorOutput(ComponentOutput.StatusEditor.StatusPublished(label.status))
                    }

                    is Label.ScheduledStatusSent -> {
                        editorOutput(ComponentOutput.StatusEditor.ScheduledStatusPublished(label.status))
                    }

                    is Label.ErrorCaught -> {
                        if (canEdit()) {
                            attachments.setSubmissionActive(false)
                            updateSendingAvailability()
                        }
                        editorOutput(ComponentOutput.Common.ErrorCaught(label.throwable))
                    }
                }
            }
        }

        lifecycle.doOnDestroy {
            destroyed = true
            backHandler.unregister(back)
            scope.cancel()
        }

        val warningSubscription = warning.model.subscribe { model ->
            val text = model.text.takeIf { model.warningContentVisible && it.isNotBlank() }.orEmpty()
            if (text != store.state.spoilerText) store.accept(EditorStore.Intent.WarningChanged(text))
            updateSendingAvailability()
        }
        var pollVisible: Boolean? = null
        val pollSubscription = poll.model.subscribe {
            if (pollVisible != it.pollContentVisible) {
                pollVisible = it.pollContentVisible
                attachments.changeComponentAvailability(!it.pollContentVisible && quoteTarget == null)
            }
            updateSendingAvailability()
        }
        lifecycle.doOnDestroy {
            warningSubscription.cancel()
            pollSubscription.cancel()
        }
        attachments.setSubmissionActive(store.state.sendingActive)
        store.accept(EditorStore.Intent.FetchCachedInstanceInfo)
    }

    private val attachmentDetailsNavigation: SlotNavigation<AttachmentDetailsConfig> = SlotNavigation()

    private val _attachmentDetailsSlot: Value<ChildSlot<AttachmentDetailsConfig, EditorAttachmentDetailsComponent>> =
        childSlot(
            source = attachmentDetailsNavigation,
            serializer = null,
            handleBackButton = false,
            childFactory = ::attachmentDetailsFactory,
        )

    override val attachmentDetailsDialog: Value<ChildSlot<*, EditorAttachmentDetailsComponent>> = _attachmentDetailsSlot

    override fun draftForClose(watch: (Value<*>) -> Unit): Draft {
        if (editorModel.sending) {
            watch(model.map { it.sending })
            return Draft.Sending
        }
        watch(model.map { it.copy(suggestions = emptyList(), insertionOverflow = 0) })
        val picker = editorModel.scheduleRequest
        picker?.let { watch(it.input.revision) }
        watch(header.model)
        watch(warning.model)
        watch(poll.model)
        watch(attachments.model)
        watch(attachmentDetailsDialog)
        attachmentDetailsDialog.value.child?.instance?.let {
            watch(it.model)
            if (it.model.value.saving) return Draft.Sending
        }
        return when {
            attachmentsModel.attachments.isNotEmpty() -> Draft.WithAttachments
            picker?.input?.revision?.value?.changed == true -> Draft.Changed
            editorModel.statusText != initialText || editorModel.schedule != null -> Draft.Changed
            headerModel.statusVisibility != initialVisibility ||
                !headerModel.selectedLocale.languageCode.equals(
                    headerModel.recommendedLocale.languageCode, ignoreCase = true,
                ) -> Draft.Changed
            editorModel.quotesSupported && editorModel.quoteApprovalPolicy != initialPolicy -> Draft.Changed
            warningModel.text.isNotEmpty() || pollChanged() -> Draft.Changed
            else -> Draft.Clean
        }
    }

    private val initialPolicy = store.state.quoteApprovalPolicy

    private fun pollChanged(): Boolean = with(pollModel) {
        pollContentVisible || options.any { it.text.isNotEmpty() } || options.size > 2 ||
            multiselectEnabled || hideTotalsEnabled || durationEdited
    }

    private fun canEdit(): Boolean = discardRequest.value.request == null && editingAllowed()

    private fun editingAllowed(): Boolean =
        !destroyed && settings.isCurrentSession() && !store.state.sendingActive && store.state.scheduleRequest == null

    private fun edit(intent: EditorStore.Intent) {
        if (canEdit()) store.accept(intent)
    }

    private fun canChangeAttachments(): Boolean =
        canEdit() && quoteTarget == null && !pollModel.pollContentVisible && attachmentDetailsDialog.value.child == null

    override val canAcceptFiles: Boolean get() = canChangeAttachments() && attachmentsModel.attachmentsButtonAvailable

    override fun onTextInput(text: String, selection: Pair<Int, Int>) {
        // Losing IME focus to the sheet may deliver a late collapsed selection.
        if (canEdit() && !headerModel.statusVisibilityPickerDisplayed) {
            store.accept(EditorStore.Intent.OnTextInput(text, selection))
        }
    }

    override fun onEmojiSelect(emoji: CustomEmoji) {
        edit(EditorStore.Intent.OnEmojiSelected(emoji))
    }

    override fun dismissHints() = edit(EditorStore.Intent.DismissHints)

    override fun onInputHintSelect(hint: EditorInputHintItem) {
        edit(EditorStore.Intent.OnInputHintSelected(hint))
    }

    override fun onPollButtonClick() {
        if (!canEdit() || quoteTarget != null || !pollModel.pollButtonAvailable) return
        if (pollModel.pollContentVisible || attachmentsModel.attachments.isEmpty()) poll.toggleComponentVisibility()
    }

    private val searchQuery = MutableStateFlow<String?>(null)
    override val emojiQuery: StateFlow<String?> = searchQuery

    override fun onEmojiQuery(query: String?) {
        if (canEdit() && emojis.model.value.emojisContentVisible) searchQuery.value = query
    }

    override fun onEmojisButtonClick() {
        if (canEdit()) {
            dismissHints()
            searchQuery.value = null
            emojis.toggleComponentVisibility()
        }
    }

    override fun onWarningButtonClick() {
        warning.toggleComponentVisibility()
    }

    override fun openSchedule() {
        if (headerModel.localePickerDisplayed || headerModel.statusVisibilityPickerDisplayed) return
        if (attachmentDetailsDialog.value.child != null || warningModel.disableRequest != null || pollModel.durationPickerVisible) return
        edit(EditorStore.Intent.OpenSchedule)
    }

    override fun dismissSchedule(request: ScheduleRequest) {
        if (!destroyed) store.accept(EditorStore.Intent.DismissSchedule(request))
    }

    override fun applySchedule(request: ScheduleRequest, local: LocalDateTime) {
        if (!destroyed) store.accept(EditorStore.Intent.ApplySchedule(request, local))
    }

    override fun resetSchedule(schedule: PostSchedule) {
        edit(EditorStore.Intent.ResetSchedule(schedule))
    }

    override fun invalidateQuote() {
        if (quoteTarget == null || destroyed || store.state.sourceUnavailable) return
        settings.invalidateQuote()
        store.accept(EditorStore.Intent.QuoteUnavailable)
        header.onStatusVisibilityPickerRequest(false)
        updateSendingAvailability()
    }

    override fun onQuoteApprovalPolicySelect(policy: String?) {
        if (canEdit() && editorModel.canSetPolicy(headerModel.statusVisibility)) {
            store.accept(EditorStore.Intent.OnQuotePolicySelected(policy))
        }
    }

    override fun onSendButtonClick(renderedSchedule: PostSchedule?, renderedRevision: Long) {
        if (!canEdit() || headerModel.statusVisibilityPickerDisplayed || headerModel.localePickerDisplayed) return
        if (store.state.schedule !== renderedSchedule || store.state.textRevision != renderedRevision) return
        if (!canSend() || attachmentDetailsDialog.value.child != null) return

        val bundle: NewStatusBundle = NewStatusBundle.Builder().apply {
            reply?.let { inReplyToId(it.statusId) }
            quoteTarget?.let { quotedStatusId(it.id) }
            if (editorModel.canSetPolicy(headerModel.statusVisibility)) {
                quoteApprovalPolicy(store.state.quoteApprovalPolicy)
            }
            applyStatus(this)
            applyLanguage(this)
            applyVisibility(this)
            applyMediaIds(this)
            applyPollOptions(this)
            applyIsSensitive(this)
            scheduledAt(renderedSchedule?.instant)
        }
            .build()

        // Once submitted, these IDs may already be in use even if the editor closes before the response.
        header.changeSendingAvailability(false)
        attachments.setSubmissionActive(true)
        store.accept(EditorStore.Intent.SendStatus(bundle, renderedRevision))
    }

    override val discardRequest = MutableValue(com.sedsoftware.tackle.editor.EditorCloseState.DiscardState())

    override fun resolveDiscard(request: Any, discard: Boolean) {
        if (discardRequest.value.request !== request) return
        discardRequest.value = com.sedsoftware.tackle.editor.EditorCloseState.DiscardState()
        if (discard && editingAllowed() && draftForClose {} != Draft.Sending) {
            editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
        }
    }

    private fun leaveEditor() {
        when (draftForClose {}) {
            Draft.Sending -> Unit
            Draft.Clean -> editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
            else -> discardRequest.value = com.sedsoftware.tackle.editor.EditorCloseState.DiscardState(Any())
        }
    }

    override fun onBackButtonClick() {
        discardRequest.value.request?.let { return resolveDiscard(it, false) }
        if (destroyed || !settings.isCurrentSession()) return
        editorModel.scheduleRequest?.let { return dismissSchedule(it) }
        val disableWarning = warningModel.disableRequest
        when {
            disableWarning != null -> warning.resolveDisable(disableWarning, false)
            attachmentDetailsDialog.value.child != null -> attachmentDetailsDialog.value.child?.instance?.onBackButtonClick()
            headerModel.statusVisibilityPickerDisplayed -> header.onStatusVisibilityPickerRequest(false)
            headerModel.localePickerDisplayed -> header.onLocalePickerRequest(false)
            pollModel.durationPickerVisible -> poll.onDurationPickerRequest(false)
            emojiQuery.value != null -> onEmojiQuery(null)
            emojis.model.value.emojisContentVisible -> onEmojisButtonClick()
            editorModel.suggestions.isNotEmpty() -> dismissHints()
            else -> leaveEditor()
        }
    }

    private fun applyStatus(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        return if (editorModel.statusText.isNotEmpty()) {
            builder.status(editorModel.statusText)
        } else {
            builder
        }
    }

    private fun applyLanguage(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        return builder.language(headerModel.selectedLocale.languageCode)
    }

    private fun applyVisibility(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        return builder.visibility(headerModel.statusVisibility)
    }

    private fun applyMediaIds(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        val uploadedFiles = attachmentsModel.attachments
            .filter { it.serverCopy != null && !it.serverCopy?.id.isNullOrEmpty() }
            .map { it.serverCopy?.id.orEmpty() }

        return if (uploadedFiles.isNotEmpty()) {
            builder.mediaIds(uploadedFiles)
        } else {
            builder
        }
    }

    private fun applyPollOptions(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        return if (pollModel.pollContentVisible && pollModel.options.isNotEmpty()) {
            builder
                .pollOptions(pollModel.options.map { it.text })
                .pollExpiresIn(pollModel.duration.seconds)
                .pollAllowMultiple(pollModel.multiselectEnabled)
                .pollHideTotals(pollModel.hideTotalsEnabled)
        } else {
            builder
        }
    }

    private fun applyIsSensitive(builder: NewStatusBundle.Builder): NewStatusBundle.Builder {
        return if (warningModel.warningContentVisible && warningModel.text.isNotBlank()) {
            builder
                .sensitive(true)
                .spoilerText(warningModel.text)
        } else {
            builder.sensitive(store.state.sensitive)
        }
    }

    private fun onAttachmentDetailsRequested(attachment: MediaAttachment) {
        if (!canChangeAttachments() || attachment.id.isBlank()) return
        val file = attachmentsModel.attachments.singleOrNull { it.serverCopy === attachment } ?: return
        val meta = attachment.meta
        val preview = attachment.previewUrl.takeIf { it.isNotBlank() }
        val info = meta?.small?.takeIf { preview != null } ?: meta?.original
        val width = info?.width ?: meta?.width ?: 0
        val height = info?.height ?: meta?.height ?: 0
        val ratio = (info?.aspect ?: meta?.aspect)?.takeIf { it.isFinite() && it > 0f }
            ?: if (width > 0 && height > 0) width.toFloat() / height else 1f
        val config = AttachmentDetailsConfig(
            attachmentType = attachment.type,
            attachmentUrl = preview ?: attachment.url.takeIf { attachment.type == MediaAttachmentType.IMAGE }.orEmpty(),
            attachmentId = attachment.id,
            localId = file.id,
            attachmentImageParams = AttachmentParams(width, height, ratio, attachment.blurhash),
        )

        attachmentDetailsNavigation.activate(config)
    }

    private fun quoteReady(): Boolean {
        val target = quoteTarget ?: return true
        if (pollModel.pollContentVisible || attachmentsModel.attachments.isNotEmpty()) return false
        return editorModel.quoteAvailable && headerModel.statusVisibility < StatusVisibility.DIRECT &&
            (target.visibility != StatusVisibility.PRIVATE || headerModel.statusVisibility == StatusVisibility.PRIVATE)
    }

    private fun recipientsReady(): Boolean =
        headerModel.statusVisibility != StatusVisibility.DIRECT || store.state.statusText.hasRecipient()

    private fun pollReady(): Boolean = with(pollModel) {
        if (!pollContentVisible) return@with true
        val limits = store.state.instanceInfo.config.polls
        val choices = options.map { it.text }
        val effective = limits.copy(
            maxOptions = minOf(maxOptions, limits.maxOptions),
            maxCharactersPerOption = minOf(maxLength, limits.maxCharactersPerOption),
        )
        attachmentsModel.attachments.isEmpty() && !durationPickerVisible &&
            duration in availableDurations && effective.acceptsPoll(choices, duration.seconds)
    }

    private fun attachmentsReady(): Boolean {
        val files = attachmentsModel.attachments
        val limit = store.state.instanceInfo.config.statuses.maxMediaAttachments
        return files.isEmpty() || (files.size <= limit && files.all { !it.serverCopy?.id.isNullOrBlank() })
    }

    private fun canSend(): Boolean {
        val state = store.state
        val hasContent = state.statusText.isNotBlank() || attachmentsModel.attachments.isNotEmpty()
        return settings.isCurrentSession() && !state.sendingActive && state.withinLimit &&
            warningModel.disableRequest == null && hasContent && recipientsReady() && pollReady() && quoteReady() && attachmentsReady()
    }

    private fun updateSendingAvailability() {
        header.changeSendingAvailability(available = canSend())
    }

    private fun onChildOutput(output: ComponentOutput) {
        if (destroyed || !settings.isCurrentSession()) return
        when (output) {
            is ComponentOutput.StatusEditor.PendingAttachmentsCountUpdated -> {
                poll.changeComponentAvailability(available = output.count == 0)
                updateSendingAvailability()
            }

            is ComponentOutput.StatusEditor.LoadedAttachmentsCountUpdated -> {
                updateSendingAvailability()
            }

            is ComponentOutput.StatusEditor.EmojiSelected -> {
                onEmojiSelect(output.emoji)
            }

            is ComponentOutput.StatusEditor.AttachmentDetailsRequested -> {
                onAttachmentDetailsRequested(output.attachment)
            }

            is ComponentOutput.StatusEditor.AttachmentDataUpdated -> {
                attachmentDetailsNavigation.dismiss()
            }

            else -> {
                editorOutput(output)
            }
        }
    }

    private fun attachmentDetailsFactory(
        config: AttachmentDetailsConfig,
        componentContext: ComponentContext,
    ): EditorAttachmentDetailsComponent =
        EditorAttachmentDetailsComponentDefault(
            attachmentType = config.attachmentType,
            attachmentUrl = config.attachmentUrl,
            attachmentId = config.attachmentId,
            attachmentImageParams = config.attachmentImageParams,
            componentContext = componentContext,
            storeFactory = storeFactory,
            api = EditorAttachmentDetailsComponentApi(api),
            dispatchers = dispatchers,
            output = ::onChildOutput,
            canEdit = ::canEdit,
            onSaved = { attachments.metadataSaved(config.localId, it) },
            onDismiss = attachmentDetailsNavigation::dismiss,
        )

    @Serializable
    data class AttachmentDetailsConfig(
        val attachmentType: MediaAttachmentType,
        val attachmentUrl: String,
        val attachmentId: String,
        val localId: String,
        val attachmentImageParams: AttachmentParams,
    )
}
