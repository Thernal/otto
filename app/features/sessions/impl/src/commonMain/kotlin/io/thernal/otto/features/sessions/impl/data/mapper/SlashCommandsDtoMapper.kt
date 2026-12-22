package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.features.sessions.impl.data.model.SlashCommandDto
import io.thernal.otto.features.sessions.impl.domain.model.SlashCommand
import io.thernal.otto.features.sessions.impl.domain.model.SlashSource

internal fun SlashCommandDto.toSlashCommand(): SlashCommand {
    return SlashCommand(
        name = name,
        description = description,
        args = args?.takeIf { hint -> hint.isNotBlank() },
        source = when (source) {
            "builtin" -> SlashSource.BuiltIn
            "skill" -> SlashSource.Skill
            "plugin" -> SlashSource.Plugin
            else -> SlashSource.Command
        },
        isDialog = isDialog,
    )
}
