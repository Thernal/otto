package io.thernal.otto.desktop.desk

/** The models a new agent can lead with; [arg] is what `agentStart` takes. */
enum class DeskModel(val arg: String) {
    Opus("opus"),
    Sonnet("sonnet"),
    Haiku("haiku"),
}
