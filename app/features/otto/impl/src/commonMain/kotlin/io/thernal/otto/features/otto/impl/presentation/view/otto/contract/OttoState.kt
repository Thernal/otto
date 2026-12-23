package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionState
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSearchItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

/**
 * The manager chat. [place]: what the tab shows of it. [messages] the newest last, the newest [limit] of them; [hasEarlier] while the phone keeps older
 * ones. While [isSearching], [results] are the messages holding [query]; [focusId] is a message the thread scrolls to
 * once it is loaded. [mac] is Otto's Mac, `null` until known. [actions]: the action cards and the sheet that runs one.
 * [replied]: the keys of quick answers already sent. [sentSayKeys]: the messages whose key was sent, or is going. [files]: the files Otto handed the owner — which are saved, which
 * is opening. [reply]: the message the draft answers, which the composer shows as a chip; [photos]: the photos on the
 * draft, at most [OTTO_PHOTOS], each a chip; [attachments]: the files on the draft, which count with the photos toward
 * that limit, each a chip with its upload; [highlightId]: a quoted message just scrolled to, lit for a moment.
 */
data class OttoState(
    val place: OttoPlace = OttoPlace.Chat,
    val status: OttoStatus = OttoStatus(phase = OttoPhase.Offline, context = null, lastLine = null),
    val messages: ImmutableList<OttoMessageItem> = persistentListOf(),
    val limit: Int = OTTO_PAGE,
    val hasEarlier: Boolean = false,
    val isLoaded: Boolean = false,
    val mac: OttoMacItem? = null,
    val draft: String = "",
    val isSearching: Boolean = false,
    val query: String = "",
    val results: ImmutableList<OttoSearchItem> = persistentListOf(),
    val isSearched: Boolean = false,
    val focusId: String? = null,
    val actions: OttoActionState = OttoActionState(),
    val replied: ImmutableSet<String> = persistentSetOf(),
    val files: OttoFilesState = OttoFilesState(),
    val reply: OttoReply? = null,
    val photos: ImmutableList<OttoPhoto> = persistentListOf(),
    val attachments: ImmutableList<OttoAttachment> = persistentListOf(),
    val highlightId: String? = null,
    val sentSayKeys: ImmutableSet<String> = persistentSetOf(),
    val managers: ImmutableList<OttoManagerItem> = persistentListOf(),
    val isChoosingManager: Boolean = false,
    val dictation: OttoDictationState = OttoDictationState.Idle,
)

/** Photos and files together on one message, at most: what the Mac takes in one command. */
const val OTTO_PHOTOS = 4

/** Messages read from the phone's copy at a time: far more than a screen, so the next ones come before the top. */
const val OTTO_PAGE = 200
