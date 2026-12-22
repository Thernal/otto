package io.thernal.otto.features.sessions.impl.presentation.view.group.model

/** A key a phone's keyboard lacks, as a terminal sends it. */
enum class GroupKey(
    val sent: String,
) {
    Escape(sent = "\u001b"),
    Tab(sent = "\t"),
    BackTab(sent = "\u001b[Z"),
    Enter(sent = "\r"),
    Backspace(sent = "\u007f"),
    Delete(sent = "\u001b[3~"),
    Up(sent = "\u001b[A"),
    Down(sent = "\u001b[B"),
    Right(sent = "\u001b[C"),
    Left(sent = "\u001b[D"),
    Home(sent = "\u001b[H"),
    End(sent = "\u001b[F"),
    PageUp(sent = "\u001b[5~"),
    PageDown(sent = "\u001b[6~"),
    Interrupt(sent = "\u0003"),
}
