package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * An Otto message as a title with its description. [body] is markdown, folded under the title unless [isOpen];
 * [glyph] is an agent's state, else [icon] a name; [link] sits at the title's end, [keys] at the message's.
 */
@Serializable
data class SayDto(
    val title: String,
    val body: String? = null,
    val glyph: String? = null,
    val icon: String? = null,
    @SerialName("open")
    val isOpen: Boolean = false,
    val link: SayLinkDto? = null,
    val keys: List<SayKeyDto> = emptyList(),
)

@Serializable
data class SayLinkDto(
    val label: String,
    val route: String,
)

/** A plain key: a tap signs and sends [command] as the device's own; [isPick] marks Otto's. */
@Serializable
data class SayKeyDto(
    val label: String,
    val command: SayCommandDto,
    @SerialName("pick")
    val isPick: Boolean = false,
)

@Serializable
data class SayCommandDto(
    val name: String,
    val macId: String,
    val args: JsonObject = JsonObject(emptyMap()),
)
