package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * `/actions/{actionId}`: something Otto asks the owner to run on a Mac, exactly as the Mac's daemon resolved it. The
 * phone reads it, and runs or declines it with a signed command; [digest] is the daemon's, which the phone recomputes.
 * [signature] is the Mac's `sign` key's over the card without its state, result, update time and signature — RFC 8785
 * JSON, ECDSA P-256 DER in base64 — and [kid] names that key; both absent from a Mac without keys.
 */
@Serializable
data class ActionDto(
    val macId: String,
    val mac: String,
    val taskId: String? = null,
    val title: String,
    val purpose: String,
    val kind: ActionKind,
    val run: ActionRunDto,
    val inputs: List<ActionInputDto>? = null,
    val digest: String,
    val state: ActionState,
    val result: ActionResultDto? = null,
    val createdAt: Long,
    val expiresAt: Long,
    val updatedAt: Long,
    val kid: String? = null,
    val signature: String? = null,
)

/** `builtin`, the daemon's own code, comes with the sealed input; it is not part of the protocol yet. */
@Serializable
enum class ActionKind {
    @SerialName("command")
    Command,
}

@Serializable
enum class ActionState {
    @SerialName("open")
    Open,

    @SerialName("running")
    Running,

    @SerialName("done")
    Done,

    @SerialName("failed")
    Failed,

    @SerialName("declined")
    Declined,

    @SerialName("expired")
    Expired,
}

/** What runs: [program] with [args] in [cwd]; [script] when the program is a script, its text as the card was made. */
@Serializable
data class ActionRunDto(
    val program: String,
    val args: List<ActionArgDto>? = null,
    val cwd: String,
    val script: ActionScriptDto? = null,
)

/** One whole argument: a `value` as it stands, or an `input` — the id of the input whose answer it takes. */
@Serializable
data class ActionArgDto(
    val value: String? = null,
    val input: String? = null,
)

@Serializable
data class ActionScriptDto(
    val sha256: String,
    val text: String,
)

/** A question on the card: a free text, or a choice among [options]. */
@Serializable
data class ActionInputDto(
    val id: String,
    val label: String,
    val kind: ActionInputKind,
    val placeholder: String? = null,
    val options: List<String>? = null,
)

@Serializable
enum class ActionInputKind {
    @SerialName("text")
    Text,

    @SerialName("choice")
    Choice,
}

/** Once it ran, or why it did not: [output] is the last 8 KB of stdout and stderr together. */
@Serializable
data class ActionResultDto(
    val exitCode: Int? = null,
    val output: String? = null,
    val error: String? = null,
    val at: Long,
)
