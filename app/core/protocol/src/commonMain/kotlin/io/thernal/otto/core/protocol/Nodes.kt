package io.thernal.otto.core.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

// The nodes of the Realtime Database and the push payload, as the protocol defines them; its fixtures are the
// contract with the daemon (ProtocolFixturesTest). Times are milliseconds since the epoch.

@Serializable
enum class Platform {
    @SerialName("android")
    Android,

    @SerialName("ios")
    Ios,

    /** A desktop app on a computer with no daemon of its own (`protocol/local.md` → Remote mode): no push token. */
    @SerialName("desktop")
    Desktop,
}

/** The operating system of a computer (`/macs/{macId}/platform`); `windows` is the daemon in WSL2. */
@Serializable
enum class ComputerPlatform {
    @SerialName("macos")
    Macos,

    @SerialName("linux")
    Linux,

    @SerialName("windows")
    Windows,
}

/** Whether a device's `name` came from the protocol's list (`default`) or from the owner (`chosen`). */
@Serializable
enum class NameState {
    @SerialName("default")
    Default,

    @SerialName("chosen")
    Chosen,
}

/**
 * `/macs/{macId}`: a computer whose daemon reaches the phone; `aliases` maps each alias to its account id. [name] is
 * the computer's own name; [aliases] is empty for a computer with none (the database drops an empty map); [named] is absent from a daemon older than names and then reads as chosen; [host] is the
 * OS computer name, shown small; [testPhone] the model of the phone connected to it that tests run on, absent with none.
 */
@Serializable
data class MacDto(
    val name: String,
    val named: NameState? = null,
    val platform: ComputerPlatform? = null,
    val host: String? = null,
    val aliases: Map<String, String> = emptyMap(),
    val startedAt: Long,
    val lastSeenAt: Long,
    val keys: MacKeysDto? = null,
    val testPhone: String? = null,
)

/**
 * A Mac's public keys: `seal` and `sign` are SEC1 uncompressed P-256 points in base64url without padding; `kid` is
 * the first 16 bytes of SHA-256 over `seal`, `sign` and the `macId`, base64url. The phone pins them only through a
 * pairing whose QR carried the same `kid`, never from `/macs` alone.
 */
@Serializable
data class MacKeysDto(
    val kid: String,
    val seal: String,
    val sign: String,
)

/** `/pairing/{code}`: an open pairing, then this phone's claim and the decision of the Mac that opened it. */
@Serializable
data class PairingDto(
    val macId: String,
    val createdAt: Long,
    val expiresAt: Long,
    val keys: MacKeysDto? = null,
    val claim: PairingClaimDto? = null,
    val state: PairingState? = null,
    val reason: String? = null,
)

@Serializable
enum class PairingState {
    @SerialName("paired")
    Paired,

    @SerialName("rejected")
    Rejected,
}

/** `/pairing/{node}/claim`, written by the phone after scanning the Mac's QR. */
@Serializable
data class PairingClaimDto(
    val uid: String,
    val deviceId: String,
    val name: String,
    val named: NameState? = null,
    val model: String? = null,
    val platform: Platform,
    val fcmToken: String,
    val publicKey: String,
    val claimedAt: Long,
    /** Shows that the phone read the code on the computer's screen, which the database never holds. */
    val proof: String? = null,
)

/** `/devices/{deviceId}`; the phone writes `fcmToken` and `lastSeenAt`, and the owner `name` and `named` from any phone. */
@Serializable
data class DeviceDto(
    val name: String,
    val named: NameState? = null,
    val model: String? = null,
    val platform: Platform,
    val fcmToken: String? = null,
    val publicKey: String,
    val pairedAt: Long,
    val lastSeenAt: Long,
)

