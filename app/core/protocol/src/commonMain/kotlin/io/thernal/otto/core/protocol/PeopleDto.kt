package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `/invitations/{node}`: another person asked to a computer; the phone shows its link, and reads none of it. */
@Serializable
data class InvitationDto(
    val macId: String,
    val mac: String,
    val personId: String,
    val createdAt: Long,
    val expiresAt: Long,
    val keys: MacKeysDto,
    val token: String? = null,
    val claim: InvitationClaimDto? = null,
    val state: InvitationState? = null,
)

/** `/invitations/{node}/claim`, written by the invited person's computer. */
@Serializable
data class InvitationClaimDto(
    val personId: String,
    val name: String,
    val macId: String,
    val publicKey: String,
    val claimedAt: Long,
    val proof: String,
)

@Serializable
enum class InvitationState {
    @SerialName("asks")
    Asks,

    @SerialName("joined")
    Joined,

    @SerialName("refused")
    Refused,
}

/**
 * `/people/{personId}`: a person who may ask the computer [macId] for work. While [state] is [PersonState.Asks] the
 * owner compares [number] with the one on the person's screen. [always] holds the commands that run without asking.
 */
@Serializable
data class PersonDto(
    val macId: String,
    val name: String,
    val state: PersonState,
    val number: String? = null,
    val askedAt: Long,
    val joinedAt: Long? = null,
    val always: Map<String, AllowedCommandDto> = emptyMap(),
)

@Serializable
enum class PersonState {
    @SerialName("asks")
    Asks,

    @SerialName("in")
    In,
}

/** A command a person may always have run: with these [words], in the folder [path], whatever its values. */
@Serializable
data class AllowedCommandDto(
    val words: String,
    val path: String,
    val at: Long,
)

/** `/guestRequests/{macId}/{requestId}`: what a person's agent asks, signed by their computer; the phone reads none. */
@Serializable
data class GuestRequestDto(
    val id: String,
    val personId: String,
    val toMacId: String,
    val command: String,
    val words: String,
    val params: Map<String, String> = emptyMap(),
    val createdAt: Long,
    val signature: String,
)

/** `/requests/{requestId}`: a request its computer verified. [params] are plain values, shown as they were sent. */
@Serializable
data class RequestDto(
    val macId: String,
    val mac: String,
    val personId: String,
    val person: String,
    val command: String,
    val words: String,
    val params: Map<String, String> = emptyMap(),
    val state: RequestState,
    @SerialName("always")
    val isAlways: Boolean = false,
    val path: String? = null,
    val sessionId: String? = null,
    val error: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
enum class RequestState {
    @SerialName("asks")
    Asks,

    @SerialName("running")
    Running,

    @SerialName("done")
    Done,

    @SerialName("failed")
    Failed,

    @SerialName("refused")
    Refused,
}

/** `/guestAnswers/{personId}/{requestId}`: what became of a request, for the person who asked; the phone reads none. */
@Serializable
data class GuestAnswerDto(
    val state: RequestState,
    val text: String? = null,
    val file: GuestFileDto? = null,
    val updatedAt: Long,
)

@Serializable
data class GuestFileDto(
    val name: String,
    val mime: String,
    val size: Long,
    val sha256: String,
    val chunks: Int,
)

/** `personInvite`: the invitation's link, and the same as a QR's rows of `0` and `1` (dark). */
@Serializable
data class InviteOutputDto(
    val personId: String,
    val url: String,
    val qr: List<String>,
    val expiresAt: Long,
)

/** `hostJoin`: the inviting computer's [name], and the [number] both sides compare. */
@Serializable
data class HostJoinOutputDto(
    val name: String,
    val number: String,
)
