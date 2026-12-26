package com.sedsoftware.tackle.editor.poll.model

import com.sedsoftware.tackle.domain.model.Instance

const val MIN_OPTIONS = 2

// Count supplementary characters once, preserving the original UTF-16 draft and selection.
fun String.pollLength(): Int = length - indices.count { it > 0 && this[it].isLowSurrogate() && this[it - 1].isHighSurrogate() }

fun Instance.Config.Polls.acceptsPoll(choices: List<String>, seconds: Long): Boolean =
    choices.size in MIN_OPTIONS..maxOptions &&
        choices.all { it.isNotBlank() && it.pollLength() <= maxCharactersPerOption } &&
        seconds in minExpiration..maxExpiration && PollDuration.entries.any { it.seconds == seconds && it != PollDuration.NOT_SELECTED }
