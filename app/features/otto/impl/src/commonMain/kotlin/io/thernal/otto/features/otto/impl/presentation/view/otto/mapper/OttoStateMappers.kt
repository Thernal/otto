package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.features.otto.api.domain.model.ottoFileSizeText
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoSearchResultsState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoThreadState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoUploadStatus
import io.thernal.otto.features.otto.impl.presentation.view.otto.dictation.contract.OttoDictationState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoAttachmentItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoVoice

@Composable
internal fun State<OttoState>.toOttoChatBarState(hasBack: Boolean): State<OttoChatBarState> {
    return select { screen ->
        OttoChatBarState(
            phase = screen.status.phase,
            mac = screen.mac,
            hasBack = hasBack,
            canChoose = screen.managers.size > 1,
            others = screen.managers.filterNot { manager -> manager.isCurrent }.sumOf { manager -> manager.waiting },
        )
    }
}

@Composable
internal fun State<OttoState>.toOttoPlace(): State<OttoPlace> {
    return select { screen -> screen.place }
}

@Composable
internal fun State<OttoState>.toOttoThreadState(): State<OttoThreadState> {
    return select { screen ->
        OttoThreadState(
            messages = screen.messages,
            hasEarlier = screen.hasEarlier,
            isLoaded = screen.isLoaded,
            focusId = screen.focusId,
            highlightId = screen.highlightId,
            cards = screen.actions.cards,
            files = screen.files,
            isTyping = screen.status.isTyping,
            sentSayKeys = screen.sentSayKeys,
        )
    }
}

@Composable
internal fun State<OttoState>.toOttoIsSearching(): State<Boolean> {
    return select { screen -> screen.isSearching }
}

@Composable
internal fun State<OttoState>.toOttoQuery(): State<String> {
    return select { screen -> screen.query }
}

@Composable
internal fun State<OttoState>.toOttoSearchResultsState(): State<OttoSearchResultsState> {
    return select { screen ->
        OttoSearchResultsState(
            results = screen.results,
            isNothingFound = screen.isSearched && screen.results.isEmpty() && screen.query.isNotBlank(),
            query = screen.query,
        )
    }
}

@Composable
internal fun State<OttoState>.toOttoDraft(): State<String> {
    return select { screen -> screen.draft }
}

/** Whether the round key can listen while the draft is empty — the phone has a recognizer — and whether it does. */
@Composable
internal fun State<OttoState>.toOttoComposerVoice(): State<OttoVoice> {
    return select { screen ->
        when (screen.dictation) {
            OttoDictationState.Unavailable -> OttoVoice.Unavailable
            OttoDictationState.Idle -> OttoVoice.Ready
            is OttoDictationState.Listening -> OttoVoice.Listening
        }
    }
}

/** The names of the photos on the draft, one chip each. */
@Composable
internal fun State<OttoState>.toOttoComposerPhotos(): State<List<String>> {
    return select { screen -> screen.photos.map { photo -> photo.name } }
}

/** The files on the draft, one chip each: name and size, and the upload's percent while it goes. */
@Composable
internal fun State<OttoState>.toOttoComposerFiles(): State<List<OttoAttachmentItem>> {
    return select { screen ->
        screen.attachments.map { attachment ->
            OttoAttachmentItem(
                id = attachment.file.id,
                name = attachment.file.name,
                size = ottoFileSizeText(bytes = attachment.file.size),
                percent = (attachment.status as? OttoUploadStatus.Uploading)?.let { (it.progress * PERCENT).toInt() },
                isFailed = attachment.status == OttoUploadStatus.Failed,
            )
        }
    }
}

private const val PERCENT = 100

/** The reply the draft carries, as the chip above the composer shows it. */
@Composable
internal fun State<OttoState>.toOttoComposerReply(): State<OttoQuoteItem?> {
    return select { screen ->
        screen.reply?.toOttoQuoteItem()
    }
}

@Composable
internal fun State<OttoState>.toOttoManagersSheetState(): State<OttoManagersSheetState> {
    return select { screen ->
        OttoManagersSheetState(isVisible = screen.isChoosingManager, managers = screen.managers)
    }
}