/** `/inbox/{deviceId}/{messageId}`; deleted by the phone once stored. */
@Serializable
data class InboxMessageDto(
    val kind: InboxKind,
    val macId: String,
    val mac: String,
    val sessionId: String,
    val accountId: String,
    val alias: String,
    val project: String,
    /** Where it is from at a glance: an agent's `Project/part`, a task's title, a computer's name; empty, Otto's chat. */
    val title: String,
    val text: String,
    /** The short status its push shows over [text] (`Finished`, `Needs you`); absent, the push shows [text]. */
    val status: String? = null,
    val voiceText: String? = null,
    val failure: FailureDto? = null,
    /** An `otto` message's: its id in Otto's archive on the Mac, its role and the task whose thread it is in. */
    val messageId: String? = null,
    val role: ChatRole? = null,
    val taskId: String? = null,
    /** An `otto` message's: the task it is about, also when it is in the main chat (Otto's answer to an event). */
    val aboutTaskId: String? = null,
    /** An `otto` message's: the action card it stands for. */
    val actionId: String? = null,
    /** An `otto` message's: the file it hands the owner, its bytes in `/files` until a phone takes them. */
    val file: ChatFileDto? = null,
    /** An `otto` owner message's: the message it answers, or the words of it the owner selected. */
    val replyTo: ReplyToDto? = null,
    /** An `otto` message's, of the main chat: the profile's chat it belongs to; absent, `personal`. */
    val profile: String? = null,
    /** An `otto` message's: the message as a title with its description; absent, plain [text]. */
    val say: SayDto? = null,
    val createdAt: Long,
)

@Serializable
enum class InboxKind {
    @SerialName("stop")
    Stop,

    @SerialName("notification")
    Notification,

    @SerialName("failure")
    Failure,

    @SerialName("otto")
    Otto,
}

/** Who wrote a message of the chat with Otto: Otto, the owner (from the phone, the terminal or a Mac), the daemon. */
@Serializable
enum class ChatRole {
    @SerialName("assistant")
    Assistant,

    @SerialName("owner")
    Owner,

    @SerialName("event")
    Event,
}

/**
 * `/assistant/{macId}`: that computer's Otto and its state; `context` is the share of the context window used,
 * 0–100, `effort` what its session started with and `tokens` what it has spent.
 */
@Serializable
data class AssistantDto(
    val macId: String,
    val mac: String,
    val alias: String,
    val state: AssistantState,
    val sessionId: String? = null,
    val model: String? = null,
    val effort: String? = null,
    val tokens: Long? = null,
    val context: Int? = null,
    val lastLine: String? = null,
    /** Preparing an answer for the owner: the chat shows the dots. A daemon without the field leaves it false. */
    @SerialName("typing")
    val isTyping: Boolean = false,
    /** It runs in a window of its own, whose screen is watched as an agent's. A daemon without the field leaves it false. */
    @SerialName("window")
    val hasWindow: Boolean = false,
    /**
     * A local Otto, its computer's alone: its node holds its state only, and the app never chats with it — it is
     * shown among the computers. A daemon without the field leaves it false.
     */
    @SerialName("local")
    val isLocal: Boolean = false,
    val updatedAt: Long,
)

@Serializable
enum class AssistantState {
    @SerialName("starting")
    Starting,

    @SerialName("idle")
    Idle,

    @SerialName("working")
    Working,

    @SerialName("waiting")
    Waiting,

    @SerialName("stopped")
    Stopped,
}

/**
 * `/tasks/{taskId}`: a task Otto runs; `workers` by session id; [profile] the owner's profile it belongs to
 * (`personal` or `work`; absent, `personal`). [isLegacyWork] is `work: true` from a daemon before profiles — read
 * as `profile: work`, never written.
 */
