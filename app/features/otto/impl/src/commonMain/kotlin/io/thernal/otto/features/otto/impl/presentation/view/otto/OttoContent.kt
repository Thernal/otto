package io.thernal.otto.features.otto.impl.presentation.view.otto

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.appbar.DsScrollRule
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper.toOttoActionSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.mapper.toOttoActionSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoActionSheet
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBar
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoComposer
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheet
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoSearchBar
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoSearchResults
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoThread
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoWindow
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoChatBarState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoComposerCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoComposerFiles
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoComposerPhotos
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoComposerReply
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoComposerVoice
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoDraft
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoIsSearching
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoManagersSheetState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoQuery
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoSearchBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoSearchResultCallback
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoSearchResultsState
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoThreadCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.mapper.toOttoThreadState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import io.thernal.otto.features.otto.impl.presentation.view.otto.preview.OttoStatePreviewProvider

/** [hasBack] while the chat is not the app's first screen, which is Otto's own window where it runs in one. */
@Composable
internal fun OttoContent(
    state: State<OttoState>,
    hasBack: Boolean,
    onIntent: (OttoIntent) -> Unit,
    callbacks: OttoCallbacks,
    modifier: Modifier = Modifier,
) {
    DsPage(modifier = modifier) {
        OttoActionSheet(
            state = state.toOttoActionSheetState(),
            callbacks = onIntent.toOttoActionSheetCallbacks(callbacks = callbacks),
        )
        OttoManagersSheet(
            state = state.toOttoManagersSheetState(),
            callbacks = onIntent.toOttoManagersSheetCallbacks(),
        )
        val place = state.toOttoPlace().value
        if (!hasBack && place != OttoPlace.Chat) {
            OttoWindow(
                place = place,
                bar = state.toOttoChatBarState(hasBack = false),
                onIntent = onIntent,
                callbacks = callbacks,
            )
            return@DsPage
        }
        if (state.toOttoIsSearching().value) {
            Column(modifier = Modifier.fillMaxSize()) {
                OttoSearchBar(query = state.toOttoQuery(), callbacks = onIntent.toOttoSearchBarCallbacks())
                OttoSearchResults(
                    state = state.toOttoSearchResultsState(),
                    onResult = onIntent.toOttoSearchResultCallback(),
                    modifier = Modifier
                        .weight(1f)
                        .imePadding(),
                )
            }
            return@DsPage
        }
        val listState = rememberLazyListState()
        // Laid out from the bottom: older messages are up under the bar while the list can still go forward.
        val isScrolled by remember(listState) { derivedStateOf { listState.canScrollForward } }
        Column(modifier = Modifier.fillMaxSize()) {
            OttoChatBar(
                state = state.toOttoChatBarState(hasBack = hasBack),
                callbacks = onIntent.toOttoChatBarCallbacks(callbacks = callbacks),
            )
            Box(modifier = Modifier.weight(1f)) {
                OttoThread(
                    state = state.toOttoThreadState(),
                    callbacks = onIntent.toOttoThreadCallbacks(),
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                )
                DsScrollRule(isShown = isScrolled, modifier = Modifier.align(Alignment.TopCenter))
            }
            OttoComposer(
                draft = state.toOttoDraft(),
                reply = state.toOttoComposerReply(),
                photos = state.toOttoComposerPhotos(),
                files = state.toOttoComposerFiles(),
                callbacks = onIntent.toOttoComposerCallbacks(),
                voice = state.toOttoComposerVoice(),
                modifier = Modifier
                    .imePadding()
                    .navigationBarsPadding(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(OttoStatePreviewProvider::class) state: OttoState) {
    OttoContent(
        state = rememberUpdatedState(state),
        hasBack = false,
        onIntent = {},
        callbacks = OttoCallbacks(onBack = {}, onPairAgain = {}),
    )
}
