package io.thernal.otto.desktop.desk

/** One message of an agent's chat; [via] says how the owner's words reached it: "via Otto" or "direct". */
data class DeskAgentLine(
    val id: String,
    val kind: DeskAgentLineKind,
    val text: String,
    val time: String,
    val via: String? = null,
)
