package io.thernal.otto.desktop.desk

import io.thernal.otto.desktop.Outcome

/** What an agent's chat asks of the app; each goes to that agent alone. */
data class DeskAgentActions(
    /** The owner's words in the input. */
    val onSend: suspend (DeskAgentItem, String, List<DeskOutgoing>) -> Outcome = { _, _, _ -> Outcome.Done },
    /** One of the choices at its point, by its label. */
    val onChoose: suspend (DeskAgentItem, String) -> Outcome = { _, _ -> Outcome.Done },
    /** Esc at a stuck screen: the keys go to the screen. */
    val onEscape: suspend (DeskAgentItem) -> Outcome = { Outcome.Done },
    val onStop: suspend (DeskAgentItem) -> Outcome = { Outcome.Done },
    val onClear: suspend (DeskAgentItem) -> Outcome = { Outcome.Done },
    val onClose: suspend (DeskAgentItem, isClosingChildren: Boolean) -> Outcome = { _, _ -> Outcome.Done },
    /** The folder's state now, as closing asks about it; `null` when its computer does not say. */
    val onGitStatus: suspend (DeskAgentItem) -> String? = { null },
    val onEarlier: suspend (DeskAgentItem) -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)
