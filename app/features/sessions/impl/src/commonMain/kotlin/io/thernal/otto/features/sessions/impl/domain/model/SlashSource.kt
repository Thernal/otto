package io.thernal.otto.features.sessions.impl.domain.model

/** Where a slash command comes from: Claude Code itself, a skill, a command file, or a plugin. */
enum class SlashSource {
    BuiltIn,
    Skill,
    Command,
    Plugin,
}
