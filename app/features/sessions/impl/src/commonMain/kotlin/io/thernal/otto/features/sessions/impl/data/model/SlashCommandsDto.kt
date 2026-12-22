package io.thernal.otto.features.sessions.impl.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `slashCommands`' output. */
@Serializable
data class SlashCommandsDto(
    val commands: List<SlashCommandDto> = emptyList(),
)

/** `source`: `builtin`, `skill`, `command` or `plugin`, kept a string so a new one reads as a command. */
@Serializable
data class SlashCommandDto(
    val name: String,
    val description: String = "",
    val args: String? = null,
    val source: String = "",
    @SerialName("dialog")
    val isDialog: Boolean = false,
)
