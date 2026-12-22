package com.sedsoftware.tackle.editor

import kotlinx.coroutines.flow.StateFlow
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.emojis.EditorEmojisComponent
import com.sedsoftware.tackle.editor.extension.hasRecipient
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.warning.EditorWarningComponent

interface EditorCloseState {
    // Register observations only while a desktop close decision is pending.
    fun draftForClose(watch: (Value<*>) -> Unit): EditorComponent.Draft
}

interface EditorQuoteSource {
    fun invalidateQuote()
}

interface EditorInputActions {
    fun onEmojiQuery(query: String?)
    fun onEmojiSelect(emoji: CustomEmoji)
    fun dismissHints()
    fun onInputHintSelect(hint: EditorInputHintItem)
}

interface EditorComponent : BackHandlerOwner, EditorInputActions, EditorCloseState, EditorQuoteSource {
    val attachments: EditorAttachmentsComponent
    val emojis: EditorEmojisComponent
    val emojiQuery: StateFlow<String?>
    val header: EditorHeaderComponent
    val poll: EditorPollComponent
    val warning: EditorWarningComponent

    val model: Value<Model>

    val attachmentDetailsDialog: Value<ChildSlot<*, EditorAttachmentDetailsComponent>>

    enum class Draft { Clean, Changed, WithAttachments, Sending }

    val canAcceptFiles: Boolean
    fun onTextInput(text: String, selection: Pair<Int, Int>)
    fun onPollButtonClick()
    fun onEmojisButtonClick()
    fun onWarningButtonClick()
    fun onScheduleDatePickerRequest(show: Boolean)
    fun onScheduleDateSelect(millis: Long)
    fun onScheduleTimePickerRequest(show: Boolean)
    fun onScheduleTimeSelect(hour: Int, minute: Int, formatIn24hr: Boolean)
    fun resetScheduledDateTime()
    fun onQuoteApprovalPolicySelect(policy: String?)
    fun onSendButtonClick()
    fun onBackButtonClick()

    data class Model(
        val statusText: String,
        val statusTextSelection: Pair<Int, Int>,
        val statusCharactersLeft: Int,
        val suggestions: List<EditorInputHintItem>,
        val datePickerVisible: Boolean,
        val scheduledDate: Long,
        val timePickerVisible: Boolean,
        val scheduledHour: Int,
        val scheduledMinute: Int,
        val scheduledIn24hrFormat: Boolean,
        val scheduledDateLabel: String,
        val sending: Boolean,
        val replyAuthor: String? = null,
        val replyVisibility: StatusVisibility? = null,
        val quoteTarget: QuoteTarget? = null,
        val quotesSupported: Boolean = false,
        val quoteApprovalPolicy: String? = null,
        val statusCharactersLimit: Int = -1,
        val publicDomain: String = "",
        val policySelected: Boolean = quoteApprovalPolicy != null,
        val instanceInfoLoaded: Boolean = true,
        val insertionOverflow: Int = 0,
        val sourceUnavailable: Boolean = false,
    ) {
        val hasRecipient: Boolean get() = statusText.hasRecipient()

        val quoteAvailable: Boolean
            get() = !sourceUnavailable && (quoteTarget == null || quotesSupported && quoteTarget.isUsable)

        private val QuoteTarget.isUsable: Boolean
            get() = id.isNotBlank() && acct.isNotBlank() && visibility <= StatusVisibility.PRIVATE

        fun canSetPolicy(visibility: StatusVisibility): Boolean =
            quoteAvailable && quotesSupported && visibility <= StatusVisibility.UNLISTED

        val statusCharactersNearLimit: Boolean
            get() = statusCharactersLimit >= 0 &&
                statusCharactersLeft in 0..minOf(MAX_WARNING, ((statusCharactersLimit + TENTH - 1) / TENTH).toInt())
    }
}

private const val MAX_WARNING = 50
private const val TENTH = 10L
