package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.state.DsState

/**
 * The head of Otto's chat: "Otto" over its computer's name — with "Offline" and its age, or Otto's state, when it does
 * not run — the Stop key while it works, and ⋯ (stop, search, a new chat).
 */
@Composable
internal fun DeskChatHead(
    desk: DeskState,
    actions: DeskActions,
    onSearch: () -> Unit,
    onRenew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DeskTopBar(
        title = "Otto",
        modifier = modifier,
        subtitle = { DeskHeadLine(text = desk.ottoLine()) },
    ) {
        if (desk.otto.canStop || desk.isStopping) {
            DeskStopKey(desk = desk, actions = actions)
        }
        DeskTopBarActions(desk = desk, actions = actions, onSearch = onSearch, onRenew = onRenew)
    }
}

/** Otto's computer, and why Otto does not answer when it does not. */
private fun DeskState.ottoLine(): String {
    val why = when {
        !mac.isOnline -> "Offline ${mac.age}".trimEnd()
        otto.state in QUIET -> otto.description
        else -> null
    }
    return listOfNotNull(mac.name, why?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

/** Otto's states that say it does not answer now. */
private val QUIET = setOf(DsState.Offline, DsState.Failed, DsState.Stopped)
