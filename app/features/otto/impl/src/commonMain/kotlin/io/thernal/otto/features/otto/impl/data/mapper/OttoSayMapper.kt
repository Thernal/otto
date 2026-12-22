package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.SayDto
import io.thernal.otto.core.protocol.SayKeyDto
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.otto.impl.domain.model.OttoGlyph
import io.thernal.otto.features.otto.impl.domain.model.OttoSay
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoSayKey
import io.thernal.otto.features.otto.impl.domain.model.OttoSayLink
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive

/** The only commands a key may send, by their wire names; a key with another one is not drawn, nor sent. */
private val KeyCommands = mapOf(
    "tell" to CommandName.Tell,
    "agentStart" to CommandName.AgentStart,
    "agentAnswer" to CommandName.AgentAnswer,
    "agentClear" to CommandName.AgentClear,
    "agentClose" to CommandName.AgentClose,
    "agentKeys" to CommandName.AgentKeys,
)

/** The command a key's wire name sends; `null` for one a key may not send. */
internal fun String.toSayCommandName(): CommandName? {
    return KeyCommands[this]
}

internal fun SayDto.toStoredSay(): String {
    return ProtocolJson.encodeToString(serializer = SayDto.serializer(), value = this)
}

/** The stored column as the message draws it; `null` for a plain message or a column this version cannot read. */
internal fun String.toOttoSay(): OttoSay? {
    return try {
        ProtocolJson.decodeFromString(deserializer = SayDto.serializer(), string = this).toOttoSay()
    } catch (
        // The message still shows its plain text.
        @Suppress("SwallowedException") unreadable: SerializationException,
    ) {
        null
    }
}

internal fun SayDto.toOttoSay(): OttoSay {
    return OttoSay(
        title = title,
        body = body,
        glyph = when (glyph) {
            "working" -> OttoGlyph.Working
            "asks" -> OttoGlyph.Asks
            "permission" -> OttoGlyph.Permission
            "stuck" -> OttoGlyph.Stuck
            "done" -> OttoGlyph.Done
            "failed" -> OttoGlyph.Failed
            else -> null
        },
        icon = icon,
        isOpen = isOpen,
        link = link?.let { link -> OttoSayLink(label = link.label, route = link.route) },
        keys = keys.filter { key -> key.command.name.toSayCommandName() != null }.map { key -> key.toOttoSayKey() },
    )
}

private fun SayKeyDto.toOttoSayKey(): OttoSayKey {
    return OttoSayKey(
        label = label,
        command = OttoSayCommand(
            name = command.name,
            macId = command.macId,
            // A command's args are strings; anything else is not one this version can send.
            args = command.args
                .mapNotNull { (name, value) -> (value as? JsonPrimitive)?.let { name to it.content } }
                .toMap(),
        ),
        isPick = isPick,
    )
}
