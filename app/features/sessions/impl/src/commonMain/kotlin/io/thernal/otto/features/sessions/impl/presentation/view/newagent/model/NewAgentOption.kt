package io.thernal.otto.features.sessions.impl.presentation.view.newagent.model

/** An option of a new agent, in the order the "/" menu and the keys above the input show them. */
enum class NewAgentOption(val command: String) {
    Computer(command = "/computer"),
    Repo(command = "/repo"),
    Model(command = "/model"),
    Permission(command = "/permissions"),
    Branch(command = "/branch"),
    Account(command = "/account"),
}
