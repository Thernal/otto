package io.thernal.otto.features.home.impl.presentation.view.waiting

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.components.QuietLine
import io.thernal.otto.features.home.impl.presentation.components.RenameDialog
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingAgentRow
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingAskCard
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingFileRow
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingHeading
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingMenu
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingMenuState
import io.thernal.otto.features.home.impl.presentation.view.waiting.components.WaitingRequestRow
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingCallbacks
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingIntent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRow
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_waiting
import otto.features.home.impl.generated.resources.waiting_empty
import otto.features.home.impl.generated.resources.waiting_files
import otto.features.home.impl.generated.resources.waiting_finished
import otto.features.home.impl.generated.resources.waiting_later

/**
 * What people ask; the asks as cards, answered here, and the other agents that need the owner; then what finished, each until the owner
 * says done, and what they put off. A long press on any opens its menu.
 */
@Composable
internal fun WaitingContent(
    state: State<WaitingState>,
    onIntent: (WaitingIntent) -> Unit,
    callbacks: WaitingCallbacks,
    modifier: Modifier = Modifier,
) {
    var menuKey by remember { mutableStateOf<String?>(null) }
    var renamed by remember { mutableStateOf<Pair<String, String>?>(null) }
    val rows = WaitingRows(onIntent = onIntent, callbacks = callbacks, onMenu = { key -> menuKey = key })

    WaitingMenuOf(
        state = state.value,
        key = menuKey,
        rows = rows,
        onRename = { key, name -> renamed = key to name },
        onDismiss = { menuKey = null },
    )
    renamed?.let { (key, name) ->
        RenameDialog(
            name = name,
            onSave = { next -> onIntent(WaitingIntent.Name(key = key, name = next)) },
            onDismiss = { renamed = null },
        )
    }
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background02)) {
        OtAppBar(title = stringResource(Res.string.home_tab_waiting))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = OtSpace.s12),
        ) {
            val screen = state.value
            if (screen.isLoaded && screen.isEmpty) {
                item(key = "empty") { QuietLine(text = stringResource(Res.string.waiting_empty)) }
            }
            items(items = screen.requests, key = { request -> "p:" + request.id }) { request ->
                WaitingRequestRow(
                    request = request,
                    onOpen = { callbacks.onRequest(request.id) },
                    modifier = Modifier.animateItem(),
                )
            }
            items(items = screen.asks, key = { ask -> "a:" + ask.id }) { ask ->
                WaitingAskCard(
                    ask = ask,
                    isSending = ask.id in screen.sending,
                    onAnswer = { reply -> onIntent(WaitingIntent.Answer(askId = ask.id, reply = reply)) },
                    onOpen = { callbacks.onAgent(ask.macId, ask.sessionId) },
                    onMenu = { menuKey = ask.key },
                    modifier = Modifier.animateItem().padding(bottom = OtSpace.s8),
                )
            }
            agents(agents = screen.needs, rows = rows)
            if (screen.files.isNotEmpty()) {
                item(key = "files") {
                    WaitingHeading(
                        title = stringResource(Res.string.waiting_files),
                        count = screen.files.size,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            items(items = screen.files, key = { file -> "f:" + file.fileId }) { file ->
                WaitingFileRow(
                    file = file,
                    onOpen = { callbacks.onFile(file.fileId) },
                    modifier = Modifier.animateItem(),
                )
            }
            if (screen.finished.isNotEmpty()) {
                item(key = "finished") {
                    WaitingHeading(
                        title = stringResource(Res.string.waiting_finished),
                        count = screen.finished.size,
                        onDoneAll = { onIntent(WaitingIntent.DoneAll) }.takeIf { screen.finished.size > 1 },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            agents(agents = screen.finished, rows = rows)
            if (screen.later.isNotEmpty()) {
                item(key = "later") {
                    WaitingHeading(
                        title = stringResource(Res.string.waiting_later),
                        count = screen.later.size,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            agents(agents = screen.later, rows = rows)
        }
    }
}

/** What a row does, whichever part it stands in. */
private class WaitingRows(
    val onIntent: (WaitingIntent) -> Unit,
    val callbacks: WaitingCallbacks,
    val onMenu: (String) -> Unit,
) {
    fun open(row: WaitingRow) {
        callbacks.onAgent(row.macId, row.sessionId)
    }

    fun done(row: WaitingRow) {
        onIntent(WaitingIntent.Done(key = row.key))
    }
}

private fun LazyListScope.agents(
    agents: List<WaitingRow>,
    rows: WaitingRows,
) {
    items(items = agents, key = { row -> "r:" + row.key }) { row ->
        WaitingAgentRow(
            row = row,
            onOpen = { rows.open(row) },
            onDone = { rows.done(row) },
            onMenu = { rows.onMenu(row.key) },
            modifier = Modifier.animateItem(),
        )
    }
}

/** The menu of the agent [key], while it still waits. */
@Composable
private fun WaitingMenuOf(
    state: WaitingState,
    key: String?,
    rows: WaitingRows,
    onRename: (key: String, name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val row = (state.needs + state.finished + state.later).firstOrNull { row -> row.key == key }
    val ask = state.asks.firstOrNull { ask -> ask.key == key }
    val menu = when {
        row != null -> WaitingMenuState(title = row.title, canBeDone = row.canBeDone, isLater = row.isLater)
        ask != null -> WaitingMenuState(title = ask.title, canBeDone = false, isLater = false)
        else -> return
    }
    WaitingMenu(
        state = menu,
        onOpen = {
            if (row != null) {
                rows.open(row)
            } else if (ask != null) {
                rows.callbacks.onAgent(ask.macId, ask.sessionId)
            }
        },
        onDone = { row?.let(rows::done) },
        onLater = { isLater -> key?.let { rows.onIntent(WaitingIntent.Later(key = it, isLater = isLater)) } },
        onRename = { key?.let { onRename(it, menu.title) } },
        onDismiss = onDismiss,
    )
}

@DsPreview
@Composable
private fun Preview() {
    WaitingContent(
        state = rememberUpdatedState(WaitingState(isLoaded = true)),
        onIntent = {},
        callbacks = WaitingCallbacks(onAgent = { _, _ -> }, onFile = {}, onRequest = {}),
    )
}
