package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem

sealed interface OttoIntent {
    data class Draft(
        val text: String,
    ) : OttoIntent

    data object Send : OttoIntent

    /** The microphone fills the draft from now on, until a pause or [StopListening]. */
    data object Listen : OttoIntent

    data object StopListening : OttoIntent

    data class Resend(
        val id: String,
    ) : OttoIntent

    data object Interrupt : OttoIntent

    data object Renew : OttoIntent

    /** The thread is scrolled near its oldest message loaded. */
    data object NearTop : OttoIntent

    data object OpenSearch : OttoIntent

    data object CloseSearch : OttoIntent

    data class Query(
        val text: String,
    ) : OttoIntent

    /** A message found: shown in its place. */
    data class OpenResult(
        val id: String,
    ) : OttoIntent

    /** The thread has scrolled to the message it was asked to. */
    data object Focused : OttoIntent

    data class Action(
        val intent: OttoActionIntent,
    ) : OttoIntent

    data class File(
        val intent: OttoFilesIntent,
    ) : OttoIntent

    /** The next message answers [messageId] — the words [selected] of it only, when given. */
    data class StartReply(
        val messageId: String,
        val selected: String? = null,
    ) : OttoIntent

    data object CancelReply : OttoIntent

    /** The head was tapped: the sheet of every computer's Otto opens. */
    data object OpenManagers : OttoIntent

    data object CloseManagers : OttoIntent

    /** The chat is with [macId]'s Otto from now on. */
    data class ChooseManager(
        val macId: String,
    ) : OttoIntent

    /** A photo picked for the draft; past [OTTO_PHOTOS] it is left out. */
    data class AddPhoto(
        val photo: OttoPhoto,
    ) : OttoIntent

    data class RemovePhoto(
        val index: Int,
    ) : OttoIntent

    /** A file picked for the draft: checked against the size limit, then uploaded; photos and files count together. */
    data class AddFile(
        val file: OttoPickedFile,
    ) : OttoIntent

    /** The upload of the file [id] that failed, again. */
    data class RetryFile(
        val id: String,
    ) : OttoIntent

    /** The file [id] taken off the draft; its upload stops and what reached Storage is deleted. */
    data class RemoveFile(
        val id: String,
    ) : OttoIntent

    /** A quote was tapped: the message it quotes is shown in its place. */
    data class OpenQuote(
        val messageId: String,
    ) : OttoIntent

    /** A key of the message [messageId] tapped: its command goes once, and the message's keys wait on it. */
    data class SayKey(
        val messageId: String,
        val key: OttoSayKeyItem,
    ) : OttoIntent

    /** The owner confirmed it is them, for a key that starts an agent. */
    data class SayKeyConfirmed(
        val messageId: String,
        val key: OttoSayKeyItem,
    ) : OttoIntent

    /** A message's link: [route] opens. */
    data class SayLink(
        val route: String,
    ) : OttoIntent

    /** A quick answer: [text] sent to the chat. [key] is what it answers — a message's id — so a second tap sends nothing. */
    data class Reply(
        val key: String,
        val text: String,
    ) : OttoIntent
}