@Serializable
data class TaskDto(
    val title: String,
    /** The computer whose Otto keeps the task; absent from a daemon older than one Otto per computer. */
    val macId: String? = null,
    val project: String? = null,
    val state: TaskState,
    val summary: String? = null,
    val waitingOn: String? = null,
    val workers: Map<String, TaskWorkerDto> = emptyMap(),
    val workbench: String? = null,
    val profile: String? = null,
    @SerialName("work")
    val isLegacyWork: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
enum class TaskState {
    @SerialName("queued")
    Queued,

    @SerialName("running")
    Running,

    @SerialName("waiting")
    Waiting,

    @SerialName("done")
    Done,

    @SerialName("failed")
    Failed,
}

@Serializable
data class TaskWorkerDto(
    val macId: String,
    val alias: String,
    val project: String,
    val state: LiveState,
    val lastLine: String? = null,
    /** Its turn runs and its report is not out yet: the task's chat shows the dots. */
    @SerialName("typing")
    val isTyping: Boolean = false,
)

/** `/relay/{macId}/{relayId}`: one daemon to another; the app never reads it — here for the protocol's fixtures. */
@Serializable
data class RelayDto(
    val kind: RelayKind,
    val fromMacId: String,
    val fromMac: String,
    val text: String,
    val sessionId: String? = null,
    val taskId: String? = null,
    val attachments: List<AttachmentDto> = emptyList(),
    val cwd: String? = null,
    val alias: String? = null,
    val worktree: String? = null,
    val event: String? = null,
    val state: LiveState? = null,
    val project: String? = null,
    val actionId: String? = null,
    val file: ChatFileDto? = null,
    val id: String? = null,
    val toMacId: String? = null,
    val createdAt: Long,
    val signature: String? = null,
)

@Serializable
enum class RelayKind {
    @SerialName("tell")
    Tell,

    @SerialName("report")
    Report,

    @SerialName("start")
    Start,

    @SerialName("event")
    Event,

    @SerialName("action")
    Action,

    @SerialName("file")
    File,

    @SerialName("agent")
    Agent,

    @SerialName("command")
    Command,

    @SerialName("result")
    Result,
}

@Serializable
data class AttachmentDto(
    val name: String,
    val kind: AttachmentKind,
    val release: String? = null,
    val packageName: String? = null,
    val data: String? = null,
)

@Serializable
enum class AttachmentKind {
    @SerialName("apk")
    Apk,

    @SerialName("text")
    Text,
}

/** `error`: `rate_limit`, `overloaded`, … — as Claude Code names it, so kept a string. */
@Serializable
data class FailureDto(
    val error: String,
    val detail: String? = null,
)

/**
 * `/live/{macId}/{sessionId}`: an agent; `context` is the share of the context window used, 0–100. The fields from
 * [name] to [load] are the manager's, all absent from a daemon older than it. [origin] is `otto`, `app` or
 * `terminal`; [parent] the session id of the agent that started it; [worktree] is absent in the repo's checkout.
 */
@Serializable
data class LiveSessionDto(
    val accountId: String,
    val alias: String,
    val project: String,
    val cwd: String,
    /** Where its turn stands: what is typed into it goes by it. */
    val state: LiveState,
    /** What the owner reads of it ([shownStatus]); absent from a daemon older than the statuses. */
    val status: AgentStatus? = null,
    /** What a pending or waiting one waits on, in the agent's words. */
    val about: String? = null,
    /** What the owner or an agent made of its tab: its title and group go before [name] and [repo] where it is shown. */
    val tab: AgentTabDto? = null,
    val title: String? = null,
    val lastLine: String? = null,
    val model: String? = null,
    /** The Claude Code permission mode of a session started with one. */
    val permissionMode: String? = null,
    val context: Int? = null,
    /** The reasoning effort set for the session (`low` … `max`); absent for a model without the parameter. */
    val effort: String? = null,
    /** Tokens the session has spent so far, counted from its transcript. */
    val tokens: Long? = null,
    /** What the session has cost so far in USD at list price; 0 again after `/clear`. */
    val costUsd: Double? = null,
    @SerialName("tmux")
    val isInTmux: Boolean? = null,
    val name: String? = null,
    val repo: AgentRepoDto? = null,
    val branch: String? = null,
    val worktree: String? = null,
    val parent: String? = null,
    val origin: String? = null,
    /** When it entered its [state]. */
    val since: Long? = null,
    val point: PointDto? = null,
    val load: AgentLoadDto? = null,
    /** `true` while its turn is over and it is [AgentStatus.Pending]. */
    @SerialName("background")
    val isInBackground: Boolean? = null,
    /** When its last turn ended by itself, while it rests since: finished until the owner has looked. */
    val finishedAt: Long? = null,
    val updatedAt: Long,
)

/** An agent's tab where it differs from what the session says: its title, and the [group] it was put in. */
@Serializable
data class AgentTabDto(
    val name: String? = null,
    val group: AgentRepoDto? = null,
)

/** `/limits/{accountId}`: an account's rate limits, as a statusline on some Mac last reported them. */
@Serializable
data class LimitsDto(
    val fiveHour: LimitWindowDto? = null,
    val sevenDay: LimitWindowDto? = null,
    val day: LimitDayDto? = null,
    val updatedAt: Long,
)

/** `usedPercentage`: a whole 0–100. */
@Serializable
data class LimitWindowDto(
    val usedPercentage: Int,
    val resetsAt: Long,
)

/**
 * Where the week stood, [weekUsed] 0–100, when the day began on the computer that wrote it: its local midnight, or
 * the moment a new week began that day. The day's allowance is counted from it.
 */
@Serializable
data class LimitDayDto(
    val startedAt: Long,
    val weekUsed: Int,
)

/**
 * `/resources/{macId}`: what a Mac lends to its sessions, as its daemon keeps it — an Android emulator, an iOS
 * simulator and one build slot. A slot is left out while it is free and nobody waits for it.
 */
@Serializable
data class ResourcesDto(
    val android: ResourceSlotDto? = null,
    val ios: ResourceSlotDto? = null,
    val build: ResourceSlotDto? = null,
    val updatedAt: Long,
)

/** One slot: `holder` is left out while it is free, `waiting` at 0. */
@Serializable
data class ResourceSlotDto(
    val holder: ResourceHolderDto? = null,
    val since: Long? = null,
    val waiting: Int? = null,
)

/** Who holds a slot: the task of the session that took it, if any, and the project it works in or `terminal`. */
@Serializable
data class ResourceHolderDto(
    val taskId: String? = null,
    val label: String,
)

/** An agent's state; one this version does not know reads as [Idle] ([LiveStateSerializer]). */
@Serializable(with = LiveStateSerializer::class)
enum class LiveState(val wire: String) {
    Working("working"),

    /** From a daemon older than [Asks], [Permission], [Stuck] and [Done]: read as [Asks]. */
    Waiting("waiting"),

    /** It asked a question. */
    Asks("asks"),

    /** It waits for a permission. */
    Permission("permission"),

    /** Its screen is at a menu or prompt no hook explains, or it went silent mid-turn. */
    Stuck("stuck"),

    Idle("idle"),

    /** It reported its work finished. */
    Done("done"),

    Failed("failed"),
}

/** `/asks/{askId}`; the phone writes only `answer`. */
@Serializable
data class AskDto(
    val kind: AskKind,
    val macId: String,
    val mac: String,
    val sessionId: String,
    val accountId: String,
    val alias: String,
    val project: String,
    val taskId: String? = null,
    val title: String,
    val text: String,
    val options: List<AskOptionDto>? = null,
    /** A `question` ask's: Claude's `AskUserQuestion`. */
    val questions: List<AskQuestionDto>? = null,
    val createdAt: Long,
    val expiresAt: Long,
    val answer: AskAnswerDto? = null,
)

@Serializable
enum class AskKind {
    @SerialName("permission")
    Permission,

    @SerialName("choice")
    Choice,

    @SerialName("text")
    Text,

    @SerialName("question")
    Question,
}

@Serializable
data class AskOptionDto(
    val id: String,
    val label: String,
)

/** One of Claude's questions; `multiSelect` is written only when `true`. */
@Serializable
data class AskQuestionDto(
    val question: String,
    val header: String? = null,
    val options: List<AskQuestionOptionDto>,
    @SerialName("multiSelect")
    val isMultiSelect: Boolean = false,
)

@Serializable
data class AskQuestionOptionDto(
    val label: String,
    val description: String? = null,
)

/**
 * `/asks/{askId}/answer`, written once: by the phone (`deviceId`), or by a Mac's daemon for its desktop app
 * (`macId`) — exactly one of the two.
 */
@Serializable
data class AskAnswerDto(
    val deviceId: String? = null,
    val macId: String? = null,
    val optionId: String? = null,
    val text: String? = null,
    /** A `question` ask's: one per question, in their order. */
    val answers: List<String>? = null,
    val answeredAt: Long,
)

/**
 * `/commands/{macId}/{commandId}`, written by the phone; `signature` covers the other fields, `args` always among
 * them. The database drops an empty `args`.
 */
@Serializable
data class CommandDto(
    val macId: String,
    val deviceId: String,
    val name: String,
    val args: JsonObject = JsonObject(emptyMap()),
    val issuedAt: Long,
    val expiresAt: Long,
    val signature: String,
)

/**
 * `/audio/{macId}/{audioId}`: a recording for `transcribe`, written by the phone and read once by the Mac. [mime] is
 * `audio/mp4` (AAC) or `audio/ogg` (Opus); [data] the file, base64.
 */
@Serializable
data class AudioDto(
    val deviceId: String,
    val mime: String,
    val data: String,
    val durationMs: Long,
    val createdAt: Long,
)

/**
 * `/uploads/{macId}/{uploadId}`: a photo sent with a `tell` (its `uploadIds` names it), written by the phone and read
 * once by the Mac. [mime] is `image/jpeg`, `image/png`, `image/webp` or `image/heic`; [data] the file, base64, at most
 * 4,000,000 characters.
 */
@Serializable
data class UploadDto(
    val deviceId: String,
    val name: String,
    val mime: String,
    val data: String,
    val createdAt: Long,
)

/**
 * `/uploads/{macId}/{uploadId}` for a file of any type, 1 byte to [FILE_UPLOAD_MAX_BYTES]: the meta, written first. The
 * bytes follow as [chunkCount] children `chunks/{NNN}` (`000`…, three digits), each a base64 string of at most
 * [FILE_UPLOAD_CHUNK_BYTES] raw bytes, the last one the rest. [sha256] is the lowercase hex of the whole file; [size]
 * is in bytes. The `tell` names the upload in `uploadIds` once every chunk is written, as it does a photo.
 */
@Serializable
data class FileUploadDto(
    val deviceId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val chunkCount: Int,
    val sha256: String,
    val createdAt: Long,
)

/** The most one file sent over the database holds: 20 MB. */
const val FILE_UPLOAD_MAX_BYTES: Long = 20_971_520L

/** The raw bytes of one chunk of `/uploads/{macId}/{uploadId}/chunks`, at most. */
const val FILE_UPLOAD_CHUNK_BYTES: Int = 262_144

/** `/results/{commandId}`; deleted by the phone once read. */
@Serializable
data class CommandResultDto(
    val state: ResultState,
    val output: String? = null,
    val error: String? = null,
    val updatedAt: Long,
)

@Serializable
enum class ResultState {
    @SerialName("running")
    Running,

    @SerialName("done")
    Done,

    @SerialName("failed")
    Failed,

    @SerialName("rejected")
    Rejected,
}

/**
 * The data of an FCM message: ids and a short text; the content is read from the database. Every value is a string,
 * `expiresAt` (an ask's) too, and `options` (a choice ask's, or a question's asked alone) is JSON; `askKind` says
 * whether an ask is drawn with buttons or a reply field.
 */
@Serializable
data class PushDto(
    val kind: PushKind,
    val id: String,
    val sessionId: String? = null,
    val askKind: AskKind? = null,
    val options: String? = null,
    val title: String? = null,
    /** The status at a glance (`Finished`, `Asks permission`), or the message itself when it has none. */
    val body: String? = null,
    /** What the status is about — the agent's last words, the command asked — shown when the notification is opened out. */
    val detail: String? = null,
    val expiresAt: String? = null,
    val macId: String? = null,
    val inboxKind: InboxKind? = null,
    val taskId: String? = null,
    /** A message of the main chat that is not `personal`: the profile whose chat a tap opens. */
    val profile: String? = null,
    /** Where a tap lands (`otto://agent/…`, `otto://otto…`); absent, as before routes. */
    val route: String? = null,
    /** `"true"`: no sound — an agent done, or Otto ready in the background. */
    val quiet: String? = null,
)

@Serializable
enum class PushKind {
    @SerialName("inbox")
    Inbox,

    @SerialName("ask")
    Ask,

    @SerialName("askClosed")
    AskClosed,

    @SerialName("result")
    Result,

    @SerialName("action")
    Action,
}

/**
 * The output of the `ottoHistory` command, as JSON in the result: a page of Otto's chat, oldest first; [before] is
 * the page's first id while older messages are left.
 */
@Serializable
data class ChatHistoryDto(
    val messages: List<ChatEntryDto>,
    val before: String? = null,
)

/** One message of Otto's chat in the Mac's archive; `source` says where an owner's message came from. */
@Serializable
data class ChatEntryDto(
    val id: String,
    val role: ChatRole,
    val text: String,
    val taskId: String? = null,
    val aboutTaskId: String? = null,
    /** The main chat's profile (`work`); absent, `personal`. */
    val profile: String? = null,
    val source: String? = null,
    val actionId: String? = null,
    val file: ChatFileDto? = null,
    /** Kept for its task's thread only (a worker's plain turn end): no app shows it in a chat. */
    @SerialName("quiet")
    val isQuiet: Boolean = false,
    val replyTo: ReplyToDto? = null,
    val say: SayDto? = null,
    val at: Long,
)

/**
 * A file a chat message hands the owner: what its card shows before `/files/{fileId}` is read and after it is gone.
 * [path] is the Mac's copy, `~` for the home folder — where the file still is once the node expired or another phone
 * took it, and what the desktop app opens.
 */
@Serializable
data class ChatFileDto(
    val fileId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val title: String? = null,
    val path: String? = null,
)

/**
 * `/files/{fileId}`: a file handed to the owner, written by the daemon of the Mac it comes from. Its bytes are in
 * `/fileData/{fileId}/{index}`, [chunks] base64 strings of at most [FILE_CHUNK_BYTES] bytes each; the phone that opens
 * it checks [size] and [sha256], saves it, and deletes both.
 */
@Serializable
data class FileDto(
    val macId: String,
    val mac: String,
    val name: String,
    val mime: String,
    val size: Long,
    val sha256: String,
    val chunks: Int,
    val title: String? = null,
    val taskId: String? = null,
    val createdAt: Long,
    val expiresAt: Long,
)

/** The bytes of one chunk of `/fileData/{fileId}`, at most; the last one holds the rest. */
const val FILE_CHUNK_BYTES: Int = 524_288

/**
 * The message an owner's message answers: its archive id, the quoted [text] — at most 280 characters — and its
 * [author] (`owner`, `otto`, `worker`, `event`; another is shown as a plain "Message"); [taskId], its task.
 */
@Serializable
data class ReplyToDto(
    val messageId: String,
    val text: String,
    val author: String,
    val taskId: String? = null,
)
