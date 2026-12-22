package io.thernal.otto.desktop.agent

import io.thernal.otto.desktop.desk.DeskAgentLine
import io.thernal.otto.desktop.desk.DeskAgentLineKind
import kotlin.time.Instant

/**
 * The transcript's messages as lines. The owner's words say "via Otto" or "direct" where that is known: the daemon's
 * word, else "direct" for the ones sent from here ([sentHere]). A role this version does not know is left out.
 */
internal fun List<AgentMessageDto>.toAgentLines(
    sentHere: Set<String>,
    clock: (Instant) -> String,
): List<DeskAgentLine> = mapNotNull { message ->
    val kind = when (message.role) {
        "user" -> DeskAgentLineKind.Owner
        "assistant" -> DeskAgentLineKind.Agent
        "tool" -> DeskAgentLineKind.Step
        else -> return@mapNotNull null
    }
    val via = when {
        kind != DeskAgentLineKind.Owner -> null
        message.via == "otto" -> "via Otto"
        message.via == "direct" || message.text.trim() in sentHere -> "direct"
        else -> null
    }
    DeskAgentLine(
        id = message.id,
        kind = kind,
        text = message.text,
        time = clock(Instant.fromEpochMilliseconds(message.at)),
        via = via,
    )
}
