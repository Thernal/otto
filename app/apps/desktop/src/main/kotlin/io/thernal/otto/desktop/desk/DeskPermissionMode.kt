package io.thernal.otto.desktop.desk

/**
 * What a new agent may do without asking; [arg] is what `agentStart` takes, `null` for the computer's own default,
 * which is not sent. [label] stands on the key and the choice carries [title] over [detail].
 */
enum class DeskPermissionMode(
    val arg: String?,
    val title: String,
    val detail: String,
    val label: String = title,
) {
    Default(
        arg = null,
        title = "Computer's default",
        detail = "As Claude Code is set up there",
        label = "Default permissions",
    ),
    Manual(arg = "manual", title = "Manual", detail = "Asks before it edits or runs a command"),
    AcceptEdits(arg = "acceptEdits", title = "Accept edits", detail = "Edits files without asking"),
    Plan(arg = "plan", title = "Plan", detail = "Reads and plans; changes nothing until the plan is approved"),
    Auto(
        arg = "auto",
        title = "Auto",
        detail = "Claude judges what is safe to run; may first wait to be accepted on the session's screen",
    ),
    DontAsk(arg = "dontAsk", title = "Don't ask", detail = "Denies whatever is not allowed already"),
    BypassPermissions(
        arg = "bypassPermissions",
        title = "Bypass permissions",
        detail = "Runs everything unasked; may first wait to be accepted on the session's screen",
    ),
}
