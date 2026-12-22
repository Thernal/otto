package io.thernal.otto.desktop.board

import io.thernal.otto.core.protocol.AssistantDto

/**
 * The Otto shown here: this computer's — a local one too, whose chat this computer holds — else the latest heard
 * that is no other computer's local Otto, which a computer with none talks to.
 */
fun BoardState.ownAssistant(): AssistantDto? =
    board.assistants[macId] ?: board.assistants.values.filterNot { it.isLocal }.maxByOrNull { it.updatedAt }
